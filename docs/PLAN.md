# Implementation plan: Telemetry web platform

Source of rules: `telemetry_web/AGENTS.md`. If this plan and AGENTS.md
disagree, AGENTS.md wins; fix the plan in the same commit.

Each numbered step is **one commit**. Do them in order, and check the
"Done when" items before you commit. Tick the box in the same commit.

Commit style follows the existing history (`feat:`, `fix:`, `docs:`, …).

Paths below are relative to `telemetry_web/`, unless they start with `/`
(repository root).

---

## Phase 0: Repository housekeeping

- [x] **0.1 Split the repo into `telemetry_agent/` and `telemetry_web/`; add AGENTS.md and this plan**
  (commit `ccd02a1`)

- [x] **0.2 Fix root README paths and extend .gitignore**
  - `/README.md`: build the agent with `cd telemetry_agent && make`; add a short section pointing to `telemetry_web/`.
  - `/.gitignore`: add `node_modules/`, `dist/`, `target/`, `.env` and `*.log`.

---

## Phase 1: Contracts first (documentation)

AGENTS.md requires the DTOs and metric definitions to be written down
before the backend, frontend and simulator are built against them.

- [x] **1.1 `docs/metrics.md`**
  - Definitions for every stored metric: CPU (0–100, normalised), memory free vs available, used-memory rule, `measured_at` / `received_at` / `elapsed_ms` / `interval_ms`.
  - Network rate formula and when it returns null.
  - How irregular samples are aggregated (time-weighted averages, gap handling).

- [x] **1.2 `docs/api.md`**
  - All `/api/v1` endpoints from AGENTS.md with request/response DTOs (camelCase JSON, ISO 8601 UTC timestamps, bytes, milliseconds).
  - Device authentication (`Authorization: Bearer <api key>`), error format (RFC 9457 problem details).
  - Run config JSON (`config.version`, fixed interval, adaptive intervals, thresholds, upload interval).
  - Retry behaviour for run creation and for sample batches; batch limit 500; pagination and series limits (≤ 2,000 points).

---

## Phase 2: Local infrastructure

- [x] **2.1 Docker Compose for local PostgreSQL**
  - `docker-compose.yml` runs `postgres:16` with a named volume and a healthcheck.
  - `.env.example` with `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
  - Done when: `docker compose up -d` is healthy and `psql` connects.

---

## Phase 3: Backend skeleton (Java 21, Spring Boot, Maven)

- [x] **3.1 Scaffold the Spring Boot project**
  - `backend/` with Web, Validation, Data JPA, PostgreSQL, Flyway, Actuator, Security; Maven wrapper; `java.version` 21.
  - `application.yml`: datasource from env vars, `ddl-auto=validate`, `open-in-view=false`, JDBC time zone UTC.
  - Done when: `./mvnw -q compile` succeeds.

- [x] **3.2 Testcontainers test base**
  - PostgreSQL Testcontainer via `@ServiceConnection`; no H2. One context-loads test.
  - Done when: `./mvnw verify` passes.

- [x] **3.3 Record commands in AGENTS.md "Verification"**

---

## Phase 4: Database schema (Flyway, `backend/src/main/resources/db/migration/`)

Follow the "Initial database model" in AGENTS.md exactly (names, types, checks, indexes).

- [x] **4.1 `V1__create_devices.sql`**: `devices` (UUID id, `api_key_hash`, `last_received_at`, …).
- [x] **4.2 `V2__create_collection_runs.sql`**: `collection_runs` with `mode` check, `config JSONB`, `ended_at >= started_at` check, index `(device_id, started_at)`.
- [x] **4.3 `V3__create_samples.sql`**: `samples` (BIGINT identity id, `UNIQUE(run_id, sequence_number)`, all value checks) and `sample_interfaces` (PK `(sample_id, interface_name)`); indexes `(run_id, measured_at)`, `(run_id, elapsed_ms)`.
  - Done when: `./mvnw verify` applies all migrations on PostgreSQL.

---

## Phase 5: Domain layer

- [x] **5.1 JPA entities and repositories**
  - `Device`, `CollectionRun`, `Sample`, `SampleInterface`; `Instant` timestamps; JSONB config mapping.
  - Done when: context loads with `ddl-auto=validate`.
- [x] **5.2 Repository and constraint tests**
  - Unique `(run_id, sequence_number)`, nulls round-trip as null, check constraints reject bad values.

---

## Phase 6: Devices and authentication

- [x] **6.1 Device registration**: `POST /api/v1/devices` generates an API key, stores only its hash, returns the key once. `GET /api/v1/devices`, `GET /api/v1/devices/{deviceId}`.
- [x] **6.2 Device API-key authentication** for `/api/v1/ingest/**`; device identity comes only from the credential.
  - Done when: tests show device A cannot read or write device B's runs.

---

## Phase 7: Ingestion API

- [x] **7.1 Runs**: `POST /api/v1/ingest/runs`, `POST /api/v1/ingest/runs/{runId}/finish`; config and mode immutable; documented retry behaviour.
- [x] **7.2 Sample batches**: `POST /api/v1/ingest/runs/{runId}/samples`
  - ≤ 500 samples, request-body size limit, validate the whole batch first, one transaction.
  - `INSERT … ON CONFLICT (run_id, sequence_number) DO NOTHING` (safe under concurrency, never overwrites); return inserted and duplicate counts; update `devices.last_received_at`.
- [x] **7.3 Ingestion tests**: happy path, retried batch, concurrent duplicates, out-of-order upload, nulls, oversize batch, wrong device.
- [x] **7.4 Errors and OpenAPI**: `@RestControllerAdvice` with `ProblemDetail`; springdoc at `/swagger-ui`.

---

## Phase 8: Query API

- [x] **8.1** `GET /api/v1/devices/{deviceId}/runs`, `GET /api/v1/runs/{runId}`, `GET /api/v1/devices/{deviceId}/latest`.
- [x] **8.2** `GET /api/v1/runs/{runId}/samples`: paginated (keyset on `sequence_number` or `measured_at`), deterministic order, bounded page size.
- [x] **8.3** `GET /api/v1/runs/{runId}/series`: ≤ 2,000 points, time-bucketed aggregation in SQL, network rates per AGENTS.md rules, gaps as null.
- [x] **8.4** `GET /api/v1/runs/{runId}/summary`: sample count, interval stats, time-weighted CPU/memory averages, bytes. Comparison of a fixed and an adaptive run is built from two summaries (+ series) in the frontend or a later endpoint.
- [x] **8.5** CORS for the frontend origin (env var, documented in `.env.example`).

---

## Phase 9: Simulator (`simulator/`)

- [x] **9.1 Scaffold** (one language, kept for good); backend URL and API key from env/args.
- [x] **9.2 Generate telemetry**: CPU/RAM random walk with spikes, monotonically increasing interface counters, occasional counter reset and missing values; fixed 15 s vs adaptive 20 → 10 → 5 s (≥ 20 pp rise); time compression flag.
- [x] **9.3 Batching and retries**: same `sequenceNumber` on retry; flag to resend a batch deliberately.

---

## Phase 10: Frontend (`frontend/`)

- [x] **10.1 Scaffold** React + TS + Vite, ESLint, Router. `.env.example` has only `VITE_API_BASE_URL`.
- [x] **10.2 Shared typed API client** in `src/api/`, types mirroring `docs/api.md`.
- [x] **10.3 Device and run pages**.
- [x] **10.4 Historical charts**: real time axis, gaps shown as gaps, range picker, labelled used-memory definition.
- [x] **10.5 Fixed vs adaptive comparison view**.
- [x] **10.6 Tests** with Vitest and Testing Library.

---

## Phase 11: Deployment and finishing

- [x] **11.1** `prod` profile for Supabase (`SUPABASE_DB_*` env vars from `.env.example`, `sslmode=require`; Flyway owns the schema).
- [x] **11.2** Dockerfiles (optional).
- [x] **11.3** CI workflow (optional).
- [x] **11.4** Web platform README; final AGENTS.md "Verification" commands.

---

## Phase 12: User accounts

Decisions: accounts live in our own PostgreSQL (no Supabase Auth), open
sign-up with email and password, each user sees only their own devices, and
the shared `OPERATOR_*` login is removed. Devices keep authenticating with
API keys.

- [x] **12.1 Users table**: `V4` adds `users` (email unique case-insensitively, BCrypt hash) and nullable `devices.owner_id`; entity, repository, constraint tests.
- [x] **12.2 Register, login, logout**: `POST /api/v1/auth/register`, form login at `/api/v1/auth/login`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/me`, `GET /api/v1/auth/csrf`; server session in an HttpOnly cookie, CSRF token cookie + `X-XSRF-TOKEN` header, session id rotated on login. Remove `OPERATOR_*`. Devices pre-dating accounts go to the first registered user.
- [x] **12.3 Ownership**: devices, runs, samples, series and summaries are visible only to the device's owner; anything else is `404`. Tests with two users.
- [x] **12.4 Frontend**: register and login pages, session restored on reload, log out; dev server and nginx proxy `/api` so the cookie is first-party.
- [x] **12.5 Simulator and docs**: simulator logs in with `TELEMETRY_EMAIL` / `TELEMETRY_PASSWORD` to register devices; update `docs/api.md`, README, AGENTS.md, `.env.example`.

---

## Later: connecting the real agent

`telemetry_agent/src/curl.c` is empty. To connect the agent: create a run
at start-up, add `sequenceNumber`, `elapsedMs` and `intervalMs`, convert MiB
to bytes, send ISO 8601 UTC `measuredAt`, and POST batches with the API key,
matching `docs/api.md`.

---

## Checklist for every commit

- Run the relevant tests and builds; report any that could not run.
- Migrations, `docs/api.md`, OpenAPI and frontend types change together.
- Never edit an applied migration; add a new `V{n}__…`.
- No secrets in the diff; new env vars go into `.env.example`.
- No unrelated refactoring.
