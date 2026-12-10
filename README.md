# Adaptive Telemetry in Resource-Constrained Linux Systems

- `telemetry_agent/`: Linux telemetry daemon (C).
- `telemetry_web/`: web platform that receives, stores and charts telemetry
  (see `telemetry_web/AGENTS.md`).
- `docs/PLAN.md`: step-by-step implementation plan.

## Telemetry agent

C agent that samples CPU, memory, uptime and network counters in fixed or
adaptive mode and uploads them to the web platform. It is installed as a
systemd service and configured in `/etc/telemetry-agent/agent.conf`:

```sh
cd telemetry_agent
make && make test
sudo make install
sudo systemctl enable --now telemetry-agent
```

Details: `telemetry_agent/README.md`.

