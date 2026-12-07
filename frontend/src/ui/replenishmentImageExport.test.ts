import { describe, expect, it } from 'vitest'
import { replenishmentImageCells, replenishmentImagePages } from './replenishmentImageExport'
import type { ReplenishmentPlan, PlanItem } from '@/api/replenishment'
const item: PlanItem = { product: { id: 'synthetic', customerId: 'c', productId: 'p', variantId: 'v', parentName: '父体', name: '合成商品', sku: 'SKU', labelCode: 'TEST-LABEL', unit: '套', available: true, imageId: null, imageUrl: null }, monthlySales: 100, fbaStock: 120, awdStock: 80, suggestedQuantity: 400, quantity: 450, cartons: 15, remark: '第一行\n第二行' }
const plan: ReplenishmentPlan = { id: 'test', number: 'test', customerName: '合成客户', version: 0, updatedAt: '', details: { name: '计划', customerId: 'c', market: '', planDate: '2026-12-07', months: 6, remark: '', items: [item] } }
describe('replenishment image export content', () => {
  it('uses confirmed quantity, cartons and customer label rather than the recommendation or SKU', () => {
    expect(replenishmentImageCells(item)).toEqual(['合成商品', '450', '15', 'TEST-LABEL', '第一行\n第二行'])
    expect(replenishmentImageCells({ ...item, cartons: 0 })[2]).toBe('0')
    expect(replenishmentImageCells({ ...item, cartons: null, product: { ...item.product, labelCode: '' } }).slice(2, 4)).toEqual(['—', '—'])
  })
  it('pages horizontally in groups of three without omitting the remainder', () => {
    const p = { ...plan, details: { ...plan.details, items: [item, item, item, { ...item, quantity: 0 }] } }
    expect(replenishmentImagePages(p).map(page => page.length)).toEqual([3, 1])
    expect(replenishmentImagePages(p, true).map(page => page.length)).toEqual([3])
    expect(replenishmentImagePages({ ...plan, details: { ...plan.details, items: [] } })).toEqual([])
  })
})
