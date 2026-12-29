import json
import unittest
from unittest.mock import patch

import panel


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
