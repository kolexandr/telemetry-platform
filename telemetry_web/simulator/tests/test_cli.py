import unittest
from unittest import mock

from telemetry_sim import cli


class CliTest(unittest.TestCase):
    def test_reads_defaults_from_environment(self):
        env = {"TELEMETRY_BASE_URL": "http://backend:9000", "TELEMETRY_API_KEY": "tlm_x"}
        with mock.patch.dict("os.environ", env):
            args = cli.build_parser().parse_args(["register", "dev"])
        self.assertEqual(args.base_url, "http://backend:9000")
        self.assertEqual(args.api_key, "tlm_x")

    def test_arguments_override_environment(self):
        with mock.patch.dict("os.environ", {"TELEMETRY_BASE_URL": "http://env"}):
            args = cli.build_parser().parse_args(["--base-url", "http://arg", "register", "dev"])
        self.assertEqual(args.base_url, "http://arg")

    def test_register_requires_operator_credentials(self):
        with mock.patch.dict("os.environ", {}, clear=True):
            self.assertEqual(cli.main(["register", "dev"]), 2)


if __name__ == "__main__":
    unittest.main()
