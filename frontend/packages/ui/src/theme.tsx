import { App as AntApp, type ThemeConfig } from 'antd';
import { XProvider } from '@ant-design/x';
import zhCN from 'antd/locale/zh_CN';
import xZhCN from '@ant-design/x/locale/zh_CN';
import type { ReactNode } from 'react';

/** Plugento 白蓝企业主题：只在这里维护品牌色与组件 token，业务应用不直接覆盖 antd 样式。 */
export const plugentoTheme: ThemeConfig = {
  token: {
    colorPrimary: '#2563eb',
    colorInfo: '#2563eb',
    colorSuccess: '#16a34a',
    colorWarning: '#d97706',
    colorError: '#dc2626',
    colorBgLayout: '#f3f6fb',
    colorBgContainer: '#ffffff',
    colorText: '#0f172a',
    colorTextSecondary: '#475569',
    colorBorder: '#e2e8f0',
    colorBorderSecondary: '#e2e8f0',
    borderRadius: 8,
    borderRadiusLG: 10,
    controlHeight: 36,
    fontFamily: "'Inter', 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', system-ui, -apple-system, sans-serif",
    fontSize: 14,
  },
  components: {
    Layout: {
      headerBg: '#ffffff',
      headerHeight: 60,
      headerPadding: '0 24px',
      bodyBg: '#f3f6fb',
      siderBg: '#ffffff',
    },
    Menu: {
      itemBorderRadius: 8,
      activeBarBorderWidth: 0,
    },
    Table: {
      headerBg: '#f8fafc',
      headerColor: '#64748b',
      rowHoverBg: '#f8fbff',
    },
    Tabs: {
      itemSelectedColor: '#2563eb',
      inkBarColor: '#2563eb',
    },
    Card: {
      headerBg: '#ffffff',
    },
    Button: {
      primaryShadow: '0 4px 12px rgba(37, 99, 235, 0.22)',
    },
  },
};

export function PlugentoProvider({ children }: { children: ReactNode }) {
  return (
    <XProvider theme={plugentoTheme} locale={{ ...zhCN, ...xZhCN }}>
      <AntApp>{children}</AntApp>
    </XProvider>
  );
}
