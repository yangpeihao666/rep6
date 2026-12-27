<script setup lang="ts">
/**
 * 报表（管理端）：成本差异 / OEE / 班组产量。tab 与日期范围进 URL。
 * 后端返回结构防御性渲染：数组→表格（列取首行键），对象→指标卡 + 内嵌数组表。
 */
import { onMounted, ref, watch } from 'vue'
import { reportApi } from '../api/mes'
import { normalizeList } from '../api/client'
import type { Row } from '../api/types'
import { numText, percentText } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'

const TABS = [
  { key: 'cost', label: '成本差异' },
  { key: 'oee', label: 'OEE' },
  { key: 'team', label: '班组产量' },
] as const

const today = new Date().toISOString().slice(0, 10)
const filters = useQueryState({ tab: 'cost', from: today, to: today })
const rows = ref<Row[]>([])
const summary = ref<Array<[string, string]>>([])
const loading = ref(true)
const error = ref('')

const COLUMN_LABELS: Record<string, string> = {
  date: '日期', lineName: '产线', productName: '产品', teamName: '班组', shiftName: '班次',
  plannedCost: '计划成本', actualCost: '实际成本', costDiff: '成本差异', diffRate: '差异率',
  availability: '时间开动率', performance: '性能开动率', qualityRate: '合格率', oee: 'OEE',
  output: '产量', goodQty: '良品', defectiveQty: '不良品', yieldRate: '良品率',
  plannedQty: '计划量', completionRate: '完成率',
}
const RATE_KEYS = new Set(['diffRate', 'availability', 'performance', 'qualityRate', 'oee', 'yieldRate', 'completionRate'])

function columns(): string[] {
  if (!rows.value.length) return []
  return Object.keys(rows.value[0]).filter((k) => typeof rows.value[0][k] !== 'object')
}

function cell(row: Row, key: string): string {
  const v = row[key]
  if (v === undefined || v === null || v === '') return '—'
  if (RATE_KEYS.has(key) && typeof v === 'number') return percentText(v)
  if (typeof v === 'number') return numText(v, 2)
  return String(v)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const query = { from: filters.from, to: filters.to, startDate: filters.from, endDate: filters.to }
    const data =
      filters.tab === 'oee' ? await reportApi.oee(query)
      : filters.tab === 'team' ? await reportApi.team(query)
      : await reportApi.cost(query)
    rows.value = normalizeList<Row>(data).rows
    summary.value =
      data && typeof data === 'object' && !Array.isArray(data)
        ? Object.entries(data as Record<string, unknown>)
            .filter(([, v]) => typeof v === 'number' || typeof v === 'string')
            .map(([k, v]) => [COLUMN_LABELS[k] ?? k, typeof v === 'number' && RATE_KEYS.has(k) ? percentText(v) : String(v)])
        : []
  } catch (e) {
    error.value = e instanceof Error ? e.message : '报表加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)
watch(() => filters.tab, load)
</script>

<template>
  <h1>生产报表</h1>
  <div class="toolbar">
    <button
      v-for="t in TABS" :key="t.key"
      class="btn btn-lg" :class="{ 'btn-primary': filters.tab === t.key }"
      @click="filters.tab = t.key"
    >{{ t.label }}</button>
  </div>
  <div class="card">
    <div class="toolbar">
      <label class="field"><span>开始日期</span><input v-model="filters.from" type="date" /></label>
      <label class="field"><span>结束日期</span><input v-model="filters.to" type="date" /></label>
      <button class="btn btn-primary btn-lg" @click="load">查询</button>
    </div>

    <div v-if="summary.length" class="kpi-grid" style="margin-bottom: 16px">
      <div v-for="[k, v] in summary" :key="k" class="kpi">
        <div class="kpi-num" style="font-size: 30px">{{ v }}</div>
        <div class="kpi-label">{{ k }}</div>
      </div>
    </div>

    <StateBlock :loading="loading" :error="error" :empty="!rows.length && !summary.length" empty-text="该时段暂无报表数据" @retry="load">
      <div v-if="rows.length" class="table-wrap">
        <table class="grid">
          <thead><tr><th v-for="c in columns()" :key="c">{{ COLUMN_LABELS[c] ?? c }}</th></tr></thead>
          <tbody>
            <tr v-for="(row, i) in rows" :key="i">
              <td v-for="c in columns()" :key="c">{{ cell(row, c) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>
</template>
