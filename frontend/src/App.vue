<script setup>
import { onMounted, ref } from 'vue'
import { Soup, Store, UserRound } from '@lucide/vue'
import { accountDialogOpen, accountLoading, accountNotice, canRetryAccount, currentUser, restoreAccount, signOut } from './account.js'
import AccountDialog from './components/AccountDialog.vue'

const signingOut = ref(false)

onMounted(restoreAccount)

async function logout() {
  signingOut.value = true
  accountNotice.value = ''
  try {
    await signOut()
  } catch {
    accountNotice.value = '注销失败，请重试。'
  } finally {
    signingOut.value = false
  }
}
</script>

<template>
  <a class="skip-link" href="#main">跳到主要内容</a>
  <header class="header">
    <div class="shell header-inner">
      <RouterLink class="brand" :to="{ name: 'stores' }">
        <span class="brand-icon"><Soup :size="24" :stroke-width="2.2" /></span>
        <span>外卖系统</span>
      </RouterLink>
      <nav class="header-nav" aria-label="主导航">
        <RouterLink class="nav-link" :to="{ name: 'stores' }">
          <Store :size="17" />
          <span>浏览门店</span>
        </RouterLink>
        <RouterLink v-if="currentUser?.role === 'CUSTOMER'" class="nav-link" to="/orders">我的订单</RouterLink>
        <RouterLink v-if="currentUser?.role === 'MERCHANT'" class="nav-link" to="/merchant">商家工作台</RouterLink>
        <RouterLink v-if="currentUser?.role === 'ADMIN'" class="nav-link" to="/admin">平台管理</RouterLink>
        <span v-if="currentUser" class="account-email" :title="currentUser.email">{{ currentUser.email }}</span>
        <button v-if="currentUser" type="button" class="nav-link" :disabled="signingOut" @click="logout">注销</button>
        <button v-else type="button" class="nav-link" :disabled="accountLoading" @click="accountDialogOpen = true">
          <UserRound :size="17" />
          <span>登录</span>
        </button>
      </nav>
    </div>
  </header>
  <main id="main" class="shell main" tabindex="-1">
    <p v-if="accountNotice" class="account-notice inline-error" role="status">
      {{ accountNotice }}
      <button v-if="!currentUser" class="light-button" type="button"
        @click="canRetryAccount ? restoreAccount() : accountDialogOpen = true">
        {{ canRetryAccount ? '重试' : '登录' }}
      </button>
    </p>
    <RouterView />
  </main>
  <footer class="shell footer">
    <span>外卖系统</span>
    <span>网络应用架构设计与开发课程实验</span>
  </footer>
  <AccountDialog v-if="accountDialogOpen" @close="accountDialogOpen = false" />
</template>
