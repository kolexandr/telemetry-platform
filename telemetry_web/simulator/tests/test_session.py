import io
import json
import threading
import unittest
import urllib.parse
from contextlib import redirect_stderr, redirect_stdout
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from telemetry_sim import cli
from telemetry_sim.client import ApiError, UserSession


class FakeAuthBackend(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path == "/api/v1/auth/csrf":
            self.server.csrf_requests += 1
            return self._reply(204, None, ["XSRF-TOKEN=tok-1; Path=/"])
        return self._reply(404, {"status": 404})

    def do_POST(self):
        body = self.rfile.read(int(self.headers.get("Content-Length", 0)))
        if self.headers.get("X-XSRF-TOKEN") != "tok-1" or "XSRF-TOKEN=tok-1" not in self.headers.get("Cookie", ""):
            return self._reply(403, {"status": 403})
        if self.path == "/api/v1/auth/login":
            form = urllib.parse.parse_qs(body.decode())
            if form != {"email": ["ada@example.com"], "password": ["right password"]}:
                return self._reply(401, {"status": 401, "detail": "Invalid email or password"})
            return self._reply(200, {"id": "u1", "email": "ada@example.com"}, ["JSESSIONID=s1; Path=/; HttpOnly"])
        if self.path == "/api/v1/devices":
            if "JSESSIONID=s1" not in self.headers.get("Cookie", ""):
                return self._reply(401, {"status": 401})
            device = json.loads(body)
            return self._reply(201, {"device": {"id": "d1", "name": device["name"]}, "apiKey": "tlm_new"})
        return self._reply(404, {"status": 404})

    def _reply(self, status, body, cookies=()):
        data = b"" if body is None else json.dumps(body).encode()
        self.send_response(status)
        for cookie in cookies:
            self.send_header("Set-Cookie", cookie)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


class UserSessionTest(unittest.TestCase):
    def setUp(self):
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), FakeAuthBackend)
        self.server.csrf_requests = 0
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.base_url = f"http://127.0.0.1:{self.server.server_port}"

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def test_logs_in_with_csrf_token_and_registers_device(self):
        session = UserSession(self.base_url, timeout=5)
        self.assertEqual(session.login("ada@example.com", "right password")["email"], "ada@example.com")
        status, body = session.register_device("lab-sim")
        self.assertEqual(status, 201)
        self.assertEqual(body["apiKey"], "tlm_new")
        self.assertEqual(self.server.csrf_requests, 1)

    def test_wrong_password_raises(self):
        with self.assertRaises(ApiError) as caught:
            UserSession(self.base_url, timeout=5).login("ada@example.com", "wrong")
        self.assertEqual(caught.exception.status, 401)

    def test_cli_register_prints_api_key(self):
        out, err = io.StringIO(), io.StringIO()
        with redirect_stdout(out), redirect_stderr(err):
            code = cli.main(["--base-url", self.base_url, "register", "lab-sim",
                             "--email", "ada@example.com", "--password", "right password"])
        self.assertEqual(code, 0)
        self.assertEqual(json.loads(out.getvalue())["apiKey"], "tlm_new")
        self.assertIn("export TELEMETRY_API_KEY=tlm_new", err.getvalue())


if __name__ == "__main__":
    unittest.main()
