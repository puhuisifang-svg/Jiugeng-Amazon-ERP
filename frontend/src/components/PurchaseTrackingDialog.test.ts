import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import PurchaseTrackingDialog from './PurchaseTrackingDialog.vue'
import { purchaseManagementApi } from '@/api/purchaseManagement'
vi.mock('@/api/purchaseManagement', () => ({ purchaseManagementApi: { tracking: vi.fn() } }))
const props = { orderId: 'synthetic-order', shipment: { id: 'synthetic-shipment', carrier: '安能', trackingNumber: 'TEST123', completed: false } }
const result = { carrier: '安能物流', carrierCode: 'annengwuliu', trackingNumber: 'TEST123', state: '运输中', message: '', events: [{ time: '2026-12-01 10:00:00', context: 'Synthetic event' }], queriedAt: '2026-12-01T02:00:00Z' }
const setup = () => mount(PurchaseTrackingDialog, { props, global: { stubs: { AccessDialog: { template: '<div><slot/><slot name="footer"/></div>' } } } })
beforeEach(() => { vi.clearAllMocks(); vi.mocked(purchaseManagementApi.tracking).mockResolvedValue(result) })
it('queries immediately without demanding carrier selection and displays returned carrier', async () => {
  const w = setup(); await flushPromises()
  expect(purchaseManagementApi.tracking).toHaveBeenCalledExactlyOnceWith('synthetic-order', 'synthetic-shipment', '', '')
  expect(w.find('select').exists()).toBe(false); expect(w.find('.tracking-summary strong').text()).toBe('安能物流'); expect(w.text()).toContain('Synthetic event'); w.unmount()
})
it('permits number-only correction and displays provider uncertainty without hiding results', async () => {
  const w = setup(); await flushPromises(); await w.find('button').trigger('click'); await w.find('select').setValue('auto')
  vi.mocked(purchaseManagementApi.tracking).mockResolvedValue({ ...result, message: '按单号自动匹配的物流公司可能有误，请核对' })
  await w.find('form').trigger('submit'); await flushPromises()
  expect(purchaseManagementApi.tracking).toHaveBeenLastCalledWith('synthetic-order', 'synthetic-shipment', 'auto', '')
  expect(w.text()).toContain('可能有误'); expect(w.text()).toContain('Synthetic event'); w.unmount()
})
it('offers correction fields after an error and keeps retry available', async () => {
  vi.mocked(purchaseManagementApi.tracking).mockRejectedValueOnce(new Error('请补充手机号'))
  const w = setup(); await flushPromises(); expect(w.find('[role="alert"]').text()).toBe('请补充手机号'); expect(w.find('form').exists()).toBe(true)
  expect(w.find('button[type="submit"]').attributes('disabled')).toBeUndefined(); w.unmount()
})
it('keeps signed tracking separate from business receipt confirmation', async () => {
  vi.mocked(purchaseManagementApi.tracking).mockResolvedValue({ ...result, state: '已签收' })
  const w = setup(); await flushPromises(); expect(w.text()).toContain('已签收'); expect(w.findAll('li')).toHaveLength(1)
  expect(w.text()).not.toContain('确认收货'); w.unmount()
})
it('passes corrective phone digits and distinguishes an empty trace from errors', async () => {
  vi.mocked(purchaseManagementApi.tracking).mockRejectedValueOnce(new Error('需要手机号后4位'))
  const w = setup(); await flushPromises(); expect(w.find('ol').exists()).toBe(false)
  await w.find('input').setValue('1234')
  vi.mocked(purchaseManagementApi.tracking).mockResolvedValue({ ...result, state: '暂无轨迹', events: [], message: '暂未查到物流轨迹' })
  await w.find('form').trigger('submit'); await flushPromises()
  expect(purchaseManagementApi.tracking).toHaveBeenLastCalledWith('synthetic-order', 'synthetic-shipment', '', '1234')
  expect(w.text()).toContain('暂未查到物流轨迹'); expect(w.find('[role="alert"]').exists()).toBe(false); w.unmount()
})
