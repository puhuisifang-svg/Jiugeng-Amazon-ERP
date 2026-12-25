import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/config/runtime', () => ({ runtimeConfig: { apiBaseUrl: 'http://api.test/api', authMode: 'password' } }))
vi.mock('@/state/session', () => ({ session: { canAccess: () => true } }))
vi.mock('@/api/purchaseManagement', async importOriginal => ({...await importOriginal<typeof import('@/api/purchaseManagement')>(), purchaseManagementApi: { page: vi.fn(async () => ({items:[{id:'synthetic-order',status:'SUBMITTED',orderNo:'SYN-PO',supplierName:'合成供应商',createdAt:'2026-11-10',lines:[]}],total:1,page:0,size:10})) } }))
vi.mock('vue-router', () => ({ onBeforeRouteLeave:vi.fn(), RouterLink: { name:'RouterLink', props: ['to'], template: '<a><slot /></a>' } }))

describe('DashboardView in formal mode', () => {
  afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })

  it('omits the toolbar refresh button and reloads on focus without polling', async () => {
    vi.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] })
    vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
    const base = { totalCount: 0, truncated: false, businessDate: '2026-10-29', generatedAt: '', items: [] }
    const fetchMock = vi.fn().mockResolvedValue({ ok: true, status: 200, json: async () => base })
    vi.stubGlobal('fetch', fetchMock)
    const { purchaseManagementApi } = await import('@/api/purchaseManagement')
    const { default: DashboardView } = await import('./DashboardView.vue')
    const wrapper = mount(DashboardView)
    try {
      await flushPromises()
      expect(fetchMock).toHaveBeenCalledTimes(3)
      for (const tab of ['today-shipments', 'pending-shipments', 'pending-products', 'pending-purchases']) {
        await wrapper.get(`#tab-${tab}`).trigger('click')
        await flushPromises()
        expect(wrapper.get('.dashboard-worklist-header').text()).not.toContain('刷新')
        const homeCalls = fetchMock.mock.calls.length
        const purchaseCalls = vi.mocked(purchaseManagementApi.page).mock.calls.length
        await vi.advanceTimersByTimeAsync(120_000)
        await flushPromises()
        expect(fetchMock).toHaveBeenCalledTimes(homeCalls)
        expect(purchaseManagementApi.page).toHaveBeenCalledTimes(purchaseCalls)
      }
      const homeCalls = fetchMock.mock.calls.length
      const purchaseCalls = vi.mocked(purchaseManagementApi.page).mock.calls.length
      window.dispatchEvent(new Event('focus'))
      await flushPromises()
      expect(fetchMock).toHaveBeenCalledTimes(homeCalls + 3)
      expect(purchaseManagementApi.page).toHaveBeenCalledTimes(purchaseCalls + 1)
    } finally { wrapper.unmount() }
  })

  it('only presents issued sample work on the factory tab, retaining purchasing and shipment controls', async () => {
    vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
    const base = { totalCount: 0, truncated: false, businessDate: '2026-10-29', generatedAt: '', items: [] }
    const order = {id:'sample-1',developmentId:'dev-1',productName:'合成项目 · 黑色',number:'第 1 轮 · 图纸 V3',owner:'开发负责人',remark:'待开始'}
    const bundle = {
      project: { id:'dev-1', title:'合成项目', state:'ACTIVE', revision: 3 }, files: [], owner: order.owner,
      records: [
        {id:'d3',kind:'DESIGN',state:'CONFIRMED',document:{description:'正面包边'}},
        {id:order.id,kind:'SAMPLE',state:'SENT',document:{factoryOrder:true,styleName:'黑色',round:1,designVersion:3,designId:'d3',previewIds:['image-1']}},
      ],
    }
    vi.stubGlobal('fetch', vi.fn()
      .mockResolvedValueOnce({ ok:true, json:async()=>base })
      .mockResolvedValueOnce({ ok:true, json:async()=>base })
      .mockResolvedValueOnce({ ok:true, json:async()=>({...base,totalCount:1,items:[order]}) })
      .mockResolvedValueOnce({ ok:true, json:async()=>bundle }))
    const { default: DashboardView } = await import('./DashboardView.vue')
    const wrapper=mount(DashboardView, {global:{stubs:{DevelopmentImage:true,SamplingDrawing:true}}})
    await flushPromises()
    expect(wrapper.get('#tab-pending-purchases').text()).toContain('采购待接收 1')
    await wrapper.get('#tab-pending-products').trigger('click')
    await flushPromises()
    for (const term of ['新品待开发 1','开发负责人','合成项目','黑色','开始打样','正面包边','圈图提问','图纸 V3']) {
      expect(wrapper.text()).toContain(term)
    }
    for (const term of ['定型交接','历史手工待办','0 套','新品待开发管理']) expect(wrapper.text()).not.toContain(term)
    expect(wrapper.get('.factory-summary strong').text()).toBe('合成项目')
    expect(wrapper.get('.factory-summary .factory-style').text()).toBe('黑色')
    expect(wrapper.find('.overdue-badge').exists()).toBe(false)
    wrapper.unmount()
  })

  it('loads three worklists, shows full totals, SET quantities as 套, and truncated guidance', async () => {
    vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
    const base = { totalCount: 0, truncated: false, businessDate: '2026-10-15', generatedAt: '2026-10-15T01:00:00Z', items: [] }
    const fetchMock = vi.fn()
      .mockResolvedValueOnce({ ok: true, status: 200, json: async () => ({ ...base, totalCount: 11, truncated: true, items: [{ id: 'today-1', shipDate: '2026-10-15', productId: 'p1', productCode: 'P-1', productName: '今日产品', quantity: 1200, quantityUnit: 'SET', boxCount: 2, latestShipAt: '2099-10-15T10:00:00Z', status: 'ACTIVE', version: 0, createdAt: '', updatedAt: '' }] }) })
      .mockResolvedValueOnce({ ok: true, status: 200, json: async () => base })
      .mockResolvedValueOnce({ ok: true, status: 200, json: async () => base })
    vi.stubGlobal('fetch', fetchMock)
    const { default: DashboardView } = await import('./DashboardView.vue')
    const wrapper = mount(DashboardView)
    await flushPromises()

    expect(fetchMock).toHaveBeenCalledTimes(6)
    expect(fetchMock.mock.calls[3]?.[0]).toContain('/v1/products/p1')
    expect(wrapper.text()).toContain('今日发货 11')
    expect(wrapper.text()).toContain('1,200 套')
    expect(wrapper.text()).toContain('更多记录请前往管理页查看')
    expect(wrapper.text()).not.toContain('发货安排不代表已确认发运')
    expect(wrapper.findAll('.shipment-lane')).toHaveLength(2)
    wrapper.unmount()
  })
})
