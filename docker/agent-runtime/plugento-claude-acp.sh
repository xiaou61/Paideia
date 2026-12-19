#!/bin/sh
# Claude Code 运行底座：用 OpenClaude（Claude Code 兼容 CLI）连接 OpenAI 兼容模型，经旧版 claude-code-acp 适配器提供 ACP。
set -eu
export CLAUDE_CODE_USE_OPENAI="${CLAUDE_CODE_USE_OPENAI:-1}"
export CLAUDE_CODE_EXECUTABLE="${CLAUDE_CODE_EXECUTABLE:-/usr/local/bin/openclaude}"
export CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC="${CLAUDE_CODE_DISABLE_NONESSENTIAL_TRAFFIC:-1}"
exec claude-code-acp "$@"
