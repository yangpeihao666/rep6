<script setup lang="ts">
// 状态徽标：文案/色调统一走 utils/format，未知枚举原样展示
import { computed } from 'vue'
import { statusText, statusTone } from '../utils/format'

const props = defineProps<{ status?: unknown }>()
const tone = computed(() => statusTone(props.status))
const text = computed(() => statusText(props.status))
</script>

<template>
  <span class="tag" :class="`tone-${tone}`">{{ text }}</span>
</template>
