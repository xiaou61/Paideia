import { forwardRef, useCallback, useEffect, useImperativeHandle, useRef, useState } from 'react';
import type { CSSProperties } from 'react';

export const PLUGIN_UI_PROTOCOL = 'plugin-ui/v1';

export type PluginNotifyLevel = 'info' | 'success' | 'warning' | 'error';

export type PluginUiMessage =
  | { type: 'ready'; protocol: string; pluginId?: string }
  | { type: 'resize'; height: number }
  | { type: 'notify'; level: PluginNotifyLevel; message: string }
  | { type: 'navigate'; path: string }
  | { type: 'invoke'; requestId: string; method: string; params?: Record<string, unknown> };

export type PluginFrameHandle = {
  postMessage: (message: Record<string, unknown>) => void;
  getWindow: () => Window | null;
};

export type PluginFrameProps = {
  pluginId: string;
  /** 插件页面 URL；与 html 二选一 */
  src?: string;
  /** 内联 HTML（sandbox 为 allow-scripts allow-forms，不带 same-origin） */
  html?: string;
  title?: string;
  minHeight?: number;
  maxHeight?: number;
  className?: string;
  style?: CSSProperties;
  /** 允许的插件页面 origin 白名单；空数组时仅校验 event.source */
  allowOrigins?: string[];
  onReady?: () => void;
  onNotify?: (level: PluginNotifyLevel, message: string) => void;
  onNavigate?: (path: string) => void;
  onInvoke?: (method: string, params: Record<string, unknown>) => Promise<unknown> | unknown;
  onMessage?: (message: PluginUiMessage) => void;
};

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

/** 插件 UI 宿主：iframe 沙箱 + plugin-ui/v1 postMessage 桥。 */
export const PluginFrame = forwardRef<PluginFrameHandle, PluginFrameProps>(function PluginFrame(
  {
    pluginId,
    src,
    html,
    title,
    minHeight = 160,
    maxHeight = 2000,
    className,
    style,
    allowOrigins = [],
    onReady,
    onNotify,
    onNavigate,
    onInvoke,
    onMessage,
  },
  ref,
) {
  const iframeRef = useRef<HTMLIFrameElement | null>(null);
  const [height, setHeight] = useState(minHeight);

  const targetOrigin = src && allowOrigins.length > 0 ? allowOrigins[0] : '*';

  const sendInit = useCallback(() => {
    const target = iframeRef.current?.contentWindow;
    if (!target) return;
    target.postMessage({ type: 'init', protocol: PLUGIN_UI_PROTOCOL, pluginId }, targetOrigin);
  }, [pluginId, targetOrigin]);

  useImperativeHandle(
    ref,
    () => ({
      postMessage: (message: Record<string, unknown>) => {
        iframeRef.current?.contentWindow?.postMessage(
          { protocol: PLUGIN_UI_PROTOCOL, ...message },
          targetOrigin,
        );
      },
      getWindow: () => iframeRef.current?.contentWindow ?? null,
    }),
    [targetOrigin],
  );

  useEffect(() => {
    function onWindowMessage(event: MessageEvent) {
      const frameWindow = iframeRef.current?.contentWindow;
      if (!frameWindow || event.source !== frameWindow) return;
      if (allowOrigins.length > 0 && event.origin !== 'null' && !allowOrigins.includes(event.origin)) return;
      if (!isRecord(event.data)) return;
      const payload = event.data;
      const type = payload.type;
      if (type === 'ready') {
        onReady?.();
        sendInit();
        return;
      }
      if (type === 'resize' && typeof payload.height === 'number' && Number.isFinite(payload.height)) {
        setHeight(Math.max(minHeight, Math.min(maxHeight, Math.round(payload.height))));
        return;
      }
      if (type === 'notify' && typeof payload.message === 'string') {
        const level = ['info', 'success', 'warning', 'error'].includes(String(payload.level))
          ? (payload.level as PluginNotifyLevel)
          : 'info';
        const message: PluginUiMessage = { type: 'notify', level, message: payload.message };
        onNotify?.(level, payload.message);
        onMessage?.(message);
        return;
      }
      if (type === 'navigate' && typeof payload.path === 'string') {
        onNavigate?.(payload.path);
        onMessage?.({ type: 'navigate', path: payload.path });
        return;
      }
      if (type === 'invoke' && typeof payload.requestId === 'string' && typeof payload.method === 'string') {
        const params = isRecord(payload.params) ? payload.params : {};
        const message: PluginUiMessage = {
          type: 'invoke',
          requestId: payload.requestId,
          method: payload.method,
          params,
        };
        onMessage?.(message);
        Promise.resolve(onInvoke?.(payload.method, params))
          .then((data) => {
            iframeRef.current?.contentWindow?.postMessage(
              { type: 'result', protocol: PLUGIN_UI_PROTOCOL, requestId: payload.requestId, ok: true, data },
              targetOrigin,
            );
          })
          .catch((error: unknown) => {
            iframeRef.current?.contentWindow?.postMessage(
              {
                type: 'result',
                protocol: PLUGIN_UI_PROTOCOL,
                requestId: payload.requestId,
                ok: false,
                error: error instanceof Error ? error.message : '插件调用失败',
              },
              targetOrigin,
            );
          });
      }
    }
    window.addEventListener('message', onWindowMessage);
    return () => window.removeEventListener('message', onWindowMessage);
  }, [allowOrigins, maxHeight, minHeight, onInvoke, onMessage, onNavigate, onNotify, onReady, sendInit, targetOrigin]);

  if (!src && !html) {
    return (
      <div className={className} style={{ padding: 16, color: '#64748b', fontSize: 13, ...style }}>
        未提供插件页面地址或 HTML。
      </div>
    );
  }

  const sandbox = html ? 'allow-scripts allow-forms' : 'allow-scripts allow-forms allow-same-origin';
  return (
    <iframe
      ref={iframeRef}
      className={className}
      title={title ?? `插件 ${pluginId}`}
      src={html ? undefined : src}
      srcDoc={html}
      sandbox={sandbox}
      onLoad={sendInit}
      style={{ width: '100%', height, border: '1px solid #e2e8f0', borderRadius: 8, background: '#fff', ...style }}
    />
  );
});

export { PLUGIN_UI_PROTOCOL as default };
