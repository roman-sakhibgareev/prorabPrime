import datetime
import json
import unittest
from unittest.mock import patch

import panel


class LogTimestampTest(unittest.TestCase):
    def test_formats_container_records_and_preserves_diagnostics(self):
        prefix = "2026-12-16T09:10:22.838722745Z "
        stamp = datetime.datetime(2026, 12, 16, 9, 10, 22, 838000,
                                  tzinfo=datetime.timezone.utc).astimezone().isoformat(" ", timespec="milliseconds")
        for service, message in (("server", "09:10:22.838 INFO /health"),
                                 ("caddy", '{"ts":1797410843.845,"msg":"ready"}'),
                                 ("postgres", "database ready")):
            with self.subTest(service=service), patch.object(panel, "run") as run:
                run.return_value = (0, prefix + message + "\nDocker warning")
                self.assertEqual(panel.logs(service), stamp + "  " + message + "\nDocker warning")
                self.assertIn("--timestamps", run.call_args.args[0])


class CaddyStatusTest(unittest.TestCase):
    def test_status_tracks_the_compose_service_independently_of_https(self):
        for state, expected in (("running", True), ("exited", False), (None, False)):
            with self.subTest(state=state):
                row = json.dumps({"Service": "caddy", "State": state}) if state else ""
                with patch.object(panel, "run", side_effect=[(0, ""), (0, row)]), \
                        patch.object(panel, "domain", return_value="example.test"), \
                        patch.object(panel, "http_health", return_value=True), \
                        patch.object(panel, "https_health", return_value=False):
                    status = panel.status()
                self.assertEqual(status["caddy"], expected)
                self.assertFalse(status["https"])
