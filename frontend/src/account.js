import { computed, ref, shallowRef } from 'vue'
import { request } from './api.js'

const storageKey = 'waimai.accessToken'
const accessToken = ref(sessionStorage.getItem(storageKey))
const account = shallowRef(null)
export const currentUser = computed(() => account.value)
export const accountDialogOpen = ref(false)
export const accountLoading = ref(false)
export const accountNotice = ref('')
export const canRetryAccount = computed(() => Boolean(accessToken.value && !account.value))
export const customerToken = computed(() => account.value?.role === 'CUSTOMER' ? accessToken.value : null)

function setSession(token, user) {
  accessToken.value = token
  account.value = user
  if (token) sessionStorage.setItem(storageKey, token)
  else sessionStorage.removeItem(storageKey)
}

export async function restoreAccount() {
  const token = accessToken.value
  if (!token || accountLoading.value) return
  accountLoading.value = true
  accountNotice.value = ''
  try {
    setSession(token, await request('/auth/me', { token }))
  } catch (error) {
    if (error.status === 401 || error.status === 403) setSession(null, null)
    else accountNotice.value = '无法恢复登录，请重试。'
  } finally {
    accountLoading.value = false
  }
}

export async function signIn(credentials) {
  const session = await request('/auth/login', { method: 'POST', data: credentials })
  setSession(session.accessToken, session.user)
  accountNotice.value = ''
}

export function register(credentials) {
  return request('/auth/register', { method: 'POST', data: credentials })
}

export async function signOut() {
  try {
    await request('/auth/logout', { method: 'POST', token: accessToken.value })
  } catch (error) {
    if (error.status !== 401 && error.status !== 403) throw error
  }
  setSession(null, null)
  accountNotice.value = ''
}

export async function roleRequest(path, options) {
  const token = accessToken.value
  try {
    return await request(path, { ...options, token })
  } catch (error) {
    if ((error.status === 401 || error.status === 403) && token === accessToken.value) {
      setSession(null, null)
      accountNotice.value = error.message
    }
    throw error
  }
}

export const customerRequest = roleRequest
