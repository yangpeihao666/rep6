<script setup lang="ts">
// 工作台：管理端总览（待审批计划/在制工单/待质检/CCP 报警/设备到期/今日产出/良品率），卡片可点直达
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { dashboardApi } from '../api/mes'
import type { Dashboard } from '../api/types'
import { numText, percentText } from '../utils/format'
import StateBlock from '../components/StateBlock.vue'

const router = useRouter()
const data = ref<Dashboard | null>(null)
const loading = ref(true)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    data.value = await dashboardApi.get()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)
</script>

<template>
  <h1>工作台</h1>
  <StateBlock :loading="loading" :error="error" @retry="load">
    <div v-if="data" class="kpi-grid">
      <div class="kpi" :class="{ 'kpi-warn': (data.pendingPlans ?? 0) > 0 }" @click="router.push('/plans')">
        <div class="kpi-num">{{ numText(data.pendingPlans) }}</div>
        <div class="kpi-label">待审批计划</div>
      </div>
      <div class="kpi" @click="router.push('/work-orders')">
        <div class="kpi-num">{{ numText(data.activeWorkOrders) }}</div>
        <div class="kpi-label">在制工单</div>
      </div>
      <div class="kpi" :class="{ 'kpi-warn': (data.qualityPending ?? 0) > 0 }" @click="router.push('/quality')">
        <div class="kpi-num">{{ numText(data.qualityPending) }}</div>
        <div class="kpi-label">待质检</div>
      </div>
      <div class="kpi" :class="{ 'kpi-alert': (data.ccpAlarms ?? 0) > 0 }" @click="router.push('/work-orders')">
        <div class="kpi-num">{{ numText(data.ccpAlarms) }}</div>
        <div class="kpi-label">CCP 报警（今日）</div>
      </div>
      <div class="kpi" :class="{ 'kpi-warn': (data.equipmentDue ?? 0) > 0 }" @click="router.push('/master?tab=equipment')">
        <div class="kpi-num">{{ numText(data.equipmentDue) }}</div>
        <div class="kpi-label">设备保养/校验到期</div>
      </div>
      <div class="kpi">
        <div class="kpi-num">{{ numText(data.todayOutput) }}</div>
        <div class="kpi-label">今日产出</div>
      </div>
      <div class="kpi">
        <div class="kpi-num">{{ percentText(data.yieldRate) }}</div>
        <div class="kpi-label">今日良品率</div>
      </div>
    </div>
    <p class="muted small" style="margin-top: 16px">点卡片直达对应列表；车间操作员登录后默认直达工单页。</p>
  </StateBlock>
</template>
