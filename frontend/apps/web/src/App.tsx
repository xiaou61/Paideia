import { useEffect, useRef, useState } from 'react';
import type { Agent, FileView, Message, PageResult, Session, SessionDetail, Skill, User } from '@plugento/core';
import {
  apiLogin,
  apiRequest,
  clearToken as removeToken,
  getToken as readToken,
  setToken as storeToken,
  streamSse,
  uploadForm,
} from '@plugento/core';
import {
  AgentIcon,
  Alert,
  Avatar,
  Badge,
  Bubble,
  Button,
  Card,
  CheckOutlined,
  DeploymentUnitOutlined,
  DownOutlined,
  DownloadOutlined,
  Empty,
  ExclamationCircleOutlined,
  Flex,
  Form,
  Input,
  Layout,
  List,
  LockOutlined,
  LoginShell,
  LogoutOutlined,
  PaperClipOutlined,
  PlusOutlined,
  RightOutlined,
  RobotOutlined,
  Sender,
  Space,
  Tag,
  ThoughtChain,
  Tooltip,
  Typography,
  Upload,
  UserOutlined,
  Welcome,
  theme,
  type ThoughtChainItemType,
} from '@plugento/ui';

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

type LoginValues = { username: string; password: string };

function isExternalAgent(agent?: Agent | null): boolean {
  return Boolean(
    agent && (agent.kind === 'EXTERNAL' || (agent.runtimeKind && agent.runtimeKind !== 'NATIVE')),
  );
}

function formatSize(size?: number): string {
  if (!size && size !== 0) return '';
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

function formatRelativeTime(value?: string | null): string {
  if (!value) return '';
  const time = new Date(value).getTime();
  if (Number.isNaN(time)) return '';
  const minutes = Math.floor(Math.max(0, Date.now() - time) / 60000);
  if (minutes < 1) return '刚刚';
  if (minutes < 60) return `${minutes}分钟前`;
  const hours = Math.floor(minutes / 60);
  if (hours < 24) return `${hours}小时前`;
  const days = Math.floor(hours / 24);
  if (days < 7) return `${days}天前`;
  const date = new Date(time);
  return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

function sortByUpdatedDesc(list: Session[]): Session[] {
  return [...list].sort((a, b) => new Date(b.updatedAt).getTime() - new Date(a.updatedAt).getTime());
}

export default function App() {
  const { token: antdToken } = theme.useToken();
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [loggingIn, setLoggingIn] = useState(false);
  const [sessions, setSessions] = useState<Session[]>([]);
  const [agents, setAgents] = useState<Agent[]>([]);
  const [selectedAgentId, setSelectedAgentId] = useState<number | null>(null);
  const [collapsedAgents, setCollapsedAgents] = useState<Record<number, boolean>>({});
  const [currentSessionId, setCurrentSessionId] = useState<number | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [skills, setSkills] = useState<Skill[]>([]);
  const [selectedSkillKey, setSelectedSkillKey] = useState<string | null>(null);
  const [attachments, setAttachments] = useState<UploadedFile[]>([]);
  const [uploadingCount, setUploadingCount] = useState(0);
  const [input, setInput] = useState('');
  const [streamingText, setStreamingText] = useState('');
  const [toolCards, setToolCards] = useState<ToolCard[]>([]);
  const [pendingConfirmation, setPendingConfirmation] = useState<PendingConfirmation | null>(null);
  const [artifacts, setArtifacts] = useState<Artifact[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const scrollRef = useRef<HTMLDivElement | null>(null);

  const uploading = uploadingCount > 0;

  useEffect(() => {
    if (!token) {
      setChecking(false);
      return;
    }
    apiRequest<User>('/api/v1/auth/me', token)
      .then((me) => {
        setUser(me);
        return Promise.all([loadSessions(token), loadSkills(token), loadAgents(token)]);
      })
      .then(([, , agentList]) => {
        setSelectedAgentId((current) => current ?? agentList.find((agent) => agent.isDefault)?.id ?? agentList[0]?.id ?? null);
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
    scrollRef.current?.scrollTo({ top: scrollRef.current.scrollHeight, behavior: 'smooth' });
  }, [messages, streamingText, toolCards, pendingConfirmation]);

  async function loadSessions(activeToken: string) {
    const result = await apiRequest<PageResult<Session>>('/api/v1/sessions?page=1&size=100', activeToken);
    setSessions(result.items);
    return result;
  }

  async function loadSkills(activeToken: string) {
    try {
      const list = await apiRequest<Skill[]>('/api/v1/skills', activeToken);
      setSkills(list);
    } catch {
      setSkills([]);
    }
  }

  async function loadAgents(activeToken: string) {
    try {
      const list = await apiRequest<Agent[]>('/api/v1/agents', activeToken);
      setAgents(list);
      return list;
    } catch {
      setAgents([]);
      return [] as Agent[];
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
    if (detail.session.agentProfileId != null) {
      setSelectedAgentId(detail.session.agentProfileId);
    }
  }

  async function handleLogin(values: LoginValues) {
    setError('');
    setLoggingIn(true);
    try {
      const result = await apiLogin(values.username, values.password);
      storeToken(result.accessToken);
      setToken(result.accessToken);
      setUser(result.user);
      const [page, , agentList] = await Promise.all([
        loadSessions(result.accessToken),
        loadSkills(result.accessToken),
        loadAgents(result.accessToken),
      ]);
      setSelectedAgentId(agentList.find((agent) => agent.isDefault)?.id ?? agentList[0]?.id ?? null);
      if (page.items.length > 0) {
        await openSession(page.items[0].id, result.accessToken);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    } finally {
      setLoggingIn(false);
    }
  }

  async function createSession(agentId: number | null = selectedAgentId) {
    if (!token) return;
    try {
      const created = await apiRequest<Session>('/api/v1/sessions', token, {
        method: 'POST',
        body: JSON.stringify({ title: '新会话', agentProfileId: agentId }),
      });
      if (agentId != null) {
        setSelectedAgentId(agentId);
        setCollapsedAgents((prev) => ({ ...prev, [agentId]: false }));
      }
      await loadSessions(token);
      await openSession(created.id, token);
    } catch (e) {
      setError(e instanceof Error ? e.message : '创建会话失败');
    }
  }

  async function uploadFile(file: File) {
    if (!token) return;
    setUploadingCount((count) => count + 1);
    setError('');
    try {
      const form = new FormData();
      form.append('file', file);
      const uploaded = await uploadForm<UploadedFile>('/api/v1/files', token, form);
      setAttachments((prev) => [...prev, uploaded]);
    } catch (e) {
      setError(e instanceof Error ? e.message : '上传失败');
    } finally {
      setUploadingCount((count) => count - 1);
    }
  }

  function toggleSkill(skill: Skill) {
    const next = selectedSkillKey === skill.key ? null : skill.key;
    setSelectedSkillKey(next);
    if (next && !input.trim()) {
      setInput(`请使用「${skill.name}」处理我上传的附件。`);
    }
  }

  async function submitMessage(message: string) {
    if (!token || !currentSessionId || busy || !message.trim()) return;
    const content = message.trim();
    const attachmentIds = attachments.map((item) => item.id);
    const skillKey = currentAgentIsExternal ? null : selectedSkillKey;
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
    if (token) {
      await apiRequest<void>('/api/v1/auth/logout', token, {
        method: 'POST',
        body: JSON.stringify({}),
      }).catch(() => undefined);
    }
    removeToken();
    setToken(null);
    setUser(null);
    setSessions([]);
    setMessages([]);
    setSkills([]);
    setAgents([]);
    setSelectedAgentId(null);
    setCurrentSessionId(null);
  }

  const currentSession = sessions.find((session) => session.id === currentSessionId);
  const activeAgentId = selectedAgentId;
  const selectedAgent = agents.find((agent) => agent.id === selectedAgentId);
  const currentAgent = agents.find((agent) => agent.id === (currentSession?.agentProfileId ?? selectedAgentId));
  const currentAgentIsExternal = isExternalAgent(currentAgent);
  const skillName = (key: string) => skills.find((skill) => skill.key === key)?.name ?? key;
  const sessionsByAgent = new Map<number, Session[]>();
  for (const session of sessions) {
    if (session.agentProfileId != null) {
      sessionsByAgent.set(session.agentProfileId, [
        ...(sessionsByAgent.get(session.agentProfileId) ?? []),
        session,
      ]);
    }
  }
  const agentGroups = agents.map((agent) => ({
    agent,
    sessions: sortByUpdatedDesc(sessionsByAgent.get(agent.id) ?? []),
  }));
  const knownAgentIds = new Set(agents.map((agent) => agent.id));
  const orphanSessions = sortByUpdatedDesc(
    sessions.filter((session) => session.agentProfileId == null || !knownAgentIds.has(session.agentProfileId)),
  );
  const toggleAgentCollapsed = (agentId: number) =>
    setCollapsedAgents((prev) => ({ ...prev, [agentId]: !prev[agentId] }));

  if (checking) {
    return (
      <Flex align="center" justify="center" style={{ height: '100%', color: antdToken.colorTextSecondary }}>
        加载中…
      </Flex>
    );
  }

  if (!token || !user) {
    return (
      <LoginShell
        eyebrow="PLUGENTO · AI WORKSPACE"
        pill="插件化的企业 Agent 工作台"
        heroTitle={
          <>
            把企业系统接成插件，
            <br />
            用一句话把活干完
          </>
        }
        heroDescription="上传 Excel、选择技能、交给 Agent 执行；工具调用前确认，过程与结果全程可追踪。"
        features={[
          {
            icon: <DeploymentUnitOutlined />,
            title: '14 个可替换槽位',
            description: 'Harness、模型、工具、存储与策略全部可插拔',
          },
          {
            icon: <RobotOutlined />,
            title: '多 Agent 与技能市场',
            description: '按 Agent 组合技能，在会话里流式协作',
          },
          {
            icon: <LockOutlined />,
            title: '安全可控',
            description: '敏感操作二次确认、审计日志与运行追踪',
          },
        ]}
        footnote="微内核 + 14 槽位 + 多语言 SDK"
        title="欢迎回来"
        subtitle="登录企业 Agent 工作台"
        copyright="Plugento · 企业 Agent 工作台"
      >
        <Form<LoginValues>
          layout="vertical"
          initialValues={{ username: 'admin' }}
          onFinish={(values) => void handleLogin(values)}
          requiredMark={false}
        >
          <Form.Item name="username" label="用户名" rules={[{ required: true, message: '请输入用户名' }]}>
            <Input size="large" prefix={<UserOutlined />} placeholder="请输入用户名" autoComplete="username" />
          </Form.Item>
          <Form.Item name="password" label="密码" rules={[{ required: true, message: '请输入密码' }]}>
            <Input.Password
              size="large"
              prefix={<LockOutlined />}
              placeholder="请输入密码"
              autoComplete="current-password"
            />
          </Form.Item>
          {error && (
            <Form.Item>
              <Alert type="error" showIcon message={error} />
            </Form.Item>
          )}
          <Button type="primary" htmlType="submit" block size="large" loading={loggingIn}>
            进入工作台
          </Button>
          {import.meta.env.DEV && (
            <Typography.Text
              type="secondary"
              style={{ display: 'block', marginTop: 14, textAlign: 'center', fontSize: 12 }}
            >
              开发环境种子账号：admin / plugento-dev
            </Typography.Text>
          )}
        </Form>
      </LoginShell>
    );
  }

  const toolChainItems: ThoughtChainItemType[] = toolCards.map((card) => ({
    key: String(card.stepId),
    title: card.toolName,
    description: card.status === 'running' ? '执行中…' : card.status === 'done' ? '完成' : '失败',
    status: card.status === 'running' ? 'loading' : card.status === 'done' ? 'success' : 'error',
    content: card.argumentsJson ? <pre className="plugento-tool-args">{card.argumentsJson}</pre> : undefined,
  }));

  const renderSessionRow = (session: Session) => (
    <button
      key={session.id}
      type="button"
      className={`plugento-session-item${currentSessionId === session.id ? ' is-active' : ''}`}
      onClick={() => void openSession(session.id)}
    >
      <span className="plugento-session-dot" />
      <span className="plugento-session-title">{session.title || '新会话'}</span>
      <span className="plugento-session-time">{formatRelativeTime(session.updatedAt)}</span>
    </button>
  );

  return (
    <Layout className="plugento-web-shell" style={{ height: '100vh' }}>
      <Layout.Sider className="plugento-web-sider" width={264} theme="light">
        <Flex vertical gap={10} style={{ height: '100%', padding: '14px 12px' }}>
          <Flex align="center" justify="space-between" style={{ padding: '0 4px' }}>
            <Flex align="center" gap={10}>
              <Avatar shape="square" size={32} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
                P
              </Avatar>
              <Typography.Text strong style={{ fontSize: 16 }}>
                Plugento
              </Typography.Text>
            </Flex>
            <Button type="text" size="small" icon={<LogoutOutlined />} onClick={() => void logout()}>
              退出
            </Button>
          </Flex>
          <Button
            type="primary"
            size="large"
            block
            className="plugento-new-session-btn"
            icon={<PlusOutlined />}
            disabled={agents.length === 0}
            title={selectedAgent ? `使用 ${selectedAgent.name} 新建会话` : '新建会话'}
            onClick={() => void createSession()}
          >
            新会话
          </Button>
          <Flex align="center" justify="space-between" className="plugento-agents-heading">
            <Typography.Text className="plugento-agents-title">Agents</Typography.Text>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {agents.length} 个
            </Typography.Text>
          </Flex>
          <div className="plugento-conversations">
            {agentGroups.length === 0 && orphanSessions.length === 0 ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有可用的 Agent" />
            ) : (
              <>
                {agentGroups.map(({ agent, sessions: agentSessions }) => {
                  const isActiveAgent = activeAgentId === agent.id;
                  const collapsed = Boolean(collapsedAgents[agent.id]);
                  return (
                    <div
                      key={agent.id}
                      className={`plugento-agent-group${isActiveAgent ? ' is-active' : ''}`}
                    >
                      <div
                        className={`plugento-agent-card${isActiveAgent ? ' is-active' : ''}`}
                        role="button"
                        tabIndex={0}
                        onClick={() => {
                          setSelectedAgentId(agent.id);
                          if (collapsed) {
                            setCollapsedAgents((prev) => ({ ...prev, [agent.id]: false }));
                          }
                        }}
                        onKeyDown={(event) => {
                          if (event.key === 'Enter' || event.key === ' ') {
                            event.preventDefault();
                            setSelectedAgentId(agent.id);
                            if (collapsed) {
                              setCollapsedAgents((prev) => ({ ...prev, [agent.id]: false }));
                            }
                          }
                        }}
                      >
                        <AgentIcon icon={agent.icon} size={34} />
                        <div className="plugento-agent-meta">
                          <span className="plugento-agent-name">
                            <span className="plugento-agent-name-text">{agent.name}</span>
                            {isExternalAgent(agent) && <span className="plugento-agent-badge">外部</span>}
                          </span>
                          <span className="plugento-agent-count">{agentSessions.length} 个对话</span>
                        </div>
                        <Tooltip title="在该 Agent 下新建会话">
                          <Button
                            type="text"
                            size="small"
                            className="plugento-agent-action"
                            icon={<PlusOutlined />}
                            onClick={(event) => {
                              event.stopPropagation();
                              void createSession(agent.id);
                            }}
                          />
                        </Tooltip>
                        <Button
                          type="text"
                          size="small"
                          className="plugento-agent-action"
                          aria-label={collapsed ? '展开对话' : '收起对话'}
                          icon={collapsed ? <RightOutlined /> : <DownOutlined />}
                          onClick={(event) => {
                            event.stopPropagation();
                            toggleAgentCollapsed(agent.id);
                          }}
                        />
                      </div>
                      {!collapsed && (
                        <div className="plugento-agent-sessions">
                          {agentSessions.length > 0 ? (
                            agentSessions.map(renderSessionRow)
                          ) : (
                            <div className="plugento-session-empty">还没有对话，点右上角 + 开始</div>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
                {orphanSessions.length > 0 && (
                  <div className="plugento-agent-group">
                    <div className="plugento-agent-card is-static">
                      <AgentIcon icon="🤖" size={34} />
                      <div className="plugento-agent-meta">
                        <span className="plugento-agent-name">
                          <span className="plugento-agent-name-text">其他对话</span>
                        </span>
                        <span className="plugento-agent-count">{orphanSessions.length} 个对话</span>
                      </div>
                    </div>
                    <div className="plugento-agent-sessions">{orphanSessions.map(renderSessionRow)}</div>
                  </div>
                )}
              </>
            )}
          </div>
          <Flex align="center" gap={8} className="plugento-web-user-card" style={{ padding: '8px 10px' }}>
            <Avatar size={24} icon={<UserOutlined />} />
            <Typography.Text ellipsis style={{ fontSize: 12 }}>
              {user.displayName} · {user.role}
            </Typography.Text>
          </Flex>
        </Flex>
      </Layout.Sider>

      <Layout className="plugento-web-body" style={{ minWidth: 0 }}>
        <Layout.Header
          className="plugento-web-header"
          style={{
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            lineHeight: 1.5,
          }}
        >
          <div>
            <Typography.Text strong style={{ fontSize: 15 }}>
              {currentSession?.title ?? '智能会话'}
            </Typography.Text>
            <div>
              {currentAgent ? (
                <Space size={6}>
                  <AgentIcon icon={currentAgent.icon} size={18} />
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    {currentAgent.name} · {currentAgent.category}
                    {currentAgentIsExternal
                      ? ` · 外部 Agent · 底座：${currentAgent.runtimeKind ?? 'DOCKER'}`
                      : currentAgent.skillKeys.length > 0
                        ? ` · 技能：${currentAgent.skillKeys.map(skillName).join(' / ')}`
                        : ''}
                  </Typography.Text>
                </Space>
              ) : (
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  企业 Agent 工作台
                </Typography.Text>
              )}
            </div>
          </div>
          <Badge status={busy ? 'processing' : 'success'} text={busy ? '运行中' : '就绪'} />
        </Layout.Header>

        <Layout.Content className="plugento-web-content" style={{ display: 'flex', minHeight: 0, overflow: 'hidden' }}>
          <div className="plugento-chat-main">
            <div className="plugento-messages" ref={scrollRef}>
              {messages.length === 0 && !streamingText && toolCards.length === 0 && !pendingConfirmation ? (
                <Flex align="center" justify="center" style={{ height: '100%' }}>
                  <Welcome
                    icon={<RobotOutlined style={{ fontSize: 48, color: antdToken.colorPrimary }} />}
                    title="开始一次 Agent 任务"
                    description={currentAgentIsExternal
                      ? '输入任务描述，外部 Agent 会在独立沙箱中执行并流式返回结果。'
                      : '上传 Excel 等文件，选择技能后用一句话描述任务；Plugento 会调用插件工具，并在写入前请你确认。'}
                  />
                </Flex>
              ) : (
                <Flex vertical gap={12}>
                  {messages.map((message) => (
                    <Bubble
                      key={message.id}
                      placement={message.role === 'USER' ? 'end' : 'start'}
                      content={message.content}
                      variant={message.role === 'USER' ? 'filled' : 'outlined'}
                      shape="corner"
                    />
                  ))}
                  {toolCards.length > 0 && (
                    <Card size="small" title="执行过程">
                      <ThoughtChain items={toolChainItems} />
                    </Card>
                  )}
                  {pendingConfirmation && (
                    <Card
                      size="small"
                      className="plugento-confirm-card"
                      title={
                        <Space>
                          <ExclamationCircleOutlined style={{ color: antdToken.colorWarning }} />
                          需要确认：{pendingConfirmation.toolName}
                        </Space>
                      }
                    >
                      <Flex vertical gap={8}>
                        <Typography.Text type="secondary">该工具会修改或生成文件，确认后才执行：</Typography.Text>
                        <pre className="plugento-tool-args">{pendingConfirmation.argumentsJson}</pre>
                        <Space>
                          <Button type="primary" icon={<CheckOutlined />} onClick={() => void decideConfirmation(true)}>
                            同意执行
                          </Button>
                          <Button onClick={() => void decideConfirmation(false)}>拒绝</Button>
                        </Space>
                      </Flex>
                    </Card>
                  )}
                  {streamingText && (
                    <Bubble placement="start" content={streamingText} variant="outlined" shape="corner" streaming />
                  )}
                </Flex>
              )}
              {error && <Alert type="error" showIcon message={error} style={{ marginTop: 12 }} />}
            </div>

            <div className="plugento-composer">
              {currentAgentIsExternal && (
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  外部底座由 Docker 云端沙箱独立执行，不使用工作台技能与工具确认。
                </Typography.Text>
              )}
              {!currentAgentIsExternal && skills.length > 0 && (
                <Flex align="center" wrap gap={6}>
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    技能：
                  </Typography.Text>
                  {skills.map((skill) => (
                    <Tooltip key={skill.key} title={skill.description}>
                      <Tag.CheckableTag checked={selectedSkillKey === skill.key} onChange={() => toggleSkill(skill)}>
                        {skill.name}
                      </Tag.CheckableTag>
                    </Tooltip>
                  ))}
                </Flex>
              )}
              {(attachments.length > 0 || uploading) && (
                <Flex align="center" wrap gap={6}>
                  {attachments.map((file) => (
                    <Tag
                      key={file.id}
                      icon={<PaperClipOutlined />}
                      closable
                      onClose={() => setAttachments((prev) => prev.filter((item) => item.id !== file.id))}
                    >
                      {file.name}
                      {formatSize(file.size) ? `（${formatSize(file.size)}）` : ''}
                    </Tag>
                  ))}
                  {uploading && (
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      上传中…
                    </Typography.Text>
                  )}
                </Flex>
              )}
              <Flex gap={8} align="flex-end">
                <Upload
                  showUploadList={false}
                  multiple
                  accept=".xlsx,.xlsm,.csv,.pdf,.txt,.png,.jpg,.jpeg"
                  beforeUpload={(file) => {
                    void uploadFile(file);
                    return false;
                  }}
                >
                  <Button icon={<PaperClipOutlined />} loading={uploading} disabled={!token}>
                    上传
                  </Button>
                </Upload>
                <div style={{ flex: 1, minWidth: 0 }}>
                  <Sender
                    value={input}
                    onChange={(value) => setInput(value)}
                    onSubmit={(value) => void submitMessage(value)}
                    loading={busy}
                    disabled={!currentSessionId || busy}
                    placeholder={currentSessionId ? '输入消息，Enter 发送…' : '先在左侧新建会话'}
                    autoSize={{ minRows: 1, maxRows: 4 }}
                  />
                </div>
              </Flex>
            </div>
          </div>

          <aside className="plugento-artifacts">
            <Flex
              align="center"
              justify="space-between"
              style={{ padding: '14px 16px', borderBottom: `1px solid ${antdToken.colorBorder}` }}
            >
              <Typography.Text strong>产出文件</Typography.Text>
              {artifacts.length > 0 && <Tag color="blue">{artifacts.length}</Tag>}
            </Flex>
            <List
              style={{ padding: '8px 12px', flex: 1, overflowY: 'auto' }}
              dataSource={artifacts}
              locale={{
                emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="运行生成的文件会出现在这里。" />,
              }}
              renderItem={(artifact) => (
                <List.Item
                  style={{ padding: '10px 4px' }}
                  actions={[
                    <Button
                      key="download"
                      type="link"
                      size="small"
                      icon={<DownloadOutlined />}
                      onClick={() => void downloadArtifact(artifact.fileId, artifact.name)}
                    >
                      下载
                    </Button>,
                  ]}
                >
                  <List.Item.Meta
                    title={<Typography.Text style={{ fontSize: 13 }}>{artifact.name}</Typography.Text>}
                    description={formatSize(artifact.size) || undefined}
                  />
                </List.Item>
              )}
            />
          </aside>
        </Layout.Content>
      </Layout>
    </Layout>
  );
}
