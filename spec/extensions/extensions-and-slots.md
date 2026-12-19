# 06 · 扩展、槽位与 SDK

> 状态：Active · 版本：`0.0.1-rc.1` · 更新：2026-12-19

## 1. 扩展类型

- **内置扩展（builtin）**：随应用启动注册，16 个 manifest（14 个槽位默认实现中 EXECUTOR/POLICY 各多一个替代实现，见 [architecture/overview.md](../architecture/overview.md#3-14-个能力槽位)）。`ExtensionManager` 启动时登记，管理端列表标记 `builtin=true`。
- **工具插件（tool-plugin）**：外部目录 `plugins/<id>/` 或管理端 zip 安装；实现 MCP（stdio 或 Streamable HTTP）并由 `McpToolProvider` 接入 `ToolRegistry`。
- **外部 Harness（harness-acp）**：设置 `PLUGENTO_ACP_COMMAND` 后登记为 `HARNESS` 槽位可选实现，通过 Agent Client Protocol v1 驱动外部 Agent 进程。
- **外部运行底座（可选模块）**：Codex / Claude Code / Pi 等完整运行时作为 Agent 的 `runtime_kind` 可选底座，**不使用槽位**，由独立模块 `plugento-external-agent` 提供 ACP + Docker 沙箱，详见 [agents/agents-and-skills.md](../agents/agents-and-skills.md) 与 [architecture/overview.md](../architecture/overview.md)。

## 2. 插件清单 `plugin.json`

```json
{
  "apiVersion": "plugento/v1",
  "id": "excel",
  "name": "Excel 表格",
  "version": "0.1.0",
  "kind": "tool-plugin",
  "contractVersion": "tools/v1",
  "description": "……",
  "trustLevel": "verified",
  "runtime": {
    "type": "stdio",
    "command": ["python", "server.py"],
    "cwd": ".",
    "timeoutSeconds": 60
  },
  "skills": [
    { "key": "excel-reconcile", "name": "两表对账", "description": "……", "file": "skills/excel-reconcile.md" }
  ],
  "config": [
    { "key": "maxTextLength", "label": "最大文本长度", "type": "number", "default": "10000", "required": false, "description": "……" },
    { "key": "apiToken", "label": "示例密钥", "type": "secret", "required": false, "description": "……" }
  ]
}
```

校验字段：`apiVersion`（只接受 `plugento/v1`）、`id`（小写字母/数字/连字符）、`name`、`version`、`kind`、`trustLevel`、`minHostVersion`（低于宿主版本拒绝）、`config`（key/label/type/secret/required/default/description/options）、`capabilities`、`resource`、`skills[]`（key/name/description/file 存在且不逃逸）；未知/非法字段拒绝。`runtime.command[0]` 为 `http://`/`https://` 时按 Streamable HTTP MCP 端点连接（预留）。

## 3. 信任等级与确认策略

| trustLevel | 规则 |
| --- | --- |
| `builtin` / `verified` | MCP `annotations.readOnlyHint=true` 的只读工具可直接执行；非只读工具仍按 Policy 处理 |
| `community`（默认） | 所有工具都需用户确认（不信任 annotations），用于第三方/示例插件如 `text-tools` |

- 默认 `POLICY` 槽位实现 `builtin-policy-trust` 即按上述规则判定；`builtin-policy-strict` 要求所有工具都确认，可在槽位绑定切换。
- 需要确认时 Run 进入 `WAITING_CONFIRMATION`，工作台出现确认卡，`POST /runs/{runId}/confirm {stepId, approve}` 后继续或拒绝（步骤状态 `DENIED`）。
- 工具名对外统一 `{pluginId}__{toolName}`。
- 仓库内两个示例插件：`plugins/excel`（`verified`，4 个工具 + 技能 `excel-reconcile`）、`plugins/text-tools`（`community`，带 config schema 示例含 secret 字段）；模板 `plugins/_template`。

## 4. 插件运行时

- `McpToolProvider` 通过 `McpHost`（`StdioMcpHost`，官方 MCP Java SDK）懒启动子进程，缓存工具清单与进程连接；启动失败记录 `lastError` 与 stderr。
- 进程环境变量：继承宿主环境 + `PLUGENTO_ARTIFACT_DIR`（产出目录）+ 清单 `config` 的每个字段 `PLUGENTO_CONFIG_<key>`（已保存值优先，否则默认值；secret 字段以明文仅注入子进程环境，不落日志）。
- 保存配置后 `ToolRegistry.resetProvider(pluginId)` 关闭旧连接，下一次工具调用重建进程，使新配置/新版本生效。
- stderr 按插件 id 写入环形缓冲（`StdioMcpHost` 最多保留 500 行；`GET /extensions/{id}/logs?tail=` 默认 200，取值夹在 1~500；health 取最近 50 行），stdout 专用于 MCP 协议。
- `run_once`/`exception` 处理：超时遵循 `runtime.timeoutSeconds`。
- 产出文件：工具结果 `structuredContent.artifacts[{file,name}]` 指向 `PLUGENTO_ARTIFACT_DIR` 内文件；核心校验路径不逃出目录，复制登记为 `files(kind=ARTIFACT)`，推送 `artifact.created` SSE。

## 5. 扩展生命周期

1. **发现/加载**：启动扫描 `plugins/`（`PLUGENTO_EXTENSIONS_DIR`）与安装目录（`PLUGENTO_EXTENSIONS_INSTALL_DIR`，默认 `data/extensions`），登记 manifest、技能与工具提供者；注册 `extension_installations`。
2. **zip 安装**：`POST /api/v1/extensions/install`（multipart zip，≤20MB，防 zip-slip/路径逃逸、校验必须含单一插件清单与 id 匹配）；解压到安装目录；当前版本归档到 `.versions/<pluginId>/<safeVersion>-<millis>`；更新/插入 `extension_installations` 与 `extension_install_versions`（`clearActive` 后插入 active）；注册工具与技能。审计 `extension.install`。
3. **配置**：`GET/PUT /api/v1/extensions/{id}/config`。secret 字段用 `SecretBox`（AES-256-GCM，`enc:v1:` 前缀）存入 `extension_configs.value_enc`，接口只回显非 secret 值和 `configuredSecrets`；secret 留空表示保持原值。审计 `extension.config.update` 且脱敏。
4. **启停**：`PATCH /api/v1/extensions/{id} {enabled}` → `extension_installations.enabled` + `ToolRegistry.setEnabled`；停用工具不参与模型可见列表。审计 `extension.update`。
5. **版本历史与回滚**：`GET /extensions/{id}/versions`；`POST /versions/{version}/rollback` 校验归档在 `.versions` 内且 manifest id 一致，覆盖运行目录并切 active。审计 `extension.rollback`。
6. **日志/健康**：`GET /extensions/{id}/logs?tail=200`、`GET /extensions/{id}/health` 供管理端抽屉展示运行状态、连接状态、lastError、stderr 日志。

## 6. 槽位管理

- `SlotRegistry` 维护 14 个 `SlotType` 的已登记实现与 active 实现；`register` 登记并激活、`offer` 仅登记、`bind` 切换并写 `capability_bindings`。
- `GET /api/v1/slots` 返回中文 `label/description/currentExtensionId/options`；`PUT /api/v1/slots/{slot}/binding {extensionId}` 校验实现类型后切换。审计 `slot.bind`。
- 管理端拖拽或点击切换；14 槽位分组见 [frontend/ux.md](../frontend/ux.md#52-页面清单)。
- 约束：同一时刻每槽位仅一个 active 实现；持久化后重启由启动装配恢复（当前 rc.1 以内存 `SlotRegistry` 为运行真值，绑定记录落库供展示/审计）。

## 7. SDK 与开发工具

| SDK/目录 | 语言 | 用途 |
| --- | --- | --- |
| `sdk/plugin-sdk-python/plugento_sdk.py` | Python | MCP stdio 工具插件最小服务端（initialize/ping/tools/list/tools/call），`@plugin.tool(..., read_only=)` |
| `sdk/plugin-sdk-ts/` | TypeScript/JS | TS 插件 SDK（`index.js` + `index.d.ts` + `test/plugin.test.mjs`） |
| `sdk/plugin-sdk-java/` | Java | `io.github.xiaou61.plugento.pluginsdk.*` 最小插件 SDK，CI 用 `javac` 编译检查 |
| `plugento-extension-sdk-java`（Maven 模块） | Java | 宿主内扩展 SDK：`ExtensionManifestBuilder`、`ConfigField`、`SlotRegistration`、`PlugentoExtension`、testkit（`ScriptedModelProvider`、`TempDirFileStorage`） |
| `sdk/channel-sdk/` | Python | 渠道接入 SDK（对应 `CHANNEL` 槽位 `ChannelAdapter`） |
| `sdk/harness-acp/` | 文档 | 外部 Harness 接入说明（ACP v1） |
| `sdk/ui-sdk/` | 文档 | 插件 UI 协议 `plugin-ui/v1`（iframe + postMessage） |

开发指南：[docs/plugin-development.md](../../docs/plugin-development.md)；后台测试：`McpToolProviderTest`、`ExtensionManifestBuilderTest`、`CommunityPluginTrustTest`、`ExcelReconcilePocTest`。

## 8. 安全边界（必须保持）

- zip 与 manifest 解压/读取均做路径规范化，禁止 `..`、绝对路径、符号链接逃逸；插件技能 `file` 同样校验。
- 插件配置的 secret 只加密存储、不回显、不写日志/审计（审计中脱敏为 `******`）；不得把真实密钥写入仓库的 `plugin.json` 或文档。
- 子进程当前继承宿主进程环境变量，再追加 `PLUGENTO_ARTIFACT_DIR` 与插件自身声明的 `PLUGENTO_CONFIG_*`。因此部署时后端进程环境必须只包含必要变量、以最小权限运行；后续若改为白名单构造子进程环境，需评估插件兼容性并记录 ADR。
- 第三方扩展默认 `community` 信任等级：所有工具需用户确认。
