import type { PlanDetails, PlanItem, ReplenishmentPlan } from '@/api/replenishment'
import { beijingDate } from './dateTime'
export function planQuantity(item: Pick<PlanItem, 'monthlySales' | 'fbaStock' | 'awdStock'>, months: number): number | null {
  const values = [item.monthlySales, item.fbaStock, item.awdStock]
  if (!Number.isInteger(months) || months < 1 || months > 120 || values.some(v => v === '' || !Number.isInteger(v) || Number(v) < 0 || Number(v) > 999999999)) return null
  return Math.max(0, Number(item.monthlySales) * months - Number(item.fbaStock) - Number(item.awdStock))
}
export function planSummary(details: PlanDetails) {
  const units = new Map<string, number>(); let needed = 0, filled = 0
  details.items.forEach(item => { const value = item.quantity; if (planQuantity(item, details.months) === null || !validPlanQuantity(value)) return; filled++; if (value > 0) needed++; units.set(item.product.unit, (units.get(item.product.unit) ?? 0) + value) })
  return { needed, filled, totals: Array.from(units, ([unit, value]) => `${value.toLocaleString('zh-CN')} ${unit}`).join(' / ') || '—' }
}
export function copyPlan(plan: ReplenishmentPlan): PlanDetails {
  return { ...JSON.parse(JSON.stringify(plan.details)), name: `${plan.details.name.slice(0, 96)}（副本）`, planDate: beijingDate(), items: plan.details.items.map(item => ({ ...JSON.parse(JSON.stringify(item)), fbaStock: '', awdStock: '', quantity: '', cartons: '' })) }
}
export function planChanges(before: Record<string, unknown> = {}, after: Record<string, unknown> = {}) {
  return Array.from(new Set([...Object.keys(before), ...Object.keys(after)])).filter(key => JSON.stringify(before[key] ?? '') !== JSON.stringify(after[key] ?? '')).map(key => ({ label: key, before: before[key] == null || before[key] === '' ? '—' : String(before[key]), after: after[key] == null || after[key] === '' ? '—' : String(after[key]) }))
}

export const MAX_PLAN_QUANTITY = 119999999880
export function validPlanQuantity(value: number | '' | null | undefined): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value >= 0 && value <= MAX_PLAN_QUANTITY
}
