import { mount, flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import CustomerCustomsFields from './CustomerCustomsFields.vue'
import CustomsFields from './CustomsFields.vue'
import { blankCustoms, type CustomsProfile } from '@/api/customs'
import { customersApi, type CustomsHistoryItem } from '@/api/customers'
vi.mock('@/directives/singleSelect', () => ({ vSingleSelect: {} }))
const profile = (): CustomsProfile => ({ ...blankCustoms(), chinaCode: '6307909000', schemaCode: '6307909000', elementFields: [{ key: 'brandType', label: '品牌类型' }], elements: { brandType: '当前值' }, nameZh: '当前品名', measurementUnit: '千克', version: 7 })
const source = (): CustomsHistoryItem => ({ id: 'history', customerName: '合成来源客户', productName: '合成商品', skuCode: 'SYN', status: 'ACTIVE', updatedAt: '2026-11-24T00:00:00Z', customs: { ...profile(), nameZh: '历史品名', elements: { brandType: '历史品牌' }, measurementUnit: '千克/个', state: 'REVIEWED', version: 99 } })
const wrappers: ReturnType<typeof mount>[] = []
function setup() {
  const w = mount(CustomerCustomsFields, { props: { modelValue: profile(), excludeId: 'current' }, global: { stubs: {
    Teleport: true, AccessDialog: { template: '<div role="dialog"><button aria-label="关闭历史" @click="$emit(\'close\')">关闭</button><slot/><slot name="footer"/></div>' }, ListPagination: true,
  } } }); wrappers.push(w); return w
}
async function enter(w: ReturnType<typeof mount>) { w.findComponent(CustomsFields).vm.$emit('hs-input', '6307909000'); await vi.advanceTimersByTimeAsync(400); await flushPromises() }
beforeEach(() => { vi.useFakeTimers(); vi.spyOn(customersApi, 'customsHistory').mockResolvedValue({ items: [source()], totalCount: 1, page: 0, size: 20 }) })
afterEach(() => { wrappers.splice(0).forEach(w => w.unmount()); vi.restoreAllMocks(); vi.useRealTimers() })
it('opens on entered HS, stages edits and requires explicit confirmation before replacing the form', async () => {
  const historical = source(), original = structuredClone(historical)
  vi.mocked(customersApi.customsHistory).mockResolvedValueOnce({ items: [historical], totalCount: 1, page: 0, size: 20 })
  const save = vi.spyOn(customersApi, 'saveProduct')
  const w = setup(); expect(customersApi.customsHistory).not.toHaveBeenCalled()
  await enter(w)
  expect(customersApi.customsHistory).toHaveBeenCalledWith('6307909000', 'current', 0, 20, '')
  expect(w.find('[role=dialog]').exists()).toBe(true)
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('#customs-history-review').trigger('submit')
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('#customs-history-review input').setValue('核对后的新品名')
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('.history-confirm input').setValue(true)
  await w.get('#customs-history-review').trigger('submit')
  const result = w.emitted('update:modelValue')?.at(-1)?.[0] as CustomsProfile
  expect(result).toMatchObject({ nameZh: '核对后的新品名', elements: { brandType: '历史品牌' }, state: 'DRAFT', version: 7, measurementUnit: '千克/个' })
  expect(result).not.toBe(historical.customs)
  expect(result.elements).not.toBe(historical.customs.elements)
  expect(historical).toEqual(original)
  expect(save).not.toHaveBeenCalled()
  expect(w.find('[role=dialog]').exists()).toBe(false)
})
it('leaves fields unchanged when cancelled and ignores responses after switching away', async () => {
  const w = setup(); await enter(w)
  await w.get('[aria-label="关闭历史"]').trigger('click')
  expect(w.emitted('update:modelValue')).toBeUndefined()
  let resolve!: (value: Awaited<ReturnType<typeof customersApi.customsHistory>>) => void
  vi.mocked(customersApi.customsHistory).mockImplementationOnce(() => new Promise(done => { resolve = done }))
  await enter(w); await w.setProps({ active: false })
  resolve({ items: [source()], totalCount: 1, page: 0, size: 20 }); await flushPromises()
  expect(w.find('[role=dialog]').exists()).toBe(false)
  expect(w.emitted('update:modelValue')).toBeUndefined()
})
it('retains user input on lookup failure and permits a manual retry', async () => {
  vi.mocked(customersApi.customsHistory).mockRejectedValueOnce(new Error('历史查询失败'))
  const w = setup(); await enter(w)
  expect(w.get('[role=alert]').text()).toBe('历史查询失败')
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('.customs-reference').trigger('click'); await flushPromises()
  expect(w.find('[role=dialog]').exists()).toBe(true)
})
it('clears confirmation after an edit and does not search in read-only mode', async () => {
  const w = setup(); await w.setProps({ disabled: true }); await enter(w)
  expect(customersApi.customsHistory).not.toHaveBeenCalled()
  await w.setProps({ disabled: false }); await enter(w)
  await w.get('.history-confirm input').setValue(true)
  await w.get('#customs-history-review input').setValue('再修改')
  expect((w.get('.history-confirm input').element as HTMLInputElement).checked).toBe(false)
})
it('keeps the teleported reference dialog inside the application control theme', async () => {
  const app = document.createElement('div'); app.id = 'app'; document.body.append(app)
  const host = document.createElement('div'); app.append(host)
  const w = mount(CustomerCustomsFields, { attachTo: host, props: { modelValue: profile() }, global: { stubs: {
    AccessDialog: { template: '<div role="dialog"><slot/><slot name="footer"/></div>' }, ListPagination: true,
  } } })
  try {
    await enter(w)
    const dialog = document.querySelector('[role=dialog]')
    expect(dialog).not.toBeNull()
    expect(dialog?.closest('#app')).toBe(app)
    expect(w.element.contains(dialog)).toBe(false)
  } finally { w.unmount(); app.remove() }
})

it('opens a matched review for the chosen HS and name without copying unconfirmed answers', async () => {
  const historical = source()
  historical.customs.nameZh = '合成桌垫'
  vi.mocked(customersApi.customsHistory).mockResolvedValueOnce({ items: [historical], totalCount: 1, page: 0, size: 20 })
  const pairs = [{ chinaCode: '6307909000', nameZh: '合成靠垫' }, { chinaCode: '6307909000', nameZh: '合成桌垫' }]
  const options = vi.spyOn(customersApi, 'customsOptions').mockResolvedValue(pairs)
  const w = setup()
  expect(options).not.toHaveBeenCalled()
  await w.get('.customs-choose').trigger('click')
  await flushPromises()
  expect(w.findAll('.option-row')).toHaveLength(2)
  await w.get('.option-search input').setValue('6307 桌垫')
  expect(w.findAll('.option-row')).toHaveLength(1)
  await w.get('.option-row input').setValue(true)
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('.ui-button-primary').trigger('click')
  expect(w.emitted('update:modelValue')?.[0]?.[0]).toMatchObject({
    chinaCode: '6307909000', nameZh: '合成桌垫', measurementUnit: '千克', elements: { brandType: '当前值' }, version: 7, state: 'DRAFT',
  })
  await flushPromises()
  expect(customersApi.customsHistory).toHaveBeenCalledWith('6307909000', 'current', 0, 20, '合成桌垫')
  expect(w.get('.history-pair-name').text()).toBe('合成桌垫')
  expect(w.get('#customs-history-review input').element).toHaveProperty('value', '合成桌垫')
  await w.get('[aria-label="关闭历史"]').trigger('click')
  expect(w.emitted('update:modelValue')).toHaveLength(1)
  expect(options).toHaveBeenCalledTimes(1)
})

async function reselect(w: ReturnType<typeof mount>) {
  await w.get('.customs-choose').trigger('click')
  await flushPromises()
  await w.get('.option-row input').setValue(true)
  await w.get('.ui-button-primary').trigger('click')
  await flushPromises()
}

it('reopens the same HS and name, retries a failed match, and leaves an empty match for manual lookup', async () => {
  const pair = { chinaCode: profile().chinaCode, nameZh: profile().nameZh }
  vi.spyOn(customersApi, 'customsOptions').mockResolvedValue([pair])
  const historical = source()
  historical.customs.nameZh = pair.nameZh
  vi.mocked(customersApi.customsHistory)
    .mockRejectedValueOnce(new Error('配对查询失败'))
    .mockResolvedValueOnce({ items: [historical], totalCount: 1, page: 0, size: 20 })
    .mockResolvedValueOnce({ items: [], totalCount: 0, page: 0, size: 20 })
  const w = setup()
  await reselect(w)
  expect(w.get('[role=alert]').text()).toContain('配对查询失败')
  await w.get('[role=alert] button').trigger('click')
  await flushPromises()
  expect(customersApi.customsHistory).toHaveBeenLastCalledWith(pair.chinaCode, 'current', 0, 20, pair.nameZh)
  expect(w.get('.history-pair-name').text()).toBe(pair.nameZh)
  await w.get('[aria-label="关闭历史"]').trigger('click')
  await reselect(w)
  expect(w.find('[role=dialog]').exists()).toBe(false)
  expect(w.text()).toContain('没有相同 HS 和品名')
  expect(w.emitted('update:modelValue')).toBeUndefined()
  await w.get('.customs-reference').trigger('click')
  await flushPromises()
  expect(customersApi.customsHistory).toHaveBeenLastCalledWith(pair.chinaCode, 'current', 0, 20, '')
  expect(w.get('#customs-history-review input').element).toHaveProperty('value', '历史品名')
})

it('rejects mismatched HS names and ignores a late response after changing the draft name', async () => {
  const pair = { chinaCode: profile().chinaCode, nameZh: profile().nameZh }
  vi.spyOn(customersApi, 'customsOptions').mockResolvedValue([pair])
  const w = setup()
  await reselect(w)
  expect(w.get('[role=alert]').text()).toContain('不一致')
  expect(w.find('#customs-history-review').exists()).toBe(false)
  let resolve!: (value: Awaited<ReturnType<typeof customersApi.customsHistory>>) => void
  vi.mocked(customersApi.customsHistory).mockImplementationOnce(() => new Promise(done => { resolve = done }))
  await reselect(w)
  await w.setProps({ modelValue: { ...profile(), nameZh: '手工修订' } })
  const historical = source()
  historical.customs.nameZh = pair.nameZh
  resolve({ items: [historical], totalCount: 1, page: 0, size: 20 })
  await flushPromises()
  expect(w.find('[role=dialog]').exists()).toBe(false)
  expect(w.emitted('update:modelValue')).toBeUndefined()
})

it('preserves the draft on HS option failure, cancellation or switching product and hides read-only actions', async () => {
  const options = vi.spyOn(customersApi, 'customsOptions').mockRejectedValueOnce(new Error('合成加载失败'))
    .mockResolvedValue([{ chinaCode: '1234567890', nameZh: '合成垫' }])
  const w = setup()
  await w.get('.customs-choose').trigger('click')
  await flushPromises()
  expect(w.get('[role=alert]').text()).toContain('合成加载失败')
  await w.get('.option-empty button').trigger('click')
  await flushPromises()
  await w.get('.option-row input').setValue(true)
  expect(w.get('.option-help').text()).toContain('仅保留')
  await w.get('.option-search input').setValue('未匹配')
  expect(w.get('.ui-button-primary').attributes('disabled')).toBeDefined()
  await w.findAll('button').find(button => button.text() === '取消')!.trigger('click')
  expect(w.find('.option-search').exists()).toBe(false)
  await w.get('.customs-choose').trigger('click')
  await w.setProps({ excludeId: 'changed' })
  expect(w.find('.option-search').exists()).toBe(false)
  await w.setProps({ disabled: true })
  expect(w.find('.customs-choose').exists()).toBe(false)
  expect(w.emitted('update:modelValue')).toBeUndefined()
  expect(options).toHaveBeenCalledTimes(3)
})
