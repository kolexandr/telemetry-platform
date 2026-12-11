# Telemetry agent

Samples CPU, memory, uptime and network counters on a Linux device and
uploads them to the web platform ([API](../telemetry_web/docs/api.md)). It
runs as a systemd service and reads one config file.

## Architecture

```
main.c             start-up, sampling loop on CLOCK_MONOTONIC deadlines, shutdown
├─ config          agent.conf (key = value), every value checked
├─ sampler         one sample from:
│  ├─ cpu_usage           /proc/stat, averaged since the previous sample
│  ├─ memory_info         /proc/meminfo (total, free, available), /proc/uptime
│  └─ network_interface   /sys/class/net rx/tx bytes, loopback skipped
├─ adaptive        picks the next interval
├─ payload         JSON for run, samples and finish (cJSON)
├─ sample_buffer   in-memory ring buffer, drops the oldest when full
├─ uploader        creates the run, batches, retries with backoff, finishes the run
│  └─ http_client     libcurl, Bearer API key, no redirects
└─ uuid, signal_utils, log_utils (syslog → journald)
```

Each start is a new run: the agent generates a UUID and sends
`POST /api/v1/ingest/runs`, then uploads buffered samples every
`upload_interval` in batches (`/runs/{id}/samples`). Network errors, timeouts,
`429` and `5xx` are retried with backoff (5 s up to 5 min) using the same
sequence numbers, so the server never stores a sample twice. On SIGTERM it
uploads what is left and calls `/runs/{id}/finish`.

**Adaptive mode** starts at the slowest of `adaptive_intervals`. A rise of at
least the threshold since the previous sample in CPU usage or used memory
(`total − available`) moves one step faster. Without a rise it keeps the
current interval while CPU usage is at least 50 %, and moves one step slower
otherwise, so it samples fast for as long as the system stays busy.

## Build and install

Needs CMake ≥ 3.21, a C compiler, pkg-config, libcurl ≥ 7.85 and cJSON:

```sh
sudo apt install build-essential cmake pkg-config libcurl4-openssl-dev libcjson-dev   # Debian/Ubuntu
make                 # build/telemetry-agent
make test            # unit tests
sudo make install    # binary, systemd unit, /etc/telemetry-agent/agent.conf
```

| Installed file | Purpose |
|---|---|
| `/usr/local/bin/telemetry-agent` | the agent |
| `/usr/local/lib/systemd/system/telemetry-agent.service` | systemd unit |
| `/etc/telemetry-agent/agent.conf` | config (mode 600, never overwritten) |

`sudo make uninstall` removes them.

## Configure and run

1. Register a device on the dashboard and copy its API key.
2. Edit `/etc/telemetry-agent/agent.conf`:

   ```ini
   server_url = http://192.168.1.10:8080
   api_key = tlm_...
   mode = adaptive              # or fixed
   fixed_interval = 15          # seconds
   adaptive_intervals = 20, 10, 5
   upload_interval = 60
   ```

   All keys with defaults are in [`packaging/agent.conf.example`](packaging/agent.conf.example).
3. Start it:

   ```sh
   sudo systemctl daemon-reload
   sudo systemctl enable --now telemetry-agent    # also starts on every boot
   journalctl -u telemetry-agent -f
   ```

After editing the config run `sudo systemctl restart telemetry-agent`; this
finishes the current run and starts a new one. A config error is logged with
its line number and exits with code 2, which systemd does not restart. Crashes
are restarted after 10 s.

The service runs as a throwaway unprivileged user (`DynamicUser`) in a
read-only sandbox; systemd hands it the root-only config through
`LoadCredential`. For a manual test run: `build/telemetry-agent ./agent.conf`.

## Limitations

- Samples wait in memory only; a crash or power loss loses those not yet uploaded.
- Uploads run between samples, so a slow or unreachable server delays the next sample.
- Only a systemd unit is provided; on other init systems run
  `telemetry-agent /etc/telemetry-agent/agent.conf` from your own service script.
