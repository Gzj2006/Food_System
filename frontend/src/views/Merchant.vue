<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { currentUser, roleRequest } from '../account.js'
import { yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'
const tab = ref('menu')
const q = ref('')
const page = ref(1)
const status = ref('')
const context = computed(() => ({ user: currentUser.value?.id, page: page.value, q: q.value, status: status.value }))
const { data, loading, error, retry } = useRequest(context, async (c, signal) => {
  if (currentUser.value?.role !== 'MERCHANT') return null
  const [store, dishes] = await Promise.all([
    roleRequest('/merchant/store', { signal }),
    roleRequest('/merchant/dishes', { params: { page: c.page, size: 10, q: c.q, status: c.status }, signal }),
  ])
  return { store, dishes }
})
const editing = ref(null)
const saving = ref(false)
const notice = ref('')
const form = reactive({})
const settings = reactive({})
watch(data, value => { if (value) Object.assign(settings, value.store) })
watch([q, status], () => { page.value = 1 })
function edit(dish) {
  notice.value = ''
  editing.value = dish?.id ?? 0
  Object.keys(form).forEach(k => delete form[k])
  Object.assign(form, dish ? {
    name: dish.name, category: dish.category, priceFen: dish.priceFen, stock: dish.stock,
    status: dish.status, description: dish.description, version: dish.version,
  } : { name: '', category: '主食', priceFen: 1800, stock: 20, status: 'ON_SALE', description: '' })
}
async function mutate(fn) {
  if (saving.value) return
  const user = currentUser.value?.id
  saving.value = true
  notice.value = ''
  try {
    await fn()
    if (currentUser.value?.id === user) { editing.value = null; notice.value = '已保存。'; retry() }
  } catch (e) { if (currentUser.value?.id === user) notice.value = e.message }
  finally { saving.value = false }
}
function saveDish() {
  return mutate(() => roleRequest('/merchant/dishes' + (editing.value ? '/' + editing.value : ''),
    { method: editing.value ? 'PATCH' : 'POST', data: { ...form } }))
}
function saveStore() {
  const { name, isOpen, minOrderFen, deliveryFeeFen, version } = settings
  return mutate(() => roleRequest('/merchant/store', { method: 'PATCH', data: { name, isOpen, minOrderFen, deliveryFeeFen, version } }))
}
</script>

<template>
  <section v-if="currentUser?.role === 'MERCHANT'" class="workspace">
    <div class="order-row"><div><p class="muted">商家工作台</p><h1>{{ data?.store.name || '本店经营' }}</h1></div>
      <div class="toolbar"><RouterLink class="light-button" to="/merchant/reports">销售报表</RouterLink><RouterLink class="light-button" to="/merchant/orders">处理订单 →</RouterLink></div></div>
    <div class="workspace-tabs"><button class="light-button" @click="tab = 'menu'">菜品管理</button>
      <button class="light-button" @click="tab = 'settings'">营业设置</button></div>
    <p v-if="notice" role="status">{{ notice }}</p>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <template v-if="data">
        <form v-if="tab === 'settings'" class="order-card account-form" @submit.prevent="saveStore">
          <label>门店名称<input v-model.trim="settings.name" required maxlength="60"></label>
          <label><span><input v-model="settings.isOpen" type="checkbox"> 营业中</span></label>
          <label>起送价（分）<input v-model.number="settings.minOrderFen" type="number" min="0" max="100000000" required></label>
          <label>配送费（分）<input v-model.number="settings.deliveryFeeFen" type="number" min="0" max="100000000" required></label>
          <button class="primary-button" :disabled="saving">保存营业设置</button>
        </form>
        <template v-else>
          <div class="toolbar"><input v-model.trim="q" aria-label="搜索本店菜品" placeholder="搜索本店菜品" maxlength="80">
            <select v-model="status" aria-label="菜品状态"><option value="">全部状态</option><option value="ON_SALE">已上架</option><option value="OFF_SALE">已下架</option></select>
            <button class="primary-button" @click="edit(null)">新增菜品</button></div>
          <form v-if="editing !== null" class="order-card account-form" @submit.prevent="saveDish">
            <h2>{{ editing ? '编辑菜品' : '新增菜品' }}</h2>
            <div class="form-grid">
              <label>菜名<input v-model.trim="form.name" required maxlength="80"></label>
              <label>分类<input v-model.trim="form.category" required maxlength="40"></label>
              <label>单价（分）<input v-model.number="form.priceFen" type="number" min="1" max="100000000" required></label>
              <label>当前可售库存<input v-model.number="form.stock" type="number" min="0" max="1000000" required></label>
              <label>状态<select v-model="form.status"><option value="ON_SALE">上架</option><option value="OFF_SALE">下架</option></select></label>
            </div>
            <label>介绍<textarea v-model.trim="form.description" maxlength="500"></textarea></label>
            <div class="toolbar"><button class="primary-button" :disabled="saving">保存菜品</button>
              <button type="button" class="light-button" :disabled="saving" @click="editing = null">关闭编辑</button></div>
          </form>
          <div class="table-wrap"><table><thead><tr><th>菜品 / 分类</th><th>单价</th><th>库存</th><th>状态</th><th>操作</th></tr></thead>
            <tbody><tr v-for="dish in data.dishes.items" :key="dish.id">
              <td>{{ dish.name }}<small class="block muted">{{ dish.category }}</small></td><td>{{ yuan(dish.priceFen) }}</td><td>{{ dish.stock }}</td><td>{{ dish.status === 'ON_SALE' ? '已上架' : '已下架' }}</td>
              <td><button class="light-button" @click="edit(dish)">编辑</button>
                <button class="light-button" :disabled="saving" @click="mutate(() => roleRequest('/merchant/dishes/' + dish.id, { method: 'DELETE' }))">删除</button></td>
            </tr></tbody></table></div>
          <p v-if="!data.dishes.total">暂无菜品。</p>
          <div class="order-row"><button class="light-button" :disabled="page === 1" @click="page--">上一页</button>
            <span>第 {{ page }} 页 · 共 {{ data.dishes.total }} 道</span>
            <button class="light-button" :disabled="page * 10 >= data.dishes.total" @click="page++">下一页</button></div>
        </template>
      </template>
    </RequestState>
  </section>
  <p v-else class="request-state">请使用商家账号登录后访问工作台。</p>
</template>
