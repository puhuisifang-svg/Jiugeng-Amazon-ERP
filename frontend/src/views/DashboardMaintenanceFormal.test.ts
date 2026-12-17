import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
const { createShipment, transferToToday, transferToPending, archive } = vi.hoisted(() => ({ createShipment: vi.fn(), transferToToday: vi.fn(), transferToPending: vi.fn(), archive: vi.fn() }))
vi.mock('@/config/runtime', () => ({ runtimeConfig: { authMode: 'password' } }))
vi.mock('@/api/dashboard', () => ({ dashboardApi: {
  page: vi.fn(async () => ({ items: [], totalPages: 0, totalElements: 0 })), history: vi.fn(async () => []), dispatch: vi.fn(), updateShipment: vi.fn(), createShipment, transferToToday, transferToPending, archive,
} }))
vi.mock('@/api/domain', () => ({ domainApi: { products: vi.fn(async () => ({ items: [
  { id: 'p1', productCode: 'P-1', productName: '测试产品', status: 'ACTIVE', variants: [{ id: 'v1', skuCode: 'SKU-1', variantName: '测试 SKU', status: 'ACTIVE', imageUrl: 'https://example.com/product.png' }] },
] })) } }))
vi.mock('@/components/ShipmentCustomerPicker.vue', () => ({ default: {
  name:'ShipmentCustomerPicker', props: ['initial','multiple','existing'], emits: ['select','add'],
  data() { return { selected: '' } },
  template: '<select v-model="selected" @change="$emit(\'select\', { id: selected, productId: \'p1\', variantId: selected })"><option value="">请选择客户商品</option><option value="v1">测试客户商品</option></select>',
} }))
import { ApiError } from '@/api/client'
import { createShipmentImage } from '@/ui/shipmentExport'
vi.mock('@/ui/shipmentExport', () => ({ createShipmentImage: vi.fn() }))
import { domainApi } from '@/api/domain'
import DashboardMaintenanceView from './DashboardMaintenanceView.vue'
import { dashboardApi, type PendingShipment, type TodayShipment } from '@/api/dashboard'
beforeEach(() => { sessionStorage.clear(); HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false } })
describe('today shipment dates', () => {
  it.each(['today-shipments','pending-shipments'] as const)('adds multiple %s products and retries only failures with the original key',async kind=>{
    createShipment.mockReset();createShipment.mockResolvedValueOnce({}).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({})
    const wrapper=mount(DashboardMaintenanceView,{props:{kind},global:{stubs:{RouterLink:true,CustomerProductImage:true}}});await flushPromises()
    await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    const picker=wrapper.findComponent({name:'ShipmentCustomerPicker'})
    const products=[{id:'cp1',productId:'p1',variantId:'v1',productName:'商品一'},{id:'cp2',productId:'p1',variantId:'v2',productName:'商品二'}]
    picker.vm.$emit('add',products);picker.vm.$emit('add',products);await flushPromises()
    expect(wrapper.findAll('.shipping-lines tbody tr')).toHaveLength(2)
    await wrapper.get('[aria-label="商品2发货数量"]').setValue(1.5)
    await wrapper.get('.operation-form').trigger('submit')
    expect(createShipment).not.toHaveBeenCalled()
    await wrapper.get('[aria-label="商品2发货数量"]').setValue(1)
    await wrapper.get('[aria-label="商品1发货数量"]').setValue(12)
    await wrapper.get('[aria-label="商品2箱数"]').setValue(3)
    for(const input of wrapper.findAll('input[type=date]'))await input.setValue('2026-11-12')
    await wrapper.get('.operation-form').trigger('submit');await flushPromises()
    expect(createShipment).toHaveBeenCalledTimes(2)
    expect(createShipment.mock.calls[0]?.[1]).toEqual(expect.objectContaining({quantity:12,customerProductId:'cp1'}))
    expect(createShipment.mock.calls[1]?.[1]).toEqual(expect.objectContaining({boxCount:3,customerProductId:'cp2'}))
    expect(wrapper.text()).toContain('已添加 1 项，1 项保存失败')
    const failed=createShipment.mock.calls[1]
    await wrapper.get('.operation-form').trigger('submit');await flushPromises()
    expect(createShipment).toHaveBeenCalledTimes(3)
    expect(createShipment.mock.calls[2]).toEqual(failed)
    expect(wrapper.find('.shipping-editor').exists()).toBe(false);wrapper.unmount()
  })
  it('filters FBA records and preserves the batch when editing a shipment line', async () => {
    const batch={id:'batch',version:0,updatedAt:'',details:{name:'合成国外批次',customerId:'c1',market:'美国站',merchant:'',warehouse:'',transport:'',destination:'',reference:''}}
    sessionStorage.setItem('shipment-lane:pending-shipments', 'FBA')
    const row={id:'fba-line',remark:'单独包装',remarkFormat:'3300',shipmentType:'FBA',fba:{batch,labelCode:'SYN-OLD',unitsPerBox:22},productId:'p1',variantId:'v1',customerProduct:{id:'cp1',customerId:'c1',customerName:'合成自营',productId:'p1',variantId:'v1',customerProductCode:'',requirements:''},productName:'合成产品',productCode:'SYN-SKU',plannedShipDate:'2026-12-14',latestShipAt:'2026-12-16T15:59:00Z',quantity:220,boxCount:10,quantityUnit:'SET',status:'PENDING',version:2} as PendingShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({items:[row],page:0,size:20,totalElements:1,totalPages:1})
    vi.mocked(dashboardApi.updateShipment).mockResolvedValueOnce(row)
    const wrapper=mount(DashboardMaintenanceView,{props:{kind:'pending-shipments'},global:{stubs:{RouterLink:true,ShipmentProductImage:true}}});await flushPromises()
    expect(wrapper.get('.worklist-remark .is-red.is-bold').text()).toBe('单独')
    expect(wrapper.text()).not.toContain('合成国外批次');expect(wrapper.text()).toContain('SYN-OLD')
    await wrapper.findAll('button').find(b=>b.text()==='编辑')!.trigger('click')
    const pack = wrapper.get('.shipping-plan-fields input[placeholder="选填"]')
    await pack.setValue(0.1)
    await wrapper.get('.operation-form').trigger('submit')
    expect(dashboardApi.updateShipment).not.toHaveBeenCalled()
    await pack.setValue(22)
    await wrapper.get('input[placeholder="如 FNSKU，选填"]').setValue('SYN-NEW')
    await wrapper.get('.operation-form').trigger('submit');await flushPromises()
    expect(dashboardApi.updateShipment).toHaveBeenCalledWith('pending-shipments','fba-line',expect.objectContaining({remark:'单独包装',remarkFormat:'3300',shipmentType:'FBA',customerProductId:'cp1',fba:{batchId:'batch',labelCode:'SYN-NEW',unitsPerBox:22,details:batch.details},latestShipTime:'2026-12-16T23:59'}),2,undefined)
    expect(wrapper.get('.new-shipment').text()).toBe('新增国外发货')
    expect(dashboardApi.page).toHaveBeenLastCalledWith('pending-shipments',expect.objectContaining({shipmentType:'FBA'}))
    wrapper.unmount()
  })
  it('confirms overdue dispatch in the fixed action column and reuses the key after failure', async () => {
    const item = { id: 'overdue', productId: 'p1', variantId: 'v1', customerProduct: { id: 'v1', customerId: 'c1', customerName: '合成客户', productId: 'p1', variantId: 'v1', customerProductCode: 'CP-1', requirements: '' }, productCode: 'SKU-1', productName: '测试 SKU', shipDate: '2020-01-01', latestShipAt: '2020-01-01T15:59:00Z', quantity: 5, boxCount: 2, status: 'ACTIVE', version: 3 } as TodayShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    vi.mocked(dashboardApi.dispatch).mockRejectedValueOnce(new Error('offline')).mockResolvedValueOnce({} as never)
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' }, global: { stubs: { RouterLink: true, ShipmentProductImage: true, ShipmentFiles: true } } })
    await flushPromises()
    expect(wrapper.find('th.shipping-actions-cell').exists()).toBe(true)
    const dispatch = () => wrapper.findAll('td.shipping-actions-cell button').find(button => button.text() === '确认发货')!
    await dispatch().trigger('click')
    expect(wrapper.get('[aria-label="确认发货"]').text()).toContain('2020-01-01')
    expect(wrapper.get('[aria-label="确认发货"]').text()).toContain('按实际确认日期')
    await wrapper.get('[aria-label="关闭发货确认"]').trigger('click')
    expect(dashboardApi.dispatch).not.toHaveBeenCalled()
    await dispatch().trigger('click')
    await wrapper.get('[aria-label="确认发货"] form').trigger('submit'); await flushPromises()
    expect(wrapper.get('[aria-label="确认发货"] [role="alert"]').text()).toContain('请重试')
    const key = vi.mocked(dashboardApi.dispatch).mock.calls[0]![2]
    await wrapper.get('[aria-label="关闭发货确认"]').trigger('click')
    await dispatch().trigger('click')
    await wrapper.get('[aria-label="确认发货"] form').trigger('submit'); await flushPromises()
    expect(dashboardApi.dispatch).toHaveBeenNthCalledWith(2, 'overdue', 3, key)
    expect(wrapper.find('[aria-label="确认发货"]').exists()).toBe(false)
    expect(wrapper.get('.success-toast').text()).toContain('按实际确认日期计入发货统计')
    wrapper.unmount()
  })
  it.each(['today-shipments', 'pending-shipments'] as const)('protects %s input from mask clicks and confirms all intentional close paths', async kind => {
    const wrapper = mount(DashboardMaintenanceView, { props: { kind }, global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    await wrapper.get('.operation-form select').setValue('v1')
    await wrapper.get('.operation-form textarea[maxlength="500"]').setValue('请勿丢失这条备注')
    await wrapper.get('.operation-form input[type="number"]').setValue(8)
    for (const input of wrapper.findAll('.operation-form input[type="date"]')) await input.setValue('2026-10-20')
    await wrapper.get('[aria-label="发货记录"]').trigger('click')
    expect(wrapper.find('[aria-label="发货记录"] form').exists()).toBe(true)
    const assertRetained = () => {
      expect((wrapper.get('.operation-form select').element as HTMLSelectElement).value).toBe('v1')
      expect((wrapper.get('.operation-form textarea[maxlength="500"]').element as HTMLInputElement).value).toBe('请勿丢失这条备注')
      expect((wrapper.get('.operation-form input[type="number"]').element as HTMLInputElement).value).toBe('8')
      for (const input of wrapper.findAll('.operation-form input[type="date"]')) expect((input.element as HTMLInputElement).value).toBe('2026-10-20')
    }
    assertRetained()
    await wrapper.get('[aria-label="关闭发货弹窗"]').trigger('click')
    expect(wrapper.get('[role="alertdialog"]').text()).toContain('要放弃本次填写吗？')
    expect(wrapper.get('.unsaved-keep').text()).toBe('继续填写')
    await wrapper.get('[role="alertdialog"]').trigger('click')
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(true)
    await wrapper.get('.unsaved-keep').trigger('click'); assertRetained()
    await wrapper.get('[aria-label="发货记录"]').trigger('keydown', { key: 'Escape' })
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(true)
    await wrapper.get('[role="alertdialog"]').trigger('cancel'); assertRetained()
    await wrapper.findAll('.operation-form button').find(button => button.text() === '取消')!.trigger('click')
    await wrapper.get('.unsaved-discard').trigger('click')
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
    expect(createShipment).not.toHaveBeenCalled()
    await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    expect((wrapper.get('.operation-form select').element as HTMLSelectElement).value).toBe('')
    await wrapper.get('[aria-label="关闭发货弹窗"]').trigger('click')
    expect(wrapper.find('.operation-dialog').exists()).toBe(false)
    wrapper.unmount()
  })
  it('blocks closing during save and retains input after failed save', async () => {
    let failSave!: (error: Error) => void
    createShipment.mockImplementationOnce(() => new Promise((_resolve, reject) => { failSave = reject }))
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' }, global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises(); await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    await wrapper.get('.operation-form select').setValue('v1')
    await wrapper.get('.operation-form textarea[maxlength="500"]').setValue('失败后保留')
    await wrapper.get('.operation-form').trigger('submit')
    expect(wrapper.get('[aria-label="关闭发货弹窗"]').attributes('disabled')).toBeDefined()
    expect(wrapper.findAll('.operation-form button').find(button => button.text() === '取消')!.attributes('disabled')).toBeDefined()
    await wrapper.get('[aria-label="发货记录"]').trigger('click')
    await wrapper.get('[aria-label="发货记录"]').trigger('keydown', { key: 'Escape' })
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    failSave(new Error('offline')); await flushPromises()
    expect((wrapper.get('.operation-form textarea[maxlength="500"]').element as HTMLInputElement).value).toBe('失败后保留')
    expect(wrapper.text()).toContain('保存失败')
    await wrapper.get('[aria-label="关闭发货弹窗"]').trigger('click')
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(true)
    wrapper.unmount()
  })
  it('requires explicit SKU selection for legacy pending records', async () => {
    const item = { id: 'legacy', productId: 'p1', productName: '旧父体', productCode: 'P-1', plannedShipDate: '2026-10-17', latestShipAt: '2026-10-20T15:59:00Z', quantity: 2, boxCount: 1, status: 'PENDING', version: 0 } as PendingShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' }, global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '转到今日发货')!.trigger('click')
    expect(transferToToday).not.toHaveBeenCalled()
    expect(wrapper.get('.success-toast--error').text()).toContain('请先编辑补选')
    await wrapper.findAll('td button').find(button => button.text() === '编辑')!.trigger('click')
    expect((wrapper.get('.operation-form select').element as HTMLSelectElement).value).toBe('')
    await wrapper.get('.operation-form').trigger('submit'); await flushPromises()
    expect(wrapper.text()).toContain('请选择客户商品')
    wrapper.unmount()
  })
  it('shows old and new values in shipment history', async () => {
    const item = { id: 'pending-history', productId: 'p1', productName: '测试产品', plannedShipDate: '2026-10-17', latestShipAt: '2026-10-20T15:59:00Z', quantity: 5, boxCount: 2, status: 'PENDING', version: 1 } as PendingShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    vi.mocked(dashboardApi.history).mockResolvedValueOnce([{ id: 'audit-1', action: 'DASHBOARD_PENDING_SHIPMENT_UPDATE', actorLoginName: 'tester', actorDisplayName: '测试人员', occurredAt: '2026-10-17T00:00:00Z', detail: '更新待发货安排', beforeValue: { quantity: 3, remark: '旧备注' }, afterValue: { quantity: 5, remark: '新备注' } }])
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' }, global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    await wrapper.get('.shipment-history-button').trigger('click')
    await flushPromises()
    expect(wrapper.get('[aria-label="资源历史记录"]').text()).toContain('发货数量：3 → 5')
    expect(wrapper.get('[aria-label="资源历史记录"]').text()).toContain('备注：旧备注 → 新备注')
    wrapper.unmount()
  })
  it('shows invalid date ranges as a toast and clears filters when switching lists', async () => {
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    const form = wrapper.get('.dashboard-filters')
    await form.get('input[maxlength="128"]').setValue('旧页面搜索')
    const dates = form.findAll('input[type="date"]')
    await dates[0]!.setValue('2026-10-20')
    await dates[1]!.setValue('2026-10-17')
    const calls = vi.mocked(dashboardApi.page).mock.calls.length
    await form.trigger('submit')
    expect(dashboardApi.page).toHaveBeenCalledTimes(calls)
    expect(wrapper.get('.success-toast--error').text()).toContain('开始日期不能晚于结束日期')
    expect(wrapper.find('.data-state--error').exists()).toBe(false)
    await wrapper.setProps({ kind: 'pending-shipments' })
    await flushPromises()
    expect(dashboardApi.page).toHaveBeenLastCalledWith('pending-shipments', { keyword: '', shipmentType: 'DOMESTIC', status: 'PENDING', from: '', to: '', page: 0, size: 20 })
    expect((wrapper.get('.dashboard-filters input').element as HTMLInputElement).value).toBe('')
    expect(wrapper.find('.success-toast--error').exists()).toBe(false)
    wrapper.unmount()
  })
  it('allows deleting a transferred pending shipment after confirmation', async () => {
    const item = { id: 'old-pending', productId: 'p1', productName: '历史发货', plannedShipDate: '2026-10-17',
      latestShipAt: '2026-10-20T15:59:00Z', quantity: 3, boxCount: 2, status: 'TRANSFERRED_TO_TODAY', version: 1 } as PendingShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    await wrapper.findAll('td button').find(button => button.text() === '删除')!.trigger('click')
    expect(archive).not.toHaveBeenCalled()
    expect(wrapper.get('[aria-labelledby="delete-shipment-title"]').text()).toContain('历史发货')
    await wrapper.get('[aria-labelledby="delete-shipment-title"] form').trigger('submit')
    await flushPromises()
    expect(archive).toHaveBeenCalledWith('pending-shipments', 'old-pending', 1, '用户删除')
    wrapper.unmount()
  })
  it('offers delete and return-to-pending with history under more actions', async () => {
    const item = { id: 'today-1', productId: 'p1', productName: '测试产品', shipDate: '2026-10-17',
      latestShipAt: '2026-10-17T15:59:00Z', quantity: 3, boxCount: 2, status: 'ACTIVE', version: 4 } as TodayShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    expect(wrapper.get('.material-toolbar .new-shipment').text()).toBe('新增国内发货')
    const buttons = wrapper.findAll('td.table-actions button')
    expect(buttons.map(button => button.text())).toEqual(['确认发货', '编辑', '⋯', '查看详情', '转为待发货', '历史', '删除'])
    await buttons.find(button => button.text() === '删除')!.trigger('click')
    expect(archive).not.toHaveBeenCalled()
    await wrapper.get('[aria-label="关闭删除弹窗"]').trigger('click')
    expect(wrapper.find('[aria-labelledby="delete-shipment-title"]').exists()).toBe(false)
    await buttons.find(button => button.text() === '删除')!.trigger('click')
    await wrapper.get('[aria-labelledby="delete-shipment-title"] form').trigger('submit')
    await flushPromises()
    expect(archive).toHaveBeenCalledWith('today-shipments', 'today-1', 4, '用户删除')
    wrapper.unmount()
  })
  it('returns a today row to pending and reports success as a toast', async () => {
    const item = { id: 'today-1', productId: 'p1', productName: '测试产品', shipDate: '2026-10-17',
      latestShipAt: '2026-10-17T15:59:00Z', quantity: 3, boxCount: 2, status: 'ACTIVE', version: 4 } as TodayShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    await wrapper.findAll('button').find(button => button.text() === '转为待发货')!.trigger('click')
    expect(wrapper.get('[role="dialog"] input').attributes('placeholder')).toBe('请输入转为待发货的原因')
    expect(wrapper.get('[role="dialog"] button[type="submit"]').attributes('disabled')).toBeDefined()
    transferToPending.mockRejectedValueOnce(new ApiError(408, 'TIMEOUT', 'timeout'))
    await wrapper.get('[role="dialog"] input').setValue('临时调整计划')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    await wrapper.get('[aria-label="关闭转为待发货弹窗"]').trigger('click')
    await wrapper.findAll('button').find(button => button.text() === '转为待发货')!.trigger('click')
    expect(wrapper.get('[role="dialog"] input').attributes('disabled')).toBeDefined()
    expect(wrapper.get('[role="dialog"]').text()).toContain('结果未确认')
    await wrapper.get('[role="dialog"] form').trigger('submit')
    await flushPromises()
    expect(transferToPending.mock.calls[1]).toEqual(transferToPending.mock.calls[0])
    expect(transferToPending).toHaveBeenCalledWith('today-1', 4, '临时调整计划', expect.any(String))
    expect(wrapper.get('.success-toast').text()).toContain('已转为待发货')
    expect(wrapper.find('.data-state--success').exists()).toBe(false)
    wrapper.unmount()
  })
  it('transfers a pending row directly using its quantity and boxes', async () => {
    const item = { id: 'pending-1', productId: 'p1', variantId: 'v1', customerProduct: { id: 'v1', customerId: 'c1', customerName: '合成客户', productId: 'p1', variantId: 'v1', customerProductCode: 'CP-1', requirements: '' }, productName: '测试产品', plannedShipDate: '2026-10-17',
      latestShipAt: '2026-10-20T15:59:00Z', quantity: 3, boxCount: 2, status: 'PENDING', version: 0 } as PendingShipment
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [item], totalPages: 1, totalElements: 1, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    expect(wrapper.get('.material-toolbar .new-shipment').text()).toBe('新增国内发货')
    await wrapper.findAll('button').find(button => button.text() === '转到今日发货')!.trigger('click')
    expect(transferToToday).not.toHaveBeenCalled()
    expect(wrapper.get('[aria-labelledby="transfer-today-title"]').text()).toContain('产品名：测试产品')
    await wrapper.findAll('button').find(button => button.text() === '取消')!.trigger('click')
    expect(wrapper.find('[aria-labelledby="transfer-today-title"]').exists()).toBe(false)
    await wrapper.findAll('button').find(button => button.text() === '转到今日发货')!.trigger('click')
    transferToToday.mockRejectedValueOnce(new Error('offline'))
    await wrapper.get('[aria-labelledby="transfer-today-title"] form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[aria-labelledby="transfer-today-title"]').text()).toContain('结果未确认')
    await wrapper.get('[aria-labelledby="transfer-today-title"] form').trigger('submit')
    expect(transferToToday.mock.calls[1]).toEqual(transferToToday.mock.calls[0])
    await flushPromises()
    expect(transferToToday).toHaveBeenCalledWith('pending-1', expect.objectContaining({ quantity: 3, boxCount: 2, version: 0 }), expect.any(String))
    expect(wrapper.text()).toContain('已转入今日发货')
  })
  it('shows shipment dates first, merges equal dates, and exposes important fields', async () => {
    const base = { productId: 'p1', productName: '测试产品', plannedShipDate: '2026-10-17',
      latestShipAt: '2026-10-20T15:59:00Z', quantity: 3, boxCount: 2, status: 'PENDING', version: 0 }
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [
      { ...base, id: 'pending-1', remark: '优先发货' }, { ...base, id: 'pending-2', productName: '第二产品', remark: '等待到仓' },
    ] as PendingShipment[], totalPages: 1, totalElements: 2, page: 0, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true } } })
    await flushPromises()
    expect(wrapper.get('input[placeholder="客户、订单号、商品、SKU 或备注"]')).toBeTruthy()
    expect(wrapper.findAll('th').map(cell => cell.text()).slice(1, 7)).toEqual(['计划发货日期', '商品 / SKU', '客户 / 来源订单', '数量', '箱数', '备注 / 特殊需求'])
    const rows = wrapper.findAll('tbody tr')
    expect(rows[0]!.find('td[rowspan]').attributes('rowspan')).toBe('2')
    expect(rows[1]!.findAll('td').some(cell => cell.text() === '2026-10-17')).toBe(false)
    expect(wrapper.get('.shipment-timing .deadline').text()).toContain('2026-10-20')
    expect(wrapper.text()).toContain('优先发货')
    expect(wrapper.text()).toContain('2026-10-20')
    expect(wrapper.text()).not.toContain('23:59:00')
    await wrapper.get('.keyword-filter input').setValue('合成检索')
    await wrapper.get('.filter-reset-button').trigger('click')
    expect(dashboardApi.page).toHaveBeenLastCalledWith('pending-shipments', expect.objectContaining({ keyword: '', status: 'PENDING', page: 0 }))
  })
  afterEach(() => { vi.useRealTimers(); vi.clearAllMocks() })
  it('saves with the Shanghai business date without asking for dates', async () => {
    vi.useFakeTimers({ toFake: ['Date'] })
    vi.setSystemTime(new Date('2026-10-16T18:00:00Z'))
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' },
      global: { stubs: { RouterLink: true, AuthenticatedDashboardImage: true } } })
    await flushPromises()
    expect(wrapper.find('.operation-form').exists()).toBe(false)
    await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    const form = wrapper.get('.operation-form')
    expect(form.find('input[type="date"]').exists()).toBe(false)
    expect(form.find('input[type="datetime-local"]').exists()).toBe(false)
    await form.get('select').setValue('v1')
    expect(form.find('input[type="file"]').exists()).toBe(false)
    expect(form.find('textarea').exists()).toBe(true)
    expect(form.find('.shipping-editor-body').exists()).toBe(true)
    await form.trigger('submit')
    await flushPromises()
    expect(createShipment).toHaveBeenCalledWith('today-shipments', expect.objectContaining({
      productId: 'p1', variantId: 'v1', customerProductId: 'v1', date: '2026-10-17', latestShipTime: '2026-10-17T23:59',
    }), expect.any(String))
    expect(wrapper.text()).toContain('记录已创建')
  })
  it('automatically displays the product image for pending shipments too', async () => {
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'pending-shipments' },
      global: { stubs: { RouterLink: true, AuthenticatedDashboardImage: true } } })
    await flushPromises()
    await wrapper.get('.material-toolbar .new-shipment').trigger('click')
    const form = wrapper.get('.operation-form')
    await form.get('select').setValue('v1')
    expect(form.find('input[type="file"]').exists()).toBe(false)
    expect(form.find('textarea').exists()).toBe(true)
    expect(form.find('.shipping-editor-body').exists()).toBe(true)
    const dates = form.findAll('input[type="date"]')
    expect(dates).toHaveLength(2)
    await dates[0]!.setValue('2026-10-17')
    await dates[1]!.setValue('2026-10-20')
    await form.trigger('submit')
    await flushPromises()
    expect(createShipment).toHaveBeenCalledWith('pending-shipments', expect.objectContaining({
      date: '2026-10-17', latestShipTime: '2026-10-20T23:59',
    }), expect.any(String))
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
  })
})

describe('shipment worklists', () => {
  const row = { id: 'syn', productId: 'p1', variantId: 'v1', productName: '合成商品', productCode: 'SYN',
    shipDate: '2026-12-16', status: 'ACTIVE', version: 1, quantity: 20, boxCount: 1, quantityUnit: '件',
    customerProduct: { id: 'cp1', customerName: '合成客户' } } as TodayShipment
  const first = { items: [row], page: 0, size: 20, totalElements: 21, totalPages: 2,
    workload: { domestic: 21, fba: 4, domesticOverdue: 3, fbaOverdue: 0 } }
  const show = () => mount(DashboardMaintenanceView, { props: { kind: 'today-shipments' },
    global: { stubs: { RouterLink: true, ShipmentProductImage: true, ShipmentDocuments: true, CustomerProductImage: true } } })
  const page = vi.mocked(dashboardApi.page)
  afterEach(() => vi.clearAllMocks())

  it('keeps independent applied queries, drafts and pages, clearing selection on lane change', async () => {
    page.mockResolvedValueOnce(first).mockResolvedValueOnce({ ...first, page: 1 })
      .mockResolvedValueOnce({ ...first, items: [] }).mockResolvedValueOnce({ ...first, page: 1 })
    const wrapper = show()
    await flushPromises()
    expect(page).toHaveBeenLastCalledWith('today-shipments', expect.objectContaining({ shipmentType: 'DOMESTIC', status: 'ACTIVE', period: 'TODAY' }))
    expect(wrapper.get('.past-alert').text()).toContain('3 条')
    await wrapper.get('.keyword-filter input').setValue('草稿')
    await wrapper.get('[aria-label="下一页"]').trigger('click')
    await flushPromises()
    expect(page).toHaveBeenLastCalledWith('today-shipments', expect.objectContaining({ keyword: '', page: 1 }))
    await wrapper.get('[aria-label="全选本页可处理记录"]').setValue(true)
    await wrapper.get('.is-foreign').trigger('click')
    await flushPromises()
    expect(page).toHaveBeenLastCalledWith('today-shipments', expect.objectContaining({ shipmentType: 'FBA', page: 0 }))
    expect(wrapper.get('.label-export').attributes('disabled')).toBeDefined()
    expect((wrapper.get('.keyword-filter input').element as HTMLInputElement).value).toBe('')
    await wrapper.get('.shipment-tab').trigger('click')
    await flushPromises()
    expect(page).toHaveBeenLastCalledWith('today-shipments', expect.objectContaining({ shipmentType: 'DOMESTIC', keyword: '', page: 1 }))
    expect((wrapper.get('.keyword-filter input').element as HTMLInputElement).value).toBe('草稿')
    expect(wrapper.get('.label-export').attributes('disabled')).toBeDefined()
    await wrapper.get('.past-alert').trigger('click')
    await flushPromises()
    expect(page).toHaveBeenLastCalledWith('today-shipments', expect.objectContaining({ status: 'ACTIVE', period: 'OVERDUE', page: 0 }))
    wrapper.unmount()
  })
  it('recovers the final valid page after deleting its last successor', async () => {
    const remaining = { ...first, totalElements: 20, totalPages: 1 }
    page.mockResolvedValueOnce(first).mockResolvedValueOnce({ ...first, page: 1 })
      .mockResolvedValueOnce({ ...remaining, page: 1, items: [] }).mockResolvedValueOnce(remaining)
    const wrapper = show()
    await flushPromises()
    await wrapper.get('[aria-label="下一页"]').trigger('click')
    await flushPromises()
    await wrapper.get('.shipping-delete-button').trigger('click')
    await wrapper.get('[aria-labelledby="delete-shipment-title"] form').trigger('submit')
    await flushPromises()
    expect(page.mock.calls.map(call => call[1].page)).toEqual([0, 1, 1, 0])
    expect(wrapper.get('.shipment-worklist-table').text()).toContain('合成商品')
    wrapper.unmount()
  })
  it('loads independently of product metadata, invalidates failed results and excludes archived labels', async () => {
    vi.mocked(domainApi.products).mockRejectedValueOnce(new Error('offline'))
    page.mockResolvedValueOnce(first).mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce({ ...first, items: [{ ...row, status: 'ARCHIVED' }] })
    const wrapper = show()
    await flushPromises()
    expect(wrapper.get('.shipment-notice').text()).toContain('重试加载资料')
    await wrapper.get('.shipment-notice button').trigger('click')
    await flushPromises()
    expect(wrapper.find('.shipment-notice').exists()).toBe(false)
    await wrapper.get('[aria-label="全选本页可处理记录"]').setValue(true)
    await wrapper.get('.dashboard-filters select').setValue('ARCHIVED')
    await wrapper.get('.dashboard-filters').trigger('submit')
    await flushPromises()
    expect(wrapper.find('.shipment-worklist-table').exists()).toBe(false)
    expect(wrapper.find('.label-export').exists()).toBe(false)
    expect(wrapper.find('.shipment-export-button').exists()).toBe(false)
    await wrapper.get('.data-state--error button').trigger('click')
    await flushPromises()
    expect(page.mock.calls.at(-1)?.[1]).toMatchObject({ status: 'ARCHIVED', period: undefined })
    expect(wrapper.get('.shipment-worklist-table').text()).not.toContain('外箱标 PDF')
    expect(wrapper.get('.shipment-worklist-table').text()).toContain('历史')
    wrapper.unmount()
  })
  it('discards late domestic responses after switching to FBA', async () => {
    let resolve!: (result: typeof first) => void
    page.mockImplementationOnce(() => new Promise<typeof first>(done => { resolve = done }))
      .mockResolvedValueOnce({ ...first, items: [{ ...row, productName: '国外商品', shipmentType: 'FBA' }] })
    const wrapper = show()
    await wrapper.get('.is-foreign').trigger('click')
    await flushPromises()
    resolve(first)
    await flushPromises()
    expect(wrapper.get('.shipment-worklist-table').text()).toContain('国外商品')
    expect(wrapper.get('.shipment-worklist-table').text()).not.toContain('合成商品')
    wrapper.unmount()
  })
  it('allows correction only on rejected batch rows and shows each actual unit', async () => {
    createShipment.mockReset().mockResolvedValueOnce({}).mockRejectedValueOnce(new ApiError(400, 'INVALID', '需要修改数量')).mockResolvedValueOnce({})
    const wrapper = show()
    await flushPromises()
    await wrapper.get('.new-shipment').trigger('click')
    wrapper.findComponent({ name: 'ShipmentCustomerPicker' }).vm.$emit('add', [
      { id: 'cp1', productId: 'p1', variantId: 'v1', priceUnit: '件' },
      { id: 'cp2', productId: 'p1', variantId: 'v2', priceUnit: '组' },
    ])
    await flushPromises()
    expect(wrapper.get('.shipping-lines').text()).toContain('组')
    await wrapper.get('.operation-form').trigger('submit')
    await flushPromises()
    expect(wrapper.get('.shipping-lines').text()).toContain('需要修改数量')
    expect(wrapper.get('[aria-label="商品1发货数量"]').attributes('disabled')).toBeDefined()
    const input = wrapper.get('[aria-label="商品2发货数量"]')
    expect(input.attributes('disabled')).toBeUndefined()
    await input.setValue(13)
    await wrapper.get('.operation-form').trigger('submit')
    await flushPromises()
    expect(createShipment).toHaveBeenCalledTimes(3)
    expect(createShipment.mock.calls[2]?.[1]).toMatchObject({ quantity: 13, customerProductId: 'cp2' })
    expect(createShipment.mock.calls[2]?.[2]).not.toBe(createShipment.mock.calls[1]?.[2])
    wrapper.unmount()
  })
})

describe('shipment worklist actions', () => {
  const base = {
    productId: 'p1', variantId: 'v1', productCode: 'TEST-SKU', productName: '合成围栏',
    customerProduct: { id: 'cp1', customerName: '合成客户', customerProductCode: 'TEST-CODE' },
    quantity: 12, quantityUnit: '件', boxCount: 2, version: 5, remark: '分箱', remarkFormat: '33',
    latestShipAt: '2020-01-04T15:59:59Z', imageId: 'synthetic-image',
  }
  const pending = { ...base, id: 'pending', status: 'PENDING', plannedShipDate: '2020-01-02' } as PendingShipment
  const today = { ...base, id: 'today', status: 'ACTIVE', shipDate: '2020-01-04' } as TodayShipment
  const show = async (items: Array<PendingShipment | TodayShipment>) => {
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items, page: 0, totalElements: items.length, totalPages: 1, size: 20 })
    const wrapper = mount(DashboardMaintenanceView, { props: { kind: 'shipDate' in items[0]! ? 'today-shipments' : 'pending-shipments' },
      global: { stubs: { RouterLink: true, ShipmentProductImage: true, ShipmentDocuments: true } } })
    await flushPromises()
    return wrapper
  }
  afterEach(() => { vi.clearAllMocks(); vi.useRealTimers() })

  it.each(['pending', 'today'])('retains the original upload when correcting a historical %s quantity in the full editor', async scope => {
    const source = scope === 'pending' ? pending : today
    const wrapper = await show([{ ...source, quantity: 1.5 }])
    await wrapper.findAll('button').find(button => button.text() === '编辑')!.trigger('click')
    const form = wrapper.get('.operation-form')
    expect(form.text()).toContain('正整数')
    await form.get('input[title="数量须为正整数"]').setValue(2)
    if (scope === 'today') await form.get('input[maxlength="500"]').setValue('合成更正')
    await form.trigger('submit')
    await flushPromises()
    expect(dashboardApi.updateShipment).toHaveBeenCalledWith(scope + '-shipments', source.id,
      expect.objectContaining({ quantity: 2, imageId: 'synthetic-image', remark: '分箱', remarkFormat: '33' }),
      source.version, scope === 'today' ? '合成更正' : undefined)
    wrapper.unmount()
  })

  describe('image exports', () => {
    beforeEach(() => {
      vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:worklist-image')
      vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {})
      vi.mocked(createShipmentImage).mockResolvedValue({ blob: new Blob(['png']), missingImages: 1 })
    })
    afterEach(() => vi.restoreAllMocks())
    it.each([
      [pending, 'DOMESTIC', '待发货'], [pending, 'FBA', '待发货'],
      [today, 'DOMESTIC', '今日发货'], [today, 'FBA', '今日发货'],
    ] as const)('exports the selected records in display order from %s / %s', async (source, shipmentType, title) => {
      const isPending = 'plannedShipDate' in source
      sessionStorage.setItem('shipment-lane:' + (isPending ? 'pending-shipments' : 'today-shipments'), shipmentType)
      const row = { ...source, shipmentType }
      const wrapper = await show([row, { ...row, id: 'omit' }, { ...row, id: 'last' }])
      const button = wrapper.get('.shipment-tools .shipment-export-button')
      expect(button.attributes('disabled')).toBeDefined()
      const checks = wrapper.findAll('tbody .check-col input')
      await checks[2]!.setValue(true)
      await checks[0]!.setValue(true)
      await button.trigger('click')
      await flushPromises()
      const [items, date, heading] = vi.mocked(createShipmentImage).mock.calls[0]!
      expect(items.map(item => item.id)).toEqual([source.id, 'last'])
      expect(heading).toBe(title)
      expect(date).toBe(isPending ? pending.plannedShipDate : today.shipDate)
      const filename = (shipmentType === 'FBA' ? '国外' : '') + title + '清单_' + date + '.png'
      expect(wrapper.get('a[download]').attributes('download')).toBe(filename)
      expect(wrapper.get('.shipment-export-preview [role=alert]').text()).toContain('1 条产品图片不可用')
      await wrapper.get('.shipment-export-preview button').trigger('click')
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:worklist-image')
      expect(wrapper.get('.selection-summary').text()).toContain('已选 2 条')
      expect(transferToToday).not.toHaveBeenCalled()
      expect(dashboardApi.dispatch).not.toHaveBeenCalled()
      wrapper.unmount()
    })
    it('uses the selected plan date range and discards an unfinished export on lane change', async () => {
      let finish!: (result: { blob: Blob; missingImages: number }) => void
      vi.mocked(createShipmentImage).mockReturnValueOnce(new Promise(resolve => { finish = resolve }))
      const wrapper = await show([{ ...pending, plannedShipDate: '2020-01-08' }, { ...pending, id: 'earlier' }])
      await wrapper.get('thead .check-col input').setValue(true)
      await wrapper.get('.shipment-export-button').trigger('click')
      expect(vi.mocked(createShipmentImage).mock.calls[0]![1]).toBe('2020-01-02 至 2020-01-08')
      expect(wrapper.get('.shipment-export-button').attributes('disabled')).toBeDefined()
      await wrapper.get('.is-foreign').trigger('click')
      finish({ blob: new Blob(['png']), missingImages: 0 })
      await flushPromises()
      expect(URL.createObjectURL).not.toHaveBeenCalled()
      expect(wrapper.find('.shipment-export-preview').exists()).toBe(false)
      wrapper.unmount()
    })
    it('allows retry after failure and releases the open image on unmount', async () => {
      vi.mocked(createShipmentImage).mockRejectedValueOnce(new Error('生成图片失败，请重试。'))
      const wrapper = await show([today])
      await wrapper.get('thead .check-col input').setValue(true)
      const button = wrapper.get('.shipment-export-button')
      await button.trigger('click')
      await flushPromises()
      expect(wrapper.text()).toContain('生成图片失败')
      await button.trigger('click')
      await flushPromises()
      expect(wrapper.find('.shipment-export-preview').exists()).toBe(true)
      wrapper.unmount()
      expect(URL.revokeObjectURL).toHaveBeenCalledWith('blob:worklist-image')
    })
    it.each([['OVERDUE', '往日未发'], ['SHIPPED', '已发货']])('does not label %s as today', async (status, title) => {
      const wrapper = await show([today])
      vi.mocked(dashboardApi.page).mockResolvedValueOnce({
        items: [{ ...today, status: status === 'SHIPPED' ? 'SHIPPED' : 'ACTIVE' }],
        page: 0, size: 20, totalElements: 1, totalPages: 1,
      })
      await wrapper.get('.dashboard-filters select').setValue(status)
      await wrapper.get('.dashboard-filters').trigger('submit')
      await flushPromises()
      await wrapper.get('thead .check-col input').setValue(true)
      await wrapper.get('.shipment-export-button').trigger('click')
      await flushPromises()
      expect(wrapper.get('a[download]').attributes('download')).toBe(title + '清单_2020-01-04.png')
      wrapper.unmount()
    })
  })

  it('uses the same partial FBA plan for single transfer, uncertain batch retry and per-row totals', async () => {
    sessionStorage.setItem('shipment-lane:pending-shipments', 'FBA')
    const row = { ...pending, quantity: 1000, boxCount: 100, shipmentType: 'FBA', fba: { unitsPerBox: 10, batch: { id: 'syn', details: { merchant: '合成店铺', warehouse: '旧仓', transport: '旧运输', reference: '旧编号', destination: '旧地址' } } } } as PendingShipment
    const wrapper = await show([row, { ...row, id: 'second' }])
    transferToToday.mockReset().mockRejectedValueOnce(new Error('timeout')).mockResolvedValue(today)
    expect(wrapper.get('.shipment-worklist-table').text()).toContain('合成店铺')
    expect(wrapper.get('.shipment-worklist-table').text()).not.toMatch(/旧仓|旧编号|旧地址|旧运输/)
    await wrapper.findAll('button').find(button => button.text() === '转到今日发货')!.trigger('click')
    const summary = wrapper.get('.shipment-transfer-dialog .shipment-transfer-summary')
    expect(summary.text()).toContain('客户：合成客户')
    expect(summary.text()).toContain('备注：分箱')
    expect(summary.get('.shipment-note .is-red.is-bold').text()).toBe('分箱')
    await wrapper.get('input[aria-label="发货箱数"]').setValue('10')
    expect(wrapper.get('.box-transfer__totals').text()).toContain('90 箱 · 900 件')
    await wrapper.get('[aria-labelledby="transfer-today-title"] form').trigger('submit')
    await flushPromises()
    expect(transferToToday.mock.calls[0]?.[1]).toMatchObject({ quantity: 100, boxCount: 10 })
    await wrapper.get('[aria-label="关闭转到今日发货弹窗"]').trigger('click')
    await wrapper.get('[aria-label="全选本页可处理记录"]').setValue(true)
    await wrapper.get('.shipment-batch-action').trigger('click')
    const boxes = wrapper.findAll('.batch-entry input[type=number]')
    expect(boxes[0]!.attributes('disabled')).toBeDefined()
    await boxes[1]!.setValue('101')
    expect(wrapper.get('.batch-submit').attributes('disabled')).toBeDefined()
    await boxes[1]!.setValue('20')
    expect(wrapper.get('.batch-summary').text()).toContain('300 件')
    expect(wrapper.get('.batch-summary').text()).toContain('30 箱')
    await wrapper.get('.batch-submit').trigger('click')
    await flushPromises()
    expect(transferToToday.mock.calls[1]).toEqual(transferToToday.mock.calls[0])
    expect(transferToToday.mock.calls[2]?.[1]).toMatchObject({ quantity: 200, boxCount: 20 })
    wrapper.unmount()
    sessionStorage.removeItem('shipment-lane:pending-shipments')
  })

  it.each([pending, today])('confirms a mixed-unit batch, skips unbound rows and only retries unknown results for $id', async row => {
    const wrapper = await show([row, { ...row, id: 'other', quantity: 2, quantityUnit: 'SET' }, { ...row, id: 'legacy', variantId: null }])
    const execute = 'shipDate' in row ? vi.mocked(dashboardApi.dispatch) : transferToToday
    execute.mockReset().mockResolvedValueOnce(today).mockRejectedValueOnce(new Error('timeout')).mockResolvedValueOnce(today)
    await wrapper.get('[aria-label="全选本页可处理记录"]').setValue(true)
    expect(wrapper.get('.selection-summary').text()).toContain('12 件 / 2 套')
    expect(wrapper.get('.selection-summary').text()).toContain('4 箱')
    expect(wrapper.findAll('.shipment-row--selected')).toHaveLength(2)
    await wrapper.get('.shipment-batch-action').trigger('click')
    expect(wrapper.findAll('.batch-entry')).toHaveLength(2)
    expect(execute).not.toHaveBeenCalled()
    await wrapper.get('.batch-submit').trigger('click')
    await flushPromises()
    expect(wrapper.get('.batch-progress').text()).toContain('已完成 1 / 2')
    expect(wrapper.get('.unknown').text()).toContain('结果未确认')
    expect(execute.mock.calls[0]![2]).not.toBe(execute.mock.calls[1]![2])
    await wrapper.get('.batch-submit').trigger('click')
    await flushPromises()
    expect(execute).toHaveBeenCalledTimes(3)
    expect(execute.mock.calls[2]).toEqual(execute.mock.calls[1])
    expect(wrapper.find('.batch-submit').exists()).toBe(false)
    if ('plannedShipDate' in row) {
      await wrapper.get('.saved button').trigger('click')
      expect(wrapper.get('.record-detail').text()).toContain('2020-01-04')
      await wrapper.get('.shipment-record-dialog header button').trigger('click')
    }
    await wrapper.get('.shipment-batch-dialog footer button').trigger('click')
    await flushPromises()
    expect(dashboardApi.page).toHaveBeenCalledTimes(2)
    expect(wrapper.find('.selection-summary').exists()).toBe(false)
    wrapper.unmount()
  })

  it('refreshes after partial success and keeps the original request if a single item still needs retry', async () => {
    const wrapper = await show([pending, { ...pending, id: 'retry' }])
    transferToToday.mockReset().mockResolvedValueOnce(today).mockRejectedValueOnce(new ApiError(408,'TIMEOUT','未响应')).mockResolvedValueOnce(today)
    await wrapper.get('[aria-label="全选本页可处理记录"]').setValue(true)
    await wrapper.get('.shipment-batch-action').trigger('click')
    await wrapper.get('.batch-submit').trigger('click')
    await flushPromises()
    vi.mocked(dashboardApi.page).mockResolvedValueOnce({ items: [{ ...pending, id: 'retry' }], page: 0, totalPages: 1, totalElements: 1, size: 20 })
    await wrapper.get('.shipment-batch-dialog header button').trigger('click')
    await flushPromises()
    await wrapper.get('.shipment-primary').trigger('click')
    await wrapper.get('[aria-labelledby="transfer-today-title"] form').trigger('submit')
    await flushPromises()
    expect(transferToToday.mock.calls[2]).toEqual(transferToToday.mock.calls[1])
    await wrapper.get('.transfer-link').trigger('click')
    expect(wrapper.get('.record-detail').text()).toContain('TEST-SKU')
    wrapper.unmount()
  })

  it('preserves FBA context, seconds, format, binding and optimistic version during quick edit', async () => {
    sessionStorage.setItem('shipment-lane:pending-shipments', 'FBA')
    const wrapper = await show([{ ...pending, shipmentType: 'FBA', fba: { batch: { id: 'syn', version: 1, updatedAt: '', details: { name: '', customerId: 'syn', market: '', merchant: '合成店铺', warehouse: '合成仓', destination: '', transport: '', reference: '' } } } }])
    await wrapper.get('.quick-edit').trigger('click')
    const form = wrapper.get('#shipment-quick-form')
    await form.get('[aria-label="发货数量"]').setValue(10.5)
    await form.trigger('submit')
    expect(form.get('[role="alert"]').text()).toContain('正整数')
    expect(dashboardApi.updateShipment).not.toHaveBeenCalled()
    await form.get('[aria-label="发货数量"]').setValue(10)
    await form.get('[aria-label="箱数"]').setValue(3)
    const leaving = new Event('beforeunload', { cancelable: true })
    window.dispatchEvent(leaving)
    expect(leaving.defaultPrevented).toBe(true)
    vi.mocked(dashboardApi.updateShipment).mockRejectedValueOnce(new ApiError(409, 'STATE', '版本已变化'))
    await form.trigger('submit')
    await flushPromises()
    expect(form.get('[role="alert"]').text()).toContain('版本已变化')
    expect(dashboardApi.updateShipment).toHaveBeenCalledWith('pending-shipments', 'pending', {
      productId: 'p1', variantId: 'v1', customerProductId: 'cp1', shipmentType: 'FBA', imageId: 'synthetic-image',
      date: '2020-01-02', latestShipTime: '2020-01-04T23:59:59', quantity: 10, boxCount: 3, remark: '分箱', remarkFormat: '33',
    }, 5, undefined)
    await wrapper.get('.shipment-quick-dialog header button').trigger('click')
    await wrapper.get('.unsaved-keep').trigger('click')
    expect((form.get('[aria-label="箱数"]').element as HTMLInputElement).value).toBe('3')
    wrapper.unmount()
  })

  it('requires a correction reason for older records and explicitly clears remark formatting', async () => {
    const wrapper = await show([today])
    await wrapper.get('.quick-edit').trigger('click')
    const form = wrapper.get('#shipment-quick-form')
    await form.get('textarea').setValue('')
    await form.trigger('submit')
    expect(dashboardApi.updateShipment).not.toHaveBeenCalled()
    await form.get('.quick-reason input').setValue('合成更正')
    await form.trigger('submit')
    await flushPromises()
    expect(dashboardApi.updateShipment).toHaveBeenCalledWith('today-shipments', today.id, expect.objectContaining({ remark: '', remarkFormat: '' }), 5, '合成更正')
    expect(wrapper.find('#shipment-quick-form').exists()).toBe(false)
    wrapper.unmount()
  })

  it('searches the business history without exposing resource identifiers or target status as source status', async () => {
    const wrapper = await show([pending])
    vi.mocked(dashboardApi.history).mockResolvedValueOnce([
      { id: 'a', actorDisplayName: '测试员', actorLoginName: 'syn', occurredAt: '', action: 'DASHBOARD_PENDING_SHIPMENT_TRANSFER', beforeValue: pending, afterValue: today },
      { id: 'b', actorDisplayName: '测试员', actorLoginName: 'syn', occurredAt: '', action: 'DASHBOARD_PENDING_SHIPMENT_UPDATE', beforeValue: pending, afterValue: { ...pending, quantity: 42, variantId: 'hidden-id' } },
    ])
    await wrapper.get('.shipment-history-button').trigger('click')
    await flushPromises()
    const timeline = wrapper.get('.shipment-timeline')
    expect(timeline.text()).toContain('待处理 → 已转入')
    expect(timeline.text()).not.toContain('hidden-id')
    await wrapper.get('.history-search').setValue('42')
    expect(timeline.findAll('li')).toHaveLength(1)
    expect(timeline.text()).toContain('12 → 42')
    wrapper.unmount()
  })
})
