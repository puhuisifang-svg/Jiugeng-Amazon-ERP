import { expect, it } from 'vitest'
import { costMoney, liveProductCost } from './productCost'
import type { CostInput } from '@/api/costs'
const input: CostInput = { unit: '套', baseQuantity: 1, materials: [{ materialId: 'm1', quantity: 0.5, usageUnit: '米', conversion: 1, perProducts: 1, lossPercent: 0, remark: '' }, { materialId: 'm2', quantity: 0.5, usageUnit: '米', conversion: 1, perProducts: 1, lossPercent: 0, remark: '' }], labor: [{ operationId: 'o1', price: 0.001, basis: 'PIECE', times: 1, perProducts: 1, remark: '' }], noMaterialReason: '', noLaborReason: '' }
const prices = new Map(['m1', 'm2'].map(id => [id, { netPrice: '1.2345', unit: '米' }]))
it('matches server half-up unit/line rounding before summing in integer thousandths', () => {
  const result = liveProductCost(input, prices, new Set(['o1']))
  expect(result.materials).toEqual(['0.618', '0.618'])
  expect(result.materialTotal).toBe('1.236'); expect(result.laborTotal).toBe('0.001'); expect(result.total).toBe('1.237')
  expect(costMoney('123456789012345.1235')).toBe('123,456,789,012,345.124')
})
it('does not replace absent prices, invalid quantities or unselected projects with zero', () => {
  expect(liveProductCost(input, new Map(), new Set(['o1'])).total).toBeNull()
  expect(liveProductCost(input, prices, new Set()).laborTotal).toBeNull()
  const invalid = structuredClone(input); invalid.materials[0]!.quantity = Number.NaN
  expect(liveProductCost(invalid, prices, new Set(['o1'])).materialTotal).toBeNull()
  invalid.materials[0]!.quantity = -1
  expect(liveProductCost(invalid, prices, new Set(['o1'])).materials[0]).toBeNull()
})
it('calculates zero prices and scientific notation quantities without float drift', () => {
  const tiny = structuredClone(input); tiny.materials = [{ ...input.materials[0]!, quantity: 1e-7 }]; tiny.labor[0]!.price = 0
  expect(liveProductCost(tiny, new Map([['m1', { netPrice: '5000', unit: '米' }]]), new Set(['o1'])).total).toBe('0.001')
  expect(liveProductCost({ ...input, materials: [], labor: [] }, prices, new Set()).total).toBe('0.000')
})
