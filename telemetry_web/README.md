# Telemetry web platform

Receives telemetry from Linux devices, stores it in PostgreSQL and shows
historical charts and fixed-versus-adaptive sampling comparisons. Part of the
term paper "Adaptive Telemetry in Resource-Constrained Linux Systems".

| Folder | Contents |
|---|---|
| `backend/` | Spring Boot 4 (Java 21) REST API, Flyway migrations, PostgreSQL |
| `frontend/` | React + TypeScript + Vite dashboard |
| `simulator/` | Python device simulator that uses the same API as the agent |
| `docs/` | [API contract](docs/api.md) and [metric definitions](docs/metrics.md) |
| `AGENTS.md` | Rules for contributors and AI agents, database model, all commands |

## How it fits together

```
device / simulator ──Bearer API key──▶ /api/v1/ingest/**  ┐
                                                          ├─ Spring Boot ── PostgreSQL (local Docker or Supabase)
dashboard (browser) ──user session───▶ /api/v1/**        ┘
```

- Users create an account on the dashboard and log in; each user sees only
  their own devices.
- A device is registered by a user and receives an API key once. The key
  identifies the device; it can only write to its own runs.
- A **run** is one collection session with one sampling configuration (fixed
  or adaptive). Samples are uploaded in batches; retries are safe because
  `(run, sequenceNumber)` identifies a sample and stored samples never change.
- Charts are downsampled in SQL to at most 2,000 points with time-weighted
  averages, so irregular adaptive sampling is not over-represented, and gaps
  stay gaps.

## Quick start (local)

Requires Docker, Java 21, Node 22 and Python 3.10+.

```sh
cd telemetry_web
cp .env.example .env                 # then set passwords; LOCAL_DB_PORT if 5432 is taken
docker compose up -d --wait          # PostgreSQL
(cd backend && ./mvnw spring-boot:run) &   # reads telemetry_web/.env itself

cd frontend
cp .env.example .env
npm ci && npm run dev                # http://localhost:5173, forwards /api to the backend
```

Open http://localhost:5173, choose **Create one** and register an account.
Put the same email and password into `TELEMETRY_EMAIL` / `TELEMETRY_PASSWORD`
in `.env`, then in another terminal:

```sh
cd telemetry_web
set -a; . ./.env; set +a             # the simulator reads exported variables
cd simulator
python3 -m telemetry_sim register lab-sim        # prints TELEMETRY_API_KEY
export TELEMETRY_API_KEY=tlm_...
python3 -m telemetry_sim run --mode fixed    --scenario idle-stress-idle --seed 7
python3 -m telemetry_sim run --mode adaptive --scenario idle-stress-idle --seed 7
```

Reload the dashboard, open the device, tick the two runs and choose **Compare selected runs**.

## Tests

```sh
(cd backend && ./mvnw verify)                       # needs Docker (Testcontainers)
(cd frontend && npm run lint && npm test && npm run build)
(cd simulator && python3 -m unittest discover -s tests)
```

## Hosted database (Supabase)

Set `SUPABASE_DB_*` from the dashboard's Session pooler connection and start
the backend with `SPRING_PROFILES_ACTIVE=prod`. Flyway creates the schema;
all tables have row-level security enabled without policies, so Supabase's
own Data API cannot read them, while the backend (table owner) can.

The `prod` profile marks the session cookie `Secure`, so serve the dashboard
over HTTPS; the frontend image forwards `/api` to `BACKEND_URL`.
