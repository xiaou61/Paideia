import { ChangeEvent, FormEvent, useEffect, useRef, useState } from 'react';
import type { FileView, LoginResult, Message, Session, SessionDetail, Skill, User } from '@plugento/core';
import {
  apiLogin,
  apiRequest,
  clearToken as removeToken,
  getToken as readToken,
  setToken as storeToken,
  streamSse,
  uploadForm,
} from '@plugento/core';

type UploadedFile = FileView;

type ToolCard = {
  stepId: number;
  toolName: string;
  argumentsJson: string;
  status: 'running' | 'done' | 'error';
};

type PendingConfirmation = {
  runId: number;
  stepId: number;
  toolName: string;
  argumentsJson: string;
};

type Artifact = { fileId: number; name: string; mimeType?: string; size?: number };

function formatSize(size?: number): string {
  if (!size && size !== 0) return '';
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

export default function App() {
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [username, setUsername] = useState('admin');
  const [password, setPassword] = useState('');
  const [sessions, setSessions] = useState<Session[]>([]);
  const [currentSessionId, setCurrentSessionId] = useState<number | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [skills, setSkills] = useState<Skill[]>([]);
  const [selectedSkillKey, setSelectedSkillKey] = useState<string | null>(null);
  const [attachments, setAttachments] = useState<UploadedFile[]>([]);
  const [uploading, setUploading] = useState(false);
  const [input, setInput] = useState('');
  const [streamingText, setStreamingText] = useState('');
  const [toolCards, setToolCards] = useState<ToolCard[]>([]);
  const [pendingConfirmation, setPendingConfirmation] = useState<PendingConfirmation | null>(null);
  const [artifacts, setArtifacts] = useState<Artifact[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const bottomRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    if (!token) {
      setChecking(false);
      return;
    }
    apiRequest<User>('/api/v1/auth/me', token)
      .then((me) => {
        setUser(me);
        return Promise.all([loadSessions(token), loadSkills(token)]);
      })
      .catch(() => {
        removeToken();
        setToken(null);
        setUser(null);
      })
      .finally(() => setChecking(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, streamingText, toolCards, pendingConfirmation]);

  async function loadSessions(activeToken: string) {
    const list = await apiRequest<Session[]>('/api/v1/sessions', activeToken);
    setSessions(list);
    return list;
  }

  async function loadSkills(activeToken: string) {
    try {
      const list = await apiRequest<Skill[]>('/api/v1/skills', activeToken);
      setSkills(list);
    } catch {
      setSkills([]);
    }
  }

  async function openSession(sessionId: number, activeToken = token) {
    if (!activeToken) return;
    setCurrentSessionId(sessionId);
    setStreamingText('');
    setToolCards([]);
    setArtifacts([]);
    setPendingConfirmation(null);
    setAttachments([]);
    setError('');
    const detail = await apiRequest<SessionDetail>(`/api/v1/sessions/${sessionId}`, activeToken);
    setMessages(detail.messages);
  }

  async function handleLogin(event: FormEvent) {
    event.preventDefault();
    setError('');
    try {
      const result = await apiLogin(username, password);
      storeToken(result.accessToken);
      setToken(result.accessToken);
      setUser(result.user);
      setPassword('');
      const [list] = await Promise.all([loadSessions(result.accessToken), loadSkills(result.accessToken)]);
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
      const created = await apiRequest<Session>('/api/v1/sessions', token, {
        method: 'POST',
        body: JSON.stringify({ title: '新会话' }),
      });
      await loadSessions(token);
      await openSession(created.id, token);
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建会话失败');
    }
  }

  async function handleFiles(event: ChangeEvent<HTMLInputElement>) {
    const files = Array.from(event.target.files ?? []);
    event.target.value = '';
    if (!token || files.length === 0) return;
    setUploading(true);
    setError('');
    for (const file of files) {
      try {
        const form = new FormData();
        form.append('file', file);
        const uploaded = await uploadForm<UploadedFile>('/api/v1/files', token, form);
        setAttachments((prev) => [...prev, uploaded]);
      } catch (e) {
        setError(e instanceof Error ? e.message : '上传失败');
      }
    }
    setUploading(false);
  }

  function toggleSkill(skill: Skill) {
    const next = selectedSkillKey === skill.key ? null : skill.key;
    setSelectedSkillKey(next);
    if (next && !input.trim()) {
      setInput(`请使用「${skill.name}」处理我上传的附件。`);
    }
  }

  async function sendMessage(event: FormEvent) {
    event.preventDefault();
    if (!token || !currentSessionId || busy || !input.trim()) return;
    const content = input.trim();
    const attachmentIds = attachments.map((item) => item.id);
    const skillKey = selectedSkillKey;
    setInput('');
    setAttachments([]);
    setBusy(true);
    setError('');
    setStreamingText('');
    setToolCards([]);
    setArtifacts([]);
    setPendingConfirmation(null);
    setMessages((prev) => [
      ...prev,
      { id: Date.now(), role: 'USER', content, runId: null, createdAt: new Date().toISOString() },
    ]);
    try {
      const run = await apiRequest<{ id: number }>(`/api/v1/sessions/${currentSessionId}/runs`, token, {
        method: 'POST',
        body: JSON.stringify({ content, attachmentIds, skillKey }),
      });
      await streamSse(`/api/v1/runs/${run.id}/events?afterSeq=0`, token, (type, data) => {
        if (type === 'message.delta' && typeof data.text === 'string') {
          setStreamingText((prev) => prev + data.text);
        } else if (type === 'message.done' && typeof data.text === 'string') {
          setStreamingText(data.text);
        } else if (type === 'tool.started') {
          const stepId = Number(data.stepId);
          setToolCards((prev) => [
            ...prev,
            {
              stepId,
              toolName: String(data.toolName ?? ''),
              argumentsJson: String(data.argumentsJson ?? ''),
              status: 'running',
            },
          ]);
        } else if (type === 'tool.finished') {
          const stepId = Number(data.stepId);
          const isError = Boolean(data.error);
          setToolCards((prev) =>
            prev.map((card) => (card.stepId === stepId ? { ...card, status: isError ? 'error' : 'done' } : card)),
          );
        } else if (type === 'confirmation.required') {
          setPendingConfirmation({
            runId: run.id,
            stepId: Number(data.stepId),
            toolName: String(data.toolName ?? ''),
            argumentsJson: String(data.argumentsJson ?? ''),
          });
        } else if (type === 'artifact.created') {
          setArtifacts((prev) => [
            ...prev,
            {
              fileId: Number(data.fileId),
              name: String(data.name ?? '文件'),
              mimeType: String(data.mimeType ?? ''),
              size: Number(data.size ?? 0),
            },
          ]);
        } else if (type === 'error' && typeof data.message === 'string') {
          setError(data.message);
        }
      });
    } catch (e) {
      setError(e instanceof Error ? e.message : '发送失败');
    } finally {
      setBusy(false);
      setPendingConfirmation(null);
      try {
        const detail = await apiRequest<SessionDetail>(`/api/v1/sessions/${currentSessionId}`, token);
        setMessages(detail.messages);
        setStreamingText('');
        await loadSessions(token);
      } catch {
        // 保留当前界面，错误已在上面展示
      }
    }
  }

  async function decideConfirmation(approve: boolean) {
    if (!pendingConfirmation || !token) return;
    const { runId, stepId } = pendingConfirmation;
    setError('');
    try {
      await apiRequest<void>(`/api/v1/runs/${runId}/confirm`, token, {
        method: 'POST',
        body: JSON.stringify({ stepId, approve }),
      });
      setPendingConfirmation(null);
    } catch (e) {
      setError(e instanceof Error ? e.message : '确认失败');
    }
  }

  async function downloadArtifact(fileId: number, name: string) {
    if (!token) return;
    try {
      const response = await fetch(`/api/v1/files/${fileId}/content`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (!response.ok) throw new Error(`下载失败（HTTP ${response.status}）`);
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.download = name;
      document.body.appendChild(anchor);
      anchor.click();
      anchor.remove();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(e instanceof Error ? e.message : '下载失败');
    }
  }

  async function logout() {
    removeToken();
    setToken(null);
    setUser(null);
    setSessions([]);
    setMessages([]);
    setSkills([]);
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
        <div className="user-line">
          {user.displayName}（{user.role}）
        </div>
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
          {messages.length === 0 && !streamingText && toolCards.length === 0 && (
            <div className="empty">新建会话后，上传文件并发第一条消息。</div>
          )}
          {messages.map((message) => (
            <div key={message.id} className={message.role === 'USER' ? 'bubble user' : 'bubble assistant'}>
              {message.content}
            </div>
          ))}
          {toolCards.map((card) => (
            <div key={card.stepId} className="tool-card">
              <div className="tool-card-head">
                <span className="tool-name">{card.toolName}</span>
                <span className={`tool-status ${card.status}`}>
                  {card.status === 'running' ? '执行中…' : card.status === 'done' ? '完成' : '失败'}
                </span>
              </div>
              {card.argumentsJson && <pre className="tool-args">{card.argumentsJson}</pre>}
            </div>
          ))}
          {pendingConfirmation && (
            <div className="confirm-card">
              <div className="tool-card-head">
                <span className="tool-name">需要确认：{pendingConfirmation.toolName}</span>
              </div>
              <p className="hint">该工具会修改或生成文件，确认后才执行：</p>
              <pre className="tool-args">{pendingConfirmation.argumentsJson}</pre>
              <div className="confirm-actions">
                <button onClick={() => decideConfirmation(true)}>同意执行</button>
                <button className="secondary" onClick={() => decideConfirmation(false)}>
                  拒绝
                </button>
              </div>
            </div>
          )}
          {streamingText && <div className="bubble assistant">{streamingText}</div>}
          {error && <div className="error">{error}</div>}
          <div ref={bottomRef} />
        </section>

        <div className="composer-area">
          {skills.length > 0 && (
            <div className="skills-row">
              <span className="hint">技能：</span>
              {skills.map((skill) => (
                <button
                  key={skill.key}
                  type="button"
                  className={selectedSkillKey === skill.key ? 'skill-chip active' : 'skill-chip'}
                  onClick={() => toggleSkill(skill)}
                  title={skill.description}
                >
                  {skill.name}
                </button>
              ))}
            </div>
          )}
          {(attachments.length > 0 || uploading) && (
            <div className="chips-row">
              {attachments.map((file) => (
                <span key={file.id} className="file-chip">
                  {file.name}
                  {formatSize(file.size) ? `（${formatSize(file.size)}）` : ''}
                  <button
                    type="button"
                    className="chip-remove"
                    onClick={() => setAttachments((prev) => prev.filter((item) => item.id !== file.id))}
                  >
                    ×
                  </button>
                </span>
              ))}
              {uploading && <span className="hint">上传中…</span>}
            </div>
          )}
          <form className="composer" onSubmit={sendMessage}>
            <label className="upload-btn" title="上传 Excel / CSV / PDF 等文件">
              {uploading ? '上传中' : '上传'}
              <input type="file" multiple accept=".xlsx,.xlsm,.csv,.pdf,.txt,.png,.jpg,.jpeg" onChange={handleFiles} hidden />
            </label>
            <input
              value={input}
              onChange={(e) => setInput(e.target.value)}
              placeholder={currentSessionId ? '输入消息…' : '先在左侧新建会话'}
              disabled={!currentSessionId || busy}
            />
            <button type="submit" disabled={!currentSessionId || busy || !input.trim()}>
              {busy ? '运行中…' : '发送'}
            </button>
          </form>
        </div>
      </main>

      <aside className="artifacts-panel">
        <header className="panel-header">产出文件</header>
        <div className="artifact-list">
          {artifacts.length === 0 && <div className="empty">运行生成的文件会出现在这里。</div>}
          {artifacts.map((artifact) => (
            <div key={artifact.fileId} className="artifact-item">
              <div>
                <div className="artifact-name">{artifact.name}</div>
                {formatSize(artifact.size) && <div className="hint">{formatSize(artifact.size)}</div>}
              </div>
              <button className="secondary small" onClick={() => downloadArtifact(artifact.fileId, artifact.name)}>
                下载
              </button>
            </div>
          ))}
        </div>
      </aside>
    </div>
  );
}
