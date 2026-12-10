import base64
import json
import urllib.error
import urllib.request


class ApiError(Exception):
    def __init__(self, status, body):
        super().__init__(f"HTTP {status}: {body}")
        self.status = status
        self.body = body


class ApiClient:
    def __init__(self, base_url, api_key=None, timeout=10.0):
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        self.timeout = timeout

    def register_device(self, name, username, password, hostname=None):
        token = base64.b64encode(f"{username}:{password}".encode()).decode()
        return self._post("/api/v1/devices", {"name": name, "hostname": hostname, "description": "simulator"},
                          f"Basic {token}")

    def create_run(self, run):
        return self._post("/api/v1/ingest/runs", run, self._bearer())

    def upload_samples(self, run_id, samples):
        return self._post(f"/api/v1/ingest/runs/{run_id}/samples", {"samples": samples}, self._bearer())

    def finish_run(self, run_id, ended_at):
        return self._post(f"/api/v1/ingest/runs/{run_id}/finish", {"endedAt": ended_at}, self._bearer())

    def _bearer(self):
        if not self.api_key:
            raise ValueError("an API key is required (--api-key or TELEMETRY_API_KEY)")
        return f"Bearer {self.api_key}"

    def _post(self, path, body, authorization):
        request = urllib.request.Request(
            self.base_url + path,
            data=json.dumps(body).encode(),
            method="POST",
            headers={"Content-Type": "application/json", "Authorization": authorization},
        )
        try:
            with urllib.request.urlopen(request, timeout=self.timeout) as response:
                return response.status, json.loads(response.read() or b"null")
        except urllib.error.HTTPError as error:
            raise ApiError(error.code, error.read().decode(errors="replace")) from None
