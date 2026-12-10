import socket
import urllib.error

from telemetry_sim.client import ApiError


class RetriesExhausted(Exception):
    pass


def is_retryable(error):
    if isinstance(error, ApiError):
        return error.status >= 500 or error.status == 429
    return isinstance(error, (urllib.error.URLError, socket.timeout, ConnectionError, TimeoutError))


def with_retries(call, attempts, sleep, log, base_delay_s=0.5, max_delay_s=30.0):
    """Repeats an idempotent request with exponential backoff; the caller must resend identical data."""
    delay = base_delay_s
    for attempt in range(1, attempts + 1):
        try:
            return call()
        except Exception as error:
            if not is_retryable(error):
                raise
            if attempt == attempts:
                raise RetriesExhausted(f"gave up after {attempts} attempts: {error}") from error
            log(f"attempt {attempt} failed ({error}); retrying in {delay:.1f} s")
            sleep(delay)
            delay = min(delay * 2, max_delay_s)
