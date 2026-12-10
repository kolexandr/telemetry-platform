# Handoff

Last updated: 2026-12-10, after Phase 3 (backend foundation).

- Done: docs (Phase 1), local PostgreSQL compose (Phase 2), Spring Boot scaffold + Testcontainers test base + verification commands (Phase 3).
- Next: Phase 4, Flyway migrations `V1`–`V3` in `telemetry_web/backend/src/main/resources/db/migration/`.
- Build/test/run commands: `telemetry_web/AGENTS.md`, section "Verification".
- Machine notes: a host PostgreSQL service occupies port 5432, so the compose DB must run on another port (e.g. 5433). Docker works without `sudo` only in sessions started after the `docker` group was added.
- The local `.env` already holds Supabase keys for step 11.1 (hosted DB); no code uses them yet.
