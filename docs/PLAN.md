# Implementation plan: Telemetry web platform

Source of rules: `Telemetry web platform/AGENTS.md`.

Folder names below are relative to `Telemetry web platform/`, unless a step
says otherwise.

---

## Phase 0: Repository housekeeping

- [ ] **0.1 Move the C agent into `Telemetry agent/`**
  - Stage the deletions from the root together with the new folder, so git records the moves as renames:
    `git add -A CMakeLists.txt Makefile include src "Telemetry agent"`
  - Make sure `Telemetry agent/build/` and the `monitor` binary are **not** staged. `.gitignore` already matches them.
  - Update the root `README.md` paths (`cd "Telemetry agent" && make`).
  - Commit: `refactor: move C agent into Telemetry agent/ directory`
  - Done when: `git status` is clean apart from the web platform folder, and `make` still builds inside `Telemetry agent/`.

- [ ] **0.2 Add agent instructions for the web platform**
  - Add `Telemetry web platform/AGENTS.md` and this `PLAN.md`.
  - Extend `.gitignore` with `node_modules/`, `dist/`, `target/`, `.env` and `*.log`.
  - Commit: `docs: add web platform agent instructions and implementation plan`

> Optional decision: folder names with spaces make Maven, Docker and CI scripts
> harder to write. If you plan to rename them (for example to `agent/` and `web/`),
> do it here, before any build tooling exists.

---

## Phase 1: Local infrastructure

- [ ] **1.1 Docker Compose for local PostgreSQL**
  - `docker-compose.yml` runs `postgres:16`, with a named volume and a healthcheck.
  - Add `.env.example` with `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `DB_URL`, `DB_USER` and `DB_PASSWORD`. Never commit the real `.env`.
  - Commit: `chore: add docker compose for local postgres`
  - Done when: `docker compose up -d` brings the database up healthy, and `psql` connects.

---

## Phase 2: Backend skeleton (Java 21, Spring Boot, Maven)

- [ ] **2.1 Scaffold the Spring Boot project**
  - Create `backend/` with Spring Initializr. Include Web, Validation, Data JPA, PostgreSQL driver, Flyway and Actuator.
  - Use Java 21 and include the Maven wrapper (`mvnw`).
  - `application.yml`: datasource from env vars, `spring.jpa.hibernate.ddl-auto=validate`, `spring.jpa.open-in-view=false`, `hibernate.jdbc.time_zone=UTC`.
  - Commit: `feat(backend): scaffold spring boot project`
  - Done when: `./mvnw spring-boot:run` starts against the Compose database, and `/actuator/health` reports UP.

- [ ] **2.2 Testcontainers setup**
  - Add the Testcontainers PostgreSQL dependency and a shared base test class (`@SpringBootTest` with a `@ServiceConnection` PostgreSQL container).
  - Do **not** use H2.
  - Write one context-loads test.
  - Commit: `test(backend): add testcontainers postgres test base`
  - Done when: `./mvnw verify` passes.

- [ ] **2.3 Record the commands in AGENTS.md**
  - Fill in the "Verification" section: `docker compose up -d`, `cd backend && ./mvnw verify`, `./mvnw spring-boot:run`.
  - Commit: `docs: add backend build and test commands`

---

## Phase 3: Database schema (Flyway)

- [ ] **3.1 `V1__create_devices_and_runs.sql`**
  - `device`: `id uuid` (primary key), `name`, `token_hash` (never store the plain token), `created_at timestamptz`.
  - `run`: `id uuid` (primary key), `device_id` (foreign key), `sampling_mode` (`FIXED` or `ADAPTIVE`, enforced with a check), `started_at timestamptz`, `ended_at timestamptz null`, `label`.
  - Commit: `feat(db): add device and run tables`

- [ ] **3.2 `V2__create_samples.sql`**
  - `sample` columns:
    - `id bigserial`, `run_id` (foreign key)
    - `seq bigint`: the agent's sequence number within the run
    - `collected_at timestamptz not null` (collection time)
    - `received_at timestamptz not null default now()` (server receipt time)
    - `interval_ms int null`, `uptime_ms bigint null`, `cpu_usage_pct double precision null`, `ram_total_bytes bigint null`, `ram_free_bytes bigint null`
    - Missing values stay null. Never default them to 0.
  - `UNIQUE (run_id, seq)`, so a retried batch cannot create duplicates.
  - Index on `(run_id, collected_at)`.
  - Commit: `feat(db): add sample table with idempotency key`

- [ ] **3.3 `V3__create_interface_samples.sql`**
  - `interface_sample`: `sample_id` (foreign key), `name`, `ip`, `netmask`, `rx_bytes bigint null`, `tx_bytes bigint null`, with primary key `(sample_id, name)`.
  - Commit: `feat(db): add network interface sample table`
  - Done when (for 3.1 to 3.3): `./mvnw verify` passes. Flyway applies the migrations and Hibernate `validate` succeeds once the entities exist (Phase 4).

---

## Phase 4: Domain layer

- [ ] **4.1 JPA entities and repositories**
  - Add `Device`, `Run`, `Sample` and `InterfaceSample` entities, using `Instant` for all timestamps.
  - Add Spring Data repositories. The `Sample` repository has a bounded query: by run and time range, with a `Pageable` or limit.
  - Commit: `feat(backend): add telemetry entities and repositories`
  - Done when: the context loads with `ddl-auto=validate` (the existing test passes).

- [ ] **4.2 Repository tests**
  - Test insert/read, the unique `(run_id, seq)` constraint, and that null metrics round-trip as null.
  - Commit: `test(backend): cover telemetry repositories against postgres`

---

## Phase 5: Device authentication

- [ ] **5.1 Device registration and token issuing**
  - Add `DeviceService`. It creates a device, generates a random token, stores only its hash (SHA-256 or BCrypt), and returns the token **once**.
  - Endpoint: `POST /api/devices` (admin or dev use), with request and response DTOs.
  - Commit: `feat(backend): add device registration with hashed tokens`

- [ ] **5.2 Device token authentication filter**
  - Add Spring Security. `Authorization: Bearer <device-token>` resolves to a device principal on the `/api/ingest/**` paths.
  - A device can only access runs whose `device_id` matches its own. Any other run returns 404 or 403.
  - Commit: `feat(backend): authenticate devices by bearer token`
  - Done when: tests show that device A cannot write to device B's run.

---

## Phase 6: Ingestion API

- [ ] **6.1 Start and end a run**
  - `POST /api/ingest/runs` takes `{samplingMode, startedAt, label}` and returns `{runId}`.
  - `POST /api/ingest/runs/{id}/end` takes `{endedAt}`.
  - Commit: `feat(backend): add run lifecycle endpoints for devices`

- [ ] **6.2 Batch sample ingestion**
  - `POST /api/ingest/runs/{id}/samples` takes `{samples:[{seq, collectedAt, intervalMs, uptimeMs, cpuUsagePct, ramTotalBytes, ramFreeBytes, interfaces:[…]}]}`.
  - Validate with Bean Validation and set a maximum batch size (for example 500).
  - Make it idempotent with `INSERT … ON CONFLICT (run_id, seq) DO NOTHING`. Return the counts `{accepted, duplicates}`.
  - The server sets `received_at`. Store `collectedAt` exactly as the device sent it (UTC).
  - Commit: `feat(backend): add idempotent batch sample ingestion`

- [ ] **6.3 Ingestion tests**
  - Cover: happy path; the same batch sent twice (no duplicates); null metrics stored as null; unevenly spaced timestamps; rejection of an oversized batch; and the auth checks.
  - Commit: `test(backend): cover sample ingestion and retries`

- [ ] **6.4 Error handling and API docs**
  - Add a `@RestControllerAdvice` that returns `ProblemDetail` responses.
  - Add springdoc-openapi, so the docs are served at `/swagger-ui` and `/v3/api-docs`.
  - Commit: `feat(backend): add problem-details errors and openapi docs`

---

## Phase 7: Query API (used by the frontend)

- [ ] **7.1 Device and run listing**
  - `GET /api/devices` and `GET /api/devices/{id}/runs`, using DTOs only.
  - Commit: `feat(backend): add device and run query endpoints`

- [ ] **7.2 Bounded sample history**
  - `GET /api/runs/{id}/samples?from=&to=&limit=`.
  - Enforce a default and a maximum limit, and reject time ranges that are too wide.
  - Commit: `feat(backend): add bounded sample history endpoint`

- [ ] **7.3 Chart series with downsampling**
  - `GET /api/runs/{id}/series?metric=cpu|ram|rx|tx&from=&to=&maxPoints=`.
  - Bucket by time (not by sample index, because intervals vary). Return `[{t, avg, min, max, count}]` and leave empty buckets as null.
  - Commit: `feat(backend): add downsampled chart series endpoint`

- [ ] **7.4 Fixed versus adaptive comparison**
  - `GET /api/comparisons?fixedRunId=&adaptiveRunId=` returns these per-run figures:
    - sample count, samples per hour, mean, median and max interval
    - estimated payload bytes, CPU and RAM min/avg/max
    - a measure of fidelity loss, for example the error of the adaptive series against the fixed series interpolated onto the same timeline
  - Put this logic in `ComparisonService`, with unit tests.
  - Commit: `feat(backend): add fixed vs adaptive comparison endpoint`

- [ ] **7.5 CORS and configuration**
  - Allow the frontend origin, read from an env var. Document it in `.env.example`.
  - Commit: `chore(backend): configure cors for frontend origin`

---

## Phase 8: Simulator

- [ ] **8.1 Scaffold the simulator**
  - `simulator/`: a small CLI. Write it in Java (a second Maven module) or Node/TS. Pick one language and keep it.
  - Configuration: backend URL and device token, read from env vars or args.
  - Commit: `feat(simulator): scaffold telemetry simulator`

- [ ] **8.2 Generate realistic telemetry**
  - Model CPU and RAM as a random walk with occasional spikes, and network counters as monotonically increasing.
  - Fixed mode samples every 15 s. Adaptive mode mirrors the agent's rule (20 → 10 → 5 s when CPU or RAM rises by 20 percentage points or more).
  - Optionally drop some metric values (to produce nulls).
  - Add a time-compression flag, so a simulated hour runs in seconds with synthetic `collectedAt` values.
  - Commit: `feat(simulator): generate fixed and adaptive sample streams`

- [ ] **8.3 Batching and retries**
  - Buffer the samples, send them in batches, and retry on failure using the same `seq` values. This exercises idempotency.
  - Add a flag that deliberately resends one batch.
  - Commit: `feat(simulator): batch upload with retries`
  - Done when: a fixed run and an adaptive run from the simulator show up through the query API with no duplicates.

---

## Phase 9: Frontend (React, TypeScript, Vite)

- [ ] **9.1 Scaffold**
  - Run `npm create vite@latest frontend -- --template react-ts`, then add ESLint and Prettier and set up React Router.
  - `.env.example` holds only `VITE_API_BASE_URL`. Never put secrets or tokens in `VITE_*` variables.
  - Commit: `feat(frontend): scaffold react typescript app`
  - Done when: `npm run build` and `npm run lint` pass.

- [ ] **9.2 Typed API client**
  - Put it in `src/api/`: one `client.ts` with fetch, error handling and base URL, plus `types.ts` mirroring the DTOs.
  - Optionally generate the types from `/v3/api-docs` with `openapi-typescript`.
  - Commit: `feat(frontend): add shared typed api client`

- [ ] **9.3 Devices and runs pages**
  - Add a device list and a device detail page with its runs (mode, start and end, sample count).
  - Commit: `feat(frontend): add device and run list pages`

- [ ] **9.4 Historical charts**
  - Run page: CPU, RAM and network charts from `/series`, using a charting library such as Recharts or ECharts.
  - Use a time-based x-axis, show null gaps as gaps, and add a time range picker.
  - Commit: `feat(frontend): add historical metric charts`

- [ ] **9.5 Comparison view**
  - Pick a fixed run and an adaptive run. Overlay their series and show a metrics table (sample counts, bytes, interval stats, error).
  - Commit: `feat(frontend): add fixed vs adaptive comparison view`

- [ ] **9.6 Frontend tests**
  - Use Vitest and Testing Library to test the API client and key components.
  - Commit: `test(frontend): add client and component tests`

---

## Phase 10: Deployment and finishing

- [ ] **10.1 Supabase configuration**
  - Add a `prod` Spring profile that reads the Supabase connection string from env vars. Flyway owns the schema, so make no manual changes in Supabase.
  - Document the setup in the README.
  - Commit: `chore(backend): add production profile for supabase`

- [ ] **10.2 Dockerfiles (optional)**
  - Backend: a multi-stage Dockerfile. Frontend: a static build. Add both to Compose.
  - Commit: `chore: add dockerfiles for backend and frontend`

- [ ] **10.3 Continuous integration (optional)**
  - Add a GitHub Actions workflow that runs `./mvnw verify` (Testcontainers works on GitHub runners) plus `npm ci && npm run lint && npm test && npm run build`.
  - Commit: `ci: add backend and frontend workflows`

- [ ] **10.4 Documentation**
  - Write a web platform README: architecture, how to run it locally, env vars and an API overview.
  - Update the "Verification" section of `AGENTS.md` with all commands.
  - Commit: `docs: document web platform setup and api`

---

## Later: connecting the real agent (outside this plan's scope)

The C daemon currently has an empty `src/curl.c`. To connect it:

1. Add a run id and `seq` to its payload.
2. Convert MiB to bytes and seconds to milliseconds.
3. Send ISO-8601 UTC `collectedAt` timestamps.
4. POST batches to `/api/ingest/runs/{id}/samples` with the device token.

Match the field names to the DTOs from step 6.2.

---

## Checklist for every commit

- Run the relevant tests and builds (`./mvnw verify`, and `npm run build` / `npm test`).
- Migrations, OpenAPI docs and the frontend types change together.
- Never edit a migration that has already been applied. Add a new `V{n}__…` instead.
- No secrets in the diff. Add every new env var to `.env.example`.
- No unrelated refactoring.
