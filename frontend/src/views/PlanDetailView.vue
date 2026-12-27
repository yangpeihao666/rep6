<script setup lang="ts">
// 计划详情独立页：基本信息 + 审批/下达（与列表同一接口）
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { planApi } from '../api/mes'
import type { Row } from '../api/types'
import { canWrite } from '../stores/auth'
import { dateText, isOverloaded, numText, pickNum, pickStr } from '../utils/format'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'

const route = useRoute()
const router = useRouter()
const id = String(route.params.id)
const row = ref<Row | null>(null)
const loading = ref(true)
const error = ref('')
const notice = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    row.value = await planApi.detail(id)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function act(action: 'approve' | 'release') {
  try {
    if (action === 'approve') await planApi.approve(id)
    else await planApi.release(id)
    notice.value = action === 'approve' ? '已审批' : '已下达，已生成工单'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  }
}
</script>

<template>
  <div class="topbar">
    <button class="btn btn-lg" @click="router.back()">← 返回</button>
    <h1 style="margin: 0">计划详情</h1>
  </div>
  <StateBlock :loading="loading" :error="error" @retry="load">
    <div v-if="row" class="card">
      <div class="kv">
        <div><span>计划号</span><b>{{ pickStr(row, 'planNo', 'code', 'id') }}</b></div>
        <div><span>产品</span><b>{{ pickStr(row, 'productName', 'productCode') }}</b></div>
        <div><span>计划量</span><b>{{ numText(pickNum(row, 'plannedQty', 'quantity', 'planQty')) }}</b></div>
        <div><span>产线</span><b>{{ pickStr(row, 'lineName', 'lineCode') || '—' }}</b></div>
        <div><span>计划日期</span><b>{{ dateText(pickStr(row, 'planDate', 'productionDate', 'date')) }}</b></div>
        <div><span>状态</span><StatusTag :status="pickStr(row, 'status')" /></div>
        <div v-if="isOverloaded(row)"><span>产能</span><span class="tag tag-overload">产能超载，请调整计划量或产线</span></div>
      </div>
      <p v-if="notice" class="form-ok">{{ notice }}</p>
      <div v-if="canWrite()" class="big-actions">
        <button class="btn btn-xl" @click="act('approve')">审批通过</button>
        <button class="btn btn-primary btn-xl" @click="act('release')">下达生成工单</button>
        <button class="btn btn-xl" @click="router.push(`/work-orders?planId=${id}`)">查看工单</button>
      </div>
    </div>
  </StateBlock>
</template>
