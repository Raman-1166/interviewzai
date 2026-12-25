# AI HR Interview Coach

Full-stack HR interview coaching platform built with **Java 21, Spring Boot 3.4, PostgreSQL 16, Flyway, Redis 7, React 18 (Vite + TypeScript + TanStack Query), and Docker**.

Runs completely out of the box with **zero external API keys**: a deterministic mock AI provider powers resume extraction, interview questions, follow-ups, 5-dimension scoring (clearly labeled **Demo Score (Mock AI)**), and session reports. Plug in an OpenAI-compatible key via environment variables later.

---

## Features

- **Auth & Privacy:** Register, email verification (Mailpit locally / SMTP in prod), login allowed before verification (resume upload & interviews gated until verified), rotating refresh tokens scoped to `Path=/api/v1/auth` with reuse detection, logout revoking sessions even with expired access JWT, enumeration-safe password reset, Argon2id hashing, HttpOnly/Secure/SameSite cookies, SPA double-submit CSRF, RBAC, ownership checks, Redis distributed rate limiting, audit-logged consents, and full GDPR **Delete All My Data**.
- **Resume Parsing & Editing:** PDF/DOCX upload (5 MB max, magic-byte check, macro block, zip-bomb caps), local disk default storage (optional MinIO S3 profile required for multiple replicas), async PDFBox 3 / hardened POI OOXML extraction via transactional outbox + Redis Streams worker, editable summary/skills/projects preserving user edits on re-parse.
- **Live Voice AI HR Interviews:** 10–12 resume-grounded questions **including follow-ups** (enforced transactionally and at DB level `sequence_no BETWEEN 1 AND 12`), `RealtimeInterviewProvider` interface (`mock` + browser Web Speech API now, realtime voice API later), explicit consent modal disclosing **browser speech recognition may send audio to the browser vendor**, optional local-only camera preview (`camera=(self)`, **zero video storage**), typed fallback, idempotent answer submission (`Idempotency-Key`), and async session report.
- **5-Dimension Scoring:** Relevance, Clarity, Structure (STAR), Length, and Resume Consistency (`NULL` / `N/A` in standalone Training Mode when no resume is attached), deterministic server-side weighted overall score, grounded rewritten answer using only the user's own facts, and **Demo Score** labeling when `AI_PROVIDER=mock`.
- **Training Mode:** Practice any question bank item or retry any interview turn, attempt lineage (`attempt_number`), improvement tips, and side-by-side 5-dimension delta comparison.
- **Dashboard, History, Bookmarks & Admin:** Redis-cached SQL aggregate dashboard (no N+1), unified paginated/searchable history (`UNION ALL`, escaped LIKE wildcards), optimistic UI bookmarks with automatic rollback, and `ROLE_ADMIN` question CRUD with O(1) version-keyed cache invalidation and PII-free audit logs.
- **Scale & Reliability:** Stateless API replicas behind Nginx `least_conn` LB, pre-compressed **Brotli (`.br`)** static assets (Alpine ABI-matched `nginx-mod-http-brotli`) + dynamic `gzip` API responses, Resilience4j circuit breaker + retry + timeouts, PII-scrubbed structured JSON logs, OpenTelemetry tracing bridge, Prometheus P95 alert rules, optional Grafana/Tempo (`--profile observability`), encrypted `pg_dump` backups + tested restore drill, Playwright E2E, optional k6 load tests, and GitHub Actions CI/CD with health checks and automatic rollback.

---

## Quickstart (Docker Compose)

1. Copy `.env.example` to `.env` and set strong values for `POSTGRES_PASSWORD`, `REDIS_PASSWORD`, and `JWT_SECRET` (at least 32 chars). For plain `http://localhost:3000`, set `COOKIE_SECURE=false`.
2. **Single replica (local disk storage default):**
   ```bash
   docker compose up --build
   ```
   - App: http://localhost:3000
   - Local email inbox (Mailpit): http://localhost:8025
3. **Multi-replica horizontal scaling (MinIO S3 required):**
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.scale.yml --profile s3 up --build
   ```
4. **Optional Observability (Prometheus, OTel Collector, Tempo, Grafana):**
   Set `GRAFANA_ADMIN_PASSWORD` in `.env`, then:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.observability.yml --profile observability up
   ```
   - Prometheus: http://127.0.0.1:9090
   - Grafana: http://127.0.0.1:3001
5. **Optional Encrypted Daily Backups:**
   Set `BACKUP_PASSPHRASE` in `.env`, then:
   ```bash
   docker compose -f docker-compose.yml -f docker-compose.backup.yml --profile backup up -d
   ```
   See [ops/backups/README.md](ops/backups/README.md) for the restore drill (`ops/backups/test-restore.sh`).

---

## API Overview (`/api/v1`)

| Prefix | Endpoints |
|---|---|
| `/auth` | `GET /csrf`, `POST /register`, `/login`, `/refresh`, `/logout`, `/verify-email`, `/resend-verification`, `/forgot-password`, `/reset-password`, `GET /me` |
| `/account` | `GET /consents`, `POST /consents`, `DELETE /` (requires password + `DELETE MY ACCOUNT`) |
| `/questions` | `GET /`, `GET /categories`, `GET /{id}` |
| `/resumes` | `POST /` (202, verified email required), `GET /`, `/active`, `/{id}`, `PUT /{id}/profile`, `POST/DELETE /{id}/skills`, `POST/PUT/DELETE /{id}/projects`, `POST /{id}/activate`, `DELETE /{id}` |
| `/interviews` | `POST /` (verified email required), `POST /{id}/consent`, `GET /`, `/{id}`, `/{id}/report`, `POST /{id}/answers` (`Idempotency-Key`), `/{id}/skip`, `/{id}/abandon`, `DELETE /{id}` (cascades turns & evaluations) |
| `/training` | `POST /attempts` (`Idempotency-Key`), `GET /attempts`, `/attempts/{id}`, `/questions/{questionId}/history`, `/attempts/{baseId}/compare/{currId}`, `/attempts/{id}/compare-source-turn`, `DELETE /attempts/{id}` |
| `/dashboard` & `/history` | `GET /dashboard/summary`, `GET /history?q=&type=&minScore=&page=&size=` |
| `/bookmarks` | `GET /`, `GET /keys`, `POST /`, `DELETE /{id}` |
| `/admin` (`ROLE_ADMIN`) | `GET/POST/PUT/PATCH/DELETE /questions`, `GET /audit-logs`, `GET /metrics/summary` |

---

## Local Development & Verification

- **Backend tests (Java 21):**
  ```bash
  cd backend
  mvn -B -ntp clean test
  ```
- **Frontend build & tests (Node 20+):**
  ```bash
  cd frontend
  npm ci
  npm run build   # strict tsc + Vite + pre-compressed .br and .gz
  npm test        # Vitest + React Testing Library
  ```
- **E2E tests (requires running Compose stack + Mailpit):**
  ```bash
  cd e2e && npm install && npx playwright install chromium && npm run test:e2e
  ```
- **Optional k6 load test:**
  ```bash
  k6 run -e BASE_URL=http://localhost:3000 -e EMAIL=... -e PASSWORD=... ops/loadtest/api-load.js
  ```

---

## Honest Current Verification Status

- **Backend (`mvn -B -ntp test -DargLine=-Dapi.version=1.44`, JDK 21):** **81/81 passed, 0 failed, 0 errors, 0 skipped** (including all 10 live Testcontainers PostgreSQL 16.16 integration tests). Note: `-Dapi.version=1.44` is required with Testcontainers `1.20.6` against Docker Engine `29.x`.
- **Frontend (`npm run build` + `npm test`):** Strict TypeScript build green, Brotli `.br`/`.gz` + WebP assets generated, **4/4 Vitest files (5/5 tests) passed**.
- **Docker Compose & Nginx (live):** All 3 images built (`backend`, `worker`, `frontend` Alpine 3.21 + `nginx-mod-http-brotli`) and all 6 services healthy (`postgres`, `redis`, `mailpit`, `backend`, `worker`, `frontend`). `nginx -t` OK, `/healthz` 200 with `Permissions-Policy: camera=(self), microphone=(self), geolocation=()`, `/actuator/health` blocked (`404`), static JS served with `Content-Encoding: br`.
- **Encrypted backup & restore drill (live):** `ops/backups/backup-postgres.sh` + `ops/backups/test-restore.sh` **PASSED** (`Tables=17 Questions=35 FlywayVersion=6 InvalidEvals=0 RTO=5s`, SHA-256 basename fix verified).
- **Playwright E2E (live against Compose + Mailpit):** **1/1 passed (`7.9s`)** covering registration, pre-verification resume gating, Mailpit verification, debounced search + optimistic bookmark reload persistence, Training Mode Demo Score + retry delta comparison, PDF upload + async Redis Streams worker parsing + manual skill edit, consent modal disclosures + interview answer scoring, and full account deletion (`ACCOUNT_DELETION_CLEANUP` job `COMPLETED` with `user_id = NULL`).
- **Not yet run / Mocked:**
  - Dynamic API `gzip` response compression on a >256 B `200` JSON body was not probed directly (`/csrf` was `204`, unauthenticated `/questions` was `401` 190 B).
  - Multi-replica `--profile s3` (MinIO) failover, `--profile observability` (Prometheus/OTel/Tempo/Grafana), k6 load test (`ops/loadtest/api-load.js`), and GitHub Actions workflows (`.github/workflows/*.yml`) were not executed live.
  - `MockAiProvider` is deterministic rule-based (`isDemoScore = true`); `OpenAiCompatibleAiProvider` is tested with `MockRestServiceServer` only (no live LLM API key), and delegates `generateInterviewQuestions` and `generateSessionReport` to the deterministic planner/report generator.
  - `RealtimeInterviewProvider` uses browser Web Speech API + text fallback (`realtime-api` fails fast until a vendor adapter is added).
  - Minor polish noted: Nginx and Spring Security both emit duplicate security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Permissions-Policy`, `CSP`) on proxied API responses, and `Cache-Control` appears twice on static assets.
  - Note: `.github/workflows/ci-cd.yml` deploys with `DEPLOY_ENABLED=true` assuming a server-side override (e.g. `docker-compose.prod.yml`) mapping services to `ghcr.io/<repo>/{backend,frontend}:${IMAGE_TAG}`; base Compose files build locally. Trivy scan currently uses `exit-code: "0"` (advisory).
