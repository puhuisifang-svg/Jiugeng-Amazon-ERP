import type { TodayShipment, PendingShipment } from '@/api/dashboard'
import { beijingDate } from './dateTime'

type Shipment = TodayShipment | PendingShipment
// Keep the server's newest-first group order and every returned detail. Dates alone
// never establish an order relationship; unbound legacy rows stay independent.
export function homeShipmentGroups(items: Shipment[]) {
  const groups = new Map<string, { key: string; items: Shipment[] }>()
  for (const item of items) {
    const day = 'shipDate' in item ? item.shipDate : item.plannedShipDate
    const key = item.orderAllocation?.orderId
      ? JSON.stringify([item.orderAllocation.orderId, day, beijingDate(item.latestShipAt)])
      : JSON.stringify(['unbound', item.id])
    if (!groups.has(key)) groups.set(key, { key, items: [] })
    groups.get(key)!.items.push(item)
  }
  return [...groups.values()]
}
