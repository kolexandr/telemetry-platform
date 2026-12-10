import time
import uuid
from dataclasses import dataclass
from datetime import timedelta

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
    client.create_run(run)
    log(f"run {run_id} ({settings.mode}) started at {run['startedAt']}")

    buffer, next_upload_ms, last_elapsed, total = [], settings.upload_interval_s * 1000, 0, 0
    for sample in generate_samples(settings.mode, workload, started_at, settings.seed):
        if settings.time_scale > 0:
            sleep((sample["elapsedMs"] - last_elapsed) / 1000 / settings.time_scale)
        last_elapsed = sample["elapsedMs"]
        if sample["elapsedMs"] >= next_upload_ms and buffer:
            total += _upload(client, run_id, buffer, log)
            buffer = []
            next_upload_ms += settings.upload_interval_s * 1000
        buffer.append(sample)
    if buffer:
        total += _upload(client, run_id, buffer, log)

    ended_at = format_time(started_at + timedelta(milliseconds=last_elapsed))
    client.finish_run(run_id, ended_at)
    log(f"run {run_id} finished: {total} samples stored")
    return run_id


def _upload(client, run_id, samples, log):
    _, body = client.upload_samples(run_id, samples)
    log(f"uploaded {len(samples)} samples: {body['inserted']} inserted, {body['duplicates']} duplicates")
    return body["inserted"]
