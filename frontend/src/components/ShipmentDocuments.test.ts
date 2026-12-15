import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ShipmentDocuments from './ShipmentDocuments.vue'
import ShipmentFiles from './ShipmentFiles.vue'
import ShipmentManuals from './ShipmentManuals.vue'
import type { ProductDetailDto } from '@/api/domain'
import { catalogApi, type SkuDocument } from '@/api/catalog'
vi.mock('@/api/catalog', () => ({ catalogApi: { documents: vi.fn(), documentBlob: vi.fn() } }))

describe('shared shipment document cell', () => {
  beforeEach(() => { vi.mocked(catalogApi.documents).mockReset().mockResolvedValue([]) })
  it('groups all three categories while keeping upload access explicit and SKU-bound', async () => {
    const product = { id: 'p', variants: [] } as unknown as ProductDetailDto
    const wrapper = mount(ShipmentDocuments, { props: { shipmentId: 's', scope: 'pending-shipments', product, variantId: 'v' }, global: { stubs: { ShipmentFiles: true, ShipmentManuals: true } } })
    expect(wrapper.findAll('.shipment-document-kind').map(label => label.text())).toEqual(['商品标签', '外箱标签', '说明书'])
    const files = wrapper.findAllComponents(ShipmentFiles)
    expect(files.map(file => file.props('kind'))).toEqual(['LABEL', 'CARTON_LABEL'])
    expect(files.every(file => !file.props('editable'))).toBe(true)
    expect(wrapper.getComponent(ShipmentManuals).props('variantId')).toBe('v')
    await wrapper.setProps({ scope: 'today-shipments', editable: true })
    expect(files.every(file => file.props('editable'))).toBe(true)
    wrapper.unmount()
  })
})

const product = { id: 'p', variants: [{ id: 'v1', skuCode: 'SYN-1' }, { id: 'v2', skuCode: 'SYN-2' }] } as ProductDetailDto
const manual: SkuDocument = { id: 'manual-1', kind: 'MANUAL', fileName: '合成说明书.pdf', byteSize: 20, uploadedAt: '' }
function compactDocuments() {
  return mount(ShipmentDocuments, { attachTo: document.body, props: { shipmentId: 's', scope: 'today-shipments', product, variantId: 'v1', compact: true }, global: { stubs: { ShipmentFiles: true, ShipmentDocumentPreview: true } } })
}
describe('homepage manual visibility', () => {
  beforeEach(() => { vi.mocked(catalogApi.documents).mockReset().mockResolvedValue([]) })
  it('shows the manual category only after an uploaded file is found for the current SKU', async () => {
    let resolve!: (value: SkuDocument[]) => void
    vi.mocked(catalogApi.documents).mockImplementationOnce(() => new Promise(done => { resolve = done }))
    const wrapper = compactDocuments()
    expect(wrapper.get('.shipment-manual-group').isVisible()).toBe(false)
    resolve([manual]); await flushPromises()
    expect(catalogApi.documents).toHaveBeenCalledExactlyOnceWith('p', 'v1', 'MANUAL')
    expect(wrapper.get('.shipment-manual-group').isVisible()).toBe(true)
    expect(wrapper.get('.shipment-manual-group').text()).toContain('合成说明书.pdf')
    expect(wrapper.classes()).toContain('shipment-documents--has-manual')
    await wrapper.setProps({ variantId: 'v2' }); await flushPromises()
    expect(catalogApi.documents).toHaveBeenLastCalledWith('p', 'v2', 'MANUAL')
    expect(wrapper.get('.shipment-manual-group').isVisible()).toBe(false)
    expect(wrapper.classes()).not.toContain('shipment-documents--has-manual')
    expect(wrapper.findAll('.shipment-document-kind').map(node => node.text())).toEqual(['商品标', '外箱标'])
    wrapper.unmount()
  })
  it('reports a read failure separately instead of treating it as an empty manual', async () => {
    vi.mocked(catalogApi.documents).mockRejectedValueOnce(new Error('offline'))
    const wrapper = compactDocuments(); await flushPromises()
    expect(wrapper.get('.shipment-manual-group').isVisible()).toBe(false)
    expect(wrapper.get('.shipment-manual-error').text()).toContain('读取失败')
    await wrapper.setProps({ product: undefined, productError: '无法读取说明书' })
    expect(wrapper.get('.shipment-manual-error').isVisible()).toBe(true)
    wrapper.unmount()
  })
  it('does not reveal stale manuals after the shipment SKU changes', async () => {
    let resolve!: (value: SkuDocument[]) => void
    vi.mocked(catalogApi.documents).mockImplementationOnce(() => new Promise(done => { resolve = done }))
    const wrapper = compactDocuments()
    await wrapper.setProps({ variantId: 'v2' }); await flushPromises()
    resolve([manual]); await flushPromises()
    expect(wrapper.get('.shipment-manual-group').isVisible()).toBe(false)
    expect(wrapper.classes()).not.toContain('shipment-documents--has-manual')
    expect(wrapper.find('.shipment-file-link').exists()).toBe(false)
    wrapper.unmount()
  })
})
