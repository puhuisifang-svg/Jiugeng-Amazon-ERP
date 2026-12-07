import { apiRequest, getSessionToken, SESSION_EXPIRED_EVENT } from './client'
import { runtimeConfig } from '@/config/runtime'
export interface PlanProduct { id: string; customerId: string; productId: string; variantId: string; parentName: string; name: string; sku: string; unit: string; imageId: string | null; imageUrl: string | null; available: boolean; labelCode?: string | null }
export interface PlanItem { product: PlanProduct; monthlySales: number | ''; fbaStock: number | ''; awdStock: number | ''; quantity: number | ''; suggestedQuantity?: number; cartons?: number | '' | null; remark: string }
export interface PlanDetails { name: string; customerId: string; market: string; planDate: string; months: number; remark: string; items: PlanItem[] }
export interface ReplenishmentPlan { id: string; number: string; customerName: string; details: PlanDetails; version: number; updatedAt: string }
export interface PlanListRow { id: string; number: string; customerName: string; name: string; market: string; planDate: string; months: number; remark: string; firstProduct: PlanProduct | null; itemCount: number; neededItems: number; totals: Record<string, number>; version: number; updatedAt: string }
export interface PlanHistory { id: string; detail: string; occurredAt: string; actorDisplayName: string; beforeValue: Record<string, unknown>; afterValue: Record<string, unknown> }
export interface RelatedPlan { id: string; name: string; planDate: string; matchingItems: number }
export interface PlanPage<T> { items: T[]; totalCount: number }
const base = '/v1/fba/replenishment-plans'
function query(values: Record<string, string | number>) { return new URLSearchParams(Object.entries(values).map(([k, v]) => [k, String(v)])).toString() }
export const replenishmentApi = {
  list: (filters: Record<string, string | number>) => apiRequest<PlanPage<PlanListRow>>(`${base}?${query(filters)}`),
  imageData: (id: string) => apiRequest<ReplenishmentPlan>(`${base}/${id}/image-data`),
  get: (id: string) => apiRequest<ReplenishmentPlan>(`${base}/${id}`),
  products: (customerId: string, q: string, page: number) => apiRequest<PlanPage<PlanProduct>>(`${base}/products?${query({ customerId, q, page, size: 20 })}`),
  related: (customerId: string, ids: string[], exclude = '') => apiRequest<RelatedPlan[]>(`${base}/related?${query({ customerId, ids: ids.join(','), exclude })}`),
  save: (details: PlanDetails, id: string | undefined, version: number | undefined, key: string) => apiRequest<ReplenishmentPlan>(id ? `${base}/${id}` : base, {
    method: id ? 'PUT' : 'POST', headers: { 'Idempotency-Key': key }, body: JSON.stringify({ ...details, version, items: details.items.map(i => ({ customerProductId: i.product.id, monthlySales: i.monthlySales, fbaStock: i.fbaStock, awdStock: i.awdStock, quantity: i.quantity, cartons: i.cartons === '' || i.cartons == null ? null : i.cartons, remark: i.remark })) }),
  }),
  remove: (plan: Pick<ReplenishmentPlan, 'id' | 'version'>) => apiRequest<void>(`${base}/${plan.id}?version=${plan.version}`, { method: 'DELETE' }),
  history: (id: string, page = 1) => apiRequest<{ items: PlanHistory[]; total: number }>(`${base}/${id}/history?page=${page}&size=20`),
  async export(id: string, needed: boolean, name: string) {
    const response = await fetch(`${runtimeConfig.apiBaseUrl}${base}/${id}/export?needed=${needed}`, { headers: { Authorization: `Bearer ${getSessionToken() ?? ''}` } })
    if (!response.ok) {
      if (response.status === 401) window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
      const problem = await response.json().catch(() => null)
      throw new Error(problem?.detail ?? '导出失败，请重试')
    }
    const url = URL.createObjectURL(await response.blob()), link = document.createElement('a')
    link.href = url; link.download = `${name.replace(/[\\/:*?"<>|]/g, '-')}.xlsx`; link.click(); window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  },
}
