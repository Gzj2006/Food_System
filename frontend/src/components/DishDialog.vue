<script setup>
import { onMounted, ref } from 'vue'
import { X } from '@lucide/vue'
import { getDish, yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import RequestState from './RequestState.vue'

const props = defineProps({ dishId: Number, store: Object })
defineEmits(['close'])
const dialog = ref(null)
const { data: dish, loading, error, retry } = useRequest(() => props.dishId, getDish)

onMounted(() => dialog.value.showModal())
</script>

<template>
  <dialog ref="dialog" class="dish-dialog" aria-labelledby="dish-title" @close="$emit('close')">
    <div class="dialog-header">
      <h2 id="dish-title">{{ dish?.name ?? '菜品详情' }}</h2>
      <button class="icon-button" type="button" aria-label="关闭菜品详情" autofocus @click="dialog.close()">
        <X :size="20" />
      </button>
    </div>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <p v-if="dish?.description" class="dialog-description">{{ dish.description }}</p>
      <dl v-if="dish" class="dish-facts">
        <div><dt>分类</dt><dd>{{ dish.category }}</dd></div>
        <div><dt>单价</dt><dd class="dish-price">{{ yuan(dish.priceFen) }}</dd></div>
        <div><dt>供应状态</dt><dd>{{ !store.isOpen ? '门店休息中' : dish.stock === 0 ? '已售罄' : '供应中' }}</dd></div>
      </dl>
    </RequestState>
  </dialog>
</template>
