# Handoff

Last updated: 2026-12-11, after Phase 12 (user accounts; all steps in `docs/PLAN.md` done).

- Built: Flyway schema, Spring Boot API (devices, API-key ingestion, runs, samples, series, summary), Python simulator, React dashboard with charts and fixed-vs-adaptive comparison, Supabase `prod` profile, Dockerfiles, CI workflow.
- Phase 12 replaced the single `OPERATOR_*` login with user accounts: open sign-up, BCrypt hashes, server session in an HttpOnly cookie, CSRF token cookie echoed as `X-XSRF-TOKEN`, each user sees only their own devices (`404` otherwise). Rules: `telemetry_web/docs/api.md`, "User accounts and sessions". Not built: email verification, password reset, login rate limiting; sessions are in memory (restart logs everyone out).
- The first account to register claims devices created before accounts existed; on the local database that is whoever registers first.
- Commands: `telemetry_web/AGENTS.md`, section "Verification"; overview: `telemetry_web/README.md`.
- Not verified yet: the `prod` profile against the real Supabase database (`SUPABASE_DB_PASSWORD` is empty in `.env`), and the GitHub Actions workflow (runs after the first push).
- Contract additions beyond the original `docs/api.md`: `timeAtIntervalMs` in the run summary, microsecond timestamp truncation, series point/axis rules (all documented there).
- Finding for the paper: the agent's adaptive rule (`telemetry_agent/src/main.c`) speeds up only on a ≥ 20 pp rise and slows down on the very next sample, so sustained load returns to 20 s; 5 s needs two consecutive rises. In the `idle-stress-idle` simulation the adaptive run spent ~99 % of the time at 20 s and still took 24 % fewer samples than the fixed run with the same time-weighted averages.
- Simulator runs with `--time-scale 0` are backdated and uploaded at once, so their upload delays (up to the run length) are an artefact; use `--time-scale` > 0 to study delays.
- Next: connecting the real agent (see "Later" in `docs/PLAN.md`).
