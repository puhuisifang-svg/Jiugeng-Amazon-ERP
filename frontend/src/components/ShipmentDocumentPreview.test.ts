import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ShipmentDocumentPreview from './ShipmentDocumentPreview.vue'

const options = { global: { stubs: { Teleport: true, AccessDialog: { template: '<section><slot /><footer><slot name="footer" /></footer></section>' } } } }
describe('shipment document preview', () => {
  beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(class extends URL {}, { createObjectURL: vi.fn(() => 'blob:synthetic-document'), revokeObjectURL: vi.fn() }))
  })
  afterEach(() => vi.unstubAllGlobals())
  it('loads once, prints the preview frame, retains download and releases the blob on close', async () => {
    const loadBlob = vi.fn<(signal: AbortSignal) => Promise<Blob>>(async () => new Blob(['%PDF-test'], { type: 'application/octet-stream' }))
    const wrapper = mount(ShipmentDocumentPreview, { props: { fileName: '测试标签.pdf', loadBlob }, ...options })
    expect(wrapper.get('button.primary-button').attributes('disabled')).toBeDefined()
    await flushPromises()
    expect(loadBlob).toHaveBeenCalledTimes(1)
    expect(URL.createObjectURL).toHaveBeenCalledWith(expect.objectContaining({ type: 'application/pdf' }))
    const frame = wrapper.get('iframe')
    const print = vi.fn(), focus = vi.fn()
    Object.defineProperty(frame.element, 'contentWindow', { configurable: true, value: { print, focus } })
    await frame.trigger('load')
    await wrapper.get('button.primary-button').trigger('click')
    expect(print).toHaveBeenCalledOnce()
    expect(wrapper.get('a[download]').attributes('download')).toBe('测试标签.pdf')
    expect(loadBlob).toHaveBeenCalledTimes(1)
    wrapper.unmount()
    expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:synthetic-document')
    expect(loadBlob.mock.calls[0]![0].aborted).toBe(true)
  })
  it('shows failures and allows retry without a dead print button', async () => {
    const loadBlob = vi.fn().mockRejectedValueOnce(new Error('无权读取此文件')).mockResolvedValueOnce(new Blob(['pdf']))
    const wrapper = mount(ShipmentDocumentPreview, { props: { fileName: 'label.pdf', loadBlob }, ...options })
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('无权读取此文件')
    expect(wrapper.get('button.primary-button').attributes('disabled')).toBeDefined()
    await wrapper.get('[role="alert"] button').trigger('click'); await flushPromises()
    expect(wrapper.find('iframe').exists()).toBe(true)
    wrapper.unmount()
  })
  it('aborts a closed preview and ignores its late response', async () => {
    let resolve!: (blob: Blob) => void
    const loadBlob = vi.fn(() => new Promise<Blob>(done => { resolve = done }))
    const wrapper = mount(ShipmentDocumentPreview, { props: { fileName: 'label.pdf', loadBlob }, ...options })
    wrapper.unmount(); resolve(new Blob(['pdf'])); await flushPromises()
    expect(URL.createObjectURL).not.toHaveBeenCalled()
  })
  it('does not print ZPL commands as a label or embed unsupported formats', async () => {
    const wrapper = mount(ShipmentDocumentPreview, { props: { fileName: 'label.zpl', loadBlob: async () => new Blob(['^XA^XZ']) }, ...options })
    await flushPromises()
    expect(wrapper.text()).toContain('标签打印软件')
    expect(wrapper.find('iframe').exists()).toBe(false)
    expect(wrapper.find('button.primary-button').exists()).toBe(false)
    expect(wrapper.find('a[download]').exists()).toBe(true)
    wrapper.unmount()
  })
})
