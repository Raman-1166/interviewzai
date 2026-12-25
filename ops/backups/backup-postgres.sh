#!/usr/bin/env bash
# Automated PostgreSQL 16 backup with SHA-256 checksum, AES-256-CBC PBKDF2 encryption,
# retention pruning, optional S3/MinIO copy, and Prometheus textfile metric emission.
set -euo pipefail
umask 077

BACKUP_DIR="${BACKUP_DIR:-/backups}"
DB_HOST="${POSTGRES_HOST:-postgres}"
DB_PORT="${POSTGRES_PORT:-5432}"
DB_NAME="${POSTGRES_DB:-interview_coach}"
DB_USER="${POSTGRES_USER:-coach_user}"
RETENTION_DAILY_DAYS="${RETENTION_DAILY_DAYS:-7}"
RETENTION_WEEKLY_DAYS="${RETENTION_WEEKLY_DAYS:-28}"
RETENTION_MONTHLY_DAYS="${RETENTION_MONTHLY_DAYS:-90}"
ALLOW_UNENCRYPTED="${BACKUP_ALLOW_UNENCRYPTED:-false}"
METRICS_FILE="${BACKUP_METRICS_FILE:-}"
S3_TARGET="${BACKUP_S3_TARGET:-}"

if [[ -z "${PGPASSWORD:-}" && -z "${POSTGRES_PASSWORD:-}" ]]; then
  echo "ERROR: Set PGPASSWORD or POSTGRES_PASSWORD." >&2
  exit 1
fi
export PGPASSWORD="${PGPASSWORD:-$POSTGRES_PASSWORD}"

if [[ -z "${BACKUP_PASSPHRASE:-}" && "$ALLOW_UNENCRYPTED" != "true" ]]; then
  echo "ERROR: Set BACKUP_PASSPHRASE (or BACKUP_ALLOW_UNENCRYPTED=true for local dev only)." >&2
  exit 1
fi

TIMESTAMP="$(date -u +%Y%m%dT%H%M%SZ)"
DAY_OF_WEEK="$(date -u +%u)"   # 7 = Sunday
DAY_OF_MONTH="$(date -u +%d)"  # 01 = first of month

mkdir -p "$BACKUP_DIR/daily" "$BACKUP_DIR/weekly" "$BACKUP_DIR/monthly"

TMP_RAW="$(mktemp)"
trap 'rm -f "$TMP_RAW"' EXIT

echo "[backup] Starting pg_dump for $DB_NAME at $TIMESTAMP"
pg_dump -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$DB_NAME" \
  -Fc --no-owner --no-acl -f "$TMP_RAW"

OUT_FILE="$BACKUP_DIR/daily/${DB_NAME}-${TIMESTAMP}.dump"
if [[ -n "${BACKUP_PASSPHRASE:-}" ]]; then
  OUT_FILE="${OUT_FILE}.enc"
  openssl enc -aes-256-cbc -salt -pbkdf2 -iter 200000 \
    -pass env:BACKUP_PASSPHRASE -in "$TMP_RAW" -out "$OUT_FILE"
else
  mv "$TMP_RAW" "$OUT_FILE"
fi

(cd "$(dirname "$OUT_FILE")" && sha256sum "$(basename "$OUT_FILE")" > "$(basename "$OUT_FILE").sha256")
SIZE_BYTES="$(wc -c < "$OUT_FILE" | tr -d ' ')"

if [[ "$DAY_OF_WEEK" == "7" ]]; then
  cp -p "$OUT_FILE" "${OUT_FILE}.sha256" "$BACKUP_DIR/weekly/"
fi
if [[ "$DAY_OF_MONTH" == "01" ]]; then
  cp -p "$OUT_FILE" "${OUT_FILE}.sha256" "$BACKUP_DIR/monthly/"
fi

if [[ -n "$S3_TARGET" ]] && command -v aws >/dev/null 2>&1; then
  aws s3 cp "$OUT_FILE" "${S3_TARGET%/}/$(basename "$OUT_FILE")"
  aws s3 cp "${OUT_FILE}.sha256" "${S3_TARGET%/}/$(basename "$OUT_FILE").sha256"
fi

# Retention pruning
find "$BACKUP_DIR/daily" -type f -mtime +"$RETENTION_DAILY_DAYS" -delete
find "$BACKUP_DIR/weekly" -type f -mtime +"$RETENTION_WEEKLY_DAYS" -delete
find "$BACKUP_DIR/monthly" -type f -mtime +"$RETENTION_MONTHLY_DAYS" -delete

if [[ -n "$METRICS_FILE" ]]; then
  NOW_EPOCH="$(date -u +%s)"
  cat > "${METRICS_FILE}.tmp" <<EOF
# HELP backup_last_success_timestamp_seconds Unix epoch of last completed PostgreSQL backup.
# TYPE backup_last_success_timestamp_seconds gauge
backup_last_success_timestamp_seconds ${NOW_EPOCH}
# HELP backup_last_size_bytes Size in bytes of last completed PostgreSQL backup artifact.
# TYPE backup_last_size_bytes gauge
backup_last_size_bytes ${SIZE_BYTES}
EOF
  mv "${METRICS_FILE}.tmp" "$METRICS_FILE"
fi

echo "[backup] Completed: $OUT_FILE (${SIZE_BYTES} bytes)"
