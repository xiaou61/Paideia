import { AuthProvider, clearOAuthBinding, takeOAuthBinding, useAuth } from '@paideia/auth'
import { ThemeProvider } from '@paideia/ui'
import '@paideia/ui/styles.css'
import { MutationCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode, useEffect, useMemo, useRef } from 'react'
import { createRoot } from 'react-dom/client'
import { RouterProvider } from 'react-router'

import { auth } from './auth'
import { platform } from './host'
import { PlatformProvider } from './platform'
import { router } from './router'

function SessionRouter() {
  const { sessionId } = useAuth()
  const queryClient = useMemo(() => {
    const checkSession = () => {
      if (auth.tokens.sessionId() !== sessionId) throw new DOMException('登录会话已结束', 'AbortError')
    }
    return new QueryClient({
      mutationCache: new MutationCache({ onMutate: checkSession, onSuccess: checkSession }),
      defaultOptions: {
        queries: { retry: false, refetchOnWindowFocus: false },
        // 写请求离线时直接失败，不等联网后用另一个会话的凭据发送。
        mutations: { networkMode: 'always', retry: false },
      },
    })
  }, [sessionId])
  useEffect(() => () => {
    if (auth.tokens.sessionId() !== sessionId) queryClient.clear()
  }, [queryClient, sessionId])
  // 路由器不重挂，避免一次性 OAuth 回调重复运行；登录门以内的页面按会话重挂。
  return <QueryClientProvider client={queryClient}><RouterProvider router={router} /></QueryClientProvider>
}

/**
 * 把认证上下文的刷新实现注册给带令牌的 fetch。
 *
 * <p>必须在上下文内部做（只有这里拿得到 `refreshSession`），而数据客户端是要给页面直接 import
 * 的稳定单例，两者只能这样衔接。见 `./auth` 的说明。
 */
function RefreshBridge() {
  const { refreshSession } = useAuth()
  useEffect(() => {
    auth.registerRefresh(refreshSession)
  }, [refreshSession])
  return null
}

/**
 * 桌面协议送来的握手码（WORK-037）。
 *
 * <p>桌面端点第三方登录后，授权在**系统浏览器**里完成（Tauri WebView 不参与），
 * 回调落在远端服务器上，再由页面跳 `paideia://oauth?handoff=…` 把码交回应用。
 * 主进程转给这里，这里走与 Web 完全相同的一次性握手码交换。
 *
 * <p>Web 端没有这个桥，所以整段是空操作。
 */
function DesktopOauthBridge() {
  const { completeOAuth, status } = useAuth()
  const lastHandoff = useRef<string | null>(null)
  useEffect(() => {
    const bridge = window.paideiaDesktop
    if (bridge?.onOauthHandoff === undefined) {
      return
    }
    return bridge.onOauthHandoff((handoff) => {
      // 已经登录时不再处理：协议链接可能是旧的（60 秒窗口内重复点击），
      // 覆盖当前会话没有意义，而且会打乱用户正在做的事
      if (status === 'signed-in' || lastHandoff.current === handoff) {
        return
      }
      // 桌面端发起时同样把绑定存在应用本地。取不到说明这次授权不是本机发起的，
      // 不能拿别人的握手码登录（否则会被登录 CSRF 到攻击者账号）。
      const binding = takeOAuthBinding()
      if (binding === null) {
        return
      }
      // StrictMode 的订阅清理与重建可能都收到同一个冷启动握手码，只交换一次。
      lastHandoff.current = handoff
      void completeOAuth(handoff, binding)
        .then(() => clearOAuthBinding())
        .catch(() => {
          clearOAuthBinding()
          // 失败时不弹窗：码过期是常见情况，用户重试即可。
          // 静默失败在这里是安全的——没有登录态就是没有登录态，界面停在登录页。
        })
    })
  }, [completeOAuth, status])
  return null
}

const container = document.getElementById('root')
if (container === null) {
  throw new Error('找不到挂载节点 #root')
}

/**
 * 发版后旧页面还在跑时，按需加载的异步 chunk 可能已被新版本删除（文件名带哈希）。
 * 这时 Vite 会抛 `vite:preloadError`，表现为"点某个页面没反应/白屏"。
 * 这里拦一次并整页刷新去拿新的 index.html——防抖 10 秒，避免语言/网络问题导致刷新死循环。
 */
window.addEventListener('vite:preloadError', (event) => {
  event.preventDefault()
  const last = Number(window.sessionStorage.getItem('paideia:preload-reload') ?? '0')
  if (Date.now() - last > 10_000) {
    window.sessionStorage.setItem('paideia:preload-reload', String(Date.now()))
    window.location.reload()
  }
})

/**
 * 宿主标识挂在 `<html data-platform>` 上。
 *
 * <p>它原本是首页"运行状态"那一块里的一枚可见徽章，2026-10-15 用户要求去掉那一段。但
 * "当前跑在哪个宿主上"确实是 e2e 要断言的东西（桌面端必须用 desktop 实现），所以它没有消失，
 * 只是从**界面**挪到了**元数据**：测试读属性，用户看不到。
 */
document.documentElement.dataset['platform'] = platform.kind
// 一次性清除旧版本保存在标签页里的简历草稿；新草稿仅在会话查询缓存里。
try {
  window.sessionStorage.removeItem('paideia:resume-draft')
} catch {
  // 浏览器禁用存储时也要能启动，新草稿不依赖它。
}

createRoot(container).render(
  <StrictMode>
    <PlatformProvider platform={platform}>
      <ThemeProvider storage={platform.cache}>
        <AuthProvider tokens={auth.tokens} api={auth.authApi}>
          <RefreshBridge />
          <DesktopOauthBridge />
          <SessionRouter />
        </AuthProvider>
      </ThemeProvider>
    </PlatformProvider>
  </StrictMode>,
)
