<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { accountLoading, accountDialogOpen, customerToken, customerRequest } from '../account.js'
import { yuan } from '../catalog.js'
import RequestState from '../components/RequestState.vue'
import { useRequest } from '../useRequest.js'

const route = useRoute()
const labels = {
  PENDING_PAYMENT: '待付款', PAID: '待接单', PREPARING: '备餐中', DELIVERING: '配送中',
  DELIVERED: '已送达', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款',
}
const time = value => new Date(value).toLocaleString('zh-CN', { hour12: false })
const page = ref(1)
const busy = ref(false)
const notice = ref('')
const id = computed(() => route.params.id)
watch(customerToken, () => { page.value = 1 })
const context = computed(() => ({ token: customerToken.value, id: id.value, page: page.value }))
const { data, loading, error, retry } = useRequest(context, (input, signal) => {
  if (!input.token) return null
  if (input.id) return customerRequest('/orders/' + input.id, { signal })
  return customerRequest('/orders', { params: { page: input.page, size: 10 }, signal })
})
watch(context, () => { busy.value = false; notice.value = '' })

async function change(action) {
  if (busy.value) return
  const input = context.value
  busy.value = true
  notice.value = ''
  try {
    await customerRequest('/orders/' + input.id + '/' + action, { method: 'POST' })
    if (context.value === input) notice.value = action === 'pay' ? '模拟付款成功，等待商家接单。' : action === 'confirm' ? '已确认收餐，感谢惠顾。' : '订单已取消，库存已恢复。'
  } catch (failure) {
    if (context.value === input) notice.value = failure.status ? failure.message : '网络异常，请刷新确认订单状态。'
  } finally {
    if (context.value === input) {
      busy.value = false
      retry()
    }
  }
}
</script>

<template>
  <section class="orders">
    <div class="order-row">
      <h1>{{ id ? '订单详情' : '我的订单' }}</h1>
      <RouterLink v-if="id" class="nav-link" to="/orders">返回订单列表</RouterLink>
      <button v-else-if="customerToken" class="light-button" :disabled="loading" @click="retry">刷新</button>
    </div>
    <p v-if="accountLoading">正在恢复登录…</p>
    <button v-else-if="!customerToken" class="primary-button" @click="accountDialogOpen = true">登录查看订单</button>
    <RequestState v-else :loading="loading" :error="error" :empty="data?.total === 0"
      empty-message="还没有订单，去门店挑选喜欢的菜品吧。" @retry="retry">
      <template v-if="data && !id">
        <RouterLink v-for="order in data.items" :key="order.id" class="order-card" :to="'/orders/' + order.id">
          <div class="order-row"><strong>{{ order.storeName }}</strong><b>{{ labels[order.state] }}</b></div>
          <div class="order-row"><small>{{ time(order.createdAt) }}</small><strong>{{ yuan(order.totalFen) }} ›</strong></div>
        </RouterLink>
        <div v-if="data.total > data.size" class="order-row">
          <button class="light-button" :disabled="page <= 1" @click="page--">上一页</button>
          第 {{ page }} 页
          <button class="light-button" :disabled="page * data.size >= data.total" @click="page++">下一页</button>
        </div>
      </template>
      <template v-else-if="data">
        <p v-if="notice" role="status">{{ notice }}</p>
        <article class="order-card">
          <div class="order-row"><h2>{{ data.storeName }}</h2><b>{{ labels[data.state] }}</b></div>
          <small>订单号 {{ data.orderNo }}</small>
          <div v-for="item in data.items" :key="item.dishId" class="order-row">
            <span>{{ item.name }} × {{ item.quantity }}</span><span>{{ yuan(item.priceFen * item.quantity) }}</span>
          </div>
          <dl class="cart-totals">
            <div><dt>餐费</dt><dd>{{ yuan(data.subtotalFen) }}</dd></div>
            <div><dt>配送费</dt><dd>{{ yuan(data.deliveryFeeFen) }}</dd></div>
            <div><dt>合计</dt><dd>{{ yuan(data.totalFen) }}</dd></div>
          </dl>
          <template v-if="data.state === 'PENDING_PAYMENT'">
            <small>付款截止 {{ time(data.expiresAt) }}，模拟付款不会实际扣款。</small>
            <div class="order-row">
              <button class="light-button" :disabled="busy" @click="change('cancel')">取消订单</button>
              <button class="primary-button" :disabled="busy" @click="change('pay')">模拟付款 {{ yuan(data.totalFen) }}</button>
            </div>
          </template>
          <small v-for="payment in data.payments" :key="payment.paymentNo">{{ payment.kind === 'REFUND' ? '模拟退款' : '模拟付款' }} {{ yuan(payment.amountFen) }} · 流水 {{ payment.paymentNo }}</small>
          <button v-if="data.state === 'DELIVERED'" class="primary-button" :disabled="busy" @click="change('confirm')">确认已收到餐品</button>
        </article>
        <article class="order-card">
          <h3>收餐信息</h3>
          <p>{{ data.shipping.recipient }} · {{ data.shipping.phone }}</p>
          <p>{{ data.shipping.address }}</p>
          <p v-if="data.note">备注 · {{ data.note }}</p>
          <p v-if="data.delivery">配送员 {{ data.delivery.courierName }} · {{ data.delivery.courierPhone }}</p>
          <p v-if="data.rejectReason">拒单原因 · {{ data.rejectReason }}</p>
        </article>
        <article class="order-card">
          <h3>订单进度</h3>
          <div v-for="event in data.events" :key="event.state" class="order-row">
            <span>{{ labels[event.state] }}</span><small>{{ time(event.at) }}</small>
          </div>
        </article>
      </template>
    </RequestState>
  </section>
</template>
