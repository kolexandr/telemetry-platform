# Adaptive Telemetry in Resource-Constrained Linux Systems

- `telemetry_agent/`: Linux telemetry daemon (C).
- `telemetry_web/`: web platform that receives, stores and charts telemetry
  (see `telemetry_web/AGENTS.md`).
- `docs/PLAN.md`: step-by-step implementation plan.

## Telemetry agent

Build and run on Linux with CMake, Make, a C compiler, pkg-config, and the
cJSON development package:

```sh
cd telemetry_agent
make
./monitor --mode=fixed
./monitor --mode=adaptive
./monitor --daemon --mode=adaptive
```

Metrics print in the terminal; diagnostic logging stays in syslog (`MONITORING`).
Each sample's JSON payload is also logged at DEBUG priority, as before.
Stop with Ctrl+C.

Use `-d` or `--daemon` to run in the
background. Daemon mode redirects terminal output to `/dev/null`; syslog
logging remains enabled. Stop the daemon by sending SIGTERM to its PID.

Fixed mode (the default) samples every 15 seconds. Adaptive mode starts at
20 seconds. A rise of at least 20 percentage points in CPU usage or used RAM
since the previous sample shortens the interval one step: 20 → 10 → 5 seconds.
Without such a rise, it lengthens one step: 5 → 10 → 20 seconds.
Intervals include collection time. Network counters remain collected and printed.
