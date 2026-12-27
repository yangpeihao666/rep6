/**
 * MES 领域类型。后端并行开发中，字段以契约给定者为准、其余按常见命名防御性可选，
 * 页面渲染走 utils/format 的 pick() 多别名取值，字段对齐后可逐步收紧。
 */

export type Role = 'ADMIN' | 'PRODUCTION_MANAGER' | 'OPERATOR' | 'QUALITY' | 'READONLY'

export interface UserInfo {
  username: string
  displayName?: string
  roles: string[]
}

export interface LoginResult {
  token: string
  user: UserInfo
}

export interface Dashboard {
  pendingPlans?: number
  activeWorkOrders?: number
  qualityPending?: number
  ccpAlarms?: number
  equipmentDue?: number
  todayOutput?: number
  yieldRate?: number
  [key: string]: unknown
}

/** 通用行：主数据/计划/报表等列表行，字段防御性读取 */
export type Row = Record<string, unknown> & { id?: number | string }

export interface ProcessStep {
  id?: number | string
  stepId?: number | string
  seq?: number
  stepName?: string
  name?: string
  sop?: string
  isCcp?: boolean
  ccp?: boolean
  ccpName?: string
  ccpMin?: number
  ccpMax?: number
  minValue?: number
  maxValue?: number
  unit?: string
  [key: string]: unknown
}

export interface WorkOrderDetail extends Row {
  feedings?: Row[]
  operations?: ProcessStep[]
  outputs?: Row[]
  quality?: Row[] | Row
}
