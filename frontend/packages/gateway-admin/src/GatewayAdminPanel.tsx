import { useState } from 'react';
import {
  ApiOutlined,
  DeploymentUnitOutlined,
  HistoryOutlined,
  KeyOutlined,
  ThunderboltOutlined,
} from '@plugento/ui';
import FlowPage from './FlowPage';
import RequestsPage from './RequestsPage';
import { ClientKeysPage, ModelsPage, ProvidersPage } from './ConfigPages';

export type GatewayTab = 'flow' | 'providers' | 'models' | 'client-keys' | 'requests';

const TABS: { key: GatewayTab; label: string; icon: React.ReactNode }[] = [
  { key: 'flow', label: '流转图', icon: <DeploymentUnitOutlined /> },
  { key: 'providers', label: 'Provider 与 Key', icon: <ApiOutlined /> },
  { key: 'models', label: '模型路由', icon: <ThunderboltOutlined /> },
  { key: 'client-keys', label: '客户端 Key', icon: <KeyOutlined /> },
  { key: 'requests', label: '请求日志', icon: <HistoryOutlined /> },
];

/** 嵌入 Plugento 管理端使用的路由网关面板（内部子导航 + 页面内容），登录态由宿主提供。 */
export default function GatewayAdminPanel({ defaultTab = 'flow' }: { defaultTab?: GatewayTab }) {
  const [tab, setTab] = useState<GatewayTab>(defaultTab);
  return (
    <div className="gw-embed">
      <div className="gw-embed-tabs" role="tablist" aria-label="路由网关功能">
        {TABS.map((item) => (
          <button
            key={item.key}
            type="button"
            role="tab"
            aria-selected={tab === item.key}
            className={`gw-embed-tab${tab === item.key ? ' is-active' : ''}`}
            onClick={() => setTab(item.key)}
          >
            {item.icon}
            <span>{item.label}</span>
          </button>
        ))}
      </div>
      {tab === 'flow' && <FlowPage />}
      {tab === 'providers' && <ProvidersPage />}
      {tab === 'models' && <ModelsPage />}
      {tab === 'client-keys' && <ClientKeysPage />}
      {tab === 'requests' && <RequestsPage />}
    </div>
  );
}
