/**
 * 列表条件进 URL：筛选/分页状态序列化到 hash 路由 query，刷新/分享/后退不丢条件。
 * 纯函数 serialize/parse 可单测；useQueryState 做响应式同步（replace 不堆历史）。
 */
import { reactive, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

export type QueryValue = string | number | boolean
export type QueryState = Record<string, QueryValue>

/** 序列化：与默认值相同/空值不进 URL，保持链接干净 */
export function serializeQuery(state: QueryState, defaults: QueryState): Record<string, string> {
  const out: Record<string, string> = {}
  for (const [k, v] of Object.entries(state)) {
    if (v === '' || v === undefined || v === null) continue
    if (defaults[k] !== undefined && String(v) === String(defaults[k])) continue
    out[k] = String(v)
  }
  return out
}

/** 解析：按默认值类型还原（number/boolean/string），非法数字回退默认 */
export function parseQuery(query: Record<string, unknown>, defaults: QueryState): QueryState {
  const out: QueryState = { ...defaults }
  for (const k of Object.keys(defaults)) {
    const raw = query[k]
    if (raw === undefined || raw === null || raw === '') continue
    const v = Array.isArray(raw) ? raw[0] : raw
    const def = defaults[k]
    if (typeof def === 'number') {
      const n = Number(v)
      out[k] = Number.isFinite(n) ? n : def
    } else if (typeof def === 'boolean') {
      out[k] = v === 'true' || v === '1' || v === true
    } else {
      out[k] = String(v)
    }
  }
  return out
}

/** 响应式列表状态：初始化读 URL，变更写回 URL（防抖合并连续输入） */
export function useQueryState<T extends QueryState>(defaults: T): T {
  const route = useRoute()
  const router = useRouter()
  const state = reactive(parseQuery(route.query as Record<string, unknown>, defaults)) as T
  let timer: ReturnType<typeof setTimeout> | undefined
  watch(
    state,
    () => {
      clearTimeout(timer)
      timer = setTimeout(() => {
        const query = serializeQuery(state as QueryState, defaults)
        // 保留 URL 上不属于本列表的参数（如详情跳转带入的 batchNo）
        const merged = { ...(route.query as Record<string, string>), ...query }
        for (const k of Object.keys(defaults)) {
          if (!(k in query)) delete merged[k]
        }
        router.replace({ query: merged }).catch(() => undefined)
      }, 250)
    },
    { deep: true },
  )
  return state
}
