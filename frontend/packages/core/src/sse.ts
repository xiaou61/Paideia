export type SseHandler = (event: string, data: Record<string, unknown>) => void;

/**
 * 订阅 Plugento 的 SSE 事件流（fetch 流，同源自动携带 HttpOnly Cookie 会话）。
 * 每个事件的 data 是 JSON 对象；解析失败的片段会忽略。
 */
export async function streamSse(path: string, _token: string, onEvent: SseHandler): Promise<void> {
  const response = await fetch(path, {
    credentials: 'same-origin',
  });
  if (!response.ok || !response.body) {
    throw new Error(`无法连接事件流（HTTP ${response.status}）`);
  }
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer = (buffer + decoder.decode(value, { stream: true })).replace(/\r\n/g, '\n');
    let boundary = buffer.indexOf('\n\n');
    while (boundary >= 0) {
      const raw = buffer.slice(0, boundary);
      buffer = buffer.slice(boundary + 2);
      let event = 'message';
      let data = '';
      for (const line of raw.split('\n')) {
        if (line.startsWith('event:')) event = line.slice(6).trim();
        else if (line.startsWith('data:')) data += line.slice(5).trim();
      }
      if (data) {
        try {
          onEvent(event, JSON.parse(data) as Record<string, unknown>);
        } catch {
          // 忽略无法解析的片段
        }
      }
      boundary = buffer.indexOf('\n\n');
    }
  }
}
