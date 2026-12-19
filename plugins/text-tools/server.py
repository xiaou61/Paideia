#!/usr/bin/env python3
"""第二个参考插件：文本统计与邮箱提取（community 信任等级，只读工具也会走确认卡）。"""
import json
import os
import re
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "sdk", "plugin-sdk-python"))
from plugento_sdk import Plugin  # noqa: E402

plugin = Plugin(name="text-tools", version="0.1.0")

EMAIL_PATTERN = re.compile(r"[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}")


def _max_text_length():
    raw = os.environ.get("PLUGENTO_CONFIG_maxTextLength", "10000")
    try:
        return max(1, int(raw))
    except (TypeError, ValueError):
        return 10000


def _too_long(text):
    limit = _max_text_length()
    if len(text) > limit:
        return f"文本长度 {len(text)} 超过配置上限 {limit}（PLUGENTO_CONFIG_maxTextLength）"
    return None


@plugin.tool(
    "word_count",
    "统计文本的字符数、词数与行数",
    {
        "type": "object",
        "properties": {"text": {"type": "string"}},
        "required": ["text"],
    },
    read_only=True,
)
def word_count(arguments):
    text = str(arguments.get("text", ""))
    too_long = _too_long(text)
    if too_long:
        return too_long
    result = {
        "chars": len(text),
        "words": len(text.split()),
        "lines": len(text.splitlines()) if text else 0,
    }
    return json.dumps(result, ensure_ascii=False)


@plugin.tool(
    "extract_emails",
    "从文本中提取电子邮件地址",
    {
        "type": "object",
        "properties": {"text": {"type": "string"}},
        "required": ["text"],
    },
    read_only=True,
)
def extract_emails(arguments):
    text = str(arguments.get("text", ""))
    too_long = _too_long(text)
    if too_long:
        return too_long
    return json.dumps({"emails": EMAIL_PATTERN.findall(text)}, ensure_ascii=False)


if __name__ == "__main__":
    plugin.serve()
