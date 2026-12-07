import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ReplenishmentEditor from './ReplenishmentEditor.vue'
import type { ReplenishmentPlan } from '@/api/replenishment'
const api = vi.hoisted(() => ({ save: vi.fn(), related: vi.fn().mockResolvedValue([]), defaultCustomer: vi.fn().mockResolvedValue(null) }))
vi.mock('@/api/replenishment', () => ({ replenishmentApi: api }))
vi.mock('@/api/customers', () => ({ customersApi: api }))
const plan: ReplenishmentPlan = { id: 'synthetic-plan', number: 'SYNTHETIC', customerName: '合成客户', version: 0, updatedAt: '', details: { name: '合成计划', customerId: 'synthetic-customer', market: '', planDate: '2026-12-07', months: 6, remark: '', items: [{ product: { id: 'synthetic-item', customerId: 'synthetic-customer', productId: 'parent', variantId: 'variant', parentName: '合成父体', name: '合成商品', sku: 'SYNTHETIC', unit: '套', imageId: null, imageUrl: null, available: true }, monthlySales: 100, fbaStock: 120, awdStock: 80, quantity: 400, remark: '' }] } }
const wrappers: ReturnType<typeof mount>[] = []
function setup(copy = false) {
  const wrapper = mount(ReplenishmentEditor, { props: { plan, copy }, global: { stubs: { AccessDialog: { template: '<div><slot /><slot name="footer" /></div>' }, CustomerSearchSelect: true, DatePicker: true, ReplenishmentProductImage: true, ReplenishmentProductPicker: true, PurchaseLineRemarkEditor: true } } })
  wrappers.push(wrapper); return wrapper
}
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); api.save.mockReset() })
describe('replenishment editor submission safety', () => {
  it('disables unchanged edits and updates quantities without a server request', async () => {
    const wrapper = setup()
    expect(wrapper.findAll('button').find(b => b.text() === '保存计划')!.attributes('disabled')).toBeDefined()
    await wrapper.find('input[aria-label="合成商品 月销数量"]').setValue('110')
    expect(wrapper.text()).toContain('460')
    expect(api.save).not.toHaveBeenCalled()
    expect(wrapper.findAll('button').find(b => b.text() === '保存计划')!.attributes('disabled')).toBeUndefined()
  })
  it('fills quantity only once and retains manual values, including cleared fields', async () => {
    const wrapper = setup(true)
    expect(wrapper.text()).not.toContain('9个月'); expect(wrapper.text()).not.toContain('12个月')
    await wrapper.find('input[aria-label="合成商品 FBA 库存"]').setValue('120')
    await wrapper.find('input[aria-label="合成商品 AWD 库存"]').setValue('80')
    const quantity = wrapper.find('input[aria-label="合成商品 备货数量"]')
    expect((quantity.element as HTMLInputElement).value).toBe('400')
    await quantity.setValue('450')
    await wrapper.find('input[aria-label="备货月数"]').setValue('3')
    expect((quantity.element as HTMLInputElement).value).toBe('450')
    expect(wrapper.text()).toContain('100')
    await wrapper.find('input[aria-label="合成商品 箱数"]').setValue('15')
    api.save.mockResolvedValue(plan)
    await wrapper.findAll('button').find(b => b.text() === '保存计划')!.trigger('click'); await flushPromises()
    expect(api.save.mock.calls[0]![0].items[0]).toMatchObject({ quantity: 450, cartons: 15 })
    await quantity.setValue('')
    await wrapper.find('input[aria-label="备货月数"]').setValue('6')
    expect((quantity.element as HTMLInputElement).value).toBe('')
  })
  it('blocks repeated clicks while a save is in flight', async () => {
    let finish!: (value: ReplenishmentPlan) => void
    api.save.mockImplementation(() => new Promise<ReplenishmentPlan>(resolve => { finish = resolve }))
    const wrapper = setup(); await wrapper.find('input[aria-label="合成商品 月销数量"]').setValue('110')
    const button = wrapper.findAll('button').find(b => b.text() === '保存计划')!
    await button.trigger('click'); await button.trigger('click')
    expect(api.save).toHaveBeenCalledTimes(1)
    expect(button.attributes('disabled')).toBeDefined()
    finish(plan); await flushPromises()
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })
  it('keeps an uncertain request frozen and reuses its idempotency key on retry', async () => {
    api.save.mockRejectedValueOnce(new Error('connection lost')).mockResolvedValueOnce(plan)
    const wrapper = setup(); await wrapper.find('input[aria-label="合成商品 月销数量"]').setValue('110')
    await wrapper.findAll('button').find(b => b.text() === '保存计划')!.trigger('click'); await flushPromises()
    expect(wrapper.text()).toContain('暂未收到保存结果')
    expect(wrapper.find('fieldset').attributes('disabled')).toBeDefined()
    await wrapper.findAll('button').find(b => b.text() === '重试保存')!.trigger('click'); await flushPromises()
    expect(api.save).toHaveBeenCalledTimes(2)
    expect(api.save.mock.calls[0]![3]).toBe(api.save.mock.calls[1]![3])
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })
  it('does not save a copied plan before both stocks have been checked', async () => {
    const wrapper = setup(true)
    await wrapper.findAll('button').find(b => b.text() === '保存计划')!.trigger('click')
    expect(wrapper.text()).toContain('补齐')
    expect(api.save).not.toHaveBeenCalled()
  })
})
