import { useCallback, useEffect, useState } from 'react';
import {
  App as AntApp,
  Button,
  Flex,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Select,
  Space,
  Switch,
  Table,
  Tag,
  Tooltip,
  Typography,
  type TableProps,
} from '@plugento/ui';
import type { ClientKey, Model, Provider, ProviderKey } from './api';
import { formatNumber, formatTime, useGatewayClient } from './api';

// ---------------- Providers & Keys ----------------

export function ProvidersPage() {
  const { message } = AntApp.useApp();
  const client = useGatewayClient();
  const [providers, setProviders] = useState<Provider[]>([]);
  const [loading, setLoading] = useState(false);
  const [providerModalOpen, setProviderModalOpen] = useState(false);
  const [editingProvider, setEditingProvider] = useState<Provider | null>(null);
  const [keyModalOpen, setKeyModalOpen] = useState(false);
  const [keyProviderId, setKeyProviderId] = useState<number | null>(null);
  const [editingKey, setEditingKey] = useState<ProviderKey | null>(null);
  const [providerForm] = Form.useForm();
  const [keyForm] = Form.useForm();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      setProviders(await client.request<Provider[]>('/providers'));
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载 Provider 失败');
    } finally {
      setLoading(false);
    }
  }, [client, message]);

  useEffect(() => {
    void load();
  }, [load]);

  function openProviderModal(provider?: Provider) {
    setEditingProvider(provider ?? null);
    if (provider) {
      providerForm.setFieldsValue({
        name: provider.name,
        baseUrl: provider.baseUrl,
        timeoutSeconds: provider.timeoutSeconds,
        enabled: provider.enabled,
      });
    } else {
      providerForm.resetFields();
      providerForm.setFieldsValue({ timeoutSeconds: 120, enabled: true });
    }
    setProviderModalOpen(true);
  }

  async function saveProvider() {
    try {
      const values = await providerForm.validateFields();
      if (editingProvider) {
        await client.post(`/providers/${editingProvider.id}`, values, 'PATCH');
        message.success('Provider 已更新');
      } else {
        await client.post('/providers', values);
        message.success('Provider 已新增');
      }
      setProviderModalOpen(false);
      await load();
    } catch (e) {
      if (e instanceof Error && e.message) message.error(e.message);
    }
  }

  async function deleteProvider(id: number) {
    try {
      await client.request(`/providers/${id}`, { method: 'DELETE' });
      message.success('Provider 已删除');
      await load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  function openKeyModal(providerId: number, key?: ProviderKey) {
    setKeyProviderId(providerId);
    setEditingKey(key ?? null);
    keyForm.resetFields();
    if (key) {
      keyForm.setFieldsValue({ name: key.name, weight: key.weight, enabled: key.enabled, apiKey: '' });
    } else {
      keyForm.setFieldsValue({ weight: 1, enabled: true, apiKey: '' });
    }
    setKeyModalOpen(true);
  }

  async function saveKey() {
    if (keyProviderId == null) return;
    try {
      const values = await keyForm.validateFields();
      if (editingKey) {
        await client.post(`/keys/${editingKey.id}`, values, 'PATCH');
        message.success('Key 已更新');
      } else {
        await client.post(`/providers/${keyProviderId}/keys`, values);
        message.success('Key 已新增');
      }
      setKeyModalOpen(false);
      await load();
    } catch (e) {
      if (e instanceof Error && e.message) message.error(e.message);
    }
  }

  async function deleteKey(id: number) {
    try {
      await client.request(`/keys/${id}`, { method: 'DELETE' });
      message.success('Key 已删除');
      await load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  const keyColumns: TableProps<ProviderKey>['columns'] = [
    { title: '名称', dataIndex: 'name', width: 140, ellipsis: true },
    {
      title: 'Key（脱敏）',
      dataIndex: 'keyPrefix',
      width: 150,
      render: (_, record) => <Typography.Text code>{record.keyPrefix || '—'}</Typography.Text>,
    },
    { title: '权重', dataIndex: 'weight', width: 70, align: 'right' },
    {
      title: '状态',
      key: 'status',
      width: 150,
      render: (_, record) => {
        const cooling = record.cooldownUntil && new Date(record.cooldownUntil).getTime() > Date.now();
        if (cooling) {
          return (
            <Tooltip title={record.lastError || '上游异常冷却中'}>
              <Tag color="orange">冷却至 {formatTime(record.cooldownUntil)}</Tag>
            </Tooltip>
          );
        }
        return record.enabled ? <Tag color="green">启用</Tag> : <Tag>停用</Tag>;
      },
    },
    {
      title: '操作',
      key: 'action',
      width: 130,
      render: (_, record) => (
        <Space size={0}>
          <Button type="link" size="small" onClick={() => openKeyModal(record.providerId, record)}>
            编辑
          </Button>
          <Popconfirm title="确认删除这个 Key？" onConfirm={() => void deleteKey(record.id)}>
            <Button type="link" size="small" danger>
              删除
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <div className="gw-page-stack">
      <div className="gw-panel-head gw-panel-inline-head">
        <div>
          <Typography.Title level={5} style={{ margin: 0 }}>
            Provider 与 Key
          </Typography.Title>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            配置上游模型服务地址与多 Key 池；上游 Key 加密存储，只展示脱敏前缀
          </Typography.Text>
        </div>
        <Button type="primary" onClick={() => openProviderModal()}>
          新增 Provider
        </Button>
      </div>

      {providers.length === 0 && !loading && (
        <div className="gw-panel gw-empty-feed">
          还没有 Provider。点击右上角「新增 Provider」，填写 Base URL（如 <code>https://网关域名/v1</code>）并添加至少一个 Key。
        </div>
      )}

      {providers.map((provider) => (
        <div className="gw-panel" key={provider.id}>
          <div className="gw-provider-head">
            <div style={{ minWidth: 0 }}>
              <Flex align="center" gap={8} wrap="wrap">
                <Typography.Text strong style={{ fontSize: 15 }}>
                  {provider.name}
                </Typography.Text>
                <Tag color="blue">{provider.kind || 'openai'}</Tag>
                {provider.enabled ? <Tag color="green">启用</Tag> : <Tag>停用</Tag>}
                <Tag>超时 {provider.timeoutSeconds}s</Tag>
              </Flex>
              <Typography.Text code style={{ fontSize: 12, marginTop: 6, display: 'inline-block' }}>
                {provider.baseUrl}
              </Typography.Text>
            </div>
            <Space>
              <Button type="primary" ghost size="small" onClick={() => openKeyModal(provider.id)}>
                新增 Key
              </Button>
              <Button size="small" onClick={() => openProviderModal(provider)}>
                编辑
              </Button>
              <Popconfirm title="删除 Provider 会同时删除其 Key 和相关路由，确认？" onConfirm={() => void deleteProvider(provider.id)}>
                <Button size="small" danger>
                  删除
                </Button>
              </Popconfirm>
            </Space>
          </div>
          <Table<ProviderKey>
            rowKey="id"
            size="small"
            columns={keyColumns}
            dataSource={provider.keys}
            pagination={false}
            locale={{ emptyText: '还没有 Key，点击「新增 Key」添加' }}
          />
        </div>
      ))}

      <Modal
        title={editingProvider ? '编辑 Provider' : '新增 Provider'}
        open={providerModalOpen}
        onOk={() => void saveProvider()}
        onCancel={() => setProviderModalOpen(false)}
        destroyOnHidden
        width={520}
      >
        <Form form={providerForm} layout="vertical">
          <Form.Item name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]}>
            <Input placeholder="例如：蚂蚁数科 MaaS" />
          </Form.Item>
          <Form.Item
            name="baseUrl"
            label="Base URL"
            rules={[
              { required: true, message: '请输入 Base URL' },
              { pattern: /^https?:\/\//, message: '需以 http:// 或 https:// 开头' },
            ]}
            extra="OpenAI 兼容地址，需带 /v1，例如 https://api.example.com/v1；网关会自动追加 /chat/completions 或 /responses"
          >
            <Input placeholder="https://api.example.com/v1" />
          </Form.Item>
          <Form.Item name="kind" label="类型" initialValue="openai">
            <Select
              options={[
                { value: 'openai', label: 'OpenAI 兼容' },
                { value: 'anthropic', label: 'Anthropic 兼容（预留）' },
              ]}
            />
          </Form.Item>
          <Form.Item name="timeoutSeconds" label="超时时间（秒）" rules={[{ required: true, message: '请输入超时时间' }]}>
            <InputNumber min={1} max={3600} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="enabled" label="启用" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={editingKey ? '编辑 Key' : '新增 Key'}
        open={keyModalOpen}
        onOk={() => void saveKey()}
        onCancel={() => setKeyModalOpen(false)}
        destroyOnHidden
        width={520}
      >
        <Form form={keyForm} layout="vertical">
          <Form.Item name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]}>
            <Input placeholder="例如：Key-A" />
          </Form.Item>
          <Form.Item
            name="apiKey"
            label="API Key"
            rules={editingKey ? [] : [{ required: true, message: '请输入 API Key' }]}
            extra={editingKey ? '留空表示保持原 Key 不变；填写则替换并清除冷却状态' : '加密存储，保存后只显示脱敏前缀'}
          >
            <Input.Password placeholder={editingKey ? '留空保持不变' : 'sk-...'} autoComplete="new-password" />
          </Form.Item>
          <Form.Item name="weight" label="权重（多 Key 轮询）" initialValue={1}>
            <InputNumber min={1} max={1000} style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="enabled" label="启用" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}

// ---------------- Models & Routes ----------------

type ModelForm = {
  alias: string;
  contextWindow: number;
  enabled: boolean;
  routes: { providerId: number; upstreamModel: string; priority: number; weight: number; enabled: boolean }[];
};

export function ModelsPage() {
  const { message } = AntApp.useApp();
  const client = useGatewayClient();
  const [models, setModels] = useState<Model[]>([]);
  const [providers, setProviders] = useState<Provider[]>([]);
  const [loading, setLoading] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Model | null>(null);
  const [form] = Form.useForm<ModelForm>();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [ms, ps] = await Promise.all([
        client.request<Model[]>('/models'),
        client.request<Provider[]>('/providers'),
      ]);
      setModels(ms);
      setProviders(ps);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载模型路由失败');
    } finally {
      setLoading(false);
    }
  }, [client, message]);

  useEffect(() => {
    void load();
  }, [load]);

  function openModal(model?: Model) {
    setEditing(model ?? null);
    form.resetFields();
    if (model) {
      form.setFieldsValue({
        alias: model.alias,
        contextWindow: model.contextWindow,
        enabled: model.enabled,
        routes: model.routes.map((r) => ({
          providerId: r.providerId,
          upstreamModel: r.upstreamModel,
          priority: r.priority,
          weight: r.weight,
          enabled: r.enabled,
        })),
      });
    } else {
      form.setFieldsValue({
        contextWindow: 128000,
        enabled: true,
        routes: [
          {
            providerId: providers[0]?.id,
            upstreamModel: '',
            priority: 1,
            weight: 1,
            enabled: true,
          },
        ],
      });
    }
    setModalOpen(true);
  }

  async function saveModel() {
    try {
      const values = await form.validateFields();
      if (editing) {
        await client.post(`/models/${editing.id}`, values, 'PATCH');
        message.success('模型路由已更新');
      } else {
        await client.post('/models', values);
        message.success('模型路由已新增');
      }
      setModalOpen(false);
      await load();
    } catch (e) {
      if (e instanceof Error && e.message) message.error(e.message);
    }
  }

  async function deleteModel(id: number) {
    try {
      await client.request(`/models/${id}`, { method: 'DELETE' });
      message.success('模型路由已删除');
      await load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  const columns: TableProps<Model>['columns'] = [
    {
      title: '模型别名',
      dataIndex: 'alias',
      width: 190,
      render: (_, record) => <Tag color="blue">{record.alias}</Tag>,
    },
    {
      title: '上下文窗口',
      dataIndex: 'contextWindow',
      width: 140,
      render: (_, record) => `${formatNumber(record.contextWindow)} tokens`,
    },
    {
      title: '路由（按优先级尝试）',
      dataIndex: 'routes',
      render: (_, record) =>
        record.routes.length === 0 ? (
          <Typography.Text type="secondary">未配置路由</Typography.Text>
        ) : (
          <Flex gap={6} wrap="wrap">
            {record.routes.map((route) => (
              <Tag key={route.id} color={route.enabled ? 'geekblue' : 'default'}>
                P{route.priority} · {route.providerName || `#${route.providerId}`} → {route.upstreamModel}
              </Tag>
            ))}
          </Flex>
        ),
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      width: 80,
      render: (_, record) => (record.enabled ? <Tag color="green">启用</Tag> : <Tag>停用</Tag>),
    },
    {
      title: '操作',
      key: 'action',
      width: 130,
      render: (_, record) => (
        <Space size={0}>
          <Button type="link" size="small" onClick={() => openModal(record)}>
            编辑
          </Button>
          <Popconfirm title="确认删除这个模型路由？" onConfirm={() => void deleteModel(record.id)}>
            <Button type="link" size="small" danger>
              删除
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <div className="gw-page-stack">
      <div className="gw-panel-head gw-panel-inline-head">
        <div>
          <Typography.Title level={5} style={{ margin: 0 }}>
            模型路由
          </Typography.Title>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            对外暴露模型别名，按优先级从高到低（数字越小越先）路由到 Provider 的上游模型
          </Typography.Text>
        </div>
        <Button type="primary" onClick={() => openModal()}>
          新增模型路由
        </Button>
      </div>

      <div className="gw-panel">
        <Table<Model>
          rowKey="id"
          loading={loading}
          columns={columns}
          dataSource={models}
          pagination={false}
          locale={{ emptyText: '还没有模型路由，点击右上角新增' }}
        />
      </div>

      <Modal
        title={editing ? '编辑模型路由' : '新增模型路由'}
        open={modalOpen}
        onOk={() => void saveModel()}
        onCancel={() => setModalOpen(false)}
        destroyOnHidden
        width={780}
      >
        <Form form={form} layout="vertical">
          <Flex gap={12}>
            <Form.Item name="alias" label="模型别名（客户端请求的 model）" rules={[{ required: true, message: '请输入别名' }]} style={{ flex: 1 }}>
              <Input placeholder="例如：deepseek-v4.1-flash" />
            </Form.Item>
            <Form.Item name="contextWindow" label="上下文窗口" rules={[{ required: true, message: '请输入上下文窗口' }]} style={{ width: 170 }}>
              <InputNumber min={1024} max={10000000} precision={0} style={{ width: '100%' }} />
            </Form.Item>
            <Form.Item name="enabled" label="启用" valuePropName="checked">
              <Switch />
            </Form.Item>
          </Flex>
          <Typography.Text strong style={{ fontSize: 13 }}>
            路由列表
          </Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12, marginLeft: 8 }}>
            失败（429/5xx/超时/鉴权失败等）时自动尝试下一条或下一个 Key
          </Typography.Text>
          <Form.List name="routes">
            {(fields, { add, remove }) => (
              <div className="gw-route-list">
                {fields.map((field) => (
                  <div className="gw-route-row" key={field.key}>
                    <Form.Item
                      name={[field.name, 'providerId']}
                      rules={[{ required: true, message: '选择 Provider' }]}
                      style={{ flex: '1.1 1 0' }}
                    >
                      <Select
                        placeholder="Provider"
                        options={providers.map((p) => ({ value: p.id, label: p.name }))}
                      />
                    </Form.Item>
                    <Form.Item
                      name={[field.name, 'upstreamModel']}
                      rules={[{ required: true, message: '上游模型' }]}
                      style={{ flex: '1.4 1 0' }}
                    >
                      <Input placeholder="上游模型名" />
                    </Form.Item>
                    <Form.Item name={[field.name, 'priority']} style={{ width: 84 }}>
                      <InputNumber min={1} max={9999} placeholder="优先级" style={{ width: '100%' }} />
                    </Form.Item>
                    <Form.Item name={[field.name, 'weight']} style={{ width: 78 }}>
                      <InputNumber min={1} max={1000} placeholder="权重" style={{ width: '100%' }} />
                    </Form.Item>
                    <Form.Item name={[field.name, 'enabled']} valuePropName="checked" style={{ marginBottom: 0 }}>
                      <Switch size="small" />
                    </Form.Item>
                    <Button type="text" danger size="small" onClick={() => remove(field.name)}>
                      移除
                    </Button>
                  </div>
                ))}
                <Button
                  type="dashed"
                  block
                  disabled={providers.length === 0}
                  onClick={() => add({ providerId: providers[0]?.id, upstreamModel: '', priority: 100, weight: 1, enabled: true })}
                >
                  + 添加路由
                </Button>
                {providers.length === 0 && (
                  <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                    请先在「Provider 与 Key」里新增 Provider。
                  </Typography.Text>
                )}
              </div>
            )}
          </Form.List>
        </Form>
      </Modal>
    </div>
  );
}

// ---------------- Client Keys ----------------

export function ClientKeysPage() {
  const { message } = AntApp.useApp();
  const client = useGatewayClient();
  const [keys, setKeys] = useState<ClientKey[]>([]);
  const [models, setModels] = useState<Model[]>([]);
  const [loading, setLoading] = useState(false);
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<ClientKey | null>(null);
  const [newKey, setNewKey] = useState<string>('');
  const [form] = Form.useForm();

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [ks, ms] = await Promise.all([
        client.request<ClientKey[]>('/client-keys'),
        client.request<Model[]>('/models'),
      ]);
      setKeys(ks);
      setModels(ms);
    } catch (e) {
      message.error(e instanceof Error ? e.message : '加载客户端 Key 失败');
    } finally {
      setLoading(false);
    }
  }, [client, message]);

  useEffect(() => {
    void load();
  }, [load]);

  function openModal(key?: ClientKey) {
    setEditing(key ?? null);
    form.resetFields();
    if (key) {
      form.setFieldsValue({ name: key.name, allowedModels: key.allowedModels, enabled: key.enabled });
    } else {
      form.setFieldsValue({ allowedModels: [], enabled: true });
    }
    setModalOpen(true);
  }

  async function saveKey() {
    try {
      const values = await form.validateFields();
      if (editing) {
        await client.post(`/client-keys/${editing.id}`, values, 'PATCH');
        message.success('客户端 Key 已更新');
      } else {
        const created = await client.post<ClientKey>('/client-keys', values);
        if (created.key) setNewKey(created.key);
        message.success('客户端 Key 已创建');
      }
      setModalOpen(false);
      await load();
    } catch (e) {
      if (e instanceof Error && e.message) message.error(e.message);
    }
  }

  async function deleteKey(id: number) {
    try {
      await client.request(`/client-keys/${id}`, { method: 'DELETE' });
      message.success('客户端 Key 已删除');
      await load();
    } catch (e) {
      message.error(e instanceof Error ? e.message : '删除失败');
    }
  }

  const columns: TableProps<ClientKey>['columns'] = [
    { title: '名称', dataIndex: 'name', width: 160, ellipsis: true },
    {
      title: 'Key 前缀',
      dataIndex: 'keyPrefix',
      width: 180,
      render: (_, record) => <Typography.Text code>{record.keyPrefix}</Typography.Text>,
    },
    {
      title: '允许的模型',
      dataIndex: 'allowedModels',
      render: (_, record) =>
        record.allowedModels.length === 0 ? (
          <Tag color="green">全部模型</Tag>
        ) : (
          <Flex gap={4} wrap="wrap">
            {record.allowedModels.map((m) => (
              <Tag key={m}>{m}</Tag>
            ))}
          </Flex>
        ),
    },
    {
      title: '状态',
      dataIndex: 'enabled',
      width: 80,
      render: (_, record) => (record.enabled ? <Tag color="green">启用</Tag> : <Tag>停用</Tag>),
    },
    { title: '创建时间', dataIndex: 'createdAt', width: 150, render: (_, record) => formatTime(record.createdAt) },
    {
      title: '操作',
      key: 'action',
      width: 130,
      render: (_, record) => (
        <Space size={0}>
          <Button type="link" size="small" onClick={() => openModal(record)}>
            编辑
          </Button>
          <Popconfirm title="确认删除这个客户端 Key？删除后使用它的调用会失败。" onConfirm={() => void deleteKey(record.id)}>
            <Button type="link" size="small" danger>
              删除
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <div className="gw-page-stack">
      <div className="gw-panel-head gw-panel-inline-head">
        <div>
          <Typography.Title level={5} style={{ margin: 0 }}>
            客户端 Key
          </Typography.Title>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            签发给 Plugento / 外部运行底座 / 其他客户端的虚拟 Key（sk-plg-...）；可限制可用模型
          </Typography.Text>
        </div>
        <Button type="primary" onClick={() => openModal()}>
          签发客户端 Key
        </Button>
      </div>

      {newKey && (
        <div className="gw-new-key-box">
          <Typography.Text strong>客户端 Key 已创建（只显示这一次，请立即复制保存）：</Typography.Text>
          <div style={{ marginTop: 8 }}>
            <Typography.Text code copyable={{ text: newKey }} style={{ fontSize: 14 }}>
              {newKey}
            </Typography.Text>
          </div>
          <Button size="small" style={{ marginTop: 8 }} onClick={() => setNewKey('')}>
            我已保存
          </Button>
        </div>
      )}

      <div className="gw-panel">
        <Table<ClientKey>
          rowKey="id"
          loading={loading}
          columns={columns}
          dataSource={keys}
          pagination={false}
          locale={{ emptyText: '还没有客户端 Key；若环境变量要求客户端 Key 鉴权，请先签发一个' }}
        />
      </div>

      <Modal
        title={editing ? '编辑客户端 Key' : '签发客户端 Key'}
        open={modalOpen}
        onOk={() => void saveKey()}
        onCancel={() => setModalOpen(false)}
        destroyOnHidden
        width={520}
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="名称" rules={[{ required: true, message: '请输入名称' }]}>
            <Input placeholder="例如：Plugento 工作区 / Claude Code 底座" />
          </Form.Item>
          <Form.Item name="allowedModels" label="允许的模型" extra="留空表示允许全部已配置模型；也可输入任意别名">
            <Select
              mode="tags"
              placeholder="留空 = 全部模型"
              options={models.map((m) => ({ value: m.alias, label: m.alias }))}
            />
          </Form.Item>
          <Form.Item name="enabled" label="启用" valuePropName="checked">
            <Switch />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
}
