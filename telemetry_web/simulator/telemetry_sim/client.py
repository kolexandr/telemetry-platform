import http.cookiejar
import json
import urllib.error
import urllib.parse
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
        return _open(urllib.request.urlopen, request, self.timeout)


class UserSession:
    def __init__(self, base_url, timeout=10.0):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.cookies = http.cookiejar.CookieJar()
        self._opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.cookies))

    def login(self, email, password):
        form = urllib.parse.urlencode({"email": email, "password": password}).encode()
        return self._send("POST", "/api/v1/auth/login", form, "application/x-www-form-urlencoded")[1]

    def register_device(self, name, hostname=None):
        body = json.dumps({"name": name, "hostname": hostname, "description": "simulator"}).encode()
        return self._send("POST", "/api/v1/devices", body, "application/json")

    def _csrf_token(self):
        token = self._cookie("XSRF-TOKEN")
        if token is None:
            self._send("GET", "/api/v1/auth/csrf")
            token = self._cookie("XSRF-TOKEN")
        if token is None:
            raise ApiError(0, "the server did not set an XSRF-TOKEN cookie")
        return token

    def _cookie(self, name):
        return next((c.value for c in self.cookies if c.name == name), None)

    def _send(self, method, path, data=None, content_type=None):
        headers = {"Accept": "application/json"}
        if content_type:
            headers["Content-Type"] = content_type
        if method != "GET":
            headers["X-XSRF-TOKEN"] = self._csrf_token()
        request = urllib.request.Request(self.base_url + path, data=data, method=method, headers=headers)
        return _open(self._opener.open, request, self.timeout)


def _open(opener, request, timeout):
    try:
        with opener(request, timeout=timeout) as response:
            return response.status, json.loads(response.read() or b"null")
    except urllib.error.HTTPError as error:
        raise ApiError(error.code, error.read().decode(errors="replace")) from None
