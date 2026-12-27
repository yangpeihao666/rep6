<script setup lang="ts">
// 大按钮弹窗：车间戴手套操作，确认/取消按钮足够大；内容区由调用方 slot 填充表单
defineProps<{ title: string; confirmText?: string; danger?: boolean; busy?: boolean }>()
defineEmits<{ confirm: []; cancel: [] }>()
</script>

<template>
  <div class="dialog-mask" @click.self="$emit('cancel')">
    <div class="dialog" role="dialog" :aria-label="title">
      <h3>{{ title }}</h3>
      <div class="dialog-body"><slot /></div>
      <div class="dialog-actions">
        <button class="btn btn-xl" :disabled="busy" @click="$emit('cancel')">取消</button>
        <button
          class="btn btn-xl"
          :class="danger ? 'btn-danger' : 'btn-primary'"
          :disabled="busy"
          @click="$emit('confirm')"
        >
          {{ busy ? '处理中…' : confirmText || '确认' }}
        </button>
      </div>
    </div>
  </div>
</template>
