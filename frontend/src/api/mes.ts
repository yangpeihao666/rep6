/**
 * MES 接口层：严格按后端契约封装，不假设契约外接口。
 * 写操作 payload 字段名按领域常见命名（后端并行开发，联调时以此文件为唯一对齐点）。
 */
import { api, normalizeList } from './client'
import type { Dashboard, LoginResult, Row, UserInfo, WorkOrderDetail } from './types'

export const authApi = {
  login: (username: string, password: string) =>
    api.post<LoginResult>('/api/auth/login', { username, password }),
  me: () => api.get<UserInfo>('/api/auth/me'),
}

export const dashboardApi = {
  get: () => api.get<Dashboard>('/api/dashboard'),
}

export type MasterKind = 'lines' | 'workstations' | 'equipment' | 'shifts' | 'processes'

export const masterApi = {
  list: async (kind: MasterKind, query?: Record<string, unknown>) =>
    normalizeList<Row>(await api.get(`/api/master/${kind}`, query)),
  create: (kind: MasterKind, body: Record<string, unknown>) => api.post<Row>(`/api/master/${kind}`, body),
  update: (kind: MasterKind, id: number | string, body: Record<string, unknown>) =>
    api.put<Row>(`/api/master/${kind}/${id}`, body),
}

export const planApi = {
  list: async (query?: Record<string, unknown>) => normalizeList<Row>(await api.get('/api/plans', query)),
  detail: (id: number | string) => api.get<Row>(`/api/plans/${id}`),
  create: (body: Record<string, unknown>) => api.post<Row>('/api/plans', body),
  // 按日期（可带产线）由订货需求/预测生成计划草稿
  generate: (body: Record<string, unknown>) => api.post<unknown>('/api/plans/generate', body),
  approve: (id: number | string) => api.post<Row>(`/api/plans/${id}/approve`),
  release: (id: number | string) => api.post<Row>(`/api/plans/${id}/release`),
}

export const workOrderApi = {
  list: async (query?: Record<string, unknown>) =>
    normalizeList<Row>(await api.get('/api/work-orders', query)),
  detail: (id: number | string) => api.get<WorkOrderDetail>(`/api/work-orders/${id}`),
  release: (id: number | string) => api.post<Row>(`/api/work-orders/${id}/release`),
  pause: (id: number | string, reason?: string) => api.post<Row>(`/api/work-orders/${id}/pause`, { reason }),
  resume: (id: number | string) => api.post<Row>(`/api/work-orders/${id}/resume`),
  cancel: (id: number | string, reason?: string) => api.post<Row>(`/api/work-orders/${id}/cancel`, { reason }),
  close: (id: number | string) => api.post<Row>(`/api/work-orders/${id}/close`),
  // 投料：扫原料批次码 + 数量；在此映射后端契约字段（itemCode/materialBatchNo/actualQty），
  // 标准用量暂以实际量代填（差异分析以工艺标准为准时由后端按配方补齐）
  feeding: (id: number | string, body: { batchNo: string; materialCode?: string; quantity: number }) =>
    api.post<Row>(`/api/work-orders/${id}/feeding`, {
      itemCode: body.materialCode,
      materialBatchNo: body.batchNo,
      standardQty: body.quantity,
      actualQty: body.quantity,
    }),
  startProcessing: (id: number | string) => api.post<Row>(`/api/work-orders/${id}/start-processing`),
  submitQuality: (id: number | string) => api.post<Row>(`/api/work-orders/${id}/submit-quality`),
  // 完工登记产出：良品/不良品数量（后端契约 goodQty/defectQty/lossQty）
  complete: (id: number | string, goodQty: number, defectiveQty: number) =>
    api.post<Row>(`/api/work-orders/${id}/complete`, {
      goodQty,
      defectQty: defectiveQty,
      lossQty: 0,
    }),
  operationStart: (id: number | string, stepId: number | string) =>
    api.post<Row>(`/api/work-orders/${id}/operations/${stepId}/start`),
  // 工序报工完成：CCP 工序带实测值 measuredValue（超限判定以后端为准，前端只做即时红闪预警）
  operationComplete: (id: number | string, stepId: number | string, body: { measuredValue?: number; remark?: string }) =>
    api.post<Row>(`/api/work-orders/${id}/operations/${stepId}/complete`, {
      ccpValue: body.measuredValue,
      remark: body.remark,
    }),
}

export const qualityApi = {
  list: async (query?: Record<string, unknown>) => normalizeList<Row>(await api.get('/api/quality', query)),
  judge: (id: number | string, result: 'PASS' | 'FAIL', remark?: string, disposition?: 'REWORK' | 'SCRAP') =>
    api.post<Row>(`/api/quality/${id}/judge`, { result, remark, disposition }),
  samples: async (query?: Record<string, unknown>) =>
    normalizeList<Row>(await api.get('/api/quality/samples', query)),
  createSample: (body: Record<string, unknown>) => api.post<Row>('/api/quality/samples', body),
}

export const traceApi = {
  // 正向/反向追溯：按批次号返回链路（原料批次→工单→成品批次→去向，结构防御性渲染）
  batch: (batchNo: string) => api.get<Record<string, unknown>>(`/api/trace/batch/${encodeURIComponent(batchNo)}`),
  recall: (batchNo: string) => api.get<unknown>('/api/trace/recall', { batchNo }),
}

export const reportApi = {
  cost: (query?: Record<string, unknown>) => api.get<unknown>('/api/reports/cost', query),
  oee: (query?: Record<string, unknown>) => api.get<unknown>('/api/reports/oee', query),
  team: (query?: Record<string, unknown>) => api.get<unknown>('/api/reports/team', query),
}

export const integrationApi = {
  simulate: (body: Record<string, unknown>) => api.post<unknown>('/api/integration/simulate', body),
  exceptions: async (query?: Record<string, unknown>) =>
    normalizeList<Row>(await api.get('/api/integration/exceptions', query)),
  retry: (id: number | string) => api.post<Row>(`/api/integration/exceptions/${id}/retry`),
}
