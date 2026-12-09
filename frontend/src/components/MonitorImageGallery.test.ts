import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import MonitorImageGallery from './MonitorImageGallery.vue'
import { monitorImages } from '@/utils/monitorImages'
const images = ['https://example.com/one.jpg', 'https://example.com/two.jpg', 'https://example.com/three.jpg']
const stubs = {
  AuthenticatedCatalogImage: { props: ['imageUrl', 'variant'], template: '<span class="image" :data-url="imageUrl" :data-variant="variant">加载失败 · 重试</span>' },
  ImagePreviewDialog: { template: '<div class="preview"><slot /><slot name="actions" /><button @click="$emit(\'close\')">关闭</button></div>' },
}
describe('monitor gallery', () => {
  it('deduplicates images, preserves order and supports legacy single-image records', () => {
    expect(monitorImages({ imageUrl: images[0]!, imageUrls: [...images, images[0]!] })).toEqual(images)
    expect(monitorImages({ imageUrl: images[0]! })).toEqual([images[0]])
    expect(monitorImages({ imageUrls: ['javascript:alert(1)', 'http://example.com/no.jpg'] })).toEqual([])
  })
  it('shows a compact cover and count; opens every image without preloading all originals', async () => {
    const w = mount(MonitorImageGallery, { props: { images }, global: { stubs } })
    expect(w.findAll('.monitor-gallery-thumb')).toHaveLength(1)
    expect(w.text()).toContain('3 张')
    expect(w.find('[data-variant="original"]').exists()).toBe(false)
    await w.get('.monitor-gallery-thumb').trigger('click')
    expect(w.get('[data-variant="original"]').attributes('data-url')).toBe(images[0])
    const next = () => w.findAll('button').find(b => b.text() === '下一张')!
    await next().trigger('click'); await next().trigger('click')
    expect(w.get('[data-variant="original"]').attributes('data-url')).toBe(images[2])
    expect(next().attributes('disabled')).toBeDefined()
    expect(w.text()).toContain('加载失败 · 重试')
    await w.setProps({ images: [images[0]!] }); expect(w.find('.preview').exists()).toBe(false)
    w.unmount()
  })
  it('shows all thumbnails in expanded mode and starts preview at the clicked image', async () => {
    const w = mount(MonitorImageGallery, { props: { images, expanded: true }, global: { stubs } })
    expect(w.findAll('.monitor-gallery-thumb')).toHaveLength(3)
    await w.findAll('.monitor-gallery-thumb')[1]!.trigger('click')
    expect(w.get('[data-variant="original"]').attributes('data-url')).toBe(images[1])
    await w.findAll('button').find(b => b.text() === '关闭')!.trigger('click')
    expect(w.find('.preview').exists()).toBe(false)
    await w.setProps({ images: [] }); expect(w.text()).toBe('暂无图片')
    w.unmount()
  })
})
