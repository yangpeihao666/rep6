/**
 * 登录态与角色权限（轻量 reactive 单例，不引 Pinia：车间平板单用户场景足够）。
 * token/user 存 localStorage，平板重启免重登；401 时 client 回调清态。
 */
import { reactive, computed } from 'vue'
import { TOKEN_KEY, USER_KEY } from '../api/client'
import { authApi } from '../api/mes'
import type { UserInfo } from '../api/types'

interface AuthState {
  token: string
  user: UserInfo | null
}

function loadUser(): UserInfo | null {
  try {
    const raw = localStorage.getItem(USER_KEY)
    return raw ? (JSON.parse(raw) as UserInfo) : null
  } catch {
    return null
  }
}

export const authState = reactive<AuthState>({
  token: localStorage.getItem(TOKEN_KEY) || '',
  user: loadUser(),
})

export const isLoggedIn = computed(() => !!authState.token)
export const roles = computed<string[]>(() => authState.user?.roles ?? [])

export function hasRole(...wanted: string[]): boolean {
  if (roles.value.includes('ADMIN')) return true
  return wanted.some((r) => roles.value.includes(r))
}

/** 是否可写：READONLY 全程只读，其余角色按页面再细分 */
export function canWrite(): boolean {
  return roles.value.length > 0 && !roles.value.every((r) => r === 'READONLY')
}

export function setSession(token: string, user: UserInfo): void {
  authState.token = token
  authState.user = user
  localStorage.setItem(TOKEN_KEY, token)
  localStorage.setItem(USER_KEY, JSON.stringify(user))
}

export function clearSession(): void {
  authState.token = ''
  authState.user = null
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(USER_KEY)
}

export async function login(username: string, password: string): Promise<UserInfo> {
  const result = await authApi.login(username, password)
  setSession(result.token, result.user)
  return result.user
}

/** OIDC 换得 access_token 后调 /me 落用户与角色 */
export async function loginWithToken(token: string): Promise<UserInfo> {
  localStorage.setItem(TOKEN_KEY, token)
  authState.token = token
  try {
    const user = await authApi.me()
    setSession(token, user)
    return user
  } catch (e) {
    clearSession()
    throw e
  }
}

/** 启动时刷新一次 /me（角色变更即时生效）；失败不清态，交给 401 处理 */
export async function refreshMe(): Promise<void> {
  if (!authState.token) return
  try {
    const user = await authApi.me()
    authState.user = user
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  } catch {
    // 网络未通（车间 Wi-Fi 抖动）时保留缓存登录态，页面请求会再报错提示
  }
}

/**
 * 登录后默认落地页：纯操作员直达车间工单（平板开机即干活），
 * 纯质检直达质检判定，管理角色进工作台。
 */
export function homePathFor(userRoles: string[]): string {
  const set = new Set(userRoles)
  if (set.has('OPERATOR') && !set.has('ADMIN') && !set.has('PRODUCTION_MANAGER')) return '/work-orders'
  if (set.has('QUALITY') && set.size === 1) return '/quality'
  return '/dashboard'
}

/** 菜单/路由权限表：key 与 router meta.menu 对应 */
export const MENU_ROLES: Record<string, string[]> = {
  dashboard: ['ADMIN', 'PRODUCTION_MANAGER', 'OPERATOR', 'QUALITY', 'READONLY'],
  plans: ['ADMIN', 'PRODUCTION_MANAGER', 'READONLY'],
  workOrders: ['ADMIN', 'PRODUCTION_MANAGER', 'OPERATOR', 'QUALITY', 'READONLY'],
  quality: ['ADMIN', 'PRODUCTION_MANAGER', 'QUALITY', 'READONLY'],
  trace: ['ADMIN', 'PRODUCTION_MANAGER', 'OPERATOR', 'QUALITY', 'READONLY'],
  master: ['ADMIN', 'PRODUCTION_MANAGER', 'READONLY'],
  reports: ['ADMIN', 'PRODUCTION_MANAGER', 'QUALITY', 'READONLY'],
  integration: ['ADMIN', 'PRODUCTION_MANAGER'],
}

export function canAccessMenu(menu: string, userRoles: string[] = roles.value): boolean {
  const allowed = MENU_ROLES[menu]
  if (!allowed) return true
  if (userRoles.includes('ADMIN')) return true
  // 后端未下发角色时不锁死界面（联调期），写操作仍由后端鉴权兜底
  if (userRoles.length === 0) return true
  return allowed.some((r) => userRoles.includes(r))
}
