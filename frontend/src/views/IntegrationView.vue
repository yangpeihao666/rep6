<script setup lang="ts">
/**
 * 集成异常与模拟事件：与订货/ERP/财务的事件往来异常台账（可重试），
 * 模拟事件用于联调期自造入站事件验证消费链（生产环境应由后端开关控制）。
 */
import { onMounted, ref } from 'vue'
import { integrationApi } from '../api/mes'
import type { Row } from '../api/types'
import { dateText, pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'

const filters = useQueryState({ status: '' })
const rows = ref<Row[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const retrying = ref<string>('')

const sim = ref({ eventType: 'ORDER_DEMAND', batchNo: '', payload: '{\n  "remark": "联调模拟"\n}' })

async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = (await integrationApi.exceptions({ status: filters.status || undefined })).rows
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function retry(row: Row) {
  if (row.id === undefined) return
  retrying.value = String(row.id)
  try {
    await integrationApi.retry(row.id)
    notice.value = '已提交重试'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '重试失败'
  } finally {
    retrying.value = ''
  }
}

async function simulate() {
  error.value = ''
  notice.value = ''
  let payload: unknown = sim.value.payload
  try {
    payload = JSON.parse(sim.value.payload)
  } catch {
    error.value = 'payload 不是合法 JSON'
    return
  }
  try {
    await integrationApi.simulate({
      eventType: sim.value.eventType,
      batchNo: sim.value.batchNo || undefined,
      payload,
    })
    notice.value = `模拟事件 ${sim.value.eventType} 已发送`
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '模拟发送失败'
  }
}
</script>

<template>
  <h1>集成异常</h1>
  <div class="card">
    <div class="toolbar">
      <label class="field"><span>状态</span>
        <select v-model="filters.status" @change="load">
          <option value="">全部</option>
          <option value="PENDING">待处理</option>
          <option value="FAILED">失败</option>
          <option value="RETRYING">重试中</option>
          <option value="SUCCESS">成功</option>
          <option value="DEAD">已放弃</option>
        </select>
      </label>
      <button class="btn btn-primary btn-lg" @click="load">查询</button>
    </div>
    <p v-if="notice" class="form-ok">{{ notice }}</p>
    <p v-if="error" class="form-error">{{ error }}</p>

    <StateBlock :loading="loading" :error="''" :empty="!rows.length" empty-text="暂无集成异常" @retry="load">
      <div class="table-wrap">
        <table class="grid">
          <thead><tr><th>事件类型</th><th>来源/目标</th><th>业务键</th><th>错误信息</th><th>重试次数</th><th>时间</th><th>状态</th><th></th></tr></thead>
          <tbody>
            <tr v-for="row in rows" :key="String(row.id)">
              <td>{{ pickStr(row, 'eventType', 'type') }}</td>
              <td>{{ pickStr(row, 'sourceSystem', 'source') }} → {{ pickStr(row, 'targetSystem', 'target') }}</td>
              <td>{{ pickStr(row, 'businessKey', 'batchNo', 'bizKey') || '—' }}</td>
              <td class="small">{{ pickStr(row, 'errorMessage', 'error', 'message') }}</td>
              <td>{{ pickStr(row, 'retryCount', 'retries') || '0' }}</td>
              <td>{{ dateText(pickStr(row, 'createdAt', 'updatedAt')) }}</td>
              <td><StatusTag :status="pickStr(row, 'status')" /></td>
              <td>
                <button
                  v-if="['FAILED', 'PENDING', 'DEAD'].includes(pickStr(row, 'status').toUpperCase())"
                  class="btn btn-primary" :disabled="retrying === String(row.id)" @click="retry(row)"
                >重试</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>

  <div class="card">
    <h2>模拟集成事件（联调）</h2>
    <div class="qty-row">
      <label class="field"><span>事件类型</span>
        <select v-model="sim.eventType">
          <option value="ORDER_DEMAND">订货需求 ORDER_DEMAND</option>
          <option value="MATERIAL_ISSUE">原料出库 MATERIAL_ISSUE</option>
          <option value="PRODUCT_INBOUND">成品入库 PRODUCT_INBOUND</option>
          <option value="COST_SETTLEMENT">成本结转 COST_SETTLEMENT</option>
        </select>
      </label>
      <label class="field"><span>批次号（可选）</span><input v-model="sim.batchNo" /></label>
    </div>
    <label class="field"><span>payload（JSON）</span>
      <textarea v-model="sim.payload" rows="5" style="font-family: monospace; font-size: 15px" />
    </label>
    <button class="btn btn-warn btn-xl btn-block" @click="simulate">发送模拟事件</button>
    <p class="muted small">仅联调使用；生产环境请由后端关闭模拟入口。</p>
  </div>
</template>
