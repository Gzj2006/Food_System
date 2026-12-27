<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, ChevronLeft, ChevronRight, Search, Soup, X } from '@lucide/vue'
import { listStores, storeCover, yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'

const route = useRoute()
const router = useRouter()
const keyword = computed(() => typeof route.query.q === 'string' ? route.query.q : '')
const draft = ref(keyword.value)
const onlyOpen = computed(() => route.query.open === '1')
const page = computed(() => {
  const number = Number(route.query.page)
  return Number.isSafeInteger(number) && number > 0 ? number : 1
})
const pageSize = 9
const { data: stores, loading, error, retry } = useRequest(
  () => [keyword.value, onlyOpen.value, page.value],
  ([q, open, page], signal) => listStores({ q, isOpen: open ? true : undefined, page, size: pageSize }, signal),
)
const lastPage = computed(() => Math.max(1, Math.ceil((stores.value?.total ?? 0) / pageSize)))
watch(keyword, (value) => { draft.value = value })

function setFilters(q, open, page = 1) {
  return router.push({
    name: 'stores',
    query: { q: q || undefined, open: open ? '1' : undefined, page: page > 1 ? page : undefined },
  })
}
</script>

<template>
  <section class="hero" aria-labelledby="page-title">
    <div class="hero-photo"></div>
    <div class="hero-content">
      <h1 id="page-title">今天，吃点什么？</h1>
      <p>挑一家店，看看今天的菜单。</p>
      <form class="search hero-search" role="search" aria-label="搜索门店" @submit.prevent="setFilters(draft.trim(), onlyOpen)">
        <Search :size="21" aria-hidden="true" />
        <input v-model="draft" type="search" aria-label="门店名称" placeholder="搜索门店名称" maxlength="80">
        <button v-if="draft || keyword" class="icon-button clear-search" aria-label="清除门店搜索" type="button"
          @click="draft = ''; setFilters('', onlyOpen)">
          <X :size="17" />
        </button>
        <button class="primary-button" type="submit">搜索</button>
      </form>
    </div>
  </section>

  <section class="directory" aria-labelledby="stores-heading" :aria-busy="loading">
    <div class="section-heading">
      <div>
        <h2 id="stores-heading">{{ keyword ? '门店搜索结果' : '门店列表' }}</h2>
        <p v-if="stores" aria-live="polite">共 {{ stores.total }} 家门店<span v-if="keyword">，关键词「{{ keyword }}」</span></p>
      </div>
      <div class="filter-tabs" role="group" aria-label="营业状态">
        <button type="button" :aria-pressed="!onlyOpen" @click="setFilters(keyword, false)">全部门店</button>
        <button type="button" :aria-pressed="onlyOpen" @click="setFilters(keyword, true)">营业中</button>
      </div>
    </div>

    <RequestState :loading="loading" :error="error" :empty="!stores?.items.length"
      empty-message="没有符合条件的门店，试试其他关键词或营业状态。" @retry="retry">
      <div class="store-grid">
        <RouterLink v-for="store in stores.items" :key="store.id" class="store-card"
          :to="{ name: 'menu', params: { storeId: store.id } }">
          <div class="store-photo" :class="{ closed: !store.isOpen }">
            <img v-if="storeCover(store.id)" :src="storeCover(store.id).url"
              :style="{ objectPosition: storeCover(store.id).position }" alt="" width="800" height="500">
            <Soup v-else :size="44" aria-hidden="true" />
            <span class="status" :class="{ 'status-closed': !store.isOpen }">
              <span aria-hidden="true"></span>{{ store.isOpen ? '营业中' : '休息中' }}
            </span>
          </div>
          <div class="store-caption">
            <div>
              <h3>{{ store.name }}</h3>
              <p>{{ yuan(store.minOrderFen) }} 起送 <span class="meta-dot">·</span> 配送费 {{ yuan(store.deliveryFeeFen) }}</p>
            </div>
            <span class="store-arrow" aria-hidden="true"><ArrowRight :size="19" /></span>
          </div>
        </RouterLink>
      </div>
    </RequestState>

    <nav v-if="stores && (lastPage > 1 || page > 1)" class="pagination" aria-label="门店分页">
      <button class="icon-button" type="button" aria-label="上一页" :disabled="page === 1"
        @click="setFilters(keyword, onlyOpen, Math.min(page - 1, lastPage))"><ChevronLeft :size="18" /></button>
      <span>第 {{ page }} 页 / 共 {{ lastPage }} 页</span>
      <button class="icon-button" type="button" aria-label="下一页" :disabled="page >= lastPage"
        @click="setFilters(keyword, onlyOpen, page + 1)"><ChevronRight :size="18" /></button>
    </nav>
  </section>
</template>
