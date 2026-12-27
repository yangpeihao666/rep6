/**
 * 状态文案 / 良品率 / CCP 判定 / 产能超载等纯函数（单测覆盖，见 __tests__/format.spec.ts）。
 * 后端状态枚举并行开发中：文案表覆盖常见命名，未知状态原样展示不吞。
 */

/** 多别名字段取值：并行开发字段未对齐前的防御层 */
export function pick(row: Record<string, unknown> | null | undefined, ...keys: string[]): unknown {
  if (!row) return undefined
  for (const k of keys) {
    if (row[k] !== undefined && row[k] !== null && row[k] !== '') return row[k]
  }
  return undefined
}

export function pickStr(row: Record<string, unknown> | null | undefined, ...keys: string[]): string {
  const v = pick(row, ...keys)
  return v === undefined ? '' : String(v)
}

export function pickNum(row: Record<string, unknown> | null | undefined, ...keys: string[]): number | undefined {
  const v = pick(row, ...keys)
  if (v === undefined) return undefined
  const n = Number(v)
  return Number.isFinite(n) ? n : undefined
}

const STATUS_TEXT: Record<string, string> = {
  // 通用
  DRAFT: '草稿', PENDING: '待处理', APPROVED: '已审批', RELEASED: '已下达',
  IN_PROGRESS: '生产中', PROCESSING: '加工中', PAUSED: '已暂停', COMPLETED: '已完成',
  CLOSED: '已关闭', CANCELLED: '已取消', CANCELED: '已取消', FAILED: '失败',
  SUCCESS: '成功', ENABLED: '启用', DISABLED: '停用', ACTIVE: '启用',
  // 计划/工单
  PLANNED: '已计划', GENERATED: '已生成', PENDING_APPROVAL: '待审批',
  NOT_STARTED: '未开工', FEEDING: '投料中', QUALITY_PENDING: '待质检',
  QUALITY_CHECK: '质检中', FINISHED: '已完工',
  // 工序
  WAITING: '待报工', RUNNING: '进行中', DONE: '已报工', SKIPPED: '已跳过',
  // 质量
  PASS: '合格', FAIL: '不合格', PASSED: '合格', REJECTED: '不合格',
  CONDITIONAL: '让步接收', PENDING_JUDGE: '待判定',
  // 设备/集成
  NORMAL: '正常', ALARM: '报警', MAINTENANCE: '维护中', DUE: '到期',
  RETRYING: '重试中', DEAD: '已放弃',
}

export function statusText(status: unknown): string {
  if (status === undefined || status === null || status === '') return '—'
  const key = String(status).toUpperCase()
  return STATUS_TEXT[key] ?? String(status)
}

/** 状态色调：ok 绿 / warn 黄 / danger 红 / info 蓝 / muted 灰 */
export function statusTone(status: unknown): 'ok' | 'warn' | 'danger' | 'info' | 'muted' {
  const key = String(status ?? '').toUpperCase()
  if (['COMPLETED', 'FINISHED', 'PASS', 'PASSED', 'SUCCESS', 'DONE', 'APPROVED', 'NORMAL', 'ENABLED', 'ACTIVE'].includes(key)) return 'ok'
  if (['FAILED', 'FAIL', 'REJECTED', 'CANCELLED', 'CANCELED', 'ALARM', 'DEAD'].includes(key)) return 'danger'
  if (['PENDING', 'PENDING_APPROVAL', 'QUALITY_PENDING', 'PENDING_JUDGE', 'PAUSED', 'DUE', 'MAINTENANCE', 'CONDITIONAL', 'RETRYING'].includes(key)) return 'warn'
  if (['IN_PROGRESS', 'PROCESSING', 'RUNNING', 'FEEDING', 'RELEASED', 'QUALITY_CHECK'].includes(key)) return 'info'
  return 'muted'
}

/** 良品率 = 良品 / (良品+不良品)，无产出返回 null（展示 —，不误报 0%） */
export function yieldRate(good: number, defective: number): number | null {
  const total = (good || 0) + (defective || 0)
  if (total <= 0) return null
  return (good || 0) / total
}

/** 比率展示：后端可能给 0.965 或 96.5，统一成百分比字符串 */
export function percentText(rate: number | null | undefined, digits = 1): string {
  if (rate === null || rate === undefined || !Number.isFinite(rate)) return '—'
  const pct = Math.abs(rate) <= 1 ? rate * 100 : rate
  return `${pct.toFixed(digits)}%`
}

export interface CcpVerdict {
  /** in=限内 / over=超上限 / under=低下限 / unknown=无上下限或无实测 */
  state: 'in' | 'over' | 'under' | 'unknown'
  ok: boolean
  text: string
}

/** CCP 实测判定：含边界视为合格（食品安全限值通常为 ≤/≥）；无限制不判。 */
export function judgeCcp(measured: number | null | undefined, min?: number | null, max?: number | null): CcpVerdict {
  if (measured === null || measured === undefined || !Number.isFinite(measured)) {
    return { state: 'unknown', ok: false, text: '未录入实测值' }
  }
  const hasMin = min !== null && min !== undefined && Number.isFinite(min)
  const hasMax = max !== null && max !== undefined && Number.isFinite(max)
  if (!hasMin && !hasMax) return { state: 'unknown', ok: true, text: '无控制限值' }
  if (hasMax && measured > (max as number)) return { state: 'over', ok: false, text: `超上限 ${max}` }
  if (hasMin && measured < (min as number)) return { state: 'under', ok: false, text: `低下限 ${min}` }
  return { state: 'in', ok: true, text: '限内合格' }
}

/** 产能超载：显式标记 / 负荷率>100%（0-1 或百分数两种口径）/ 计划量>产能 */
export function isOverloaded(row: Record<string, unknown>): boolean {
  const flag = pick(row, 'overloaded', 'overload', 'capacityOverloaded')
  if (flag === true || flag === 1 || flag === 'true') return true
  const load = pickNum(row, 'loadRate', 'capacityLoadRate', 'load', 'utilization')
  if (load !== undefined && ((load > 1 && load <= 10) || load > 100)) return true
  // load 在 (1,10] 按比率口径（>100%），>100 按百分数口径；1<load<=100 的百分数（如 85）不误判——
  // 但 1.5 既可能是 150% 也可能是 1.5%，比率口径优先（后端负荷率多为小数）
  const planned = pickNum(row, 'plannedQty', 'quantity', 'planQty', 'qty')
  const capacity = pickNum(row, 'capacity', 'capacityQty', 'dailyCapacity')
  if (planned !== undefined && capacity !== undefined && capacity > 0 && planned > capacity) return true
  return false
}

export function numText(v: unknown, digits = 0): string {
  const n = Number(v)
  if (v === undefined || v === null || v === '' || !Number.isFinite(n)) return '—'
  return n.toLocaleString('zh-CN', { maximumFractionDigits: digits })
}

export function dateText(v: unknown): string {
  if (!v) return '—'
  const s = String(v)
  // 后端 LocalDateTime 形如 2026-12-27T08:30:00，截到分钟展示
  return s.replace('T', ' ').slice(0, 16)
}
