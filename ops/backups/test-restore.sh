#!/usr/bin/env bash
# Automated restore drill: verifies checksum, decrypts latest dump, restores into an
# ephemeral postgres:16-alpine container, validates schema/data integrity, and prints RTO.
set -euo pipefail
umask 077

BACKUP_DIR="${BACKUP_DIR:-./backups}"
BACKUP_FILE="${1:-}"

if [[ -z "$BACKUP_FILE" ]]; then
  BACKUP_FILE="$(find "$BACKUP_DIR" -type f \( -name '*.dump.enc' -o -name '*.dump' \) | sort | tail -n 1)"
fi
if [[ -z "$BACKUP_FILE" || ! -f "$BACKUP_FILE" ]]; then
  echo "ERROR: No backup file found in $BACKUP_DIR." >&2
  exit 1
fi

if [[ -f "${BACKUP_FILE}.sha256" ]]; then
  echo "[restore-drill] Verifying SHA-256 checksum..."
  (cd "$(dirname "$BACKUP_FILE")" && sha256sum -c "$(basename "$BACKUP_FILE").sha256")
else
  echo "WARNING: No .sha256 file found alongside $BACKUP_FILE" >&2
fi

TMP_DUMP="$(mktemp)"
CONTAINER_NAME="ic-restore-drill-$(date +%s)-$$"
cleanup() {
  rm -f "$TMP_DUMP"
  docker rm -f "$CONTAINER_NAME" >/dev/null 2>&1 || true
}
trap cleanup EXIT

if [[ "$BACKUP_FILE" == *.enc ]]; then
  if [[ -z "${BACKUP_PASSPHRASE:-}" ]]; then
    echo "ERROR: BACKUP_PASSPHRASE is required to decrypt $BACKUP_FILE" >&2
    exit 1
  fi
  echo "[restore-drill] Decrypting backup..."
  openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 \
    -pass env:BACKUP_PASSPHRASE -in "$BACKUP_FILE" -out "$TMP_DUMP"
else
  cp "$BACKUP_FILE" "$TMP_DUMP"
fi

START_EPOCH="$(date -u +%s)"
echo "[restore-drill] Launching ephemeral postgres:16-alpine container ($CONTAINER_NAME)..."
docker run -d --name "$CONTAINER_NAME" \
  -e POSTGRES_DB=restore_check \
  -e POSTGRES_USER=restore_user \
  -e POSTGRES_PASSWORD=restore_temp_pw \
  postgres:16-alpine >/dev/null

for _ in $(seq 1 30); do
  if docker exec "$CONTAINER_NAME" pg_isready -U restore_user -d restore_check >/dev/null 2>&1; then
    break
  fi
  sleep 1
done

docker cp "$TMP_DUMP" "$CONTAINER_NAME:/tmp/restore.dump"
echo "[restore-drill] Running pg_restore..."
docker exec -e PGPASSWORD=restore_temp_pw "$CONTAINER_NAME" \
  pg_restore --exit-on-error --no-owner --no-acl -U restore_user -d restore_check /tmp/restore.dump

TABLE_COUNT="$(docker exec -e PGPASSWORD=restore_temp_pw "$CONTAINER_NAME" \
  psql -U restore_user -d restore_check -tAc \
  "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE';")"
QUESTION_COUNT="$(docker exec -e PGPASSWORD=restore_temp_pw "$CONTAINER_NAME" \
  psql -U restore_user -d restore_check -tAc "SELECT COUNT(*) FROM questions;")"
ORPHAN_EVALS="$(docker exec -e PGPASSWORD=restore_temp_pw "$CONTAINER_NAME" \
  psql -U restore_user -d restore_check -tAc \
  "SELECT COUNT(*) FROM answer_evaluations WHERE num_nonnulls(turn_id, attempt_id) <> 1;")"
FLYWAY_VERSION="$(docker exec -e PGPASSWORD=restore_temp_pw "$CONTAINER_NAME" \
  psql -U restore_user -d restore_check -tAc \
  "SELECT COALESCE(MAX(version), 'none') FROM flyway_schema_history WHERE success = TRUE;")"

END_EPOCH="$(date -u +%s)"
RTO_SECONDS="$((END_EPOCH - START_EPOCH))"

echo "[restore-drill] Tables=$TABLE_COUNT Questions=$QUESTION_COUNT FlywayVersion=$FLYWAY_VERSION InvalidEvals=$ORPHAN_EVALS RTO=${RTO_SECONDS}s"

if [[ "$TABLE_COUNT" -lt 17 || "$QUESTION_COUNT" -lt 35 || "$ORPHAN_EVALS" -ne 0 ]]; then
  echo "ERROR: Restore verification checks failed!" >&2
  exit 1
fi

echo "[restore-drill] PASSED (RTO=${RTO_SECONDS}s)"
