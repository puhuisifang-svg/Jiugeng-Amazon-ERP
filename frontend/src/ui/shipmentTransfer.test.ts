import { describe, expect, it } from 'vitest'
import type { PendingShipment } from '@/api/dashboard'
import { boxPlan } from './shipmentTransfer'

const item = { shipmentType: 'FBA', quantity: 1000, boxCount: 100, fba: { unitsPerBox: 10 } } as PendingShipment

describe('foreign shipment box balance', () => {
  it('moves ten whole boxes and retains ninety', () => {
    expect(boxPlan(item, '10')).toMatchObject({ quantity: 100, boxCount: 10, remainingBoxes: 90, remainingQuantity: 900, error: '' })
  })
  it.each(['', '0', '-2', '3.5', '101', 'not numeric'])('rejects %s', value => {
    expect(boxPlan(item, value).error).toBeTruthy()
  })
  it.each(['米','公斤','kg'])('rejects fractional amounts for %s and preserves a whole short last box', quantityUnit => {
    const row = { ...item, quantityUnit, quantity: 11, boxCount: 3, fba: { ...item.fba!, unitsPerBox: 5 } }
    expect(boxPlan({ ...row, quantity: 11.25 }, 3)).toMatchObject({ quantity: 0, remainingQuantity: 11.25, error: expect.stringContaining('正整数') })
    expect(boxPlan({ ...row, fba: { ...row.fba, unitsPerBox: 4.5 } }, 2).error).toContain('正整数')
    expect(boxPlan({ ...row, quantity: 12, boxCount: 5, fba: { ...row.fba, unitsPerBox: null } }, 2).error).toContain('补充每箱装量')
    expect(boxPlan(row, 2)).toMatchObject({ quantity: 10, remainingQuantity: 1 })
    expect(boxPlan(row, 3)).toMatchObject({ quantity: 11, remainingQuantity: 0 })
  })
  it('does not infer or transfer fractional units for counted stock, even if the selected total is whole', () => {
    const source = { ...item, quantity: 10, quantityUnit: '件', boxCount: 4, fba: { ...item.fba!, unitsPerBox: null } }
    expect(boxPlan(source, 2).error).toContain('补充每箱装量')
    expect(boxPlan(source, 4).quantity).toBe(10)
    expect(boxPlan({ ...item, quantity: 999.5 }, 1).error).toContain('完整编辑')
    expect(boxPlan({ ...source, fba: { ...source.fba, unitsPerBox: 2.5 } }, 4).error).toContain('完整编辑')
    expect(boxPlan({ ...source, fba: { ...source.fba, unitsPerBox: 3 } }, 3)).toMatchObject({ quantity: 9, remainingQuantity: 1 })
  })
  it('only infers an exact pack, preserves whole shipment and domestic behavior', () => {
    const unset = { ...item, fba: { ...item.fba!, unitsPerBox: null } }
    expect(boxPlan(unset, 6)).toMatchObject({ quantity: 60, inferred: true })
    expect(boxPlan({ ...unset, boxCount: 3 }, 2).error).toContain('装量')
    expect(boxPlan({ ...item, quantity: 1 }, 5).error).toContain('核对')
    expect(boxPlan({ ...item, quantity: 1 }, 100).quantity).toBe(1)
    expect(boxPlan({ ...item, shipmentType: 'DOMESTIC' }, 1).quantity).toBe(1000)
  })
})
