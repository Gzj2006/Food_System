export async function request(path, { method = 'GET', data, params, signal, token, requestKey } = {}) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params ?? {})) {
    if (value != null && value !== '') query.set(key, value)
  }
  const url = '/api/v1' + path + (query.size ? '?' + query : '')
  const headers = {}
  if (requestKey) headers['Idempotency-Key'] = requestKey
  if (token) headers.Authorization = `Bearer ${token}`
  if (data !== undefined) headers['Content-Type'] = 'application/json'
  const response = await fetch(url, {
    method, signal, headers,
    body: data === undefined ? undefined : JSON.stringify(data),
  })
  if (!response.ok) {
    const body = await response.json().catch(() => null)
    const error = new Error(body?.message || `请求失败（${response.status}）`)
    error.status = response.status
    throw error
  }
  if (response.status !== 204) return response.json()
}
