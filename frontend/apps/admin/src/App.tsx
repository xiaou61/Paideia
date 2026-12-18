import { useEffect, useMemo, useState } from 'react';
import type { PageResult, Skill as SkillView, User } from '@plugento/core';
import {
  apiLogin,
  apiRequest,
  clearToken as removeToken,
  getToken as readToken,
  setToken as storeToken,
  uploadForm,
} from '@plugento/core';
import {
  Alert,
  App as AntApp,
  ApiOutlined,
  AppstoreOutlined,
  Avatar,
  Badge,
  Button,
  Card,
  DEFAULT_PAGE_SIZE,
  FileTextOutlined,
  Flex,
  Form,
  HistoryOutlined,
  Input,
  LockOutlined,
  LogoutOutlined,
  ModalForm,
  PageContainer,
  PagedTable,
  PlusOutlined,
  Popconfirm,
  ProFormSelect,
  ProFormSwitch,
  ProFormText,
  ProFormTextArea,
  ProLayout,
  ReloadOutlined,
  RobotOutlined,
  Select,
  Space,
  Tag,
  TeamOutlined,
  ThunderboltOutlined,
  Typography,
  Upload,
  UploadOutlined,
  UserOutlined,
  type ProColumns,
} from '@plugento/ui';

type ExtensionView = {
  id: string;
  name: string;
  version: string;
  kind: string;
  description: string;
  trustLevel: string;
  enabled: boolean;
  runtimeState: string;
  builtin: boolean;
};

type SlotView = {
  slot: string;
  currentExtensionId: string | null;
  options: { extensionId: string; name: string }[];
};

type AgentProfileView = {
  id: number;
  name: string;
  description: string;
  systemPrompt: string;
  modelProfileId: number | null;
  isDefault: boolean;
  enabled: boolean;
};

type LlmProfileView = {
  id: number;
  name: string;
  providerKind: string;
  baseUrl: string;
  model: string;
  isDefault: boolean;
  enabled: boolean;
  hasApiKey: boolean;
};

type MemberView = { id: number; username: string; displayName: string; role: string; workspaceId: number };

type RunAdminView = {
  id: number;
  sessionId: number;
  status: string;
  promptTokens: number | null;
  completionTokens: number | null;
  errorMessage: string | null;
  startedAt: string | null;
  finishedAt: string | null;
};

type AuditLogView = {
  id: number;
  actorId: number | null;
  actorUsername: string | null;
  actorDisplayName: string | null;
  actorRole: string | null;
  action: string;
  description: string;
  httpMethod: string | null;
  path: string | null;
  targetType: string | null;
  targetId: string | null;
  statusCode: number | null;
  success: boolean;
  errorMessage: string | null;
  ip: string | null;
  userAgent: string | null;
  createdAt: string;
};

type Tab = 'extensions' | 'slots' | 'models' | 'assistants' | 'skills' | 'members' | 'runs' | 'logs';
type LoginValues = { username: string; password: string };
type LlmForm = { name: string; baseUrl: string; model: string; apiKey?: string; isDefault?: boolean };
type AgentForm = { name: string; systemPrompt: string; isDefault?: boolean };
type MemberForm = { username: string; password: string; displayName: string; role: string };
type LogFilters = { keyword?: string; action?: string; success?: string };
type PagedData<T> = { data: T[]; total: number; success: boolean };

const TAB_TITLES: Record<Tab, string> = {
  extensions: '扩展管理',
  slots: '槽位绑定',
  models: '模型配置',
  assistants: '助手配置',
  skills: '技能列表',
  members: '成员管理',
  runs: '运行记录',
  logs: '操作日志',
};

const MENU_ITEMS = [
  { path: '/extensions', name: '扩展管理', icon: <AppstoreOutlined /> },
  { path: '/slots', name: '槽位绑定', icon: <ApiOutlined /> },
  { path: '/models', name: '模型配置', icon: <ThunderboltOutlined /> },
  { path: '/assistants', name: '助手配置', icon: <RobotOutlined /> },
  { path: '/skills', name: '技能列表', icon: <AppstoreOutlined /> },
  { path: '/members', name: '成员管理', icon: <TeamOutlined /> },
  { path: '/runs', name: '运行记录', icon: <HistoryOutlined /> },
  { path: '/logs', name: '操作日志', icon: <FileTextOutlined /> },
];

const AUDIT_ACTION_OPTIONS = [
  { value: 'auth.login', label: '用户登录' },
  { value: 'extension.update', label: '修改扩展启停状态' },
  { value: 'extension.install', label: '安装扩展插件' },
  { value: 'slot.bind', label: '切换槽位绑定' },
  { value: 'llm.create', label: '新增模型配置' },
  { value: 'llm.update', label: '修改模型配置' },
  { value: 'llm.delete', label: '删除模型配置' },
  { value: 'agent.create', label: '新增助手' },
  { value: 'agent.update', label: '修改助手' },
  { value: 'agent.delete', label: '删除助手' },
  { value: 'member.create', label: '新增成员' },
  { value: 'member.delete', label: '移除成员' },
  { value: 'session.create', label: '新建会话' },
  { value: 'session.delete', label: '删除会话' },
  { value: 'run.start', label: '发起 Agent 运行' },
  { value: 'run.confirm', label: '确认工具执行' },
  { value: 'run.cancel', label: '取消 Agent 运行' },
  { value: 'file.upload', label: '上传文件' },
];

function formatTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}

export default function App() {
  const { message } = AntApp.useApp();
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [loggingIn, setLoggingIn] = useState(false);
  const [tab, setTab] = useState<Tab>('extensions');
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [logFilters, setLogFilters] = useState<LogFilters>({});

  const reloadParams = useMemo(() => ({ reload: reloadKey }), [reloadKey]);
  const logParams = useMemo(() => ({ ...logFilters, reload: reloadKey }), [logFilters, reloadKey]);

  useEffect(() => {
    if (!token) {
      setChecking(false);
      return;
    }
    apiRequest<User>('/api/v1/auth/me', token)
      .then((me) => {
        if (me.role !== 'ADMIN') {
          throw new Error('需要管理员账号');
        }
        setUser(me);
      })
      .catch((e) => {
        removeToken();
        setToken(null);
        setUser(null);
        setError(e instanceof Error ? e.message : '登录失效');
      })
      .finally(() => setChecking(false));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  function reload() {
    setReloadKey((key) => key + 1);
  }

  async function fetchPage<T>(
    path: string,
    params: { current?: number; pageSize?: number } & Record<string, unknown>,
    extraKeys: string[] = [],
  ): Promise<PagedData<T>> {
    if (!token) return { data: [], total: 0, success: false };
    const page = params.current ?? 1;
    const size = params.pageSize ?? DEFAULT_PAGE_SIZE;
    const query = new URLSearchParams({ page: String(page), size: String(size) });
    for (const key of extraKeys) {
      const value = params[key];
      if (value !== undefined && value !== null && value !== '') {
        query.set(key, String(value));
      }
    }
    try {
      setError('');
      const result = await apiRequest<PageResult<T>>(`${path}?${query.toString()}`, token);
      return { data: result.items, total: result.total, success: true };
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载失败');
      return { data: [], total: 0, success: false };
    }
  }

  async function fetchClientPage<T>(
    path: string,
    params: { current?: number; pageSize?: number },
  ): Promise<PagedData<T>> {
    if (!token) return { data: [], total: 0, success: false };
    const page = params.current ?? 1;
    const size = params.pageSize ?? DEFAULT_PAGE_SIZE;
    try {
      setError('');
      const all = await apiRequest<T[]>(path, token);
      const start = (page - 1) * size;
      return { data: all.slice(start, start + size), total: all.length, success: true };
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载失败');
      return { data: [], total: 0, success: false };
    }
  }

  async function handleLogin(values: LoginValues) {
    setError('');
    setLoggingIn(true);
    try {
      const result = await apiLogin(values.username, values.password);
      if (result.user.role !== 'ADMIN') {
        throw new Error('该账号不是管理员');
      }
      storeToken(result.accessToken);
      setToken(result.accessToken);
      setUser(result.user);
      reload();
    } catch (e) {
      setError(e instanceof Error ? e.message : '登录失败');
    } finally {
      setLoggingIn(false);
    }
  }

  async function toggleExtension(ext: ExtensionView) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/extensions/${ext.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify({ enabled: !ext.enabled }),
      });
      message.success(ext.enabled ? '扩展已停用' : '扩展已启用');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '操作失败');
    }
  }

  async function installExtension(file: File) {
    if (!token) return;
    try {
      const form = new FormData();
      form.append('file', file);
      await uploadForm<unknown>('/api/v1/extensions/install', token, form);
      message.success('插件已安装');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '安装失败');
    }
  }

  async function bindSlot(slot: SlotView, extensionId: string) {
    if (!token) return;
    try {
      await apiRequest<SlotView[]>(`/api/v1/slots/${slot.slot}/binding`, token, {
        method: 'PUT',
        body: JSON.stringify({ extensionId }),
      });
      message.success('槽位绑定已更新');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '绑定失败');
    }
  }

  async function createLlm(values: LlmForm) {
    if (!token) throw new Error('未登录');
    await apiRequest('/api/v1/llm-profiles', token, {
      method: 'POST',
      body: JSON.stringify({ ...values, apiKey: values.apiKey ?? '' }),
    });
    reload();
  }

  async function deleteLlm(id: number) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/llm-profiles/${id}`, token, { method: 'DELETE' });
      message.success('模型配置已删除');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  async function createAgent(values: AgentForm) {
    if (!token) throw new Error('未登录');
    await apiRequest('/api/v1/agent-profiles', token, {
      method: 'POST',
      body: JSON.stringify(values),
    });
    reload();
  }

  async function deleteAgent(id: number) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/agent-profiles/${id}`, token, { method: 'DELETE' });
      message.success('助手已删除');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  async function createMember(values: MemberForm) {
    if (!token) throw new Error('未登录');
    await apiRequest('/api/v1/members', token, {
      method: 'POST',
      body: JSON.stringify(values),
    });
    reload();
  }

  async function deleteMember(id: number) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/members/${id}`, token, { method: 'DELETE' });
      message.success('成员已移除');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  function logout() {
    removeToken();
    setToken(null);
    setUser(null);
  }

  if (checking) {
    return <Flex align="center" justify="center" style={{ height: '100%', color: '#64748b' }}>加载中…</Flex>;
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
                  Plugento 管理端
                </Typography.Title>
                <Typography.Text type="secondary">企业 Agent 工作台 · 管理与配置</Typography.Text>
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
          </Flex>
        </Card>
      </div>
    );
  }

  const extensionColumns: ProColumns<ExtensionView>[] = [
    {
      title: 'ID',
      dataIndex: 'id',
      render: (_, record) => <Typography.Text code>{record.id}</Typography.Text>,
    },
    { title: '名称', dataIndex: 'name' },
    { title: '类型', dataIndex: 'kind', render: (_, record) => <Tag>{record.kind}</Tag> },
    { title: '版本', dataIndex: 'version' },
    {
      title: '可信等级',
      dataIndex: 'trustLevel',
      render: (_, record) => (
        <Tag color={record.trustLevel === 'verified' ? 'blue' : 'default'}>{record.trustLevel}</Tag>
      ),
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      render: (_, record) => (
        <Badge status={record.enabled ? 'success' : 'default'} text={record.enabled ? '已启用' : '已停用'} />
      ),
    },
    {
      title: '操作',
      valueType: 'option',
      render: (_, record) => (
        <Button size="small" onClick={() => void toggleExtension(record)}>
          {record.enabled ? '停用' : '启用'}
        </Button>
      ),
    },
  ];

  const slotColumns: ProColumns<SlotView>[] = [
    {
      title: '槽位',
      dataIndex: 'slot',
      render: (_, record) => <Typography.Text code>{record.slot}</Typography.Text>,
    },
    { title: '当前绑定', dataIndex: 'currentExtensionId', render: (_, record) => record.currentExtensionId ?? '—' },
    {
      title: '可选实现',
      valueType: 'option',
      render: (_, record) => (
        <Space wrap>
          {record.options.map((option) => (
            <Button
              key={option.extensionId}
              size="small"
              type={option.extensionId === record.currentExtensionId ? 'primary' : 'default'}
              onClick={() => void bindSlot(record, option.extensionId)}
            >
              {option.name}
            </Button>
          ))}
        </Space>
      ),
    },
  ];

  const llmColumns: ProColumns<LlmProfileView>[] = [
    { title: '名称', dataIndex: 'name' },
    { title: 'Base URL', dataIndex: 'baseUrl', render: (_, record) => <Typography.Text code>{record.baseUrl}</Typography.Text> },
    { title: '模型', dataIndex: 'model' },
    {
      title: 'API Key',
      dataIndex: 'hasApiKey',
      render: (_, record) => (
        <Tag color={record.hasApiKey ? 'green' : 'default'}>{record.hasApiKey ? '已配置' : '未配置'}</Tag>
      ),
    },
    {
      title: '默认',
      dataIndex: 'isDefault',
      render: (_, record) => (record.isDefault ? <Tag color="blue">默认</Tag> : '—'),
    },
    {
      title: '操作',
      valueType: 'option',
      render: (_, record) => (
        <Popconfirm title="确认删除这个模型配置？" onConfirm={() => void deleteLlm(record.id)}>
          <Button size="small" danger type="link">
            删除
          </Button>
        </Popconfirm>
      ),
    },
  ];

  const agentColumns: ProColumns<AgentProfileView>[] = [
    { title: '名称', dataIndex: 'name' },
    {
      title: '系统提示词',
      dataIndex: 'systemPrompt',
      render: (_, record) => (
        <Typography.Text ellipsis={{ tooltip: true }} style={{ maxWidth: 360 }}>
          {record.systemPrompt}
        </Typography.Text>
      ),
    },
    {
      title: '默认',
      dataIndex: 'isDefault',
      render: (_, record) => (record.isDefault ? <Tag color="blue">默认</Tag> : '—'),
    },
    {
      title: '操作',
      valueType: 'option',
      render: (_, record) => (
        <Popconfirm title="确认删除这个助手？" onConfirm={() => void deleteAgent(record.id)}>
          <Button size="small" danger type="link">
            删除
          </Button>
        </Popconfirm>
      ),
    },
  ];

  const skillColumns: ProColumns<SkillView>[] = [
    { title: 'Key', dataIndex: 'key', render: (_, record) => <Typography.Text code>{record.key}</Typography.Text> },
    { title: '名称', dataIndex: 'name' },
    { title: '说明', dataIndex: 'description' },
  ];

  const memberColumns: ProColumns<MemberView>[] = [
    { title: 'ID', dataIndex: 'id' },
    { title: '用户名', dataIndex: 'username' },
    { title: '显示名', dataIndex: 'displayName' },
    { title: '角色', dataIndex: 'role', render: (_, record) => <Tag color={record.role === 'ADMIN' ? 'blue' : 'default'}>{record.role}</Tag> },
    {
      title: '操作',
      valueType: 'option',
      render: (_, record) => (
        <Popconfirm title="确认移除这个成员？" onConfirm={() => void deleteMember(record.id)}>
          <Button size="small" danger type="link">
            移除
          </Button>
        </Popconfirm>
      ),
    },
  ];

  const runColumns: ProColumns<RunAdminView>[] = [
    { title: 'Run', dataIndex: 'id' },
    { title: '会话', dataIndex: 'sessionId' },
    {
      title: '状态',
      dataIndex: 'status',
      render: (_, record) => (
        <Tag color={record.status === 'COMPLETED' ? 'green' : record.status === 'FAILED' ? 'red' : 'blue'}>{record.status}</Tag>
      ),
    },
    { title: 'Prompt tokens', dataIndex: 'promptTokens', render: (_, record) => record.promptTokens ?? '—' },
    {
      title: 'Completion tokens',
      dataIndex: 'completionTokens',
      render: (_, record) => record.completionTokens ?? '—',
    },
    { title: '开始时间', dataIndex: 'startedAt', render: (_, record) => formatTime(record.startedAt) },
    {
      title: '错误',
      dataIndex: 'errorMessage',
      render: (_, record) => (
        <Typography.Text ellipsis={{ tooltip: true }} style={{ maxWidth: 260 }}>
          {record.errorMessage ?? ''}
        </Typography.Text>
      ),
    },
  ];

  const logColumns: ProColumns<AuditLogView>[] = [
    {
      title: '时间',
      dataIndex: 'createdAt',
      width: 180,
      render: (_, record) => <Typography.Text style={{ fontSize: 12 }}>{formatTime(record.createdAt)}</Typography.Text>,
    },
    {
      title: '操作人',
      dataIndex: 'actorUsername',
      width: 150,
      render: (_, record) => (
        <Space direction="vertical" size={0}>
          <Typography.Text>{record.actorDisplayName || record.actorUsername || '—'}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {record.actorUsername ?? `#${record.actorId ?? '-'}`} · {record.actorRole ?? '—'}
          </Typography.Text>
        </Space>
      ),
    },
    {
      title: '操作',
      dataIndex: 'description',
      render: (_, record) => (
        <Space direction="vertical" size={2}>
          <Typography.Text>{record.description}</Typography.Text>
          <Tag style={{ width: 'fit-content' }}>{record.action}</Tag>
        </Space>
      ),
    },
    {
      title: '目标',
      dataIndex: 'targetType',
      width: 150,
      render: (_, record) =>
        record.targetType ? (
          <Typography.Text code>
            {record.targetType}
            {record.targetId ? ` #${record.targetId}` : ''}
          </Typography.Text>
        ) : (
          '—'
        ),
    },
    {
      title: '请求',
      dataIndex: 'path',
      render: (_, record) => (
        <Typography.Text code style={{ fontSize: 12 }}>
          {record.httpMethod} {record.path}
        </Typography.Text>
      ),
    },
    {
      title: '结果',
      dataIndex: 'success',
      width: 110,
      render: (_, record) => (
        <Tag color={record.success ? 'green' : 'red'}>
          {record.success ? '成功' : '失败'}
          {record.statusCode ? ` ${record.statusCode}` : ''}
        </Tag>
      ),
    },
    { title: 'IP', dataIndex: 'ip', width: 130, render: (_, record) => record.ip ?? '—' },
    {
      title: '错误信息',
      dataIndex: 'errorMessage',
      render: (_, record) =>
        record.errorMessage ? (
          <Typography.Text type="danger" ellipsis={{ tooltip: true }} style={{ maxWidth: 220 }}>
            {record.errorMessage}
          </Typography.Text>
        ) : (
          '—'
        ),
    },
  ];

  return (
    <ProLayout
      title="Plugento 管理端"
      logo={
        <Avatar shape="square" size={30} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
          P
        </Avatar>
      }
      layout="side"
      fixSiderbar
      fixedHeader
      siderWidth={240}
      location={{ pathname: `/${tab}` }}
      route={{ path: '/', routes: MENU_ITEMS }}
      menuItemRender={(item, dom) => (
        <a
          href={item.path}
          onClick={(event) => {
            event.preventDefault();
            if (item.path) {
              setError('');
              setTab(item.path.replace('/', '') as Tab);
            }
          }}
        >
          {dom}
        </a>
      )}
      actionsRender={() => [
        <Button key="refresh" icon={<ReloadOutlined />} onClick={reload}>
          刷新
        </Button>,
        <Button key="logout" icon={<LogoutOutlined />} onClick={logout}>
          退出
        </Button>,
      ]}
      avatarProps={{ icon: <UserOutlined />, title: `${user.displayName} · ${user.role}`, size: 'small' }}
      contentStyle={{ padding: 0 }}
      style={{ minHeight: '100vh' }}
    >
      <PageContainer title={TAB_TITLES[tab]} subTitle="企业 Agent 工作台 · 插件、槽位、模型与成员管理">
        {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}

        {tab === 'extensions' && (
          <PagedTable<ExtensionView>
            rowKey="id"
            headerTitle="扩展插件"
            columns={extensionColumns}
            search={false}
            options={false}
            params={reloadParams}
            request={(params) => fetchPage<ExtensionView>('/api/v1/extensions', params)}
            toolBarRender={() => [
              <Upload
                key="install"
                accept=".zip"
                showUploadList={false}
                beforeUpload={(file) => {
                  void installExtension(file);
                  return false;
                }}
              >
                <Button type="primary" icon={<UploadOutlined />}>
                  安装插件 zip
                </Button>
              </Upload>,
            ]}
          />
        )}

        {tab === 'slots' && (
          <PagedTable<SlotView>
            rowKey="slot"
            headerTitle="槽位绑定"
            columns={slotColumns}
            search={false}
            options={false}
            params={reloadParams}
            request={(params) => fetchClientPage<SlotView>('/api/v1/slots', params)}
          />
        )}

        {tab === 'models' && (
          <>
            <Flex justify="flex-end" style={{ marginBottom: 12 }}>
              <ModalForm<LlmForm>
                title="新增模型"
                width={520}
                trigger={
                  <Button type="primary" icon={<PlusOutlined />}>
                    新增模型
                  </Button>
                }
                onFinish={async (values) => {
                  try {
                    await createLlm(values);
                    message.success('模型已新增');
                    return true;
                  } catch (e) {
                    message.error(e instanceof Error ? e.message : '创建失败');
                    return false;
                  }
                }}
              >
                <ProFormText name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]} />
                <ProFormText
                  name="baseUrl"
                  label="Base URL"
                  placeholder="https://api.deepseek.com/v1"
                  rules={[{ required: true, message: '请输入 Base URL' }]}
                />
                <ProFormText name="model" label="模型" rules={[{ required: true, message: '请输入模型名称' }]} />
                <ProFormText.Password name="apiKey" label="API Key" placeholder="只写不回显" />
                <ProFormSwitch name="isDefault" label="设为默认" />
              </ModalForm>
            </Flex>
            <PagedTable<LlmProfileView>
              rowKey="id"
              headerTitle="模型配置"
              columns={llmColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<LlmProfileView>('/api/v1/llm-profiles', params)}
            />
          </>
        )}

        {tab === 'assistants' && (
          <>
            <Flex justify="flex-end" style={{ marginBottom: 12 }}>
              <ModalForm<AgentForm>
                title="新增助手"
                width={520}
                trigger={
                  <Button type="primary" icon={<PlusOutlined />}>
                    新增助手
                  </Button>
                }
                onFinish={async (values) => {
                  try {
                    await createAgent(values);
                    message.success('助手已新增');
                    return true;
                  } catch (e) {
                    message.error(e instanceof Error ? e.message : '创建失败');
                    return false;
                  }
                }}
              >
                <ProFormText name="name" label="助手名称" rules={[{ required: true, message: '请输入助手名称' }]} />
                <ProFormTextArea name="systemPrompt" label="系统提示词" fieldProps={{ rows: 4 }} />
                <ProFormSwitch name="isDefault" label="设为默认" />
              </ModalForm>
            </Flex>
            <PagedTable<AgentProfileView>
              rowKey="id"
              headerTitle="助手配置"
              columns={agentColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<AgentProfileView>('/api/v1/agent-profiles', params)}
            />
          </>
        )}

        {tab === 'skills' && (
          <PagedTable<SkillView>
            rowKey="key"
            headerTitle="技能列表"
            columns={skillColumns}
            search={false}
            options={false}
            params={reloadParams}
            request={(params) => fetchClientPage<SkillView>('/api/v1/skills', params)}
          />
        )}

        {tab === 'members' && (
          <>
            <Flex justify="flex-end" style={{ marginBottom: 12 }}>
              <ModalForm<MemberForm>
                title="新增成员"
                width={480}
                initialValues={{ role: 'MEMBER' }}
                trigger={
                  <Button type="primary" icon={<PlusOutlined />}>
                    新增成员
                  </Button>
                }
                onFinish={async (values) => {
                  try {
                    await createMember(values);
                    message.success('成员已新增');
                    return true;
                  } catch (e) {
                    message.error(e instanceof Error ? e.message : '创建失败');
                    return false;
                  }
                }}
              >
                <ProFormText name="username" label="用户名" rules={[{ required: true, message: '请输入用户名' }]} />
                <ProFormText.Password
                  name="password"
                  label="初始密码"
                  placeholder="至少 8 位"
                  rules={[{ required: true, message: '请输入初始密码' }]}
                />
                <ProFormText name="displayName" label="显示名" rules={[{ required: true, message: '请输入显示名' }]} />
                <ProFormSelect
                  name="role"
                  label="角色"
                  options={[
                    { value: 'MEMBER', label: 'MEMBER' },
                    { value: 'ADMIN', label: 'ADMIN' },
                  ]}
                  rules={[{ required: true, message: '请选择角色' }]}
                />
              </ModalForm>
            </Flex>
            <PagedTable<MemberView>
              rowKey="id"
              headerTitle="成员管理"
              columns={memberColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<MemberView>('/api/v1/members', params)}
            />
          </>
        )}

        {tab === 'runs' && (
          <PagedTable<RunAdminView>
            rowKey="id"
            headerTitle="运行记录"
            columns={runColumns}
            search={false}
            options={false}
            params={reloadParams}
            request={(params) => fetchPage<RunAdminView>('/api/v1/admin/runs', params)}
          />
        )}

        {tab === 'logs' && (
          <Flex vertical gap={12}>
            <Flex gap={8} wrap align="center">
              <Input.Search
                allowClear
                placeholder="搜索操作人 / 描述 / 路径 / 目标"
                style={{ width: 300 }}
                onSearch={(value) =>
                  setLogFilters((prev) => ({ ...prev, keyword: value.trim() || undefined }))
                }
              />
              <Select
                allowClear
                placeholder="操作类型"
                style={{ width: 190 }}
                value={logFilters.action}
                onChange={(value: string | undefined) =>
                  setLogFilters((prev) => ({ ...prev, action: value || undefined }))
                }
                options={AUDIT_ACTION_OPTIONS}
              />
              <Select
                allowClear
                placeholder="执行结果"
                style={{ width: 130 }}
                value={logFilters.success}
                onChange={(value: string | undefined) =>
                  setLogFilters((prev) => ({ ...prev, success: value || undefined }))
                }
                options={[
                  { value: 'true', label: '成功' },
                  { value: 'false', label: '失败' },
                ]}
              />
              <Button onClick={() => setLogFilters({})}>重置筛选</Button>
            </Flex>
            <PagedTable<AuditLogView>
              rowKey="id"
              headerTitle="管理员操作日志"
              columns={logColumns}
              search={false}
              options={false}
              params={logParams}
              request={(params) =>
                fetchPage<AuditLogView>('/api/v1/admin/audit-logs', params, ['keyword', 'action', 'success'])
              }
            />
          </Flex>
        )}
      </PageContainer>
    </ProLayout>
  );
}
