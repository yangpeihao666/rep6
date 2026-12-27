<script setup lang="ts">
/**
 * 主数据（管理端）：产线 / 工作站 / 设备 / 班次 / 工艺路线（含工序步骤与 SOP、CCP 限值）。
 * tab 进 URL（?tab=equipment 可从工作台直达）；新增/编辑弹窗表单，工艺路线带步骤编辑器。
 */
import { onMounted, ref, watch } from 'vue'
import { masterApi, type MasterKind } from '../api/mes'
import type { ProcessStep, Row } from '../api/types'
import { canWrite } from '../stores/auth'
import { pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'
import ActionDialog from '../components/ActionDialog.vue'

const TABS: Array<{ kind: MasterKind; label: string }> = [
  { kind: 'lines', label: '产线' },
  { kind: 'workstations', label: '工作站' },
  { kind: 'equipment', label: '设备' },
  { kind: 'shifts', label: '班次' },
  { kind: 'processes', label: '工艺路线' },
]
// 各主数据表单字段（key 与后端字段对齐点）
const FIELDS: Record<MasterKind, Array<{ key: string; label: string; type?: string }>> = {
  lines: [
    { key: 'code', label: '产线编码' }, { key: 'name', label: '产线名称' },
    { key: 'dailyCapacity', label: '日产能', type: 'number' }, { key: 'status', label: '状态(ENABLED/DISABLED)' },
  ],
  workstations: [
    { key: 'code', label: '工作站编码' }, { key: 'name', label: '工作站名称' },
    { key: 'lineId', label: '所属产线 ID' }, { key: 'status', label: '状态(ENABLED/DISABLED)' },
  ],
  equipment: [
    { key: 'code', label: '设备编码' }, { key: 'name', label: '设备名称' },
    { key: 'lineId', label: '所属产线 ID' }, { key: 'nextMaintenanceDate', label: '下次保养日期', type: 'date' },
    { key: 'status', label: '状态(NORMAL/MAINTENANCE)' },
  ],
  shifts: [
    { key: 'code', label: '班次编码' }, { key: 'name', label: '班次名称' },
    { key: 'startTime', label: '开始时间', type: 'time' }, { key: 'endTime', label: '结束时间', type: 'time' },
  ],
  processes: [
    { key: 'code', label: '工艺编码' }, { key: 'name', label: '工艺名称' },
    { key: 'productCode', label: '适用产品编码' }, { key: 'status', label: '状态(ENABLED/DISABLED)' },
  ],
}

const filters = useQueryState({ tab: 'lines' })
const rows = ref<Row[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const editing = ref<Row | null>(null)
const showForm = ref(false)
const form = ref<Record<string, string>>({})
const steps = ref<Array<Record<string, string>>>([])

function kind(): MasterKind {
  return (TABS.some((t) => t.kind === filters.tab) ? filters.tab : 'lines') as MasterKind
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    rows.value = (await masterApi.list(kind())).rows
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)
watch(() => filters.tab, load)

function openCreate() {
  editing.value = null
  form.value = {}
  steps.value = [{ stepName: '', sop: '', isCcp: '', ccpName: '', ccpMin: '', ccpMax: '', unit: '' }]
  showForm.value = true
}

function openEdit(row: Row) {
  editing.value = row
  form.value = {}
  for (const f of FIELDS[kind()]) form.value[f.key] = pickStr(row, f.key)
  const rawSteps = (row.steps as ProcessStep[] | undefined) ?? []
  steps.value = rawSteps.length
    ? rawSteps.map((s) => ({
        stepName: pickStr(s as Row, 'stepName', 'name'),
        sop: s.sop ?? '',
        isCcp: s.isCcp || s.ccp ? 'true' : '',
        ccpName: s.ccpName ?? '',
        ccpMin: s.ccpMin !== undefined ? String(s.ccpMin) : s.minValue !== undefined ? String(s.minValue) : '',
        ccpMax: s.ccpMax !== undefined ? String(s.ccpMax) : s.maxValue !== undefined ? String(s.maxValue) : '',
        unit: s.unit ?? '',
      }))
    : [{ stepName: '', sop: '', isCcp: '', ccpName: '', ccpMin: '', ccpMax: '', unit: '' }]
  showForm.value = true
}

async function submit() {
  const body: Record<string, unknown> = {}
  for (const f of FIELDS[kind()]) {
    const v = form.value[f.key]?.trim()
    if (v) body[f.key] = f.type === 'number' ? Number(v) : v
  }
  if (kind() === 'processes') {
    body.steps = steps.value
      .filter((s) => s.stepName.trim())
      .map((s, i) => ({
        seq: i + 1,
        stepName: s.stepName,
        sop: s.sop || undefined,
        isCcp: s.isCcp === 'true',
        ccpName: s.ccpName || undefined,
        ccpMin: s.ccpMin === '' ? undefined : Number(s.ccpMin),
        ccpMax: s.ccpMax === '' ? undefined : Number(s.ccpMax),
        unit: s.unit || undefined,
      }))
  }
  try {
    if (editing.value?.id !== undefined) await masterApi.update(kind(), editing.value.id, body)
    else await masterApi.create(kind(), body)
    showForm.value = false
    notice.value = '已保存'
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败'
  }
}
</script>

<template>
  <h1>主数据</h1>
  <div class="toolbar">
    <button
      v-for="t in TABS" :key="t.kind"
      class="btn btn-lg" :class="{ 'btn-primary': kind() === t.kind }"
      @click="filters.tab = t.kind"
    >{{ t.label }}</button>
    <span style="flex: 1" />
    <button v-if="canWrite()" class="btn btn-success btn-lg" @click="openCreate">新增</button>
  </div>
  <p v-if="notice" class="form-ok">{{ notice }}</p>

  <div class="card">
    <StateBlock :loading="loading" :error="error" :empty="!rows.length" empty-text="暂无数据" @retry="load">
      <div class="table-wrap">
        <table class="grid">
          <thead>
            <tr>
              <th v-for="f in FIELDS[kind()]" :key="f.key">{{ f.label }}</th>
              <th v-if="kind() === 'processes'">工序步骤</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in rows" :key="String(row.id)">
              <td v-for="f in FIELDS[kind()]" :key="f.key">
                <StatusTag v-if="f.key === 'status'" :status="pickStr(row, 'status')" />
                <template v-else>{{ pickStr(row, f.key) || '—' }}</template>
              </td>
              <td v-if="kind() === 'processes'">
                <div v-for="(s, i) in ((row.steps as ProcessStep[]) ?? [])" :key="i" class="small">
                  {{ s.seq ?? i + 1 }}. {{ pickStr(s as Row, 'stepName', 'name') }}
                  <span v-if="s.isCcp || s.ccp || s.ccpName" class="ccp-badge">CCP</span>
                  <span v-if="s.sop" class="muted">SOP：{{ s.sop }}</span>
                </div>
                <span v-if="!((row.steps as unknown[]) ?? []).length" class="muted">未配置步骤</span>
              </td>
              <td><button v-if="canWrite()" class="btn" @click="openEdit(row)">编辑</button></td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>

  <ActionDialog
    v-if="showForm"
    :title="`${editing ? '编辑' : '新增'}${TABS.find((t) => t.kind === kind())?.label}`"
    confirm-text="保存"
    @cancel="showForm = false"
    @confirm="submit"
  >
    <label v-for="f in FIELDS[kind()]" :key="f.key" class="field">
      <span>{{ f.label }}</span>
      <input v-model="form[f.key]" :type="f.type || 'text'" />
    </label>
    <template v-if="kind() === 'processes'">
      <h3>工序步骤（含 SOP / CCP 限值）</h3>
      <div v-for="(s, i) in steps" :key="i" class="step-card" style="margin-bottom: 12px">
        <label class="field"><span>步骤 {{ i + 1 }} 名称</span><input v-model="s.stepName" /></label>
        <label class="field"><span>SOP</span><textarea v-model="s.sop" rows="2" placeholder="标准作业要求" /></label>
        <label class="field"><span>是否 CCP</span>
          <select v-model="s.isCcp"><option value="">否</option><option value="true">是（关键控制点）</option></select>
        </label>
        <template v-if="s.isCcp === 'true'">
          <label class="field"><span>CCP 名称</span><input v-model="s.ccpName" placeholder="如 中心温度" /></label>
          <div class="qty-row">
            <label class="field"><span>下限</span><input v-model="s.ccpMin" type="number" step="any" /></label>
            <label class="field"><span>上限</span><input v-model="s.ccpMax" type="number" step="any" /></label>
            <label class="field"><span>单位</span><input v-model="s.unit" placeholder="℃" /></label>
          </div>
        </template>
        <button class="btn" @click="steps.splice(i, 1)">删除此步骤</button>
      </div>
      <button class="btn btn-lg btn-block" @click="steps.push({ stepName: '', sop: '', isCcp: '', ccpName: '', ccpMin: '', ccpMax: '', unit: '' })">
        + 添加步骤
      </button>
    </template>
  </ActionDialog>
</template>
