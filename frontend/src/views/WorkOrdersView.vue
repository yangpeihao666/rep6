<script setup lang="ts">
/**
 * 工单列表：车间端入口（操作员登录默认落地此页）。大卡片点选进执行页，
 * 筛选进 URL；扫工单号/批次号可直达（扫码枪兼容）。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { workOrderApi } from '../api/mes'
import type { Row } from '../api/types'
import { dateText, numText, pickNum, pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'
import ScanInput from '../components/ScanInput.vue'

const router = useRouter()
const filters = useQueryState({ status: '', keyword: '', planId: '' })
const rows = ref<Row[]>([])
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { rows: r } = await workOrderApi.list({
      status: filters.status || undefined,
      keyword: filters.keyword || undefined,
      planId: filters.planId || undefined,
    })
    rows.value = r
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

/** 扫码直达：扫到工单号/批次号先在当前列表匹配，匹配不到带关键字查询 */
function onScan(value: string) {
  const hit = rows.value.find(
    (r) => pickStr(r, 'workOrderNo', 'orderNo', 'code') === value || pickStr(r, 'batchNo') === value || String(r.id) === value,
  )
  if (hit?.id !== undefined) {
    router.push(`/work-orders/${hit.id}/execute`)
  } else {
    filters.keyword = value
    load()
  }
}
</script>

<template>
  <h1>生产工单</h1>
  <div class="card">
    <ScanInput placeholder="扫工单号 / 批次号直达执行" confirm-text="查找" @scan="onScan" />
    <div class="toolbar" style="margin-top: 14px">
      <label class="field"><span>状态</span>
        <select v-model="filters.status" @change="load">
          <option value="">全部</option>
          <option value="PENDING">待下达</option>
          <option value="RELEASED">已下达</option>
          <option value="FEEDING">投料中</option>
          <option value="IN_PROGRESS">生产中</option>
          <option value="PAUSED">已暂停</option>
          <option value="QUALITY_PENDING">待质检</option>
          <option value="COMPLETED">已完成</option>
          <option value="CLOSED">已关闭</option>
        </select>
      </label>
      <label class="field grow"><span>关键字</span>
        <input v-model="filters.keyword" placeholder="工单号/产品/批次" @keyup.enter="load" />
      </label>
      <button class="btn btn-primary btn-lg" @click="load">查询</button>
      <button class="btn btn-lg" @click="load">刷新</button>
    </div>

    <StateBlock :loading="loading" :error="error" :empty="!rows.length" empty-text="暂无工单" @retry="load">
      <div class="table-wrap">
        <table class="grid">
          <thead>
            <tr><th>工单号</th><th>产品</th><th>批次</th><th>计划量</th><th>产线</th><th>计划日期</th><th>状态</th><th></th></tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="String(row.id)" class="row-link" @click="router.push(`/work-orders/${row.id}/execute`)">
              <td><b>{{ pickStr(row, 'workOrderNo', 'orderNo', 'code', 'id') }}</b></td>
              <td>{{ pickStr(row, 'productName', 'productCode') }}</td>
              <td>{{ pickStr(row, 'batchNo') || '—' }}</td>
              <td>{{ numText(pickNum(row, 'plannedQty', 'quantity', 'planQty')) }}</td>
              <td>{{ pickStr(row, 'lineName', 'lineCode') || '—' }}</td>
              <td>{{ dateText(pickStr(row, 'planDate', 'productionDate', 'date')) }}</td>
              <td><StatusTag :status="pickStr(row, 'status')" /></td>
              <td><button class="btn btn-primary btn-lg">进入执行</button></td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>
</template>
