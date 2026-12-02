interface DesktopOAuthHost {
  readonly developmentRenderer?: boolean
  openExternal?: (url: string) => Promise<void>
}

// The auth package does not depend on a native host implementation.
export function desktopOAuthHost(): DesktopOAuthHost | undefined {
  return (window as Window & { paideiaDesktop?: DesktopOAuthHost }).paideiaDesktop
}

export function canOpenOAuthAuthorization(): boolean {
  const desktop = desktopOAuthHost()
  return !desktop || (!desktop.developmentRenderer && typeof desktop.openExternal === 'function')
}

export async function openOAuthAuthorization(url: string): Promise<void> {
  const desktop = desktopOAuthHost()
  if (!desktop) {
    window.location.assign(url)
    return
  }
  if (desktop.developmentRenderer || !desktop.openExternal) {
    throw new Error('当前桌面版本不支持第三方授权，请在网页版操作。')
  }
  await desktop.openExternal(url)
}

/** 本次第三方授权绑定密钥的本地存储键。 */
const OAUTH_BINDING_KEY = 'paideia.oauth.binding'

/**
 * 记住发起这次授权时拿到的绑定密钥。
 *
 * <p>用 localStorage 而不是 sessionStorage：桌面壳冷启动（协议链接唤起应用）时是新的
 * 页面上下文，sessionStorage 会丢，localStorage 能跨重启保留。
 */
export function rememberOAuthBinding(binding: string): void {
  try {
    globalThis.localStorage?.setItem(OAUTH_BINDING_KEY, binding)
  } catch {
    // 浏览器禁用存储时无法完成第三方登录（兑换会因缺绑定被拒），但不该在这里崩掉页面
  }
}

/**
 * 取出绑定密钥；取不到返回 null。
 *
 * <p><b>只从本地存储读，绝不从 URL 读</b>：绑定若能从链接里传，攻击者把密钥一起塞进
 * 发出去的链接就绕过了整道防线。
 */
export function takeOAuthBinding(): string | null {
  try {
    return globalThis.localStorage?.getItem(OAUTH_BINDING_KEY) ?? null
  } catch {
    return null
  }
}

/** 登录完成（或失败）后清掉绑定，不必长期留在本地。 */
export function clearOAuthBinding(): void {
  try {
    globalThis.localStorage?.removeItem(OAUTH_BINDING_KEY)
  } catch {
    // 同上，存储不可用时忽略
  }
}
