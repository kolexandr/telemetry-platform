import argparse
import json
import os
import sys

from telemetry_sim.client import ApiClient, ApiError, UserSession
from telemetry_sim.retry import RetriesExhausted
from telemetry_sim.runner import RunSettings, simulate
from telemetry_sim.sampler import default_start, generate_samples, run_config
from telemetry_sim.workload import Workload, WorkloadSettings


def build_parser():
    parser = argparse.ArgumentParser(prog="telemetry_sim", description="Simulated telemetry device for the web platform.")
    parser.add_argument("--base-url", default=os.environ.get("TELEMETRY_BASE_URL", "http://localhost:8080"),
                        help="backend URL (env TELEMETRY_BASE_URL)")
    parser.add_argument("--api-key", default=os.environ.get("TELEMETRY_API_KEY"),
                        help="device API key (env TELEMETRY_API_KEY)")
    commands = parser.add_subparsers(dest="command", required=True)

    register = commands.add_parser("register", help="log in to your account, register a device and print its API key")
    register.add_argument("name")
    register.add_argument("--hostname")
    register.add_argument("--email", default=os.environ.get("TELEMETRY_EMAIL"),
                          help="dashboard account email (env TELEMETRY_EMAIL)")
    register.add_argument("--password", default=os.environ.get("TELEMETRY_PASSWORD"),
                          help="dashboard account password (env TELEMETRY_PASSWORD)")

    for name, help_text in (("generate", "print generated samples as JSON lines without contacting the backend"),
                            ("run", "create a run, upload its samples and finish it")):
        command = commands.add_parser(name, help=help_text)
        add_workload_arguments(command)

    return parser


def add_workload_arguments(parser):
    parser.add_argument("--mode", choices=("fixed", "adaptive"), default="fixed")
    parser.add_argument("--duration", type=int, default=3600, help="simulated run length in seconds")
    parser.add_argument("--seed", type=int, default=1, help="same seed = same workload for fixed and adaptive runs")
    parser.add_argument("--scenario", choices=("random", "idle-stress-idle"), default="random")
    parser.add_argument("--spikes-per-hour", type=float, default=6.0)
    parser.add_argument("--without-available", action="store_true",
                        help="report no available memory, like the current agent (sysinfo only)")
    parser.add_argument("--time-scale", type=float, default=0.0,
                        help="simulated seconds per real second; 0 = no waiting (default)")
    parser.add_argument("--upload-interval", type=int, default=60, help="simulated seconds between uploads")
    parser.add_argument("--batch-size", type=int, default=500, help="maximum samples per request (1-500)")
    parser.add_argument("--name", help="run name (default: '<mode> <scenario> seed <seed>')")
    parser.add_argument("--retries", type=int, default=5, help="attempts per request before giving up")
    parser.add_argument("--resend-every", type=int, default=0, metavar="N",
                        help="deliberately upload every Nth batch twice to show duplicate handling")


def workload_from(args):
    return Workload(WorkloadSettings(duration_s=args.duration, seed=args.seed, scenario=args.scenario,
                                     spikes_per_hour=args.spikes_per_hour,
                                     with_available=not args.without_available))


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        if args.command == "register":
            return register(args)
        if args.command == "generate":
            return generate(args)
        if args.command == "run":
            return run(args)
    except (ApiError, RetriesExhausted) as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    return 2


def register(args):
    if not args.email or not args.password:
        print("error: account credentials are required (--email/--password or TELEMETRY_EMAIL/TELEMETRY_PASSWORD)",
              file=sys.stderr)
        return 2
    session = UserSession(args.base_url)
    session.login(args.email, args.password)
    _, body = session.register_device(args.name, args.hostname)
    print(json.dumps(body, indent=2))
    print(f"\nexport TELEMETRY_API_KEY={body['apiKey']}", file=sys.stderr)
    return 0


def generate(args):
    started_at = default_start(args.duration, args.time_scale)
    print(json.dumps({"mode": args.mode, "config": run_config(args.mode, args.upload_interval * 1000, args.batch_size)}))
    for sample in generate_samples(args.mode, workload_from(args), started_at, args.seed):
        print(json.dumps(sample))
    return 0


def run(args):
    if not 1 <= args.batch_size <= 500:
        print("error: --batch-size must be between 1 and 500", file=sys.stderr)
        return 2
    settings = RunSettings(mode=args.mode, name=args.name or f"{args.mode} {args.scenario} seed {args.seed}",
                           scenario=args.scenario, seed=args.seed, time_scale=args.time_scale,
                           upload_interval_s=args.upload_interval, max_batch_samples=args.batch_size,
                           retry_attempts=max(1, args.retries), resend_every=max(0, args.resend_every))
    client = ApiClient(args.base_url, args.api_key)
    simulate(client, workload_from(args), settings, default_start(args.duration, args.time_scale))
    return 0
