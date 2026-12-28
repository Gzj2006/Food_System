import { ref, shallowRef, watch } from 'vue'

export function useRequest(source, load, { keepDataOnRetry = false } = {}) {
  const data = shallowRef(null)
  const loading = ref(true)
  const error = ref('')
  const requestVersion = ref(0)

  watch([source, requestVersion], async ([input], previous, onCleanup) => {
    const request = new AbortController()
    onCleanup(() => request.abort())
    loading.value = true
    error.value = ''
    if (!keepDataOnRetry || input !== previous?.[0]) data.value = null

    try {
      const result = await load(input, request.signal)
      if (!request.signal.aborted) data.value = result
    } catch (failure) {
      if (!request.signal.aborted) {
        error.value = failure instanceof TypeError ? '暂时无法连接服务，请稍后重试。' : failure.message
      }
    } finally {
      if (!request.signal.aborted) loading.value = false
    }
  }, { immediate: true })

  return { data, loading, error, retry: () => requestVersion.value++ }
}
