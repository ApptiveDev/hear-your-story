"""Sentry issue alert -> verified, sanitized outbox -> Discord embed."""

import hashlib
import hmac
import json
import logging
import os
import re
import sqlite3
import threading
import time
import urllib.error
import urllib.request
from contextlib import contextmanager
from dataclasses import dataclass
from pathlib import Path
from urllib.parse import urlsplit

LOG = logging.getLogger("alert_receiver")
MAX_BODY = 1024 * 1024
PROVIDERS = {"OPENAI", "R2", "LOCAL", "KAKAO"}
OPERATIONS = {"STT", "LLM", "TTS", "UPLOAD_RECORDING", "UPLOAD_TTS", "READ_AUDIO",
              "SIGN_READ_URL", "DELETE_AUDIO", "UNLINK_ACCOUNT"}
STAGES = {"HTTP", "STT", "LLM", "TTS", "PROCESSING", "TTS_CLEANUP", "MONITORING_TEST",
          "ACCOUNT_DELETION", "ASYNC_RECOVERY", "STORAGE_DELETION_RETRY", "WEB_DELETION_AUTH"}
REASONS = {
    "AUTHENTICATION_FAILED": ("인증 실패", "해당 외부 서비스의 키·인증 설정을 확인하세요."),
    "QUOTA_EXHAUSTED": ("사용 한도·잔액 부족", "외부 서비스의 잔액과 사용 한도를 확인하세요."),
    "RATE_LIMITED": ("요청 속도 제한", "호출 빈도와 재시도 간격을 확인하세요."),
    "THROTTLED_OR_QUOTA": ("속도 제한 또는 사용 한도", "공급자 상세 오류를 Sentry에서 확인하세요."),
    "PERMISSION_DENIED": ("접근 권한 부족", "외부 서비스의 권한 설정을 확인하세요."),
    "RESOURCE_NOT_FOUND": ("외부 자원 없음", "대상 자원의 존재와 설정을 확인하세요."),
    "UPSTREAM_UNAVAILABLE": ("외부 서비스 오류", "공급자 상태와 반복 발생 여부를 확인하세요."),
    "INVALID_REQUEST": ("외부 요청 거절", "요청 형식과 공급자 설정을 확인하세요."),
    "TIMEOUT": ("외부 요청 시간 초과", "네트워크와 공급자 응답 지연을 확인하세요."),
    "DNS_FAILED": ("주소 조회 실패", "외부 서비스 주소와 DNS 상태를 확인하세요."),
    "TLS_FAILED": ("보안 연결 실패", "인증서와 외부 서비스 연결을 확인하세요."),
    "FILE_PERMISSION_DENIED": ("파일 접근 권한 부족", "저장소 접근 권한을 확인하세요."),
    "FILE_NOT_FOUND": ("파일 없음", "저장소 파일 상태를 확인하세요."),
    "IO_OR_CLIENT_FAILURE": ("입출력·클라이언트 오류", "Sentry와 서버 로그에서 추가 근거를 확인하세요."),
}
TITLES = {"STT": "음성 변환 실패", "LLM": "이야기 정리 실패", "TTS": "음성 생성 실패"}


@dataclass(frozen=True)
class Settings:
    secret: str
    discord_url: str
    organization: str
    project_id: str
    environments: frozenset
    database: str

    def __post_init__(self):
        url = urlsplit(self.discord_url)
        if (url.scheme != "https" or url.netloc != "discord.com"
                or not re.fullmatch(r"/api/webhooks/[0-9]+/[A-Za-z0-9_-]+", url.path)
                or url.query or url.fragment):
            raise ValueError("DISCORD_WEBHOOK_URL must be a Discord incoming webhook URL")
        if len(self.secret) < 16:
            raise ValueError("SENTRY_CLIENT_SECRET is missing or too short")
        if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,62}", self.organization):
            raise ValueError("SENTRY_ORGANIZATION must be an organization slug")
        if not re.fullmatch(r"[0-9]{1,30}", self.project_id):
            raise ValueError("SENTRY_PROJECT_ID must be a numeric project ID")
        if not self.environments or not self.environments <= {"staging", "production"}:
            raise ValueError("SENTRY_ALLOWED_ENVIRONMENTS must contain staging or production")

    @classmethod
    def from_env(cls):
        return cls(
            os.environ.get("SENTRY_CLIENT_SECRET", ""),
            os.environ.get("DISCORD_WEBHOOK_URL", ""),
            os.environ.get("SENTRY_ORGANIZATION", ""),
            os.environ.get("SENTRY_PROJECT_ID", ""),
            frozenset(os.environ.get("SENTRY_ALLOWED_ENVIRONMENTS", "staging").split(",")),
            os.environ.get("STATE_PATH", "state/alerts.sqlite3"),
        )


def known(value, allowed):
    return value if isinstance(value, str) and value in allowed else "unknown"


def normalize(payload, settings):
    """Read only identifiers and allowlisted tags; never copy messages/requests."""
    if not isinstance(payload, dict):
        raise ValueError("invalid payload")
    if payload.get("action") != "triggered":
        return None
    data = payload.get("data")
    event = data.get("event") if isinstance(data, dict) else None
    if not isinstance(event, dict):
        raise ValueError("missing event")
    if str(event.get("project")) != settings.project_id:
        return None
    raw_tags = event.get("tags", [])
    if isinstance(raw_tags, dict):
        tags = raw_tags
    elif isinstance(raw_tags, list):
        tags = {}
        for pair in raw_tags:
            if not isinstance(pair, list) or len(pair) != 2 or not isinstance(pair[0], str):
                raise ValueError("invalid tags")
            if pair[0] in tags:
                raise ValueError("duplicate tag")
            tags[pair[0]] = pair[1]
    else:
        raise ValueError("invalid tags")
    environment = tags.get("environment", event.get("environment"))
    if not isinstance(environment, str) or environment not in settings.environments:
        return None
    event_id = event.get("event_id")
    issue_id = str(event.get("issue_id", ""))
    if not isinstance(event_id, str) or not re.fullmatch(r"[a-fA-F0-9]{32}", event_id):
        raise ValueError("invalid event id")
    if not re.fullmatch(r"[0-9]{1,30}", issue_id):
        raise ValueError("invalid issue id")
    stage = known(tags.get("stage"), STAGES)
    provider = known(tags.get("provider"), PROVIDERS)
    operation = known(tags.get("operation"), OPERATIONS)
    reason = known(tags.get("reason"), REASONS)
    status = str(tags.get("httpStatus", "0"))
    status = status if re.fullmatch(r"[1-5][0-9]{2}", status) else "응답 없음·미확인"
    explanation, advice = REASONS.get(reason, ("원인 미분류", "Sentry에서 추가 근거를 확인하세요."))
    title = TITLES.get(operation, "백엔드 작업 오류")
    if stage == "MONITORING_TEST":
        title = "모니터링 연결 테스트"
    link = f"https://{settings.organization}.sentry.io/issues/{issue_id}/"
    fields = [
        ("환경", environment), ("처리 단계", stage), ("실패 작업", f"{provider} / {operation}"),
        ("원인", explanation), ("확인 사항", advice), ("외부 응답 상태", status),
        ("Sentry", f"[상세 오류 보기]({link})"),
    ]
    message = {
        "allowed_mentions": {"parse": []},
        "embeds": [{"title": title, "url": link, "color": 15158332,
                    "fields": [{"name": name, "value": value, "inline": False} for name, value in fields]}],
    }
    # Multiple rules for the same event also produce only one message in this receiver.
    key = hashlib.sha256(f"{settings.project_id}:{event_id.lower()}".encode()).hexdigest()
    return key, message


class Outbox:
    """SQLite persists only the safe Discord message and delivery state."""

    def __init__(self, path, webhook_key):
        self.path = path
        self.webhook_key = webhook_key
        Path(path).parent.mkdir(parents=True, exist_ok=True)
        with self.connect() as db:
            db.execute("""CREATE TABLE IF NOT EXISTS alerts (
                id TEXT PRIMARY KEY, message TEXT NOT NULL, state TEXT NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0, next_at REAL NOT NULL,
                created_at REAL NOT NULL)""")
            db.execute("CREATE TABLE IF NOT EXISTS cooldowns (webhook_key TEXT PRIMARY KEY, until REAL NOT NULL)")
            # Only one process/replica may own this database. Resume interrupted sends.
            db.execute("UPDATE alerts SET state=CASE WHEN attempts>=5 THEN 'failed' ELSE 'pending' END "
                       "WHERE state='sending'")

    @contextmanager
    def connect(self):
        db = sqlite3.connect(self.path, timeout=5)
        try:
            with db:
                yield db
        finally:
            db.close()

    def enqueue(self, key, message):
        now = time.time()
        with self.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            db.execute("DELETE FROM alerts WHERE state IN ('sent','failed') AND created_at < ?", (now - 604800,))
            if db.execute("SELECT 1 FROM alerts WHERE id=?", (key,)).fetchone():
                return False
            if db.execute("SELECT COUNT(*) FROM alerts WHERE state != 'sent'").fetchone()[0] >= 1000:
                raise OverflowError("outbox full")
            db.execute("INSERT INTO alerts(id,message,state,next_at,created_at) VALUES (?,?,'pending',?,?)",
                       (key, json.dumps(message, ensure_ascii=False), now, now))
        return True

    def claim(self):
        with self.connect() as db:
            db.execute("BEGIN IMMEDIATE")
            now = time.time()
            cooldown = db.execute("SELECT until FROM cooldowns WHERE webhook_key=?",
                                  (self.webhook_key,)).fetchone()
            if cooldown and cooldown[0] > now:
                return None  # Do not claim a message or consume an attempt during a shared rate limit.
            row = db.execute("SELECT id,message,attempts FROM alerts WHERE state='pending' AND next_at<=? "
                             "ORDER BY created_at LIMIT 1", (now,)).fetchone()
            if row:
                db.execute("UPDATE alerts SET state='sending',attempts=attempts+1 WHERE id=?", (row[0],))
                return row[0], json.loads(row[1]), row[2] + 1
        return None

    def finish(self, key, state, delay=0, cooldown=0):
        with self.connect() as db:
            now = time.time()
            if cooldown:
                db.execute("INSERT INTO cooldowns(webhook_key,until) VALUES (?,?) "
                           "ON CONFLICT(webhook_key) DO UPDATE SET until=MAX(until,excluded.until)",
                           (self.webhook_key, now + cooldown))
            db.execute("UPDATE alerts SET state=?,next_at=?,message=CASE WHEN ?='sent' THEN '' ELSE message END "
                       "WHERE id=?", (state, now + delay, state, key))


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


def send_discord(url, message):
    request = urllib.request.Request(url + "?wait=true", data=json.dumps(message).encode(),
                                     headers={"Content-Type": "application/json", "User-Agent": "AlertReceiver/1.0"})
    try:
        with urllib.request.build_opener(NoRedirect()).open(request, timeout=5) as response:
            return response.status, None
    except urllib.error.HTTPError as error:
        # Never log URL, response body, or exception text (they can contain secrets).
        delay = None
        if error.code == 429:
            try:
                delay = max(1, min(3600, float(error.headers.get("Retry-After", "60"))))
            except (ValueError, TypeError):
                delay = 60
        error.close()
        return error.code, delay
    except (urllib.error.URLError, TimeoutError, OSError):
        return 0, None


class Receiver:
    def __init__(self, settings, sender=send_discord):
        self.settings = settings
        # Persist a hash, never the credential-bearing webhook URL.
        webhook_key = hashlib.sha256(settings.discord_url.encode()).hexdigest()
        self.outbox = Outbox(settings.database, webhook_key)
        self.sender = sender
        self.stopping = threading.Event()
        self.thread = None

    def start(self):
        self.thread = threading.Thread(target=self.run, daemon=True, name="discord-delivery")
        self.thread.start()

    def close(self):
        self.stopping.set()
        if self.thread:
            self.thread.join(timeout=7)

    def deliver_once(self):
        item = self.outbox.claim()
        if not item:
            return False
        key, message, attempt = item
        status, retry_after = self.sender(self.settings.discord_url, message)
        cooldown = (retry_after or 60) if status == 429 else 0
        if 200 <= status < 300:
            self.outbox.finish(key, "sent")
            LOG.info("delivery_sent")
        elif attempt >= 5 or (400 <= status < 500 and status != 429) or 300 <= status < 400:
            self.outbox.finish(key, "failed", cooldown=cooldown)
            LOG.error("delivery_failed status=%s attempts=%s", status, attempt)
        else:
            self.outbox.finish(key, "pending", retry_after or min(300, 2 ** attempt), cooldown=cooldown)
            LOG.warning("delivery_retry status=%s attempts=%s", status, attempt)
        return True

    def run(self):
        while not self.stopping.is_set():
            try:
                if self.deliver_once():
                    continue
            except Exception:
                # Stop instead of silently accepting more events without a working sender.
                LOG.error("delivery_worker_failed")
                return
            self.stopping.wait(1)

    def __call__(self, environ, start_response):
        status, body = self.handle(environ)
        encoded = json.dumps(body).encode()
        labels = {200: "OK", 202: "Accepted", 400: "Bad Request", 401: "Unauthorized", 404: "Not Found",
                  405: "Method Not Allowed", 411: "Length Required", 413: "Content Too Large",
                  415: "Unsupported Media Type", 503: "Service Unavailable"}
        start_response(f"{status} {labels[status]}", [("Content-Type", "application/json"),
                                                     ("Content-Length", str(len(encoded)))])
        return [encoded]

    def handle(self, environ):
        path = environ.get("PATH_INFO")
        method = environ.get("REQUEST_METHOD")
        if path == "/health" and method == "GET":
            try:
                with self.outbox.connect() as db:
                    db.execute("SELECT 1 FROM alerts LIMIT 1")
                alive = self.thread is not None and self.thread.is_alive()
                return (200 if alive else 503), {"status": "UP" if alive else "DOWN"}
            except sqlite3.Error:
                return 503, {"status": "DOWN"}
        if path != "/webhooks/sentry":
            return 404, {"status": "not_found"}
        if method != "POST":
            return 405, {"status": "method_not_allowed"}
        if environ.get("CONTENT_TYPE", "").split(";")[0].strip().lower() != "application/json":
            return 415, {"status": "unsupported_media_type"}
        try:
            length = int(environ.get("CONTENT_LENGTH") or "-1")
        except ValueError:
            return 400, {"status": "invalid_length"}
        if length < 0:
            return 411, {"status": "length_required"}
        if length > MAX_BODY:
            return 413, {"status": "too_large"}
        raw = environ["wsgi.input"].read(length)
        if len(raw) != length:
            return 400, {"status": "invalid_length"}
        signature = environ.get("HTTP_SENTRY_HOOK_SIGNATURE", "")
        expected = hmac.new(self.settings.secret.encode(), raw, hashlib.sha256).hexdigest()
        if not re.fullmatch(r"[0-9a-f]{64}", signature) or not hmac.compare_digest(expected, signature):
            return 401, {"status": "invalid_signature"}
        try:
            payload = json.loads(raw)
            if not isinstance(payload, dict):
                raise ValueError("invalid payload")
            if environ.get("HTTP_SENTRY_HOOK_RESOURCE") != "event_alert":
                return 200, {"status": "ignored"}
            normalized = normalize(payload, self.settings)
            if normalized is None:
                return 200, {"status": "ignored"}
            if not self.thread or not self.thread.is_alive():
                return 503, {"status": "unavailable"}
            added = self.outbox.enqueue(*normalized)
            return 202, {"status": "queued" if added else "duplicate"}
        except (ValueError, TypeError, RecursionError):
            return 400, {"status": "invalid_payload"}
        except (sqlite3.Error, OSError, OverflowError):
            LOG.error("outbox_unavailable")
            return 503, {"status": "unavailable"}


def create_app():
    logging.basicConfig(level=logging.INFO, format="%(name)s %(levelname)s %(message)s")
    receiver = Receiver(Settings.from_env())
    receiver.start()
    return receiver
