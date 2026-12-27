<script setup>
import { Soup, Store } from '@lucide/vue'
</script>

<template>
  <a class="skip-link" href="#main">跳到主要内容</a>
  <header class="header">
    <div class="shell header-inner">
      <RouterLink class="brand" :to="{ name: 'stores' }">
        <span class="brand-icon"><Soup :size="24" :stroke-width="2.2" /></span>
        <span>外卖系统</span>
      </RouterLink>
      <nav aria-label="主导航">
        <RouterLink class="nav-link" :to="{ name: 'stores' }">
          <Store :size="17" />
          <span>浏览门店</span>
        </RouterLink>
      </nav>
    </div>
  </header>
  <main id="main" class="shell main" tabindex="-1">
    <RouterView />
  </main>
  <footer class="shell footer">
    <span>外卖系统</span>
    <span>网络应用架构设计与开发课程实验</span>
  </footer>
</template>
