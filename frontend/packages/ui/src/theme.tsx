import { App as AntApp, type ThemeConfig } from 'antd';
import { XProvider } from '@ant-design/x';
import zhCN from 'antd/locale/zh_CN';
import xZhCN from '@ant-design/x/locale/zh_CN';
import type { ReactNode } from 'react';

/** Plugento 白蓝玻璃主题：品牌色、玻璃层次与组件 token 都在这里维护，后续切换主题只改这一处。 */
export const plugentoTheme: ThemeConfig = {
  token: {
    colorPrimary: '#2563eb',
    colorInfo: '#2563eb',
    colorSuccess: '#16a34a',
    colorWarning: '#d97706',
    colorError: '#dc2626',
    colorBgBase: '#f4f8ff',
    colorBgLayout: 'transparent',
    colorBgContainer: 'rgba(255, 255, 255, 0.64)',
    colorBgElevated: 'rgba(255, 255, 255, 0.88)',
    colorFillAlter: 'rgba(248, 250, 252, 0.58)',
    colorText: '#0f172a',
    colorTextSecondary: '#475569',
    colorTextTertiary: '#64748b',
    colorBorder: 'rgba(148, 163, 184, 0.26)',
    colorBorderSecondary: 'rgba(148, 163, 184, 0.16)',
    colorSplit: 'rgba(148, 163, 184, 0.16)',
    borderRadius: 12,
    borderRadiusLG: 18,
    borderRadiusSM: 10,
    controlHeight: 38,
    boxShadow: '0 18px 48px rgba(37, 99, 235, 0.10), 0 2px 8px rgba(15, 23, 42, 0.04)',
    boxShadowSecondary: '0 12px 32px rgba(15, 23, 42, 0.08)',
    fontFamily: "'Inter', 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', system-ui, -apple-system, sans-serif",
    fontSize: 14,
    wireframe: false,
  },
  components: {
    Layout: {
      headerBg: 'transparent',
      headerHeight: 64,
      headerPadding: '0 24px',
      bodyBg: 'transparent',
      siderBg: 'transparent',
    },
    Menu: {
      itemBorderRadius: 12,
      itemMarginInline: 8,
      itemHeight: 42,
      itemColor: '#334155',
      itemHoverColor: '#1d4ed8',
      itemHoverBg: 'rgba(255, 255, 255, 0.55)',
      itemSelectedColor: '#1d4ed8',
      itemSelectedBg: 'rgba(37, 99, 235, 0.11)',
      subMenuItemBg: 'transparent',
      activeBarBorderWidth: 0,
      activeBarWidth: 0,
      groupTitleColor: '#7c8aa0',
      groupTitleFontSize: 11,
    },
    Table: {
      headerBg: 'rgba(248, 250, 252, 0.55)',
      headerColor: '#64748b',
      rowHoverBg: 'rgba(239, 246, 255, 0.72)',
      borderColor: 'rgba(148, 163, 184, 0.16)',
      headerSplitColor: 'transparent',
      cellPaddingBlock: 14,
    },
    Card: {
      headerBg: 'transparent',
      colorBgContainer: 'rgba(255, 255, 255, 0.62)',
    },
    Modal: {
      contentBg: 'rgba(255, 255, 255, 0.84)',
      headerBg: 'transparent',
      titleFontSize: 16,
    },
    Drawer: {
      colorBgElevated: 'rgba(255, 255, 255, 0.84)',
    },
    Button: {
      primaryShadow: '0 8px 20px rgba(37, 99, 235, 0.24)',
      fontWeight: 500,
      controlHeight: 38,
    },
    Input: {
      colorBgContainer: 'rgba(255, 255, 255, 0.58)',
      activeBorderColor: '#2563eb',
      hoverBorderColor: '#93c5fd',
    },
    Select: {
      colorBgContainer: 'rgba(255, 255, 255, 0.58)',
      optionSelectedBg: 'rgba(37, 99, 235, 0.10)',
      optionActiveBg: 'rgba(37, 99, 235, 0.06)',
    },
    Tabs: {
      itemSelectedColor: '#2563eb',
      inkBarColor: '#2563eb',
    },
    Pagination: {
      itemActiveBg: 'rgba(37, 99, 235, 0.12)',
    },
    Message: {
      contentBg: 'rgba(255, 255, 255, 0.88)',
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
