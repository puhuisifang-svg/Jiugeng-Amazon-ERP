import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { notifyShipmentDocuments } from '@/utils/shipmentDocuments'
import { confirmAction } from '@/state/uiConfirmation'
import ShipmentFiles from './ShipmentFiles.vue'
import ShipmentManuals from './ShipmentManuals.vue'
import ShipmentProductImage from './ShipmentProductImage.vue'
import ShipmentDocumentPreview from './ShipmentDocumentPreview.vue'
import { dashboardApi } from '@/api/dashboard'
import { catalogApi } from '@/api/catalog'
import type { ProductDetailDto } from '@/api/domain'
vi.mock('@/state/uiConfirmation', () => ({ confirmAction: vi.fn().mockResolvedValue(true) }))
vi.mock('@/api/dashboard', () => ({ dashboardApi: { documents: vi.fn(), deleteCartonLabel: vi.fn(), uploadDocument: vi.fn(), downloadDocument: vi.fn(), documentBlob: vi.fn() } }))
vi.mock('@/api/catalog', () => ({ catalogApi: { documents: vi.fn(), downloadDocument: vi.fn(), documentBlob: vi.fn() } }))
const file = { id: 'd1', kind: 'LABEL' as const, fileName: '标签.pdf', byteSize: 10, uploadedAt: '' }
describe('shipment files and previews', () => {
  beforeEach(() => { vi.clearAllMocks(); vi.mocked(dashboardApi.documents).mockResolvedValue([]) })
  it('uploads labels and opens an authenticated preview by default', async () => {
    vi.mocked(dashboardApi.uploadDocument).mockResolvedValue(file)
    const wrapper = mount(ShipmentFiles, { props: { shipmentId: 't1', scope: 'today-shipments', kind: 'LABEL', editable: true }, global: { stubs: { ShipmentDocumentPreview: true } } })
    await flushPromises()
    const input = wrapper.get('input'); const upload = new File(['%PDF-test'], '标签.pdf', { type: 'application/pdf' })
    Object.defineProperty(input.element, 'files', { value: [upload], configurable: true })
    await input.trigger('change'); await flushPromises()
    expect(dashboardApi.uploadDocument).toHaveBeenCalledWith('t1', 'LABEL', upload)
    expect(wrapper.text()).toContain('标签上传成功')
    await wrapper.get('.shipment-file-link').trigger('click'); await flushPromises()
    expect(dashboardApi.downloadDocument).not.toHaveBeenCalled()
    const preview = wrapper.getComponent(ShipmentDocumentPreview)
    const signal = new AbortController().signal
    await preview.props('loadBlob')(signal)
    expect(dashboardApi.documentBlob).toHaveBeenCalledWith('today-shipments', 't1', file.id, signal)
    wrapper.unmount()
  })
  it('reports failed reads and prevents empty uploads', async () => {
    vi.mocked(dashboardApi.documents).mockRejectedValueOnce(new Error('offline'))
    const wrapper = mount(ShipmentFiles, { props: { shipmentId: 't1', scope: 'today-shipments', kind: 'CARTON_LABEL', editable: true } })
    await flushPromises(); expect(wrapper.get('[role="alert"]').text()).toContain('文件加载失败')
    const input = wrapper.get('input'); Object.defineProperty(input.element, 'files', { value: [new File([], 'empty.pdf')] })
    await input.trigger('change'); await flushPromises()
    expect(dashboardApi.uploadDocument).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('文件不能为空')
    wrapper.unmount()
  })
  it('reads only the selected SKU manual and opens an authenticated preview', async () => {
    const manual = { ...file, kind: 'MANUAL' as const, fileName: '说明书.pdf' }
    vi.mocked(catalogApi.documents).mockResolvedValue([manual])
    const product = { id: 'p1', variants: [{ id: 'v2', skuCode: 'SKU-2' }, { id: 'v1', skuCode: 'SKU-1' }] } as ProductDetailDto
    const wrapper = mount(ShipmentManuals, { props: { product, variantId: 'v1' }, global: { stubs: { ShipmentDocumentPreview: true } } }); await flushPromises()
    expect(catalogApi.documents).toHaveBeenCalledTimes(1)
    expect(catalogApi.documents).toHaveBeenCalledWith('p1', 'v1', 'MANUAL')
    expect(wrapper.text()).toContain('说明书.pdf')
    await wrapper.get('button').trigger('click'); await flushPromises()
    expect(catalogApi.downloadDocument).not.toHaveBeenCalled()
    const signal = new AbortController().signal
    await wrapper.getComponent(ShipmentDocumentPreview).props('loadBlob')(signal)
    expect(catalogApi.documentBlob).toHaveBeenCalledWith('p1', 'v1', manual.id, signal)
    wrapper.unmount()
  })
  it('opens and closes product image preview', async () => {
    HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false }
    const product = { id: 'p1', variants: [{ id: 'v2', imageUrl: 'https://example.com/wrong.png' }, { id: 'v1', imageUrl: 'https://example.com/test.png' }] } as ProductDetailDto
    const wrapper = mount(ShipmentProductImage, { props: { productId: 'p1', variantId: 'v1', product, alt: '测试产品' }, global: { stubs: { Teleport: true } } })
    await wrapper.get('.image-button').trigger('click')
    expect(wrapper.get('[role="dialog"] img').attributes('src')).toBe('https://example.com/test.png')
    await wrapper.get('[aria-label="关闭图片预览"]').trigger('click')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    wrapper.unmount()
  })
  it('does not guess an image or manual for legacy records or an imageless SKU', async () => {
    const product = { id: 'p1', variants: [{ id: 'v1', imageUrl: 'https://example.com/wrong.png' }, { id: 'v2' }] } as ProductDetailDto
    const wrapper = mount(ShipmentProductImage, { props: { productId: 'p1', product, alt: '旧记录' } })
    expect(wrapper.text()).toContain('待补选 SKU'); expect(wrapper.find('img').exists()).toBe(false)
    await wrapper.setProps({ variantId: 'v2' })
    expect(wrapper.text()).toContain('未设置产品图片'); expect(wrapper.find('img').exists()).toBe(false)
    const manuals = mount(ShipmentManuals, { props: { product } }); await flushPromises()
    expect(catalogApi.documents).not.toHaveBeenCalled()
    wrapper.unmount(); manuals.unmount()
  })
})

it('refreshes only the generated shipment carton files without a page reload',async()=>{
 vi.mocked(dashboardApi.documents).mockResolvedValue([])
 const w=mount(ShipmentFiles,{props:{shipmentId:'generated',scope:'today-shipments',kind:'CARTON_LABEL'},global:{stubs:{ShipmentDocumentPreview:true}}});await flushPromises()
 const count=vi.mocked(dashboardApi.documents).mock.calls.length
 notifyShipmentDocuments(['other']);await flushPromises();expect(dashboardApi.documents).toHaveBeenCalledTimes(count)
 vi.mocked(dashboardApi.documents).mockResolvedValue([{...file,kind:'CARTON_LABEL',fileName:'外箱标.pdf'}])
 notifyShipmentDocuments(['generated']);await flushPromises()
 expect(w.text()).toContain('外箱标.pdf');await w.get('.shipment-file-link').trigger('click')
 expect(w.findComponent(ShipmentDocumentPreview).exists()).toBe(true);w.unmount()
 notifyShipmentDocuments(['generated']);expect(dashboardApi.documents).toHaveBeenCalledTimes(count+1)
})

it('deletes only the chosen carton label after confirmation and refreshes other views', async () => {
  const old = { ...file, kind: 'CARTON_LABEL' as const }, newer = { ...old, id: 'new', fileName: '新外箱标.pdf' }
  vi.mocked(confirmAction).mockResolvedValue(true)
  vi.mocked(dashboardApi.documents).mockResolvedValueOnce([old, newer]).mockResolvedValue([newer])
  const w = mount(ShipmentFiles, { props: { shipmentId: 't1', scope: 'today-shipments', kind: 'CARTON_LABEL', editable: true } })
  await flushPromises()
  await w.get('.shipment-file-delete').trigger('click'); await flushPromises()
  expect(confirmAction).toHaveBeenCalledWith(expect.stringContaining(old.fileName))
  expect(dashboardApi.deleteCartonLabel).toHaveBeenCalledWith('t1', old.id)
  expect(w.findAll('.shipment-file-link').map(b => b.text())).toEqual([newer.fileName])
  expect(w.text()).toContain('外箱标签已删除')
  w.unmount()
})
it('preserves files on cancel or error and locks deletion while confirmation is pending', async () => {
  vi.mocked(dashboardApi.documents).mockResolvedValue([{ ...file, kind: 'CARTON_LABEL' }])
  const w = mount(ShipmentFiles, { props: { shipmentId: 't1', scope: 'today-shipments', kind: 'CARTON_LABEL', editable: true } })
  await flushPromises()
  let answer!: (v: boolean) => void
  vi.mocked(confirmAction).mockReturnValueOnce(new Promise(resolve => { answer = resolve }))
  const before = vi.mocked(dashboardApi.deleteCartonLabel).mock.calls.length
  await w.get('.shipment-file-delete').trigger('click')
  expect(w.get('.shipment-file-delete').attributes('disabled')).toBeDefined()
  await w.get('.shipment-file-delete').trigger('click')
  answer(false); await flushPromises()
  expect(dashboardApi.deleteCartonLabel).toHaveBeenCalledTimes(before)
  vi.mocked(confirmAction).mockResolvedValue(true)
  vi.mocked(dashboardApi.deleteCartonLabel).mockRejectedValueOnce(new Error('offline'))
  await w.get('.shipment-file-delete').trigger('click'); await flushPromises()
  expect(w.findAll('.shipment-file-link')).toHaveLength(1)
  expect(w.get('[role="alert"]').text()).toContain('删除失败')
  await w.setProps({ editable: false }); expect(w.find('.shipment-file-delete').exists()).toBe(false)
  await w.setProps({ editable: true, kind: 'LABEL' }); await flushPromises()
  expect(w.find('.shipment-file-delete').exists()).toBe(false)
  w.unmount()
})
it('does not delete after the shipment changes during confirmation', async () => {
  vi.mocked(dashboardApi.documents).mockResolvedValue([{ ...file, kind: 'CARTON_LABEL' }])
  let answer!: (v: boolean) => void
  vi.mocked(confirmAction).mockReturnValueOnce(new Promise(resolve => { answer = resolve }))
  const w = mount(ShipmentFiles, { props: { shipmentId: 't1', scope: 'today-shipments', kind: 'CARTON_LABEL', editable: true } })
  await flushPromises()
  const before = vi.mocked(dashboardApi.deleteCartonLabel).mock.calls.length
  await w.get('.shipment-file-delete').trigger('click')
  await w.setProps({ shipmentId: 't2' }); await flushPromises()
  answer(true); await flushPromises()
  expect(dashboardApi.deleteCartonLabel).toHaveBeenCalledTimes(before)
  w.unmount()
})
