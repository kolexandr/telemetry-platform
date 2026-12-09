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
  - Commit: `chore: update readme paths and gitignore for web platform`

---

## Phase 1: Contracts first (documentation)

AGENTS.md requires the DTOs and metric definitions to be written down
before the backend, frontend and simulator are built against them.

- [x] **1.1 `docs/metrics.md`**
  - Definitions for every stored metric: CPU (0–100, normalised), memory free vs available, used-memory rule, `measured_at` / `received_at` / `elapsed_ms` / `interval_ms`.
  - Network rate formula and when it returns null.
  - How irregular samples are aggregated (time-weighted averages, gap handling).
  - Commit: `docs: define telemetry metric semantics`

- [x] **1.2 `docs/api.md`**
  - All `/api/v1` endpoints from AGENTS.md with request/response DTOs (camelCase JSON, ISO 8601 UTC timestamps, bytes, milliseconds).
  - Device authentication (`Authorization: Bearer <api key>`), error format (RFC 9457 problem details).
  - Run config JSON (`config.version`, fixed interval, adaptive intervals, thresholds, upload interval).
  - Retry behaviour for run creation and for sample batches; batch limit 500; pagination and series limits (≤ 2,000 points).
  - Commit: `docs: define api v1 contract`

---

## Phase 2: Local infrastructure

- [ ] **2.1 Docker Compose for local PostgreSQL**
  - `docker-compose.yml` runs `postgres:16` with a named volume and a healthcheck.
  - `.env.example` with `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.
  - Commit: `chore: add docker compose for local postgres`
  - Done when: `docker compose up -d` is healthy and `psql` connects.

---

## Phase 3: Backend skeleton (Java 21, Spring Boot, Maven)

- [ ] **3.1 Scaffold the Spring Boot project**
  - `backend/` with Web, Validation, Data JPA, PostgreSQL, Flyway, Actuator, Security; Maven wrapper; `java.version` 21.
  - `application.yml`: datasource from env vars, `ddl-auto=validate`, `open-in-view=false`, JDBC time zone UTC.
  - Commit: `feat(backend): scaffold spring boot project`
  - Done when: `./mvnw -q compile` succeeds.

- [ ] **3.2 Testcontainers test base**
  - PostgreSQL Testcontainer via `@ServiceConnection`; no H2. One context-loads test.
  - Commit: `test(backend): add testcontainers postgres test base`
  - Done when: `./mvnw verify` passes.

- [ ] **3.3 Record commands in AGENTS.md "Verification"**
  - Commit: `docs: add backend build and test commands`

---

## Phase 4: Database schema (Flyway, `backend/src/main/resources/db/migration/`)

Follow the "Initial database model" in AGENTS.md exactly (names, types, checks, indexes).

- [ ] **4.1 `V1__create_devices.sql`**: `devices` (UUID id, `api_key_hash`, `last_received_at`, …).
  - Commit: `feat(db): add devices table`
- [ ] **4.2 `V2__create_collection_runs.sql`**: `collection_runs` with `mode` check, `config JSONB`, `ended_at >= started_at` check, index `(device_id, started_at)`.
  - Commit: `feat(db): add collection runs table`
- [ ] **4.3 `V3__create_samples.sql`**: `samples` (BIGINT identity id, `UNIQUE(run_id, sequence_number)`, all value checks) and `sample_interfaces` (PK `(sample_id, interface_name)`); indexes `(run_id, measured_at)`, `(run_id, elapsed_ms)`.
  - Commit: `feat(db): add samples and sample interfaces tables`
  - Done when: `./mvnw verify` applies all migrations on PostgreSQL.

---

## Phase 5: Domain layer

- [ ] **5.1 JPA entities and repositories**
  - `Device`, `CollectionRun`, `Sample`, `SampleInterface`; `Instant` timestamps; JSONB config mapping.
  - Commit: `feat(backend): add telemetry entities and repositories`
  - Done when: context loads with `ddl-auto=validate`.
- [ ] **5.2 Repository and constraint tests**
  - Unique `(run_id, sequence_number)`, nulls round-trip as null, check constraints reject bad values.
  - Commit: `test(backend): cover repositories and schema constraints`

---

## Phase 6: Devices and authentication

- [ ] **6.1 Device registration**: `POST /api/v1/devices` generates an API key, stores only its hash, returns the key once. `GET /api/v1/devices`, `GET /api/v1/devices/{deviceId}`.
  - Commit: `feat(backend): add device registration with hashed api keys`
- [ ] **6.2 Device API-key authentication** for `/api/v1/ingest/**`; device identity comes only from the credential.
  - Commit: `feat(backend): authenticate devices by api key`
  - Done when: tests show device A cannot read or write device B's runs.

---

## Phase 7: Ingestion API

- [ ] **7.1 Runs**: `POST /api/v1/ingest/runs`, `POST /api/v1/ingest/runs/{runId}/finish`; config and mode immutable; documented retry behaviour.
  - Commit: `feat(backend): add run lifecycle ingestion endpoints`
- [ ] **7.2 Sample batches**: `POST /api/v1/ingest/runs/{runId}/samples`
  - ≤ 500 samples, request-body size limit, validate the whole batch first, one transaction.
  - `INSERT … ON CONFLICT (run_id, sequence_number) DO NOTHING` (safe under concurrency, never overwrites); return inserted and duplicate counts; update `devices.last_received_at`.
  - Commit: `feat(backend): add idempotent batch sample ingestion`
- [ ] **7.3 Ingestion tests**: happy path, retried batch, concurrent duplicates, out-of-order upload, nulls, oversize batch, wrong device.
  - Commit: `test(backend): cover sample ingestion and retries`
- [ ] **7.4 Errors and OpenAPI**: `@RestControllerAdvice` with `ProblemDetail`; springdoc at `/swagger-ui`.
  - Commit: `feat(backend): add problem-details errors and openapi docs`

---

## Phase 8: Query API

- [ ] **8.1** `GET /api/v1/devices/{deviceId}/runs`, `GET /api/v1/runs/{runId}`, `GET /api/v1/devices/{deviceId}/latest`.
  - Commit: `feat(backend): add device and run query endpoints`
- [ ] **8.2** `GET /api/v1/runs/{runId}/samples`: paginated (keyset on `sequence_number` or `measured_at`), deterministic order, bounded page size.
  - Commit: `feat(backend): add paginated sample history endpoint`
- [ ] **8.3** `GET /api/v1/runs/{runId}/series`: ≤ 2,000 points, time-bucketed aggregation in SQL, network rates per AGENTS.md rules, gaps as null.
  - Commit: `feat(backend): add downsampled series endpoint`
- [ ] **8.4** `GET /api/v1/runs/{runId}/summary`: sample count, interval stats, time-weighted CPU/memory averages, bytes. Comparison of a fixed and an adaptive run is built from two summaries (+ series) in the frontend or a later endpoint.
  - Commit: `feat(backend): add run summary endpoint`
- [ ] **8.5** CORS for the frontend origin (env var, documented in `.env.example`).
  - Commit: `chore(backend): configure cors for frontend origin`

---

## Phase 9: Simulator (`simulator/`)

- [ ] **9.1 Scaffold** (one language, kept for good); backend URL and API key from env/args.
  - Commit: `feat(simulator): scaffold telemetry simulator`
- [ ] **9.2 Generate telemetry**: CPU/RAM random walk with spikes, monotonically increasing interface counters, occasional counter reset and missing values; fixed 15 s vs adaptive 20 → 10 → 5 s (≥ 20 pp rise); time compression flag.
  - Commit: `feat(simulator): generate fixed and adaptive sample streams`
- [ ] **9.3 Batching and retries**: same `sequenceNumber` on retry; flag to resend a batch deliberately.
  - Commit: `feat(simulator): batch upload with retries`

---

## Phase 10: Frontend (`frontend/`)

- [ ] **10.1 Scaffold** React + TS + Vite, ESLint, Router. `.env.example` has only `VITE_API_BASE_URL`.
  - Commit: `feat(frontend): scaffold react typescript app`
- [ ] **10.2 Shared typed API client** in `src/api/`, types mirroring `docs/api.md`.
  - Commit: `feat(frontend): add shared typed api client`
- [ ] **10.3 Device and run pages**.
  - Commit: `feat(frontend): add device and run pages`
- [ ] **10.4 Historical charts**: real time axis, gaps shown as gaps, range picker, labelled used-memory definition.
  - Commit: `feat(frontend): add historical metric charts`
- [ ] **10.5 Fixed vs adaptive comparison view**.
  - Commit: `feat(frontend): add fixed vs adaptive comparison view`
- [ ] **10.6 Tests** with Vitest and Testing Library.
  - Commit: `test(frontend): add client and component tests`

---

## Phase 11: Deployment and finishing

- [ ] **11.1** `prod` profile for Supabase (env vars only; Flyway owns the schema).
- [ ] **11.2** Dockerfiles (optional).
- [ ] **11.3** CI workflow (optional).
- [ ] **11.4** Web platform README; final AGENTS.md "Verification" commands.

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
