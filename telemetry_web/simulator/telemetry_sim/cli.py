import argparse
import json
import os
import sys

from telemetry_sim.client import ApiClient, ApiError


def build_parser():
    parser = argparse.ArgumentParser(prog="telemetry_sim", description="Simulated telemetry device for the web platform.")
    parser.add_argument("--base-url", default=os.environ.get("TELEMETRY_BASE_URL", "http://localhost:8080"),
                        help="backend URL (env TELEMETRY_BASE_URL)")
    parser.add_argument("--api-key", default=os.environ.get("TELEMETRY_API_KEY"),
                        help="device API key (env TELEMETRY_API_KEY)")
    commands = parser.add_subparsers(dest="command", required=True)

    register = commands.add_parser("register", help="register a device with operator credentials and print its API key")
    register.add_argument("name")
    register.add_argument("--hostname")
    register.add_argument("--username", default=os.environ.get("OPERATOR_USERNAME"),
                          help="operator user (env OPERATOR_USERNAME)")
    register.add_argument("--password", default=os.environ.get("OPERATOR_PASSWORD"),
                          help="operator password (env OPERATOR_PASSWORD)")

    return parser


def main(argv=None):
    args = build_parser().parse_args(argv)
    try:
        if args.command == "register":
            return register(args)
    except ApiError as error:
        print(f"error: {error}", file=sys.stderr)
        return 1
    return 2


def register(args):
    if not args.username or not args.password:
        print("error: operator credentials are required (--username/--password or OPERATOR_*)", file=sys.stderr)
        return 2
    _, body = ApiClient(args.base_url).register_device(args.name, args.username, args.password, args.hostname)
    print(json.dumps(body, indent=2))
    print(f"\nexport TELEMETRY_API_KEY={body['apiKey']}", file=sys.stderr)
    return 0
