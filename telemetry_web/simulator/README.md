# Telemetry simulator

Simulated Linux device that uses the backend API exactly as the real agent
will (`docs/api.md`). Python 3.10+, standard library only.

Run from `telemetry_web/simulator/`:

```sh
python3 -m telemetry_sim register lab-sim          # needs OPERATOR_USERNAME / OPERATOR_PASSWORD
export TELEMETRY_API_KEY=tlm_...                    # printed by the command above
python3 -m unittest discover -s tests               # tests
```

Settings come from arguments or environment variables: `TELEMETRY_BASE_URL`
(default `http://localhost:8080`) and `TELEMETRY_API_KEY`.
