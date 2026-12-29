import datetime
import json
import unittest
from unittest.mock import patch

import panel


class BackupTest(unittest.TestCase):
    def test_backup_modes_and_deploy_gate(self):
        for action, mode in (("backup", "manual"), ("deploy", "deploy")):
            with self.subTest(action=action), patch.object(panel.subprocess, "run") as run, \
                    patch.object(panel.Job, "_stream") as build:
                run.return_value.returncode = 1
                job = panel.Job()
                job._run(panel.ACTIONS[action])
                build.assert_not_called()
                self.assertFalse(job.ok)
                run.assert_called_once()
                cmd = run.call_args.args[0]
                self.assertEqual(cmd[-4:], ["-File", str(panel.ROOT / "ops/backup/backup.ps1"), "-Mode", mode])
                self.assertEqual(run.call_args.kwargs["cwd"], panel.ROOT)
                self.assertEqual(run.call_args.kwargs["stdout"], panel.subprocess.DEVNULL)

    @patch.object(panel, "https_health", return_value=False)
    @patch.object(panel, "http_health", return_value=False)
    @patch.object(panel, "domain", return_value=None)
    @patch.object(panel, "run", return_value=(1, ""))
    def test_backup_status_without_docker(self, *_):
        data = dict(state="error", last_success="2026-12-01T10:00:00Z", last_attempt="2026-12-02T10:00:00Z",
                    snapshot="abc", message="Offline", local_path="archive")
        with patch.object(panel.Path, "read_text", return_value=json.dumps(dict(data, extra="private"))) as read:
            self.assertEqual(panel.status()["backup"], data)
            read.assert_called_once_with(encoding="utf-8-sig")
        for invalid in ("{", "[]", '{"state":"other"}'):
            with patch.object(panel.Path, "read_text", return_value=invalid):
                self.assertEqual(panel.status()["backup"]["state"], "error")
        with patch.object(panel.Path, "read_text", side_effect=FileNotFoundError):
            self.assertIsNone(panel.status()["backup"])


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
