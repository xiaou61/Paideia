import { App as AntApp, type ThemeConfig } from 'antd';
import { XProvider } from '@ant-design/x';
import zhCN from 'antd/locale/zh_CN';
import xZhCN from '@ant-design/x/locale/zh_CN';
import type { ReactNode } from 'react';

/** Plugento 简约白蓝企业主题：颜色与组件 token 集中在这里维护，业务应用不直接覆盖 antd 样式。 */
export const plugentoTheme: ThemeConfig = {
  token: {
    colorPrimary: '#2563eb',
    colorInfo: '#2563eb',
    colorSuccess: '#16a34a',
    colorWarning: '#d97706',
    colorError: '#dc2626',
    colorBgBase: '#ffffff',
    colorBgLayout: '#f5f7fb',
    colorBgContainer: '#ffffff',
    colorBgElevated: '#ffffff',
    colorFillAlter: '#f8fafc',
    colorFillSecondary: '#f1f5f9',
    colorFillTertiary: '#f8fafc',
    colorText: '#0f172a',
    colorTextSecondary: '#475569',
    colorTextTertiary: '#64748b',
    colorBorder: '#e2e8f0',
    colorBorderSecondary: '#eef2f7',
    colorSplit: '#eef2f7',
    borderRadius: 10,
    borderRadiusLG: 14,
    borderRadiusSM: 8,
    controlHeight: 36,
    boxShadow: '0 1px 2px rgba(16, 24, 40, 0.04), 0 4px 12px rgba(16, 24, 40, 0.04)',
    boxShadowSecondary: '0 8px 24px rgba(16, 24, 40, 0.08)',
    fontFamily: "'Inter', 'PingFang SC', 'Microsoft YaHei', 'Segoe UI', system-ui, -apple-system, sans-serif",
    fontSize: 14,
    wireframe: false,
  },
  components: {
    Layout: {
      headerBg: '#ffffff',
      headerHeight: 64,
      headerPadding: '0 24px',
      bodyBg: '#f5f7fb',
      siderBg: '#ffffff',
    },
    Menu: {
      itemBorderRadius: 8,
      itemMarginInline: 6,
      itemHeight: 40,
      itemColor: '#475569',
      itemHoverColor: '#1d4ed8',
      itemHoverBg: '#f5f8ff',
      itemSelectedColor: '#1d4ed8',
      itemSelectedBg: '#eef4ff',
      subMenuItemBg: 'transparent',
      activeBarBorderWidth: 0,
      activeBarWidth: 0,
      groupTitleColor: '#94a3b8',
      groupTitleFontSize: 12,
    },
    Table: {
      headerBg: '#f8fafc',
      headerColor: '#64748b',
      rowHoverBg: '#f8fbff',
      borderColor: '#eef2f7',
      headerSplitColor: 'transparent',
      cellPaddingBlock: 14,
    },
    Card: {
      headerBg: '#ffffff',
      colorBgContainer: '#ffffff',
    },
    Modal: {
      contentBg: '#ffffff',
      headerBg: '#ffffff',
      titleFontSize: 16,
    },
    Drawer: {
      colorBgElevated: '#ffffff',
    },
    Button: {
      primaryShadow: '0 1px 2px rgba(37, 99, 235, 0.18)',
      fontWeight: 500,
      controlHeight: 36,
    },
    Input: {
      colorBgContainer: '#ffffff',
      activeBorderColor: '#2563eb',
      hoverBorderColor: '#93c5fd',
    },
    Select: {
      colorBgContainer: '#ffffff',
      optionSelectedBg: '#eef4ff',
      optionActiveBg: '#f8fafc',
    },
    Tabs: {
      itemSelectedColor: '#2563eb',
      inkBarColor: '#2563eb',
    },
    Pagination: {
      itemActiveBg: '#eff6ff',
    },
    Message: {
      contentBg: '#ffffff',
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
