# ADR-0008 · 扩展配置加密存储与环境变量注入

- 状态：Accepted
- 日期：2026-12-19
- 相关：[extensions/extensions-and-slots.md](../extensions/extensions-and-slots.md)、[operations/security-and-config.md](../operations/security-and-config.md)

## 背景

工具插件（如 `text-tools`）需要运行期可配置参数，其中可能包含密钥；同时插件已安装/已启动的连接需要在不重启后端的情况下使用新配置。

## 决策

1. 插件清单 `plugin.json` 可声明 `config[]`（key/label/type/secret/required/default/description/options），核心校验 schema。
2. 配置持久化到 `extension_configs(installation_id, config_key, value_enc, is_secret)`；`secret=true` 字段用 `SecretBox`（AES-256-GCM，`PLUGENTO_SECRET_KEY` 派生密钥）加密，接口只回显非 secret 值与 `configuredSecrets`，secret 留空表示保持原值。
3. 启动插件子进程时，对每个已保存值（否则默认值）注入环境变量 `PLUGENTO_CONFIG_<key>`，并注入 `PLUGENTO_ARTIFACT_DIR`。
4. 保存配置后调用 `ToolRegistry.resetProvider(pluginId)` 关闭旧进程，下一次工具调用懒重建，使新配置生效。
5. 配置变更写审计 `extension.config.update`，敏感值脱敏；插件 stderr 进入每插件 200 行环形缓冲，经 `/extensions/{id}/logs` 查询。
6. 安装 zip 限制 20MB，版本归档 `.versions`，支持历史查询与回滚（`extension.rollback`）。

## 后果

- 正面：插件配置可视化、密钥不落明文/不回显/不入审计；配置生效无需重启；具备安装/回滚/日志/健康运维能力。
- 代价：`SecretBox` 未配置密钥时加解密失败，部署必须配置 `PLUGENTO_SECRET_KEY`；子进程需重新启动才能感知配置变化。
- 约束：子进程环境变量当前继承宿主环境（已知限制）；secret 以环境变量明文存在于子进程，需低权限运行后端。

## 备选方案与否决原因

- 配置文件写入插件目录：易被仓库误提交且无法加密回显控制，否决。
- 每次调用通过 MCP 参数传配置：需要改造第三方插件协议，兼容性差，否决。

## 参考

- 提交 `51e2f10f`
- `ExtensionAdminService`、`ExtensionConfigResolver`、`McpToolProvider`
