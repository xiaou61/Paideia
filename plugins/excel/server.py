#!/usr/bin/env python3
"""Plugento Excel MCP 插件：最小 JSON-RPC over stdio 服务（协议 2024-11-05 / 2025-06-18 兼容）。"""
from __future__ import annotations

import csv
import datetime
import json
import os
import sys
import traceback


def _ensure_utf8():
    for stream in (sys.stdin, sys.stdout, sys.stderr):
        if hasattr(stream, "reconfigure"):
            try:
                stream.reconfigure(encoding="utf-8")
            except Exception:
                pass


def _jsonable(value):
    if isinstance(value, (datetime.datetime, datetime.date, datetime.time)):
        return value.isoformat()
    if isinstance(value, (int, float, str, bool)) or value is None:
        return value
    return str(value)


def _load_table(path, sheet=None):
    """返回 (sheet_name, headers, rows)。支持 .xlsx/.xlsm 与 .csv。"""
    if not path:
        raise ValueError("缺少文件路径 path")
    if not os.path.isfile(path):
        raise ValueError("文件不存在：" + str(path))
    lower = path.lower()
    if lower.endswith(".csv"):
        with open(path, "r", encoding="utf-8-sig", newline="") as handle:
            reader = list(csv.reader(handle))
        if not reader:
            return "csv", [], []
        headers = [str(cell).strip() for cell in reader[0]]
        rows = []
        for raw in reader[1:]:
            if not any(str(cell).strip() for cell in raw):
                continue
            rows.append({headers[i]: (raw[i] if i < len(raw) else "") for i in range(len(headers))})
        return "csv", headers, rows

    try:
        import openpyxl
    except ImportError as exc:
        raise ValueError("缺少 openpyxl 依赖，无法读取 xlsx") from exc

    workbook = openpyxl.load_workbook(path, read_only=True, data_only=True)
    try:
        if sheet:
            if sheet not in workbook.sheetnames:
                raise ValueError("工作表不存在：%s（可选：%s）" % (sheet, ", ".join(workbook.sheetnames)))
            worksheet = workbook[sheet]
        else:
            worksheet = workbook[workbook.sheetnames[0]]
        iterator = worksheet.iter_rows(values_only=True)
        try:
            header_row = next(iterator)
        except StopIteration:
            return worksheet.title, [], []
        while header_row is not None and not any(cell is not None and str(cell).strip() for cell in header_row):
            try:
                header_row = next(iterator)
            except StopIteration:
                return worksheet.title, [], []
        headers = [str(cell).strip() if cell is not None else "col_%d" % (i + 1)
                   for i, cell in enumerate(header_row)]
        rows = []
        for raw in iterator:
            if raw is None or not any(cell is not None and str(cell).strip() for cell in raw):
                continue
            rows.append({headers[i]: (raw[i] if i < len(raw) else None) for i in range(len(headers))})
        return worksheet.title, headers, rows
    finally:
        workbook.close()


def _normalize(value):
    if value is None:
        return ""
    text = str(value).strip()
    if text.endswith(".0") and text[:-2].lstrip("-").isdigit():
        text = text[:-2]
    return text


def _compute_diff(arguments):
    left_path = arguments.get("left_path")
    right_path = arguments.get("right_path")
    key_column = (arguments.get("key_column") or "").strip()
    if not key_column:
        raise ValueError("缺少主键列 key_column")
    _, left_headers, left_rows = _load_table(left_path, arguments.get("left_sheet"))
    _, right_headers, right_rows = _load_table(right_path, arguments.get("right_sheet"))
    if key_column not in left_headers:
        raise ValueError("左表缺少主键列 %s（列：%s）" % (key_column, ", ".join(left_headers)))
    if key_column not in right_headers:
        raise ValueError("右表缺少主键列 %s（列：%s）" % (key_column, ", ".join(right_headers)))

    compare_columns = arguments.get("compare_columns")
    if compare_columns:
        compare_columns = [c for c in compare_columns if c in left_headers and c in right_headers and c != key_column]
    else:
        right_set = set(right_headers)
        compare_columns = [c for c in left_headers if c != key_column and c in right_set]

    left_map = {}
    right_map = {}
    for row in left_rows:
        key = _normalize(row.get(key_column))
        if key and key not in left_map:
            left_map[key] = row
    for row in right_rows:
        key = _normalize(row.get(key_column))
        if key and key not in right_map:
            right_map[key] = row

    missing_in_right = [k for k in left_map if k not in right_map]
    missing_in_left = [k for k in right_map if k not in left_map]
    changed = []
    for key in left_map:
        if key not in right_map:
            continue
        left_row = left_map[key]
        right_row = right_map[key]
        for column in compare_columns:
            left_value = _normalize(left_row.get(column))
            right_value = _normalize(right_row.get(column))
            if left_value != right_value:
                changed.append({"key": key, "column": column,
                                "left": left_value, "right": right_value})

    artifact_rows = []
    for key in missing_in_right:
        row = left_map[key]
        artifact_rows.append([key, "右表缺失", key_column, _normalize(row.get(key_column)), ""])
    for key in missing_in_left:
        row = right_map[key]
        artifact_rows.append([key, "左表缺失", key_column, "", _normalize(row.get(key_column))])
    for item in changed:
        artifact_rows.append([item["key"], "字段不一致", item["column"], item["left"], item["right"]])

    summary = {
        "left_rows": len(left_map),
        "right_rows": len(right_map),
        "missing_in_right": len(missing_in_right),
        "missing_in_left": len(missing_in_left),
        "changed_fields": len(changed),
        "total_differences": len(artifact_rows),
        "key_column": key_column,
        "compare_columns": compare_columns,
        "diff_rows": artifact_rows[:50],
    }
    return left_headers, summary, artifact_rows


def _tool_list():
    read_only = {"readOnlyHint": True, "destructiveHint": False}
    write = {"readOnlyHint": False, "destructiveHint": True}
    return [
        {
            "name": "list_sheets",
            "description": "列出工作簿（.xlsx）或 CSV 的工作表信息",
            "inputSchema": {
                "type": "object",
                "properties": {"path": {"type": "string", "description": "文件的本地路径"}},
                "required": ["path"],
            },
            "annotations": read_only,
        },
        {
            "name": "read_table",
            "description": "读取某张表的前 N 行，返回列名与样例数据",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "path": {"type": "string"},
                    "sheet": {"type": "string"},
                    "max_rows": {"type": "integer"},
                },
                "required": ["path"],
            },
            "annotations": read_only,
        },
        {
            "name": "diff_tables",
            "description": "按主键列比对两张表（xlsx 或 csv），返回缺失与字段不一致摘要",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "left_path": {"type": "string"},
                    "right_path": {"type": "string"},
                    "key_column": {"type": "string"},
                    "left_sheet": {"type": "string"},
                    "right_sheet": {"type": "string"},
                    "compare_columns": {"type": "array", "items": {"type": "string"}},
                },
                "required": ["left_path", "right_path", "key_column"],
            },
            "annotations": read_only,
        },
        {
            "name": "write_result",
            "description": "按主键列比对两张表，把差异结果写成新的 xlsx 文件（产物）",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "left_path": {"type": "string"},
                    "right_path": {"type": "string"},
                    "key_column": {"type": "string"},
                    "left_sheet": {"type": "string"},
                    "right_sheet": {"type": "string"},
                    "compare_columns": {"type": "array", "items": {"type": "string"}},
                    "output_name": {"type": "string", "description": "生成的 xlsx 文件名"},
                },
                "required": ["left_path", "right_path", "key_column"],
            },
            "annotations": write,
        },
    ]


def _call_tool(name, arguments):
    arguments = arguments or {}
    if name == "list_sheets":
        path = arguments.get("path")
        sheet_name, headers, rows = _load_table(path)
        result = {"path": path, "sheet": sheet_name, "columns": headers, "rows": len(rows)}
        return json.dumps(result, ensure_ascii=False), None, False

    if name == "read_table":
        path = arguments.get("path")
        sheet_name, headers, rows = _load_table(path, arguments.get("sheet"))
        max_rows = int(arguments.get("max_rows") or 10)
        sample = [{k: _jsonable(v) for k, v in row.items()} for row in rows[:max_rows]]
        result = {"sheet": sheet_name, "columns": headers, "row_count": len(rows), "rows": sample}
        return json.dumps(result, ensure_ascii=False), None, False

    if name == "diff_tables":
        _, summary, _ = _compute_diff(arguments)
        return json.dumps(summary, ensure_ascii=False), None, False

    if name == "write_result":
        from openpyxl import Workbook

        output_name = os.path.basename((arguments.get("output_name") or "差异表.xlsx").strip())
        if not output_name.lower().endswith(".xlsx"):
            output_name += ".xlsx"
        artifact_dir = os.environ.get("PLUGENTO_ARTIFACT_DIR")
        if not artifact_dir:
            raise ValueError("未配置 PLUGENTO_ARTIFACT_DIR，无法写出结果文件")
        os.makedirs(artifact_dir, exist_ok=True)
        _, summary, diff_rows = _compute_diff(arguments)
        workbook = Workbook()
        worksheet = workbook.active
        worksheet.title = "差异结果"
        worksheet.append(["主键", "差异类型", "字段", "左表值", "右表值"])
        for row in diff_rows:
            worksheet.append(row)
        output_path = os.path.join(artifact_dir, output_name)
        workbook.save(output_path)
        structured = {"artifacts": [{"file": output_name, "name": output_name}]}
        text = "已生成差异表：%s（共 %d 条差异）" % (
            output_name, summary.get("total_differences", len(diff_rows)))
        return text, structured, False

    raise ValueError("未知工具：" + str(name))


def _handle(request):
    method = request.get("method")
    params = request.get("params") or {}
    request_id = request.get("id")
    if method == "initialize":
        protocol = params.get("protocolVersion") or "2024-11-05"
        result = {
            "protocolVersion": protocol,
            "capabilities": {"tools": {}},
            "serverInfo": {"name": "excel", "version": "0.1.0"},
        }
        return {"jsonrpc": "2.0", "id": request_id, "result": result}
    if method == "notifications/initialized":
        return None
    if method == "ping":
        return {"jsonrpc": "2.0", "id": request_id, "result": {}}
    if method == "tools/list":
        return {"jsonrpc": "2.0", "id": request_id, "result": {"tools": _tool_list()}}
    if method == "tools/call":
        name = params.get("name")
        arguments = params.get("arguments") or {}
        try:
            text, structured, is_error = _call_tool(name, arguments)
            result = {
                "content": [{"type": "text", "text": text}],
                "isError": bool(is_error),
            }
            if structured is not None:
                result["structuredContent"] = structured
            return {"jsonrpc": "2.0", "id": request_id, "result": result}
        except Exception as exc:  # 工具错误作为 isError 结果返回，不中断进程
            sys.stderr.write("[excel-plugin] tool error: %s\n" % traceback.format_exc())
            result = {
                "content": [{"type": "text", "text": "工具执行失败：%s" % exc}],
                "isError": True,
            }
            return {"jsonrpc": "2.0", "id": request_id, "result": result}
    if request_id is None:
        return None
    return {
        "jsonrpc": "2.0",
        "id": request_id,
        "error": {"code": -32601, "message": "Method not found: %s" % method},
    }


def main():
    _ensure_utf8()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            request = json.loads(line)
        except Exception:
            sys.stderr.write("[excel-plugin] invalid json: %s\n" % line[:200])
            continue
        response = _handle(request)
        if response is not None:
            sys.stdout.write(json.dumps(response, ensure_ascii=False) + "\n")
            sys.stdout.flush()


if __name__ == "__main__":
    main()
