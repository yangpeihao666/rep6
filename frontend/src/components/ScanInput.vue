<script setup lang="ts">
/**
 * 扫码录入框（车间核心组件）：
 * 1) 扫码枪：键盘楔入模式，聚焦后扫码即逐字输入、回车触发 scan 事件（枪需配置回车后缀）；
 * 2) 手工输入：同样回车/点确认；
 * 3) 摄像头：BarcodeDetector 可用时显示「摄像头扫码」，不支持则不显示（降级不报错）。
 */
import { onBeforeUnmount, ref } from 'vue'
import { barcodeDetectorCtor, cameraScanSupported, cleanScanValue } from '../utils/scan'

const props = withDefaults(
  defineProps<{ placeholder?: string; autofocus?: boolean; confirmText?: string }>(),
  { placeholder: '扫码或输入后回车', autofocus: false, confirmText: '确认' },
)
const emit = defineEmits<{ scan: [value: string] }>()

const value = ref('')
const inputEl = ref<HTMLInputElement | null>(null)
const cameraOn = ref(false)
const cameraError = ref('')
const videoEl = ref<HTMLVideoElement | null>(null)
let stream: MediaStream | null = null
let raf = 0
const canCamera = cameraScanSupported()

function submit() {
  const v = cleanScanValue(value.value)
  if (!v) return
  emit('scan', v)
  value.value = ''
  inputEl.value?.focus()
}

async function startCamera() {
  cameraError.value = ''
  const Ctor = barcodeDetectorCtor()
  if (!Ctor) return
  try {
    stream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment' } })
    cameraOn.value = true
    // 等 video 挂载后绑流
    requestAnimationFrame(async () => {
      if (!videoEl.value || !stream) return
      videoEl.value.srcObject = stream
      await videoEl.value.play().catch(() => undefined)
      const detector = new Ctor({ formats: ['qr_code', 'code_128', 'ean_13', 'code_39'] })
      const tick = async () => {
        if (!cameraOn.value || !videoEl.value) return
        try {
          const codes = await detector.detect(videoEl.value)
          if (codes.length > 0) {
            const v = cleanScanValue(codes[0].rawValue)
            stopCamera()
            if (v) emit('scan', v)
            return
          }
        } catch {
          // 单帧识别失败忽略，继续下一帧
        }
        raf = requestAnimationFrame(tick)
      }
      raf = requestAnimationFrame(tick)
    })
  } catch {
    cameraError.value = '摄像头不可用，请用扫码枪或手工输入'
    stopCamera()
  }
}

function stopCamera() {
  cameraOn.value = false
  cancelAnimationFrame(raf)
  stream?.getTracks().forEach((t) => t.stop())
  stream = null
}

onBeforeUnmount(stopCamera)
defineExpose({ focus: () => inputEl.value?.focus() })
</script>

<template>
  <div class="scan-input">
    <input
      ref="inputEl"
      v-model="value"
      class="scan-field"
      :placeholder="props.placeholder"
      :autofocus="props.autofocus"
      autocomplete="off"
      @keyup.enter="submit"
    />
    <button class="btn btn-primary btn-xl" @click="submit">{{ props.confirmText }}</button>
    <button v-if="canCamera && !cameraOn" class="btn btn-xl" @click="startCamera">摄像头扫码</button>
    <button v-if="cameraOn" class="btn btn-danger btn-xl" @click="stopCamera">关闭摄像头</button>
  </div>
  <p v-if="cameraError" class="form-error">{{ cameraError }}</p>
  <video v-if="cameraOn" ref="videoEl" class="scan-video" playsinline muted />
</template>
