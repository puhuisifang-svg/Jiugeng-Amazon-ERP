import { apiRequest } from './client'

export interface HandoverInput {
  requestId: string
  revision: number
  styleId: string
  designId: string
  sampleId: string
  mainFileId: string
  productId?: string
  productName?: string
  skuId?: string
  skuName?: string
  skuCode?: string
  locationCode?: string
  includeDesign: boolean
  includeListing: boolean
}

export interface Handover {
  id: string
  projectId: string
  styleId: string
  styleName: string
  designId: string
  designVersion: number
  sampleId: string
  sampleRound: number
  mainFileId: string
  dimensionFileIds?: string[]
  photoIds: string[]
  sampleImageId: string
  productId: string
  productName: string
  skuId: string
  skuName: string
  skuCode: string
  locationCode: string
  sampleLocationId: string | null
  sampleRemoved?: boolean
  includeDesign: boolean
  includeListing: boolean
  createdAt: string
}

function projectPath(id: string) {
  return `/v1/development/projects/${encodeURIComponent(id)}/handovers`
}

export function getProjectHandovers(projectId: string) {
  return apiRequest<Handover[]>(projectPath(projectId))
}

export function getProductHandovers(productId: string) {
  return apiRequest<Handover[]>(`/v1/products/${encodeURIComponent(productId)}/handovers`)
}

export function createHandover(projectId: string, input: HandoverInput) {
  return apiRequest<Handover>(projectPath(projectId), { method: 'POST', body: JSON.stringify(input) })
}

export function getPendingHandovers() {
  return apiRequest<Handover[]>('/v1/samples/pending-handovers')
}

export function registerHandover(id: string, locationCode: string) {
  return apiRequest<Handover>(`/v1/samples/pending-handovers/${encodeURIComponent(id)}/register`, {
    method: 'POST', body: JSON.stringify({ locationCode }),
  })
}

export function getSampleHandovers(q: string, page: number, size: number) {
  const query = new URLSearchParams({ q, page: String(page - 1), size: String(size) })
  return apiRequest<{items:Handover[];total:number}>('/v1/samples/style-handovers?' + query)
}
