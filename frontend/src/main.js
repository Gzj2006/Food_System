import { createApp } from 'vue'
import { createRouter, createWebHistory } from 'vue-router'
import App from './App.vue'
import StoreDirectory from './views/StoreDirectory.vue'
import StoreMenu from './views/StoreMenu.vue'
import Orders from './views/Orders.vue'
import Merchant from './views/Merchant.vue'
import MerchantOrders from './views/MerchantOrders.vue'
import './style.css'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    { path: '/merchant/orders/:id(\\d+)?', component: MerchantOrders },
    { path: '/merchant', component: Merchant },
    { path: '/orders/:id(\\d+)?', name: 'orders', component: Orders },
    { path: '/', name: 'stores', component: StoreDirectory },
    { path: '/stores/:storeId(\\d+)', name: 'menu', component: StoreMenu },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
  scrollBehavior(to, from, saved) {
    return saved ?? (to.path !== from.path ? { top: 0 } : false)
  },
})

createApp(App).use(router).mount('#app')
