# Agent instructions

## Project
Web platform for “Adaptive Telemetry in Resource-Constrained Linux Systems.”
Receives Linux telemetry, stores measurements, and displays historical
charts and fixed-versus-adaptive sampling comparisons.

The Linux daemon is developed separately. Use simulated telemetry while
building this platform.

## Architecture
- backend/: Java 21, Spring Boot, Maven.
- frontend/: React, TypeScript, Vite, npm.
- simulator/: telemetry generator using the backend API.
- Hosted database: Supabase PostgreSQL.
- Local database: PostgreSQL through Docker Compose.
- Frontend and devices communicate with Spring Boot.
- Only the backend accesses telemetry tables.

These describe the target structure; inspect existing files before
assuming a component has been implemented.

## Database
- Use Flyway as the only migration system.
- SQL migrations belong in:
  backend/src/main/resources/db/migration/
- Name migrations V1__description.sql, V2__description.sql, etc.
- Never edit migrations already applied to a shared database.
- Set Hibernate ddl-auto=validate.
- Do not use manual Supabase changes as the schema source of truth.
- Test database behavior against PostgreSQL, not H2.

## Telemetry rules
- Preserve collection time separately from server receipt time.
- Use UTC timestamps, bytes and milliseconds in storage/API contracts.
- Missing measurements are null, not zero.
- Sampling intervals may vary; never assume evenly spaced samples.
- Batch retries must not create duplicate samples.
- Device credentials must authorize access only to that device's runs.

## Implementation
- Use DTOs for API requests/responses; do not expose JPA entities.
- Keep business rules in services and database access in repositories.
- Keep frontend API calls in a shared typed client.
- Bound history queries and chart responses.
- Follow existing conventions and avoid unrelated refactoring.
- Never commit secrets; document variables in .env.example.
- Never expose database passwords or device tokens through VITE_*.

## Verification
- Run relevant tests and builds after changes.
- Update migrations, API documentation and clients together when needed.
- Report checks that could not run.

### Backend (run from `telemetry_web/backend/`)

- Compile: `./mvnw -q compile`
- Full check (tests on a PostgreSQL Testcontainer, `postgres:16-alpine`): `./mvnw verify`
- One test class: `./mvnw test -Dtest=SampleIngestControllerTests`
- Tests need Docker usable without `sudo` (user in the `docker` group, after a fresh login). Never run `./mvnw` with `sudo`.
- Test-only settings live in `src/test/resources/config/application.yml`; integration tests extend `IntegrationTest` so they share one context and one container.

### Frontend (run from `telemetry_web/frontend/`)

- Install: `npm ci`
- Lint: `npm run lint` (ESLint; TypeScript stays below 6.1 for typescript-eslint)
- Tests: `npm test` (Vitest + Testing Library, jsdom)
- Type check and build: `npm run build`
- Dev server: `npm run dev` (http://localhost:5173, reads `VITE_API_BASE_URL` from `frontend/.env`)

### Simulator (run from `telemetry_web/simulator/`)

- Tests: `python3 -m unittest discover -s tests`
- Register a device: `python3 -m telemetry_sim register <name>` (needs a dashboard account in `TELEMETRY_EMAIL` / `TELEMETRY_PASSWORD`)
- Upload a run: `python3 -m telemetry_sim run --mode fixed|adaptive --scenario idle-stress-idle --seed 7`

### Local run (run from `telemetry_web/`)

- Database: `docker compose up -d --wait`; stop with `docker compose stop`.
- Backend: `cd backend && ./mvnw spring-boot:run` (reads `../.env` itself via `spring.config.import`; exported variables take precedence)
- Health check: `curl localhost:8080/actuator/health` returns `{"status":"UP",...}`.
- API docs: `http://localhost:8080/swagger-ui` (contract: `docs/api.md`).
- `.env` (template `.env.example`): `LOCAL_DB_*` is read by both docker compose and the backend; `SUPABASE_DB_*` by the `prod` profile; `TELEMETRY_EMAIL` / `TELEMETRY_PASSWORD` is a dashboard account for the simulator; `FRONTEND_ORIGINS` the CORS allow-list; `TELEMETRY_*` the simulator. Tests need none of them. The simulator reads only exported variables: `set -a; . ./.env; set +a` first.
- If port 5432 is taken (e.g. a host PostgreSQL service), set `LOCAL_DB_PORT` to a free port, e.g. 5433.

### Hosted run and images

- Supabase: `SPRING_PROFILES_ACTIVE=prod` with `SUPABASE_DB_*` set; Flyway migrates on start-up. The prod profile marks the session cookie `Secure`, so serve it over HTTPS.
- Images: `docker build -t telemetry-backend backend` and `docker build -t telemetry-frontend frontend`;
  run the frontend with `-e BACKEND_URL=<backend url>`: nginx forwards `/api` there.
- CI: `.github/workflows/web-platform.yml` runs the three test suites on every change under `telemetry_web/`.

## Initial database model

Use snake_case for SQL names.
Use UUIDs for devices and collection runs.
Use BIGINT identity IDs for samples.
Use TIMESTAMPTZ for wall-clock timestamps.
Use BIGINT for byte counters, uptime, sequence numbers and elapsed time.

### users

- id: UUID primary key
- email: TEXT, required, unique, stored lower-case
- password_hash: TEXT, required (BCrypt; never store or log plain passwords)
- created_at: TIMESTAMPTZ, required

### devices

- id: UUID primary key
- owner_id: UUID foreign key -> users, on delete cascade (null only for devices from before accounts)
- name: TEXT, required
- hostname: TEXT, optional
- description: TEXT, optional
- api_key_hash: TEXT, required
- created_at: TIMESTAMPTZ, required
- last_received_at: TIMESTAMPTZ, optional

Device identity must not depend on hostname or IP address.

### collection_runs

- id: UUID primary key
- device_id: UUID foreign key -> devices
- name: TEXT, required
- mode: TEXT, constrained to fixed or adaptive
- scenario: TEXT, optional
- config: JSONB, required
- agent_version: TEXT, optional
- started_at: TIMESTAMPTZ, required
- ended_at: TIMESTAMPTZ, optional
- notes: TEXT, optional

A run represents one continuous collection session with one sampling
configuration. Configuration and mode are immutable after collection
begins. A collector restart creates a new run.

The config object records settings such as fixed interval, adaptive
intervals, thresholds and upload interval. Version its format.

### samples

- id: BIGINT identity primary key
- run_id: UUID foreign key -> collection_runs
- sequence_number: BIGINT, required
- measured_at: TIMESTAMPTZ, required
- received_at: TIMESTAMPTZ, required, assigned by server
- elapsed_ms: BIGINT, required
- interval_ms: BIGINT, optional for the first sample
- cpu_usage_pct: DOUBLE PRECISION, optional
- memory_total_bytes: BIGINT, required
- memory_free_bytes: BIGINT, required
- memory_available_bytes: BIGINT, optional
- uptime_seconds: BIGINT, required

Required uniqueness:
- UNIQUE(run_id, sequence_number)

### sample_interfaces

- sample_id: BIGINT foreign key -> samples
- interface_name: TEXT, required
- rx_bytes: BIGINT, required
- tx_bytes: BIGINT, required

Primary key:
- (sample_id, interface_name)

Store cumulative interface counters. Calculate rates from differences.

Initial indexes:
- collection_runs(device_id, started_at)
- samples(run_id, measured_at)
- samples(run_id, elapsed_ms)

Avoid redundant indexes already covered by primary/unique constraints.

Add database checks for:
- CPU percentage between 0 and 100 when present.
- Nonnegative memory and counter values.
- Free/available memory not exceeding total memory.
- Nonnegative sequence_number and elapsed_ms.
- Positive interval_ms when present.
- ended_at >= started_at when ended_at is present.

Do not implement automatic retention or deletion until requested.

## Metric semantics

Document definitions in docs/metrics.md.

- CPU utilization is total system utilization normalized to 0–100,
  not a sum that can exceed 100 across cores.
- Missing values are null, never fabricated zeroes.
- memory_free_bytes and memory_available_bytes are different metrics.
- If available memory exists:
  used memory = total - available.
- Otherwise display total - free with an explicit label indicating
  that it includes cache/buffers.
- measured_at is device wall-clock time.
- received_at is backend receipt time.
- elapsed_ms is monotonic elapsed time since the run began.
- interval_ms is the actual collection interval, not upload interval.
- All API timestamps use ISO 8601 with an explicit UTC offset.
- Store bytes and milliseconds; convert only for display.

Network bytes per second:
  (current_counter - previous_counter)
  / ((current_elapsed_ms - previous_elapsed_ms) / 1000.0)

Only calculate rates within the same run and interface.
Return null for the first reading, a counter decrease/reset, or a
nonpositive elapsed-time difference.

Adaptive samples are irregularly spaced:
- Plot points using real timestamps or elapsed times.
- Do not assume equal spacing.
- Use time-weighted averages for time-based comparisons.
- Describe the interpolation/weighting method.
- Do not infer agent overhead or event-detection quality from host CPU
  measurements alone; those need separate experimental measurements.

## API conventions

Use /api/v1.
Use camelCase JSON fields and snake_case database columns.
Use explicit request/response DTOs; do not expose JPA entities.

Initial endpoints:

Accounts (see `docs/api.md`, "User accounts and sessions"):
- POST /api/v1/auth/register
- POST /api/v1/auth/login
- POST /api/v1/auth/logout
- GET /api/v1/auth/me
- GET /api/v1/auth/csrf

Dashboard (logged-in user, own devices only):
- POST /api/v1/devices
- GET /api/v1/devices
- GET /api/v1/devices/{deviceId}
- GET /api/v1/devices/{deviceId}/runs
- GET /api/v1/devices/{deviceId}/latest
- GET /api/v1/runs/{runId}
- GET /api/v1/runs/{runId}/samples
- GET /api/v1/runs/{runId}/series
- GET /api/v1/runs/{runId}/summary

Device-authenticated:
- POST /api/v1/ingest/runs
- POST /api/v1/ingest/runs/{runId}/samples
- POST /api/v1/ingest/runs/{runId}/finish

Derive device identity from its authenticated credential.
Never trust a payload deviceId as proof of ownership.

Define and document concrete DTOs in docs/api.md before independently
implementing backend, frontend and simulator clients.

Ingestion requirements:
- Accept a batch of samples with nested interface readings.
- Start with a maximum of 500 samples per request.
- Enforce a request-body size limit.
- Validate the entire batch before persistence.
- Persist samples and interface readings transactionally.
- Reject writes to another device's run.
- Permit delayed/out-of-order uploads; query in collection order.
- Use (run_id, sequence_number) as the retry identity.
- Existing samples are immutable; retries never overwrite them.
- Report inserted and duplicate counts.
- Handle concurrent duplicate submissions without server errors.
- Document run creation retry behavior as well as sample retries.

History requirements:
- Require a bounded time range or a bounded page size.
- Provide deterministic ordering.
- Use pagination for raw samples.
- Bound chart output, initially to at most 2,000 points per series.
- Aggregate/downsample on the backend for large ranges.
- Document how aggregation treats gaps and irregular intervals.
- Do not load all measurements into application memory.
