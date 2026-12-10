import time
import uuid
from dataclasses import dataclass
from datetime import timedelta

from telemetry_sim.retry import RetriesExhausted, with_retries
from telemetry_sim.sampler import format_time, generate_samples, run_config


@dataclass
class RunSettings:
    mode: str
    name: str
    scenario: str
    seed: int
    time_scale: float
    upload_interval_s: int
    max_batch_samples: int
    retry_attempts: int = 5
    resend_every: int = 0


class Uploader:
    def __init__(self, client, run_id, settings, log, sleep):
        self.client = client
        self.run_id = run_id
        self.settings = settings
        self.log = log
        self.sleep = sleep
        self.pending = []
        self.batches = 0
        self.inserted = 0
        self.duplicates = 0

    def add(self, sample):
        self.pending.append(sample)

    def flush(self, final=False):
        """Sends pending samples in batches; samples whose batch failed stay pending for the next flush."""
        size = self.settings.max_batch_samples
        while self.pending:
            batch = self.pending[:size]
            try:
                self._send(batch)
            except RetriesExhausted as error:
                if final:
                    raise
                self.log(f"{error}; keeping {len(self.pending)} samples for the next upload")
                return
            del self.pending[:len(batch)]
            self.batches += 1
            if self.settings.resend_every and self.batches % self.settings.resend_every == 0:
                self.log(f"deliberately resending batch {self.batches}")
                self._send(batch)

    def _send(self, batch):
        _, body = with_retries(lambda: self.client.upload_samples(self.run_id, batch),
                               self.settings.retry_attempts, self.sleep, self.log)
        self.inserted += body["inserted"]
        self.duplicates += body["duplicates"]
        self.log(f"uploaded {len(batch)} samples (seq {batch[0]['sequenceNumber']}-{batch[-1]['sequenceNumber']}): "
                 f"{body['inserted']} inserted, {body['duplicates']} duplicates")


def simulate(client, workload, settings, started_at, log=print, sleep=time.sleep):
    run_id = str(uuid.uuid4())
    run = {
        "id": run_id,
        "name": settings.name,
        "mode": settings.mode,
        "scenario": settings.scenario,
        "config": run_config(settings.mode, settings.upload_interval_s * 1000, settings.max_batch_samples),
        "agentVersion": "simulator",
        "startedAt": format_time(started_at),
        "notes": f"seed={settings.seed} timeScale={settings.time_scale}",
    }
    with_retries(lambda: client.create_run(run), settings.retry_attempts, sleep, log)
    log(f"run {run_id} ({settings.mode}) started at {run['startedAt']}")

    uploader = Uploader(client, run_id, settings, log, sleep)
    upload_every_ms = settings.upload_interval_s * 1000
    next_upload_ms, last_elapsed = upload_every_ms, 0
    for sample in generate_samples(settings.mode, workload, started_at, settings.seed):
        if settings.time_scale > 0:
            sleep((sample["elapsedMs"] - last_elapsed) / 1000 / settings.time_scale)
        last_elapsed = sample["elapsedMs"]
        if sample["elapsedMs"] >= next_upload_ms:
            uploader.flush()
            while next_upload_ms <= sample["elapsedMs"]:
                next_upload_ms += upload_every_ms
        uploader.add(sample)
    uploader.flush(final=True)

    ended_at = format_time(started_at + timedelta(milliseconds=last_elapsed))
    with_retries(lambda: client.finish_run(run_id, ended_at), settings.retry_attempts, sleep, log)
    log(f"run {run_id} finished: {uploader.inserted} inserted, {uploader.duplicates} duplicates "
        f"in {uploader.batches} batches")
    return run_id, uploader
