import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
vi.mock('@/api/customers', () => ({ customersApi: { defaultCustomer: vi.fn(async () => ({ id: 'self', name: '合成自营主体', status: 'ACTIVE' })) } }))
vi.mock('@/api/dashboard', () => ({ dashboardApi: { createFbaBatch: vi.fn(), addFbaItems: vi.fn(), updateFbaBatch: vi.fn() } }))
import { ApiError } from '@/api/client'
import { dashboardApi, type FbaBatch } from '@/api/dashboard'
import FbaShipmentBatchEditor from './FbaShipmentBatchEditor.vue'
const wrappers: ReturnType<typeof mount>[] = []
const batch = { id: 'batch', version: 3, details: { name: '合成批次', customerId: 'self', market: '美国站', merchant: '', warehouse: '', transport: '', destination: '', reference: '' }, updatedAt: '' } satisfies FbaBatch
function editor(props = {}) {
  const wrapper = mount(FbaShipmentBatchEditor, { props: { scope: 'today-shipments', ...props }, global: { stubs: { CustomerSearchSelect: true, CustomerOrderProductPicker: true, CustomerProductImage: true, DatePicker: true } } })
  wrappers.push(wrapper); return wrapper
}
async function add(wrapper: ReturnType<typeof mount>, priceUnit = '套') {
  await flushPromises()
  await wrapper.get('.fba-items-heading button').trigger('click')
  wrapper.findComponent({ name: 'CustomerOrderProductPicker' }).vm.$emit('confirm', [{ id: 'cp', customerId: 'self', productId: 'p', variantId: 'v', productName: '合成垫子', skuCode: 'SYN-SKU', priceUnit }])
  await flushPromises()
}
beforeEach(() => { vi.clearAllMocks(); HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false } })
afterEach(() => wrappers.splice(0).forEach(w => w.unmount()))
describe('FBA batch editing', () => {
  it.each([['pending-shipments','套'], ['today-shipments','套'], ['pending-shipments','米'], ['today-shipments','公斤']])('rejects fractional, zero and excessive counts before creating %s in %s', async (scope, unit) => {
    const wrapper = editor({ scope })
    await add(wrapper, unit)
    const fields = wrapper.findAll('.fba-line-fields input[type=number]')
    expect(fields).toHaveLength(3)
    const form = wrapper.get('#fba-batch-form')
    for (const [index, field] of fields.entries()) {
      expect(field.attributes('step')).toBe('1')
      expect(field.attributes('min')).toBe('1')
      for (const invalid of [['1.001','0','1000000000'], ['0.22333','1.2','2147483648'], ['0.001','0','-1']][index]!) {
        await field.setValue(invalid)
        await form.trigger('submit')
        expect(dashboardApi.createFbaBatch).not.toHaveBeenCalled()
        expect(wrapper.get('.shipment-amount-error').text()).toContain(Number(invalid) >= 1000000000 ? '不能超过' : '正整数')
      }
      await field.setValue(index === 2 ? '' : '1')
    }
    await fields[0]!.setValue('1.001')
    await fields[1]!.setValue('0.22333')
    await fields[2]!.setValue('0.001')
    expect(wrapper.get('.shipment-amount-error').text()).toBe('发货数量、箱数、每箱装量须为正整数。')
    await fields[0]!.setValue('1')
    await fields[1]!.setValue('1')
    await fields[2]!.setValue('')
    await form.trigger('submit')
    expect(dashboardApi.createFbaBatch).toHaveBeenCalledTimes(1)
    expect(vi.mocked(dashboardApi.createFbaBatch).mock.calls[0]?.[2][0]?.fba?.unitsPerBox).toBeNull()
  })
  it('freezes uncertain requests, blocks duplicate saves and retries with identical payload/key', async () => {
    let reject!: (reason: Error) => void
    vi.mocked(dashboardApi.createFbaBatch).mockImplementationOnce(() => new Promise((_resolve, fail) => { reject = fail })).mockResolvedValue(batch)
    const wrapper = editor(); await add(wrapper)
    expect(wrapper.text()).not.toMatch(/目的仓|运输方式|货件 \/ 参考编号|收货地址 \/ 货代/)
    expect(wrapper.text()).not.toContain('批次名称'); expect(wrapper.text()).not.toContain('目的站点')
    await wrapper.get('.fba-line-fields input[maxlength="128"]').setValue('SYN-LABEL')
    const field = wrapper.get('textarea')
    await field.setValue('单独包装')
    ;(field.element as HTMLTextAreaElement).setSelectionRange(0, 2)
    await wrapper.get('.note-red').trigger('click')
    await wrapper.get('#fba-batch-form').trigger('submit'); await wrapper.get('#fba-batch-form').trigger('submit')
    expect(dashboardApi.createFbaBatch).toHaveBeenCalledTimes(1)
    reject(new Error('response lost')); await flushPromises()
    expect(wrapper.get('fieldset').attributes('disabled')).toBeDefined()
    expect(wrapper.text()).toContain('重试不会重复创建商品')
    await wrapper.get('#fba-batch-form').trigger('submit'); await flushPromises()
    expect(vi.mocked(dashboardApi.createFbaBatch).mock.calls[1]).toEqual(vi.mocked(dashboardApi.createFbaBatch).mock.calls[0])
    expect(vi.mocked(dashboardApi.createFbaBatch).mock.calls[0]?.[2][0]).toEqual(expect.objectContaining({ remark: '单独包装', remarkFormat: '2200', shipmentType: 'FBA', customerProductId: 'cp', fba: { batchId: '', labelCode: 'SYN-LABEL', unitsPerBox: null } }))
    expect(wrapper.emitted('saved')).toHaveLength(1)
  })
  it('retains editable inputs on validation errors and protects closing dirty drafts', async () => {
    vi.mocked(dashboardApi.createFbaBatch).mockRejectedValueOnce(new ApiError(400, 'INVALID', '请填写有效装量'))
    const wrapper = editor(); await add(wrapper)
    await wrapper.get('#fba-batch-form').trigger('submit'); await flushPromises()
    expect(wrapper.get('fieldset').attributes('disabled')).toBeUndefined()
    expect(wrapper.findAll('.fba-item-editor')).toHaveLength(1)
    await wrapper.get('button[aria-label="关闭"]').trigger('click')
    expect(wrapper.findComponent({ name: 'UnsavedChangesDialog' }).exists()).toBe(true)
    expect(wrapper.emitted('close')).toBeUndefined()
  })
  it('creates foreign shipments without requiring a batch name or market', async () => {
    vi.mocked(dashboardApi.createFbaBatch).mockResolvedValue(batch)
    const wrapper = editor(); await add(wrapper)
    expect(wrapper.get('h2').text()).toBe('新增国外发货')
    expect(wrapper.find('input[maxlength="100"]').exists()).toBe(false)
    await wrapper.get('#fba-batch-form').trigger('submit'); await flushPromises()
    expect(dashboardApi.createFbaBatch).toHaveBeenCalledWith(expect.objectContaining({ customerId: 'self', name: '', market: '' }), 'today-shipments', expect.any(Array), expect.any(String))
    expect(dashboardApi.addFbaItems).not.toHaveBeenCalled(); expect(dashboardApi.updateFbaBatch).not.toHaveBeenCalled()
  })
})
