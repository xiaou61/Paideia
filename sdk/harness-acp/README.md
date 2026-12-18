# ACP Harness 适配

Plugento 的 `HARNESS` 槽位支持通过 **ACP（Agent Client Protocol）v1** 接入外部 Agent 进程，
实现位于 `backend/plugento-builtin-harness/src/main/java/io/github/xiaou61/plugento/builtin/harness/acp/AcpHarnessEngine.java`。

## 启用方式

启动时设置环境变量（或系统属性）：

```bash
export PLUGENTO_ACP_COMMAND="goose acp"
```

应用会登记 `harness-acp` 扩展并在管理端「槽位绑定」里可选；切换绑定即可替换默认薄循环 Harness。

## 协议流程

1. 宿主通过 stdio 发送 JSON-RPC `initialize`（protocolVersion `1`）；
2. `session/new` 创建会话（传入 cwd）；
3. `session/prompt` 发送用户提示，接收 `session/update` 通知（文本增量、工具调用、工具结果等）；
4. 映射为内核 `HarnessEvent`（`TextDelta` / `ToolRequested` / `ToolFinished` / `RunCompleted` / `RunFailed`）。

参考实现测试：`backend/plugento-builtin-harness/src/test/java/.../AcpHarnessEngineTest.java`
与假 Agent `src/test/resources/fake_acp_agent.py`。
