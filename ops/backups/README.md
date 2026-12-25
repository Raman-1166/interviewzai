# PostgreSQL Backups & Restore Drill Runbook

## Automated Encrypted Backups
Start the daily backup sidecar (requires `BACKUP_PASSPHRASE` in `.env`, stored in your secret manager — never git):

```bash
docker compose -f docker-compose.yml -f docker-compose.backup.yml --profile backup up -d
```

- Format: `pg_dump -Fc --no-owner --no-acl`
- Encryption: AES-256-CBC with PBKDF2 (200,000 iterations) via `openssl`
- Integrity: `.sha256` checksum generated alongside every dump
- Retention: 7 days daily, 28 days weekly (Sundays), 90 days monthly (1st)
- Off-site copy: set `BACKUP_S3_TARGET=s3://your-bucket/prefix` on a container with AWS CLI configured
- Alerting: writes `backup_last_success_timestamp_seconds` and `backup_last_size_bytes` for Prometheus (`DatabaseBackupStale` alerts after 26h)

## Tested Restore Drill
Run monthly (and automatically in scheduled CI):

```bash
export BACKUP_PASSPHRASE="your-secret-passphrase"
bash ops/backups/test-restore.sh /path/to/latest.dump.enc
```

The script verifies the SHA-256 checksum, decrypts into a temp file, restores into an ephemeral `postgres:16-alpine` container, checks table count (`>= 17`), seed question count (`>= 35`), Flyway version, and `answer_evaluations` XOR integrity (`0` invalid rows), prints measured **RTO**, and removes all temporary artifacts on exit.
