# Telemetry simulator

Simulated Linux device that uses the backend API exactly as the real agent
will (`docs/api.md`). Python 3.10+, standard library only.

Run from `telemetry_web/simulator/`:

```sh
python3 -m telemetry_sim register lab-sim          # logs in with TELEMETRY_EMAIL / TELEMETRY_PASSWORD
export TELEMETRY_API_KEY=tlm_...                    # printed by the command above
python3 -m telemetry_sim generate --mode adaptive --duration 600 | head   # samples, no backend needed
python3 -m telemetry_sim run --mode fixed --scenario idle-stress-idle --seed 7
python3 -m telemetry_sim run --mode adaptive --scenario idle-stress-idle --seed 7
python3 -m unittest discover -s tests               # tests
```

- Runs with the same `--seed` and `--scenario` see the same workload, so a
  fixed and an adaptive run can be compared sample for sample.
- Fixed mode samples every 15 s. Adaptive mode follows the agent's rule
  (`telemetry_agent/src/adaptive.c`): a rise of at least 20 percentage points in
  CPU or used memory (`total - available`, or `total - free` when available
  memory is not reported) since the previous sample shortens the interval one
  step (20 → 10 → 5 s); without a rise it stays put while CPU is at least
  50 % and lengthens one step otherwise. Reaching 5 s needs two consecutive
  rises, which the
  `idle-stress-idle` scenario produces with an 80-point ramp over 32 s.
- `--time-scale 60` plays one simulated minute per real second; the default
  `0` does not wait. The run start is backdated so that no sample is measured
  after it is uploaded.
- Uploads happen every `--upload-interval` simulated seconds in batches of
  at most `--batch-size` samples. Timeouts, network errors, `429` and `5xx`
  are retried with exponential backoff (`--retries`), always with the same
  samples and sequence numbers; `4xx` responses are not retried. A batch that
  still fails stays buffered for the next upload.
- `--resend-every N` uploads every Nth batch twice; the backend reports those
  samples as duplicates and stores nothing twice.
- The workload has CPU random walk with spikes, increasing interface counters
  with occasional resets, and occasional missing CPU readings.
  `--without-available` reports no available memory, like the current agent.

Settings come from arguments or environment variables: `TELEMETRY_BASE_URL`
(default `http://localhost:8080`), `TELEMETRY_API_KEY`, and for `register` a
dashboard account in `TELEMETRY_EMAIL` / `TELEMETRY_PASSWORD` (`--email`,
`--password`).
