/**
 * MES 后端 HTTP 客户端。
 * 契约：Result 信封 {code, msg, data}，code=0/200 视为成功；鉴权头 Authorization: Bearer <token>。
 * 后端地址：localStorage(mes.apiBase，登录页可改) > VITE_API_BASE > http://localhost:8084。
 * 设为空字符串表示同源（走 vite /api 代理或 nginx 反代）。
 */

export const API_BASE_KEY = 'mes.apiBase'
export const TOKEN_KEY = 'mes.token'
export const USER_KEY = 'mes.user'

export function getApiBase(): string {
  const saved = localStorage.getItem(API_BASE_KEY)
  if (saved !== null) return saved.replace(/\/+$/, '')
  const env = (import.meta.env.VITE_API_BASE ?? '').trim()
  return (env || 'http://localhost:8084').replace(/\/+$/, '')
}

export function setApiBase(base: string): void {
  localStorage.setItem(API_BASE_KEY, base.trim().replace(/\/+$/, ''))
}

export function getToken(): string {
  return localStorage.getItem(TOKEN_KEY) || ''
}

export class ApiError extends Error {
  status: number
  constructor(message: string, status = 0) {
    super(message)
    this.status = status
  }
}

// 401 时由路由层注入的回调（清登录态跳登录页），避免 client 反向依赖 router 造成循环引用
let onUnauthorized: (() => void) | null = null
export function setUnauthorizedHandler(fn: () => void): void {
  onUnauthorized = fn
}

interface ResultEnvelope<T> {
  code?: number
  msg?: string
  message?: string
  data?: T
}

async function request<T>(method: string, path: string, body?: unknown, query?: Record<string, unknown>): Promise<T> {
  let url = `${getApiBase()}${path}`
  if (query) {
    const qs = new URLSearchParams()
    for (const [k, v] of Object.entries(query)) {
      if (v !== undefined && v !== null && v !== '') qs.set(k, String(v))
    }
    const s = qs.toString()
    if (s) url += `?${s}`
  }
  let resp: Response
  try {
    resp = await fetch(url, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(getToken() ? { Authorization: `Bearer ${getToken()}` } : {}),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch {
    throw new ApiError(`无法连接后端（${getApiBase() || '同源'}），请确认 MES 服务已启动或在登录页修改后端地址`)
  }
  const json = (await resp.json().catch(() => ({}))) as ResultEnvelope<T>
  if (resp.status === 401) {
    onUnauthorized?.()
    throw new ApiError(json.msg || json.message || '登录已过期，请重新登录', 401)
  }
  const code = json.code
  if (!resp.ok || (code !== undefined && code !== 0 && code !== 200)) {
    throw new ApiError(json.msg || json.message || `请求失败（HTTP ${resp.status}）`, resp.status)
  }
  // 兼容少数直接返回 data 本体的接口
  return (json.data !== undefined ? json.data : (json as unknown as T)) as T
}

export const api = {
  get: <T>(path: string, query?: Record<string, unknown>) => request<T>('GET', path, undefined, query),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body ?? {}),
  put: <T>(path: string, body?: unknown) => request<T>('PUT', path, body ?? {}),
}

/** 列表接口归一：后端可能返回数组，或 {records|list|rows, total} 分页壳，统一成 {rows,total}。 */
export function normalizeList<T>(data: unknown): { rows: T[]; total: number } {
  if (Array.isArray(data)) return { rows: data as T[], total: data.length }
  if (data && typeof data === 'object') {
    const o = data as Record<string, unknown>
    const arr = (o.records ?? o.list ?? o.rows ?? o.items) as unknown
    if (Array.isArray(arr)) {
      return { rows: arr as T[], total: typeof o.total === 'number' ? o.total : arr.length }
    }
  }
  return { rows: [], total: 0 }
}
