<script setup lang="ts">
/**
 * 工单执行（车间端核心页，平板大按钮流程）：
 * 下达 → 投料扫码 → 开始加工 → 工序逐道报工（CCP 实测录入、超限红闪）→
 * 送质检 → 完工登记产出（良品率即时算）→ 关闭；暂停/恢复/取消随时可用。
 * 所有状态以后端详情为准，每步操作后重新拉取详情，不做本地乐观状态。
 */
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { workOrderApi } from '../api/mes'
import type { ProcessStep, Row, WorkOrderDetail } from '../api/types'
import { canWrite, hasRole } from '../stores/auth'
import { dateText, judgeCcp, numText, percentText, pickNum, pickStr, yieldRate } from '../utils/format'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'
import ScanInput from '../components/ScanInput.vue'
import ActionDialog from '../components/ActionDialog.vue'

const route = useRoute()
const router = useRouter()
const id = String(route.params.id)

const detail = ref<WorkOrderDetail | null>(null)
const loading = ref(true)
const error = ref('')
const notice = ref('')
const busy = ref('')

// 投料：扫到批次后填数量确认
const feedingBatch = ref('')
const feedingQty = ref<number | null>(null)
const feedingMaterial = ref('')

// 工序 CCP 实测值（按 stepId 存）
const measured = ref<Record<string, string>>({})

// 产出登记
const goodQty = ref<number | null>(null)
const defectiveQty = ref<number | null>(null)
const liveYield = computed(() => yieldRate(goodQty.value ?? 0, defectiveQty.value ?? 0))

// 暂停/取消原因弹窗
const reasonDialog = ref<'' | 'pause' | 'cancel'>('')
const reason = ref('')

const status = computed(() => pickStr(detail.value ?? {}, 'status').toUpperCase())
const operations = computed<ProcessStep[]>(() => detail.value?.operations ?? [])
const feedings = computed<Row[]>(() => detail.value?.feedings ?? [])
const outputs = computed<Row[]>(() => detail.value?.outputs ?? [])
const editable = computed(() => canWrite() && hasRole('OPERATOR', 'PRODUCTION_MANAGER'))

async function load() {
  loading.value = true
  error.value = ''
  try {
    detail.value = await workOrderApi.detail(id)
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function run(key: string, fn: () => Promise<unknown>, okText: string) {
  busy.value = key
  notice.value = ''
  error.value = ''
  try {
    await fn()
    notice.value = okText
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '操作失败'
  } finally {
    busy.value = ''
  }
}

function onFeedingScan(value: string) {
  feedingBatch.value = value
  notice.value = `已扫原料批次 ${value}，请填投料数量后确认`
}

async function submitFeeding() {
  if (!feedingBatch.value || !feedingQty.value) {
    error.value = '请先扫原料批次码并填写投料数量'
    return
  }
  await run(
    'feeding',
    () =>
      workOrderApi.feeding(id, {
        batchNo: feedingBatch.value,
        materialCode: feedingMaterial.value || undefined,
        quantity: feedingQty.value as number,
      }),
    `投料完成：批次 ${feedingBatch.value} × ${feedingQty.value}`,
  )
  feedingBatch.value = ''
  feedingQty.value = null
  feedingMaterial.value = ''
}

function stepKey(step: ProcessStep): string {
  return String(step.stepId ?? step.id ?? step.seq ?? '')
}
function stepStatus(step: ProcessStep): string {
  return pickStr(step as Row, 'status').toUpperCase()
}
function isCcp(step: ProcessStep): boolean {
  return step.isCcp === true || step.ccp === true || !!step.ccpName ||
    step.ccpMin !== undefined || step.ccpMax !== undefined || step.minValue !== undefined || step.maxValue !== undefined
}
function ccpMin(step: ProcessStep): number | undefined {
  return step.ccpMin ?? step.minValue
}
function ccpMax(step: ProcessStep): number | undefined {
  return step.ccpMax ?? step.maxValue
}
function ccpVerdict(step: ProcessStep) {
  const raw = measured.value[stepKey(step)]
  const value = raw === '' || raw === undefined ? null : Number(raw)
  return judgeCcp(value, ccpMin(step), ccpMax(step))
}

async function completeStep(step: ProcessStep) {
  const sid = step.stepId ?? step.id
  if (sid === undefined) return
  const verdict = ccpVerdict(step)
  if (isCcp(step) && verdict.state === 'unknown' && !verdict.ok) {
    error.value = 'CCP 工序必须录入实测值后才能报工'
    return
  }
  const raw = measured.value[stepKey(step)]
  await run(
    `step-${sid}`,
    () =>
      workOrderApi.operationComplete(id, sid, {
        measuredValue: raw === '' || raw === undefined ? undefined : Number(raw),
      }),
    verdict.ok ? '工序报工完成' : '工序已报工，CCP 超限已上报，请等待质检处置',
  )
}

async function submitComplete() {
  if (goodQty.value === null) {
    error.value = '请填写良品数量'
    return
  }
  await run(
    'complete',
    () => workOrderApi.complete(id, goodQty.value as number, defectiveQty.value ?? 0),
    `完工登记完成，良品率 ${percentText(liveYield.value)}`,
  )
}

async function submitReason() {
  const action = reasonDialog.value
  reasonDialog.value = ''
  if (action === 'pause') await run('pause', () => workOrderApi.pause(id, reason.value), '工单已暂停')
  if (action === 'cancel') await run('cancel', () => workOrderApi.cancel(id, reason.value), '工单已取消')
  reason.value = ''
}
</script>

<template>
  <div class="topbar">
    <button class="btn btn-lg" @click="router.push('/work-orders')">← 工单列表</button>
    <h1 style="margin: 0">工单执行</h1>
    <span class="spacer" />
    <button class="btn btn-lg" @click="load">刷新</button>
  </div>

  <StateBlock :loading="loading && !detail" :error="error && !detail ? error : ''" @retry="load">
    <template v-if="detail">
      <div class="card">
        <div class="kv">
          <div><span>工单号</span><b>{{ pickStr(detail, 'workOrderNo', 'orderNo', 'code', 'id') }}</b></div>
          <div><span>产品</span><b>{{ pickStr(detail, 'productName', 'productCode') }}</b></div>
          <div><span>成品批次</span><b>{{ pickStr(detail, 'batchNo') || '—' }}</b></div>
          <div><span>计划量</span><b>{{ numText(pickNum(detail, 'plannedQty', 'quantity', 'planQty')) }}</b></div>
          <div><span>产线</span><b>{{ pickStr(detail, 'lineName', 'lineCode') || '—' }}</b></div>
          <div><span>状态</span><StatusTag :status="status" /></div>
        </div>
        <p v-if="notice" class="form-ok">{{ notice }}</p>
        <p v-if="error" class="form-error">{{ error }}</p>

        <!-- 工单级大按钮：按状态显隐，顺序即车间流程 -->
        <div v-if="editable" class="big-actions">
          <button v-if="['PENDING', 'PLANNED', 'DRAFT', ''].includes(status)" class="btn btn-primary btn-xl" :disabled="!!busy" @click="run('release', () => workOrderApi.release(id), '工单已下达')">
            ① 下达工单
          </button>
          <button v-if="['RELEASED', 'FEEDING'].includes(status)" class="btn btn-primary btn-xl" :disabled="!!busy" @click="run('start', () => workOrderApi.startProcessing(id), '已开始加工')">
            开始加工
          </button>
          <button v-if="['IN_PROGRESS', 'PROCESSING'].includes(status)" class="btn btn-warn btn-xl" :disabled="!!busy" @click="reasonDialog = 'pause'">
            暂停
          </button>
          <button v-if="status === 'PAUSED'" class="btn btn-success btn-xl" :disabled="!!busy" @click="run('resume', () => workOrderApi.resume(id), '工单已恢复')">
            恢复生产
          </button>
          <button v-if="['IN_PROGRESS', 'PROCESSING'].includes(status)" class="btn btn-xl" :disabled="!!busy" @click="run('submit-quality', () => workOrderApi.submitQuality(id), '已送质检')">
            送质检
          </button>
          <button v-if="['COMPLETED', 'FINISHED'].includes(status)" class="btn btn-xl" :disabled="!!busy" @click="run('close', () => workOrderApi.close(id), '工单已关闭')">
            关闭工单
          </button>
          <button v-if="!['COMPLETED', 'CLOSED', 'CANCELLED'].includes(status)" class="btn btn-danger btn-xl" :disabled="!!busy" @click="reasonDialog = 'cancel'">
            取消工单
          </button>
        </div>
      </div>

      <!-- 投料扫码 -->
      <div class="card">
        <h2>投料（扫原料批次码）</h2>
        <template v-if="editable">
          <ScanInput placeholder="扫原料批次码" confirm-text="锁定批次" @scan="onFeedingScan" />
          <div class="qty-row" style="margin-top: 12px">
            <label class="field"><span>原料批次</span><input v-model="feedingBatch" placeholder="扫码后自动填入" /></label>
            <label class="field"><span>物料编码（可选）</span><input v-model="feedingMaterial" /></label>
            <label class="field"><span>投料数量</span><input v-model.number="feedingQty" type="number" min="0" inputmode="decimal" /></label>
          </div>
          <button class="btn btn-success btn-xl btn-block" :disabled="busy === 'feeding'" @click="submitFeeding">
            确认投料
          </button>
        </template>
        <div v-if="feedings.length" class="table-wrap" style="margin-top: 14px">
          <table class="grid">
            <thead><tr><th>原料批次</th><th>物料</th><th>数量</th><th>投料人</th><th>时间</th></tr></thead>
            <tbody>
              <tr v-for="(f, i) in feedings" :key="i">
                <td>{{ pickStr(f, 'batchNo', 'materialBatchNo') }}</td>
                <td>{{ pickStr(f, 'materialName', 'materialCode') }}</td>
                <td>{{ numText(pickNum(f, 'quantity', 'qty'), 2) }}</td>
                <td>{{ pickStr(f, 'operatorName', 'operator', 'createdBy') || '—' }}</td>
                <td>{{ dateText(pickStr(f, 'createdAt', 'feedingTime', 'time')) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="muted">暂无投料记录</p>
      </div>

      <!-- 工序报工 + CCP -->
      <div class="card">
        <h2>工序报工</h2>
        <div v-if="operations.length" class="step-list">
          <div
            v-for="step in operations"
            :key="stepKey(step)"
            class="step-card"
            :class="{
              'step-running': ['RUNNING', 'IN_PROGRESS'].includes(stepStatus(step)),
              'step-done': ['DONE', 'COMPLETED', 'FINISHED'].includes(stepStatus(step)),
              'ccp-alarm': isCcp(step) && !ccpVerdict(step).ok && ccpVerdict(step).state !== 'unknown',
            }"
          >
            <div class="step-head">
              <span class="step-name">{{ step.seq ?? '' }}. {{ pickStr(step as Row, 'stepName', 'name') }}</span>
              <span v-if="isCcp(step)" class="ccp-badge">CCP{{ step.ccpName ? ` · ${step.ccpName}` : '' }}</span>
              <StatusTag :status="stepStatus(step)" />
              <span v-if="isCcp(step)" class="muted">
                控制限：{{ ccpMin(step) ?? '—' }} ~ {{ ccpMax(step) ?? '—' }} {{ step.unit || '' }}
              </span>
            </div>
            <div v-if="step.sop" class="sop-text">SOP：{{ step.sop }}</div>

            <template v-if="editable && !['DONE', 'COMPLETED', 'FINISHED'].includes(stepStatus(step))">
              <div v-if="isCcp(step)" style="margin-top: 12px">
                <label class="field"><span>CCP 实测值{{ step.unit ? `（${step.unit}）` : '' }}</span>
                  <input
                    v-model="measured[stepKey(step)]"
                    type="number" step="any" inputmode="decimal"
                    placeholder="录入实测值，超限立即红闪"
                    style="min-height: 72px; font-size: 28px; font-weight: 700; text-align: center"
                  />
                </label>
                <p v-if="ccpVerdict(step).state === 'in'" class="ccp-ok-text">✓ {{ ccpVerdict(step).text }}</p>
                <p v-else-if="ccpVerdict(step).state === 'over' || ccpVerdict(step).state === 'under'" class="ccp-alarm-text">
                  ⚠ CCP 超限：{{ ccpVerdict(step).text }}，请停线确认并通知质检
                </p>
              </div>
              <div class="big-actions">
                <button
                  v-if="!['RUNNING', 'IN_PROGRESS'].includes(stepStatus(step))"
                  class="btn btn-primary btn-xl" :disabled="!!busy"
                  @click="run(`step-start-${stepKey(step)}`, () => workOrderApi.operationStart(id, step.stepId ?? step.id ?? ''), '工序已开工')"
                >开工</button>
                <button class="btn btn-success btn-xl" :disabled="!!busy" @click="completeStep(step)">报工完成</button>
              </div>
            </template>
            <p v-else-if="pickNum(step as Row, 'measuredValue') !== undefined" class="muted" style="margin-top: 8px">
              实测值：{{ pickNum(step as Row, 'measuredValue') }} {{ step.unit || '' }}
            </p>
          </div>
        </div>
        <p v-else class="muted">暂无工序（下达后按工艺路线生成）</p>
      </div>

      <!-- 产出登记 -->
      <div class="card">
        <h2>产出登记</h2>
        <template v-if="editable">
          <div class="qty-row">
            <label class="field"><span>良品数量</span><input v-model.number="goodQty" type="number" min="0" inputmode="numeric" /></label>
            <label class="field"><span>不良品数量</span><input v-model.number="defectiveQty" type="number" min="0" inputmode="numeric" /></label>
            <div class="field" style="flex: 1; min-width: 160px">
              <span style="display: block; margin-bottom: 6px; font-weight: 600">良品率</span>
              <div class="yield-big">{{ percentText(liveYield) }}</div>
            </div>
          </div>
          <button class="btn btn-success btn-xl btn-block" :disabled="busy === 'complete'" @click="submitComplete">
            完工登记
          </button>
        </template>
        <div v-if="outputs.length" class="table-wrap" style="margin-top: 14px">
          <table class="grid">
            <thead><tr><th>成品批次</th><th>良品</th><th>不良品</th><th>良品率</th><th>时间</th></tr></thead>
            <tbody>
              <tr v-for="(o, i) in outputs" :key="i">
                <td>{{ pickStr(o, 'batchNo') || '—' }}</td>
                <td>{{ numText(pickNum(o, 'goodQty', 'goodQuantity')) }}</td>
                <td>{{ numText(pickNum(o, 'defectiveQty', 'defectiveQuantity')) }}</td>
                <td>{{ percentText(yieldRate(pickNum(o, 'goodQty', 'goodQuantity') ?? 0, pickNum(o, 'defectiveQty', 'defectiveQuantity') ?? 0)) }}</td>
                <td>{{ dateText(pickStr(o, 'createdAt', 'time')) }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </StateBlock>

  <ActionDialog
    v-if="reasonDialog"
    :title="reasonDialog === 'pause' ? '暂停工单' : '取消工单'"
    :confirm-text="reasonDialog === 'pause' ? '确认暂停' : '确认取消'"
    :danger="reasonDialog === 'cancel'"
    @cancel="reasonDialog = ''"
    @confirm="submitReason"
  >
    <label class="field"><span>原因</span><textarea v-model="reason" rows="3" placeholder="填写原因（设备故障/缺料/计划变更…）" /></label>
  </ActionDialog>
</template>
