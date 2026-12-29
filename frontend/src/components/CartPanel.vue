<script setup>
import { Minus, Plus, ShoppingBag, Trash2 } from '@lucide/vue'
import { computed, ref } from 'vue'
import { accountDialogOpen, accountLoading, currentUser } from '../account.js'
import CheckoutForm from './CheckoutForm.vue'
import { yuan } from '../catalog.js'
import RequestState from './RequestState.vue'

const props = defineProps({
  cart: Object,
  store: Object,
  loading: Boolean,
  error: String,
  mutationError: String,
  busy: Boolean,
})
defineEmits(['quantity', 'remove', 'retry'])
const excluded = ref([])
const selected = computed(() => props.cart.items.filter(line => line.available && !excluded.value.includes(line.dishId)))
const subtotal = computed(() => selected.value.reduce((sum, line) => sum + line.priceFen * line.quantity, 0))
</script>

<template>
  <aside class="cart-panel" aria-labelledby="cart-title" :aria-busy="loading || busy">
    <h2 id="cart-title"><ShoppingBag :size="21" /> 本店购物车</h2>
    <p v-if="accountLoading" class="muted" role="status">正在恢复登录…</p>
    <div v-else-if="!currentUser" class="cart-guest">
      <p class="muted">登录后可保存本店菜品。</p>
      <button class="primary-button" type="button" @click="accountDialogOpen = true">登录后加购</button>
    </div>
    <p v-else-if="currentUser.role !== 'CUSTOMER'" class="muted">请使用顾客账号加购。</p>
    <template v-else>
      <p v-if="mutationError" class="inline-error" role="alert">{{ mutationError }}</p>
      <RequestState :loading="loading && !cart" :error="error" @retry="$emit('retry')">
        <p v-if="cart && cart.items.length === 0" class="muted cart-empty">购物车还是空的。</p>
        <template v-else-if="cart">
          <ul class="cart-items">
            <li v-for="line in cart.items" :key="line.dishId" class="cart-line">
              <div>
                <label><input type="checkbox" :checked="line.available && !excluded.includes(line.dishId)"
                  :disabled="!line.available || loading || busy"
                  @change="$event.target.checked ? excluded = excluded.filter(id => id !== line.dishId) : excluded.push(line.dishId)">
                  <strong>{{ line.name }}</strong>
                </label>
                <p v-if="!line.available" class="inline-error">暂不可结算</p>
                <p v-else class="muted">{{ yuan(line.priceFen * line.quantity) }}</p>
              </div>
              <div class="quantity-controls">
                <button type="button" class="icon-button" :aria-label="`减少${line.name}份数`"
                  :disabled="busy || loading || line.quantity === 1 || !store.isOpen"
                  @click="$emit('quantity', line.dishId, line.quantity - 1)"><Minus :size="15" /></button>
                <span>{{ line.quantity }}</span>
                <button type="button" class="icon-button" :aria-label="`增加${line.name}份数`"
                  :disabled="busy || loading || !line.available || line.quantity === 99"
                  @click="$emit('quantity', line.dishId, line.quantity + 1)"><Plus :size="15" /></button>
                <button type="button" class="icon-button cart-remove" :aria-label="`移除${line.name}`"
                  :disabled="busy || loading" @click="$emit('remove', line.dishId)"><Trash2 :size="15" /></button>
              </div>
            </li>
          </ul>
          <dl class="cart-totals" aria-live="polite">
            <div><dt>餐费小计</dt><dd>{{ yuan(subtotal) }}</dd></div>
            <div><dt>配送费</dt><dd>{{ yuan(cart.deliveryFeeFen) }}</dd></div>
          </dl>
          <p v-if="store.isOpen && subtotal < cart.minOrderFen" class="muted">
            还差 {{ yuan(cart.minOrderFen - subtotal) }} 起送
          </p>
          <CheckoutForm v-if="selected.length && subtotal >= cart.minOrderFen"
            :cart="cart" :selected="selected" :subtotal="subtotal" :disabled="loading || busy" @refresh="$emit('retry')" />
        </template>
      </RequestState>
    </template>
  </aside>
</template>
