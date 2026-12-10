# Telemetry agent

Collects CPU, memory, uptime and network counters on a Linux device and
uploads them to the telemetry web platform (`telemetry_web/docs/api.md`).
It runs as a systemd service and reads its settings from a config file.

## Build and install

Needs CMake ≥ 3.21, a C compiler, pkg-config and the development packages
for libcurl and cJSON (Debian/Ubuntu: `libcurl4-openssl-dev libcjson-dev`).

```sh
make                 # build into build/
make test            # unit tests
sudo make install    # /usr/local/bin/telemetry-agent, the systemd unit, /etc/telemetry-agent/
```

`make install` creates `/etc/telemetry-agent/agent.conf` (mode 600) from
`agent.conf.example` unless it already exists.

## Run

1. On the dashboard, register a device and copy its API key.
2. Edit `/etc/telemetry-agent/agent.conf`: set `server_url`, `api_key` and `mode`.
3. Start it:

```sh
sudo systemctl daemon-reload
sudo systemctl enable --now telemetry-agent
systemctl status telemetry-agent
journalctl -u telemetry-agent -f
```

After changing the config, `sudo systemctl restart telemetry-agent`. Each
start is a new run on the dashboard; stopping the service uploads what is
left and marks the run finished.

The service runs as an unprivileged throwaway user (`DynamicUser`) inside a
read-only sandbox. systemd passes it the config file as a credential
(`LoadCredential`), so the file itself stays readable by root only. A bad
config exits with code 2, which stops systemd from restarting it in a loop.

For a manual run without installing: `build/telemetry-agent path/to/agent.conf`.

## What it sends

- One run per start: a random UUID, mode, the sampling configuration and the
  start time (`POST /api/v1/ingest/runs`), and `finish` on SIGTERM.
- Every sample: `sequenceNumber`, `measuredAt` (UTC), `elapsedMs` and
  `intervalMs` from the monotonic clock, CPU usage averaged over the time
  since the previous sample, memory total/free/available in bytes
  (`/proc/meminfo`), uptime, and `rx`/`tx` byte counters of every interface in
  `/sys/class/net` except loopback (or only those listed in `interfaces`).
- A reading that fails is sent as `null` (CPU) or the sample is skipped
  (memory, uptime); it is never replaced by an old value.

Samples wait in a memory buffer (`max_buffered_samples`, oldest dropped
first) and are uploaded every `upload_interval` seconds in batches of up to
`max_batch_samples`. Network errors, timeouts, `429` and `5xx` are retried
with backoff from 5 s up to 5 minutes, always with the same sequence numbers,
so the server never stores a sample twice. A `404` creates the run again. A
batch the server rejects as invalid (`400`) is logged and dropped. Samples
still buffered when the service stops are lost.

## Adaptive mode

Starts at the slowest of `adaptive_intervals` (default 20, 10, 5 s). A rise of
at least `cpu_rise_threshold` / `memory_rise_threshold` percentage points
since the previous sample in CPU usage or used memory (`total − available`)
moves one step faster; any other sample moves one step slower.
