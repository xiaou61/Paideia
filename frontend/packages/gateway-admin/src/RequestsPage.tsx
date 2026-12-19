import { useEffect, useState } from 'react';
import {
  Button,
  Drawer,
  Flex,
  Input,
  Pagination,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  type TableProps,
} from '@plugento/ui';
import type { PageResult, RequestLog } from './api';
import { formatDuration, formatNumber, formatTime, useGatewayClient } from './api';
import { RequestDetailContent } from './RequestDetail';

export default function RequestsPage() {
  const client = useGatewayClient();
  const [items, setItems] = useState<RequestLog[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(10);
  const [status, setStatus] = useState('');
  const [modelInput, setModelInput] = useState('');
  const [modelFilter, setModelFilter] = useState('');
  const [loading, setLoading] = useState(false);
  const [detail, setDetail] = useState<RequestLog | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  useEffect(() => {
    let alive = true;
    setLoading(true);
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (status) params.set('status', status);
    if (modelFilter) params.set('model', modelFilter);
    client.request<PageResult<RequestLog>>(`/requests?${params.toString()}`)
      .then((result) => {
        if (!alive) return;
        setItems(result.items);
        setTotal(result.total);
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    return () => {
      alive = false;
    };
  }, [client, page, size, status, modelFilter]);

  async function openDetail(id: string) {
    setDetailLoading(true);
    try {
      setDetail(await client.request<RequestLog>(`/requests/${id}`));
    } finally {
      setDetailLoading(false);
    }
  }

  const columns: TableProps<RequestLog>['columns'] = [
    {
      title: '时间',
      dataIndex: 'ts',
      width: 140,
      render: (_, record) => <span className="gw-mono">{formatTime(record.ts)}</span>,
    },
    { title: '客户端', dataIndex: 'clientName', width: 120, ellipsis: true },
    {
      title: '请求模型',
      dataIndex: 'requestedModel',
      width: 170,
      ellipsis: true,
      render: (_, record) => <Tag color="blue">{record.requestedModel || '—'}</Tag>,
    },
    {
      title: '路由结果',
      key: 'route',
      width: 220,
      ellipsis: true,
      render: (_, record) =>
        record.providerName ? (
          <span>
            {record.providerName}
            <span className="gw-arrow-sep">→</span>
            <span className="gw-mono">{record.upstreamModel}</span>
          </span>
        ) : (
          '—'
        ),
    },
    {
      title: '状态',
      dataIndex: 'status',
      width: 110,
      render: (_, record) =>
        record.status === 'COMPLETED' ? (
          <Tag color="green">成功</Tag>
        ) : (
          <Tag color="red">失败 {record.httpStatus || ''}</Tag>
        ),
    },
    {
      title: '耗时 / 首字',
      key: 'timing',
      width: 150,
      render: (_, record) => (
        <div>
          <div>{formatDuration(record.durationMs)}</div>
          <div className="gw-cell-sub">首字 {formatDuration(record.ttftMs)}</div>
        </div>
      ),
    },
    {
      title: 'Tokens',
      key: 'tokens',
      width: 160,
      render: (_, record) => (
        <div>
          <div>
            {formatNumber(record.promptTokens)} + {formatNumber(record.completionTokens)}
          </div>
          <div className="gw-cell-sub">缓存 {formatNumber(record.cachedTokens)}</div>
        </div>
      ),
    },
    {
      title: '改道',
      dataIndex: 'reroutes',
      width: 70,
      align: 'right',
      render: (_, record) => (record.reroutes > 0 ? <Tag color="orange">{record.reroutes}</Tag> : '0'),
    },
    {
      title: '操作',
      key: 'action',
      width: 80,
      fixed: 'right',
      render: (_, record) => (
        <Button type="link" size="small" onClick={() => void openDetail(record.id)}>
          查看
        </Button>
      ),
    },
  ];

  return (
    <div className="gw-panel">
      <div className="gw-panel-head">
        <div>
          <Typography.Title level={5} style={{ margin: 0 }}>
            请求日志
          </Typography.Title>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            记录每次转发的路由决策、耗时与 Token 用量
          </Typography.Text>
        </div>
        <Space wrap>
          <Select
            value={status}
            onChange={(value: string) => {
              setPage(1);
              setStatus(value);
            }}
            options={[
              { value: '', label: '全部状态' },
              { value: 'COMPLETED', label: '成功' },
              { value: 'FAILED', label: '失败' },
            ]}
            style={{ width: 120 }}
          />
          <Input.Search
            placeholder="按模型筛选"
            allowClear
            value={modelInput}
            onChange={(e) => setModelInput(e.target.value)}
            onSearch={(value) => {
              setPage(1);
              setModelFilter(value.trim());
            }}
            style={{ width: 200 }}
          />
        </Space>
      </div>
      <Table<RequestLog>
        rowKey="id"
        size="middle"
        loading={loading}
        columns={columns}
        dataSource={items}
        pagination={false}
        scroll={{ x: 1080 }}
        onRow={(record) => ({ onDoubleClick: () => void openDetail(record.id) })}
      />
      <Flex align="center" justify="space-between" style={{ marginTop: 14 }}>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          共 {total} 条
        </Typography.Text>
        <Pagination
          size="small"
          current={page}
          pageSize={size}
          total={total}
          showSizeChanger
          pageSizeOptions={['10', '20', '50']}
          showQuickJumper
          onChange={(nextPage, nextSize) => {
            if (nextSize !== size) {
              setSize(nextSize);
              setPage(1);
            } else {
              setPage(nextPage);
            }
          }}
        />
      </Flex>
      <Drawer
        title="请求详情"
        width={720}
        open={detail !== null || detailLoading}
        onClose={() => setDetail(null)}
        destroyOnHidden
      >
        {detail ? <RequestDetailContent log={detail} /> : <Typography.Text type="secondary">加载中…</Typography.Text>}
      </Drawer>
    </div>
  );
}
