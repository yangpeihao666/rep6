<script setup lang="ts">
// 列表/详情三态：加载中 / 错误（可重试）/ 空数据，车间平板上字要大、按钮要大
defineProps<{ loading?: boolean; error?: string; empty?: boolean; emptyText?: string }>()
defineEmits<{ retry: [] }>()
</script>

<template>
  <div v-if="loading" class="state-block">加载中…</div>
  <div v-else-if="error" class="state-block state-error">
    <p>{{ error }}</p>
    <button class="btn btn-primary btn-lg" @click="$emit('retry')">重试</button>
  </div>
  <div v-else-if="empty" class="state-block">{{ emptyText || '暂无数据' }}</div>
  <slot v-else />
</template>
