import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import type {
  Agent,
  AgentTemplate,
  PageResult,
  Skill as SkillView,
  SkillTemplate,
  User,
} from '@plugento/core';
import { GatewayAdminPanel, GatewayClient, GatewayClientProvider } from '@plugento/gateway-admin';
import {
  apiLogin,
  apiRequest,
  clearToken as removeToken,
  getToken as readToken,
  setToken as storeToken,
  uploadForm,
} from '@plugento/core';
import {
  AgentIcon,
  Alert,
  App as AntApp,
  ApiOutlined,
  AppstoreOutlined,
  Avatar,
  Badge,
  BarChartOutlined,
  Button,
  Card,
  ClockCircleOutlined,
  Col,
  DEFAULT_PAGE_SIZE,
  DeploymentUnitOutlined,
  Descriptions,
  DragOutlined,
  Drawer,
  EditOutlined,
  Empty,
  FileTextOutlined,
  Flex,
  Form,
  HistoryOutlined,
  Input,
  Layout,
  List,
  LockOutlined,
  LoginShell,
  LogoutOutlined,
  Menu,
  Modal,
  ModalForm,
  PAGE_SIZE_OPTIONS,
  PagedTable,
  Pagination,
  PlusOutlined,
  Popconfirm,
  ProFormDependency,
  ProFormDigit,
  ProFormSelect,
  ProFormSwitch,
  ProFormText,
  ProFormTextArea,
  ReloadOutlined,
  RobotOutlined,
  Row,
  Select,
  Space,
  Spin,
  StarOutlined,
  Tabs,
  Tag,
  TeamOutlined,
  ThunderboltOutlined,
  Timeline,
  Tooltip,
  Typography,
  Upload,
  UploadOutlined,
  UserOutlined,
  type MenuProps,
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
  label: string;
  description: string;
  currentExtensionId: string | null;
  options: { extensionId: string; name: string }[];
};

type AgentProfileView = Agent;

type LlmProfileView = {
  id: number;
  name: string;
  providerKind: string;
  baseUrl: string;
  model: string;
  contextWindow: number;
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
  requestJson: string | null;
  changesJson: string | null;
  ip: string | null;
  userAgent: string | null;
  createdAt: string;
};

type ExtensionConfigField = {
  key: string;
  label: string;
  type: string;
  secret: boolean;
  required: boolean;
  description: string;
  defaultValue: string | null;
  options: string[];
};

type ExtensionConfigView = {
  extensionId: string;
  fields: ExtensionConfigField[];
  values: Record<string, string>;
  configuredSecrets: string[];
};

type ExtensionLogView = {
  extensionId: string;
  runtimeState: string;
  enabled: boolean;
  connected: boolean;
  lastError: string | null;
  lines: string[];
};

type ExtensionVersionView = {
  id: number;
  version: string;
  active: boolean;
  manifestJson: string;
  packagePath: string;
  installedAt: string;
};

type SkillAdminView = {
  id: number | null;
  key: string;
  name: string;
  description: string;
  promptMd: string;
  enabled: boolean;
  builtin: boolean;
  createdAt: string | null;
};

type SkillForm = { key: string; name: string; description?: string; promptMd: string; enabled?: boolean };
type ExternalAgentView = {
  id: number;
  runtimeKey: string;
  name: string;
  icon: string;
  category: string;
  description: string;
  protocol: string;
  command: string[];
  sandboxMode: string;
  sandboxImage: string | null;
  permissionMode: string;
  env: Record<string, string>;
  secretKeys: string[];
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
};
type ExternalAgentTemplate = {
  key: string;
  name: string;
  icon: string;
  category: string;
  description: string;
  protocol: string;
  command: string[];
  sandboxMode: string;
  sandboxImage: string | null;
  permissionMode: string;
  env: Record<string, string>;
};
type ExternalAgentStatus = {
  enabled: boolean;
  sandboxModes: string[];
  permissionModes: string[];
  defaultSandboxMode: string;
  dockerNetwork: string;
};
type CapabilitiesView = {
  capabilities: string[];
  modules: { id: string; name: string; description: string; capabilities: string[]; adminMenus: string[] }[];
};
type ExternalAgentForm = {
  runtimeKey: string;
  name: string;
  icon?: string;
  category?: string;
  description?: string;
  command: string;
  sandboxMode: string;
  sandboxImage?: string;
  permissionMode: string;
  env?: string;
  secretEnv?: string;
  enabled?: boolean;
};
type UsageSummary = { requests: number; promptTokens: number; completionTokens: number; avgLatencyMs: number };
type UsageRecordView = {
  id: number;
  runId: number | null;
  model: string;
  promptTokens: number;
  completionTokens: number;
  latencyMs: number;
  createdAt: string;
};
type RunStepView = {
  id: number;
  seq: number;
  type: string;
  toolName: string | null;
  requestJson: string | null;
  responseJson: string | null;
  status: string;
  errorMessage: string | null;
  startedAt: string | null;
  finishedAt: string | null;
};

type TraceEventView = {
  id: number;
  eventId: string;
  runId: number | null;
  traceId: string;
  spanId: string | null;
  seq: number | null;
  type: string;
  name: string | null;
  status: string | null;
  payloadJson: string | null;
  createdAt: string;
};

type RunTraceView = {
  traceId: string;
  run: RunAdminView;
  steps: RunStepView[];
  events: TraceEventView[];
  auditLogs: AuditLogView[];
};

type Tab = 'extensions' | 'slots' | 'models' | 'gateway' | 'agents' | 'skills' | 'external' | 'members' | 'runs' | 'usage' | 'logs';
type LoginValues = { username: string; password: string };
type LlmForm = {
  name: string;
  baseUrl: string;
  model: string;
  contextWindow?: number;
  apiKey?: string;
  isDefault?: boolean;
};
type AgentForm = {
  name: string;
  description?: string;
  systemPrompt: string;
  icon?: string;
  category?: string;
  skillKeys?: string[];
  isDefault?: boolean;
  enabled?: boolean;
  runtimeKind?: string;
};
type MemberForm = { username: string; password: string; displayName: string; role: string };
type LogFilters = { keyword?: string; action?: string; success?: string };
type PagedData<T> = { data: T[]; total: number; success: boolean };

const TAB_TITLES: Record<Tab, string> = {
  extensions: '扩展管理',
  slots: '槽位绑定',
  models: '模型配置',
  gateway: '路由网关',
  agents: 'Agent 市场',
  skills: '技能市场',
  external: '运行底座',
  members: '成员管理',
  runs: '运行记录',
  usage: '用量统计',
  logs: '操作日志',
};

const TAB_SUBTITLES: Record<Tab, string> = {
  extensions: '安装、启停与配置插件，管理扩展的版本、日志和密钥',
  slots: '通过拖拽为 14 个微内核槽位切换实现，全部能力皆可替换',
  models: '配置可用的模型服务与默认模型',
  gateway: '模型路由网关：Provider / Key、模型路由、客户端 Key 与实时流转图',
  agents: '管理多 Agent：每个 Agent 可组合多个技能并绑定到会话',
  skills: '管理插件技能与自定义技能，可从模板市场快速安装',
  external: '管理 Agent 可选的运行底座（Claude Code / Codex / Pi），在 Docker 云端沙箱中执行',
  members: '管理当前工作区的成员与角色',
  runs: '查看 Agent 运行记录与步骤时间线',
  usage: '统计模型调用次数、Token 用量与平均耗时',
  logs: '统一审计登录与所有写操作',
};

const MENU_ITEMS: MenuProps['items'] = [
  {
    type: 'group',
    label: '智能体',
    children: [
      { key: 'agents', label: 'Agent 市场', icon: <RobotOutlined /> },
      { key: 'skills', label: '技能市场', icon: <AppstoreOutlined /> },
    ],
  },
  {
    type: 'group',
    label: '能力接入',
    children: [
      { key: 'models', label: '模型配置', icon: <ThunderboltOutlined /> },
      { key: 'slots', label: '槽位绑定', icon: <ApiOutlined /> },
      { key: 'extensions', label: '扩展管理', icon: <AppstoreOutlined /> },
    ],
  },
  {
    type: 'group',
    label: '运行治理',
    children: [
      { key: 'runs', label: '运行记录', icon: <HistoryOutlined /> },
      { key: 'usage', label: '用量统计', icon: <BarChartOutlined /> },
      { key: 'logs', label: '操作日志', icon: <FileTextOutlined /> },
    ],
  },
  {
    type: 'group',
    label: '组织管理',
    children: [{ key: 'members', label: '成员管理', icon: <TeamOutlined /> }],
  },
];

function menuItemsWithCapabilities(externalEnabled: boolean, gatewayEnabled: boolean): MenuProps['items'] {
  const items = MENU_ITEMS ?? [];
  if (!externalEnabled && !gatewayEnabled) {
    return items;
  }
  return items.map((group) => {
    if (group && 'label' in group && group.label === '能力接入' && 'children' in group) {
      const extra: NonNullable<MenuProps['items']> = [];
      if (gatewayEnabled) {
        extra.push({ key: 'gateway', label: '路由网关', icon: <DeploymentUnitOutlined /> });
      }
      if (externalEnabled) {
        extra.push({ key: 'external', label: '运行底座', icon: <DeploymentUnitOutlined /> });
      }
      return { ...group, children: [...(group.children ?? []), ...extra] };
    }
    return group;
  });
}

const EXTERNAL_PERMISSION_OPTIONS = [
  { value: 'READ_ONLY', label: 'READ_ONLY 只读' },
  { value: 'WORKSPACE_WRITE', label: 'WORKSPACE_WRITE 工作区可写' },
  { value: 'FULL_AUTO', label: 'FULL_AUTO 自动执行' },
];

const EXTERNAL_SANDBOX_OPTIONS = [
  { value: 'DOCKER', label: 'DOCKER（云端容器沙箱）' },
];

const AGENT_CATEGORIES = ['通用', '办公', '财务', '研发', '数据分析', '客服'];

const SLOT_GROUPS: { title: string; slots: string[] }[] = [
  { title: '执行内核', slots: ['HARNESS', 'EXECUTOR', 'CONTEXT', 'TRIGGER'] },
  { title: '模型与工具', slots: ['MODEL_PROVIDER', 'TOOL_PROVIDER', 'MCP_HOST', 'CHANNEL'] },
  { title: '存储与身份', slots: ['FILE_STORAGE', 'IDENTITY', 'EXTENSION_SOURCE', 'UI'] },
  { title: '策略与观测', slots: ['POLICY', 'TELEMETRY'] },
];

const AUDIT_ACTION_OPTIONS = [
  { value: 'auth.login', label: '用户登录' },
  { value: 'auth.login.failed', label: '用户登录失败' },
  { value: 'auth.refresh', label: '刷新登录令牌' },
  { value: 'auth.refresh.failed', label: '刷新令牌失败' },
  { value: 'auth.logout', label: '退出登录' },
  { value: 'extension.update', label: '修改扩展启停状态' },
  { value: 'extension.install', label: '安装扩展插件' },
  { value: 'extension.config.update', label: '更新扩展配置' },
  { value: 'extension.rollback', label: '回滚扩展版本' },
  { value: 'slot.bind', label: '切换槽位绑定' },
  { value: 'llm.create', label: '新增模型配置' },
  { value: 'llm.update', label: '修改模型配置' },
  { value: 'llm.delete', label: '删除模型配置' },
  { value: 'llm.models.fetch', label: '拉取模型列表' },
  { value: 'agent.create', label: '新增 Agent' },
  { value: 'agent.update', label: '修改 Agent' },
  { value: 'agent.delete', label: '删除 Agent' },
  { value: 'agent.icon.upload', label: '上传 Agent 图标' },
  { value: 'member.create', label: '新增成员' },
  { value: 'member.delete', label: '移除成员' },
  { value: 'session.create', label: '新建会话' },
  { value: 'session.delete', label: '删除会话' },
  { value: 'run.start', label: '发起 Agent 运行' },
  { value: 'run.confirm', label: '确认工具执行' },
  { value: 'run.cancel', label: '取消 Agent 运行' },
  { value: 'file.upload', label: '上传文件' },
  { value: 'skill.create', label: '新增技能' },
  { value: 'skill.update', label: '修改技能' },
  { value: 'skill.delete', label: '删除技能' },
  { value: 'gateway.config', label: '修改模型路由网关配置' },
  { value: 'external.install', label: '安装运行底座模板' },
  { value: 'external.create', label: '新增运行底座' },
  { value: 'external.update', label: '修改运行底座' },
  { value: 'external.delete', label: '删除运行底座' },
];

function formatTime(value?: string | null): string {
  if (!value) return '—';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleString('zh-CN', { hour12: false });
}

function prettyJson(value?: string | null): string {
  if (!value) return '';
  try {
    return JSON.stringify(JSON.parse(value), null, 2);
  } catch {
    return value;
  }
}

function diffMs(start?: string | null, end?: string | null): number {
  if (!start || !end) return 0;
  const a = new Date(start).getTime();
  const b = new Date(end).getTime();
  if (Number.isNaN(a) || Number.isNaN(b)) return 0;
  return Math.max(0, b - a);
}

function computeWaterfall(run: RunAdminView, steps: RunStepView[]) {
  const starts = steps
    .map((step) => (step.startedAt ? new Date(step.startedAt).getTime() : NaN))
    .filter((value) => Number.isFinite(value));
  const ends = steps
    .map((step) => (step.finishedAt ? new Date(step.finishedAt).getTime() : NaN))
    .filter((value) => Number.isFinite(value));
  const rawStart = run.startedAt ? new Date(run.startedAt).getTime() : NaN;
  const rawEnd = run.finishedAt ? new Date(run.finishedAt).getTime() : NaN;
  const start = Number.isFinite(rawStart)
    ? rawStart
    : starts.length > 0
      ? Math.min(...starts)
      : Date.now();
  const end = Number.isFinite(rawEnd)
    ? rawEnd
    : ends.length > 0
      ? Math.max(...ends)
      : start + 1;
  return { start, total: Math.max(1, end - start) };
}

function formatNumber(value?: number | null): string {
  return (value ?? 0).toLocaleString('zh-CN');
}

function parseEnvLines(text?: string): Record<string, string> {
  const out: Record<string, string> = {};
  if (!text) return out;
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith('#')) continue;
    const index = line.indexOf('=');
    if (index <= 0) continue;
    const key = line.slice(0, index).trim();
    const value = line.slice(index + 1).trim();
    if (key && value) out[key] = value;
  }
  return out;
}

function formatEnvLines(env?: Record<string, string> | null): string {
  if (!env) return '';
  return Object.entries(env).map(([key, value]) => `${key}=${value}`).join('\n');
}

function permissionLabel(value?: string | null): string {
  return EXTERNAL_PERMISSION_OPTIONS.find((option) => option.value === value)?.label.split(' ')[0] ?? value ?? '—';
}

/** 列表页统一白底面板：标题/说明 + 右侧主操作 + 可选筛选行 + 表格。 */
function ListPanel({
  title,
  hint,
  extra,
  filters,
  children,
}: {
  title: string;
  hint?: string;
  extra?: ReactNode;
  filters?: ReactNode;
  children: ReactNode;
}) {
  return (
    <section className="plugento-list-panel">
      <div className="plugento-list-panel-head">
        <div className="plugento-list-panel-heading">
          <span className="plugento-list-panel-title">{title}</span>
          {hint && <span className="plugento-list-panel-hint">{hint}</span>}
        </div>
        {extra && <div className="plugento-list-panel-actions">{extra}</div>}
      </div>
      {filters && <div className="plugento-list-filters">{filters}</div>}
      {children}
    </section>
  );
}

/** 卡片区块标题行：标题 + 说明 + 右侧操作。 */
function SectionHead({ title, hint, extra }: { title: ReactNode; hint?: ReactNode; extra?: ReactNode }) {
  return (
    <div className="plugento-section-head">
      <div className="plugento-section-heading">
        <span className="plugento-section-title">{title}</span>
        {hint && <span className="plugento-section-hint">{hint}</span>}
      </div>
      {extra && <div className="plugento-section-extra">{extra}</div>}
    </div>
  );
}

function AgentIconUpload({
  value,
  onChange,
  token,
}: {
  value?: string;
  onChange?: (value: string) => void;
  token: string | null;
}) {
  const { message } = AntApp.useApp();
  const [uploading, setUploading] = useState(false);

  async function upload(file: File) {
    if (!token) return;
    if (!file.type.startsWith('image/')) {
      message.error('请选择 PNG / JPG / WebP / GIF 图片');
      return;
    }
    if (file.size > 1024 * 1024) {
      message.error('图标不能超过 1MB');
      return;
    }
    setUploading(true);
    try {
      const form = new FormData();
      form.append('file', file);
      const result = await uploadForm<{ url: string }>('/api/v1/agent-profiles/icon', token, form);
      onChange?.(result.url);
      message.success('图标已上传');
    } catch (e) {
      message.error(e instanceof Error ? e.message : '图标上传失败');
    } finally {
      setUploading(false);
    }
  }

  return (
    <Flex align="center" gap={14}>
      <AgentIcon icon={value} size={48} />
      <Flex vertical gap={6}>
        <Space>
          <Upload
            accept="image/png,image/jpeg,image/webp,image/gif"
            showUploadList={false}
            beforeUpload={(file) => {
              void upload(file as File);
              return false;
            }}
          >
            <Button icon={<UploadOutlined />} loading={uploading}>
              上传图标
            </Button>
          </Upload>
          {value && value !== '🤖' && <Button onClick={() => onChange?.('🤖')}>恢复默认</Button>}
        </Space>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          支持 PNG / JPG / WebP / GIF，建议正方形，不超过 1MB
        </Typography.Text>
      </Flex>
    </Flex>
  );
}

function LlmModelPickerField({ token }: { token: string | null }) {
  const form = Form.useFormInstance();
  const { message } = AntApp.useApp();
  const [loading, setLoading] = useState(false);
  const [open, setOpen] = useState(false);
  const [options, setOptions] = useState<string[]>([]);
  const [keyword, setKeyword] = useState('');

  async function fetchModels(baseUrl?: string, apiKey?: string) {
    if (!token) return;
    if (!baseUrl?.trim()) {
      message.warning('请先填写 Base URL');
      return;
    }
    if (!apiKey?.trim()) {
      message.warning('请先填写 API Key');
      return;
    }
    setLoading(true);
    try {
      const list = await apiRequest<string[]>('/api/v1/llm-profiles/models', token, {
        method: 'POST',
        body: JSON.stringify({ baseUrl: baseUrl.trim(), apiKey: apiKey.trim() }),
      });
      setOptions(list);
      setKeyword('');
      setOpen(true);
      if (list.length === 0) {
        message.info('未获取到可用模型');
      }
    } catch (e) {
      message.error(e instanceof Error ? e.message : '获取模型列表失败');
    } finally {
      setLoading(false);
    }
  }

  const filtered = options.filter((model) => model.toLowerCase().includes(keyword.trim().toLowerCase()));

  return (
    <>
      <ProFormDependency name={['baseUrl', 'apiKey']}>
        {({ baseUrl, apiKey }) => (
          <ProFormText
            name="model"
            label="模型"
            placeholder="输入模型名称，或点击右侧按钮从模型列表选择"
            rules={[{ required: true, message: '请输入模型名称' }]}
            fieldProps={{
              addonAfter: (
                <Button
                  type="link"
                  size="small"
                  loading={loading}
                  style={{ paddingInline: 4, height: 'auto' }}
                  onClick={() => void fetchModels(baseUrl as string | undefined, apiKey as string | undefined)}
                >
                  获取模型
                </Button>
              ),
            }}
          />
        )}
      </ProFormDependency>
      <Modal
        open={open}
        title="选择模型"
        footer={null}
        width={520}
        onCancel={() => setOpen(false)}
        destroyOnHidden
      >
        <Flex vertical gap={12}>
          <Input.Search
            allowClear
            placeholder="搜索模型"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
          />
          <div style={{ maxHeight: 360, overflowY: 'auto' }}>
            {filtered.length === 0 ? (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="没有匹配的模型" />
            ) : (
              <List
                size="small"
                dataSource={filtered}
                renderItem={(item) => (
                  <List.Item
                    style={{ cursor: 'pointer', padding: '8px 6px' }}
                    onClick={() => {
                      form.setFieldValue('model', item);
                      setOpen(false);
                      message.success(`已选择模型：${item}`);
                    }}
                  >
                    <Typography.Text code>{item}</Typography.Text>
                  </List.Item>
                )}
              />
            )}
          </div>
        </Flex>
      </Modal>
    </>
  );
}

export default function App() {
  const { message } = AntApp.useApp();
  const [token, setToken] = useState<string | null>(() => readToken());
  const [user, setUser] = useState<User | null>(null);
  const [checking, setChecking] = useState(Boolean(token));
  const [loggingIn, setLoggingIn] = useState(false);
  const [tab, setTab] = useState<Tab>('agents');
  const [error, setError] = useState('');
  const [reloadKey, setReloadKey] = useState(0);
  const [slots, setSlots] = useState<SlotView[]>([]);
  const [dragSlot, setDragSlot] = useState<string | null>(null);
  const [dragOverSlot, setDragOverSlot] = useState<string | null>(null);
  const [agents, setAgents] = useState<AgentProfileView[]>([]);
  const [agentTemplates, setAgentTemplates] = useState<AgentTemplate[]>([]);
  const [agentSkills, setAgentSkills] = useState<SkillAdminView[]>([]);
  const [agentModalOpen, setAgentModalOpen] = useState(false);
  const [editingAgent, setEditingAgent] = useState<AgentProfileView | null>(null);
  const [skillTemplates, setSkillTemplates] = useState<SkillTemplate[]>([]);
  const [skillPageData, setSkillPageData] = useState<PageResult<SkillAdminView> | null>(null);
  const [skillPage, setSkillPage] = useState(1);
  const [skillPageSize, setSkillPageSize] = useState(DEFAULT_PAGE_SIZE);
  const [logFilters, setLogFilters] = useState<LogFilters>({});
  const [configExt, setConfigExt] = useState<ExtensionView | null>(null);
  const [configData, setConfigData] = useState<ExtensionConfigView | null>(null);
  const [configValues, setConfigValues] = useState<Record<string, string>>({});
  const [configOpen, setConfigOpen] = useState(false);
  const [configSaving, setConfigSaving] = useState(false);
  const [logsExt, setLogsExt] = useState<ExtensionView | null>(null);
  const [logsData, setLogsData] = useState<ExtensionLogView | null>(null);
  const [logsOpen, setLogsOpen] = useState(false);
  const [versionsExt, setVersionsExt] = useState<ExtensionView | null>(null);
  const [versions, setVersions] = useState<ExtensionVersionView[]>([]);
  const [versionsOpen, setVersionsOpen] = useState(false);
  const [skillModalOpen, setSkillModalOpen] = useState(false);
  const [editingSkill, setEditingSkill] = useState<SkillAdminView | null>(null);
  const [usageSummary, setUsageSummary] = useState<UsageSummary | null>(null);
  const [runDetailOpen, setRunDetailOpen] = useState(false);
  const [runDetailLoading, setRunDetailLoading] = useState(false);
  const [runDetailId, setRunDetailId] = useState<number | null>(null);
  const [runDetailRun, setRunDetailRun] = useState<RunAdminView | null>(null);
  const [runTrace, setRunTrace] = useState<RunTraceView | null>(null);
  const [auditDetail, setAuditDetail] = useState<AuditLogView | null>(null);
  const [externalEnabled, setExternalEnabled] = useState(false);
  const [gatewayEnabled, setGatewayEnabled] = useState(false);
  const [externalStatus, setExternalStatus] = useState<ExternalAgentStatus | null>(null);
  const [externalRuntimes, setExternalRuntimes] = useState<ExternalAgentView[]>([]);
  const [externalModalOpen, setExternalModalOpen] = useState(false);
  const [editingRuntime, setEditingRuntime] = useState<ExternalAgentView | null>(null);

  const gatewayClient = useMemo(
    () =>
      token
        ? new GatewayClient({
            baseUrl: '/api/v1/admin/gateway',
            getToken: () => token,
            onUnauthorized: () => {
              removeToken();
              setToken(null);
              setUser(null);
            },
          })
        : null,
    [token],
  );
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

  useEffect(() => {
    if (tab !== 'usage' || !token) return;
    apiRequest<UsageSummary>('/api/v1/admin/usage/summary', token)
      .then(setUsageSummary)
      .catch((e) => message.error(e instanceof Error ? e.message : '加载用量统计失败'));
  }, [tab, token, reloadKey, message]);

  useEffect(() => {
    if (!token || !user) return;
    let active = true;
    apiRequest<CapabilitiesView>('/api/v1/capabilities', token)
      .then((caps) => {
        if (!active) return;
        const enabled = caps.capabilities.includes('external-agents');
        setExternalEnabled(enabled);
        setGatewayEnabled(caps.capabilities.includes('model-gateway'));
        if (enabled) {
          apiRequest<ExternalAgentStatus>('/api/v1/admin/external-agents/status', token)
            .then((status) => {
              if (active) setExternalStatus(status);
            })
            .catch(() => {
              if (active) setExternalStatus(null);
            });
        } else {
          setExternalStatus(null);
        }
      })
      .catch(() => {
        if (!active) return;
        setExternalEnabled(false);
        setGatewayEnabled(false);
        setExternalStatus(null);
      });
    return () => {
      active = false;
    };
  }, [token, user]);

  useEffect(() => {
    if (!token || !externalEnabled) return;
    let active = true;
    apiRequest<PageResult<ExternalAgentView>>('/api/v1/admin/external-agents?page=1&size=100', token)
      .then((page) => {
        if (active) setExternalRuntimes(page.items);
      })
      .catch(() => {
        if (active) setExternalRuntimes([]);
      });
    return () => {
      active = false;
    };
  }, [token, reloadKey, externalEnabled]);

  useEffect(() => {
    if (tab !== 'slots' || !token) return;
    apiRequest<SlotView[]>('/api/v1/slots', token)
      .then(setSlots)
      .catch((e) => message.error(e instanceof Error ? e.message : '加载槽位失败'));
  }, [tab, token, reloadKey, message]);

  useEffect(() => {
    if (tab !== 'agents' || !token) return;
    Promise.all([
      apiRequest<PageResult<AgentProfileView>>('/api/v1/agent-profiles?page=1&size=100', token),
      apiRequest<AgentTemplate[]>('/api/v1/agent-profiles/templates', token),
      apiRequest<PageResult<SkillAdminView>>('/api/v1/admin/skills?page=1&size=100', token),
    ])
      .then(([agentPage, templates, skillPageResult]) => {
        setAgents(agentPage.items);
        setAgentTemplates(templates);
        setAgentSkills(skillPageResult.items);
      })
      .catch((e) => message.error(e instanceof Error ? e.message : '加载 Agent 市场失败'));
  }, [tab, token, reloadKey, message]);

  useEffect(() => {
    if (tab !== 'skills' || !token) return;
    Promise.all([
      apiRequest<PageResult<SkillAdminView>>(
        `/api/v1/admin/skills?page=${skillPage}&size=${skillPageSize}`,
        token,
      ),
      apiRequest<SkillTemplate[]>('/api/v1/admin/skills/templates', token),
    ])
      .then(([pageData, templates]) => {
        setSkillPageData(pageData);
        setSkillTemplates(templates);
      })
      .catch((e) => message.error(e instanceof Error ? e.message : '加载技能市场失败'));
  }, [tab, token, reloadKey, skillPage, skillPageSize, message]);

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
      message.success(`已将「${slot.label || slot.slot}」切换到 ${extensionId}`);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '绑定失败');
    }
  }

  async function installAgentTemplate(template: AgentTemplate) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/agent-profiles/templates/${template.key}/install`, token, {
        method: 'POST',
      });
      message.success(`已安装「${template.name}」`);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '安装失败');
    }
  }

  async function setDefaultAgent(agent: AgentProfileView) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/agent-profiles/${agent.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify({ isDefault: true }),
      });
      message.success(`已将「${agent.name}」设为默认 Agent`);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '设置失败');
    }
  }

  async function installSkillTemplate(template: SkillTemplate) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/admin/skills/templates/${template.key}/install`, token, {
        method: 'POST',
      });
      message.success(`已安装技能「${template.name}」`);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '安装失败');
    }
  }

  async function openExtensionConfig(ext: ExtensionView) {
    if (!token) return;
    try {
      const data = await apiRequest<ExtensionConfigView>(`/api/v1/extensions/${ext.id}/config`, token);
      setConfigExt(ext);
      setConfigData(data);
      setConfigValues({ ...data.values });
      setConfigOpen(true);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载扩展配置失败');
    }
  }

  async function saveExtensionConfig() {
    if (!token || !configExt) return;
    setConfigSaving(true);
    try {
      const data = await apiRequest<ExtensionConfigView>(`/api/v1/extensions/${configExt.id}/config`, token, {
        method: 'PUT',
        body: JSON.stringify({ values: configValues }),
      });
      setConfigData(data);
      message.success('扩展配置已保存');
      setConfigOpen(false);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '保存扩展配置失败');
    } finally {
      setConfigSaving(false);
    }
  }

  async function openExtensionLogs(ext: ExtensionView) {
    if (!token) return;
    try {
      const data = await apiRequest<ExtensionLogView>(`/api/v1/extensions/${ext.id}/logs?tail=200`, token);
      setLogsExt(ext);
      setLogsData(data);
      setLogsOpen(true);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载扩展日志失败');
    }
  }

  async function openExtensionVersions(ext: ExtensionView) {
    if (!token) return;
    try {
      const data = await apiRequest<ExtensionVersionView[]>(`/api/v1/extensions/${ext.id}/versions`, token);
      setVersionsExt(ext);
      setVersions(data);
      setVersionsOpen(true);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载版本历史失败');
    }
  }

  async function rollbackVersion(version: string) {
    if (!token || !versionsExt) return;
    try {
      await apiRequest<ExtensionView>(
        `/api/v1/extensions/${versionsExt.id}/versions/${encodeURIComponent(version)}/rollback`,
        token,
        { method: 'POST' },
      );
      message.success(`已回滚到版本 ${version}`);
      setVersionsOpen(false);
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '回滚失败');
    }
  }

  async function saveSkill(values: SkillForm) {
    if (!token) throw new Error('未登录');
    if (editingSkill?.id) {
      await apiRequest(`/api/v1/admin/skills/${editingSkill.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify(values),
      });
    } else {
      await apiRequest('/api/v1/admin/skills', token, {
        method: 'POST',
        body: JSON.stringify(values),
      });
    }
    reload();
  }

  async function deleteSkill(id: number) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/admin/skills/${id}`, token, { method: 'DELETE' });
      message.success('技能已删除');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  async function loadRunTrace(runId: number, initialRun?: RunAdminView | null) {
    if (!token) return;
    setRunDetailId(runId);
    if (initialRun) {
      setRunDetailRun(initialRun);
    } else {
      setRunDetailRun((prev) => (prev?.id === runId ? prev : null));
    }
    setRunTrace(null);
    setRunDetailOpen(true);
    setRunDetailLoading(true);
    try {
      const trace = await apiRequest<RunTraceView>(`/api/v1/admin/runs/${runId}/trace`, token);
      setRunTrace(trace);
      setRunDetailRun(trace.run);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载运行追踪失败');
    } finally {
      setRunDetailLoading(false);
    }
  }

  async function openRunDetail(run: RunAdminView) {
    await loadRunTrace(run.id, run);
  }

  async function openRunDetailById(runId: number) {
    await loadRunTrace(runId);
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

  async function saveAgent(values: AgentForm) {
    if (!token) throw new Error('未登录');
    if (editingAgent) {
      await apiRequest(`/api/v1/agent-profiles/${editingAgent.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify(values),
      });
    } else {
      await apiRequest('/api/v1/agent-profiles', token, {
        method: 'POST',
        body: JSON.stringify(values),
      });
    }
    reload();
  }

  async function deleteAgent(id: number) {
    if (!token) return;
    try {
      await apiRequest(`/api/v1/agent-profiles/${id}`, token, { method: 'DELETE' });
      message.success('Agent 已删除');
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

  async function saveExternalRuntime(values: ExternalAgentForm) {
    if (!token) return;
    const payload = {
      runtimeKey: values.runtimeKey?.trim(),
      name: values.name?.trim(),
      icon: values.icon?.trim() || '🤖',
      category: values.category?.trim() || '编程',
      description: values.description?.trim() || '',
      protocol: 'ACP',
      command: (values.command ?? '').trim().split(/\s+/).filter(Boolean),
      sandboxMode: values.sandboxMode,
      sandboxImage: values.sandboxImage?.trim() || null,
      permissionMode: values.permissionMode,
      env: parseEnvLines(values.env),
      secretEnv: parseEnvLines(values.secretEnv),
      enabled: Boolean(values.enabled),
    };
    if (editingRuntime) {
      await apiRequest<ExternalAgentView>(`/api/v1/admin/external-agents/${editingRuntime.id}`, token, {
        method: 'PATCH',
        body: JSON.stringify(payload),
      });
    } else {
      await apiRequest<ExternalAgentView>('/api/v1/admin/external-agents', token, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    }
    reload();
  }

  async function deleteExternalRuntime(item: ExternalAgentView) {
    if (!token) return;
    try {
      await apiRequest<void>(`/api/v1/admin/external-agents/${item.id}`, token, { method: 'DELETE' });
      message.success('运行底座已删除');
      reload();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  function logout() {
    if (token) {
      void apiRequest<void>('/api/v1/auth/logout', token, {
        method: 'POST',
        body: JSON.stringify({}),
      }).catch(() => undefined);
    }
    removeToken();
    setToken(null);
    setUser(null);
    setExternalEnabled(false);
    setGatewayEnabled(false);
    setExternalStatus(null);
    setExternalRuntimes([]);
  }

  if (checking) {
    return <Flex align="center" justify="center" style={{ height: '100%', color: '#64748b' }}>加载中…</Flex>;
  }

  if (!token || !user) {
    return (
      <LoginShell
        eyebrow="PLUGENTO · ADMIN CONSOLE"
        pill="企业 Agent 工作台 · 管理与配置"
        heroTitle={
          <>
            把模型、Agent 与扩展，
            <br />
            收进一个控制台
          </>
        }
        heroDescription="配置模型与运行底座、管理 Agent 与技能市场、安装扩展并追踪每一次运行与操作审计。"
        features={[
          {
            icon: <ThunderboltOutlined />,
            title: '模型与 Agent 配置',
            description: '模型服务、上下文窗口、Agent 与技能组合统一管理',
          },
          {
            icon: <DeploymentUnitOutlined />,
            title: '扩展与运行底座',
            description: '插件生命周期、槽位绑定与外部运行底座按需开启',
          },
          {
            icon: <HistoryOutlined />,
            title: '运行追踪与审计',
            description: '步骤瀑布图、Token 用量与管理员操作日志集中查看',
          },
        ]}
        footnote="Plugento Admin · 微内核 + 14 槽位"
        title="管理员登录"
        subtitle="进入 Plugento 管理端"
        copyright="Plugento · 管理与配置"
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
            进入管理端
          </Button>
        </Form>
      </LoginShell>
    );
  }

  const extensionColumns: ProColumns<ExtensionView>[] = [
    {
      title: 'ID',
      dataIndex: 'id',
      width: 210,
      render: (_, record) => (
        <Typography.Text
          code
          ellipsis={{ tooltip: record.id }}
          style={{ display: 'inline-block', verticalAlign: 'bottom', maxWidth: 190, fontSize: 12 }}
        >
          {record.id}
        </Typography.Text>
      ),
    },
    { title: '名称', dataIndex: 'name', ellipsis: true },
    { title: '类型', dataIndex: 'kind', width: 130, render: (_, record) => <Tag>{record.kind}</Tag> },
    { title: '版本', dataIndex: 'version', width: 90 },
    {
      title: '可信等级',
      dataIndex: 'trustLevel',
      width: 110,
      render: (_, record) => (
        <Tag color={record.trustLevel === 'verified' ? 'blue' : 'default'}>{record.trustLevel}</Tag>
      ),
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      width: 110,
      render: (_, record) => (
        <Badge status={record.enabled ? 'success' : 'default'} text={record.enabled ? '已启用' : '已停用'} />
      ),
    },
    {
      title: '操作',
      valueType: 'option',
      width: 210,
      render: (_, record) => (
        <Space size={4} wrap>
          <Button size="small" type="link" onClick={() => void openExtensionConfig(record)}>
            配置
          </Button>
          <Button size="small" type="link" onClick={() => void openExtensionLogs(record)}>
            日志
          </Button>
          {!record.builtin && (
            <Button size="small" type="link" onClick={() => void openExtensionVersions(record)}>
              版本
            </Button>
          )}
          <Button size="small" type="link" danger={record.enabled} onClick={() => void toggleExtension(record)}>
            {record.enabled ? '停用' : '启用'}
          </Button>
        </Space>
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
    { title: '名称', dataIndex: 'name', width: 160, ellipsis: true },
    {
      title: 'Base URL',
      dataIndex: 'baseUrl',
      render: (_, record) => (
        <Typography.Text
          code
          ellipsis={{ tooltip: record.baseUrl }}
          style={{ maxWidth: 320, display: 'inline-block', verticalAlign: 'bottom', fontSize: 12 }}
        >
          {record.baseUrl}
        </Typography.Text>
      ),
    },
    { title: '模型', dataIndex: 'model', width: 170, ellipsis: true },
    {
      title: '上下文窗口',
      dataIndex: 'contextWindow',
      width: 140,
      render: (_, record) => (
        <span>{record.contextWindow ? `${record.contextWindow.toLocaleString()} tokens` : '—'}</span>
      ),
    },
    {
      title: 'API Key',
      dataIndex: 'hasApiKey',
      width: 110,
      render: (_, record) => (
        <Tag color={record.hasApiKey ? 'green' : 'default'}>{record.hasApiKey ? '已配置' : '未配置'}</Tag>
      ),
    },
    {
      title: '默认',
      dataIndex: 'isDefault',
      width: 90,
      render: (_, record) => (record.isDefault ? <Tag color="blue">默认</Tag> : '—'),
    },
    {
      title: '操作',
      valueType: 'option',
      width: 90,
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

  const skillColumns: ProColumns<SkillAdminView>[] = [
    { title: 'Key', dataIndex: 'key', render: (_, record) => <Typography.Text code>{record.key}</Typography.Text> },
    { title: '名称', dataIndex: 'name' },
    { title: '说明', dataIndex: 'description' },
    {
      title: '来源',
      dataIndex: 'builtin',
      width: 100,
      render: (_, record) => (record.builtin ? <Tag color="blue">插件</Tag> : <Tag>自定义</Tag>),
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      width: 100,
      render: (_, record) => <Badge status={record.enabled ? 'success' : 'default'} text={record.enabled ? '启用' : '停用'} />,
    },
    {
      title: '操作',
      valueType: 'option',
      render: (_, record) =>
        record.id == null ? (
          '—'
        ) : (
          <Space>
            <Button
              size="small"
              type="link"
              onClick={() => {
                setEditingSkill(record);
                setSkillModalOpen(true);
              }}
            >
              编辑
            </Button>
            <Popconfirm title="确认删除这个技能？" onConfirm={() => void deleteSkill(record.id as number)}>
              <Button size="small" danger type="link">
                删除
              </Button>
            </Popconfirm>
          </Space>
        ),
    },
  ];

  const usageColumns: ProColumns<UsageRecordView>[] = [
    { title: '时间', dataIndex: 'createdAt', width: 190, render: (_, record) => formatTime(record.createdAt) },
    { title: '模型', dataIndex: 'model', width: 180, ellipsis: true, render: (_, record) => <Tag>{record.model}</Tag> },
    { title: 'Run', dataIndex: 'runId', width: 90, render: (_, record) => record.runId ?? '—' },
    {
      title: 'Prompt tokens',
      dataIndex: 'promptTokens',
      width: 140,
      align: 'right',
      render: (_, record) => formatNumber(record.promptTokens),
    },
    {
      title: 'Completion tokens',
      dataIndex: 'completionTokens',
      width: 170,
      align: 'right',
      render: (_, record) => formatNumber(record.completionTokens),
    },
    {
      title: '总 tokens',
      dataIndex: 'total',
      width: 120,
      align: 'right',
      render: (_, record) => formatNumber(record.promptTokens + record.completionTokens),
    },
    { title: '耗时 (ms)', dataIndex: 'latencyMs', width: 110, align: 'right' },
  ];

  const memberColumns: ProColumns<MemberView>[] = [
    { title: 'ID', dataIndex: 'id', width: 80 },
    { title: '用户名', dataIndex: 'username', width: 180, ellipsis: true },
    { title: '显示名', dataIndex: 'displayName', ellipsis: true },
    {
      title: '角色',
      dataIndex: 'role',
      width: 120,
      render: (_, record) => <Tag color={record.role === 'ADMIN' ? 'blue' : 'default'}>{record.role}</Tag>,
    },
    {
      title: '操作',
      valueType: 'option',
      width: 100,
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
    { title: 'Run', dataIndex: 'id', width: 80 },
    { title: '会话', dataIndex: 'sessionId', width: 80 },
    {
      title: '状态',
      dataIndex: 'status',
      width: 130,
      render: (_, record) => (
        <Tag color={record.status === 'COMPLETED' ? 'green' : record.status === 'FAILED' ? 'red' : 'blue'}>{record.status}</Tag>
      ),
    },
    {
      title: 'Prompt tokens',
      dataIndex: 'promptTokens',
      width: 130,
      align: 'right',
      render: (_, record) => (record.promptTokens == null ? '—' : formatNumber(record.promptTokens)),
    },
    {
      title: 'Completion tokens',
      dataIndex: 'completionTokens',
      width: 160,
      align: 'right',
      render: (_, record) => (record.completionTokens == null ? '—' : formatNumber(record.completionTokens)),
    },
    { title: '开始时间', dataIndex: 'startedAt', width: 190, render: (_, record) => formatTime(record.startedAt) },
    {
      title: '错误',
      dataIndex: 'errorMessage',
      ellipsis: true,
      render: (_, record) => (
        <Typography.Text type={record.errorMessage ? 'danger' : undefined} ellipsis={{ tooltip: true }} style={{ maxWidth: 260 }}>
          {record.errorMessage ?? ''}
        </Typography.Text>
      ),
    },
    {
      title: '操作',
      valueType: 'option',
      width: 80,
      render: (_, record) => (
        <Button size="small" type="link" onClick={() => void openRunDetail(record)}>
          详情
        </Button>
      ),
    },
  ];

  const logColumns: ProColumns<AuditLogView>[] = [
    {
      title: '时间',
      dataIndex: 'createdAt',
      width: 165,
      render: (_, record) => <Typography.Text style={{ fontSize: 12 }}>{formatTime(record.createdAt)}</Typography.Text>,
    },
    {
      title: '操作人',
      dataIndex: 'actorUsername',
      width: 130,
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
          <Tag style={{ width: 'fit-content', marginInlineEnd: 0 }}>{record.action}</Tag>
        </Space>
      ),
    },
    {
      title: '目标',
      dataIndex: 'targetType',
      width: 130,
      ellipsis: true,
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
      width: 230,
      render: (_, record) => (
        <Typography.Text
          code
          ellipsis={{ tooltip: `${record.httpMethod ?? ''} ${record.path ?? ''}` }}
          style={{ display: 'inline-block', verticalAlign: 'bottom', maxWidth: 220, fontSize: 12 }}
        >
          {record.httpMethod} {record.path}
        </Typography.Text>
      ),
    },
    {
      title: '结果',
      dataIndex: 'success',
      width: 105,
      render: (_, record) => (
        <Tag color={record.success ? 'green' : 'red'}>
          {record.success ? '成功' : '失败'}
          {record.statusCode ? ` ${record.statusCode}` : ''}
        </Tag>
      ),
    },
    { title: 'IP', dataIndex: 'ip', width: 125, ellipsis: true, render: (_, record) => record.ip ?? '—' },
    {
      title: '错误信息',
      dataIndex: 'errorMessage',
      ellipsis: true,
      render: (_, record) =>
        record.errorMessage ? (
          <Typography.Text type="danger" ellipsis={{ tooltip: record.errorMessage }} style={{ maxWidth: 200 }}>
            {record.errorMessage}
          </Typography.Text>
        ) : (
          '—'
        ),
    },
    {
      title: '详情',
      valueType: 'option',
      width: 68,
      render: (_, record) => (
        <Button size="small" type="link" onClick={() => setAuditDetail(record)}>
          查看
        </Button>
      ),
    },
  ];

  const externalColumns: ProColumns<ExternalAgentView>[] = [
    {
      title: '运行底座',
      dataIndex: 'name',
      width: 230,
      render: (_, record) => (
        <Space size={8}>
          <AgentIcon icon={record.icon} size={30} />
          <div style={{ minWidth: 0 }}>
            <Typography.Text strong>{record.name}</Typography.Text>
            <div>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                {record.runtimeKey}
              </Typography.Text>
            </div>
          </div>
        </Space>
      ),
    },
    {
      title: '运行方式',
      dataIndex: 'protocol',
      width: 170,
      render: (_, record) => (
        <Space size={4} wrap>
          <Tag color="blue">{record.protocol}</Tag>
          <Tag color={record.sandboxMode === 'DOCKER' ? 'purple' : 'default'}>{record.sandboxMode}</Tag>
        </Space>
      ),
    },
    {
      title: '权限档',
      dataIndex: 'permissionMode',
      width: 150,
      render: (_, record) => <Tag>{permissionLabel(record.permissionMode)}</Tag>,
    },
    {
      title: '命令 / 镜像',
      dataIndex: 'command',
      ellipsis: true,
      render: (_, record) => {
        const text = `${record.command.join(' ')}${record.sandboxMode === 'DOCKER' && record.sandboxImage ? ` · ${record.sandboxImage}` : ''}`;
        return (
          <Typography.Text code ellipsis={{ tooltip: text }} style={{ display: 'inline-block', verticalAlign: 'bottom', maxWidth: 300, fontSize: 12 }}>
            {text}
          </Typography.Text>
        );
      },
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      width: 100,
      render: (_, record) => (
        <Badge status={record.enabled ? 'success' : 'default'} text={record.enabled ? '已启用' : '未启用'} />
      ),
    },
    {
      title: '操作',
      valueType: 'option',
      width: 130,
      render: (_, record) => (
        <Space size={4}>
          <Button
            size="small"
            type="link"
            onClick={() => {
              setEditingRuntime(record);
              setExternalModalOpen(true);
            }}
          >
            编辑
          </Button>
          <Popconfirm title="确认删除这个外部 Agent 连接器？" onConfirm={() => void deleteExternalRuntime(record)}>
            <Button size="small" danger type="link">
              删除
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  const skillName = (key: string) =>
    agentSkills.find((skill) => skill.key === key)?.name ?? key;
  const waterfall = runTrace ? computeWaterfall(runTrace.run, runTrace.steps) : null;

  return (
    <Layout className="plugento-admin-shell">
      <Layout.Sider
        width={228}
        theme="light"
        className="plugento-admin-sider"
        breakpoint="lg"
        collapsedWidth={64}
      >
        <div className="plugento-admin-logo">
          <Avatar shape="square" size={30} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
            P
          </Avatar>
          <span>Plugento 管理端</span>
        </div>
        <Menu
          mode="inline"
          selectedKeys={[tab]}
          items={menuItemsWithCapabilities(externalEnabled, gatewayEnabled)}
          onClick={({ key }) => {
            setError('');
            setTab(key as Tab);
          }}
          style={{ borderInlineEnd: 'none', padding: '4px 8px 16px' }}
        />
      </Layout.Sider>
      <Layout style={{ minWidth: 0 }}>
        <Layout.Header className="plugento-admin-header">
          <div className="plugento-admin-header-inner">
            <div className="plugento-admin-heading">
              <Typography.Title level={4} style={{ margin: 0 }}>
                {TAB_TITLES[tab]}
              </Typography.Title>
              <Typography.Text type="secondary" className="plugento-admin-subtitle">
                {TAB_SUBTITLES[tab]}
              </Typography.Text>
            </div>
            <Flex align="center" gap={8} className="plugento-admin-header-actions">
              <div className="plugento-admin-user" title={`${user.displayName} · ${user.role}`}>
                <Avatar size={28} icon={<UserOutlined />} />
                <div className="plugento-admin-user-text">
                  <Typography.Text strong ellipsis>
                    {user.displayName}
                  </Typography.Text>
                  <Typography.Text type="secondary">{user.username} · {user.role}</Typography.Text>
                </div>
              </div>
              <Button icon={<ReloadOutlined />} onClick={reload}>
                刷新
              </Button>
              <Button icon={<LogoutOutlined />} onClick={logout}>
                退出
              </Button>
            </Flex>
          </div>
        </Layout.Header>
        <Layout.Content className="plugento-admin-content">
          <div className="plugento-admin-page">
            {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}

        {tab === 'extensions' && (
          <ListPanel
            title="扩展插件"
            hint="支持 zip 安装、配置密钥、日志查看与版本回滚"
            extra={
              <Upload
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
              </Upload>
            }
          >
            <PagedTable<ExtensionView>
              rowKey="id"
              columns={extensionColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<ExtensionView>('/api/v1/extensions', params)}
              scroll={{ x: 1020 }}
            />
          </ListPanel>
        )}

        {tab === 'slots' && (
          <Flex vertical gap={20}>
            <Alert
              type="info"
              showIcon
              message="将下方可选实现拖拽到卡片中的「当前绑定」区域即可切换槽位实现；绑定即时生效并记录到 capability_bindings。"
            />
            {SLOT_GROUPS.map((group) => (
              <div key={group.title}>
                <SectionHead title={group.title} hint={`${group.slots.length} 个槽位`} />
                <Row gutter={[16, 16]} align="stretch">
                  {slots
                    .filter((slot) => group.slots.includes(slot.slot))
                    .map((slot) => {
                      const current = slot.options.find((option) => option.extensionId === slot.currentExtensionId);
                      const isOver = dragOverSlot === slot.slot;
                      return (
                        <Col key={slot.slot} xs={24} lg={12} xl={8}>
                          <Card
                            size="small"
                            className={`plugento-slot-card${isOver ? ' plugento-slot-card-over' : ''}`}
                            onDragOver={(event) => {
                              if (dragSlot === slot.slot) {
                                event.preventDefault();
                                event.dataTransfer.dropEffect = 'move';
                                setDragOverSlot(slot.slot);
                              }
                            }}
                            onDragLeave={() => {
                              if (dragOverSlot === slot.slot) setDragOverSlot(null);
                            }}
                            onDrop={(event) => {
                              event.preventDefault();
                              setDragOverSlot(null);
                              setDragSlot(null);
                              try {
                                const payload = JSON.parse(event.dataTransfer.getData('text/plain')) as {
                                  slot?: string;
                                  extensionId?: string;
                                };
                                if (
                                  payload.slot === slot.slot &&
                                  payload.extensionId &&
                                  payload.extensionId !== slot.currentExtensionId
                                ) {
                                  void bindSlot(slot, payload.extensionId);
                                } else if (payload.slot && payload.slot !== slot.slot) {
                                  message.warning('请拖到对应的槽位卡片');
                                }
                              } catch {
                                // 忽略无法解析的拖拽数据
                              }
                            }}
                          >
                            <Flex vertical gap={10}>
                              <div>
                                <Flex align="center" gap={8} wrap>
                                  <Typography.Text strong>{slot.label || slot.slot}</Typography.Text>
                                  <Tag>{slot.slot}</Tag>
                                </Flex>
                                <Typography.Paragraph type="secondary" style={{ fontSize: 12, margin: '4px 0 0' }}>
                                  {slot.description}
                                </Typography.Paragraph>
                              </div>
                              <div className="plugento-slot-dropzone">
                                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                  当前绑定
                                </Typography.Text>
                                <Flex align="center" gap={8} wrap>
                                  <Tag color="blue">{current?.name ?? slot.currentExtensionId ?? '未绑定'}</Tag>
                                  {slot.currentExtensionId && (
                                    <Typography.Text code style={{ fontSize: 12 }}>
                                      {slot.currentExtensionId}
                                    </Typography.Text>
                                  )}
                                </Flex>
                              </div>
                              <div>
                                <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                  可选实现（拖拽到卡片切换，也可点击）
                                </Typography.Text>
                                <Flex wrap gap={6} style={{ marginTop: 6 }}>
                                  {slot.options.map((option) => {
                                    const active = option.extensionId === slot.currentExtensionId;
                                    return (
                                      <Tooltip
                                        key={option.extensionId}
                                        title={active ? '当前已绑定' : '拖拽到当前绑定区域或点击切换'}
                                      >
                                        <div
                                          draggable
                                          className={`plugento-slot-option${active ? ' is-active' : ''}`}
                                          onDragStart={(event) => {
                                            event.dataTransfer.effectAllowed = 'move';
                                            event.dataTransfer.setData(
                                              'text/plain',
                                              JSON.stringify({ slot: slot.slot, extensionId: option.extensionId }),
                                            );
                                            setDragSlot(slot.slot);
                                          }}
                                          onDragEnd={() => {
                                            setDragSlot(null);
                                            setDragOverSlot(null);
                                          }}
                                          onClick={() => {
                                            if (!active) void bindSlot(slot, option.extensionId);
                                          }}
                                        >
                                          <DragOutlined />
                                          <span>{option.name}</span>
                                        </div>
                                      </Tooltip>
                                    );
                                  })}
                                </Flex>
                              </div>
                            </Flex>
                          </Card>
                        </Col>
                      );
                    })}
                </Row>
              </div>
            ))}
            {slots.length === 0 && <Empty description="暂无槽位信息" />}
          </Flex>
        )}

        {tab === 'gateway' && gatewayClient && (
          <GatewayClientProvider client={gatewayClient}>
            <GatewayAdminPanel />
          </GatewayClientProvider>
        )}

        {tab === 'models' && (
          <ListPanel
            title="模型列表"
            hint="支持 OpenAI 兼容接口；API Key 只写不回显"
            extra={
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
                <LlmModelPickerField token={token} />
                <ProFormDigit
                  name="contextWindow"
                  label="上下文窗口（tokens）"
                  initialValue={128000}
                  min={1024}
                  max={10000000}
                  fieldProps={{ precision: 0, style: { width: '100%' } }}
                  rules={[{ required: true, message: '请输入上下文窗口' }]}
                  extra="模型单次可接收的最大上下文 tokens，默认 128,000"
                />
                <ProFormText.Password name="apiKey" label="API Key" placeholder="只写不回显" />
                <ProFormSwitch name="isDefault" label="设为默认" />
              </ModalForm>
            }
          >
            <PagedTable<LlmProfileView>
              rowKey="id"
              columns={llmColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<LlmProfileView>('/api/v1/llm-profiles', params)}
              scroll={{ x: 1100 }}
            />
          </ListPanel>
        )}

        {tab === 'agents' && (
          <Flex vertical gap={24}>
            <section>
              <SectionHead
                title={<>工作区 Agent <span className="plugento-count-pill">{agents.length}</span></>}
                hint="会话创建时绑定所选 Agent，运行时合并其技能组合"
                extra={
                  <Button
                    type="primary"
                    icon={<PlusOutlined />}
                    onClick={() => {
                      setEditingAgent(null);
                      setAgentModalOpen(true);
                    }}
                  >
                    新建 Agent
                  </Button>
                }
              />
              {agents.length === 0 ? (
                <Card className="plugento-empty-card">
                  <Empty description="工作区还没有 Agent，可从下方模板市场安装一个" />
                </Card>
              ) : (
                <Row gutter={[16, 16]} align="stretch">
                  {agents.map((agent) => (
                    <Col key={agent.id} xs={24} md={12} xl={8}>
                      <Card
                        size="small"
                        className="plugento-market-card"
                        title={
                          <Space size={10} className="plugento-market-title">
                            <AgentIcon icon={agent.icon} size={36} />
                            <span className="plugento-market-name" title={agent.name}>
                              {agent.name}
                            </span>
                          </Space>
                        }
                        extra={
                          <Space size={4}>
                            {agent.isDefault && <Tag color="blue">默认</Tag>}
                            <Tag>{agent.category}</Tag>
                            {agent.runtimeKind && agent.runtimeKind !== 'NATIVE' && (
                              <Tag color="purple">外部 · {agent.runtimeKind}</Tag>
                            )}
                          </Space>
                        }
                      >
                        <div className="plugento-market-body">
                          <div className="plugento-market-desc">{agent.description || '暂无简介'}</div>
                          <div className="plugento-market-meta">
                            <span className="plugento-market-label">技能组合</span>
                            {agent.skillKeys.length > 0 ? (
                              <Space wrap size={4}>
                                {agent.skillKeys.map((key) => (
                                  <Tag key={key} color="cyan">
                                    {skillName(key)}
                                  </Tag>
                                ))}
                              </Space>
                            ) : (
                              <span className="plugento-muted">未绑定技能</span>
                            )}
                          </div>
                          <div
                            className="plugento-market-prompt"
                            title={agent.runtimeKind && agent.runtimeKind !== 'NATIVE' ? `运行底座：${agent.runtimeKind}` : agent.systemPrompt}
                          >
                            {agent.runtimeKind && agent.runtimeKind !== 'NATIVE'
                              ? `运行底座：${agent.runtimeKind}（Docker 云端沙箱）`
                              : `提示词：${agent.systemPrompt}`}
                          </div>
                          <div className="plugento-market-footer">
                            <Space wrap size={6}>
                              <Button
                                size="small"
                                icon={<EditOutlined />}
                                onClick={() => {
                                  setEditingAgent(agent);
                                  setAgentModalOpen(true);
                                }}
                              >
                                编辑
                              </Button>
                              {!agent.isDefault && (
                                <Button size="small" icon={<StarOutlined />} onClick={() => void setDefaultAgent(agent)}>
                                  设为默认
                                </Button>
                              )}
                            </Space>
                            <Popconfirm title="确认删除这个 Agent？" onConfirm={() => void deleteAgent(agent.id)}>
                              <Button size="small" danger type="link">
                                删除
                              </Button>
                            </Popconfirm>
                          </div>
                        </div>
                      </Card>
                    </Col>
                  ))}
                </Row>
              )}
            </section>

            <section>
              <SectionHead
                title="Agent 模板市场"
                hint={`${agentTemplates.length} 个官方模板，一键安装到工作区`}
              />
              <Row gutter={[16, 16]} align="stretch">
                {agentTemplates.map((template) => {
                  const installed = agents.some((agent) => agent.name === template.name);
                  return (
                    <Col key={template.key} xs={24} md={12} xl={8}>
                      <Card
                        size="small"
                        className="plugento-market-card"
                        title={
                          <Space size={10} className="plugento-market-title">
                            <AgentIcon icon={template.icon} size={36} />
                            <span className="plugento-market-name" title={template.name}>
                              {template.name}
                            </span>
                          </Space>
                        }
                        extra={<Tag>{template.category}</Tag>}
                      >
                        <div className="plugento-market-body">
                          <div className="plugento-market-desc">{template.description}</div>
                          <div className="plugento-market-meta">
                            <span className="plugento-market-label">技能组合</span>
                            {template.skillKeys.length > 0 ? (
                              <Space wrap size={4}>
                                {template.skillKeys.map((key) => (
                                  <Tag key={key} color="cyan">
                                    {skillName(key)}
                                  </Tag>
                                ))}
                              </Space>
                            ) : (
                              <span className="plugento-muted">无需额外技能</span>
                            )}
                          </div>
                          <div className="plugento-market-footer plugento-market-footer-single">
                            <Button
                              type={installed ? 'default' : 'primary'}
                              block
                              disabled={installed}
                              onClick={() => void installAgentTemplate(template)}
                            >
                              {installed ? '已安装到工作区' : '安装到工作区'}
                            </Button>
                          </div>
                        </div>
                      </Card>
                    </Col>
                  );
                })}
              </Row>
            </section>
          </Flex>
        )}

        {tab === 'skills' && (
          <Flex vertical gap={24}>
            <section>
              <SectionHead
                title={<>工作区技能 <span className="plugento-count-pill">{skillPageData?.total ?? 0}</span></>}
                hint="插件技能随扩展加载，自定义技能可编辑或停用"
                extra={
                  <Button
                    type="primary"
                    icon={<PlusOutlined />}
                    onClick={() => {
                      setEditingSkill(null);
                      setSkillModalOpen(true);
                    }}
                  >
                    新增技能
                  </Button>
                }
              />
              {skillPageData && skillPageData.items.length > 0 ? (
                <>
                  <Row gutter={[16, 16]} align="stretch">
                    {skillPageData.items.map((skill) => (
                      <Col key={skill.id == null ? `plugin-${skill.key}` : skill.id} xs={24} md={12} xl={8}>
                        <Card
                          size="small"
                          className="plugento-market-card"
                          title={
                            <span className="plugento-market-name" title={skill.name}>
                              {skill.name}
                            </span>
                          }
                          extra={
                            <Space size={4}>
                              <Tag color={skill.builtin ? 'blue' : 'default'}>{skill.builtin ? '插件' : '自定义'}</Tag>
                              <Badge status={skill.enabled ? 'success' : 'default'} text={skill.enabled ? '启用' : '停用'} />
                            </Space>
                          }
                        >
                          <div className="plugento-market-body">
                            <div className="plugento-market-desc">{skill.description || '暂无说明'}</div>
                            <div className="plugento-market-meta">
                              <span className="plugento-market-label">Key</span>
                              <Typography.Text code className="plugento-code-chip" title={skill.key}>
                                {skill.key}
                              </Typography.Text>
                            </div>
                            <div className="plugento-market-prompt" title={skill.promptMd}>
                              {skill.promptMd}
                            </div>
                            <div className="plugento-market-footer">
                              {skill.id != null ? (
                                <>
                                  <Button
                                    size="small"
                                    icon={<EditOutlined />}
                                    onClick={() => {
                                      setEditingSkill(skill);
                                      setSkillModalOpen(true);
                                    }}
                                  >
                                    编辑
                                  </Button>
                                  <Popconfirm
                                    title="确认删除这个技能？"
                                    onConfirm={() => void deleteSkill(skill.id as number)}
                                  >
                                    <Button size="small" danger type="link">
                                      删除
                                    </Button>
                                  </Popconfirm>
                                </>
                              ) : (
                                <span className="plugento-muted">由插件提供，只读</span>
                              )}
                            </div>
                          </div>
                        </Card>
                      </Col>
                    ))}
                  </Row>
                  {(skillPageData?.total ?? 0) > 0 && (
                    <div className="plugento-card-pagination">
                      <Typography.Text type="secondary">共 {skillPageData?.total ?? 0} 个技能</Typography.Text>
                      <Space size={10} wrap>
                        <Select
                          size="small"
                          value={skillPageSize}
                          style={{ width: 100 }}
                          options={PAGE_SIZE_OPTIONS.map((option) => ({ value: option, label: `${option} 条/页` }))}
                          onChange={(size) => {
                            setSkillPage(1);
                            setSkillPageSize(size);
                          }}
                        />
                        <Pagination
                          size="small"
                          current={skillPage}
                          pageSize={skillPageSize}
                          total={skillPageData?.total ?? 0}
                          showSizeChanger={false}
                          onChange={(page) => setSkillPage(page)}
                        />
                      </Space>
                    </div>
                  )}
                </>
              ) : (
                <Card className="plugento-empty-card">
                  <Empty description="暂无技能" />
                </Card>
              )}
            </section>

            <section>
              <SectionHead
                title="技能模板市场"
                hint={`${skillTemplates.length} 个常用模板，一键安装到工作区`}
              />
              <Row gutter={[16, 16]} align="stretch">
                {skillTemplates.map((template) => (
                  <Col key={template.key} xs={24} md={12} xl={8}>
                    <Card
                      size="small"
                      className="plugento-market-card"
                      title={<span className="plugento-market-name">{template.name}</span>}
                      extra={
                        <Tag color={template.installed ? 'green' : 'default'}>
                          {template.installed ? '已安装' : '可安装'}
                        </Tag>
                      }
                    >
                      <div className="plugento-market-body">
                        <div className="plugento-market-desc">{template.description}</div>
                        <div className="plugento-market-meta">
                          <span className="plugento-market-label">Key</span>
                          <Typography.Text code className="plugento-code-chip" title={template.key}>
                            {template.key}
                          </Typography.Text>
                        </div>
                        <div className="plugento-market-footer plugento-market-footer-single">
                          <Button
                            type={template.installed ? 'default' : 'primary'}
                            block
                            disabled={template.installed}
                            onClick={() => void installSkillTemplate(template)}
                          >
                            {template.installed ? '已安装到工作区' : '安装到工作区'}
                          </Button>
                        </div>
                      </div>
                    </Card>
                  </Col>
                ))}
              </Row>
            </section>
          </Flex>
        )}

        {tab === 'external' && (
          <ListPanel
            title="运行底座"
            hint={`新建 Agent 时可选的运行底座（Docker 云端沙箱）；默认沙箱 ${externalStatus?.defaultSandboxMode ?? 'DOCKER'}，Docker 网络 ${externalStatus?.dockerNetwork ?? 'bridge'}`}
            extra={
              <Button
                type="primary"
                icon={<PlusOutlined />}
                onClick={() => {
                  setEditingRuntime(null);
                  setExternalModalOpen(true);
                }}
              >
                新增底座
              </Button>
            }
          >
            <PagedTable<ExternalAgentView>
              rowKey="id"
              columns={externalColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<ExternalAgentView>('/api/v1/admin/external-agents', params)}
              scroll={{ x: 980 }}
            />
          </ListPanel>
        )}

        {tab === 'members' && (
          <ListPanel
            title="成员列表"
            hint="ADMIN 可访问管理端全部功能，MEMBER 仅使用工作台"
            extra={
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
            }
          >
            <PagedTable<MemberView>
              rowKey="id"
              columns={memberColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<MemberView>('/api/v1/members', params)}
              scroll={{ x: 760 }}
            />
          </ListPanel>
        )}

        {tab === 'runs' && (
          <ListPanel title="运行列表" hint="点击「详情」查看步骤瀑布、事件与关联审计日志">
            <PagedTable<RunAdminView>
              rowKey="id"
              columns={runColumns}
              search={false}
              options={false}
              params={reloadParams}
              request={(params) => fetchPage<RunAdminView>('/api/v1/admin/runs', params)}
              scroll={{ x: 980 }}
            />
          </ListPanel>
        )}

        {tab === 'usage' && (
          <Flex vertical gap={16}>
            <div className="plugento-stat-grid">
              <div className="plugento-stat-card">
                <span className="plugento-stat-icon"><ThunderboltOutlined /></span>
                <div className="plugento-stat-body">
                  <span className="plugento-stat-label">模型调用次数</span>
                  <span className="plugento-stat-value">{formatNumber(usageSummary?.requests)}</span>
                </div>
              </div>
              <div className="plugento-stat-card">
                <span className="plugento-stat-icon"><FileTextOutlined /></span>
                <div className="plugento-stat-body">
                  <span className="plugento-stat-label">Prompt Tokens</span>
                  <span className="plugento-stat-value">{formatNumber(usageSummary?.promptTokens)}</span>
                </div>
              </div>
              <div className="plugento-stat-card">
                <span className="plugento-stat-icon"><BarChartOutlined /></span>
                <div className="plugento-stat-body">
                  <span className="plugento-stat-label">Completion Tokens</span>
                  <span className="plugento-stat-value">{formatNumber(usageSummary?.completionTokens)}</span>
                </div>
              </div>
              <div className="plugento-stat-card">
                <span className="plugento-stat-icon"><ClockCircleOutlined /></span>
                <div className="plugento-stat-body">
                  <span className="plugento-stat-label">平均耗时</span>
                  <span className="plugento-stat-value">
                    {formatNumber(Math.round(usageSummary?.avgLatencyMs ?? 0))}
                    <span className="plugento-stat-unit">ms</span>
                  </span>
                </div>
              </div>
            </div>
            <ListPanel title="用量明细" hint="每次模型调用记录，按时间倒序">
              <PagedTable<UsageRecordView>
                rowKey="id"
                columns={usageColumns}
                search={false}
                options={false}
                params={reloadParams}
                request={(params) => fetchPage<UsageRecordView>('/api/v1/admin/usage', params)}
                scroll={{ x: 980 }}
              />
            </ListPanel>
          </Flex>
        )}

        {tab === 'logs' && (
          <ListPanel
            title="日志列表"
            hint="登录、令牌刷新、退出与全部管理写操作统一记录，敏感字段自动脱敏"
            filters={
              <>
                <Input.Search
                  allowClear
                  placeholder="搜索操作人 / 描述 / 路径 / 目标"
                  style={{ width: 320 }}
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
              </>
            }
          >
            <PagedTable<AuditLogView>
              rowKey="id"
              columns={logColumns}
              search={false}
              options={false}
              params={logParams}
              request={(params) =>
                fetchPage<AuditLogView>('/api/v1/admin/audit-logs', params, ['keyword', 'action', 'success'])
              }
              scroll={{ x: 1240 }}
            />
          </ListPanel>
        )}

        <Modal
          open={configOpen}
          title={`扩展配置：${configExt?.name ?? configExt?.id ?? ''}`}
          okText="保存配置"
          cancelText="取消"
          confirmLoading={configSaving}
          onOk={() => void saveExtensionConfig()}
          onCancel={() => setConfigOpen(false)}
          destroyOnHidden
          width={560}
        >
          {configData && configData.fields.length > 0 ? (
            <Form layout="vertical" style={{ marginTop: 12 }}>
              {configData.fields.map((field) => (
                <Form.Item
                  key={field.key}
                  label={field.label}
                  required={field.required}
                  extra={field.description || (field.secret ? '密钥只写不回显，留空表示保持已配置的值不变' : undefined)}
                >
                  {field.type === 'secret' ? (
                    <Input.Password
                      value={configValues[field.key] ?? ''}
                      placeholder={configData.configuredSecrets.includes(field.key) ? '已配置，留空保持不变' : '请输入'}
                      autoComplete="new-password"
                      onChange={(event) =>
                        setConfigValues((prev) => ({ ...prev, [field.key]: event.target.value }))
                      }
                    />
                  ) : field.type === 'select' ? (
                    <Select
                      value={configValues[field.key] ?? field.defaultValue ?? undefined}
                      options={field.options.map((option) => ({ value: option, label: option }))}
                      onChange={(value) => setConfigValues((prev) => ({ ...prev, [field.key]: String(value) }))}
                    />
                  ) : field.type === 'boolean' ? (
                    <Select
                      value={configValues[field.key] ?? field.defaultValue ?? 'false'}
                      options={[
                        { value: 'true', label: '是' },
                        { value: 'false', label: '否' },
                      ]}
                      onChange={(value) => setConfigValues((prev) => ({ ...prev, [field.key]: String(value) }))}
                    />
                  ) : (
                    <Input
                      type={field.type === 'number' ? 'number' : 'text'}
                      value={configValues[field.key] ?? ''}
                      placeholder={field.defaultValue ?? ''}
                      onChange={(event) =>
                        setConfigValues((prev) => ({ ...prev, [field.key]: event.target.value }))
                      }
                    />
                  )}
                </Form.Item>
              ))}
            </Form>
          ) : (
            <Alert type="info" showIcon message="该扩展未声明配置项" />
          )}
        </Modal>

        <Drawer
          open={logsOpen}
          title={`插件日志：${logsExt?.name ?? logsExt?.id ?? ''}`}
          width={760}
          onClose={() => setLogsOpen(false)}
        >
          {logsData && (
            <Flex vertical gap={12}>
              <Space wrap>
                <Badge status={logsData.enabled ? 'success' : 'default'} text={logsData.enabled ? '已启用' : '已停用'} />
                <Tag>运行状态：{logsData.runtimeState}</Tag>
                <Tag color={logsData.connected ? 'blue' : 'default'}>
                  {logsData.connected ? '会话已连接' : '会话未启动'}
                </Tag>
                {logsData.lastError && <Typography.Text type="danger">{logsData.lastError}</Typography.Text>}
              </Space>
              {logsData.lines.length > 0 ? (
                <pre className="plugento-log-view">{logsData.lines.join('\n')}</pre>
              ) : (
                <Empty description="暂无插件日志（插件启动后的 stderr 会记录在这里）" />
              )}
            </Flex>
          )}
        </Drawer>

        <Modal
          open={versionsOpen}
          title={`版本历史：${versionsExt?.name ?? versionsExt?.id ?? ''}`}
          footer={null}
          width={720}
          onCancel={() => setVersionsOpen(false)}
          destroyOnHidden
        >
          <List
            dataSource={versions}
            locale={{ emptyText: '暂无版本记录（只有通过管理端 zip 安装的插件才有版本历史）' }}
            renderItem={(item) => (
              <List.Item
                actions={[
                  <Button
                    key="rollback"
                    size="small"
                    disabled={item.active}
                    onClick={() => void rollbackVersion(item.version)}
                  >
                    {item.active ? '当前版本' : '回滚到此版本'}
                  </Button>,
                ]}
              >
                <List.Item.Meta
                  title={
                    <Space>
                      <Typography.Text code>{item.version}</Typography.Text>
                      {item.active && <Tag color="green">当前</Tag>}
                    </Space>
                  }
                  description={`安装时间：${formatTime(item.installedAt)} · ${item.packagePath}`}
                />
              </List.Item>
            )}
          />
        </Modal>

        <ModalForm<SkillForm>
          key={editingSkill?.id ?? 'new-skill'}
          title={editingSkill ? '编辑技能' : '新增技能'}
          width={560}
          open={skillModalOpen}
          onOpenChange={setSkillModalOpen}
          initialValues={editingSkill ?? { enabled: true }}
          onFinish={async (values) => {
            try {
              await saveSkill(values);
              message.success(editingSkill ? '技能已更新' : '技能已创建');
              setSkillModalOpen(false);
              setEditingSkill(null);
              return true;
            } catch (e) {
              message.error(e instanceof Error ? e.message : '保存失败');
              return false;
            }
          }}
        >
          <ProFormText name="key" label="Key" rules={[{ required: true, message: '请输入技能 Key' }]} />
          <ProFormText name="name" label="名称" rules={[{ required: true, message: '请输入技能名称' }]} />
          <ProFormText name="description" label="说明" />
          <ProFormTextArea
            name="promptMd"
            label="技能提示词（Markdown）"
            fieldProps={{ rows: 6 }}
            rules={[{ required: true, message: '请输入技能提示词' }]}
          />
          <ProFormSwitch name="enabled" label="启用" />
        </ModalForm>

        <ModalForm<AgentForm>
          key={editingAgent?.id ?? 'new-agent'}
          title={editingAgent ? '编辑 Agent' : '新建 Agent'}
          width={620}
          open={agentModalOpen}
          onOpenChange={(open) => {
            setAgentModalOpen(open);
            if (!open) setEditingAgent(null);
          }}
          initialValues={
            editingAgent
              ? {
                  name: editingAgent.name,
                  description: editingAgent.description,
                  systemPrompt: editingAgent.systemPrompt,
                  icon: editingAgent.icon,
                  category: editingAgent.category,
                  skillKeys: editingAgent.skillKeys,
                  isDefault: editingAgent.isDefault,
                  enabled: editingAgent.enabled,
                  runtimeKind: editingAgent.runtimeKind ?? 'NATIVE',
                }
              : { icon: '🤖', category: '通用', skillKeys: [], enabled: true, isDefault: false, runtimeKind: 'NATIVE' }
          }
          onFinish={async (values) => {
            try {
              await saveAgent(values);
              message.success(editingAgent ? 'Agent 已更新' : 'Agent 已创建');
              setAgentModalOpen(false);
              setEditingAgent(null);
              return true;
            } catch (e) {
              message.error(e instanceof Error ? e.message : '保存失败');
              return false;
            }
          }}
        >
          <Form.Item name="icon" label="图标">
            <AgentIconUpload token={token} />
          </Form.Item>
          <ProFormText name="name" label="名称" rules={[{ required: true, message: '请输入 Agent 名称' }]} />
          <ProFormSelect
            name="runtimeKind"
            label="运行底座"
            options={[
              { value: 'NATIVE', label: '自建（Plugento 内置 Harness）' },
              ...externalRuntimes
                .filter((base) => base.enabled)
                .map((base) => ({ value: base.runtimeKey, label: `${base.name}（Docker 云端）` })),
              ...(editingAgent?.runtimeKind &&
              editingAgent.runtimeKind !== 'NATIVE' &&
              !externalRuntimes.some((base) => base.enabled && base.runtimeKey === editingAgent.runtimeKind)
                ? [{ value: editingAgent.runtimeKind, label: `${editingAgent.runtimeKind}（未启用）` }]
                : []),
            ]}
            rules={[{ required: true, message: '请选择运行底座' }]}
          />
          <ProFormSelect
            name="category"
            label="分类"
            options={AGENT_CATEGORIES.map((category) => ({ value: category, label: category }))}
            rules={[{ required: true, message: '请选择分类' }]}
          />
          <ProFormText name="description" label="简介" />
          <ProFormDependency name={['runtimeKind']}>
            {({ runtimeKind }) =>
              runtimeKind && runtimeKind !== 'NATIVE' ? (
                <Alert
                  type="info"
                  showIcon
                  message="外部运行底座：该 Agent 将在 Docker 云端沙箱中运行对应底座，不使用模型配置、技能组合与系统提示词。"
                  style={{ marginBottom: 16 }}
                />
              ) : (
                <>
                  <ProFormSelect
                    name="skillKeys"
                    label="组合技能"
                    options={agentSkills.map((skill) => ({
                      value: skill.key,
                      label: `${skill.name}（${skill.key}）`,
                    }))}
                    fieldProps={{ mode: 'multiple', optionFilterProp: 'label' }}
                  />
                  <ProFormTextArea
                    name="systemPrompt"
                    label="系统提示词"
                    fieldProps={{ rows: 5 }}
                    rules={[{ required: true, message: '请输入系统提示词' }]}
                  />
                </>
              )
            }
          </ProFormDependency>
          <Flex gap={24}>
            <ProFormSwitch name="isDefault" label="设为默认 Agent" />
            <ProFormSwitch name="enabled" label="启用" />
          </Flex>
        </ModalForm>

        <ModalForm<ExternalAgentForm>
          key={editingRuntime?.id ?? 'new-external-runtime'}
          title={editingRuntime ? '编辑运行底座' : '新增运行底座'}
          width={640}
          open={externalModalOpen}
          onOpenChange={(open) => {
            setExternalModalOpen(open);
            if (!open) setEditingRuntime(null);
          }}
          initialValues={
            editingRuntime
              ? {
                  runtimeKey: editingRuntime.runtimeKey,
                  name: editingRuntime.name,
                  icon: editingRuntime.icon,
                  category: editingRuntime.category,
                  description: editingRuntime.description,
                  command: editingRuntime.command.join(' '),
                  sandboxMode: editingRuntime.sandboxMode,
                  sandboxImage: editingRuntime.sandboxImage ?? '',
                  permissionMode: editingRuntime.permissionMode,
                  env: formatEnvLines(editingRuntime.env),
                  secretEnv: '',
                  enabled: editingRuntime.enabled,
                }
              : {
                  icon: '🤖',
                  category: '编程',
                  sandboxMode: 'DOCKER',
                  permissionMode: 'WORKSPACE_WRITE',
                  enabled: false,
                }
          }
          onFinish={async (values) => {
            try {
              await saveExternalRuntime(values);
              message.success(editingRuntime ? '运行底座已更新' : '运行底座已创建');
              setExternalModalOpen(false);
              setEditingRuntime(null);
              return true;
            } catch (e) {
              message.error(e instanceof Error ? e.message : '保存失败');
              return false;
            }
          }}
        >
          <ProFormText
            name="runtimeKey"
            label="底座 Key"
            disabled={Boolean(editingRuntime)}
            placeholder="例如 claude-code / codex / pi，小写字母、数字与连字符"
            rules={[{ required: true, message: '请输入连接器 Key' }]}
          />
          <ProFormText name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]} />
          <ProFormText name="icon" label="图标（emoji 或图片 URL）" />
          <ProFormText name="category" label="分类" />
          <ProFormText name="description" label="简介" />
          <ProFormTextArea
            name="command"
            label="Docker 容器内启动命令（ACP stdio，空格分隔）"
            fieldProps={{ rows: 2 }}
            placeholder="npx -y @zed-industries/claude-code-acp"
            rules={[{ required: true, message: '请输入启动命令' }]}
          />
          <ProFormSelect
            name="sandboxMode"
            label="沙箱模式"
            options={EXTERNAL_SANDBOX_OPTIONS}
            rules={[{ required: true, message: '请选择沙箱模式' }]}
          />
          <ProFormText
            name="sandboxImage"
            label="Docker 沙箱镜像"
            placeholder="包含对应 Agent CLI 的镜像，例如 node:22-bookworm-slim 或国内镜像地址"
          />
          <ProFormSelect
            name="permissionMode"
            label="权限档（自动答复 ACP 权限请求，沙箱兜底）"
            options={EXTERNAL_PERMISSION_OPTIONS}
            rules={[{ required: true, message: '请选择权限档' }]}
          />
          <ProFormTextArea
            name="env"
            label="环境变量（每行 KEY=VALUE，非密钥）"
            fieldProps={{ rows: 2 }}
            placeholder="例如 LANG=C.UTF-8"
          />
          <ProFormTextArea
            name="secretEnv"
            label="密钥环境变量（每行 KEY=VALUE，只写不回显；留空保持已配置密钥）"
            fieldProps={{ rows: 2 }}
            placeholder={
              editingRuntime && editingRuntime.secretKeys.length > 0
                ? `已配置：${editingRuntime.secretKeys.join('、')}`
                : '例如 ANTHROPIC_API_KEY=...'
            }
          />
          <ProFormSwitch name="enabled" label="启用（启用后可在新建 Agent 时选择该运行底座）" />
        </ModalForm>

        <Drawer
          open={runDetailOpen}
          title={`运行详情：Run #${runDetailId ?? ''}`}
          width={820}
          onClose={() => setRunDetailOpen(false)}
        >
          {runDetailLoading ? (
            <Flex justify="center" style={{ padding: 32 }}>
              <Spin />
            </Flex>
          ) : runTrace ? (
            <Flex vertical gap={16}>
              <Descriptions column={2} size="small" bordered>
                <Descriptions.Item label="状态">
                  <Tag color={runTrace.run.status === 'COMPLETED' ? 'green' : runTrace.run.status === 'FAILED' ? 'red' : 'blue'}>
                    {runTrace.run.status}
                  </Tag>
                </Descriptions.Item>
                <Descriptions.Item label="会话">#{runTrace.run.sessionId}</Descriptions.Item>
                <Descriptions.Item label="Prompt tokens">{runTrace.run.promptTokens ?? '—'}</Descriptions.Item>
                <Descriptions.Item label="Completion tokens">{runTrace.run.completionTokens ?? '—'}</Descriptions.Item>
                <Descriptions.Item label="开始时间">{formatTime(runTrace.run.startedAt)}</Descriptions.Item>
                <Descriptions.Item label="结束时间">{formatTime(runTrace.run.finishedAt)}</Descriptions.Item>
                <Descriptions.Item label="Trace ID" span={2}>
                  <Typography.Text code style={{ fontSize: 12 }}>
                    {runTrace.traceId}
                  </Typography.Text>
                </Descriptions.Item>
                {runTrace.run.errorMessage && (
                  <Descriptions.Item label="错误" span={2}>
                    <Typography.Text type="danger">{runTrace.run.errorMessage}</Typography.Text>
                  </Descriptions.Item>
                )}
              </Descriptions>
              <Tabs
                items={[
                  {
                    key: 'steps',
                    label: `步骤 (${runTrace.steps.length})`,
                    children:
                      runTrace.steps.length === 0 ? (
                        <Empty description="暂无步骤明细（可能被采样或为历史数据）" />
                      ) : (
                        <Flex vertical gap={16}>
                          <div className="plugento-waterfall">
                            {runTrace.steps.map((step) => {
                              const startMs = step.startedAt ? new Date(step.startedAt).getTime() : NaN;
                              const offset = waterfall && Number.isFinite(startMs)
                                ? Math.max(0, Math.min(waterfall.total, startMs - waterfall.start))
                                : 0;
                              const leftPct = waterfall ? Math.min(98, (offset / waterfall.total) * 100) : 0;
                              const durationMs = diffMs(step.startedAt, step.finishedAt);
                              const rawWidth = waterfall ? (durationMs / waterfall.total) * 100 : 2;
                              const widthPct = Math.max(2, Math.min(rawWidth, 100 - leftPct));
                              const color = step.status === 'SUCCESS' ? '#2563eb' : step.status === 'FAILED' ? '#dc2626' : '#d97706';
                              return (
                                <div key={step.id} className="plugento-waterfall-row">
                                  <div className="plugento-waterfall-label">
                                    #{step.seq} {step.type}
                                    {step.toolName ? ` · ${step.toolName}` : ''}
                                  </div>
                                  <div className="plugento-waterfall-track">
                                    <div
                                      className="plugento-waterfall-bar"
                                      style={{ left: `${leftPct}%`, width: `${widthPct}%`, background: color }}
                                    />
                                  </div>
                                  <div className="plugento-waterfall-ms">{durationMs} ms</div>
                                </div>
                              );
                            })}
                          </div>
                          <Timeline
                            items={runTrace.steps.map((step) => ({
                              color: step.status === 'SUCCESS' ? 'green' : step.status === 'FAILED' ? 'red' : 'blue',
                              children: (
                                <Flex vertical gap={4}>
                                  <Space wrap>
                                    <Typography.Text strong>
                                      #{step.seq} {step.type}
                                    </Typography.Text>
                                    {step.toolName && <Typography.Text code>{step.toolName}</Typography.Text>}
                                    <Tag color={step.status === 'SUCCESS' ? 'green' : step.status === 'FAILED' ? 'red' : 'default'}>
                                      {step.status}
                                    </Tag>
                                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                      {formatTime(step.startedAt)} → {formatTime(step.finishedAt)}
                                    </Typography.Text>
                                  </Space>
                                  {step.errorMessage && <Typography.Text type="danger">{step.errorMessage}</Typography.Text>}
                                  {step.requestJson && (
                                    <pre className="plugento-log-view" style={{ maxHeight: 160 }}>{prettyJson(step.requestJson)}</pre>
                                  )}
                                  {step.responseJson && (
                                    <pre className="plugento-log-view" style={{ maxHeight: 160 }}>{prettyJson(step.responseJson)}</pre>
                                  )}
                                </Flex>
                              ),
                            }))}
                          />
                        </Flex>
                      ),
                  },
                  {
                    key: 'events',
                    label: `事件 (${runTrace.events.length})`,
                    children:
                      runTrace.events.length === 0 ? (
                        <Empty description="暂无追踪事件" />
                      ) : (
                        <Timeline
                          items={runTrace.events.map((event) => ({
                            color: event.status === 'FAILED' ? 'red' : event.status === 'COMPLETED' ? 'green' : 'blue',
                            children: (
                              <Flex vertical gap={4}>
                                <Space wrap>
                                  <Tag color="blue">{event.type}</Tag>
                                  {event.status && <Tag>{event.status}</Tag>}
                                  {event.name && <Typography.Text strong>{event.name}</Typography.Text>}
                                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                    {formatTime(event.createdAt)}
                                  </Typography.Text>
                                </Space>
                                {event.payloadJson && (
                                  <pre className="plugento-log-view" style={{ maxHeight: 140 }}>
                                    {prettyJson(event.payloadJson)}
                                  </pre>
                                )}
                              </Flex>
                            ),
                          }))}
                        />
                      ),
                  },
                  {
                    key: 'audit',
                    label: `审计日志 (${runTrace.auditLogs.length})`,
                    children:
                      runTrace.auditLogs.length === 0 ? (
                        <Empty description="暂无关联操作日志" />
                      ) : (
                        <List
                          dataSource={runTrace.auditLogs}
                          renderItem={(log) => (
                            <List.Item
                              actions={[
                                <Button
                                  key="audit-detail"
                                  size="small"
                                  type="link"
                                  onClick={() => {
                                    setRunDetailOpen(false);
                                    setAuditDetail(log);
                                  }}
                                >
                                  操作详情
                                </Button>,
                              ]}
                            >
                              <List.Item.Meta
                                title={
                                  <Space wrap>
                                    <Tag color={log.success ? 'green' : 'red'}>{log.success ? '成功' : '失败'}</Tag>
                                    <Typography.Text>{log.description}</Typography.Text>
                                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                      {formatTime(log.createdAt)}
                                    </Typography.Text>
                                  </Space>
                                }
                                description={
                                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                                    {log.action} · {log.httpMethod} {log.path} · {log.actorDisplayName || log.actorUsername || '—'}
                                  </Typography.Text>
                                }
                              />
                            </List.Item>
                          )}
                        />
                      ),
                  },
                ]}
              />
            </Flex>
          ) : (
            <Empty description="暂无运行追踪数据" />
          )}
        </Drawer>

        <Drawer
          open={auditDetail != null}
          title={`操作详情：${auditDetail?.description ?? ''}`}
          width={720}
          onClose={() => setAuditDetail(null)}
        >
          {auditDetail && (
            <Flex vertical gap={16}>
              <Descriptions column={2} size="small" bordered>
                <Descriptions.Item label="操作人">
                  {auditDetail.actorDisplayName || auditDetail.actorUsername || '—'}
                </Descriptions.Item>
                <Descriptions.Item label="角色">{auditDetail.actorRole ?? '—'}</Descriptions.Item>
                <Descriptions.Item label="动作">
                  <Space direction="vertical" size={2}>
                    <Typography.Text>{auditDetail.description}</Typography.Text>
                    <Tag style={{ width: 'fit-content' }}>{auditDetail.action}</Tag>
                  </Space>
                </Descriptions.Item>
                <Descriptions.Item label="结果">
                  <Tag color={auditDetail.success ? 'green' : 'red'}>
                    {auditDetail.success ? '成功' : '失败'}
                    {auditDetail.statusCode ? ` ${auditDetail.statusCode}` : ''}
                  </Tag>
                </Descriptions.Item>
                <Descriptions.Item label="目标">
                  {auditDetail.targetType ? `${auditDetail.targetType}${auditDetail.targetId ? ` #${auditDetail.targetId}` : ''}` : '—'}
                </Descriptions.Item>
                <Descriptions.Item label="请求">
                  {auditDetail.httpMethod} {auditDetail.path}
                </Descriptions.Item>
                <Descriptions.Item label="IP">{auditDetail.ip ?? '—'}</Descriptions.Item>
                <Descriptions.Item label="时间">{formatTime(auditDetail.createdAt)}</Descriptions.Item>
                {auditDetail.errorMessage && (
                  <Descriptions.Item label="错误" span={2}>
                    <Typography.Text type="danger">{auditDetail.errorMessage}</Typography.Text>
                  </Descriptions.Item>
                )}
                {auditDetail.userAgent && (
                  <Descriptions.Item label="User-Agent" span={2}>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {auditDetail.userAgent}
                    </Typography.Text>
                  </Descriptions.Item>
                )}
              </Descriptions>
              <div>
                <Typography.Title level={5}>请求参数（已脱敏）</Typography.Title>
                {auditDetail.requestJson ? (
                  <pre className="plugento-log-view">{prettyJson(auditDetail.requestJson)}</pre>
                ) : (
                  <Typography.Text type="secondary">无请求参数</Typography.Text>
                )}
              </div>
              <div>
                <Typography.Title level={5}>变更前后差异</Typography.Title>
                {auditDetail.changesJson ? (
                  <pre className="plugento-log-view">{prettyJson(auditDetail.changesJson)}</pre>
                ) : (
                  <Typography.Text type="secondary">该操作未记录字段级变更</Typography.Text>
                )}
              </div>
              {auditDetail.targetType === 'run' && auditDetail.targetId && /^\d+$/.test(auditDetail.targetId) && (
                <Flex justify="flex-end">
                  <Button
                    type="primary"
                    onClick={() => {
                      const runId = Number(auditDetail.targetId);
                      setAuditDetail(null);
                      void openRunDetailById(runId);
                    }}
                  >
                    查看运行追踪
                  </Button>
                </Flex>
              )}
            </Flex>
          )}
        </Drawer>
          </div>
        </Layout.Content>
      </Layout>
    </Layout>
  );
}
