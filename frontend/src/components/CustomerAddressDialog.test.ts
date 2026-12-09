import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, it, expect, vi } from 'vitest'
import CustomerAddressDialog from './CustomerAddressDialog.vue'
import { customersApi, type Customer } from '@/api/customers'
vi.mock('@/api/customers', async original => ({ ...await original<typeof import('@/api/customers')>(), customersApi: { addAddress: vi.fn() } }))
beforeEach(() => {
  vi.clearAllMocks()
  HTMLDialogElement.prototype.showModal = function () { this.open = true }
  HTMLDialogElement.prototype.close = function () { this.open = false }
})
it('preserves failed input and blocks duplicate submissions while saving', async () => {
  let reject!: (e: Error) => void
  vi.mocked(customersApi.addAddress).mockImplementation(() => new Promise((_resolve, fail) => { reject = fail }))
  const w = mount(CustomerAddressDialog, { props: { customer: { id: 'c', name: '合成客户', addresses: [] } as unknown as Customer } })
  await w.get('textarea[placeholder="省市区、街道及门牌号"]').setValue('合成省市街道')
  await w.get('form').trigger('submit'); await w.get('form').trigger('submit')
  await w.get('dialog').trigger('cancel')
  expect(customersApi.addAddress).toHaveBeenCalledTimes(1); expect(w.emitted('close')).toBeUndefined()
  reject(new Error('网络不可用')); await flushPromises()
  expect(w.text()).toContain('网络不可用')
  expect(w.get('textarea[placeholder="省市区、街道及门牌号"]').element).toHaveProperty('value', '合成省市街道')
  expect(w.emitted('saved')).toBeUndefined(); w.unmount()
})
