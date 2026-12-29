<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { currentUser, roleRequest } from '../account.js'
import { yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'
const route = useRoute(), router = useRouter()
const id = computed(() => route.params.id)
const state = ref(''), orderNo = ref(''), page = ref(1)
const busy = ref(false), notice = ref('')
const delivery = reactive({ courierName: '', courierPhone: '' })
const reason = ref('')
const labels = { PENDING_PAYMENT: '待付款', PAID: '待接单', PREPARING: '备餐中', DELIVERING: '配送中', DELIVERED: '已送达', COMPLETED: '已完成', CANCELLED: '已取消', REFUNDED: '已退款' }
const context = computed(() => ({ user: currentUser.value?.id, id: id.value, state: state.value, orderNo: orderNo.value, page: page.value }))
watch([state, orderNo], () => { page.value = 1 })
watch(context, () => { notice.value = ''; busy.value = false; reason.value = ''; Object.assign(delivery, { courierName: '', courierPhone: '' }) })
const { data, loading, error, retry } = useRequest(context, async (c, signal) => {
  if (currentUser.value?.role !== 'MERCHANT') return null
  return roleRequest('/merchant/orders' + (c.id ? '/' + c.id : ''), { signal, params: c.id ? {} : { page: c.page, size: 10, state: c.state, orderNo: c.orderNo } })
})
async function change(action) {
  if (busy.value) return
  const input = context.value
  busy.value = true
  notice.value = ''
  try {
    await roleRequest('/merchant/orders/' + input.id + '/' + action, {
      method: 'POST', data: action === 'dispatch' ? { ...delivery } : action === 'reject' ? { reason: reason.value } : undefined,
    })
    if (input === context.value) { notice.value = '操作成功。'; retry() }
  } catch (e) { if (input === context.value) notice.value = e.message }
  finally { if (input === context.value) busy.value = false }
}
</script>
<template>
  <section v-if="currentUser?.role === 'MERCHANT'" class="workspace">
    <div class="order-row"><h1>{{ id ? '订单处理' : '本店订单' }}</h1>
      <RouterLink class="light-button" :to="id ? '/merchant/orders' : '/merchant'">{{ id ? '返回订单列表' : '返回菜品管理' }}</RouterLink></div>
    <div v-if="!id" class="toolbar"><input v-model.trim="orderNo" maxlength="40" placeholder="按完整订单号查询" aria-label="订单号">
      <select v-model="state" aria-label="订单状态"><option value="">全部状态</option><option v-for="(name, key) in labels" :key="key" :value="key">{{ name }}</option></select>
      <button class="light-button" :disabled="loading" @click="retry">刷新</button></div>
    <p v-if="notice" role="status">{{ notice }}</p>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <template v-if="data && !id">
        <div class="table-wrap"><table><thead><tr><th>下单时间</th><th>订单号</th><th>状态</th><th>金额</th><th>操作</th></tr></thead>
          <tbody><tr v-for="order in data.items" :key="order.id"><td>{{ new Date(order.createdAt).toLocaleString('zh-CN') }}</td>
            <td>{{ order.orderNo }}</td><td>{{ labels[order.state] }}</td><td>{{ yuan(order.totalFen) }}</td>
            <td><button class="light-button" @click="router.push('/merchant/orders/' + order.id)">查看处理</button></td></tr></tbody></table></div>
        <p v-if="!data.total">暂无匹配订单。</p>
        <div class="order-row"><button class="light-button" :disabled="page === 1" @click="page--">上一页</button>
          <span>第 {{ page }} 页 · 共 {{ data.total }} 单</span><button class="light-button" :disabled="page * 10 >= data.total" @click="page++">下一页</button></div>
      </template>
      <template v-else-if="data">
        <article class="order-card"><h2>{{ labels[data.state] }} · {{ yuan(data.totalFen) }}</h2><small>{{ data.orderNo }}</small>
          <div v-for="item in data.items" :key="item.dishId" class="order-row"><span>{{ item.name }} × {{ item.quantity }}</span><b>{{ yuan(item.priceFen * item.quantity) }}</b></div>
          <p>收餐人 {{ data.shipping.recipient }} · {{ data.shipping.phone }}</p><p>{{ data.shipping.address }}</p><p v-if="data.note">备注 · {{ data.note }}</p>
          <p v-if="data.delivery">配送员 {{ data.delivery.courierName }} · {{ data.delivery.courierPhone }}</p>
          <p v-if="data.rejectReason">拒单原因 · {{ data.rejectReason }}</p>
        </article>
        <div v-if="data.state === 'PAID'" class="order-card">
          <button class="primary-button" :disabled="busy" @click="change('accept')">确认接单，开始备餐</button>
          <form class="account-form" @submit.prevent="change('reject')"><label>拒单原因<input v-model.trim="reason" required maxlength="200" placeholder="拒单后将全额模拟退款"></label>
            <button class="light-button" :disabled="busy">拒单并退款</button></form>
        </div>
        <form v-if="data.state === 'PREPARING'" class="order-card account-form" @submit.prevent="change('dispatch')">
          <h3>登记配送</h3><label>配送员称呼<input v-model.trim="delivery.courierName" required maxlength="40"></label>
          <label>配送员电话<input v-model.trim="delivery.courierPhone" type="tel" required minlength="6" maxlength="24"></label>
          <button class="primary-button" :disabled="busy">出餐并开始配送</button>
        </form>
        <button v-if="data.state === 'DELIVERING'" class="primary-button" :disabled="busy" @click="change('deliver')">登记已送达</button>
        <article class="order-card"><h3>状态记录</h3><div v-for="event in data.events" :key="event.state" class="order-row">
          <span>{{ labels[event.state] }} {{ event.reason }}</span><small>{{ new Date(event.at).toLocaleString('zh-CN') }}</small></div></article>
      </template>
    </RequestState>
  </section>
  <p v-else class="request-state">请使用商家账号登录后处理本店订单。</p>
</template>
