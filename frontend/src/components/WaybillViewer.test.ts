import { mount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import WaybillViewer from './WaybillViewer.vue'
import { catalogApi } from '@/api/catalog'
import { ApiError } from '@/api/client'
import { IMAGE_SESSION_CHANGED, clearImageCache, seedUploadedThumbnail } from '@/utils/catalogImageCache'

vi.mock('@/api/catalog', () => ({ catalogApi: { imageBlob: vi.fn() } }))
let wrapper: ReturnType<typeof mount>
const {showModal,close}=HTMLDialogElement.prototype
beforeEach(() => {
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
  vi.stubGlobal('URL', Object.assign(class extends URL {}, { createObjectURL: vi.fn(() => 'blob:original'), revokeObjectURL: vi.fn() }))
})
afterEach(() => {
  wrapper?.unmount()
  HTMLDialogElement.prototype.showModal = showModal
  HTMLDialogElement.prototype.close = close
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
  vi.clearAllMocks()
  clearImageCache()
})
function setup(localUrl?: string) {
  wrapper = mount(WaybillViewer, { props: { alt:'运单', imageId:'waybill', localUrl }, global: {stubs:{ Teleport:true }} })
}
describe('waybill preview', () => {
  it('does not enlarge a thumbnail on a slow or failed original and retries immediately', async () => {
    seedUploadedThumbnail('', 'waybill', new Blob(['small']))
    let reject!: (e:Error) => void
    vi.mocked(catalogApi.imageBlob).mockImplementationOnce(() => new Promise((_resolve, fail) => { reject = fail }))
      .mockResolvedValueOnce(new Blob(['full']))
    setup()
    await flushPromises()
    expect(wrapper.text()).toContain('正在加载高清图')
    expect(wrapper.find('img').exists()).toBe(false)
    reject(new ApiError(503, 'UNAVAILABLE', '合成错误'))
    await flushPromises()
    expect(wrapper.text()).toContain('高清图加载失败')
    expect(wrapper.find('img').exists()).toBe(false)
    await wrapper.get('[role="button"]').trigger('click')
    await flushPromises()
    expect(catalogApi.imageBlob).toHaveBeenCalledTimes(2)
    expect(catalogApi.imageBlob).toHaveBeenLastCalledWith('waybill','original',expect.any(AbortSignal),'preview')
    expect(wrapper.get('img').attributes('src')).toBe('blob:original')
  })
  it('uses only the current draft for a local preview, zooms, rotates, resets and closes on session change', async () => {
    setup('blob:draft')
    const img = wrapper.get('img')
    expect(img.attributes('src')).toBe('blob:draft')
    expect(catalogApi.imageBlob).not.toHaveBeenCalled()
    Object.defineProperties(img.element,{naturalWidth:{value:1200},naturalHeight:{value:2400}})
    Object.defineProperties(wrapper.get('.waybill-viewport').element,{clientWidth:{value:832},clientHeight:{value:632}})
    await img.trigger('load')
    expect(wrapper.get('output').text()).toBe('25%')
    await wrapper.findAll('button').find(button=>button.text()==='原始尺寸')!.trigger('click')
    expect(wrapper.get('output').text()).toBe('100%')
    wrapper.get('.waybill-viewport').element.dispatchEvent(new WheelEvent('wheel', {deltaY:-1,clientX:50,clientY:50}))
    await flushPromises()
    expect(wrapper.get('output').text()).toBe('120%')
    await wrapper.get('[aria-label="顺时针旋转 90 度"]').trigger('click')
    expect(wrapper.get('.waybill-photo').attributes('style')).toContain('rotate(90deg)')
    await wrapper.get('.waybill-viewport').trigger('keydown',{key:'0'})
    expect(wrapper.get('output').text()).toBe('33%')
    await wrapper.get('.image-preview-dialog__expand').trigger('click')
    expect(wrapper.get('dialog').classes()).toContain('image-preview-dialog--expanded')
    window.dispatchEvent(new Event(IMAGE_SESSION_CHANGED))
    expect(wrapper.emitted('close')).toHaveLength(1)
  })
})
