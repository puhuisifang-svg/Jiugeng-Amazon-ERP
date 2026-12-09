import { describe, expect, it } from 'vitest'
import type { TodayShipment, PendingShipment } from '@/api/dashboard'
import { homeShipmentGroups } from './homeShipmentGroups'
function row(id: string, orderId?: string, day = '2026-12-09'): TodayShipment {
  return { id, shipDate: day, latestShipAt: `${day}T12:00:00Z`, orderAllocation: orderId ? { id: `a-${id}`, orderId, orderNumber: orderId } : null } as TodayShipment
}
describe('home shipment order grouping', () => {
  it.each(['today', 'pending'])('groups real orders in first-appearance order without dropping detail: %s', scope => {
    const items = [row('1', 'a'), row('2', 'b'), row('3', 'a'), row('4'), row('5')]
    const input = scope === 'today' ? items : items.map(({ shipDate, ...item }) => ({ ...item, plannedShipDate: shipDate } as PendingShipment))
    const groups = homeShipmentGroups(input)
    expect(groups.map(g => g.items.map(i => i.id))).toEqual([['1', '3'], ['2'], ['4'], ['5']])
    expect(input.map(i => i.id)).toEqual(['1', '2', '3', '4', '5'])
  })
  it('does not merge different shipping days or deadlines for the same order', () => {
    const a = row('1', 'a'), b = row('2', 'a', '2026-12-10'), c = { ...row('3', 'a'), latestShipAt: '2026-12-11T12:00:00Z' }
    expect(homeShipmentGroups([a, b, c])).toHaveLength(3)
  })
})
