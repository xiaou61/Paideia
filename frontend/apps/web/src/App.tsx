import { FormEvent, useEffect, useRef, useState } from 'react';

type User = {
  id: number;
  username: string;
  displayName: string;
  role: string;
  workspaceId: number;
};

type Session = {
  id: number;
  title: string;
  createdAt: string;
  updatedAt: string;
};

type Message = {
  id: number;
  role: string;
  content: string;
  runId: number | null;
  createdAt: string;
};

type SessionDetail = {
  session: Session;
  messages: Message[];
};

type LoginResult = {
  accessToken: string;
  refreshToken: string;
  expiresInSeconds: number;
  user: User;
};

const TOKEN_KEY = 'plugento.accessToken';

async function request<T>(path: string, token: string | null, init?: RequestInit): Promise<T> {
  const response = await fetch(path, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(init?.headers ?? {}),
    },
  });
  if (!response.ok) {
    let message = `请求失败（HTTP ${response.status}）`;
    try {
      const body = await response.json();
      if (body?.error) message = body.error;
    } catch {
      // 忽略非 JSON 错误体
    }
    throw new Error(message);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

async function streamRun(
  runId: number,
  token: string,
  onEvent: (event: string, data: Record<string, unknown>) => void,
): Promise<void> {
  const response = await fetch(`/api/v1/runs/${runId}/events?afterSeq=0`, {
    headers: { Authorization: `Bearer ${token}` },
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

export default function App() {
  const [token, setToken] = useState<string | null>(() => localStorage.getItem(TOKEN_KEY));
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [sessions, setSessions] = useState<Session[]>([]);
  const [currentSessionId, setCurrentSessionId] = useState<number | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [input, setInput] = useState('');
  const [streamingText, setStreamingText] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const bottomRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!token) {
      setChecking(false);
      return;
    }
    request<User>('/api/v1/auth/me', token)
      .then((me) => {
        setUser(me);
        return loadSessions(token);
      })
      .catch(() => {
        localStorage.removeItem(TOKEN_KEY);
        setToken(null);
        setUser(null);
      })
      .finally(() => setChecking(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, streamingText]);

  async function loadSessions(activeToken: string) {
    const list = await request<Session[]>('/api/v1/sessions', activeToken);
    setSessions(list);
    return list;
  }

  async function openSession(sessionId: number, activeToken = token) {
    if (!activeToken) return;
    setCurrentSessionId(sessionId);
    setStreamingText('');
    setError('');
    const detail = await request<SessionDetail>(`/api/v1/sessions/${sessionId}`, activeToken);
    setMessages(detail.messages);
  }

  async function handleLogin(event: FormEvent) {
    event.preventDefault();
    setError('');
    try {
      const result = await request<LoginResult>('/api/v1/auth/login', null, {
        method: 'POST',
        body: JSON.stringify({ username, password }),
      });
      localStorage.setItem(TOKEN_KEY, result.accessToken);
      setToken(result.accessToken);
      setUser(result.user);
      setPassword('');
      const list = await loadSessions(result.accessToken);
      if (list.length > 0) {
        await openSession(list[0].id, result.accessToken);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    }
  }

  async function createSession() {
    if (!token) return;
    try {
      const created = await request<Session>('/api/v1/sessions', token, {
        method: 'POST',
        body: JSON.stringify({ title: '新会话' }),
      });
      await loadSessions(token);
      await openSession(created.id, token);
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建会话失败');
    }
  }

  async function sendMessage(event: FormEvent) {
    event.preventDefault();
    if (!token || !currentSessionId || busy || !input.trim()) return;
    const content = input.trim();
    setInput('');
    setBusy(true);
    setError('');
    setStreamingText('');
    setMessages((prev) => [
      ...prev,
      { id: Date.now(), role: 'USER', content, runId: null, createdAt: new Date().toISOString() },
    ]);
    let assistantText = '';
    try {
      const run = await request<{ id: number }>(`/api/v1/sessions/${currentSessionId}/runs`, token, {
        method: 'POST',
        body: JSON.stringify({ content }),
      });
      await streamRun(run.id, token, (type, data) => {
        if (type === 'message.delta' && typeof data.text === 'string') {
          assistantText += data.text;
          setStreamingText(assistantText);
        } else if (type === 'message.done' && typeof data.text === 'string') {
          assistantText = data.text;
          setStreamingText(assistantText);
        } else if (type === 'error' && typeof data.message === 'string') {
          setError(data.message);
        }
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : '发送失败');
    } finally {
      setBusy(false);
      try {
        const detail = await request<SessionDetail>(`/api/v1/sessions/${currentSessionId}`, token);
        setMessages(detail.messages);
        setStreamingText('');
        await loadSessions(token);
      } catch {
        // 保留当前界面，错误已在上面展示
      }
    }
  }

  async function logout() {
    localStorage.removeItem(TOKEN_KEY);
    setToken(null);
    setUser(null);
    setSessions([]);
    setMessages([]);
    setCurrentSessionId(null);
  }

  if (checking) {
    return <div className="center">加载中…</div>;
  }

  if (!token || !user) {
    return (
      <div className="login-page">
        <form className="login-card" onSubmit={handleLogin}>
          <h1>Plugento</h1>
          <p className="hint">插件化的企业 Agent 工作台</p>
          <label>
            用户名
            <input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" />
          </label>
          <label>
            密码
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              autoComplete="current-password"
            />
          </label>
          {error && <div className="error">{error}</div>}
          <button type="submit">登录</button>
          <p className="hint">开发环境种子账号：admin / plugento-dev</p>
        </form>
      </div>
    );
  }

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <strong>Plugento</strong>
          <button className="link" onClick={logout}>
            退出
          </button>
        </div>
        <div className="user-line">{user.displayName}（{user.role}）</div>
        <button className="new-session" onClick={createSession}>
          + 新会话
        </button>
        <div className="session-list">
          {sessions.map((session) => (
            <button
              key={session.id}
              className={session.id === currentSessionId ? 'session active' : 'session'}
              onClick={() => openSession(session.id)}
            >
              {session.title}
            </button>
          ))}
          {sessions.length === 0 && <div className="empty">还没有会话</div>}
        </div>
      </aside>

      <main className="chat">
        <header className="chat-header">会话</header>
        <section className="messages">
          {messages.length === 0 && !streamingText && (
            <div className="empty">新建会话后，在这里发第一条消息。</div>
          )}
          {messages.map((message) => (
            <div key={message.id} className={message.role === 'USER' ? 'bubble user' : 'bubble assistant'}>
              {message.content}
            </div>
          ))}
          {streamingText && <div className="bubble assistant">{streamingText}</div>}
          {error && <div className="error">{error}</div>}
          <div ref={bottomRef} />
        </section>
        <form className="composer" onSubmit={sendMessage}>
          <input
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder={currentSessionId ? '输入消息…' : '先在左侧新建会话'}
            disabled={!currentSessionId || busy}
          />
          <button type="submit" disabled={!currentSessionId || busy || !input.trim()}>
            {busy ? '生成中…' : '发送'}
          </button>
        </form>
      </main>
    </div>
  );
}
