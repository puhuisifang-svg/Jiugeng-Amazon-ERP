import { describe, expect, it } from 'vitest'
import { copyPlan, planChanges, planQuantity, planSummary } from './replenishment'
import type { PlanDetails, ReplenishmentPlan } from '@/api/replenishment'
const details: PlanDetails = { name: '测试计划', customerId: 'synthetic', market: '', planDate: '2026-12-01', months: 6, remark: '', items: [{ product: { id: 'synthetic', customerId: 'synthetic', productId: 'p', variantId: 'v', parentName: '父体', name: '商品', sku: 'SKU', unit: '套', imageId: null, imageUrl: null, available: true }, monthlySales: 100, fbaStock: 120, awdStock: 80, quantity: 400, remark: '测试备注' }] }
describe('replenishment business rules', () => {
  it('computes immediately and clamps surplus stock to zero', () => {
    expect(planQuantity(details.items[0]!, 6)).toBe(400)
    expect(planQuantity({ monthlySales: 1, fbaStock: 20, awdStock: 0 }, 6)).toBe(0)
    expect(planQuantity({ monthlySales: 0, fbaStock: 0, awdStock: 0 }, 6)).toBe(0)
  })
  it('does not confuse missing or invalid input with zero', () => {
    for (const monthlySales of ['', -1, 1.5, 1000000000, NaN] as const) expect(planQuantity({ monthlySales, fbaStock: 0, awdStock: 0 }, 6)).toBeNull()
    expect(planQuantity(details.items[0]!, 0)).toBeNull()
    expect(planQuantity(details.items[0]!, 1.5)).toBeNull()
    expect(planQuantity({ monthlySales: 999999999, fbaStock: 0, awdStock: 0 }, 120)).toBe(119999999880)
  })
  it('copies sales but clears both inventory counts without mutating the source', () => {
    const plan: ReplenishmentPlan = { id: 'test', number: 'synthetic', customerName: '合成客户', details, version: 0, updatedAt: '' }
    const copy = copyPlan(plan)
    expect(copy.items[0]).toMatchObject({ monthlySales: 100, fbaStock: '', awdStock: '', quantity: '', cartons: '', remark: '测试备注' })
    expect(plan.details.items[0]!.fbaStock).toBe(120)
    expect(planSummary(copy).filled).toBe(0)
  })
  it('groups totals by unit and counts only complete rows', () => {
    const mixed = { ...details, items: [...details.items, { ...details.items[0]!, product: { ...details.items[0]!.product, unit: '件' } }, { ...details.items[0]!, fbaStock: '' as const }] }
    expect(planSummary(mixed)).toEqual({ needed: 2, filled: 2, totals: '400 套 / 400 件' })
  })
  it('totals actual quantities even when they differ from the suggestion', () => {
    expect(planSummary({ ...details, items: [{ ...details.items[0]!, quantity: 450 }] }).totals).toBe('450 套')
    expect(planSummary({ ...details, items: [{ ...details.items[0]!, quantity: 0 }] }).needed).toBe(0)
  })
  it('shows only actual business changes, preserving zero', () => {
    expect(planChanges({ 月销: 0, 备注: '' }, { 月销: 0, 备注: '' })).toEqual([])
    expect(planChanges({ 月销: 0 }, { 月销: 10 })).toEqual([{ label: '月销', before: '0', after: '10' }])
  })
})
