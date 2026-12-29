<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, ChevronRight, Plus, Search, Soup, X } from '@lucide/vue'
import { accountDialogOpen, accountLoading, currentUser, customerRequest, customerToken } from '../account.js'
import { getMenu, getStore, storeCover, yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import DishDialog from '../components/DishDialog.vue'
import CartPanel from '../components/CartPanel.vue'
import RequestState from '../components/RequestState.vue'

const route = useRoute()
const id = computed(() => route.params.storeId)
const selectedDish = ref(null)
const keyword = ref('')
const category = ref('')
const savingCart = ref(false)
const mutationError = ref('')

const cartRequest = computed(() => customerToken.value && id.value
  ? { storeId: id.value, token: customerToken.value }
  : null)
const { data: cart, loading: loadingCart, error: cartError, retry: refreshCart } = useRequest(
  cartRequest,
  (input, signal) => input ? customerRequest(`/carts/${input.storeId}`, { signal }) : null,
  { keepDataOnRetry: true },
)

const { data, loading, error, retry } = useRequest(id, async (storeId, signal) => {
  const store = await getStore(storeId, signal)
  const dishes = await getMenu(storeId, signal)
  return { store, dishes }
})
const cover = computed(() => storeCover(id.value))
const categories = computed(() => Array.from(new Set(data.value?.dishes.map((dish) => dish.category))))
const matches = computed(() => {
  const query = keyword.value.trim().toLowerCase()
  return (data.value?.dishes ?? []).filter((dish) => (
    (!category.value || dish.category === category.value)
    && (dish.name.toLowerCase().includes(query) || (dish.description ?? '').toLowerCase().includes(query))
  ))
})

watch(id, () => { keyword.value = ''; category.value = ''; selectedDish.value = null })
watch(cartRequest, () => { savingCart.value = false; mutationError.value = '' })

async function updateCart(dishId, quantity) {
  const cartContext = cartRequest.value
  if (!cartContext || savingCart.value || loadingCart.value) return
  savingCart.value = true
  mutationError.value = ''
  try {
    const options = quantity === 0
      ? { method: 'DELETE' }
      : { method: 'PUT', data: { quantity } }
    await customerRequest(`/carts/${cartContext.storeId}/items/${dishId}`, options)
    if (cartRequest.value === cartContext) refreshCart()
  } catch (error) {
    if (cartRequest.value === cartContext) {
      mutationError.value = error instanceof TypeError ? '购物车更新失败，请稍后重试。' : error.message
    }
  } finally {
    if (cartRequest.value === cartContext) savingCart.value = false
  }
}

function addDish(dishId) {
  if (!currentUser.value) {
    accountDialogOpen.value = true
    return
  }
  const quantity = cart.value?.items.find(line => line.dishId === dishId)?.quantity ?? 0
  updateCart(dishId, quantity + 1)
}

function canAdd(dish) {
  if (!data.value.store.isOpen || dish.stock === 0 || accountLoading.value) return false
  if (!currentUser.value) return true
  if (currentUser.value.role !== 'CUSTOMER' || !cart.value || cartError.value || savingCart.value || loadingCart.value) return false
  const currentQuantity = cart.value.items.find(line => line.dishId === dish.id)?.quantity ?? 0
  return currentQuantity < Math.min(99, dish.stock)
}
</script>

<template>
  <p class="breadcrumb">
    <RouterLink :to="{ name: 'stores' }"><ArrowLeft :size="17" /> 返回门店</RouterLink>
  </p>
  <RequestState :loading="loading" :error="error" @retry="retry">
    <section v-if="data" class="menu-hero" aria-labelledby="store-name">
      <div class="menu-hero-text">
        <span class="status" :class="{ 'status-closed': !data.store.isOpen }">
          <span aria-hidden="true"></span>{{ data.store.isOpen ? '营业中' : '休息中' }}
        </span>
        <h1 id="store-name">{{ data.store.name }}</h1>
        <p>{{ yuan(data.store.minOrderFen) }} 起送 <span class="meta-dot">·</span> 配送费 {{ yuan(data.store.deliveryFeeFen) }}</p>
      </div>
      <div class="menu-hero-photo">
        <img v-if="cover" :src="cover.url" :style="{ objectPosition: cover.position }" alt="" width="800" height="500">
        <Soup v-else :size="56" aria-hidden="true" />
      </div>
    </section>

    <div v-if="data" class="menu-layout">
      <section class="menu" aria-labelledby="menu-title">
        <div class="section-heading">
          <div>
            <h2 id="menu-title">菜单</h2>
            <p aria-live="polite">{{ matches.length }} 道菜品<span v-if="!data.store.isOpen"> · 门店休息中，可浏览菜单</span></p>
          </div>
          <div class="search menu-search" role="search" aria-label="搜索菜品">
            <Search :size="19" aria-hidden="true" />
            <input v-model="keyword" type="search" aria-label="菜品名称或描述" placeholder="搜索菜品">
            <button v-if="keyword" class="icon-button" aria-label="清除菜品搜索" type="button" @click="keyword = ''"><X :size="17" /></button>
          </div>
        </div>
        <div class="filter-tabs categories" role="group" aria-label="菜品分类">
          <button type="button" :aria-pressed="!category" @click="category = ''">全部</button>
          <button v-for="label in categories" :key="label" type="button"
            :aria-pressed="category === label" @click="category = label">{{ label }}</button>
        </div>

        <RequestState :empty="matches.length === 0" empty-message="没有符合条件的菜品，试试其他关键词或分类。">
          <ul class="dish-list">
            <li v-for="dish in matches" :key="dish.id" class="dish-with-add">
              <button class="dish-row" type="button" @click="selectedDish = dish.id">
                <span class="dish-info">
                  <span class="dish-name">{{ dish.name }}</span>
                  <span v-if="dish.description" class="dish-description">{{ dish.description }}</span>
                </span>
                <span v-if="dish.stock === 0" class="sold-out">已售罄</span>
                <span class="dish-price">{{ yuan(dish.priceFen) }}</span>
                <ChevronRight class="dish-arrow" :size="19" aria-hidden="true" />
              </button>
              <button v-if="data.store.isOpen && dish.stock > 0" type="button" class="icon-button dish-add"
                :disabled="!canAdd(dish)" :aria-label="`添加${dish.name}到购物车`" @click="addDish(dish.id)">
                <Plus :size="19" aria-hidden="true" />
              </button>
            </li>
          </ul>
        </RequestState>
      </section>
      <CartPanel :key="currentUser?.id + ':' + id" :cart="cart" :store="data.store" :loading="loadingCart" :error="cartError"
        :mutation-error="mutationError" :busy="savingCart" @retry="refreshCart" @quantity="updateCart"
        @remove="updateCart($event, 0)" />
    </div>
    <DishDialog v-if="data && selectedDish !== null" :dish-id="selectedDish" :store="data.store" @close="selectedDish = null" />
  </RequestState>
</template>
