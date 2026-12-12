import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { enableAutoUnmount, flushPromises, mount } from '@vue/test-utils'
import ProductForm from './ProductForm.vue'
import { customersApi, type ProductCustomerLinks } from '@/api/customers'
import type { ProductInput } from '@/api/domain'
vi.mock('@/config/runtime', () => ({ runtimeConfig: { authMode: 'password' } }))
vi.mock('@/state/session', () => ({ session: { canAccess: () => true } }))
vi.mock('@/api/customers', () => ({ customersApi: { productLinks: vi.fn() } }))
enableAutoUnmount(afterEach)
const options: ProductCustomerLinks = {
  items: [
    { id: 'default', name: '默认测试客户', status: 'ACTIVE', defaultCustomer: true, selectable: true },
    { id: 'other', name: '其他测试客户', status: 'ACTIVE', defaultCustomer: false, selectable: true },
    { id: 'disabled', name: '停用测试客户', status: 'DISABLED', defaultCustomer: false, selectable: false },
  ], totalCount: 3, links: [],
}
const fresh = (): ProductInput => ({ productCode: '', productName: '合成父体', status: 'ACTIVE', variants: [{ skuCode: '', variantName: '合成子体', status: 'ACTIVE', suppliers: [], materials: [] }] })
beforeEach(() => { HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false }; vi.resetAllMocks(); vi.mocked(customersApi.productLinks).mockResolvedValue(structuredClone(options)) })
it('defaults each new SKU and submits explicit selections including an empty choice', async () => {
  const wrapper = mount(ProductForm, { global: { stubs: { RouterLink: true } }, props: { initial: fresh(), submitLabel: '保存' } })
  await flushPromises()
  await wrapper.findAll('.product-editor-tabs button').find(b => b.text() === '关联客户')!.trigger('click')
  expect((wrapper.get('input[aria-label="关联客户：默认测试客户"]').element as HTMLInputElement).checked).toBe(true)
  await wrapper.get('input[aria-label="关联客户：默认测试客户"]').setValue(false)
  await wrapper.get('form').trigger('submit')
  expect(wrapper.emitted('submit')?.[0]?.[0]).toMatchObject({ variants: [{ customerIds: [] }] })
  await wrapper.get('input[aria-label="关联客户：其他测试客户"]').setValue(true)
  await wrapper.findAll('button').find(b => b.text() === '新增 SKU')!.trigger('click')
  await wrapper.get('form').trigger('submit')
  expect(wrapper.emitted('submit')?.[1]?.[0]).toMatchObject({ variants: [{ customerIds: ['other'] }, { customerIds: ['default'] }] })
  expect(wrapper.get('input[aria-label="关联客户：停用测试客户"]').attributes('disabled')).toBeDefined()
})
it('loads historical relationships rather than the default and protects existing links without dirtying the form', async () => {
  const initial = fresh(); initial.variants[0]!.id = 'v1'
  vi.mocked(customersApi.productLinks).mockResolvedValue({ ...options, links: [{ variantId: 'v1', customerId: 'other', status: 'DISABLED' }] })
  const wrapper = mount(ProductForm, { global: { stubs: { RouterLink: true } }, props: { initial, submitLabel: '保存', showCancel: true } })
  await flushPromises(); expect(customersApi.productLinks).not.toHaveBeenCalled()
  await wrapper.findAll('.product-editor-tabs button').find(b => b.text() === '关联客户')!.trigger('click'); await flushPromises()
  expect(customersApi.productLinks).toHaveBeenCalledWith(['v1'], 0)
  const existing = wrapper.get('input[aria-label="关联客户：其他测试客户"]')
  expect((existing.element as HTMLInputElement).checked).toBe(true)
  expect(existing.attributes('disabled')).toBeDefined()
  expect((wrapper.get('input[aria-label="关联客户：默认测试客户"]').element as HTMLInputElement).checked).toBe(false)
  expect(wrapper.text()).toContain('已关联 · 商品停用')
  wrapper.vm.requestClose(); await flushPromises()
  expect(wrapper.emitted('cancel')).toHaveLength(1)
})
it('keeps late reference data from hiding real unsaved edits', async () => {
  let resolve!: (r: ProductCustomerLinks) => void
  vi.mocked(customersApi.productLinks).mockImplementationOnce(() => new Promise(done => { resolve = done }))
  const wrapper = mount(ProductForm, { global: { stubs: { RouterLink: true } }, props: { initial: fresh(), submitLabel: '保存', showCancel: true } })
  await wrapper.get('textarea[required]').setValue('正在编辑的新名字')
  await wrapper.get('form').trigger('submit'); expect(wrapper.emitted('submit')).toBeUndefined()
  resolve(options); await flushPromises()
  wrapper.vm.requestClose(); await flushPromises()
  expect(wrapper.find('[role="alertdialog"]').exists()).toBeTruthy()
})
it('blocks silent default fallback after failure and retains input on retry', async () => {
  vi.mocked(customersApi.productLinks).mockRejectedValueOnce(new Error('offline'))
  const wrapper = mount(ProductForm, { global: { stubs: { RouterLink: true } }, props: { initial: fresh(), submitLabel: '保存' } })
  await flushPromises(); expect(wrapper.text()).toContain('关联客户加载失败')
  await wrapper.get('form').trigger('submit'); expect(wrapper.emitted('submit')).toBeUndefined()
  await wrapper.get('textarea[required]').setValue('保留输入')
  await wrapper.findAll('button').find(b => b.text() === '重试加载客户')!.trigger('click'); await flushPromises()
  await wrapper.get('form').trigger('submit')
  expect(wrapper.emitted('submit')?.[0]?.[0]).toMatchObject({ variants: [{ variantName: '保留输入', customerIds: ['default'] }] })
})
it('loads all customer pages and preserves selections across filters and tabs', async () => {
  vi.mocked(customersApi.productLinks).mockResolvedValueOnce({ items: [options.items[0]!], totalCount: 2, links: [] })
    .mockResolvedValueOnce({ items: [options.items[1]!], totalCount: 2, links: [] })
  const wrapper = mount(ProductForm, { global: { stubs: { RouterLink: true } }, props: { initial: fresh(), submitLabel: '保存' } })
  await flushPromises()
  expect(customersApi.productLinks).toHaveBeenCalledWith([], 1)
  await wrapper.findAll('.product-editor-tabs button').find(b => b.text() === '关联客户')!.trigger('click')
  await wrapper.get('input[aria-label="关联客户：其他测试客户"]').setValue(true)
  await wrapper.get('.product-customer-toolbar input').setValue('其他')
  await wrapper.findAll('.product-editor-tabs button').find(b => b.text() === '基础信息')!.trigger('click')
  await wrapper.get('form').trigger('submit')
  expect(wrapper.emitted('submit')?.[0]?.[0]).toMatchObject({ variants: [{ customerIds: ['default', 'other'] }] })
})
