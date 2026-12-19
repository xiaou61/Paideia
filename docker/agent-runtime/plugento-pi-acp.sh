#!/bin/sh
# Pi 运行底座：按 OPENAI_* 环境变量写入 Pi 自定义 provider 配置后启动 pi-acp。
set -eu
: "${OPENAI_BASE_URL:?OPENAI_BASE_URL is required}"
: "${OPENAI_MODEL:?OPENAI_MODEL is required}"
: "${OPENAI_API_KEY:?OPENAI_API_KEY is required}"
DIR="${PI_CODING_AGENT_DIR:-/root/.pi/agent}"
mkdir -p "$DIR"
cat > "$DIR/models.json" <<JSON
{
  "providers": {
    "custom": {
      "baseUrl": "${OPENAI_BASE_URL}",
      "api": "openai-completions",
      "apiKey": "${OPENAI_API_KEY}",
      "compat": { "supportsDeveloperRole": false, "supportsReasoningEffort": false },
      "models": [
        { "id": "${OPENAI_MODEL}", "name": "${OPENAI_MODEL}", "reasoning": false, "input": ["text"], "contextWindow": 128000, "maxTokens": 8192 }
      ]
    }
  }
}
JSON
cat > "$DIR/settings.json" <<JSON
{ "defaultProvider": "custom", "defaultModel": "${OPENAI_MODEL}", "quietStartup": true }
JSON
exec pi-acp "$@"
