#!/usr/bin/env python3
"""Plugento spec 元仓库与文档校验（零依赖，Python 3.9+）。

检查项：
1. spec/MANIFEST.yaml 登记的文档/流程/ADR/图/脚本/变更日志均存在，且顶层 spec 文档已登记并被 spec/README.md 导航链接。
2. ADR 编号连续、全部在 adr/README.md 索引中、具备状态/日期/背景/决策/后果/备选方案。
3. spec/、AGENTS.md、README.md、CHANGELOG.md 的本地链接与标题锚点可解析；标题层级不跳级。
4. 规格文档头部带状态/版本/更新；MANIFEST 版本号与 README、00 文档口径一致。
5. 敏感信息扫描：非回环 IPv4、私钥、云 AccessKey、非占位/非本机的 JDBC 与 Redis 地址。
6. CI 工作流已接入 spec-check.py。
"""

import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SPEC = os.path.join(ROOT, "spec")
MANIFEST = os.path.join(SPEC, "MANIFEST.yaml")
LINK_RE = re.compile(r"\[[^\]]*\]\(([^)]+)\)")
HEADING_RE = re.compile(r"^(#{1,6})\s+(.*?)\s*#*\s*$")
FENCE_RE = re.compile(r"^\s*```")

errors = []
stats = {"files": 0, "links": 0, "adrs": 0}


def rel(path):
    return os.path.relpath(path, ROOT).replace("\\", "/")


def fail(message):
    errors.append(message)


def read(path):
    with open(path, encoding="utf-8") as handle:
        return handle.read()


def strip_code(text):
    """去掉围栏代码块内容，避免示例代码触发链接/标题误报。"""
    out = []
    in_code = False
    for line in text.splitlines():
        if FENCE_RE.match(line):
            in_code = not in_code
            out.append("")
            continue
        out.append("" if in_code else line)
    return "\n".join(out)


def slug(heading):
    kept = []
    for ch in heading.strip().lower():
        if ch.isalnum() or ch in "-_ ":
            kept.append(ch)
    return "".join(kept).replace(" ", "-")


def collect_anchors(text):
    anchors = set()
    for line in strip_code(text).splitlines():
        match = HEADING_RE.match(line)
        if match:
            anchors.add(slug(match.group(2)))
    return anchors


def check_headings(path, text):
    prev = 0
    for number, line in enumerate(strip_code(text).splitlines(), start=1):
        match = HEADING_RE.match(line)
        if not match:
            continue
        level = len(match.group(1))
        if prev and level > prev + 1:
            fail("%s:%d 标题层级跳级（h%d -> h%d）：%s" % (rel(path), number, prev, level, match.group(2)))
        prev = level


def check_links(path, text, anchors_by_file):
    for match in LINK_RE.finditer(strip_code(text)):
        target = match.group(1).strip()
        if target.startswith(("http://", "https://", "mailto:")):
            continue
        file_part, _, anchor = target.partition("#")
        if not file_part:
            resolved = os.path.normpath(path)
        else:
            file_part = file_part.split("?", 1)[0]
            resolved = os.path.normpath(os.path.join(os.path.dirname(path), file_part))
        stats["links"] += 1
        if not os.path.exists(resolved):
            fail("%s 链接目标不存在：%s" % (rel(path), target))
            continue
        if anchor and resolved.lower().endswith(".md"):
            anchors = anchors_by_file.get(resolved)
            if anchors is None:
                anchors = collect_anchors(read(resolved))
                anchors_by_file[resolved] = anchors
            if anchor.lower() not in anchors:
                fail("%s 锚点不存在：%s" % (rel(path), target))


def check_manifest():
    if not os.path.isfile(MANIFEST):
        fail("缺少 spec/MANIFEST.yaml")
        return None, [], []
    text = read(MANIFEST)
    version_match = re.search(r"^spec_version:\s*(\S+)\s*$", text, re.M)
    version = version_match.group(1) if version_match else None
    if not version:
        fail("spec/MANIFEST.yaml 缺少 spec_version")

    docs = []
    in_docs = False
    for line in text.splitlines():
        if re.match(r"^[A-Za-z_]+:", line):
            in_docs = line.startswith("docs:")
        match = re.match(r"^\s+-\s+file:\s*(\S+)\s*$", line)
        if in_docs and match:
            docs.append(match.group(1))
    for doc in docs:
        if not os.path.isfile(os.path.join(SPEC, doc)):
            fail("MANIFEST 登记的文档不存在：spec/%s" % doc)
    top_docs = sorted(
        name for name in os.listdir(SPEC)
        if name.endswith(".md") and name != "README.md" and os.path.isfile(os.path.join(SPEC, name))
    )
    for name in top_docs:
        if name not in docs:
            fail("顶层规格文档未登记到 MANIFEST docs：spec/%s" % name)

    readme_text = read(os.path.join(SPEC, "README.md"))
    readme_targets = set()
    for match in LINK_RE.finditer(strip_code(readme_text)):
        target = match.group(1).strip().split("#", 1)[0]
        if target and not target.startswith(("http://", "https://", "mailto:")):
            readme_targets.add(os.path.normpath(os.path.join(SPEC, target)).replace("\\", "/"))
    for doc in docs:
        if doc == "glossary.md" or doc.endswith(".md"):
            target = os.path.normpath(os.path.join(SPEC, doc)).replace("\\", "/")
            if target not in readme_targets:
                fail("spec/README.md 未链接顶层文档：%s" % doc)

    path_keys = (
        "index", "implementation_log", "change_checklist", "feature_template", "template",
        "checker", "changelog", "constitution", "roadmap", "references", "quality", "traceability",
    )
    for key in path_keys:
        match = re.search(r"^\s*%s:\s*(\S+)\s*$" % key, text, re.M)
        if not match:
            fail("MANIFEST 缺少 %s 路径" % key)
            continue
        target = os.path.normpath(os.path.join(SPEC, match.group(1)))
        if not os.path.exists(target):
            fail("MANIFEST %s 指向的路径不存在：%s" % (key, match.group(1)))

    diagrams = []
    in_diagrams = False
    for line in text.splitlines():
        if re.match(r"^[A-Za-z_]+:", line):
            in_diagrams = line.startswith("diagrams:")
        if in_diagrams:
            match = re.match(r"^\s+-\s+(\S+)\s*$", line)
            if match:
                diagrams.append(match.group(1))
    for diagram in diagrams:
        if not os.path.isfile(os.path.join(SPEC, diagram)):
            fail("MANIFEST 登记的图不存在：spec/%s" % diagram)
    diagram_dir = os.path.join(SPEC, "diagrams")
    if os.path.isdir(diagram_dir):
        for name in sorted(os.listdir(diagram_dir)):
            if name.endswith(".svg") and ("diagrams/" + name) not in diagrams:
                fail("图未登记到 MANIFEST diagrams：spec/diagrams/%s" % name)
    return version, docs, diagrams


def check_adrs():
    adr_dir = os.path.join(SPEC, "adr")
    index_path = os.path.join(adr_dir, "README.md")
    if not os.path.isfile(index_path):
        fail("缺少 spec/adr/README.md")
        return
    index_text = read(index_path)
    files = sorted(
        name for name in os.listdir(adr_dir)
        if re.match(r"^ADR-\d{4}-.+\.md$", name)
    )
    stats["adrs"] = len(files)
    numbers = []
    for name in files:
        match = re.match(r"^ADR-(\d{4})-", name)
        numbers.append(int(match.group(1)))
        if name not in index_text:
            fail("ADR 未登记在 spec/adr/README.md：%s" % name)
        path = os.path.join(adr_dir, name)
        text = read(path)
        first_line = text.splitlines()[0] if text.splitlines() else ""
        if not re.match(r"^# ADR-\d{4} · .+", first_line):
            fail("%s 首行应为 '# ADR-NNNN · 标题'" % rel(path))
        status = re.search(r"^- 状态：(.+)$", text, re.M)
        allowed = ("Accepted", "Proposed", "Rejected", "Deprecated", "Superseded by")
        if not status:
            fail("%s 缺少 '- 状态：' 行" % rel(path))
        elif not status.group(1).strip().startswith(allowed):
            fail("%s 状态不在允许值（%s）：%s" % (rel(path), "/".join(allowed), status.group(1).strip()))
        if not re.search(r"^- 日期：\d{4}-\d{2}-\d{2}\s*$", text, re.M):
            fail("%s 缺少合法的 '- 日期：YYYY-MM-DD'" % rel(path))
        for section in ("背景", "决策", "后果", "备选方案"):
            if not re.search(r"^##\s+%s" % section, text, re.M):
                fail("%s 缺少 '## %s…' 章节" % (rel(path), section))
    if numbers and numbers != list(range(1, len(numbers) + 1)):
        fail("ADR 编号不连续：%s" % numbers)
    if "_template.md" not in index_text:
        fail("spec/adr/README.md 未引用 _template.md 模板")


def check_headers_and_versions(version, docs):
    header_re = re.compile(r"^> 状态：.*版本：", re.M)
    for doc in docs:
        path = os.path.join(SPEC, doc)
        if os.path.isfile(path) and not header_re.search(read(path)):
            fail("规格文档缺少 '> 状态：… 版本：…' 头部：spec/%s" % doc)
    if not version:
        return
    for path in (os.path.join(SPEC, "README.md"), os.path.join(SPEC, "00-product-overview.md"), os.path.join(ROOT, "README.md")):
        if os.path.isfile(path) and version not in read(path):
            fail("版本口径不一致：%s 未包含 %s" % (rel(path), version))


def check_secret_scan():
    targets = []
    for base, _, names in os.walk(SPEC):
        for name in names:
            if name.endswith(".md"):
                targets.append(os.path.join(base, name))
    for name in ("AGENTS.md", "CHANGELOG.md", ".env.example"):
        path = os.path.join(ROOT, name)
        if os.path.isfile(path):
            targets.append(path)
    ipv4 = re.compile(r"(?<![\d.])(?:\d{1,3}\.){3}\d{1,3}(?![\d.])")
    allowed_ips = {"127.0.0.1", "0.0.0.0"}
    private_key = re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")
    aws_key = re.compile(r"\bAKIA[0-9A-Z]{16}\b")
    url_re = re.compile(r"(?:jdbc:mysql|redis)://([^\s/`'\"?)]+)")
    for path in targets:
        for number, line in enumerate(read(path).splitlines(), start=1):
            for match in ipv4.finditer(line):
                if match.group(0) not in allowed_ips:
                    fail("%s:%d 疑似真实 IPv4 地址：%s" % (rel(path), number, match.group(0)))
            if private_key.search(line):
                fail("%s:%d 疑似私钥" % (rel(path), number))
            if aws_key.search(line):
                fail("%s:%d 疑似云 AccessKey" % (rel(path), number))
            for match in url_re.finditer(line):
                host = match.group(1)
                if ":" in host and "@" in host:
                    host = host.rsplit("@", 1)[1]
                hostname = host.split(":", 1)[0]
                if not hostname or hostname.startswith("<") or hostname in ("127.0.0.1", "localhost", "example.invalid"):
                    continue
                fail("%s:%d 疑似非占位数据库/Redis 主机：%s" % (rel(path), number, hostname))


def check_ci():
    ci = os.path.join(ROOT, ".github", "workflows", "ci.yml")
    if not os.path.isfile(ci):
        fail("缺少 .github/workflows/ci.yml")
        return
    if "spec-check.py" not in read(ci):
        fail("CI 工作流尚未接入 scripts/spec-check.py")


def main():
    version, docs, _ = check_manifest()
    check_adrs()
    check_headers_and_versions(version, docs or [])

    md_files = []
    for base, _, names in os.walk(SPEC):
        for name in sorted(names):
            if name.endswith(".md"):
                md_files.append(os.path.join(base, name))
    for name in ("AGENTS.md", "README.md", "CHANGELOG.md"):
        path = os.path.join(ROOT, name)
        if os.path.isfile(path):
            md_files.append(path)
    anchors_by_file = {}
    for path in md_files:
        text = read(path)
        stats["files"] += 1
        check_headings(path, text)
        check_links(path, text, anchors_by_file)

    check_secret_scan()
    check_ci()

    print("spec-check: %d markdown files, %d local links, %d ADRs, version %s" % (
        stats["files"], stats["links"], stats["adrs"], version or "?"))
    if errors:
        print("发现 %d 个问题：" % len(errors))
        for item in errors:
            print("  - " + item)
        return 1
    print("全部通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())
