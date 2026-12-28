import { describe, expect, it, vi } from 'vitest'
import { monitoringApi } from '@/api/monitoring'
import { colorOnly, forward, has, price, shopFor, variantName, type Variant } from './watchScan'

vi.mock('@/api/monitoring', () => ({ monitoringApi: { create: vi.fn() } }))

function sample(asin: string, title: string, color: string): Variant {
  return {
    product: {
      asin, title, color, shops: [{ id: 'a', name: 'A' }, { id: 'b', name: 'B' }],
      imageUrl: null, rating: null, ratingCount: null, price: null, priceType: null, provider: 'test',
      firstAt: '2026-12-25T00:00:00Z', listedAt: null, discovery: 'UNKNOWN', sales30: null, category: '',
    },
    mark: { choice: 'UNREAD', version: 0 },
  }
}

describe('上新粗筛', () => {
  it('只在标题除颜色外一致时用颜色代替变体编号', () => {
    const black = sample('B0TEST0001', 'Basket Black 30cm', '黑色')
    const white = sample('B0TEST0002', 'Basket White 30cm', '白色')
    const group = { key: 'B0FAMILY01', variants: [black, white] }
    expect(variantName(group, white)).toBe('白色')
    white.product.title = 'Basket White 40cm'
    expect(colorOnly(group)).toBe(false)
    expect(variantName(group, white)).toContain(white.product.asin)
    white.product.color = ''
    expect(variantName(group, white)).toBe(white.product.asin)
  })

  it('未知售价不当作零，跨店同款保留选中的来源店', () => {
    const { product } = sample('B0TEST0001', 'Basket', '')
    expect(price(product)).toBe('价格待补')
    expect(shopFor(product, 'b').id).toBe('b')
    expect(shopFor(product, '').id).toBe('a')
  })

  it('加入监控遇到限额不算成功，已存在可复用', async () => {
    const { product } = sample('B0TEST0001', 'Basket', '')
    const create = vi.mocked(monitoringApi.create)
    create.mockResolvedValueOnce([{ asin: product.asin, id: null, status: 'LIMIT', message: '已达上限' }])
    await expect(forward(product, '', 'MONITOR')).rejects.toThrow('已达上限')
    create.mockResolvedValueOnce([{ asin: product.asin, id: 'existing', status: 'EXISTS', message: '' }])
    await expect(forward(product, '', 'MONITOR')).resolves.toBe('已在产品监控中')
  })

  it('已加入候选仍可加监控，双向处理后不再重复操作', () => {
    const row = sample('B0TEST0001', 'Basket', '')
    row.mark.choice = 'CANDIDATE'
    expect(has(row, 'SEEN')).toBe(true)
    expect(has(row, 'MONITOR')).toBe(false)
    row.mark.choice = 'BOTH'
    expect(has(row, 'MONITOR')).toBe(true)
    expect(has(row, 'CANDIDATE')).toBe(true)
  })
})
