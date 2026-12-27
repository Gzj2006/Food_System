async function get(path, params, signal) {
  const query = new URLSearchParams()
  for (const [key, value] of Object.entries(params ?? {})) {
    if (value != null && value !== '') query.set(key, value)
  }
  const url = '/api/v1' + path + (query.size ? '?' + query : '')
  const response = await fetch(url, { signal })
  if (!response.ok) {
    const body = await response.json().catch(() => null)
    throw new Error(body?.message || `请求失败（${response.status}）`)
  }
  return response.json()
}

export const listStores = (params, signal) => get('/stores', params, signal)
export const getStore = (id, signal) => get(`/stores/${id}`, null, signal)
export const getDish = (id, signal) => get(`/dishes/${id}`, null, signal)

export async function getMenu(storeId, signal) {
  const pageSize = 100
  const path = `/stores/${storeId}/dishes`
  const first = await get(path, { page: 1, size: pageSize }, signal)
  const dishes = [...first.items]

  for (let page = 2; page <= Math.ceil(first.total / pageSize); page++) {
    const next = await get(path, { page, size: pageSize }, signal)
    dishes.push(...next.items)
  }
  return dishes
}

export function yuan(fen) {
  return `¥${new Intl.NumberFormat('zh-CN', {
    minimumFractionDigits: fen % 100 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  }).format(fen / 100)}`
}

const covers = {
  7: { name: 'rice', position: '50% 55%' },
  8: { name: 'noodles', position: '50% 53%' },
  9: { name: 'tea', position: '50% 52%' },
}

export function storeCover(id) {
  const cover = covers[id]
  return cover ? { url: `/images/${cover.name}.webp`, position: cover.position } : null
}
