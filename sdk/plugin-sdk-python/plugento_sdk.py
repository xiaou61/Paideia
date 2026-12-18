"""Plugento Python 插件 SDK（最小实现）：统一处理 MCP stdio 的初始化 / tools/list / tools/call。

用法：
    from plugento_sdk import Plugin

    plugin = Plugin(name="my-plugin", version="0.1.0")

    @plugin.tool("hello", "向某人问好", {"type": "object", "properties": {"name": {"type": "string"}}, "required": ["name"]})
    def hello(args):
        return "你好，" + args.get("name", "世界")

    if __name__ == "__main__":
        plugin.serve()
"""
from __future__ import annotations

import json
import sys
import traceback


class Plugin:
    def __init__(self, name: str, version: str = "0.1.0"):
        self.name = name
        self.version = version
        self._tools = {}

    def tool(self, name, description, schema=None, read_only=True, destructive=False):
        """装饰器：注册一个工具。handler(arguments: dict) 返回 str 或 (text, structured, is_error)。"""
        def decorator(handler):
            self._tools[name] = {
                "name": name,
                "description": description,
                "inputSchema": schema or {"type": "object", "properties": {}},
                "annotations": {"readOnlyHint": bool(read_only), "destructiveHint": bool(destructive)},
                "handler": handler,
            }
            return handler

        return decorator

    def _tool_list(self):
        return [
            {k: v for k, v in spec.items() if k != "handler"}
            for spec in self._tools.values()
        ]

    def _handle(self, request):
        method = request.get("method")
        params = request.get("params") or {}
        request_id = request.get("id")
        if method == "initialize":
            protocol = params.get("protocolVersion") or "2024-11-05"
            return {
                "jsonrpc": "2.0",
                "id": request_id,
                "result": {
                    "protocolVersion": protocol,
                    "capabilities": {"tools": {}},
                    "serverInfo": {"name": self.name, "version": self.version},
                },
            }
        if method == "notifications/initialized":
            return None
        if method == "ping":
            return {"jsonrpc": "2.0", "id": request_id, "result": {}}
        if method == "tools/list":
            return {"jsonrpc": "2.0", "id": request_id, "result": {"tools": self._tool_list()}}
        if method == "tools/call":
            name = params.get("name")
            arguments = params.get("arguments") or {}
            spec = self._tools.get(name)
            if spec is None:
                return {
                    "jsonrpc": "2.0",
                    "id": request_id,
                    "result": {"content": [{"type": "text", "text": "未知工具：%s" % name}], "isError": True},
                }
            try:
                out = spec["handler"](arguments)
                structured = None
                is_error = False
                if isinstance(out, tuple):
                    text = out[0]
                    structured = out[1] if len(out) > 1 else None
                    is_error = bool(out[2]) if len(out) > 2 else False
                else:
                    text = out
                result = {"content": [{"type": "text", "text": str(text)}], "isError": is_error}
                if structured is not None:
                    result["structuredContent"] = structured
                return {"jsonrpc": "2.0", "id": request_id, "result": result}
            except Exception as exc:
                sys.stderr.write("[%s] tool error: %s\n" % (self.name, traceback.format_exc()))
                return {
                    "jsonrpc": "2.0",
                    "id": request_id,
                    "result": {
                        "content": [{"type": "text", "text": "工具执行失败：%s" % exc}],
                        "isError": True,
                    },
                }
        if request_id is None:
            return None
        return {
            "jsonrpc": "2.0",
            "id": request_id,
            "error": {"code": -32601, "message": "Method not found: %s" % method},
        }

    def serve(self):
        for stream in (sys.stdin, sys.stdout, sys.stderr):
            if hasattr(stream, "reconfigure"):
                try:
                    stream.reconfigure(encoding="utf-8")
                except Exception:
                    pass
        for line in sys.stdin:
            line = line.strip()
            if not line:
                continue
            try:
                request = json.loads(line)
            except Exception:
                sys.stderr.write("[%s] invalid json: %s\n" % (self.name, line[:200]))
                continue
            response = self._handle(request)
            if response is not None:
                sys.stdout.write(json.dumps(response, ensure_ascii=False) + "\n")
                sys.stdout.flush()
