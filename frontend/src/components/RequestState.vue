<script setup>
import { CircleAlert, LoaderCircle, SearchX } from '@lucide/vue'

defineProps({
  loading: Boolean,
  error: String,
  empty: Boolean,
  emptyMessage: { type: String, default: '暂无结果' },
})
defineEmits(['retry'])
</script>

<template>
  <div v-if="loading" class="request-state" role="status">
    <LoaderCircle class="spinner" :size="24" />
    正在加载…
  </div>
  <div v-else-if="error" class="request-state" role="alert">
    <CircleAlert :size="24" />
    <p>{{ error }}</p>
    <button class="light-button" type="button" @click="$emit('retry')">重试</button>
  </div>
  <div v-else-if="empty" class="request-state" role="status">
    <SearchX :size="24" />
    <p>{{ emptyMessage }}</p>
  </div>
  <slot v-else />
</template>
