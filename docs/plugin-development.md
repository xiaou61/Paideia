# Plugento 插件开发指南（0.0.1-rc.1）

## 1. 插件是什么

一个插件 = 一个目录，放在仓库 `plugins/<id>/` 下（或通过管理端后续安装），包含：

```
plugins/<id>/
  plugin.json        # 必需：清单
  server.py          # MCP stdio server（工具插件必须有 runtime）
  skills/*.md        # 可选：技能（提示词模板）
  README.md          # 可选
```

插件可以是任何语言，只要实现 **MCP 协议（stdio）**；Plugento 用官方 MCP Java SDK 拉起子进程并调用 `tools/list` / `tools/call`。

## 2. plugin.json

```json
{
  "apiVersion": "plugento/v1",
  "id": "my-plugin",
  "name": "示例插件",
  "version": "0.1.0",
  "kind": "tool-plugin",
  "contractVersion": "tools/v1",
  "description": "这个插件做什么",
  "trustLevel": "community",
  "runtime": {
    "type": "stdio",
    "command": ["python", "server.py"],
    "cwd": ".",
    "timeoutSeconds": 60
  },
  "skills": [
    { "key": "my-skill", "name": "示例技能", "description": "……", "file": "skills/example.md" }
  ]
}
```

- `id`：小写字母 / 数字 / 连字符；工具名对外统一为 `{id}__{toolName}`。
- `trustLevel`：
  - `builtin` / `verified`：只读工具（MCP `annotations.readOnlyHint = true`）直接执行；
  - `community`（默认）：**所有工具都先弹确认卡**，即使标了只读（对齐 MCP 规范：annotations 仅在可信服务器上才可信）。
- `runtime`：目前支持 `stdio`（`command` 为参数数组）；若 `command[0]` 是 `http://` / `https://` 则按 Streamable HTTP MCP 端点连接（预留给第三方 MCP 平台）。
- 进程环境变量会注入 `PLUGENTO_ARTIFACT_DIR`（产出文件目录）；清单 `config` 中声明的每个字段（已保存值优先，否则默认值）会以 `PLUGENTO_CONFIG_<key>` 注入，如 `PLUGENTO_CONFIG_maxTextLength`。管理端保存配置后，下一次工具调用会自动重建插件进程使新配置生效。

## 3. 工具定义

在 MCP `tools/list` 中返回工具，建议填写 annotations：

- 只读工具：`"annotations": {"readOnlyHint": true, "destructiveHint": false}`
- 会写文件 / 改系统：`"annotations": {"readOnlyHint": false, "destructiveHint": true}` —— 一定会弹确认卡。

### 产出文件约定

工具把文件写到环境变量 `PLUGENTO_ARTIFACT_DIR` 指定的目录，并在 `tools/call` 结果里声明：

```json
{
  "content": [{ "type": "text", "text": "已生成差异表" }],
  "structuredContent": {
    "artifacts": [{ "file": "差异表.xlsx", "name": "差异表.xlsx" }]
  },
  "isError": false
}
```

核心会校验文件不逃出产出目录、登记 `files(ARTIFACT)` 并推 `artifact.created` SSE 事件；文件可在工作台右侧下载。

## 4. Python SDK 与模板

- SDK：`sdk/plugin-sdk-python/plugento_sdk.py`（处理 `initialize` / `notifications/initialized` / `ping` / `tools/list` / `tools/call`）
- 模板：`plugins/_template/`（复制为 `plugins/<你的 id>/` 后修改）
- 示例：
  - `plugins/excel/`：Excel / CSV 对账插件（4 个工具 + 技能「两表对账」，`trustLevel: verified`）
  - `plugins/text-tools/`：文本统计插件（`trustLevel: community`，用于验证未验证插件的确认策略）

用 SDK 写一个工具：

```python
from plugento_sdk import Plugin

plugin = Plugin(name="my-plugin", version="0.1.0")

@plugin.tool("hello", "向某人问好", {
    "type": "object",
    "properties": {"name": {"type": "string"}},
    "required": ["name"],
}, read_only=True)
def hello(args):
    return "你好，" + args["name"]

if __name__ == "__main__":
    plugin.serve()
```

其他语言直接实现 MCP stdio server + 上述 `plugin.json` 即可（官方 MCP SDK 支持 Python / TypeScript / Java 等）。

## 5. 加载与调试

- 把插件目录放进 `plugins/`（或设置环境变量 `PLUGENTO_EXTENSIONS_DIR` 指向别处），重启后端即可自动加载（启动日志会打印 `已加载工具插件：<id>`）。
- 管理端（`frontend/apps/admin`，端口 5174）的「扩展管理」页可以查看清单、启停插件、上传 zip 安装插件（安装目录 `plugento.extensions.install-dir`，默认 `data/extensions`）；「槽位绑定」页用中文卡片展示 14 个槽位，可拖拽或点击切换 Harness / MCP Host / 模型 Provider / 文件存储等实现。
- 插件 stderr 会写到后端日志（`[plugin:<id>]` 前缀），不要往 stdout 写日志（stdout 专用于 MCP 协议）。

## 6. 外部 Harness（ACP）

设置 `PLUGENTO_ACP_COMMAND`（如 `goose acp`）后，后端会登记扩展 `harness-acp`（槽位 `HARNESS`），可在管理端「槽位绑定」把它设为当前 Harness，用 Agent Client Protocol v1 的外部 agent 进程替换内置薄循环。
