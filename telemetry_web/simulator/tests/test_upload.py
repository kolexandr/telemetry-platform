import json
import threading
import unittest
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

from telemetry_sim.client import ApiClient, ApiError
from telemetry_sim.retry import RetriesExhausted
from telemetry_sim.runner import RunSettings, simulate
from telemetry_sim.workload import Workload, WorkloadSettings

START = datetime(2026, 12, 10, 8, 0, tzinfo=timezone.utc)


class FakeBackend(BaseHTTPRequestHandler):
    """Implements the duplicate semantics of docs/api.md and can fail requests on demand."""

    def do_POST(self):
        server = self.server
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        server.requests.append((self.path, body))
        if server.fail_next > 0:
            server.fail_next -= 1
            return self._reply(503, {"status": 503})
        if self.path.endswith("/samples"):
            if server.reject_samples:
                return self._reply(400, {"status": 400})
            numbers = [s["sequenceNumber"] for s in body["samples"]]
            new = [n for n in numbers if n not in server.stored]
            server.stored.update(new)
            return self._reply(200, {"inserted": len(new), "duplicates": len(numbers) - len(new),
                                     "receivedAt": "2026-12-10T09:00:00Z"})
        return self._reply(201 if self.path == "/api/v1/ingest/runs" else 200, {})

    def _reply(self, status, body):
        data = json.dumps(body).encode()
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


class UploadTest(unittest.TestCase):
    def setUp(self):
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), FakeBackend)
        self.server.requests, self.server.stored = [], set()
        self.server.fail_next, self.server.reject_samples = 0, False
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.client = ApiClient(f"http://127.0.0.1:{self.server.server_port}", "tlm_test", timeout=5)
        self.sleeps = []

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def run_sim(self, **overrides):
        settings = RunSettings(**{"mode": "fixed", "name": "t", "scenario": "random", "seed": 1, "time_scale": 0,
                                  "upload_interval_s": 60, "max_batch_samples": 500, **overrides})
        workload = Workload(WorkloadSettings(duration_s=600))
        return simulate(self.client, workload, settings, START, log=lambda _: None, sleep=self.sleeps.append)

    def sample_uploads(self):
        return [[s["sequenceNumber"] for s in body["samples"]]
                for path, body in self.server.requests if path.endswith("/samples")]

    def test_uploads_every_sample_once_in_batches(self):
        _, uploader = self.run_sim(max_batch_samples=3)
        uploads = self.sample_uploads()
        self.assertTrue(all(len(batch) <= 3 for batch in uploads))
        self.assertEqual(sorted(n for batch in uploads for n in batch), list(range(40)))
        self.assertEqual((uploader.inserted, uploader.duplicates), (40, 0))
        self.assertTrue(self.server.requests[-1][0].endswith("/finish"))
        self.assertEqual(self.server.requests[-1][1]["endedAt"][:16], "2026-12-10T08:09")

    def test_retries_resend_identical_sequence_numbers(self):
        self.server.fail_next = 3
        _, uploader = self.run_sim()
        create_attempts = [body["id"] for path, body in self.server.requests if path == "/api/v1/ingest/runs"]
        self.assertEqual(len(set(create_attempts)), 1)
        self.assertEqual(len(create_attempts), 4)
        self.assertEqual(self.sleeps[:3], [0.5, 1.0, 2.0])
        self.assertEqual(uploader.inserted, 40)

    def test_failed_batch_is_kept_for_next_upload(self):
        self.server.fail_next = 0
        settings = dict(retry_attempts=1)
        original = self.client.upload_samples
        calls = {"n": 0}

        def flaky(run_id, samples):
            calls["n"] += 1
            if calls["n"] == 1:
                raise ApiError(503, "busy")
            return original(run_id, samples)

        self.client.upload_samples = flaky
        _, uploader = self.run_sim(**settings)
        uploads = self.sample_uploads()
        self.assertEqual(uploads[0][:4], [0, 1, 2, 3])
        self.assertEqual(uploader.inserted, 40)

    def test_resend_flag_creates_reported_duplicates(self):
        _, uploader = self.run_sim(resend_every=2, max_batch_samples=5)
        uploads = self.sample_uploads()
        self.assertGreater(len(uploads), len(set(map(tuple, uploads))))
        self.assertEqual(uploader.inserted, 40)
        self.assertGreater(uploader.duplicates, 0)

    def test_client_errors_are_not_retried(self):
        self.server.reject_samples = True
        with self.assertRaises(ApiError):
            self.run_sim(retry_attempts=5)
        self.assertEqual(len(self.sample_uploads()), 1)

    def test_gives_up_after_configured_attempts(self):
        self.server.fail_next = 100
        with self.assertRaises(RetriesExhausted):
            self.run_sim(retry_attempts=2)
        self.assertEqual(len(self.server.requests), 2)


if __name__ == "__main__":
    unittest.main()
