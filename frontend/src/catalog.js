import { request } from './api.js'
import { customerRequest, customerToken } from './account.js'

const get = (path, params, signal) => request(path, { params, signal })

export const listStores = (params, signal) => get('/stores', params, signal)
export const getStore = (id, signal) => get(`/stores/${id}`, null, signal)
export const getDish = (id, signal) => customerToken.value ? customerRequest(`/dishes/${id}`, { signal }) : get(`/dishes/${id}`, null, signal)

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
