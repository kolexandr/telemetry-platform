# Telemetry web platform

Receives telemetry from Linux devices, stores it in PostgreSQL and shows
charts and fixed-versus-adaptive comparisons.

## Architecture

```
agent / simulator ──Bearer API key──▶ /api/v1/ingest/**  ┐
                                                         ├─ Spring Boot ── PostgreSQL
dashboard ─────────session cookie───▶ /api/v1/**         ┘
```

| Folder | Stack | Contents |
|---|---|---|
| `backend/` | Spring Boot 4, Java 21, Flyway | REST API; packages `account`, `security`, `device`, `run`, `sample`, `series`, `summary` |
| `frontend/` | React 19, TypeScript, Vite, Recharts | login, devices, runs, charts, run comparison |
| `simulator/` | Python 3.10+, stdlib only | fake device that uses the same API as the agent |
| `docs/` | | [API contract](docs/api.md), [metric definitions](docs/metrics.md) |

- **Users** register and log in on the dashboard (session cookie + CSRF
  token) and see only their own devices.
- **Devices** are registered by a user and get an API key once; the key can
  only write to that device's runs.
- A **run** is one collection session with one sampling configuration.
  Samples are identified by `(run, sequenceNumber)`, so repeated uploads are
  safe.
- **Charts** are downsampled in SQL to at most 2,000 points with
  time-weighted averages, so dense adaptive sampling is not over-weighted.

Tables: `users`, `devices`, `collection_runs`, `samples`,
`sample_interfaces` (migrations in `backend/src/main/resources/db/migration`).

## Run locally

Needs Docker, Java 21, Node 22 and Python 3.10+. From `telemetry_web/`:

```sh
cp .env.example .env                        # set the database password
docker compose up -d --wait                 # PostgreSQL
(cd backend && ./mvnw spring-boot:run)      # http://localhost:8080, reads .env itself
(cd frontend && cp .env.example .env && npm ci && npm run dev)   # http://localhost:5173
```

Open http://localhost:5173, create an account, add a device and copy its API
key into the agent's config ([agent README](../telemetry_agent/README.md)).
API docs: http://localhost:8080/swagger-ui.

### Simulated device

Set `TELEMETRY_EMAIL` and `TELEMETRY_PASSWORD` in `.env` to your account, then:

```sh
set -a; . ./.env; set +a
cd simulator
python3 -m telemetry_sim register lab-sim          # prints TELEMETRY_API_KEY
export TELEMETRY_API_KEY=tlm_...
python3 -m telemetry_sim run --mode fixed    --scenario idle-stress-idle --seed 7
python3 -m telemetry_sim run --mode adaptive --scenario idle-stress-idle --seed 7
```

On the device page tick both runs and choose **Compare selected runs**.

## Tests

```sh
(cd backend && ./mvnw verify)                                 # needs Docker (Testcontainers)
(cd frontend && npm run lint && npm test && npm run build)
(cd simulator && python3 -m unittest discover -s tests)
```
