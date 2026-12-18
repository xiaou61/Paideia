"""Plugento Channel SDK：渠道消息结构与 Webhook 签名校验的最小工具。"""
from __future__ import annotations

import hashlib
import hmac
import json
import time
from dataclasses import dataclass, field


@dataclass
class ChannelMessage:
    channel: str
    sender: str
    text: str
    conversation_id: str | None = None
    raw: dict = field(default_factory=dict)

    @classmethod
    def from_webhook(cls, raw_body: bytes | str, *, channel: str = "webhook") -> "ChannelMessage":
        data = json.loads(raw_body.decode("utf-8") if isinstance(raw_body, (bytes, bytearray)) else raw_body)
        return cls(
            channel=channel,
            sender=str(data.get("sender") or data.get("from") or ""),
            text=str(data.get("text") or data.get("content") or ""),
            conversation_id=data.get("conversation_id") or data.get("chat_id"),
            raw=data if isinstance(data, dict) else {},
        )


def sign(secret: str, timestamp: int | str, body: bytes | str) -> str:
    """HMAC-SHA256(timestamp + body)，返回十六进制签名。"""
    if isinstance(body, str):
        body = body.encode("utf-8")
    payload = f"{timestamp}.".encode("utf-8") + body
    return hmac.new(secret.encode("utf-8"), payload, hashlib.sha256).hexdigest()


def verify_signature(secret: str, timestamp: int | str, body: bytes | str, signature: str,
                     tolerance_seconds: int = 300) -> bool:
    """校验签名及时间窗口，防止重放。"""
    try:
        ts = int(timestamp)
    except (TypeError, ValueError):
        return False
    if abs(int(time.time()) - ts) > tolerance_seconds:
        return False
    expected = sign(secret, str(ts), body)
    return hmac.compare_digest(expected, str(signature or ""))
