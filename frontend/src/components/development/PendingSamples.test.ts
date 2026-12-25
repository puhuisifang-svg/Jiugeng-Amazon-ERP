import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import PendingSamples from './PendingSamples.vue'

const api = vi.hoisted(() => ({ detail:vi.fn(),getSampleHandovers:vi.fn(),getPendingHandovers: vi.fn(), registerHandover: vi.fn() }))
vi.mock('@/api/developmentHandover', () => api)
vi.mock('@/api/samples', () => ({samplesApi:{detail:api.detail}}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>true}}))
const row = {
  id: 'receipt-1', sampleImageId: 'frozen-photo', productName: '合成产品', skuCode: 'TEST-1',
  skuName: '灰色小号', styleName: '灰色', designVersion: 1, sampleRound: 2, createdAt: '2026-12-20T12:00:00Z',
}
async function show(writable = true) {
  const wrapper = mount(PendingSamples, {
    props: { writable, disabled: false },
    global: { stubs: { ListPagination: true, SampleImage: true, RouterLink:true,AuthenticatedCatalogImage:true } },
  })
  await flushPromises()
  await wrapper.get('.pending-trigger').trigger('click')
  await flushPromises()
  return wrapper
}
beforeEach(() => {
  vi.resetAllMocks()
  HTMLDialogElement.prototype.showModal = vi.fn()
  HTMLDialogElement.prototype.close = vi.fn()
  api.getPendingHandovers.mockResolvedValue([row])
  api.getSampleHandovers.mockResolvedValue({items:[row],total:1})
})
describe('定样待入库', () => {
  it('opens only the linked receipt and keeps one active sample dialog', async () => {
    const url=window.location.href
    window.history.replaceState(null,'','/samples?pendingSku=TEST-1&handoverId=receipt-1')
    api.getSampleHandovers.mockResolvedValue({items:[{...row, id:'receipt-2',styleName:'其他款'},row],total:2})
    const w=mount(PendingSamples,{
      props:{writable:true,disabled:false},
      global:{stubs:{ListPagination:true,SampleImage:true,RouterLink:true,AuthenticatedCatalogImage:true}},
    })
    try {
      await flushPromises()
      expect(api.getSampleHandovers).toHaveBeenCalledWith('TEST-1',1,20)
      expect(w.findAll('dialog')).toHaveLength(1)
      expect(w.text()).toContain('灰色')
      expect(w.text()).not.toContain('其他款')
      expect(w.find('input[placeholder="填写放置位置"]').exists()).toBe(true)
      expect(api.registerHandover).not.toHaveBeenCalled()
    } finally { w.unmount(); window.history.replaceState(null,'',url) }
  })

  it('reuses the existing sample editor only for the current SKU and live location', async () => {
    const edit=vi.fn()
    const stored={...row,skuId:'test-grey',sampleLocationId:'loc-1',locationCode:'A-03'}
    api.getSampleHandovers.mockResolvedValue({items:[stored],total:1})
    const w=mount(PendingSamples,{
      props:{writable:true,disabled:false,onEdit:edit},
      global:{stubs:{ListPagination:true,SampleImage:true,RouterLink:true,AuthenticatedCatalogImage:true}},
    })
    try {
      await flushPromises()
      await w.get('.pending-trigger').trigger('click')
      await flushPromises()
      await w.get('.sample-open').trigger('click')
      const update=w.findAll('button').find(b=>b.text()==='更新库位')!
      const current={id:'loc-1',variantId:'test-grey',locationCode:'A-03'}
      api.detail.mockResolvedValueOnce({...current,variantId:'other'}).mockResolvedValueOnce(current)
      await update.trigger('click');await flushPromises()
      expect(w.get('[role="alert"]').text()).toContain('登记已变化')
      expect(edit).not.toHaveBeenCalled()
      await update.trigger('click');await flushPromises()
      expect(edit).toHaveBeenCalledWith(current)
      expect(w.find('dialog').exists()).toBe(false)
      expect(api.registerHandover).not.toHaveBeenCalled()
    } finally { w.unmount() }
  })

  it('opens a sample from its receipt and registers it only after a location is entered',async()=>{
    const w=await show()
    await w.findAll('button').find(b=>b.text()==='补充库位')!.trigger('click')
    const submit=w.findAll('button').find(b=>b.text()==='确认入库')!
    expect(submit.attributes('disabled')).toBeDefined()
    await w.get('input[placeholder="填写放置位置"]').setValue(' A-01 ')
    api.registerHandover.mockResolvedValueOnce({...row,locationCode:'A-01'})
    api.getSampleHandovers.mockResolvedValueOnce({items:[{...row,locationCode:'A-01',sampleLocationId:row.id}],total:1})
    await submit.trigger('click')
    await flushPromises()
    expect(api.registerHandover).toHaveBeenCalledWith(row.id,'A-01')
    expect(w.text()).toContain('查看样品')
    expect(w.emitted('registered')).toEqual([['A-01']])
    w.unmount()
  })
  it('shows evidence and search to read-only staff without exposing a write action', async () => {
    const wrapper = await show(false)
    expect(wrapper.get('authenticated-catalog-image-stub').attributes('imageid')).toBe(row.sampleImageId)
    expect(wrapper.text()).toContain('第 2 轮定样')
    expect(wrapper.find('.bulk-receive').exists()).toBe(false)
    expect(wrapper.text()).not.toContain('确认入库')
    api.getSampleHandovers.mockResolvedValueOnce({items:[],total:0})
    await wrapper.get('form input').setValue('missing')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.getSampleHandovers).toHaveBeenLastCalledWith('missing',1,20)
    expect(wrapper.text()).toContain('暂无匹配')
    await wrapper.get('form input').setValue('test-1')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain(row.skuCode)
    wrapper.unmount()
  })

  it('keeps a failed location for retry and removes the row after success only', async () => {
    const wrapper = await show()
    await wrapper.get('.bulk-receive').trigger('click')
    await flushPromises()
    const field = wrapper.get('form input')
    expect(wrapper.get('form button').attributes('disabled')).toBeDefined()
    await field.setValue(' B-02 ')
    api.registerHandover.mockRejectedValueOnce(new Error('库位冲突'))
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[role=alert]').text()).toContain('库位冲突')
    expect((field.element as HTMLInputElement).value).toBe(' B-02 ')
    expect(wrapper.emitted('registered')).toBeUndefined()
    api.registerHandover.mockResolvedValue({ ...row, locationCode: 'B-02' })
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    expect(api.registerHandover).toHaveBeenLastCalledWith(row.id, 'B-02')
    expect(wrapper.emitted('registered')).toEqual([['B-02']])
    expect(wrapper.find('dialog').exists()).toBe(false)
    wrapper.unmount()
  })
})
