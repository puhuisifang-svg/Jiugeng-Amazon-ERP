import { ApiError, apiRequest, assertSyntheticEnvelope, getSessionToken, SESSION_EXPIRED_EVENT } from './client'
import { runtimeConfig } from '@/config/runtime'

export interface DashboardSummaryItem { label: string; value: number; note: string }
export interface DashboardSummary { mockData: boolean; source: 'SYNTHETIC'; generatedAt: string; items: DashboardSummaryItem[] }
export type DashboardKind = 'today-shipments' | 'pending-shipments' | 'pending-products'
export type WorklistKind = DashboardKind
export interface ShipmentDocument { id: string; kind: 'LABEL' | 'CARTON_LABEL'; fileName: string; byteSize: number; uploadedAt: string }
export type PendingProductStatus = 'PENDING' | 'COMPLETED' | 'ARCHIVED'
export interface ShippingCustomerProduct { id: string; customerId: string; customerName: string; productId: string; variantId: string; customerProductCode: string; requirements: string }
export interface NamePresentation { highlighted: boolean; styles?: import('@/utils/productName').NameStyleSpan[] | null }
export type ShipmentType = 'DOMESTIC' | 'FBA'
export interface BatchDetails { name: string; customerId: string; merchant: string; market: string; warehouse: string; destination: string; transport: string; reference: string }
export interface FbaBatch { id: string; details: BatchDetails; version: number; updatedAt: string }
export interface FbaLine { details?: BatchDetails | null; batchId: string; labelCode?: string | null; unitsPerBox?: number | null }
export interface FbaShipment { details?: BatchDetails | null; batch: FbaBatch; labelCode?: string | null; unitsPerBox?: number | null }
export interface TodayShipment {
  shipmentType?: ShipmentType
  fba?: FbaShipment | null
  orderAllocation?: Pick<import('./orders').OrderAllocation, 'id' | 'orderId' | 'orderNumber'> | null
  namePresentation?: NamePresentation | null
  variantId?: string | null
  customerProduct?: ShippingCustomerProduct | null
  id: string; shipDate: string; productId: string; productCode: string; productName: string; imageId?: string
  quantity: number; quantityUnit: string; boxCount: number; remark?: string; remarkFormat?: string | null; latestShipAt: string
  status: 'ACTIVE' | 'ARCHIVED' | 'SHIPPED'; sourcePendingShipmentId?: string; version: number; createdAt: string; updatedAt: string
}
export interface PendingShipment {
  shipmentType?: ShipmentType
  fba?: FbaShipment | null
  orderAllocation?: Pick<import('./orders').OrderAllocation, 'id' | 'orderId' | 'orderNumber'> | null
  namePresentation?: NamePresentation | null
  variantId?: string | null
  customerProduct?: ShippingCustomerProduct | null
  id: string; plannedShipDate: string; productId: string; productCode: string; productName: string; imageId?: string
  quantity: number; quantityUnit: string; boxCount: number; remark?: string; remarkFormat?: string | null; latestShipAt: string
  status: 'PENDING' | 'TRANSFERRED_TO_TODAY' | 'ARCHIVED'; version: number; createdAt: string; updatedAt: string
}
export interface PendingProduct {
  id: string; productName: string; imageId?: string; expectedQuantity: number; quantityUnit: 'SET'; remark?: string
  expectedCompletionDate: string; status: PendingProductStatus; version: number; createdAt: string; updatedAt: string
}
export interface HomePendingProduct {
  id: string; productName: string; imageId?: string; expectedQuantity: number | null; quantityUnit: string | null; remark?: string
  expectedCompletionDate: string | null; developmentId?: string | null; number?: string | null; owner?: string | null; developmentState?: string | null; stage?: number | null
}
export type DashboardItem = TodayShipment | PendingShipment | PendingProduct
export type DashboardHomeItem = TodayShipment | PendingShipment | HomePendingProduct
export interface ShipmentDispatch {
  shipmentType?: ShipmentType
  fba?: FbaShipment | null
  quantityUnit?: string
  orderAllocation?: Pick<import('./orders').OrderAllocation, 'id' | 'orderId' | 'orderNumber'> | null
  namePresentation?: NamePresentation | null
  variantId?: string | null
  customerProduct?: ShippingCustomerProduct | null
  id: string; todayShipmentId: string; productId: string; productCode: string; productName: string; skuCodes: string
  quantity: number; boxCount: number; remark?: string; plannedDate: string; businessDate: string; dispatchedAt: string; actorName: string
}
export interface DispatchTotals { records: number; quantity: number; boxCount: number }
export interface ShipmentStatistics {
  quantities?: Array<{ quantityUnit: string; quantity: number }>
  summary: DispatchTotals & { products: number }
  daily: Array<DispatchTotals & { date: string; quantityUnit?: string }>
  products: Array<DispatchTotals & { quantityUnit?: string; namePresentation?: NamePresentation | null; productId: string; productCode: string; productName: string; variantId?: string | null; customerProduct?: ShippingCustomerProduct | null }>
  details: Page<ShipmentDispatch>
}
export interface HomeSlice<T> { items: T[]; totalCount: number; truncated: boolean; businessDate: string; generatedAt: string }
export interface ShipmentWorkload { domestic: number; fba: number; domesticOverdue: number; fbaOverdue: number }
export interface Page<T> { workload?: ShipmentWorkload; items: T[]; page: number; size: number; totalElements: number; totalPages: number }
export interface ImageReceipt { id: string; purpose: 'SHIPMENT' | 'PENDING_PRODUCT'; sourceFileName: string; mediaType: string; byteSize: number; width: number; height: number; sha256: string }
export interface DashboardHistoryEvent { id: string; action: string; actorLoginName: string; actorDisplayName: string; beforeValue?: unknown; afterValue?: unknown; detail?: string; occurredAt: string }
export interface ShipmentInput { shipmentType?: ShipmentType; fba?: FbaLine | null; customerProductId?: string; date: string; productId: string; variantId?: string; imageId?: string | undefined; quantity: number; boxCount: number; remark?: string | undefined; remarkFormat?: string | undefined; latestShipTime: string }
export interface PendingProductInput { productName: string; imageId?: string | undefined; expectedQuantity: number; remark?: string | undefined; expectedCompletionDate: string }

export async function loadDashboardSummary(): Promise<DashboardSummary> {
  const summary = await apiRequest<DashboardSummary>('/dashboard/summary')
  assertSyntheticEnvelope(summary)
  return summary
}

async function raw(path: string, init: RequestInit): Promise<Response> {
  const token = getSessionToken()
  const headers = new Headers(init.headers)
  if (token) headers.set('Authorization', `Bearer ${token}`)
  const response = await fetch(`${runtimeConfig.apiBaseUrl}${path}`, { ...init, headers })
  if (!response.ok) {
    const problem = await response.json().catch(() => null) as { code?: string; detail?: string } | null
    if (response.status === 401) window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
    throw new ApiError(response.status, problem?.code ?? 'REQUEST_FAILED', problem?.detail ?? `请求失败（${response.status}）`)
  }
  return response
}
function key() { return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random()}` }
function qs(filters: Record<string, string | number | undefined>) {
  const search = new URLSearchParams()
  Object.entries(filters).forEach(([name, value]) => { if (value !== undefined && value !== '') search.set(name, String(value)) })
  return search.size ? `?${search}` : ''
}
export const dashboardApi = {
  createFbaBatch: (details: BatchDetails, scope: string, items: ShipmentInput[], requestKey: string) => apiRequest<FbaBatch>('/v1/dashboard-maintenance/fba-batches', { method: 'POST', headers: { 'Idempotency-Key': requestKey }, body: JSON.stringify({ details, scope, items }) }),
  addFbaItems: (batch: FbaBatch, scope: string, items: ShipmentInput[], requestKey: string) => apiRequest<FbaBatch>(`/v1/dashboard-maintenance/fba-batches/${batch.id}/items`, { method: 'POST', headers: { 'Idempotency-Key': requestKey }, body: JSON.stringify({ version: batch.version, scope, items }) }),
  updateFbaBatch: (batch: FbaBatch, details: BatchDetails) => apiRequest<FbaBatch>(`/v1/dashboard-maintenance/fba-batches/${batch.id}`, { method: 'PUT', body: JSON.stringify({ details, version: batch.version }) }),
  productionProducts: (filters: { keyword: string; from: string; to: string; page: number; size: number }) => apiRequest<Page<HomePendingProduct>>(`/v1/dashboard/production-products${qs(filters)}`),
  dispatch: (id: string, version: number, requestKey: string) => apiRequest<ShipmentDispatch>(`/v1/shipping/today-shipments/${encodeURIComponent(id)}/dispatch`, { method: 'POST', headers: { 'Idempotency-Key': requestKey }, body: JSON.stringify({ version }) }),
  statistics: (filters: { from: string; to: string; keyword: string; page: number; size: number; orderId?: string }) => apiRequest<ShipmentStatistics>(`/v1/shipping/statistics${qs(filters)}`),
  documents: async (scope: string, id: string, kind: ShipmentDocument['kind']) => (await raw(`/v1/shipment-documents/${scope}/${encodeURIComponent(id)}?kind=${kind}`, { method: 'GET' })).json() as Promise<ShipmentDocument[]>,
  uploadDocument: async (id: string, kind: ShipmentDocument['kind'], file: File) => {
    const body = new FormData(); body.set('kind', kind); body.set('file', file)
    return (await raw(`/v1/shipment-documents/today-shipments/${encodeURIComponent(id)}`, { method: 'POST', body })).json() as Promise<ShipmentDocument>
  },
  deleteCartonLabel: (id: string, documentId: string) => raw(`/v1/shipment-documents/today-shipments/${encodeURIComponent(id)}/${encodeURIComponent(documentId)}`, { method: 'DELETE' }),
  downloadDocument: async (scope: string, id: string, document: ShipmentDocument) => {
    const response = await raw(`/v1/shipment-documents/${scope}/${encodeURIComponent(id)}/${encodeURIComponent(document.id)}/download`, { method: 'GET' })
    const url = URL.createObjectURL(await response.blob()); const link = window.document.createElement('a')
    link.href = url; link.download = document.fileName; window.document.body.append(link); link.click(); link.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
  },
  documentBlob: async (scope: string, id: string, documentId: string, signal?: AbortSignal) =>
    (await raw(`/v1/shipment-documents/${scope}/${encodeURIComponent(id)}/${encodeURIComponent(documentId)}/download`, { method: 'GET', ...(signal ? { signal } : {}) })).blob(),
  home: <T extends DashboardItem | DashboardHomeItem>(kind: WorklistKind) => apiRequest<HomeSlice<T>>(`/v1/dashboard/${kind}`),
  page: <T extends DashboardItem>(kind: WorklistKind, filters: Record<string, string | number | undefined>) => apiRequest<Page<T>>(`/v1/dashboard-maintenance/${kind}${qs(filters)}`),
  history: (kind: WorklistKind, id: string) => apiRequest<DashboardHistoryEvent[]>(`/v1/dashboard-maintenance/${kind}/${id}/history`),
  createShipment: (kind: Exclude<WorklistKind, 'pending-products'>, input: ShipmentInput, requestKey?: string) => apiRequest<TodayShipment | PendingShipment>(`/v1/dashboard-maintenance/${kind}`, { method: 'POST', headers: { 'Idempotency-Key': requestKey ?? key() }, body: JSON.stringify(input) }),
  updateShipment: (kind: Exclude<WorklistKind, 'pending-products'>, id: string, input: ShipmentInput, version: number, correctionReason?: string) => apiRequest<TodayShipment | PendingShipment>(`/v1/dashboard-maintenance/${kind}/${id}`, { method: 'PATCH', body: JSON.stringify({ shipment: input, version, correctionReason }) }),
  createPendingProduct: (input: PendingProductInput) => apiRequest<PendingProduct>('/v1/dashboard-maintenance/pending-products', { method: 'POST', headers: { 'Idempotency-Key': key() }, body: JSON.stringify(input) }),
  updatePendingProduct: (id: string, input: PendingProductInput, version: number) => apiRequest<PendingProduct>(`/v1/dashboard-maintenance/pending-products/${id}`, { method: 'PATCH', body: JSON.stringify({ product: input, version }) }),
  archive: (kind: WorklistKind, id: string, version: number, reason: string) => apiRequest<DashboardItem>(`/v1/dashboard-maintenance/${kind}/${id}/archive`, { method: 'POST', headers: { 'Idempotency-Key': key() }, body: JSON.stringify({ version, reason }) }),
  completePendingProduct: (id: string, version: number) => apiRequest<PendingProduct>(`/v1/dashboard-maintenance/pending-products/${id}/complete`, { method: 'POST', headers: { 'Idempotency-Key': key() }, body: JSON.stringify({ version }) }),
  transferToToday: (id: string, input: { quantity: number; boxCount: number; remark?: string | undefined; latestShipTime: string; imageId?: string | undefined; version: number }, requestKey: string = key()) => apiRequest<TodayShipment>(`/v1/dashboard-maintenance/pending-shipments/${id}/transfer-to-today`, { method: 'POST', headers: { 'Idempotency-Key': requestKey }, body: JSON.stringify(input) }),
  transferToPending: (id: string, version: number, reason: string, requestKey: string = key()) => apiRequest<PendingShipment>(`/v1/dashboard-maintenance/today-shipments/${id}/transfer-to-pending`, { method: 'POST', headers: { 'Idempotency-Key': requestKey }, body: JSON.stringify({ version, reason }) }),
  uploadImage: async (purpose: ImageReceipt['purpose'], file: File) => { const body = new FormData(); body.set('purpose', purpose); body.set('file', file); return (await raw('/v1/dashboard-images', { method: 'POST', body })).json() as Promise<ImageReceipt> },
  imageBlob: async (id: string, variant: 'thumbnail' | 'original' = 'thumbnail') => (await raw(`/v1/dashboard-images/${id}/${variant}`, { method: 'GET' })).blob(),
}
