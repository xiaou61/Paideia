#!/usr/bin/env python3
"""Plugento 工具插件模板：复制本目录为 plugins/<你的插件 id>/ 后改这里。"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "..", "sdk", "plugin-sdk-python"))
from plugento_sdk import Plugin  # noqa: E402

plugin = Plugin(name="my-plugin", version="0.1.0")


@plugin.tool(
    "hello",
    "向指定的人问好（示例工具）",
    {
        "type": "object",
        "properties": {"name": {"type": "string", "description": "名字"}},
        "required": ["name"],
    },
    read_only=True,
)
def hello(arguments):
    return "你好，" + str(arguments.get("name", "世界"))


if __name__ == "__main__":
    plugin.serve()
