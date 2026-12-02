import { ApiError, errorMessage } from '@paideia/core'
import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'

import { createAuthApi, type AuthApi, type AuthTokens, type AuthUser } from './auth-api'
import type { TokenStore } from './token-store'

/**
 * 认证上下文：会话状态、登录/注册/登出、以及 401 刷新所用的 `refresh` 回调。
 *
 * <p>业务页面只从这里拿会话与动作，**不得直接读写令牌**——令牌读写只在本包内。
 */

export type AuthStatus = 'loading' | 'signed-in' | 'signed-out'

/**
 * 登出时吊销服务端 refresh 的等待上限。
 *
 * <p>吊销是尽力而为：网络不通 / 网关慢时不能把用户卡在"正在退出"，本地清理必须在
 * 有限时间内发生（见 `logout` 的 finally）。
 */
const LOGOUT_TIMEOUT_MS = 5_000

export interface AuthContextValue {
  status: AuthStatus
  user: AuthUser | null
  /** 登录边界的内存标记：续期时保持不变。 */
  sessionId: number
  login(identifier: string, password: string): Promise<void>
  register(input: {
    username: string
    email: string
    password: string
    code: string
  }): Promise<void>
  /** 用第三方回调页给的一次性握手码完成登录（WORK-037）。binding 证明是同一浏览器发起的授权。 */
  completeOAuth(handoff: string, binding: string): Promise<void>
  logout(): Promise<void>
  /** 供 `createAuthorizedFetch` 使用：用 refresh 换新令牌，成功返回 true。 */
  refreshSession(): Promise<boolean>
  /** 供验证码等表单直接调后端用。 */
  api: AuthApi
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({
  tokens,
  api,
  children,
  onNeedsLogin,
}: {
  tokens: TokenStore
  /** 与 fetch 层共用同一个客户端，避免两套解析。 */
  api: AuthApi
  children: ReactNode
  /** 会话彻底失效（refresh 也无效）时通知应用，用于跳回登录页。 */
  onNeedsLogin?: () => void
}) {
  const [session, setSession] = useState<Pick<AuthContextValue, 'status' | 'user' | 'sessionId'>>(
    () => ({ status: 'loading', user: null, sessionId: tokens.sessionId() }),
  )
  // 首次挂载时尝试用已保存的 refresh 恢复会话
  const started = useRef(false)
  const loginAttempt = useRef(0)
  const inFlightRefresh = useRef<{ sessionId: number; promise: Promise<boolean> } | null>(null)

  const apply = useCallback(
    (issued: AuthTokens, newSession: boolean) => {
      if (newSession) tokens.startSession(issued)
      else tokens.set(issued)
      setSession({ status: 'signed-in', user: issued.user, sessionId: tokens.sessionId() })
    },
    [tokens],
  )

  const clear = useCallback(() => {
    tokens.clear()
    setSession({ status: 'signed-out', user: null, sessionId: tokens.sessionId() })
  }, [tokens])

  const signIn = useCallback(async (exchange: () => Promise<AuthTokens>) => {
    const attempt = ++loginAttempt.current
    const issued = await exchange()
    if (attempt !== loginAttempt.current) {
      throw new DOMException('登录请求已被取代', 'AbortError')
    }
    apply(issued, true)
  }, [apply])

  const refreshSession = useCallback(async () => {
    // 单飞：刚进页面时挂载恢复与首个 401 回调会各自调一次，而 refresh 是一次性的——
    // 两次并发必然一胜一败，败的那次会被后端判为"令牌重用"并吊销整条链，
    // 表现就是"刷新页面后随机被踢下线"。让它们共用同一个 Promise 即可。
    const sessionId = tokens.sessionId()
    if (inFlightRefresh.current?.sessionId === sessionId) {
      return inFlightRefresh.current.promise
    }
    const refreshToken = tokens.refresh()
    if (refreshToken === null) return false
    const run = (async () => {
      try {
        const issued = await api.refresh(refreshToken)
        if (tokens.sessionId() !== sessionId) return false
        apply(issued, false)
        return true
      } catch (error) {
        // 只有服务端明确拒绝（ApiError）才算会话失效。网络抖动、超时抛的是别的错误，
        // 此时 refresh 仍然有效，清令牌等于因为断网把用户登出。
        if (tokens.sessionId() === sessionId && error instanceof ApiError) {
          clear()
        }
        return false
      }
    })()
    inFlightRefresh.current = { sessionId, promise: run }
    try {
      return await run
    } finally {
      if (inFlightRefresh.current?.promise === run) inFlightRefresh.current = null
    }
  }, [api, apply, clear, tokens])

  useEffect(() => {
    if (started.current) {
      return
    }
    started.current = true
    void refreshSession().then((ok) => {
      // 失败也必须收敛 status：留在 'loading' 会让 RequireAuth 永远显示"正在确认登录状态…"、
      // RequireGuest 返回 null（整页空白），onNeedsLogin 也永不触发——用户既进不去应用，
      // 也回不到登录页。网络类失败时令牌仍然保留（见 refreshSession），重新登录即可。
      if (!ok) {
        setSession((current) => (current.status === 'loading' ? { ...current, status: 'signed-out' } : current))
      }
    })
  }, [refreshSession])

  const value = useMemo<AuthContextValue>(
    () => ({
      ...session,
      api,
      refreshSession,
      login: (identifier, password) => signIn(() => api.login(identifier, password)),
      register: (input) => signIn(() => api.register(input)),
      completeOAuth: (handoff, binding) => signIn(() => api.oauthExchange(handoff, binding)),
      logout: async () => {
        loginAttempt.current += 1
        const refreshToken = tokens.refresh()
        // 顺序很关键：先吊销服务端的 refresh，再清本地。
        // 反过来（先 clear 再 logout）会让 clear() 里 endPreviousSession() 触发
        // sessionSignal().aborted = true，而 createAuthorizedFetch 在 send 前会
        // signal.throwIfAborted()——登出请求自己就被 abort 掉，被下面的 catch 静默吞掉，
        // 服务端那条 refresh 于是永远不吊销（2026-11-29 ocr 审查 high）。
        try {
          if (refreshToken !== null) {
            // 加超时：吊销是尽力而为，不能让网络卡住导致用户退不出去
            await Promise.race([
              api.logout(refreshToken),
              new Promise<void>((resolve) => globalThis.setTimeout(resolve, LOGOUT_TIMEOUT_MS)),
            ])
          }
        } catch {
          // 吊销失败不该把用户卡在已登录状态：本地照样清，服务端那条 refresh 到期自然失效
        } finally {
          clear()
        }
      },
    }),
    [api, clear, refreshSession, session, signIn, tokens],
  )

  // fetch 层刷新失败时回调这里，界面随之回到登录页
  const { status } = session
  useEffect(() => {
    if (status === 'signed-out' && onNeedsLogin !== undefined) {
      onNeedsLogin()
    }
  }, [onNeedsLogin, status])

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>
}

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (value === null) {
    throw new Error('缺少 AuthProvider：会话必须通过 useAuth() 获取')
  }
  return value
}

/** 把任意错误转成可展示的文案。后端给的是给用户看的中文，直接用。 */
export function messageOf(error: unknown): string {
  // 归一到 @paideia/core 的 errorMessage（WORK-062）：ApiError 是 Error 子类，
  // 原来的 ApiError 分支与"是 Error 就用 message"本就等价
  return errorMessage(error, '请求失败，请稍后重试')
}
