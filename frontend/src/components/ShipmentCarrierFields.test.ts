import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ShipmentCarrierFields from './ShipmentCarrierFields.vue'
import { purchaseManagementApi, type CarrierIdentification } from '@/api/purchaseManagement'
vi.mock('@/api/purchaseManagement', () => ({ purchaseManagementApi: { identifyCarrier: vi.fn() } }))
const result: CarrierIdentification = { autoFill: true, candidates: [{ code: 'yimidida', name: '壹米滴答' }], message: '由快递100猜测，请核对物流公司' }
function setup(carrier = '') { return mount(ShipmentCarrierFields, { props: { orderId: 'synthetic-order', carrier, trackingNumber: 'TEST123' } }) }
beforeEach(() => { vi.clearAllMocks(); vi.mocked(purchaseManagementApi.identifyCarrier).mockResolvedValue(result) })
describe('shipment carrier identification', () => {
  it('identifies on blur once and fills an empty carrier', async () => {
    const w = setup(); await w.find('input').trigger('blur'); await flushPromises()
    expect(w.emitted('update:carrier')).toEqual([['壹米滴答']]); expect(w.text()).toContain('猜测')
    await w.find('input').trigger('blur'); expect(purchaseManagementApi.identifyCarrier).toHaveBeenCalledTimes(1); w.unmount()
  })
  it('preserves a manually supplied carrier and lets the user select the candidate', async () => {
    const w = setup('自填物流'); await w.find('input').trigger('blur'); await flushPromises()
    expect(w.emitted('update:carrier')).toBeUndefined(); await w.find('.carrier-candidates button').trigger('click')
    expect(w.emitted('update:carrier')).toEqual([['壹米滴答']]); w.unmount()
  })
  it('discards an old result after the waybill changes and prevents concurrent clicks', async () => {
    let resolve!: (value: CarrierIdentification) => void
    vi.mocked(purchaseManagementApi.identifyCarrier).mockReturnValue(new Promise(r => { resolve = r }))
    const w = setup(); await w.find('input').trigger('blur'); await w.find('input').trigger('blur')
    expect(purchaseManagementApi.identifyCarrier).toHaveBeenCalledTimes(1)
    await w.setProps({ trackingNumber: 'TEST456' }); resolve(result); await flushPromises()
    expect(w.emitted('update:carrier')).toBeUndefined(); w.unmount()
  })
  it('does not auto-select ambiguous carriers', async () => {
    vi.mocked(purchaseManagementApi.identifyCarrier).mockResolvedValue({ ...result, candidates: [...result.candidates, { code: 'annengwuliu', name: '安能物流' }] })
    const w = setup(); await w.find('input').trigger('blur'); await flushPromises()
    expect(w.emitted('update:carrier')).toBeUndefined(); expect(w.findAll('.carrier-candidates button')).toHaveLength(2); w.unmount()
  })
  it('requires confirmation for a number-only trace candidate even if only one matches', async () => {
    vi.mocked(purchaseManagementApi.identifyCarrier).mockResolvedValue({ ...result, autoFill: false })
    const w = setup(); await w.find('input').trigger('blur'); await flushPromises()
    expect(w.emitted('update:carrier')).toBeUndefined(); expect(w.findAll('.carrier-candidates button')).toHaveLength(1); w.unmount()
  })
  it('preserves a carrier entered while identification is in flight', async () => {
    let resolve!: (value: CarrierIdentification) => void
    vi.mocked(purchaseManagementApi.identifyCarrier).mockReturnValue(new Promise(r => { resolve = r }))
    const w = setup(); await w.find('input').trigger('blur')
    await w.findAll('input')[1]!.setValue('手工物流'); await w.setProps({ carrier: '手工物流' })
    resolve(result); await flushPromises(); expect(w.emitted('update:carrier')).toEqual([['手工物流']]); w.unmount()
  })
  it('leaves manual entry available on failure and does nothing while saving', async () => {
    vi.mocked(purchaseManagementApi.identifyCarrier).mockRejectedValue(new Error('服务暂不可用'))
    const w = setup(); await w.find('input').trigger('blur'); await flushPromises()
    expect(w.text()).toContain('可手动填写，不影响保存'); expect(w.findAll('input')[1]!.attributes('disabled')).toBeUndefined()
    await w.setProps({ disabled: true }); await w.find('input').trigger('blur'); expect(purchaseManagementApi.identifyCarrier).toHaveBeenCalledTimes(1); w.unmount()
  })
})
