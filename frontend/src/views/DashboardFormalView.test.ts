import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/config/runtime', () => ({ runtimeConfig: { apiBaseUrl: 'http://api.test/api', authMode: 'password' } }))
vi.mock('@/state/session', () => ({ session: { canAccess: () => true } }))
vi.mock('@/api/purchaseManagement', async importOriginal => ({...await importOriginal<typeof import('@/api/purchaseManagement')>(), purchaseManagementApi: { page: vi.fn(async () => ({items:[{id:'synthetic-order',status:'SUBMITTED',orderNo:'SYN-PO',supplierName:'合成供应商',createdAt:'2026-11-10',lines:[]}],total:1,page:0,size:10})) } }))
vi.mock('vue-router', () => ({ onBeforeRouteLeave:vi.fn(), RouterLink: { name:'RouterLink', props: ['to'], template: '<a><slot /></a>' } }))

describe('DashboardView in formal mode', () => {
  afterEach(() => { vi.unstubAllGlobals(); vi.useRealTimers() })

  it('does not periodically reload any home tab and still supports manual refresh', async () => {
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
        const homeCalls = fetchMock.mock.calls.length
        const purchaseCalls = vi.mocked(purchaseManagementApi.page).mock.calls.length
        await vi.advanceTimersByTimeAsync(120_000)
        await flushPromises()
        expect(fetchMock).toHaveBeenCalledTimes(homeCalls)
        expect(purchaseManagementApi.page).toHaveBeenCalledTimes(purchaseCalls)
      }
      const homeCalls = fetchMock.mock.calls.length
      const purchaseCalls = vi.mocked(purchaseManagementApi.page).mock.calls.length
      await wrapper.get('.page-actions button').trigger('click')
      await flushPromises()
      expect(fetchMock).toHaveBeenCalledTimes(homeCalls + 3)
      expect(purchaseManagementApi.page).toHaveBeenCalledTimes(purchaseCalls + 1)
    } finally { wrapper.unmount() }
  })

  it('links approved development rows and production management', async () => {
    vi.stubGlobal('matchMedia', vi.fn(() => ({ matches: true, addEventListener: vi.fn(), removeEventListener: vi.fn() })))
    const base = { totalCount: 0, truncated: false, businessDate: '2026-10-29', generatedAt: '', items: [] }
    vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce({ ok:true, json:async()=>base }).mockResolvedValueOnce({ ok:true, json:async()=>base }).mockResolvedValueOnce({ ok:true, json:async()=>({...base,totalCount:1,items:[
      {id:'dev-1',developmentId:'dev-1',productName:'联动项目',number:'ND-1',owner:'开发负责人',developmentState:'ACTIVE',stage:2,expectedCompletionDate:null,expectedQuantity:null},
    ]}) }))
    const { default: DashboardView } = await import('./DashboardView.vue')
    const wrapper=mount(DashboardView);await flushPromises()
    expect(wrapper.get('#tab-pending-purchases').text()).toContain('采购待接收 1')
    await wrapper.get('#tab-pending-products').trigger('click');await flushPromises()
    expect(wrapper.text()).toContain('新品待开发 1');expect(wrapper.text()).toContain('开发负责人');expect(wrapper.text()).toContain('定型交接');expect(wrapper.text()).toContain('待安排');expect(wrapper.text()).not.toContain('历史手工待办');expect(wrapper.text()).not.toContain('0 套');expect(wrapper.find('.overdue-badge').exists()).toBe(false)
    const destinations=wrapper.findAllComponents({name:'RouterLink'}).map(link=>link.props('to'))
    expect(destinations).toContain('/product-development/dev-1');expect(destinations).toContain('/product-development');wrapper.unmount()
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
    expect(wrapper.text()).toContain('仅展示前 10 条')
    expect(wrapper.text()).toContain('当日安排，不代表已确认出库')
    expect(wrapper.findAll('th').map(th => th.text())).toEqual(['', '发货 / 最晚日期', '产品图片', '产品名称 / SKU', '发货数量', '发货箱数', '备注', '标签 / 说明书'])
    wrapper.unmount()
  })
})
