import { useMemo, useState } from 'react';
import {
  Alert,
  ApiOutlined,
  Avatar,
  Button,
  Card,
  DeploymentUnitOutlined,
  Flex,
  Form,
  HistoryOutlined,
  Input,
  KeyOutlined,
  Layout,
  LogoutOutlined,
  ThunderboltOutlined,
  Typography,
} from '@plugento/ui';
import {
  ClientKeysPage,
  FlowPage,
  GatewayClient,
  GatewayClientProvider,
  ModelsPage,
  ProvidersPage,
  RequestsPage,
} from '@plugento/gateway-admin';

const TOKEN_KEY = 'plugento_gateway_admin_token';

function readToken(): string {
  return window.localStorage.getItem(TOKEN_KEY) ?? '';
}

function writeToken(token: string) {
  if (token) {
    window.localStorage.setItem(TOKEN_KEY, token);
  } else {
    window.localStorage.removeItem(TOKEN_KEY);
  }
}

type Tab = 'flow' | 'providers' | 'models' | 'client-keys' | 'requests';

const NAV_ITEMS: { key: Tab; label: string; icon: React.ReactNode }[] = [
  { key: 'flow', label: '流转图', icon: <DeploymentUnitOutlined /> },
  { key: 'providers', label: 'Provider 与 Key', icon: <ApiOutlined /> },
  { key: 'models', label: '模型路由', icon: <ThunderboltOutlined /> },
  { key: 'client-keys', label: '客户端 Key', icon: <KeyOutlined /> },
  { key: 'requests', label: '请求日志', icon: <HistoryOutlined /> },
];

const TAB_META: Record<Tab, { title: string; subtitle: string }> = {
  flow: { title: '流转图', subtitle: '实时查看请求如何被路由到 Provider 与上游模型' },
  providers: { title: 'Provider 与 Key', subtitle: '配置上游模型服务与多 Key 池' },
  models: { title: '模型路由', subtitle: '对外模型别名、上下文窗口与上游路由优先级' },
  'client-keys': { title: '客户端 Key', subtitle: '管理可访问网关的虚拟 Key 与模型权限' },
  requests: { title: '请求日志', subtitle: '查询历史请求、路由轨迹与 Token 用量' },
};

export default function App() {
  const [token, setToken] = useState(() => readToken());
  const [tab, setTab] = useState<Tab>('flow');
  const [loginError, setLoginError] = useState('');
  const [loggingIn, setLoggingIn] = useState(false);

  const client = useMemo(
    () =>
      new GatewayClient({
        baseUrl: '/admin/api',
        getToken: () => token,
        onUnauthorized: () => {
          writeToken('');
          setToken('');
          setLoginError('管理端 Token 无效或已失效，请重新输入');
        },
      }),
    [token],
  );

  async function handleLogin(values: { token: string }) {
    setLoginError('');
    setLoggingIn(true);
    const candidate = values.token.trim();
    try {
      const res = await fetch('/admin/api/overview', {
        headers: candidate ? { Authorization: `Bearer ${candidate}` } : {},
      });
      if (!res.ok) {
        let message = `登录失败（HTTP ${res.status}）`;
        try {
          const parsed = await res.json();
          message = parsed?.error?.message ?? parsed?.error ?? message;
        } catch {
          // 保留默认错误
        }
        throw new Error(message);
      }
      writeToken(candidate);
      setToken(candidate);
    } catch (e) {
      setLoginError(e instanceof Error ? e.message : '登录失败');
    } finally {
      setLoggingIn(false);
    }
  }

  function logout() {
    writeToken('');
    setToken('');
    setLoginError('');
  }

  if (!token) {
    return (
      <div className="gw-login-page">
        <Card className="gw-login-card" styles={{ body: { padding: 32 } }}>
          <Flex vertical gap={20}>
            <Flex align="center" gap={12}>
              <Avatar shape="square" size={40} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
                G
              </Avatar>
              <div>
                <Typography.Title level={4} style={{ margin: 0 }}>
                  Plugento Gateway
                </Typography.Title>
                <Typography.Text type="secondary">模型路由网关 · 管理端</Typography.Text>
              </div>
            </Flex>
            <Form<{ token: string }>
              layout="vertical"
              onFinish={(values) => void handleLogin(values)}
              requiredMark={false}
            >
              <Form.Item
                name="token"
                label="管理端 Token"
                rules={[{ required: true, message: '请输入管理端 Token' }]}
                extra="对应服务端环境变量 PLUGENTO_GATEWAY_ADMIN_TOKEN；未配置时随意输入即可"
              >
                <Input.Password placeholder="请输入管理 Token" autoComplete="off" />
              </Form.Item>
              {loginError && (
                <Form.Item>
                  <Alert type="error" showIcon message={loginError} />
                </Form.Item>
              )}
              <Button type="primary" htmlType="submit" block size="large" loading={loggingIn}>
                进入网关管理
              </Button>
            </Form>
          </Flex>
        </Card>
      </div>
    );
  }

  const meta = TAB_META[tab];
  return (
    <GatewayClientProvider client={client}>
      <Layout className="gw-shell">
        <Layout.Sider className="gw-sider" width={224} theme="light">
          <div className="gw-logo">
            <Avatar shape="square" size={30} style={{ background: 'linear-gradient(135deg, #3b82f6, #1d4ed8)' }}>
              G
            </Avatar>
            <span>Plugento Gateway</span>
          </div>
          <div className="gw-nav">
            {NAV_ITEMS.map((item) => (
              <button
                key={item.key}
                type="button"
                className={`gw-nav-item${tab === item.key ? ' is-active' : ''}`}
                onClick={() => setTab(item.key)}
              >
                {item.icon}
                <span>{item.label}</span>
              </button>
            ))}
          </div>
          <div className="gw-sider-foot">
            <Typography.Text type="secondary" style={{ fontSize: 11 }}>
              Go 数据面 · OpenAI 兼容
            </Typography.Text>
          </div>
        </Layout.Sider>
        <Layout className="gw-body">
          <Layout.Header className="gw-header">
            <div>
              <Typography.Text strong style={{ fontSize: 16 }}>
                {meta.title}
              </Typography.Text>
              <div className="gw-header-sub">{meta.subtitle}</div>
            </div>
            <Button type="text" icon={<LogoutOutlined />} onClick={logout}>
              退出
            </Button>
          </Layout.Header>
          <Layout.Content className="gw-content">
            {tab === 'flow' && <FlowPage />}
            {tab === 'providers' && <ProvidersPage />}
            {tab === 'models' && <ModelsPage />}
            {tab === 'client-keys' && <ClientKeysPage />}
            {tab === 'requests' && <RequestsPage />}
          </Layout.Content>
        </Layout>
      </Layout>
    </GatewayClientProvider>
  );
}
