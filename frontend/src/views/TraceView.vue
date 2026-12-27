<script setup lang="ts">
/**
 * 批次追溯（正反向）：扫批次码 →
 * 正向：原料批次 → 投料工单 → 成品批次 → 出库去向；
 * 反向：成品批次 → 工单 → 原料批次/供应商。
 * 后端链路结构防御性渲染：识别常见分段键（materials/workOrders/products/destinations 等），
 * 未知结构以键值表兜底展示，不丢信息。召回范围单独一键查询。
 * batchNo 进 URL，可从质检/工单页带参跳转。
 */
import { onMounted, ref } from 'vue'
import { traceApi } from '../api/mes'
import { normalizeList } from '../api/client'
import type { Row } from '../api/types'
import { dateText, pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import ScanInput from '../components/ScanInput.vue'
import StatusTag from '../components/StatusTag.vue'

const filters = useQueryState({ batchNo: '' })
const loading = ref(false)
const error = ref('')
const result = ref<Record<string, unknown> | null>(null)
const recallRows = ref<Row[] | null>(null)

// 链路段定义：键别名 → 标题（按生产流向排序）
const SEGMENTS: Array<{ keys: string[]; title: string }> = [
  { keys: ['materials', 'materialBatches', 'ingredients', 'feedings'], title: '原料批次（来源）' },
  { keys: ['workOrders', 'orders', 'production'], title: '生产工单' },
  { keys: ['products', 'productBatches', 'outputs', 'finishedGoods'], title: '成品批次' },
  { keys: ['quality', 'inspections'], title: '质检记录' },
  { keys: ['destinations', 'shipments', 'deliveries', 'stores', 'customers'], title: '出库去向（门店/客户）' },
]

function segmentRows(seg: { keys: string[] }): Row[] {
  if (!result.value) return []
  for (const k of seg.keys) {
    const v = result.value[k]
    if (Array.isArray(v) && v.length) return v as Row[]
    if (v && typeof v === 'object' && !Array.isArray(v)) return [v as Row]
  }
  return []
}

function summaryEntries(): Array<[string, string]> {
  if (!result.value) return []
  const segKeys = new Set(SEGMENTS.flatMap((s) => s.keys))
  return Object.entries(result.value)
    .filter(([k, v]) => !segKeys.has(k) && (typeof v === 'string' || typeof v === 'number' || typeof v === 'boolean'))
    .map(([k, v]) => [k, String(v)])
}

async function query(batchNo: string) {
  if (!batchNo) return
  filters.batchNo = batchNo
  loading.value = true
  error.value = ''
  recallRows.value = null
  try {
    result.value = await traceApi.batch(batchNo)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '追溯查询失败'
    result.value = null
  } finally {
    loading.value = false
  }
}

async function queryRecall() {
  if (!filters.batchNo) return
  loading.value = true
  error.value = ''
  try {
    const data = await traceApi.recall(filters.batchNo)
    recallRows.value = normalizeList<Row>(data).rows
    if (!recallRows.value.length && data && typeof data === 'object' && !Array.isArray(data)) {
      recallRows.value = [data as Row]
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : '召回范围查询失败'
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (filters.batchNo) query(filters.batchNo)
})

function cellText(row: Row): string {
  const parts = [
    pickStr(row, 'batchNo', 'materialBatchNo'),
    pickStr(row, 'materialName', 'productName', 'name', 'storeName', 'customerName'),
    pickStr(row, 'workOrderNo', 'orderNo', 'code'),
    pickStr(row, 'supplierName'),
    pickStr(row, 'quantity', 'qty') ? `数量 ${pickStr(row, 'quantity', 'qty')}` : '',
    dateText(pickStr(row, 'createdAt', 'productionDate', 'deliveryDate', 'date')) !== '—'
      ? dateText(pickStr(row, 'createdAt', 'productionDate', 'deliveryDate', 'date'))
      : '',
  ].filter(Boolean)
  return parts.join(' · ') || JSON.stringify(row)
}
</script>

<template>
  <h1>批次追溯</h1>
  <div class="card">
    <ScanInput placeholder="扫原料或成品批次码追溯" confirm-text="追溯" :autofocus="true" @scan="query" />
    <div class="toolbar" style="margin-top: 12px">
      <label class="field grow"><span>批次号</span>
        <input v-model="filters.batchNo" @keyup.enter="query(filters.batchNo)" />
      </label>
      <button class="btn btn-primary btn-lg" :disabled="loading" @click="query(filters.batchNo)">查询链路</button>
      <button class="btn btn-danger btn-lg" :disabled="loading || !filters.batchNo" @click="queryRecall">召回范围</button>
    </div>
    <p v-if="loading" class="muted">查询中…</p>
    <p v-if="error" class="form-error">{{ error }}</p>

    <template v-if="result">
      <div v-if="summaryEntries().length" class="kv" style="margin-bottom: 16px">
        <div v-for="[k, v] in summaryEntries()" :key="k"><span>{{ k }}</span><b>{{ v }}</b></div>
      </div>
      <div class="trace-chain">
        <template v-for="(seg, idx) in SEGMENTS" :key="seg.title">
          <template v-if="segmentRows(seg).length">
            <div v-if="idx > 0" class="trace-arrow">↓</div>
            <div class="trace-node">
              <h3>{{ seg.title }}</h3>
              <div v-for="(row, i) in segmentRows(seg)" :key="i" style="padding: 6px 0; border-bottom: 1px dashed var(--line)">
                {{ cellText(row) }}
                <StatusTag v-if="pickStr(row, 'status', 'result')" :status="pickStr(row, 'status', 'result')" />
              </div>
            </div>
          </template>
        </template>
      </div>
      <p v-if="!SEGMENTS.some((s) => segmentRows(s).length) && !summaryEntries().length" class="muted">
        该批次暂无追溯链路数据
      </p>
    </template>

    <template v-if="recallRows !== null">
      <h2 style="margin-top: 22px">召回范围（受影响批次/去向）</h2>
      <div v-if="recallRows.length" class="table-wrap">
        <table class="grid">
          <thead><tr><th>批次</th><th>产品/门店</th><th>数量</th><th>状态</th></tr></thead>
          <tbody>
            <tr v-for="(row, i) in recallRows" :key="i" class="row-overload">
              <td>{{ pickStr(row, 'batchNo', 'affectedBatchNo') }}</td>
              <td>{{ pickStr(row, 'productName', 'storeName', 'customerName', 'destination') }}</td>
              <td>{{ pickStr(row, 'quantity', 'qty') || '—' }}</td>
              <td><StatusTag :status="pickStr(row, 'status')" /></td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="muted">无受影响的下游批次</p>
    </template>
  </div>
</template>
