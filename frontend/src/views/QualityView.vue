<script setup lang="ts">
/**
 * 质检判定：待检列表大按钮合格/不合格（不合格须填原因），下方留样登记与台账。
 * 筛选进 URL；判定后刷新列表。
 */
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { qualityApi } from '../api/mes'
import type { Row } from '../api/types'
import { canWrite, hasRole } from '../stores/auth'
import { dateText, pickStr } from '../utils/format'
import { useQueryState } from '../utils/urlState'
import StateBlock from '../components/StateBlock.vue'
import StatusTag from '../components/StatusTag.vue'
import ActionDialog from '../components/ActionDialog.vue'
import ScanInput from '../components/ScanInput.vue'

const router = useRouter()
const filters = useQueryState({ status: '', keyword: '' })
const rows = ref<Row[]>([])
const samples = ref<Row[]>([])
const loading = ref(true)
const error = ref('')
const notice = ref('')
const judgeTarget = ref<{ row: Row; result: 'PASS' | 'FAIL' } | null>(null)
const judgeRemark = ref('')
const judgeDisposition = ref<'REWORK' | 'SCRAP'>('REWORK')
const sampleForm = ref({ batchNo: '', sampleQty: null as number | null, storageLocation: '', expiryDate: '' })

const canJudge = () => canWrite() && hasRole('QUALITY', 'PRODUCTION_MANAGER')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [q, s] = await Promise.all([
      qualityApi.list({ status: filters.status || undefined, keyword: filters.keyword || undefined }),
      qualityApi.samples().catch(() => ({ rows: [] as Row[], total: 0 })),
    ])
    rows.value = q.rows
    samples.value = s.rows
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    loading.value = false
  }
}
onMounted(load)

async function submitJudge() {
  if (!judgeTarget.value || judgeTarget.value.row.id === undefined) return
  if (judgeTarget.value.result === 'FAIL' && !judgeRemark.value.trim()) {
    error.value = '判定不合格必须填写原因'
    return
  }
  try {
    await qualityApi.judge(
      judgeTarget.value.row.id,
      judgeTarget.value.result,
      judgeRemark.value,
      judgeTarget.value.result === 'FAIL' ? judgeDisposition.value : undefined,
    )
    notice.value = judgeTarget.value.result === 'PASS' ? '已判定合格' : '已判定不合格'
    judgeTarget.value = null
    judgeRemark.value = ''
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '判定失败'
  }
}

async function submitSample() {
  if (!sampleForm.value.batchNo) {
    error.value = '请扫码或填写留样批次号'
    return
  }
  try {
    await qualityApi.createSample({
      batchNo: sampleForm.value.batchNo,
      sampleQty: sampleForm.value.sampleQty ?? undefined,
      quantity: sampleForm.value.sampleQty ?? undefined,
      storageLocation: sampleForm.value.storageLocation || undefined,
      expiryDate: sampleForm.value.expiryDate || undefined,
    })
    notice.value = `留样已登记：${sampleForm.value.batchNo}`
    sampleForm.value = { batchNo: '', sampleQty: null, storageLocation: '', expiryDate: '' }
    await load()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '留样登记失败'
  }
}
</script>

<template>
  <h1>质检判定</h1>
  <div class="card">
    <div class="toolbar">
      <label class="field"><span>状态</span>
        <select v-model="filters.status" @change="load">
          <option value="">全部</option>
          <option value="PENDING">待判定</option>
          <option value="PASS">合格</option>
          <option value="FAIL">不合格</option>
        </select>
      </label>
      <label class="field grow"><span>关键字（批次/工单/产品）</span>
        <input v-model="filters.keyword" @keyup.enter="load" />
      </label>
      <button class="btn btn-primary btn-lg" @click="load">查询</button>
    </div>
    <p v-if="notice" class="form-ok">{{ notice }}</p>
    <p v-if="error" class="form-error">{{ error }}</p>

    <StateBlock :loading="loading" :error="''" :empty="!rows.length" empty-text="暂无质检单" @retry="load">
      <div class="table-wrap">
        <table class="grid">
          <thead><tr><th>质检单</th><th>批次</th><th>产品/工单</th><th>送检时间</th><th>状态/结果</th><th>判定</th></tr></thead>
          <tbody>
            <tr v-for="row in rows" :key="String(row.id)">
              <td>{{ pickStr(row, 'qualityNo', 'code', 'id') }}</td>
              <td>
                <a href="#" @click.prevent="router.push(`/trace?batchNo=${encodeURIComponent(pickStr(row, 'batchNo'))}`)">
                  {{ pickStr(row, 'batchNo') || '—' }}
                </a>
              </td>
              <td>{{ pickStr(row, 'productName', 'workOrderNo') || '—' }}</td>
              <td>{{ dateText(pickStr(row, 'createdAt', 'submitTime')) }}</td>
              <td><StatusTag :status="pickStr(row, 'result', 'status')" /></td>
              <td>
                <template v-if="canJudge() && ['PENDING', 'PENDING_JUDGE', ''].includes(pickStr(row, 'result', 'status').toUpperCase())">
                  <button class="btn btn-success btn-lg" @click="judgeTarget = { row, result: 'PASS' }">合格</button>
                  <button class="btn btn-danger btn-lg" style="margin-left: 8px" @click="judgeTarget = { row, result: 'FAIL' }">不合格</button>
                </template>
                <span v-else class="muted">{{ pickStr(row, 'remark') }}</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </StateBlock>
  </div>

  <div class="card">
    <h2>留样登记</h2>
    <template v-if="canWrite()">
      <ScanInput placeholder="扫成品批次码登记留样" confirm-text="锁定批次" @scan="(v) => (sampleForm.batchNo = v)" />
      <div class="qty-row" style="margin-top: 12px">
        <label class="field"><span>批次号</span><input v-model="sampleForm.batchNo" /></label>
        <label class="field"><span>留样数量</span><input v-model.number="sampleForm.sampleQty" type="number" min="0" /></label>
        <label class="field"><span>存放位置</span><input v-model="sampleForm.storageLocation" placeholder="如 留样柜A-3" /></label>
        <label class="field"><span>留样到期</span><input v-model="sampleForm.expiryDate" type="date" /></label>
      </div>
      <button class="btn btn-primary btn-xl btn-block" @click="submitSample">登记留样</button>
    </template>
    <div v-if="samples.length" class="table-wrap" style="margin-top: 14px">
      <table class="grid">
        <thead><tr><th>批次</th><th>数量</th><th>存放位置</th><th>到期</th><th>登记时间</th></tr></thead>
        <tbody>
          <tr v-for="(s, i) in samples" :key="i">
            <td>{{ pickStr(s, 'batchNo') }}</td>
            <td>{{ pickStr(s, 'sampleQty', 'quantity') || '—' }}</td>
            <td>{{ pickStr(s, 'storageLocation', 'location') || '—' }}</td>
            <td>{{ dateText(pickStr(s, 'expiryDate', 'expireDate')) }}</td>
            <td>{{ dateText(pickStr(s, 'createdAt')) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <p v-else class="muted">暂无留样记录</p>
  </div>

  <ActionDialog
    v-if="judgeTarget"
    :title="judgeTarget.result === 'PASS' ? '判定合格' : '判定不合格'"
    :confirm-text="judgeTarget.result === 'PASS' ? '确认合格' : '确认不合格'"
    :danger="judgeTarget.result === 'FAIL'"
    @cancel="judgeTarget = null"
    @confirm="submitJudge"
  >
    <p>批次：<b>{{ pickStr(judgeTarget.row, 'batchNo') }}</b></p>
    <label v-if="judgeTarget.result === 'FAIL'" class="field"><span>处置方式</span>
      <select v-model="judgeDisposition">
        <option value="REWORK">返工</option>
        <option value="SCRAP">报废</option>
      </select>
    </label>
    <label class="field"><span>{{ judgeTarget.result === 'FAIL' ? '不合格原因（必填）' : '备注' }}</span>
      <textarea v-model="judgeRemark" rows="3" />
    </label>
  </ActionDialog>
</template>
