# Plugento 插件模板

1. 复制整个目录到 `plugins/<你的插件 id>/`（目录名与 `plugin.json` 里的 `id` 一致，只允许小写字母、数字、连字符）。
2. 改 `plugin.json`：`id` / `name` / `description` / `runtime.command`；需要配置项时加 `config` 数组。
3. 在 `server.py` 里用 `@plugin.tool(...)` 注册工具；需要产出文件时写到环境变量 `PLUGENTO_ARTIFACT_DIR` 目录，并在返回值第二项里声明：
   `return "已生成", {"artifacts": [{"file": "结果.xlsx", "name": "结果.xlsx"}]}, False`
4. 把整个目录打包成 zip 后，也可以在后端管理端（`frontend/apps/admin`，端口 5174）的「扩展」页上传安装；或直接放进 `plugins/` 重启后端自动加载。

标准库依赖说明：`plugento_sdk.py` 在 `sdk/plugin-sdk-python/` 下；若把插件分发到仓库外，请把该文件一并复制到插件目录并改 import。
