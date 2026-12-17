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

// Preserve the server's parent/SKU order and also keep a locally inserted transfer
// beside its siblings until the next refresh. Each shipment remains actionable.
export function foreignShipmentFamilies<T extends Shipment>(items: T[]) {
  const parents = new Map<string, { productId: string; variants: Map<string, T[]> }>()
  for (const item of items) {
    if (item.shipmentType !== 'FBA') continue
    const key = item.productId || 'row:' + item.id
    const variant = item.variantId || 'row:' + item.id
    const family = parents.get(key) ?? { productId: item.productId, variants: new Map<string, T[]>() }
    const rows = family.variants.get(variant) ?? []
    rows.push(item)
    family.variants.set(variant, rows)
    parents.set(key, family)
  }
  return Array.from(parents, ([key, family]) => ({
    key, productId: family.productId, items: [...family.variants.values()].flat(),
    variantCount: [...family.variants.values()].filter(rows => rows[0]?.variantId).length,
  }))
}
