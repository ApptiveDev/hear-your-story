"""Run the production WSGI server locally; never send a Discord request."""

import json
import os
import socket
import subprocess
import sys
import tempfile
import time
import unittest
import urllib.error
import urllib.request


class HttpServerTest(unittest.TestCase):
    def test_gunicorn_health_signature_rejection_and_shutdown(self):
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", 0))
            port = listener.getsockname()[1]
        with tempfile.TemporaryDirectory() as directory:
            env = dict(os.environ, PORT=str(port), SENTRY_CLIENT_SECRET="test-client-secret-123456",
                       DISCORD_WEBHOOK_URL="https://discord.com/api/webhooks/123/test-token",
                       SENTRY_ORGANIZATION="example-org", SENTRY_PROJECT_ID="123",
                       SENTRY_ALLOWED_ENVIRONMENTS="staging", STATE_PATH=directory + "/alerts.sqlite3")
            # Suppress server startup logs; no real secrets are used in this process.
            process = subprocess.Popen([sys.executable, "-m", "gunicorn", "--config", "gunicorn.conf.py",
                                        "receiver:create_app()"], env=env,
                                       stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
            try:
                deadline = time.monotonic() + 10
                ready = False
                while time.monotonic() < deadline:
                    try:
                        with urllib.request.urlopen(f"http://127.0.0.1:{port}/health", timeout=1) as response:
                            self.assertEqual(json.load(response), {"status": "UP"})
                            ready = True
                            break
                    except (urllib.error.URLError, TimeoutError):
                        if process.poll() is not None:
                            self.fail("Gunicorn exited before becoming ready")
                        time.sleep(0.05)
                self.assertTrue(ready, "Gunicorn did not become ready")
                request = urllib.request.Request(f"http://127.0.0.1:{port}/webhooks/sentry", data=b"{}",
                                                 headers={"Content-Type": "application/json"})
                with self.assertRaises(urllib.error.HTTPError) as caught:
                    urllib.request.urlopen(request, timeout=2)
                self.assertEqual(caught.exception.code, 401)
                caught.exception.close()
            finally:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=2)
            self.assertEqual(process.returncode, 0)
