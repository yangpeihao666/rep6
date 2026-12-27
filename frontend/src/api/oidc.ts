/**
 * 集团统一登录（Keycloak OIDC 授权码 + PKCE），client=mes，零新增依赖手写
 * （与 ERP 前端同模式：离线可装、可审计、单测覆盖）。
 *
 * 配置走 VITE_ 环境变量：VITE_OIDC_ISSUER 未配置时 getOidcConfig 返回 null，
 * 登录页据此隐藏/禁用「集团统一登录」入口，账密登录不受影响。
 * 端点按 Keycloak 约定由 issuer 推导，可用 VITE_OIDC_*_ENDPOINT 覆盖。
 *
 * 回调：hash 路由下 redirect_uri 不能带 fragment，默认回调站点根路径
 * （origin+pathname），main.ts 启动时检测 ?code=&state= 换 token 后清 query。
 * Keycloak mes client 的 Valid redirect URIs 需登记该根地址。
 * access_token 存入与账密登录相同的 mes.token，后端按 iss 分流校验，
 * 随后调 GET /api/auth/me 取用户与角色；refresh_token 不落盘。
 */

export interface OidcConfig {
  issuer: string
  clientId: string
  redirectUri: string
  scope: string
  authorizationEndpoint: string
  tokenEndpoint: string
}

type EnvLike = Record<string, string | undefined>

const VERIFIER_KEY = 'mes_oidc_code_verifier'
const STATE_KEY = 'mes_oidc_state'
const NONCE_KEY = 'mes_oidc_nonce'
export const OIDC_ERROR_KEY = 'mes_oidc_error'

/** 读配置：issuer 未配置返回 null（隐藏入口）；clientId 缺省 mes。 */
export function getOidcConfig(env: EnvLike = import.meta.env): OidcConfig | null {
  const issuer = (env.VITE_OIDC_ISSUER || '').trim().replace(/\/+$/, '')
  if (!issuer) return null
  const clientId = (env.VITE_OIDC_CLIENT_ID || 'mes').trim() || 'mes'
  const redirectUri =
    (env.VITE_OIDC_REDIRECT_URI || '').trim() ||
    (typeof window !== 'undefined' ? window.location.origin + window.location.pathname : '')
  return {
    issuer,
    clientId,
    redirectUri,
    scope: (env.VITE_OIDC_SCOPE || 'openid profile').trim() || 'openid profile',
    authorizationEndpoint:
      (env.VITE_OIDC_AUTHORIZATION_ENDPOINT || '').trim() || `${issuer}/protocol/openid-connect/auth`,
    tokenEndpoint: (env.VITE_OIDC_TOKEN_ENDPOINT || '').trim() || `${issuer}/protocol/openid-connect/token`,
  }
}

export function isOidcConfigured(env: EnvLike = import.meta.env): boolean {
  return getOidcConfig(env) !== null
}

function base64Url(bytes: Uint8Array): string {
  let binary = ''
  bytes.forEach((b) => {
    binary += String.fromCharCode(b)
  })
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
}

export function randomString(byteLength = 32): string {
  const bytes = new Uint8Array(byteLength)
  crypto.getRandomValues(bytes)
  return base64Url(bytes)
}

/** PKCE code_challenge = base64url(SHA-256(verifier))，S256。 */
export async function computeCodeChallenge(verifier: string): Promise<string> {
  const digest = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(verifier))
  return base64Url(new Uint8Array(digest))
}

export function buildAuthorizeUrl(
  config: OidcConfig,
  params: { state: string; nonce: string; codeChallenge: string },
): string {
  const query = new URLSearchParams({
    response_type: 'code',
    client_id: config.clientId,
    redirect_uri: config.redirectUri,
    scope: config.scope,
    state: params.state,
    nonce: params.nonce,
    code_challenge: params.codeChallenge,
    code_challenge_method: 'S256',
  })
  return `${config.authorizationEndpoint}?${query.toString()}`
}

/** 点击「集团统一登录」：生成 PKCE/state/nonce 存 sessionStorage 后整页跳 Keycloak。 */
export async function startOidcLogin(config: OidcConfig): Promise<void> {
  const verifier = randomString(48)
  const state = randomString(24)
  const nonce = randomString(24)
  sessionStorage.setItem(VERIFIER_KEY, verifier)
  sessionStorage.setItem(STATE_KEY, state)
  sessionStorage.setItem(NONCE_KEY, nonce)
  const codeChallenge = await computeCodeChallenge(verifier)
  window.location.assign(buildAuthorizeUrl(config, { state, nonce, codeChallenge }))
}

export interface OidcCallback {
  code?: string
  state?: string
  error?: string
  errorDescription?: string
}

/** 解析回调 query；无 code 也无 error 时返回 null（普通打开）。 */
export function parseCallback(search: string): OidcCallback | null {
  const params = new URLSearchParams(search.startsWith('?') ? search.slice(1) : search)
  const code = params.get('code') || undefined
  const error = params.get('error') || undefined
  if (!code && !error) return null
  return {
    code,
    state: params.get('state') || undefined,
    error,
    errorDescription: params.get('error_description') || undefined,
  }
}

/** 授权码换 token（PKCE verifier 证明同一浏览器发起）；只取 access_token。 */
export async function exchangeCode(
  config: OidcConfig,
  code: string,
  codeVerifier: string,
  fetchFn: typeof fetch = fetch,
): Promise<{ accessToken: string; idToken?: string }> {
  const body = new URLSearchParams({
    grant_type: 'authorization_code',
    client_id: config.clientId,
    code,
    redirect_uri: config.redirectUri,
    code_verifier: codeVerifier,
  })
  const res = await fetchFn(config.tokenEndpoint, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: body.toString(),
  })
  const data = (await res.json().catch(() => ({}))) as Record<string, unknown>
  if (!res.ok || typeof data.access_token !== 'string') {
    const detail =
      typeof data.error_description === 'string'
        ? data.error_description
        : typeof data.error === 'string'
          ? data.error
          : `HTTP ${res.status}`
    throw new Error(`统一登录换取凭证失败：${detail}`)
  }
  return {
    accessToken: data.access_token,
    idToken: typeof data.id_token === 'string' ? data.id_token : undefined,
  }
}

/** id_token 仅核对 nonce（签名由后端对 access_token 验，前端不拿它授权）。 */
function checkNonce(idToken: string | undefined, expected: string | null): void {
  if (!idToken || !expected) return
  try {
    const payload = JSON.parse(
      atob(idToken.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')),
    ) as Record<string, unknown>
    if (payload.nonce !== undefined && payload.nonce !== expected) {
      throw new Error('统一登录 nonce 校验失败，请重新登录')
    }
  } catch (e) {
    if (e instanceof Error && e.message.includes('nonce')) throw e
    // id_token 解析失败不阻断：access_token 仍由后端完整验签
  }
}

let callbackHandling: Promise<string | null> | null = null

/**
 * App 启动时调用：URL 带回调参数则换 token 并返回 access_token；普通打开返回 null。
 * 成功/失败都清 PKCE 材料与 URL query，避免刷新重复用码；失败抛错由调用方展示。
 */
export function handleOidcCallbackIfPresent(): Promise<string | null> {
  if (callbackHandling) return callbackHandling
  callbackHandling = (async () => {
    const callback = parseCallback(window.location.search)
    if (!callback) return null
    const config = getOidcConfig()
    const verifier = sessionStorage.getItem(VERIFIER_KEY)
    const expectedState = sessionStorage.getItem(STATE_KEY)
    const expectedNonce = sessionStorage.getItem(NONCE_KEY)
    sessionStorage.removeItem(VERIFIER_KEY)
    sessionStorage.removeItem(STATE_KEY)
    sessionStorage.removeItem(NONCE_KEY)
    window.history.replaceState(null, '', window.location.pathname + window.location.hash)
    if (callback.error) {
      throw new Error(`统一登录被拒绝：${callback.errorDescription || callback.error}`)
    }
    if (!config) throw new Error('统一登录未配置（VITE_OIDC_ISSUER），请用账密登录')
    if (!verifier || !expectedState || callback.state !== expectedState) {
      throw new Error('统一登录 state 校验失败，请重新点击集团统一登录')
    }
    const { accessToken, idToken } = await exchangeCode(config, callback.code as string, verifier)
    checkNonce(idToken, expectedNonce)
    return accessToken
  })()
  return callbackHandling
}
