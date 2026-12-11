# Adaptive Telemetry in Resource-Constrained Linux Systems

Term paper project: a Linux telemetry agent that samples at a fixed or an
adaptive interval, and a web platform that stores the samples and compares
the two modes.

```
telemetry_agent (C, systemd service)            telemetry_web
  /proc, /sys ─▶ sampler ─▶ buffer ─▶ HTTPS ─▶ Spring Boot API ─▶ PostgreSQL
                                                     ▲
                                  React dashboard ───┘
```

| Folder | What it is | Docs |
|---|---|---|
| `telemetry_agent/` | C17 agent: collects CPU, memory, uptime and network counters, uploads them over libcurl | [README](telemetry_agent/README.md) |
| `telemetry_web/` | Backend, dashboard and a Python device simulator | [README](telemetry_web/README.md) |

Typical flow: start the web platform, create an account, register a device
to get its API key, put the key into the agent's config and start the agent.
Every agent start is one **run**; the dashboard charts runs and compares a
fixed run with an adaptive one.
