<script setup lang="ts">
/**
 * 生产计划（管理端）：列表筛选进 URL、按日期生成计划、手工新建、审批/下达、
 * 产能超载行标红。详情独立页 /plans/:id。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { planApi } from '../api/mes'
import type { Row } from '../api/types'
import { canWrite } from '../stores/auth'
import { dateText, isOverloaded, numText, pickNum, pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'
import ActionDialog from '../components/ActionDialog.vue'

const router = useRouter()
const filters = useQueryState({ status: '', date: '', keyword: '' })
const rows = ref<Row[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const busyId = ref<string>('')

const today = new Date().toISOString().slice(0, 10)
const genDate = ref(today)
const showCreate = ref(false)
const createForm = ref({ productCode: '', productName: '', quantity: 0, planDate: today, lineId: '' })

async function load() {
  loading.value = true
  error.value = ''
  try {
    const { rows: r } = await planApi.list({
      status: filters.status || undefined,
      date: filters.date || undefined,
      planDate: filters.date || undefined,
      keyword: filters.keyword || undefined,
    })
    rows.value = r
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function act(row: Row, action: 'approve' | 'release') {
  if (row.id === undefined) return
  busyId.value = `${row.id}-${action}`
  notice.value = ''
  try {
    if (action === 'approve') await planApi.approve(row.id)
    else await planApi.release(row.id)
    notice.value = action === 'approve' ? '计划已审批' : '计划已下达，已生成工单'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busyId.value = ''
  }
}

async function generate() {
  notice.value = ''
  try {
    await planApi.generate({ planDate: genDate.value, date: genDate.value })
    notice.value = `已按 ${genDate.value} 生成计划草稿，请核对产能后审批`
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '生成失败'
  }
}

async function create() {
  try {
    await planApi.create({
      productCode: createForm.value.productCode,
      productName: createForm.value.productName,
      quantity: createForm.value.quantity,
      plannedQty: createForm.value.quantity,
      planDate: createForm.value.planDate,
      lineId: createForm.value.lineId || undefined,
    })
    showCreate.value = false
    notice.value = '计划已创建'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '创建失败'
  }
}

function loadText(row: Row): string {
  const load = pickNum(row, 'loadRate', 'capacityLoadRate', 'utilization')
  if (load === undefined) return '—'
  return load <= 10 ? `${(load * 100).toFixed(0)}%` : `${load.toFixed(0)}%`
}
</script>

<template>
  <h1>生产计划</h1>
  <div class="card">
    <div class="toolbar">
      <label class="field"><span>状态</span>
        <select v-model="filters.status" @change="load">
          <option value="">全部</option>
          <option value="DRAFT">草稿</option>
          <option value="PENDING_APPROVAL">待审批</option>
          <option value="APPROVED">已审批</option>
          <option value="RELEASED">已下达</option>
          <option value="COMPLETED">已完成</option>
        </select>
      </label>
      <label class="field"><span>计划日期</span>
        <input v-model="filters.date" type="date" @change="load" />
      </label>
      <label class="field grow"><span>关键字（产品/计划号）</span>
        <input v-model="filters.keyword" placeholder="输入后点查询" @keyup.enter="load" />
      </label>
      <button class="btn btn-primary btn-lg" @click="load">查询</button>
    </div>
    <div v-if="canWrite()" class="toolbar">
      <label class="field"><span>生成日期</span>
        <input v-model="genDate" type="date" />
      </label>
      <button class="btn btn-success btn-lg" @click="generate">按需求生成计划</button>
      <button class="btn btn-lg" @click="showCreate = true">手工新建计划</button>
    </div>
    <p v-if="notice" class="form-ok">{{ notice }}</p>

    <StateBlock :loading="loading" :error="error" :empty="!rows.length" empty-text="暂无生产计划" @retry="load">
      <div class="table-wrap">
        <table class="grid">
          <thead>
            <tr><th>计划号</th><th>产品</th><th>计划量</th><th>产线</th><th>日期</th><th>产能负荷</th><th>状态</th><th>操作</th></tr>
          </thead>
          <tbody>
            <tr
              v-for="row in rows"
              :key="String(row.id)"
              class="row-link"
              :class="{ 'row-overload': isOverloaded(row) }"
              @click="router.push(`/plans/${row.id}`)"
            >
              <td>{{ pickStr(row, 'planNo', 'code', 'id') }}</td>
              <td>{{ pickStr(row, 'productName', 'productCode') }}</td>
              <td>{{ numText(pickNum(row, 'plannedQty', 'quantity', 'planQty', 'qty')) }}</td>
              <td>{{ pickStr(row, 'lineName', 'lineCode') || '—' }}</td>
              <td>{{ dateText(pickStr(row, 'planDate', 'productionDate', 'date')) }}</td>
              <td>
                {{ loadText(row) }}
                <span v-if="isOverloaded(row)" class="tag tag-overload">产能超载</span>
              </td>
              <td><StatusTag :status="pickStr(row, 'status')" /></td>
              <td @click.stop>
                <template v-if="canWrite()">
                  <button
                    v-if="['DRAFT', 'PENDING_APPROVAL', 'PENDING', 'GENERATED', ''].includes(pickStr(row, 'status').toUpperCase())"
                    class="btn" :disabled="busyId === `${row.id}-approve`" @click="act(row, 'approve')"
                  >审批</button>
                  <button
                    v-if="pickStr(row, 'status').toUpperCase() === 'APPROVED'"
                    class="btn btn-primary" :disabled="busyId === `${row.id}-release`" @click="act(row, 'release')"
                  >下达</button>
                </template>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>

  <ActionDialog v-if="showCreate" title="手工新建计划" confirm-text="创建" @cancel="showCreate = false" @confirm="create">
    <label class="field"><span>产品编码</span><input v-model="createForm.productCode" /></label>
    <label class="field"><span>产品名称</span><input v-model="createForm.productName" /></label>
    <label class="field"><span>计划量</span><input v-model.number="createForm.quantity" type="number" min="0" /></label>
    <label class="field"><span>计划日期</span><input v-model="createForm.planDate" type="date" /></label>
    <label class="field"><span>产线 ID（可选）</span><input v-model="createForm.lineId" /></label>
  </ActionDialog>
</template>
