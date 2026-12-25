import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest'
const state = vi.hoisted(() => ({ manage: true, shipped: false, transferred: false, foreign: false, remark: '小心轻放', count: 1, route: { query: {} as Record<string,string> } }))
vi.mock('vue-router', async importOriginal => ({ ...await importOriginal<typeof import('vue-router')>(), useRoute: () => state.route }))
vi.mock('@/ui/shipmentExport', () => ({ createShipmentImage: vi.fn(async () => ({ blob: new Blob(['png']), missingImages: 0 })) }))
vi.mock('@/config/runtime', () => ({ runtimeConfig: { authMode: 'password' } }))
vi.mock('@/state/session', () => ({ session: { canAccess: () => state.manage } }))
vi.mock('@/api/domain', () => ({ domainApi: { product: vi.fn(async () => ({ id: 'p1', variants: [] })) } }))
vi.mock('@/api/dashboard', () => ({ dashboardApi: {
  home: vi.fn(async (kind: string) => {
    const item = { id: 't1', productId: 'p1', variantId: 'v1', customerProduct: { id: 'v1', customerId: 'c1', customerName: '合成客户', productId: 'p1', variantId: 'v1', customerProductCode: 'CP-1', requirements: '' }, productName: '测试产品', productCode: 'P1', quantity: 5, boxCount: 2, remark: state.remark, version: 4, shipmentType: state.foreign ? 'FBA' : 'DOMESTIC', ...(state.foreign ? { fba: { labelCode: 'SYN-LABEL', unitsPerBox: 3, batch: { id: 'synthetic-batch', details: { name: '不展示的批次', market: '不展示的站点' } } } } : {}),
      status: kind === 'today-shipments' ? 'ACTIVE' : 'PENDING', shipDate: '2026-10-16', plannedShipDate: '2026-10-17', latestShipAt: '2026-10-20T15:59:00Z' }
    const items = kind === 'pending-products' || (state.transferred && kind === 'pending-shipments') || (state.shipped && kind === 'today-shipments') ? [] : Array.from({ length: state.count }, (_, i) => ({ ...item, id: `t${i + 1}` }))
    return { items, totalCount: items.length, truncated: false, businessDate: '2026-10-16' }
  }), documents: vi.fn(async () => []), dispatch: vi.fn(), transferToToday: vi.fn(), statistics: vi.fn(),
} }))
import { dashboardApi, type TodayShipment, type PendingShipment } from '@/api/dashboard'
import { domainApi } from '@/api/domain'
import { createShipmentImage } from '@/ui/shipmentExport'
import DashboardView from './DashboardView.vue'
import ShipmentStatisticsView from './ShipmentStatisticsView.vue'
const wrappers: ReturnType<typeof mount>[] = []
function home() { const wrapper = mount(DashboardView, { global: { stubs: { RouterLink: true } } }); wrappers.push(wrapper); return wrapper }
beforeEach(() => { HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false }; state.manage = true; state.shipped = false; state.transferred = false; state.foreign = false; state.remark = '小心轻放'; vi.mocked(dashboardApi.transferToToday).mockReset(); vi.mocked(dashboardApi.dispatch).mockReset(); state.count = 1; state.route.query = {}; vi.clearAllMocks() })
afterEach(() => wrappers.splice(0).forEach(w => w.unmount()))
describe('homepage transfer to today', () => {
  it('locates deadlines across both lanes without filtering the selection or sending shipments', async () => {
    const base = (await dashboardApi.home('today-shipments')).items[0]!
    const rows = [
      { ...base, id: 'tomorrow', boxCount: 8, latestShipAt: '2026-10-16T16:00:00Z' },
      { ...base, id: 'local', boxCount: 2, latestShipAt: '2026-10-16T15:59:59Z' },
      { ...base, id: 'foreign', boxCount: 11, shipmentType: 'FBA', latestShipAt: '2026-10-15T16:00:00Z' },
    ]
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({
      items: rows, totalCount: 12, truncated: true, businessDate: '2026-10-16',
    } as never)
    const wrapper = home()
    await flushPromises()
    expect(wrapper.get('#tab-today-shipments').text()).toContain('今日发货 12')
    expect(wrapper.get('.shipment-lane--domestic .shipment-lane-heading').text()).toContain('2 项 · 10 箱')
    expect(wrapper.get('.shipment-lane--foreign .shipment-lane-heading').text()).toContain('1 项 · 11 箱')
    await wrapper.get('[aria-label="全选国内今日发货"]').setValue(true)
    const reminder = wrapper.get('.dashboard-deadline')
    expect(reminder.text()).toBe('本页今天截止 2')
    for (const id of ['local', 'foreign', 'local']) {
      await reminder.trigger('click')
      await flushPromises()
      expect(wrapper.get('.home-shipment-card.is-located').attributes('data-shipment-id')).toBe(id)
      expect(wrapper.findAll('.home-shipment-card')).toHaveLength(3)
      expect(wrapper.findAll('.home-shipment-card.is-selected')).toHaveLength(2)
    }
    expect(dashboardApi.dispatch).not.toHaveBeenCalled()
    expect(createShipmentImage).not.toHaveBeenCalled()
  })
  it('opens an overdue pending row for a read-only user without adding transfer controls', async () => {
    state.manage = false
    const pending = await dashboardApi.home('pending-shipments')
    vi.mocked(dashboardApi.home)
      .mockResolvedValueOnce({ ...pending, items: [], totalCount: 0 } as never)
      .mockResolvedValueOnce({ ...pending, items: [{ ...pending.items[0], latestShipAt: '2000-01-01T12:00:00Z' }] } as never)
    const wrapper = home()
    await flushPromises()
    await wrapper.get('.dashboard-deadline.is-late').trigger('click')
    await flushPromises()
    expect(wrapper.get('#tab-pending-shipments').attributes('aria-selected')).toBe('true')
    expect(wrapper.get('.home-shipment-card.is-located').text()).toContain('已超时')
    expect(wrapper.find('.home-transfer-button, .shipment-card-select, .shipment-export-button').exists()).toBe(false)
    expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
  })
  async function pendingHome() {
    const wrapper = home(); await flushPromises()
    await wrapper.get('#tab-pending-shipments').trigger('click'); await flushPromises()
    return wrapper
  }
  it('keeps the remaining FBA boxes on refresh failure and retries the original partial request', async () => {
    state.foreign = true
    const wrapper = await pendingHome()
    await wrapper.get('.home-transfer-button').trigger('click')
    const boxes = () => wrapper.get('input[aria-label="发货箱数"]')
    await boxes().setValue('3')
    expect(wrapper.get('button[form="home-transfer-form"]').attributes('disabled')).toBeDefined()
    await wrapper.get('#home-transfer-form').trigger('submit')
    expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
    await boxes().setValue('1')
    expect(wrapper.get('.box-transfer__totals').text()).toContain('3 套')
    expect(wrapper.get('.box-transfer__totals').text()).toContain('1 箱 · 2 套')
    vi.mocked(dashboardApi.transferToToday).mockRejectedValueOnce(new Error('timeout'))
    await wrapper.get('#home-transfer-form').trigger('submit')
    await flushPromises()
    await wrapper.get('dialog [aria-label="关闭"]').trigger('click')
    await wrapper.get('.home-transfer-button').trigger('click')
    expect(boxes().attributes('disabled')).toBeDefined()
    vi.mocked(dashboardApi.transferToToday).mockResolvedValueOnce({ id: 'sub', shipDate: '2026-10-16' } as never)
    vi.mocked(dashboardApi.home).mockRejectedValueOnce(new Error('offline'))
    await wrapper.get('#home-transfer-form').trigger('submit')
    await flushPromises()
    const calls = vi.mocked(dashboardApi.transferToToday).mock.calls
    expect(calls[1]).toEqual(calls[0])
    expect(calls[0]?.[1]).toMatchObject({ quantity: 3, boxCount: 1, version: 4 })
    expect(wrapper.get('.shipment-card-metric--quantity strong').text()).toBe('2')
    expect(wrapper.findAll('.shipment-card-metric strong')[1]!.text()).toBe('1')
    expect(wrapper.find('.home-transfer-button').exists()).toBe(true)
  })
  it.each(['DOMESTIC', 'FBA'])('confirms %s quantities and remark, prevents double submission and reports success', async type => {
    state.foreign = type === 'FBA'
    let resolve!: (value: never) => void
    vi.mocked(dashboardApi.transferToToday).mockImplementation(() => new Promise(done => { resolve = done }))
    const wrapper = await pendingHome()
    const card = wrapper.get('.home-shipment-card')
    expect(card.text()).not.toContain('SKU：')
    if (type === 'FBA') { expect(card.find('.shipment-card-customer').exists()).toBe(false); expect(card.text()).not.toContain('CP-1') }
    else { expect(card.text()).not.toContain('合成客户'); expect(card.get('.shipment-card-customer').text()).toBe('客户编码：CP-1') }
    expect(card.get('.shipment-card-metric--quantity strong').text()).toBe('5')
    expect(card.findAll('.shipment-card-metric strong')[1]!.text()).toBe('2')
    expect(wrapper.get('.home-transfer-button svg').attributes('aria-hidden')).toBe('true')
    expect(wrapper.get('.home-transfer-button').text()).toBe('今日发货')
    await wrapper.get('.home-transfer-button').trigger('click')
    expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
    expect(wrapper.get('dialog').text()).toContain('小心轻放')
    await wrapper.get('#home-transfer-form').trigger('submit')
    await wrapper.get('#home-transfer-form').trigger('submit')
    expect(dashboardApi.transferToToday).toHaveBeenCalledTimes(1)
    expect(dashboardApi.transferToToday).toHaveBeenCalledWith('t1', expect.objectContaining({ quantity: 5, boxCount: 2, remark: '小心轻放', version: 4 }), expect.any(String))
    expect(wrapper.get('button[form="home-transfer-form"]').attributes('disabled')).toBeDefined()
    state.transferred = true; resolve({ id: 'today-new', shipDate: '2026-10-16' } as never); await flushPromises()
    expect(wrapper.find('dialog').exists()).toBe(false)
    expect(wrapper.find('.home-transfer-button').exists()).toBe(false)
    expect(wrapper.text()).toContain('已转入今日发货')
    expect(dashboardApi.dispatch).not.toHaveBeenCalled()
  })
  it('cancels without writes and retains the original payload and key when retrying a failed request', async () => {
    vi.mocked(dashboardApi.transferToToday).mockRejectedValue(new Error('offline'))
    const wrapper = await pendingHome()
    await wrapper.get('.home-transfer-button').trigger('click')
    await wrapper.get('dialog [aria-label="关闭"]').trigger('click')
    expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
    await wrapper.get('.home-transfer-button').trigger('click')
    await wrapper.get('#home-transfer-form').trigger('submit'); await flushPromises()
    expect(wrapper.get('dialog [role="alert"]').text()).toContain('转入结果暂未确认')
    await wrapper.get('#home-transfer-form').trigger('submit'); await flushPromises()
    const calls = vi.mocked(dashboardApi.transferToToday).mock.calls
    expect(calls).toHaveLength(2); expect(calls[1]).toEqual(calls[0])
    expect(wrapper.find('.home-transfer-button').exists()).toBe(true)
  })
  it('preserves successful transfer feedback and removes the row even when list refresh fails', async () => {
    const wrapper = await pendingHome()
    vi.mocked(dashboardApi.transferToToday).mockResolvedValueOnce({ id: 'today-new', shipDate: '2026-10-16' } as never)
    vi.mocked(dashboardApi.home).mockRejectedValueOnce(new Error('refresh offline'))
    await wrapper.get('.home-transfer-button').trigger('click')
    await wrapper.get('#home-transfer-form').trigger('submit'); await flushPromises()
    expect(wrapper.find('dialog').exists()).toBe(false)
    expect(wrapper.find('.home-transfer-button').exists()).toBe(false)
    expect(wrapper.text()).toContain('已转入今日发货')
    expect(wrapper.text()).toContain('工作台数据加载失败')
    expect(dashboardApi.transferToToday).toHaveBeenCalledTimes(1)
  })
  it('hides transfer actions from readers and disables unbound legacy rows', async () => {
    state.manage = false
    const reader = await pendingHome()
    expect(reader.find('.home-transfer-button').exists()).toBe(false)
    state.manage = true
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({ items: [], totalCount: 0 } as never)
      .mockResolvedValueOnce({ items: [{ id: 'legacy', productId: 'p1', productName: '历史产品', status: 'PENDING', quantity: 2, boxCount: 1 }], totalCount: 1 } as never)
    const manager = await pendingHome()
    expect(manager.get('.home-transfer-button').attributes('disabled')).toBeDefined()
    expect(manager.get('.home-transfer-button').attributes('title')).toContain('补选客户商品')
    expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
  })
})
describe('homepage dispatch confirmation', () => {
  it.each(['DOMESTIC', 'FBA'])('confirms selected %s records once and cancels without writes', async type => {
    state.foreign = type === 'FBA'
    let resolve!: (value: never) => void
    vi.mocked(dashboardApi.dispatch).mockImplementation(() => new Promise(done => { resolve = done }))
    const wrapper = home(); await flushPromises()
    expect(wrapper.get('.shipment-dispatch-button').attributes('disabled')).toBeDefined()
    await wrapper.get('.home-shipment-card input').setValue(true)
    await wrapper.get('.shipment-dispatch-button').trigger('click')
    const dialog = () => wrapper.get('dialog[aria-label="确认发货"]')
    expect(dialog().text()).toContain('小心轻放')
    expect(dialog().text()).toContain('发货数量：5')
    await dialog().get('[aria-label="关闭"]').trigger('click')
    expect(dashboardApi.dispatch).not.toHaveBeenCalled()
    await wrapper.get('.shipment-dispatch-button').trigger('click')
    await wrapper.get('#home-dispatch-form').trigger('submit')
    await wrapper.get('#home-dispatch-form').trigger('submit')
    expect(dashboardApi.dispatch).toHaveBeenCalledExactlyOnceWith('t1', 4, expect.any(String))
    expect(wrapper.get('button[form="home-dispatch-form"]').attributes('disabled')).toBeDefined()
    expect(wrapper.get('.home-shipment-card input').attributes('disabled')).toBeDefined()
    state.shipped = true; resolve({} as never); await flushPromises()
    expect(wrapper.find('dialog').exists()).toBe(false)
    expect(wrapper.findAll('.home-shipment-card')).toHaveLength(0)
    expect(wrapper.text()).toContain('发货已确认，已计入发货统计')
  })
  it('dispatches a selected lane and retries only the remaining record with its original key', async () => {
    state.count = 2
    const today = await dashboardApi.home('today-shipments')
    vi.mocked(dashboardApi.home).mockResolvedValueOnce(today)
    vi.mocked(dashboardApi.dispatch).mockResolvedValueOnce({} as never).mockRejectedValueOnce(new Error('offline')).mockImplementationOnce(async () => { state.shipped = true; return {} as never })
    const wrapper = home(); await flushPromises()
    expect(wrapper.findAll('.domestic-shipment-rows .home-shipment-card')).toHaveLength(2)
    expect(wrapper.findAll('.fba-product-grid .home-shipment-card')).toHaveLength(0)
    await wrapper.get('[aria-label="全选国内今日发货"]').setValue(true)
    await wrapper.get('.shipment-dispatch-button').trigger('click')
    await wrapper.get('#home-dispatch-form').trigger('submit'); await flushPromises()
    expect(wrapper.findAll('.shipment-transfer-summary')).toHaveLength(1)
    expect(wrapper.findAll('.home-shipment-card')).toHaveLength(1)
    expect(wrapper.get('dialog [role="alert"]').text()).toContain('暂未确认')
    const firstCalls = vi.mocked(dashboardApi.dispatch).mock.calls
    expect(firstCalls.map(call => call[0])).toEqual(['t1', 't2'])
    expect(firstCalls[0]![2]).not.toBe(firstCalls[1]![2])
    await wrapper.get('#home-dispatch-form').trigger('submit'); await flushPromises()
    const calls = vi.mocked(dashboardApi.dispatch).mock.calls
    expect(calls.map(call => call[0])).toEqual(['t1', 't2', 't2'])
    expect(calls[2]).toEqual(calls[1])
    expect(wrapper.find('dialog').exists()).toBe(false)
  })
  it('keeps successful dispatch visible even when refreshing the list fails', async () => {
    const wrapper = home(); await flushPromises()
    vi.mocked(dashboardApi.dispatch).mockResolvedValueOnce({} as never)
    vi.mocked(dashboardApi.home).mockRejectedValueOnce(new Error('refresh offline'))
    await wrapper.get('.home-shipment-card input').setValue(true)
    await wrapper.get('.shipment-dispatch-button').trigger('click')
    await wrapper.get('#home-dispatch-form').trigger('submit'); await flushPromises()
    expect(wrapper.find('dialog').exists()).toBe(false)
    expect(wrapper.findAll('.home-shipment-card')).toHaveLength(0)
    expect(wrapper.text()).toContain('发货已确认，已计入发货统计')
    expect(wrapper.text()).toContain('工作台数据加载失败')
    expect(dashboardApi.dispatch).toHaveBeenCalledTimes(1)
  })
})
describe('home shipment overview', () => {
  it.each(['domestic', 'foreign'])('shows only the deadline date on both %s shipment lists', async lane => {
    state.foreign = lane === 'foreign'
    const wrapper = home()
    await flushPromises()
    for (const scope of ['today-shipments', 'pending-shipments']) {
      await wrapper.get(`#tab-${scope}`).trigger('click')
      await flushPromises()
      const card = wrapper.get(`.shipment-lane--${lane} .home-shipment-card`)
      expect(card.get('.shipment-card-latest').text()).toBe('最晚 2026-10-20')
      expect(card.text()).not.toContain('2026-10-16')
      expect(card.text()).not.toContain('2026-10-17')
    }
  })
  it('shows dispatch and pending transfer only for managers', async () => {
    for (const manage of [false,true]) {
      state.manage=manage
      const wrapper=home();await flushPromises()
      expect(wrapper.find('.shipment-dispatch-button').exists()).toBe(manage)
      await wrapper.get('#tab-pending-shipments').trigger('click');await flushPromises()
      expect(wrapper.find('.home-transfer-button').exists()).toBe(manage)
      expect(wrapper.findAllComponents({name:'RouterLink'}).some(link=>link.props('to')==='/dashboard-maintenance/pending-shipments')).toBe(true)
      expect(dashboardApi.dispatch).not.toHaveBeenCalled();expect(dashboardApi.transferToToday).not.toHaveBeenCalled()
    }
  })
  it('selects all eligible records for export and excludes unbound historical rows', async () => {
    state.count=12
    const wrapper=home();await flushPromises()
    expect(wrapper.findAll('.home-shipment-card')).toHaveLength(12)
    await wrapper.get('[aria-label="全选国内今日发货"]').setValue(true)
    expect(wrapper.findAll('.home-shipment-card input').every(input=>(input.element as HTMLInputElement).checked)).toBe(true)
    await wrapper.findAll('.home-shipment-card input')[0]!.setValue(false)
    expect((wrapper.get('[aria-label="全选国内今日发货"]').element as HTMLInputElement).indeterminate).toBe(true)
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({items:[{id:'legacy',productId:'p1',productName:'旧父体',quantity:2,boxCount:1,latestShipAt:'2099-01-01T00:00:00Z'}],totalCount:1} as never)
    const legacy=home();await flushPromises()
    expect(legacy.get('.home-shipment-card input').attributes('disabled')).toBeDefined()
    await legacy.get('[aria-label="全选国内今日发货"]').setValue(true)
    expect(legacy.get('.shipment-export-button').attributes('disabled')).toBeDefined()
    expect(legacy.get('.shipment-dispatch-button').attributes('disabled')).toBeDefined()
  })
  it('groups foreign variants without merging shipment lines and exports them in display order', async () => {
    URL.createObjectURL = vi.fn(() => 'blob:family-export'); URL.revokeObjectURL = vi.fn()
    const base = (await dashboardApi.home('today-shipments')).items[0]!
    const line = (id: string, productId: string, variantId: string) => ({
      ...base, id, productId, variantId, shipmentType: 'FBA', productName: '同名商品', remark: '',
      fba: { batch: { id, details: {} }, labelCode: id },
    })
    const items = [line('first', 'a', 'v1'), line('other', 'b', 'v3'), line('grey', 'a', 'v2'), line('again', 'a', 'v1')]
    vi.mocked(domainApi.product).mockResolvedValueOnce({ id: 'a', productName: '围栏垫', variants: [] } as never)
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({ items, totalCount: items.length, businessDate: '2026-10-16' } as never)
    const wrapper = home(); await flushPromises()
    expect(domainApi.product).toHaveBeenCalledTimes(2)
    expect(wrapper.findAll('.shipment-family')).toHaveLength(2)
    expect(wrapper.get('.shipment-family-heading').text()).toContain('围栏垫')
    expect(wrapper.get('.shipment-family-heading').text()).toContain('2 个变体 · 3 条')
    expect(wrapper.findAll('.shipment-card-remark').map(el => el.text())).toEqual(items.map(() => '备注：—'))
    const expected = ['first', 'again', 'grey', 'other']
    expect(wrapper.findAll('.shipment-card-label strong').map(el => el.text())).toEqual(expected)
    await wrapper.get('[aria-label="全选国外今日发货"]').setValue(true)
    await wrapper.get('.shipment-export-button').trigger('click'); await flushPromises()
    expect(vi.mocked(createShipmentImage).mock.calls[0]![0].map(row => row.id)).toEqual(expected)
  })
  it('keeps domestic and foreign selections mutually exclusive for individual and lane selection', async () => {
    URL.createObjectURL = vi.fn(() => 'blob:lane-export'); URL.revokeObjectURL = vi.fn()
    const base = (await dashboardApi.home('today-shipments')).items[0]!
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({items:[base,{...base,id:'f1',shipmentType:'FBA'},{...base,id:'f2',shipmentType:'FBA'}],totalCount:3,businessDate:'2026-10-16'} as never)
    const wrapper=home();await flushPromises()
    const domestic=wrapper.get('.shipment-lane--domestic .home-shipment-card input'),foreign=wrapper.findAll('.shipment-lane--foreign .home-shipment-card input')
    await wrapper.get('[aria-label="全选国内今日发货"]').setValue(true)
    expect((domestic.element as HTMLInputElement).checked).toBe(true)
    await foreign[0]!.setValue(true)
    expect((domestic.element as HTMLInputElement).checked).toBe(false)
    expect((wrapper.get('[aria-label="全选国外今日发货"]').element as HTMLInputElement).indeterminate).toBe(true)
    expect(wrapper.get('.shipment-selected-count').text()).toContain('已选国外')
    await wrapper.get('[aria-label="全选国外今日发货"]').setValue(true)
    expect(foreign.every(input=>(input.element as HTMLInputElement).checked)).toBe(true)
    await wrapper.get('.shipment-export-button').trigger('click');await flushPromises()
    expect(vi.mocked(createShipmentImage).mock.calls.at(-1)![0].map(item=>item.id)).toEqual(['f1','f2'])
    expect(wrapper.get('a[download]').attributes('download')).toBe('国外今日发货清单_2026-10-16.png')
    await wrapper.findAll('button').find(b=>b.text()==='关闭')!.trigger('click')
    await domestic.setValue(true)
    expect(foreign.every(input=>!(input.element as HTMLInputElement).checked)).toBe(true)
    expect(wrapper.get('.shipment-selected-count').text()).toContain('已选国内')
    expect(wrapper.find('.shipment-home-footer input[type="checkbox"]').exists()).toBe(false)
  })
  it('requires selection, highlights export in green and exports only selected rows', async () => {
    state.count = 2
    URL.createObjectURL = vi.fn(() => 'blob:shipment-export'); URL.revokeObjectURL = vi.fn()
    const wrapper = home(); await flushPromises()
    expect(wrapper.get('.shipment-export-button').attributes('disabled')).toBeDefined()
    expect(wrapper.get('.shipment-export-button').text()).toBe('导出图片')
    const pdfButton = wrapper.get('.shipment-label-export-button')
    expect(pdfButton.classes()).toContain('secondary-action')
    expect(pdfButton.attributes('disabled')).toBeDefined()
    expect(pdfButton.classes()).not.toContain('is-selected')
    expect(wrapper.get('.shipment-export-button').classes()).not.toContain('is-selected')
    await wrapper.get('.shipment-export-button').trigger('click'); await flushPromises()
    expect(createShipmentImage).not.toHaveBeenCalled()
    await wrapper.findAll('.home-shipment-card input')[1]!.setValue(true)
    expect(wrapper.get('.shipment-export-button').classes()).toContain('is-selected')
    expect(pdfButton.classes()).toContain('is-selected')
    expect(pdfButton.attributes('disabled')).toBeUndefined()
    expect(wrapper.get('.home-shipment-card').text()).not.toContain('合成客户')
    expect(wrapper.get('.shipment-card-customer').text()).toBe('客户编码：CP-1')
    expect(wrapper.get('.home-shipment-card').text()).not.toContain('SKU：')
    await wrapper.findAll('button').find(b => b.text() === '导出图片')!.trigger('click'); await flushPromises()
    expect(vi.mocked(createShipmentImage).mock.calls[0]![0].map(item => item.id)).toEqual(['t2'])
    expect(wrapper.get('a[download]').attributes('download')).toBe('今日发货清单_2026-10-16.png')
    await wrapper.findAll('button').find(b => b.text() === '关闭')!.trigger('click')
    await wrapper.findAll('.home-shipment-card input')[1]!.setValue(false)
    expect(wrapper.get('.shipment-export-button').attributes('disabled')).toBeDefined()
    expect(dashboardApi.dispatch).not.toHaveBeenCalled()
  })
  it.each(['today-shipments', 'pending-shipments'] as const)('keeps the remark field on each foreign %s row, independent of requirements', async kind => {
    state.foreign = true
    const base = (await dashboardApi.home<TodayShipment | PendingShipment>(kind)).items[0]!
    const items = [
      { ...base, id: 'plain', remark: '原文 <包装>' },
      { ...base, id: 'empty', remark: undefined },
      { ...base, id: 'requirements', remark: '  ', customerProduct: { ...base.customerProduct, requirements: '独立包装' } },
      { ...base, id: 'rich', remark: '防压\n轻放', remarkFormat: '33000', customerProduct: { ...base.customerProduct, requirements: '防压\r\n轻放 ' } },
    ]
    if (kind === 'pending-shipments') vi.mocked(dashboardApi.home).mockResolvedValueOnce(await dashboardApi.home('today-shipments'))
    vi.mocked(dashboardApi.home).mockResolvedValueOnce({ items, totalCount: items.length, businessDate: '2026-10-16' } as never)
    const view = home()
    await flushPromises()
    if (kind === 'pending-shipments') await view.get('#tab-pending-shipments').trigger('click')
    const cards = view.findAll('.home-shipment-card--fba')
    expect(cards).toHaveLength(4)
    expect(cards.map(card => card.get('.shipment-card-remark > span:first-child').text())).toEqual([
      '备注：原文 <包装>', '备注：—', '备注：—', '备注：防压\n轻放',
    ])
    expect(cards[2]!.get('.shipment-card-remark').text()).toContain('特殊需求：独立包装')
    expect(cards[3]!.get('.shipment-card-remark .is-red.is-bold').text()).toBe('防压')
    expect(cards[3]!.get('.shipment-card-remark').text()).toBe('备注：防压\n轻放')
  })
  it('labels product documents and always shows an explicit remark field', async () => {
    const wrapper = home(); await flushPromises()
    expect(wrapper.get('.shipment-card-remark').text()).toBe('备注：小心轻放')
    expect(wrapper.findAll('.shipment-document-kind').map(node => node.text())).toEqual(['商品标', '外箱标'])
    state.remark = ''
    const empty = home(); await flushPromises()
    await empty.get('#tab-pending-shipments').trigger('click'); await flushPromises()
    expect(empty.get('.shipment-card-remark').text()).toBe('备注：—')
    expect(empty.get('strong.shipment-card-latest').text()).toBe('最晚 2026-10-20')
  })
  it('hides label generation from readers while showing both lanes and deadlines', async () => {
    state.manage=false
    const wrapper=home();await flushPromises()
    expect(wrapper.find('.shipment-label-export-button').exists()).toBe(false)
    await wrapper.get('#tab-pending-shipments').trigger('click');await flushPromises()
    expect(wrapper.get('.shipment-card-deadline').text()).toContain('最晚 2026-10-20')
    expect(wrapper.findAll('.shipment-lane')).toHaveLength(2)
  })
})
describe('shipment statistics', () => {
  it('shows totals and snapshots and validates date filters as a toast', async () => {
    state.route.query = { orderId: 'synthetic-order' }
    vi.mocked(dashboardApi.statistics).mockResolvedValue({ summary: { records: 1, quantity: 5, boxCount: 2, products: 1 }, daily: [], products: [],
      details: { items: [{ id: 'dispatch-1', productName: '产品快照', productCode: 'P1', skuCodes: 'SKU1', quantity: 5, boxCount: 2, actorName: '操作员', dispatchedAt: '2026-10-16T01:00:00Z', remark: '发货备注' }], page: 0, size: 20, totalElements: 1, totalPages: 1 } } as never)
    const wrapper = mount(ShipmentStatisticsView, { global: { stubs: { RouterLink: true } } }); wrappers.push(wrapper); await flushPromises()
    expect(dashboardApi.statistics).toHaveBeenCalledWith(expect.objectContaining({ orderId: 'synthetic-order' }))
    expect(wrapper.text()).toContain('发货 SKU / 历史父体数'); expect(wrapper.text()).toContain('产品快照'); expect(wrapper.text()).toContain('发货备注')
    const dates = wrapper.findAll('input[type="date"]')
    await dates[0]!.setValue('2026-10-20'); await dates[1]!.setValue('2026-10-16')
    await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(dashboardApi.statistics).toHaveBeenCalledTimes(1)
    expect(wrapper.get('.success-toast--error').text()).toContain('开始日期不能晚于结束日期')
  })
})
