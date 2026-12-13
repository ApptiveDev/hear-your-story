import hashlib
import hmac
import io
import json
import tempfile
import unittest
from concurrent.futures import ThreadPoolExecutor
from dataclasses import replace
from types import SimpleNamespace
from unittest.mock import MagicMock, Mock, patch
from urllib.error import HTTPError, URLError

from receiver import MAX_BODY, Receiver, Settings, normalize, send_discord


def sample():
    return {
        "action": "triggered",
        "data": {"triggered_rule": "example-rule", "event": {
            "project": 123, "event_id": "a" * 32, "issue_id": "456",
            "tags": [["environment", "staging"], ["stage", "STT"], ["provider", "OPENAI"],
                     ["operation", "STT"], ["httpStatus", "401"], ["reason", "AUTHENTICATION_FAILED"]],
            "title": "private title", "message": "private answer", "user": {"email": "private-email"},
            "request": {"url": "https://storage.example?token=private-token"},
            "web_url": "https://attacker.example/?token=private-token",
        }},
    }


class ReceiverTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.settings = Settings("test-client-secret-123456", "https://discord.com/api/webhooks/123/test-token",
                                 "example-org", "123", frozenset({"staging"}),
                                 self.directory.name + "/alerts.sqlite3")
        self.sender = Mock(return_value=(200, None))
        self.app = Receiver(self.settings, self.sender)
        # WSGI/queue tests drive the worker synchronously; no Discord/network requests.
        self.app.thread = SimpleNamespace(is_alive=lambda: True)

    def request(self, payload=None, raw=None, signature=None, **headers):
        raw = raw if raw is not None else json.dumps(sample() if payload is None else payload).encode()
        signature = signature if signature is not None else hmac.new(
            self.settings.secret.encode(), raw, hashlib.sha256).hexdigest()
        env = {"PATH_INFO": "/webhooks/sentry", "REQUEST_METHOD": "POST", "wsgi.input": io.BytesIO(raw),
               "CONTENT_TYPE": "application/json", "CONTENT_LENGTH": str(len(raw)),
               "HTTP_SENTRY_HOOK_SIGNATURE": signature, "HTTP_SENTRY_HOOK_RESOURCE": "event_alert"}
        env.update(headers)
        result = []
        body = b"".join(self.app(env, lambda status, response_headers: result.append(status)))
        return int(result[0].split()[0]), json.loads(body)

    def state(self):
        with self.app.outbox.connect() as db:
            return db.execute("SELECT state,attempts,message FROM alerts").fetchone()

    def make_due(self):
        with self.app.outbox.connect() as db:
            db.execute("UPDATE alerts SET next_at=0")

    def test_valid_request_persists_before_ack_then_sends_vertical_embed(self):
        self.assertEqual(self.request(), (202, {"status": "queued"}))
        self.sender.assert_not_called()
        self.assertEqual(self.state()[0], "pending")
        self.assertTrue(self.app.deliver_once())
        message = self.sender.call_args.args[1]
        self.assertEqual(message["embeds"][0]["title"], "음성 변환 실패")
        self.assertTrue(all(not f["inline"] for f in message["embeds"][0]["fields"]))
        self.assertEqual(message["allowed_mentions"], {"parse": []})
        self.assertEqual(self.state(), ("sent", 1, ""))

    def test_raw_body_signature_missing_or_wrong_is_rejected(self):
        for signature in ("", "invalid", "0" * 64):
            self.assertEqual(self.request(signature=signature)[0], 401)
        self.assertEqual(self.request(raw=b'{ "action": "triggered" }',
                                      signature=hmac.new(self.settings.secret.encode(),
                                                         b'{"action":"triggered"}', hashlib.sha256).hexdigest())[0], 401)
        self.assertIsNone(self.state())

    def test_untrusted_fields_never_reach_database_or_discord(self):
        payload = sample()
        payload["data"]["event"]["tags"].extend([["traceId", "private-trace"], ["release", "private-release"]])
        self.request(payload)
        persisted = self.state()[2]
        self.assertNotIn("private", persisted)
        self.assertNotIn("attacker", persisted)
        self.assertIn("https://example-org.sentry.io/issues/456/", persisted)
        self.app.deliver_once()
        self.assertNotIn("private", json.dumps(self.sender.call_args.args[1]))

    def test_arbitrary_tag_values_are_replaced_not_forwarded(self):
        payload = sample()
        payload["data"]["event"]["tags"] = {"environment": "staging", "stage": "@everyone",
                                              "provider": "private-email", "operation": ["private"],
                                              "reason": "private-answer", "httpStatus": "private-url"}
        self.assertEqual(self.request(payload)[0], 202)
        persisted = self.state()[2]
        self.assertNotIn("private", persisted)
        self.assertNotIn("@everyone", persisted)
        self.assertIn("원인 미분류", persisted)

    def test_other_project_environment_resource_or_action_is_ignored(self):
        for field, value in (("project", 999), ("tags", [["environment", "production"]])):
            payload = sample()
            payload["data"]["event"][field] = value
            self.assertEqual(self.request(payload), (200, {"status": "ignored"}))
        payload = sample()
        payload["action"] = "resolved"
        self.assertEqual(self.request(payload)[1]["status"], "ignored")
        self.assertEqual(self.request(HTTP_SENTRY_HOOK_RESOURCE="issue")[1]["status"], "ignored")
        self.assertIsNone(self.state())

    def test_invalid_signed_payloads_are_rejected_without_echoing_body(self):
        for payload in ([], {"action": "triggered"}, {"action": "triggered", "data": {"event": []}}):
            self.assertEqual(self.request(payload)[0], 400)
        for field, value in (("event_id", "private"), ("issue_id", "../private"), ("tags", ["private"])):
            payload = sample()
            payload["data"]["event"][field] = value
            self.assertEqual(self.request(payload)[0], 400)
        self.assertEqual(self.request(raw=b"not-json"), (400, {"status": "invalid_payload"}))

    def test_duplicate_tag_is_rejected(self):
        payload = sample()
        payload["data"]["event"]["tags"].append(["environment", "production"])
        self.assertEqual(self.request(payload)[0], 400)

    def test_duplicate_delivery_is_suppressed_across_restart(self):
        self.request()
        self.app.deliver_once()
        self.app = Receiver(self.settings, self.sender)
        self.app.thread = SimpleNamespace(is_alive=lambda: True)
        self.assertEqual(self.request(), (202, {"status": "duplicate"}))
        self.assertFalse(self.app.deliver_once())
        self.sender.assert_called_once()

    def test_enqueue_is_atomic_for_concurrent_duplicate_requests(self):
        key, message = normalize(sample(), self.settings)
        with ThreadPoolExecutor(max_workers=8) as pool:
            outcomes = list(pool.map(lambda _: self.app.outbox.enqueue(key, message), range(16)))
        self.assertEqual(sum(outcomes), 1)

    def test_pending_and_interrupted_delivery_resume_after_restart(self):
        self.request()
        self.app.outbox.claim()
        self.assertEqual(self.state()[0], "sending")
        restarted = Receiver(self.settings, self.sender)
        self.assertTrue(restarted.deliver_once())
        self.assertEqual(self.state()[:2], ("sent", 2))

    def test_transient_failure_retries_then_succeeds(self):
        self.sender.side_effect = [(503, None), (200, None)]
        self.request()
        with self.assertLogs("alert_receiver", level="WARNING") as logs:
            self.app.deliver_once()
        self.assertNotIn("test-token", str(logs.output))
        self.assertEqual(self.state()[:2], ("pending", 1))
        self.assertFalse(self.app.deliver_once())
        self.make_due()
        self.app.deliver_once()
        self.assertEqual(self.state()[:2], ("sent", 2))

    def test_rate_limit_uses_retry_after(self):
        self.sender.return_value = (429, 120)
        self.request()
        with patch("receiver.time.time", return_value=2000000000):
            self.app.deliver_once()
        with self.app.outbox.connect() as db:
            self.assertEqual(db.execute("SELECT next_at FROM alerts").fetchone()[0], 2000000120)

    def test_rate_limit_pauses_all_queued_messages_without_burning_attempts(self):
        now = [2000000000]
        allowed_at = [0]
        calls = []

        def one_message_per_minute(url, message):
            calls.append(now[0])
            if now[0] < allowed_at[0]:
                return 429, allowed_at[0] - now[0]
            allowed_at[0] = now[0] + 60
            return 200, None

        self.app.sender = one_message_per_minute
        with patch("receiver.time.time", side_effect=lambda: now[0]):
            for index in range(10):
                payload = sample()
                payload["data"]["event"]["event_id"] = f"{index:032x}"
                self.request(payload)
            while self.app.deliver_once():
                pass
            self.assertEqual(len(calls), 2)  # One success, then one 429 for the whole webhook.
            with self.app.outbox.connect() as db:
                self.assertEqual(db.execute("SELECT COUNT(*) FROM alerts WHERE attempts=0").fetchone()[0], 8)
            for _ in range(9):
                now[0] += 60
                while self.app.deliver_once():
                    pass
            with self.app.outbox.connect() as db:
                self.assertEqual(db.execute("SELECT COUNT(*) FROM alerts WHERE state='sent'").fetchone()[0], 10)
                self.assertEqual(db.execute("SELECT COUNT(*) FROM alerts WHERE state='failed'").fetchone()[0], 0)

    def test_webhook_cooldown_survives_restart_and_blocks_new_messages(self):
        self.request()
        self.sender.return_value = (429, 120)
        with patch("receiver.time.time", return_value=2000000000):
            self.app.deliver_once()
        self.app = Receiver(self.settings, self.sender)
        self.app.thread = SimpleNamespace(is_alive=lambda: True)
        with patch("receiver.time.time", return_value=2000000001):
            payload = sample()
            payload["data"]["event"]["event_id"] = "b" * 32
            self.request(payload)
            self.make_due()  # Per-item delay is not the shared cooldown.
            self.assertFalse(self.app.deliver_once())
            self.sender.assert_called_once()
        self.sender.return_value = (200, None)
        with patch("receiver.time.time", return_value=2000000120):
            self.assertTrue(self.app.deliver_once())

    def test_last_attempt_429_still_pauses_the_webhook(self):
        self.request()
        with self.app.outbox.connect() as db:
            db.execute("UPDATE alerts SET attempts=4")
        self.sender.return_value = (429, 120)
        with patch("receiver.time.time", return_value=2000000000):
            self.app.deliver_once()
            self.assertEqual(self.state()[:2], ("failed", 5))
            payload = sample()
            payload["data"]["event"]["event_id"] = "b" * 32
            self.request(payload)
            self.assertFalse(self.app.deliver_once())
            self.sender.assert_called_once()

    def test_permanent_failure_is_retained_and_not_retried(self):
        self.sender.return_value = (404, None)
        self.request()
        with self.assertLogs("alert_receiver", level="ERROR"):
            self.app.deliver_once()
        self.assertEqual(self.state()[0], "failed")
        self.assertFalse(self.app.deliver_once())

    def test_retry_attempts_are_bounded(self):
        self.sender.return_value = (0, None)
        self.request()
        for _ in range(5):
            self.make_due()
            self.app.deliver_once()
        self.assertEqual(self.state()[:2], ("failed", 5))
        self.assertFalse(self.app.deliver_once())

    def test_worker_unavailable_is_not_acknowledged(self):
        self.app.thread = None
        self.assertEqual(self.request()[0], 503)
        self.assertEqual(self.request(PATH_INFO="/health", REQUEST_METHOD="GET")[0], 503)
        self.assertIsNone(self.state())

    def test_database_failure_is_not_acknowledged(self):
        with patch.object(self.app.outbox, "enqueue", side_effect=__import__("sqlite3").OperationalError()):
            self.assertEqual(self.request()[0], 503)

    def test_queue_capacity_rejects_new_work_but_accepts_existing_duplicate(self):
        self.request()
        with self.app.outbox.connect() as db:
            db.executemany("INSERT INTO alerts(id,message,state,next_at,created_at) VALUES (?,?,'pending',0,0)",
                           [(str(i), "{}") for i in range(999)])
        self.assertEqual(self.request()[1]["status"], "duplicate")
        payload = sample()
        payload["data"]["event"]["event_id"] = "b" * 32
        self.assertEqual(self.request(payload)[0], 503)

    def test_completed_records_expire_after_retention(self):
        self.request()
        self.app.deliver_once()
        with self.app.outbox.connect() as db:
            db.execute("UPDATE alerts SET created_at=0")
        self.assertEqual(self.request()[1]["status"], "queued")

    def test_exhausted_interrupted_send_is_not_retried_after_restart(self):
        self.request()
        with self.app.outbox.connect() as db:
            db.execute("UPDATE alerts SET state='sending',attempts=5")
        restarted = Receiver(self.settings, self.sender)
        self.assertFalse(restarted.deliver_once())
        self.assertEqual(self.state()[0], "failed")

    def test_request_limits_and_routes(self):
        for headers, expected in (({"CONTENT_LENGTH": str(MAX_BODY + 1)}, 413),
                                  ({"CONTENT_LENGTH": ""}, 411), ({"CONTENT_LENGTH": "bad"}, 400),
                                  ({"CONTENT_TYPE": "text/plain"}, 415),
                                  ({"REQUEST_METHOD": "GET"}, 405), ({"PATH_INFO": "/other"}, 404)):
            self.assertEqual(self.request(**headers)[0], expected)

    def test_health_and_real_worker_lifecycle(self):
        self.app.thread = None
        self.app.start()
        try:
            self.assertEqual(self.request(PATH_INFO="/health", REQUEST_METHOD="GET"), (200, {"status": "UP"}))
        finally:
            self.app.close()
        self.assertFalse(self.app.thread.is_alive())

    def test_settings_reject_non_discord_targets_and_missing_secrets(self):
        for changes in ({"secret": ""}, {"discord_url": "https://attacker.example/api/webhooks/123/token"},
                        {"discord_url": self.settings.discord_url + "?token=private"},
                        {"organization": "../private"}, {"project_id": "not-a-number"},
                        {"environments": frozenset({"unknown"})}):
            with self.assertRaises(ValueError):
                replace(self.settings, **changes)


class TransportTest(unittest.TestCase):
    def test_post_has_safe_target_timeout_and_no_redirects(self):
        opener = MagicMock()
        opener.open.return_value.__enter__.return_value.status = 200
        with patch("receiver.urllib.request.build_opener", return_value=opener) as factory:
            self.assertEqual(send_discord("https://discord.com/api/webhooks/123/token", {"embeds": []}), (200, None))
        from receiver import NoRedirect
        self.assertIsInstance(factory.call_args.args[0], NoRedirect)
        self.assertTrue(opener.open.call_args.args[0].full_url.endswith("?wait=true"))
        self.assertEqual(opener.open.call_args.kwargs["timeout"], 5)

    def test_http_and_network_errors_do_not_escape_or_log_url(self):
        opener = Mock()
        with patch("receiver.urllib.request.build_opener", return_value=opener):
            opener.open.side_effect = HTTPError("private-url", 429, "private", {"Retry-After": "10"}, io.BytesIO())
            self.assertEqual(send_discord("https://discord.com/api/webhooks/123/token", {}), (429, 10))
            opener.open.side_effect = URLError("private-token")
            self.assertEqual(send_discord("https://discord.com/api/webhooks/123/token", {}), (0, None))


if __name__ == "__main__":
    unittest.main()
