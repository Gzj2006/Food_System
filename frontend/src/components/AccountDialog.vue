<script setup>
import { onMounted, ref } from 'vue'
import { X } from '@lucide/vue'
import { register, signIn } from '../account.js'

defineEmits(['close'])

const dialog = ref(null)
const email = ref('')
const password = ref('')
const registering = ref(false)
const busy = ref(false)
const error = ref('')
const message = ref('')

onMounted(() => dialog.value.showModal())

function switchMode() {
  registering.value = !registering.value
  error.value = ''
  message.value = ''
  password.value = ''
}

async function submit() {
  busy.value = true
  error.value = ''
  message.value = ''
  try {
    const credentials = { email: email.value.trim(), password: password.value }
    if (registering.value) {
      await register(credentials)
      switchMode()
      message.value = '注册成功，请输入密码登录。'
    } else {
      await signIn(credentials)
      dialog.value.close()
    }
  } catch (failure) {
    error.value = failure instanceof TypeError ? '无法连接服务，请稍后重试。' : failure.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <dialog ref="dialog" class="dish-dialog" aria-labelledby="account-title" @close="$emit('close')"
    @cancel="busy && $event.preventDefault()">
    <div class="dialog-header">
      <h2 id="account-title">{{ registering ? '注册顾客账号' : '登录' }}</h2>
      <button type="button" class="icon-button" aria-label="关闭登录窗口" :disabled="busy" @click="dialog.close()">
        <X :size="20" />
      </button>
    </div>
    <form class="account-form" @submit.prevent="submit">
      <label>邮箱
        <input v-model="email" type="email" required maxlength="254" autocomplete="username" :disabled="busy" autofocus>
      </label>
      <label>密码
        <input v-model="password" type="password" required minlength="8" maxlength="64"
          :autocomplete="registering ? 'new-password' : 'current-password'" :disabled="busy">
      </label>
      <p v-if="message" class="muted" role="status">{{ message }}</p>
      <p v-if="error" class="inline-error" role="alert">{{ error }}</p>
      <div class="account-actions">
        <button class="primary-button" type="submit" :disabled="busy">
          {{ busy ? '提交中…' : registering ? '注册' : '登录' }}
        </button>
        <button class="light-button" type="button" :disabled="busy" @click="switchMode">
          {{ registering ? '返回登录' : '注册账号' }}
        </button>
      </div>
    </form>
  </dialog>
</template>
