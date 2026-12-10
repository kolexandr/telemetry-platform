# API v1 contract

The backend, frontend client and simulator are built against this document.
Change it in the same commit as any API change. Metric meanings are defined
in [metrics.md](metrics.md).

## Conventions

- Base path: `/api/v1`.
- JSON fields are camelCase; database columns are snake_case.
- Timestamps: ISO 8601 with an explicit offset, always UTC on output
  (`2026-12-10T08:15:30.250Z`). Inputs with another offset are converted to UTC.
  Timestamps are stored with microsecond precision; finer digits are truncated
  on input (retries compare the truncated value).
- Units: bytes, milliseconds, percent (0–100). Field names carry the unit
  (`…Bytes`, `…Ms`, `…Pct`, `uptimeSeconds`).
- Missing measurements are `null` and are never replaced by 0. Optional
  fields are always present in responses, with `null` when empty.
- IDs: devices and runs are UUIDs (lower-case, hyphenated).
- Request bodies are `application/json`. Errors are
  `application/problem+json` (see [Errors](#errors)).
- The running backend serves OpenAPI at `/v3/api-docs` and Swagger UI at
  `/swagger-ui` (both public). This document stays the reference contract.

## Authentication

| Endpoints | Credential |
|---|---|
| `/api/v1/ingest/**` | Device API key: `Authorization: Bearer <apiKey>` |
| `/api/v1/auth/register`, `/api/v1/auth/login`, `GET /api/v1/auth/csrf` | None (CSRF token still required on POST) |
| All other `/api/v1/**` | User session: `JSESSIONID` cookie from logging in |

- An API key is shown once, when the device is created. The backend stores
  only its SHA-256 hash (`devices.api_key_hash`) and compares hashes in
  constant time.
- Key format: `tlm_` followed by 43 base64url characters (32 random bytes).
- The device identity comes only from the API key. Request bodies never
  contain a `deviceId`, and one would be ignored.
- A run that belongs to another device is reported as `404`, so other
  devices' run IDs are not revealed.
- Passwords and device keys are never exposed through `VITE_*` variables.

### User accounts and sessions

- Anyone can register with an email and a password. Emails are stored
  trimmed and lower-case and are unique; passwords are 8–72 characters
  (at most 72 bytes in UTF-8, the BCrypt limit) and stored as BCrypt hashes.
- Logging in creates a server-side session. The browser keeps it in the
  `JSESSIONID` cookie (`HttpOnly`, `SameSite=Lax`, `Secure` in the `prod`
  profile; 8 h idle timeout). The session ID changes on every login.
  Sessions are kept in memory, so a backend restart logs everyone out.
- **CSRF:** every `POST` outside `/api/v1/ingest/**`, including register and
  login, must send the value of the `XSRF-TOKEN` cookie in the
  `X-XSRF-TOKEN` header. `GET /api/v1/auth/csrf` sets the cookie when it is
  missing (it is also replaced after login and cleared on logout). Missing
  or wrong token: `403`.
- Each device belongs to the user who registered it. Devices, runs,
  samples, series and summaries of other users' devices are reported as
  `404`, as if they did not exist.
- Devices registered before accounts existed are assigned to the first
  account that registers.

---

## Account endpoints

### `POST /api/v1/auth/register`

Request: `{ "email": "ada@example.com", "password": "at least 8 chars" }`.
Response `201 Created` with `{ "id": "…", "email": "ada@example.com" }`.
`400` for an invalid email or password, `409` if the email is taken. It does
not log in.

### `POST /api/v1/auth/login`

Form body (`application/x-www-form-urlencoded`): `email`, `password`.
Response `200` with the user object and a new `JSESSIONID` cookie; `401`
with `"detail": "Invalid email or password"` for an unknown email or a
wrong password alike.

### `POST /api/v1/auth/logout`

Ends the session. Response `204`.

### `GET /api/v1/auth/me`

The logged-in user, or `401`.

### `GET /api/v1/auth/csrf`

Response `204` with the `XSRF-TOKEN` cookie.

Example with curl:

```sh
jar=$(mktemp)
curl -s -c "$jar" -b "$jar" localhost:8080/api/v1/auth/csrf
token() { awk '$6 == "XSRF-TOKEN" { print $7 }' "$jar"; }
curl -s -c "$jar" -b "$jar" -H "X-XSRF-TOKEN: $(token)" \
  --data-urlencode email=ada@example.com --data-urlencode 'password=…' localhost:8080/api/v1/auth/login
curl -s -c "$jar" -b "$jar" localhost:8080/api/v1/auth/csrf
curl -s -c "$jar" -b "$jar" -H "X-XSRF-TOKEN: $(token)" -H 'Content-Type: application/json' \
  -d '{"name":"rpi-lab"}' localhost:8080/api/v1/devices
```

---

## Shared objects

### RunConfig (version 1)

Stored as JSONB in `collection_runs.config`. Immutable after the run is
created.

```json
{
  "version": 1,
  "fixedIntervalMs": 15000,
  "adaptive": null,
  "uploadIntervalMs": 60000,
  "maxBatchSamples": 500
}
```

```json
{
  "version": 1,
  "fixedIntervalMs": null,
  "adaptive": {
    "intervalsMs": [20000, 10000, 5000],
    "initialIntervalMs": 20000,
    "cpuRiseThresholdPct": 20.0,
    "memoryRiseThresholdPct": 20.0
  },
  "uploadIntervalMs": 60000,
  "maxBatchSamples": 500
}
```

Validation:

- `version` must be `1`.
- `mode = fixed` requires `fixedIntervalMs > 0` and `adaptive = null`.
- `mode = adaptive` requires `fixedIntervalMs = null` and `adaptive` with
  `intervalsMs` non-empty, all values > 0 in strictly descending order, and
  `initialIntervalMs` one of `intervalsMs`. Thresholds, when present, are
  > 0 and ≤ 100.
- `uploadIntervalMs > 0`, and `1 ≤ maxBatchSamples ≤ 500`.

### Device

```json
{
  "id": "6f1c0c2e-3f5e-4a52-9a3e-2f7f1d4b8e11",
  "name": "raspberry-pi-lab",
  "hostname": "rpi4",
  "description": "Raspberry Pi 4, 2 GB",
  "createdAt": "2026-12-10T08:00:00Z",
  "lastReceivedAt": "2026-12-10T08:15:31.004Z"
}
```

### Run

```json
{
  "id": "0b8e5e1a-8a77-4c55-bb0b-0ef3c2a4f6d0",
  "deviceId": "6f1c0c2e-3f5e-4a52-9a3e-2f7f1d4b8e11",
  "name": "adaptive idle→stress",
  "mode": "adaptive",
  "scenario": "idle-stress-idle",
  "config": { "version": 1, "...": "..." },
  "agentVersion": "0.3.0",
  "startedAt": "2026-12-10T08:00:05Z",
  "endedAt": null,
  "notes": null
}
```

`mode` is `"fixed"` or `"adaptive"`.

### Sample (input)

```json
{
  "sequenceNumber": 42,
  "measuredAt": "2026-12-10T08:10:35.120Z",
  "elapsedMs": 630015,
  "intervalMs": 15002,
  "cpuUsagePct": 12.5,
  "memoryTotalBytes": 2063597568,
  "memoryFreeBytes": 412090368,
  "memoryAvailableBytes": null,
  "uptimeSeconds": 86400,
  "interfaces": [
    { "name": "eth0", "rxBytes": 123456789, "txBytes": 9876543 }
  ]
}
```

| Field | Required | Rule |
|---|---|---|
| `sequenceNumber` | yes | ≥ 0, unique within the run |
| `measuredAt` | yes | timestamp with offset |
| `elapsedMs` | yes | ≥ 0 |
| `intervalMs` | no | > 0 when present; null only for the first sample |
| `cpuUsagePct` | no | 0–100 |
| `memoryTotalBytes` | yes | ≥ 0 |
| `memoryFreeBytes` | yes | 0 ≤ value ≤ total |
| `memoryAvailableBytes` | no | 0 ≤ value ≤ total |
| `uptimeSeconds` | yes | ≥ 0 |
| `interfaces` | yes | array, 0–64 items, unique `name` within the sample |
| `interfaces[].name` | yes | 1–64 characters |
| `interfaces[].rxBytes`, `txBytes` | yes | ≥ 0 |

### Sample (output)

The same fields as the input, plus `receivedAt`.

---

## Device-authenticated endpoints

### `POST /api/v1/ingest/runs` — create a run

The **device generates the run ID** (a random UUID) so that creating a run
can be retried safely.

Request:

```json
{
  "id": "0b8e5e1a-8a77-4c55-bb0b-0ef3c2a4f6d0",
  "name": "adaptive idle→stress",
  "mode": "adaptive",
  "scenario": "idle-stress-idle",
  "config": { "version": 1, "...": "..." },
  "agentVersion": "0.3.0",
  "startedAt": "2026-12-10T08:00:05Z",
  "notes": null
}
```

Required: `id`, `name`, `mode`, `config`, `startedAt`.

Responses:

| Status | When |
|---|---|
| `201 Created` + `Run` | New run created. `Location: /api/v1/runs/{id}` |
| `200 OK` + `Run` | **Retry**: a run with this ID already exists for this device with the same `mode`, `config` and `startedAt`. Nothing changes. |
| `409 Conflict` | The ID exists with a different `mode`, `config` or `startedAt`, or belongs to another device. |
| `400` | Validation failed, including an invalid `config`. |

A collector restart creates a new run with a new ID. Mode and config never
change on an existing run.

### `POST /api/v1/ingest/runs/{runId}/samples` — upload a batch

Request:

```json
{ "samples": [ { "sequenceNumber": 42, "...": "..." } ] }
```

Limits: 1–500 samples per request, and at most 1 MiB of request body
(`413` otherwise).

Processing:

1. The whole batch is validated first. If any sample is invalid, nothing is
   stored and `400` lists every error (field paths such as
   `samples[3].cpuUsagePct`). Duplicate `sequenceNumber` values within one
   batch are a validation error.
2. Samples and their interface readings are stored in one transaction with
   `ON CONFLICT (run_id, sequence_number) DO NOTHING`.
3. A sample whose `(runId, sequenceNumber)` already exists counts as a
   duplicate and is **not** compared or overwritten. Stored samples are
   immutable.
4. `received_at` is set by the server, once per batch. The device's
   `lastReceivedAt` is updated.

Batches may arrive late or out of order, and uploads to a finished run are
accepted (they may have been buffered). Concurrent submissions of the same
batch never cause a server error: one inserts, the other reports duplicates.

Response `200 OK`:

```json
{ "inserted": 37, "duplicates": 3, "receivedAt": "2026-12-10T08:11:00.004Z" }
```

| Status | When |
|---|---|
| `200` | Batch processed (even if everything was a duplicate). |
| `400` | Validation failed; nothing stored. |
| `401` | API key missing or invalid. |
| `404` | Run does not exist or belongs to another device. |
| `413` | Body larger than 1 MiB. |

**Retry rule for devices:** on a timeout, `5xx` or network error, resend
the *same* samples with the same sequence numbers. Do not resend on `400`
or `404`.

### `POST /api/v1/ingest/runs/{runId}/finish` — end a run

Request: `{ "endedAt": "2026-12-10T09:00:05Z" }`. `endedAt` must be ≥ `startedAt`.

| Status | When |
|---|---|
| `200` + `Run` | Run finished, or already finished with the same `endedAt` (a retry). |
| `409` | Already finished with a different `endedAt`. |
| `400` / `401` / `404` | As above. |

---

## User endpoints

All of these need a logged-in session and only see the user's own devices.

### `POST /api/v1/devices` — register a device

Request: `{ "name": "raspberry-pi-lab", "hostname": "rpi4", "description": null }`
(`name` required, 1–100 characters).

Response `201 Created`:

```json
{ "device": { "id": "…", "name": "raspberry-pi-lab", "...": "..." },
  "apiKey": "tlm_Zx3…" }
```

This is the only time the API key is returned. Retrying creates another
device.

### `GET /api/v1/devices?page=0&size=50`

Ordered by `name`, then `id`. `size` defaults to 50 (maximum 100).
Returns a [page](#offset-pages) of `Device`.

### `GET /api/v1/devices/{deviceId}`

Returns a `Device`, or `404`.

### `GET /api/v1/devices/{deviceId}/runs?page=0&size=50`

Ordered by `startedAt` descending, then `id`. Returns a page of `Run`.

### `GET /api/v1/devices/{deviceId}/latest`

The device's most recent sample: greatest `measuredAt` across all its runs,
with ties broken by `receivedAt` then `id`.

```json
{ "runId": "…", "sample": { "sequenceNumber": 812, "...": "..." } }
```

`sample` (and `runId`) are `null` when the device has no samples.

### `GET /api/v1/runs/{runId}`

Returns a `Run`, or `404`.

### `GET /api/v1/runs/{runId}/samples` — raw history

Query parameters:

| Param | Default | Rule |
|---|---|---|
| `afterSequence` | none | cursor: return samples with `sequenceNumber` greater than this |
| `limit` | 500 | 1–1000 |
| `from`, `to` | none | optional `measuredAt` filter, `from` ≤ t < `to` |

Ordered by `sequenceNumber` ascending (collection order), regardless of
upload order.

```json
{ "items": [ { "sequenceNumber": 0, "...": "..." } ], "nextAfterSequence": 499 }
```

`nextAfterSequence` is `null` on the last page.

### `GET /api/v1/runs/{runId}/series` — chart data

| Param | Default | Rule |
|---|---|---|
| `metric` | required | see the table below |
| `interface` | none | required for `rxRate` and `txRate` |
| `axis` | `time` | `time` (buckets over `measuredAt`) or `elapsed` (buckets over `elapsedMs`, for aligning runs) |
| `from`, `to` | whole run | range on the chosen axis: timestamps for `time`, milliseconds for `elapsed` |
| `maxPoints` | 2000 | 10–2000 |

| `metric` | Unit |
|---|---|
| `cpuUsagePct` | percent |
| `memoryUsedPct` | percent |
| `memoryUsedBytes` | bytes |
| `memoryFreeBytes` | bytes |
| `memoryAvailableBytes` | bytes |
| `rxRate` | bytes/s |
| `txRate` | bytes/s |

Response:

```json
{
  "metric": "memoryUsedPct",
  "unit": "percent",
  "interface": null,
  "axis": "time",
  "bucketMs": 30000,
  "memoryBasis": "free",
  "points": [
    { "t": "2026-12-10T08:00:00Z", "elapsedMs": null, "avg": 41.2, "min": 40.9, "max": 42.0, "count": 2 },
    { "t": "2026-12-10T08:00:30Z", "elapsedMs": null, "avg": null, "min": null, "max": null, "count": 0 }
  ]
}
```

- With `axis=time` each point carries `t` and `elapsedMs = null`; with
  `axis=elapsed` it carries `elapsedMs` and `t = null`.
- Without `from`/`to` the range runs from the first to the last sample
  (inclusive). An empty run returns `points: []`.
- `bucketMs` is `null` when the range holds no more than `maxPoints` samples.
  Then each point is one raw sample (`avg = min = max = value`, `count = 1`).
- Otherwise each point is a bucket starting at `t` (or `elapsedMs`), with a
  time-weighted `avg` and with gaps as `null`, as defined in
  [metrics.md](metrics.md#aggregation-of-irregular-samples).
- `memoryBasis` is `"available"` if any sample in the run has available
  memory (samples without it are then gaps), otherwise `"free"`, which means
  "used memory (incl. cache/buffers)". It is `null` for other metrics.
- Never more than `maxPoints` points.

### `GET /api/v1/runs/{runId}/summary`

```json
{
  "runId": "…",
  "mode": "adaptive",
  "sampleCount": 812,
  "firstMeasuredAt": "2026-12-10T08:00:05Z",
  "lastMeasuredAt": "2026-12-10T09:00:01Z",
  "durationMs": 3596000,
  "samplesPerHour": 812.9,
  "intervalMs": { "min": 4998, "median": 5001, "mean": 4432.7, "max": 20004 },
  "timeAtIntervalMs": [
    { "intervalMs": 20000, "sampleCount": 90, "totalMs": 1800120 },
    { "intervalMs": 5000, "sampleCount": 400, "totalMs": 2000400 }
  ],
  "cpuUsagePct": { "avg": 23.4, "min": 0.5, "max": 98.0 },
  "memoryUsedPct": { "avg": 55.1, "min": 40.2, "max": 81.7, "basis": "free" },
  "network": [ { "interface": "eth0", "rxBytes": 1048576, "txBytes": 524288 } ],
  "uploadDelayMs": { "median": 31000, "max": 65000 }
}
```

- `avg` values are time-weighted. `durationMs` is the last `elapsedMs`
  minus the first.
- `network` totals are sums of the counter increases between consecutive
  samples. Decreases (resets) are skipped.
- `timeAtIntervalMs` assigns every sample's actual `intervalMs` to the
  nearest configured interval (`adaptive.intervalsMs`, or `fixedIntervalMs`)
  and reports the number of samples and the summed interval time per
  configured interval, largest interval first.
- Statistics with no data are `null`.

A fixed-versus-adaptive comparison combines two summaries with `series`
requests using `axis=elapsed`.

---

## Shared response formats

### Offset pages

```json
{ "items": [], "page": 0, "size": 50, "totalItems": 3, "totalPages": 1 }
```

### Errors

[RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) problem details:

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Batch validation failed",
  "instance": "/api/v1/ingest/runs/0b8e…/samples",
  "errors": [
    { "field": "samples[3].cpuUsagePct", "message": "must be between 0 and 100" }
  ]
}
```

`errors` is present only for validation failures. Server errors never
include stack traces or SQL.

---

## Open decisions

These were chosen as defaults while writing this contract. Change them here
before implementing if needed.

1. **User authentication** uses accounts in the application database with
   server-side sessions (Phase 12). It replaced a single HTTP Basic operator
   account from environment variables. Not implemented: email verification,
   password reset and login rate limiting.
2. **Run IDs are generated by the device**, so creating a run can be
   retried without an extra column.
3. **Duplicate samples are not compared.** A retry with different values
   for an existing sequence number is silently counted as a duplicate.
4. **Payload size is not stored**, so `summary` cannot report uploaded
   bytes. If the thesis needs that number, add a column to record request
   sizes per batch in a later migration.
