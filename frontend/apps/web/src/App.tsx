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
  Conversations,
  DEFAULT_PAGE_SIZE,
  DownloadOutlined,
  Empty,
  ExclamationCircleOutlined,
  Flex,
  Form,
  Input,
  Layout,
  List,
  LockOutlined,
  LogoutOutlined,
  MessageOutlined,
  PAGE_SIZE_OPTIONS,
  Pagination,
  PaperClipOutlined,
  PlusOutlined,
  RobotOutlined,
  Select,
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

const PERMISSION_LABELS: Record<string, string> = {
  READ_ONLY: '只读',
  WORKSPACE_WRITE: '工作区可写',
  FULL_AUTO: '自动执行',
};

const SANDBOX_LABELS: Record<string, string> = {
  LOCAL: '本机沙箱',
  DOCKER: 'Docker 沙箱',
};

function agentKeyOf(agent: Agent): string {
  return agent.kind === 'EXTERNAL'
    ? `external:${agent.runtimeId ?? agent.id}`
    : `native:${agent.id}`;
}

function defaultAgentKey(agents: Agent[]): string | null {
  const preferred = agents.find((agent) => agent.isDefault) ?? agents[0];
  return preferred ? agentKeyOf(preferred) : null;
}

function formatSize(size?: number): string {
  if (!size && size !== 0) return '';
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / 1024 / 1024).toFixed(1)} MB`;
}

export default function App() {
  const { token: antdToken } = theme.useToken();
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [loggingIn, setLoggingIn] = useState(false);
  const [sessions, setSessions] = useState<Session[]>([]);
  const [sessionPage, setSessionPage] = useState(1);
  const [sessionPageSize, setSessionPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [sessionTotal, setSessionTotal] = useState(0);
  const [agents, setAgents] = useState<Agent[]>([]);
  const [selectedAgentKey, setSelectedAgentKey] = useState<string | null>(null);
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
        setSelectedAgentKey((current) => current ?? defaultAgentKey(agentList));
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

  async function loadSessions(activeToken: string, page = sessionPage, size = sessionPageSize) {
    const result = await apiRequest<PageResult<Session>>(
      `/api/v1/sessions?page=${page}&size=${size}`,
      activeToken,
    );
    setSessions(result.items);
    setSessionPage(result.page);
    setSessionPageSize(result.size);
    setSessionTotal(result.total);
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
    if (detail.session.agentKind === 'EXTERNAL' && detail.session.externalRuntimeId != null) {
      setSelectedAgentKey(`external:${detail.session.externalRuntimeId}`);
    } else if (detail.session.agentProfileId != null) {
      setSelectedAgentKey(`native:${detail.session.agentProfileId}`);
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
        loadSessions(result.accessToken, 1, sessionPageSize),
        loadSkills(result.accessToken),
        loadAgents(result.accessToken),
      ]);
      setSelectedAgentKey(defaultAgentKey(agentList));
      if (page.items.length > 0) {
        await openSession(page.items[0].id, result.accessToken);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    } finally {
      setLoggingIn(false);
    }
  }

  async function createSession() {
    if (!token) return;
    try {
      const selectedAgent = agents.find((agent) => agentKeyOf(agent) === selectedAgentKey);
      const payload = selectedAgent?.kind === 'EXTERNAL'
        ? { title: '新会话', externalRuntimeId: selectedAgent.runtimeId ?? selectedAgent.id }
        : { title: '新会话', agentProfileId: selectedAgent?.id ?? null };
      const created = await apiRequest<Session>('/api/v1/sessions', token, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
      await loadSessions(token, 1, sessionPageSize);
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
        await loadSessions(token, 1, sessionPageSize);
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
    setSelectedAgentKey(null);
    setCurrentSessionId(null);
  }

  const currentSession = sessions.find((session) => session.id === currentSessionId);
  const currentAgent = agents.find((agent) => {
    if (currentSession) {
      if (currentSession.agentKind === 'EXTERNAL') {
        return agent.kind === 'EXTERNAL'
          && (agent.runtimeId ?? agent.id) === currentSession.externalRuntimeId;
      }
      return agent.kind !== 'EXTERNAL' && agent.id === currentSession.agentProfileId;
    }
    return agentKeyOf(agent) === selectedAgentKey;
  });
  const currentAgentIsExternal = currentAgent?.kind === 'EXTERNAL';
  const skillName = (key: string) => skills.find((skill) => skill.key === key)?.name ?? key;

  if (checking) {
    return (
      <Flex align="center" justify="center" style={{ height: '100%', color: antdToken.colorTextSecondary }}>
        加载中…
      </Flex>
    );
  }

  if (!token || !user) {
    return (
      <div className="plugento-login-page">
        <Card className="plugento-login-card" styles={{ body: { padding: 32 } }}>
          <Flex vertical gap={20}>
            <Flex align="center" gap={12}>
              <Avatar shape="square" size={40} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
                P
              </Avatar>
              <div>
                <Typography.Title level={4} style={{ margin: 0 }}>
                  Plugento
                </Typography.Title>
                <Typography.Text type="secondary">插件化的企业 Agent 工作台</Typography.Text>
              </div>
            </Flex>
            <Form<LoginValues>
              layout="vertical"
              initialValues={{ username: 'admin' }}
              onFinish={(values) => void handleLogin(values)}
              requiredMark={false}
            >
              <Form.Item name="username" label="用户名" rules={[{ required: true, message: '请输入用户名' }]}>
                <Input prefix={<UserOutlined />} autoComplete="username" />
              </Form.Item>
              <Form.Item name="password" label="密码" rules={[{ required: true, message: '请输入密码' }]}>
                <Input.Password prefix={<LockOutlined />} autoComplete="current-password" />
              </Form.Item>
              {error && (
                <Form.Item>
                  <Alert type="error" showIcon message={error} />
                </Form.Item>
              )}
              <Button type="primary" htmlType="submit" block size="large" loading={loggingIn}>
                登录
              </Button>
            </Form>
            {import.meta.env.DEV && (
              <Typography.Text type="secondary" style={{ textAlign: 'center', fontSize: 12 }}>
                开发环境种子账号：admin / plugento-dev
              </Typography.Text>
            )}
          </Flex>
        </Card>
      </div>
    );
  }

  const toolChainItems: ThoughtChainItemType[] = toolCards.map((card) => ({
    key: String(card.stepId),
    title: card.toolName,
    description: card.status === 'running' ? '执行中…' : card.status === 'done' ? '完成' : '失败',
    status: card.status === 'running' ? 'loading' : card.status === 'done' ? 'success' : 'error',
    content: card.argumentsJson ? <pre className="plugento-tool-args">{card.argumentsJson}</pre> : undefined,
  }));

  return (
    <Layout className="plugento-web-shell" style={{ height: '100vh' }}>
      <Layout.Sider className="plugento-web-sider" width={264} theme="light">
        <Flex vertical gap={12} style={{ height: '100%', padding: '16px 12px' }}>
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
          <Flex align="center" gap={8} className="plugento-web-user-card" style={{ padding: '8px 10px' }}>
            <Avatar size={24} icon={<UserOutlined />} />
            <Typography.Text ellipsis style={{ fontSize: 12 }}>
              {user.displayName} · {user.role}
            </Typography.Text>
          </Flex>
          <Flex vertical gap={4} style={{ padding: '0 2px' }}>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              新建会话使用的 Agent
            </Typography.Text>
            <Select
              value={selectedAgentKey ?? undefined}
              placeholder={agents.length > 0 ? '选择 Agent' : '暂无可用 Agent'}
              disabled={agents.length === 0}
              options={agents.map((agent) => ({
                value: agentKeyOf(agent),
                label: (
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: 8, minWidth: 0 }}>
                    <AgentIcon icon={agent.icon} size={20} />
                    <span style={{ overflow: 'hidden', textOverflow: 'ellipsis' }}>{agent.name}</span>
                    {agent.kind === 'EXTERNAL' && (
                      <Tag color="purple" style={{ marginInlineEnd: 0, fontSize: 11, lineHeight: '18px' }}>
                        外部
                      </Tag>
                    )}
                  </span>
                ),
              }))}
              onChange={(value: string) => setSelectedAgentKey(value)}
              style={{ width: '100%' }}
            />
          </Flex>
          <Button type="primary" block icon={<PlusOutlined />} onClick={() => void createSession()}>
            新会话
          </Button>
          <div className="plugento-conversations">
            {sessions.length > 0 ? (
              <Conversations
                items={sessions.map((session) => ({
                  key: String(session.id),
                  label: session.title,
                  icon: <MessageOutlined />,
                }))}
                activeKey={currentSessionId ? String(currentSessionId) : undefined}
                onActiveChange={(key) => void openSession(Number(key))}
              />
            ) : (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有会话" />
            )}
          </div>
          {sessionTotal > 0 && (
            <Flex
              vertical
              gap={6}
              style={{ borderTop: `1px solid ${antdToken.colorBorder}`, paddingTop: 8 }}
            >
              <Flex align="center" justify="space-between">
                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                  共 {sessionTotal} 个会话
                </Typography.Text>
                <Select
                  size="small"
                  value={sessionPageSize}
                  options={PAGE_SIZE_OPTIONS.map((option) => ({ value: option, label: `${option} 条/页` }))}
                  onChange={(size) => void loadSessions(token, 1, size)}
                  style={{ width: 96 }}
                />
              </Flex>
              <Flex justify="center">
                <Pagination
                  size="small"
                  current={sessionPage}
                  pageSize={sessionPageSize}
                  total={sessionTotal}
                  showSizeChanger={false}
                  onChange={(page) => void loadSessions(token, page)}
                />
              </Flex>
            </Flex>
          )}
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
                      ? ` · 外部 Agent · ${PERMISSION_LABELS[currentAgent.permissionMode ?? ''] ?? currentAgent.permissionMode ?? ''} · ${SANDBOX_LABELS[currentAgent.sandboxMode ?? ''] ?? currentAgent.sandboxMode ?? ''}`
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
                  外部 Agent 由连接器在沙箱中独立执行，不使用工作台技能与工具确认。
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
