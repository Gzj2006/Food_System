<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { customerRequest, customerToken } from '../account.js'
import { yuan } from '../catalog.js'

const props = defineProps({ cart: Object, selected: Array, subtotal: Number, disabled: Boolean })
const emit = defineEmits(['refresh'])
const router = useRouter()
const shipping = reactive({ recipient: '', phone: '', address: '' })
const note = ref('')
const submitting = ref(false)
const error = ref('')
let previousBody
let requestKey

async function submit() {
  if (submitting.value || props.disabled) return
  const token = customerToken.value
  const data = {
    storeId: props.cart.storeId,
    items: props.selected.map(({ dishId, quantity, priceFen }) => ({ dishId, quantity, priceFen })),
    deliveryFeeFen: props.cart.deliveryFeeFen,
    shipping, note: note.value,
  }
  const body = JSON.stringify(data)
  if (body !== previousBody) {
    requestKey = Array.from(crypto.getRandomValues(new Uint32Array(4)), n => n.toString(16).padStart(8, '0')).join('')
    previousBody = body
  }
  submitting.value = true
  error.value = ''
  try {
    const order = await customerRequest('/orders', { method: 'POST', data, requestKey })
    if (token === customerToken.value) await router.push('/orders/' + order.id)
  } catch (failure) {
    error.value = failure.status ? failure.message : '未收到结果，可原样重试或查看我的订单。'
    if (failure.status === 409) emit('refresh')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <form class="account-form checkout" @submit.prevent="submit">
    <h3>收餐信息</h3>
    <label>收餐人<input v-model.trim="shipping.recipient" required maxlength="40" autocomplete="name"></label>
    <label>联系电话<input v-model.trim="shipping.phone" type="tel" required pattern="[0-9+\(\) \-]{6,24}"
      title="请输入 6 至 24 位联系电话" autocomplete="tel"></label>
    <label>配送地址<input v-model.trim="shipping.address" required maxlength="200" placeholder="楼栋、门牌或取餐点"></label>
    <label>备注（选填）<input v-model.trim="note" maxlength="200" placeholder="例如少辣、不需要餐具"></label>
    <p v-if="error" role="alert" class="inline-error">{{ error }}</p>
    <button class="primary-button" :disabled="submitting || disabled">
      {{ submitting ? '正在提交…' : '提交订单 · ' + yuan(subtotal + cart.deliveryFeeFen) }}
    </button>
  </form>
</template>
