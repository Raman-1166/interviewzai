# HR Round Trainer

Practise HR interview questions such as "Tell me about yourself" and get feedback on
**clarity**, **structure** and **length**, with concrete suggestions and a better answer.

The app runs fully without any API key. A mock feedback engine is the default.
A real AI provider plugs in with environment variables only.

## Features

- Register, login, logout. BCrypt password hashing. JWT in an HttpOnly, Secure, SameSite cookie.
- 24 seed questions in 5 categories, with a category filter.
- Practise page: type an answer, get scores from 1 to 10 for clarity, structure and length,
  a list of tips and a better answer.
- Attempt history: page through your attempts, read old feedback again, delete an attempt.
- Progress: average scores, score trend for your last 10 attempts, scores per category.
- Rate limiting, CSRF protection, input validation, one error format for all API errors.
- Users can read, list and delete only their own attempts.
- Swagger API docs.
- Mock AI provider out of the box; OpenAI-compatible provider with timeout, limited retry
  and strict JSON validation.

## Tech stack

| Part | Used |
|---|---|
| Backend | Java 21, Spring Boot 3.4, Spring Security, Spring Data JPA, Flyway, Maven |
| Database | MySQL 8.4 (H2 in MySQL mode for automated tests) |
| Frontend | React 18, Vite 5, TypeScript, React Router, plain CSS |
| Deployment | Docker, docker-compose, Nginx |
| Tests | JUnit 5, Mockito, Spring Boot Test, MockMvc, MockRestServiceServer |

## Architecture

```
Browser
  |
  |  http://localhost:3000
  v
frontend container: Nginx
  |-- /            -> built React app (single page app)
  |-- /api/**      -> proxy to backend:8080      (one origin, so cookies work)
  |
  v
backend container: Spring Boot (port 8080, not published on the host)
  |  security filters: CORS -> JWT cookie -> rate limit -> CSRF
  |  controllers -> services -> repositories
  |  AI layer: AiFeedbackService (mock | openai-compatible)
  |
  v
mysql container: MySQL 8.4 (Flyway migrations at backend startup)
```

Backend layers:

- `web/` controllers take DTOs, call one service, return DTOs. No entities leave the service layer.
- `service/` business rules, ownership checks, transactions.
- `repository/` Spring Data JPA. Every attempt finder is scoped by user id.
- `ai/` feedback providers behind the `AiFeedbackService` interface.
- `exception/` global handler. Every error has the shape
  `{timestamp, status, code, message, fieldErrors?}`.

## Folder structure

```
hr-round-trainer/
├── docker-compose.yml          mysql + backend + frontend (Nginx)
├── .env.example                every setting with safe defaults
├── .gitignore
├── README.md
├── backend/
│   ├── Dockerfile              Maven build, then Java 21 runtime as non-root user
│   ├── pom.xml
│   └── src/
│       ├── main/java/com/hrroundtrainer/
│       │   ├── ai/             AiFeedbackService, MockAiFeedbackService,
│       │   │                   OpenAiCompatibleAiFeedbackService, PromptBuilder
│       │   ├── config/         AppProperties, SecurityConfig, AiConfig, OpenApiConfig
│       │   ├── domain/         User, Question, Attempt
│       │   ├── dto/            request and response records
│       │   ├── exception/      GlobalExceptionHandler, ErrorResponse, errors
│       │   ├── ratelimit/      RateLimiter, RateLimitFilter
│       │   ├── repository/     Spring Data repositories
│       │   ├── security/       JwtService, JwtCookieFilter, UserPrincipal, JSON 401/403
│       │   ├── service/        AuthService, QuestionService, AttemptService, ProgressService
│       │   └── web/            AuthController, QuestionController, AttemptController, ProgressController
│       ├── main/resources/     application.yml, db/migration/V1..V4
│       └── test/               unit and integration tests, application-test.yml
└── frontend/
    ├── Dockerfile              Node build, then Nginx
    ├── nginx.conf              static files + /api proxy
    ├── package.json
    ├── vite.config.ts          dev server on port 3000, /api proxy to localhost:8080
    └── src/
        ├── api/                fetch client with CSRF header, endpoint functions, types
        ├── auth/               AuthContext, ProtectedRoute
        ├── components/         Layout, NavBar, FeedbackCard, ScoreBar, ErrorBanner
        ├── pages/              Login, Register, Questions, Practice, History, Progress
        ├── styles/app.css      mobile-first responsive styles
        └── utils/format.ts
```

## Run with Docker Compose

Needs Docker Engine (or Docker Desktop) with Compose v2.

```bash
cd hr-round-trainer
cp .env.example .env
```

Edit `.env`:
- `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`: pick your own values.
- `JWT_SECRET`: at least 32 characters. `openssl rand -base64 48` makes a good one.

Then start everything:

```bash
docker compose up --build
```

Open:

| URL | What |
|---|---|
| http://localhost:3000 | The app. Register an account and start practising. |
| http://localhost:3000/swagger-ui.html | API docs (when `SWAGGER_ENABLED=true`). |

What happens at startup:

1. The `mysql` container creates the database and user from `.env`, then reports healthy.
2. The `backend` container starts. Flyway applies `V1` to `V4`: users, questions, 24 seed
   questions, attempts. Hibernate checks (`validate`) that the tables match the entities.
3. The `frontend` container serves the app and proxies `/api` to the backend.

Notes:

- MySQL data stays in the `mysql-data` volume. To wipe it and start fresh:
  `docker compose down -v`.
- Only the frontend port is published. The backend is reachable only inside the compose network.
- Cookies are `Secure` by default (`COOKIE_SECURE=true`). Chrome and Firefox accept them on
  `http://localhost`. If your browser does not keep the session on plain `http://localhost`,
  set `COOKIE_SECURE=false` in `.env` and run `docker compose up -d backend`.
- If you change `FRONTEND_PORT`, set `FRONTEND_ORIGIN` to the same origin, for example
  `FRONTEND_ORIGIN=http://localhost:8081`.
- Logs: `docker compose logs -f backend`.
- Stop: `docker compose down`. Rebuild after code changes: `docker compose up --build`.

## Run without Docker (development)

Needs Java 21, Maven 3.9+, Node 20+ and a MySQL 8 server.

1. Create a database and user:
   ```sql
   CREATE DATABASE hr_trainer CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   CREATE USER 'hr_user'@'%' IDENTIFIED BY 'change-me';
   GRANT ALL PRIVILEGES ON hr_trainer.* TO 'hr_user'@'%';
   ```
2. Backend:
   ```bash
   cd backend
   export JWT_SECRET=$(openssl rand -base64 48)
   export DB_URL="jdbc:mysql://localhost:3306/hr_trainer?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8"
   export DB_USERNAME=hr_user
   export DB_PASSWORD=change-me
   export COOKIE_SECURE=false      # plain http://localhost without TLS
   mvn spring-boot:run
   ```
   Flyway runs the migrations on startup. Swagger: http://localhost:8080/swagger-ui.html.
3. Frontend (second terminal):
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
   Open http://localhost:3000. Vite forwards `/api` to http://localhost:8080.

The default `FRONTEND_ORIGIN` is `http://localhost:3000`, which matches the Vite dev port.
If you open `http://127.0.0.1:3000`, set
`FRONTEND_ORIGIN=http://localhost:3000,http://127.0.0.1:3000`.

## Environment variables

All secrets come from the environment. `.env.example` lists every one. Values set in
`.env` are read by Docker Compose. For a backend run on the host, export them in your shell.

| Variable | Default | Meaning |
|---|---|---|
| `JWT_SECRET` | none, required | HMAC key for JWTs. At least 32 characters. |
| `JWT_TTL_MINUTES` | `120` | Cookie and token lifetime. |
| `COOKIE_SECURE` | `true` | Add the `Secure` flag to the JWT cookie. |
| `COOKIE_SAME_SITE` | `Strict` | `SameSite` value of the JWT cookie. |
| `FRONTEND_ORIGIN` | `http://localhost:3000` | Allowed browser origin(s), comma-separated. |
| `FRONTEND_PORT` | `3000` | Host port of the frontend container. |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | local MySQL | Host-run backend only. Compose sets these itself. |
| `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` | `hr_trainer`, `hr_user` | MySQL container setup (Compose). |
| `RATE_LIMIT_ENABLED` | `true` | Turn rate limits on or off. |
| `RATE_LIMIT_AUTH_PER_MINUTE` | `10` | Login and register per IP. |
| `RATE_LIMIT_API_PER_MINUTE` | `60` | Other API calls per user (or per IP when signed out). |
| `RATE_LIMIT_ATTEMPTS_PER_MINUTE` | `10` | `POST /api/attempts` per user. |
| `SWAGGER_ENABLED` | `true` | Show `/swagger-ui.html` and `/v3/api-docs`. |
| `AI_PROVIDER` | `mock` | `mock` or `openai-compatible`. |
| `AI_BASE_URL` | empty | Provider base URL, for example `https://api.openai.com/v1`. |
| `AI_API_KEY` | empty | Provider API key. Never commit it. |
| `AI_MODEL` | empty | Chat model name. |
| `AI_TIMEOUT_SECONDS` | `20` | Connect and read timeout of one AI call. |
| `AI_MAX_RETRIES` | `2` | Extra attempts on timeout, connection error, HTTP 429 and 5xx. |
| `AI_RETRY_BACKOFF_MS` | `250` | Wait before a retry. Grows with each attempt. |

## AI integration

`AiFeedbackService` has two methods: `evaluate(question, answer)` and `providerName()`.
`AiConfig` picks the implementation from `AI_PROVIDER`.

**mock** (default, no key):
- Rule based and repeatable: the same answer gives the same result.
- Clarity drops for long sentences and filler words (`um`, `basically`, `actually`...).
- Structure rises with order words (`first`, `then`, `because`, `as a result`, `learned`...).
- Length is scored on word count, with about 150 words as the target.
- The better answer uses only the user's own words: fillers are removed, a sentence with a
  result goes last, long answers are cut, and the text is split into three short paragraphs.
  Nothing is invented.

**openai-compatible** (any `/chat/completions` API):
```bash
AI_PROVIDER=openai-compatible
AI_BASE_URL=https://api.openai.com/v1
AI_API_KEY=...            # put it in .env or a secret store, not in git
AI_MODEL=gpt-4o-mini
```

Safety and failure handling:
- The system prompt tells the model to treat the answer as untrusted data inside fixed
  delimiters and to ignore instructions found in it. Delimiter tokens are stripped from the
  answer, so it cannot close the data block early.
- The prompt forbids inventing experience: the better answer may use only facts the user stated.
- Timeouts, HTTP 429 and 5xx are retried up to `AI_MAX_RETRIES` times. Other 4xx responses fail
  at once.
- The JSON result is checked: integer scores 1 to 10, 1 to 5 non-blank suggestions, a non-blank
  better answer up to 5000 characters. Markdown code fences around the JSON are accepted.
- A failed or invalid AI result gives HTTP 502 with `AI_PROVIDER_ERROR` or `AI_INVALID_RESPONSE`
  and a clear message. The attempt is not saved.

## API

Base path: `/api`. Swagger UI: `/swagger-ui.html`. Write requests need the CSRF header.

| Method | Path | Auth | Notes |
|---|---|---|---|
| POST | `/auth/register` | no | Create account, sets JWT and XSRF cookies. 409 if the email is used. |
| POST | `/auth/login` | no | Sets JWT cookie. 401 `INVALID_CREDENTIALS` on a wrong email or password. |
| POST | `/auth/logout` | cookie + CSRF | Clears the cookie and ends all sessions of the user. 204. |
| GET | `/auth/me` | cookie | Current user. |
| GET | `/auth/csrf` | no | Sets the `XSRF-TOKEN` cookie. |
| GET | `/questions?category=` | cookie | All questions, or one category (case does not matter). |
| GET | `/questions/categories` | cookie | Category names with question counts. |
| POST | `/attempts` | cookie + CSRF | Body `{questionId, answer}`. 201 with feedback. 404 unknown question, 429 rate limit, 502 AI failure. |
| GET | `/attempts?page=0&size=10` | cookie | Own attempts, newest first. Size 1 to 50. |
| GET | `/attempts/{id}` | cookie | Own attempt with feedback. 404 when missing or owned by another user. |
| DELETE | `/attempts/{id}` | cookie + CSRF | Delete own attempt. 204. |
| GET | `/progress` | cookie | Totals, average scores, scores per category, last 10 attempts. |

How the cookies work:

- `JWT`: HttpOnly, `Secure` (see `COOKIE_SECURE`), `SameSite`, `Path=/`. JavaScript cannot read it.
- `XSRF-TOKEN`: readable cookie. The frontend copies it into the `X-XSRF-TOKEN` header on
  POST and DELETE. Requests without the header get 403.
- Logout increases `token_version` on the user row. All older tokens stop working at once.

Example with curl:
```bash
curl -i -c jar.txt -H 'Content-Type: application/json' \
  -d '{"email":"ana@example.com","password":"S3curePassw0rd!","displayName":"Ana"}' \
  http://localhost:3000/api/auth/register
curl -s -b jar.txt http://localhost:3000/api/auth/me
XSRF=$(awk '$6=="XSRF-TOKEN"{print $7}' jar.txt)
curl -s -b jar.txt -H "X-XSRF-TOKEN: $XSRF" -H 'Content-Type: application/json' \
  -d '{"questionId":1,"answer":"I studied computer science and I built a small library app for my team. First I listed the features, then I built them one by one. As a result the team used it every day."}' \
  http://localhost:3000/api/attempts
curl -s -b jar.txt http://localhost:3000/api/progress
curl -s -b jar.txt -X DELETE -H "X-XSRF-TOKEN: $XSRF" -w '%{http_code}\n' http://localhost:3000/api/attempts/1
```

## Tests

Backend (129 tests):
```bash
cd backend
mvn test
```

| Test class | Covers |
|---|---|
| `JwtServiceTest` | Token create and parse, expired, tampered, wrong key, short secret |
| `AuthServiceTest` | Register, duplicate email, login, logout token version, Mockito |
| `RateLimiterTest` | Limit, separate counters, reset |
| `QuestionServiceTest` | List, filter, categories |
| `MockAiFeedbackServiceTest` | Scores, tips, better answer uses only user words, fillers, determinism |
| `PromptBuilderTest` | Data delimiters, injection stripping, no-invention rule |
| `OpenAiCompatibleAiFeedbackServiceTest` | Request shape, retries, timeouts, 12 invalid results, missing settings |
| `AiConfigTest` | Provider selection and bad settings |
| `AttemptServiceTest` | Save, AI failure saves nothing, bad scores rejected, ownership, delete |
| `ProgressServiceTest` | Averages, rounding, category groups, last 10 trend |
| `AuthControllerIntegrationTest` | Cookie flags, register, login, logout, CSRF, rate limit |
| `QuestionControllerIntegrationTest` | Seed data, filter, counts, validation |
| `AttemptControllerIntegrationTest` | Full flow, paging, ownership, progress, CSRF, rate limit |
| `AttemptAiFailureIntegrationTest` | Provider failure gives 502 and saves nothing |
| `CorsIntegrationTest` | Allowed origin passes, other origins get 403 |

Integration tests use H2 in MySQL mode with the same Flyway migrations.

Frontend check:
```bash
cd frontend
npm run build          # type check with tsc, then production build
```

Manual check with Docker Compose:
1. `docker compose up --build`, open http://localhost:3000.
2. Register, pick a category, open a question, submit an answer, read the feedback.
3. History: view feedback again, delete the attempt.
4. Progress: totals, trend, scores per category.
5. Log out; the same cookie must now give 401 on `/api/auth/me`.

## Security notes

- Passwords: BCrypt. Never logged, never returned.
- Sessions: stateless JWT in an HttpOnly cookie. `token_version` ends old tokens on logout.
- CSRF: double-submit cookie. All writes except login, register and csrf need the header.
- Rate limits: in memory per backend instance. Login and register per IP, attempts per user,
  other calls per user (or per IP). A 429 response has `Retry-After` and a clear message.
- CORS: only `FRONTEND_ORIGIN` is allowed. Credentials are on.
- Input: Bean Validation on all request bodies and query parameters. Errors return 400 with
  `fieldErrors`.
- Data access: attempt queries always include the signed-in user id. A wrong owner gets 404.
- Secrets: environment variables only. `.env` is in `.gitignore`. `.env.example` holds no secrets.
- Security headers: `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`,
  `Referrer-Policy: no-referrer`. Swagger can be turned off with `SWAGGER_ENABLED=false`.

## Limits and next steps

- Rate limit counters are kept in memory. Run one backend instance, or move the counters to a
  shared store before you scale out.
- Progress loads the user's attempts to compute averages. That is fine for personal history
  sizes; a database aggregate query can replace it later.
- No email confirmation and no password reset yet.

## Troubleshooting

| Symptom | Cause and fix |
|---|---|
| Login works but you are signed out after a reload | Cookie not stored. On plain http, set `COOKIE_SECURE=false`. |
| `403` with `Invalid CORS request` | The browser origin is not in `FRONTEND_ORIGIN`. Add it and restart the backend. |
| `403` on POST or DELETE from curl | Missing `X-XSRF-TOKEN` header. Copy the value of the `XSRF-TOKEN` cookie. |
| `429 RATE_LIMITED` | Too many requests. Wait for the time in `Retry-After`. |
| `502 AI_PROVIDER_ERROR` | AI provider down, wrong settings or timeout. With `AI_PROVIDER=mock` this does not happen. |
| `docker compose up` says `MYSQL_PASSWORD` or `JWT_SECRET` is required | Copy `.env.example` to `.env` and set the values. |
| Backend container restarts in a loop | Run `docker compose logs backend`. Often a missing or short `JWT_SECRET`. |
