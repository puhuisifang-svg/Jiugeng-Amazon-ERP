import { apiRequest } from './client'
import type { CustomsProfile } from './customs'

export type CustomerStatus = 'ACTIVE' | 'DISABLED'
export interface InvoiceTitle {
  invoiceTitle: string; taxNumber: string; registeredAddress: string; registeredPhone: string; bankName: string; bankAccount: string
}
export interface CustomerAddress { contactPerson: string; phone: string; address: string; defaultAddress: boolean }
export function customerAddresses(customer?: CustomerInput): CustomerAddress[] {
  if (customer?.addresses) return customer.addresses.map(a => ({ ...a }))
  return customer?.address ? [{ contactPerson: customer.contactPerson, phone: customer.phone, address: customer.address, defaultAddress: true }] : []
}
export interface ExportProfile { name:string;prefix:string;address:string;phone:string;fax:string }
export interface CustomerInput {
  exportEnabled?:boolean
  exportProfile?:ExportProfile
  wechatImageId?: string | null
  addresses?: CustomerAddress[]
  invoiceTitles?: InvoiceTitle[]
  name: string; account1688: string; contactPerson: string; phone: string; wechatId: string
  invoiceTitle?: string; taxNumber?: string; registeredAddress?: string; registeredPhone?: string; bankName?: string; bankAccount?: string; defaultCustomer?: boolean
  address: string; remark: string; status: CustomerStatus; version?: number | undefined
}
export interface Customer extends CustomerInput { id: string; version: number; updatedAt: string }
export interface CustomerProductInput {
  customs?: CustomsProfile | null
  skuCode?: string
  customerId: string; productId: string; variantId: string; supplyPrice: string | number | null; priceUnit: string
  customerProductCode: string; requirements: string; status: CustomerStatus; version?: number | undefined
}
export interface CustomerProduct extends CustomerProductInput {
  specification?: string
  id: string; customerName: string; customerStatus: CustomerStatus; skuCode: string; productName: string
  version: number; updatedAt: string
}
export interface CustomerProductGroupItem {
  product: CustomerProduct; sourceStatus: 'ACTIVE' | 'DISABLED' | 'DELETED'
  imageId?: string | null; imageUrl?: string | null; namePresentation?: import('./dashboard').NamePresentation | null
}
export interface CustomerProductGroup {
  productId: string; parentName: string; imageId?: string | null; totalChildCount: number; items: CustomerProductGroupItem[]
}
export interface CustomerProductGroupPage extends CustomerPage<CustomerProductGroup> { totalChildCount: number }
export interface CustomsOption { chinaCode: string; nameZh: string }
export interface CustomsHistoryItem {
  id: string; customerName: string; productName: string; skuCode: string; status: CustomerStatus; updatedAt: string; customs: CustomsProfile
}
export interface CustomerPage<T> { items: T[]; totalCount: number; page: number; size: number }
interface Filters { q?: string; status?: CustomerStatus | ''; customerId?: string; page?: number; size?: number }
function query(filters: Filters) {
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(filters)) if (value !== undefined && value !== '') params.set(key, String(value))
  return params.toString()
}
export interface ProductCustomerOption { id: string; name: string; status: CustomerStatus; defaultCustomer: boolean; selectable: boolean }
export interface ProductCustomerLink { variantId: string; customerId: string; status: CustomerStatus }
export interface ProductCustomerLinks { items: ProductCustomerOption[]; totalCount: number; links: ProductCustomerLink[] }
export const customersApi = {
  productLinks: (variantIds: string[], page = 0) => apiRequest<ProductCustomerLinks>(`/v1/customers/product-links?${new URLSearchParams({ variantIds: variantIds.join(','), page: String(page), size: '100' })}`),
  productGroups: (filters: Filters & { customerId: string }) => apiRequest<CustomerProductGroupPage>(`/v1/customers/products/groups?${query(filters)}`),
  orderSelection: (customerId: string, ids: string[]) => apiRequest<CustomerProduct[]>('/v1/customers/products/order-selection', { method: 'POST', body: JSON.stringify({ customerId, ids }) }),
  customsOptions: () => apiRequest<CustomsOption[]>('/v1/customers/products/customs-options'),
  customsHistory: (hsCode: string, excludeId = '', page = 0, size = 20, nameZh = '') => {
    const params = new URLSearchParams({ hsCode, excludeId, page: String(page), size: String(size) })
    if (nameZh) params.set('nameZh', nameZh)
    return apiRequest<CustomerPage<CustomsHistoryItem>>(`/v1/customers/products/customs-history?${params}`)
  },
  get:(id:string)=>apiRequest<Customer>(`/v1/customers/${encodeURIComponent(id)}`),
  defaultCustomer: () => apiRequest<Customer | null>('/v1/customers/default'),
  list: (filters: Filters = {}) => apiRequest<CustomerPage<Customer>>(`/v1/customers?${query(filters)}`),
  products: (filters: Filters = {}) => apiRequest<CustomerPage<CustomerProduct>>(`/v1/customers/products?${query(filters)}`),
  addAddress: (id: string, address: CustomerAddress) => apiRequest<Customer>(`/v1/customers/${encodeURIComponent(id)}/addresses`, { method: 'POST', body: JSON.stringify(address) }),
  save: (id: string | undefined, input: CustomerInput) => apiRequest<Customer>(`/v1/customers${id ? `/${encodeURIComponent(id)}` : ''}`, { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) }),
  deleteProduct: (id: string, version: number) => apiRequest<void>(`/v1/customers/products/${encodeURIComponent(id)}?version=${version}`, { method: 'DELETE' }),
  saveProduct: (id: string | undefined, input: CustomerProductInput) => apiRequest<CustomerProduct>(`/v1/customers/products${id ? `/${encodeURIComponent(id)}` : ''}`, { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) }),
}
