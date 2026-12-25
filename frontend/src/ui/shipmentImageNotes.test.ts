import { describe, expect, it } from 'vitest'
import type { PendingShipment } from '@/api/dashboard'
import { shipmentImageNotes } from './shipmentImageNotes'
import { separateRequirements } from './shipmentRemark'

function shipment(remark: string, requirements = '', quantityUnit = 'SET', unitsPerBox: number | null = 22) {
  return { shipmentType: 'FBA', remark, customerProduct: { requirements }, quantityUnit, fba: { unitsPerBox } } as PendingShipment
}

describe('shipment note presentation', () => {
  it('deduplicates complete order note blocks and keeps different special instructions', () => {
    const row = { ...shipment('周五到货\n不加棉\n防潮', '不加棉\r\n防潮'), shipmentType: 'DOMESTIC' as const,
      orderAllocation: { id: 'a', orderId: 'o', orderNumber: 'SYN' } }
    expect(separateRequirements(row)).toBe('')
    expect(shipmentImageNotes(row).text).toBe(row.remark)
    expect(separateRequirements({ ...row, remark: '不加棉\n防潮\n周五到货' })).toBe('')
    expect(separateRequirements({ ...row, remark: '周五到货\n不加棉\n防潮袋' })).toBe('不加棉\r\n防潮')
    expect(separateRequirements({ ...row, remark: '' })).toBe('不加棉\r\n防潮')
    expect(separateRequirements({ ...row, orderAllocation: null })).toBe('不加棉\r\n防潮')
  })
  it('compares whole fields before adding labels without changing the rich text input', () => {
    const item = { ...shipment('  防压\n轻放', '防压\r\n轻放  '), remarkFormat: '0033000' }
    expect(separateRequirements(item)).toBe('')
    expect(shipmentImageNotes(item).text).toBe('防压\n轻放')
    expect(item.remark).toBe('  防压\n轻放')
    expect(item.remarkFormat).toBe('0033000')
    expect(separateRequirements(shipment('不加棉', '加棉'))).toBe('加棉')
    expect(separateRequirements(shipment('不加棉', '不加棉，防潮'))).toBe('不加棉，防潮')
    expect(separateRequirements(shipment('', '独立包装'))).toBe('独立包装')
    expect(separateRequirements(shipment('外箱贴标', '  '))).toBe('')
  })
  it.each([
    ['每箱22套', ''], ['不加棉，每箱22套', '不加棉'], ['每箱 22 套，防潮', '防潮'],
    ['防潮\n每箱装量：22套\n防压', '防潮\n防压'], ['防潮；每箱22套。防压', '防潮。防压'],
  ])('folds just the independent matching clause in %s', (remark, text) => {
    expect(shipmentImageNotes(shipment(remark, remark))).toEqual({ text, review: undefined })
  })
  it.each(['每箱22个配件', '每箱不超过22套', '每箱22套，尾箱8套', '混装，每箱22套', '每箱22套，最后一箱另发', '每箱22套或20套', '每箱22套，每箱20套', '空运，每箱22套；海运，20套', '若有库存，每箱22套', '每箱22套，其他规格20套'])('preserves conditional or ambiguous text %s', text => {
    expect(shipmentImageNotes(shipment(text), true).text).toBe(text)
  })
  it('keeps distinct instructions when both fields independently specify the same pack size', () => {
    expect(shipmentImageNotes(shipment('不加棉，每箱22套', '防水，每箱22套')).text).toBe('不加棉\n特殊需求：防水')
  })
  it.each(['每箱20PCS', '每箱２０件', '每箱装量为20件'])('flags a different amount in %s without rewriting its original spelling', text => {
    expect(shipmentImageNotes(shipment(text), true)).toMatchObject({ text, review: { differentAmount: true, canFold: false } })
  })
  it.each(['件', 'SET'])('requires an explicit decision for 个 and %s, without persisting it', unit => {
    const item = shipment('不加棉，每箱22个', '请防潮', unit)
    expect(shipmentImageNotes(item)).toMatchObject({ text: '不加棉，每箱22个\n特殊需求：请防潮', review: { differentAmount: false, canFold: true } })
    expect(shipmentImageNotes(item, true).text).toBe('不加棉\n特殊需求：请防潮')
    expect(item.remark).toBe('不加棉，每箱22个')
  })
  it('never hides a numeric mismatch, an exception or an instruction with no recorded pack size', () => {
    expect(shipmentImageNotes(shipment('每箱20套'), true)).toMatchObject({ text: '每箱20套', review: { differentAmount: true, canFold: false } })
    expect(shipmentImageNotes(shipment('尾箱5个', '每箱22个'), true)).toMatchObject({ text: '尾箱5个\n特殊需求：每箱22个', review: { canFold: false } })
    expect(shipmentImageNotes(shipment('每箱22套', '', '套', null))).toEqual({ text: '每箱22套', review: undefined })
    expect(shipmentImageNotes({ ...shipment('每箱22套'), shipmentType: 'DOMESTIC' }).text).toBe('每箱22套')
  })
})
