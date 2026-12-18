# Plugento Channel SDK

渠道（Channel）槽位用于把 Plugento 的事件投递到企业 IM / Webhook，也用于把外部消息转成工作台事件。
内核契约在 `io.github.xiaou61.plugento.kernel.api.channel.ChannelAdapter`，默认 Web 实现是 `WebChannelAdapter`。

## 协议约定

1. 每个渠道实现声明 `channelType()`（如 `web` / `wecom` / `dingtalk` / `feishu`）。
2. 出站事件通过 `deliver(destination, eventType, payload)` 投递；`eventType` 与 RunEventHub 事件同名：`run.started`、`message.delta`、`message.done`、`tool.started`、`tool.finished`、`confirmation.required`、`run.finished`。
3. 入站 Webhook 推荐使用 `channel_sdk.verify_signature()` 校验签名，再把消息提交到会话接口。

## Python 辅助

```python
from channel_sdk import ChannelMessage, verify_signature

if not verify_signature(secret, timestamp, raw_body, signature):
    raise PermissionError("bad signature")
message = ChannelMessage.from_webhook(raw_body)
```
