import { onBeforeRouteLeave } from 'vue-router'
import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
import { costsApi, type CostRow, type CostSnapshot, type CostVersion } from '@/api/costs'
import { domainApi } from '@/api/domain'
import ProductCostsView from './ProductCostsView.vue'
vi.mock('vue-router', () => ({ onBeforeRouteLeave: vi.fn() }))
vi.mock('@/api/costs', () => ({ costsApi: { groups: vi.fn(), parents: vi.fn(), list: vi.fn(), versions: vi.fn(), history: vi.fn(), initial: vi.fn(), operations: vi.fn(), prices: vi.fn(), preview: vi.fn(), save: vi.fn(), publish: vi.fn(), version: vi.fn(), remove: vi.fn() } }))
vi.mock('@/api/domain', () => ({ domainApi: { materials: vi.fn(), productMaterialRelations: vi.fn() } }))
const access = vi.hoisted(() => ({ write: true }))
vi.mock('@/state/session', () => ({ session: { canAccess: (caps: string[]) => caps.every(c => c === 'costs.read' || access.write) } }))
const row: CostRow = { sku: { id: 's1', productId: 'p1', name: '合成四方罩', code: 'SYN-SKU', productName: '合成产品', imageId: null }, current: null, draft: null, stale: false }
const group = { product: { id: 'p1', name: '合成产品', imageId: null }, skuCount: 1, children: [row] }
const input = { unit: '套', baseQuantity: 1, materials: [], labor: [], noMaterialReason: '客户供料', noLaborReason: '无需加工' }
beforeEach(() => { HTMLDialogElement.prototype.showModal = function () { this.open = true }; HTMLDialogElement.prototype.close = function () { this.open = false }; vi.clearAllMocks(); access.write = true; vi.mocked(costsApi.list).mockResolvedValue({ items: [row], totalCount: 1 }); vi.mocked(costsApi.groups).mockResolvedValue({ items: [group], totalCount: 1, matchingSkuCount: 1 }); vi.mocked(costsApi.parents).mockResolvedValue([group.product]); vi.mocked(costsApi.history).mockResolvedValue([]); vi.mocked(costsApi.versions).mockResolvedValue([]); vi.mocked(costsApi.initial).mockResolvedValue(input); vi.mocked(costsApi.operations).mockResolvedValue([]); vi.mocked(costsApi.prices).mockResolvedValue([]); vi.mocked(domainApi.materials).mockResolvedValue({ items: [], mockData: false }) })
function setup() { return mount(ProductCostsView, { global: { stubs: { TableViewport: { template: '<div><slot /></div>' }, ListPagination: true, AuthenticatedCatalogImage: true } } }) }
it('keeps draft input on backdrop and confirms explicit discard', async () => {
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click'); await w.findAll('button').find(b => b.text() === '详情 / 维护')!.trigger('click'); await flushPromises()
  await w.findAll('button').find(b => b.text() === '新建成本草稿')!.trigger('click'); await flushPromises()
  const label = w.get('.cost-simple-summary .cost-optional-note'); await label.get('input').setValue('修改备注')
  await w.get('[aria-label="产品成本详情"]').trigger('click'); expect(label.get('input').element).toHaveProperty('value', '修改备注')
  await w.findAll('button').find(b => b.text() === '关闭')!.trigger('click'); expect(w.text()).toContain('要放弃本次填写吗？')
  await w.get('.unsaved-keep').trigger('click'); expect(label.get('input').element).toHaveProperty('value', '修改备注'); w.unmount()
})
it('calculates on save without a mandatory reason and preserves input on failure', async () => {
  vi.mocked(costsApi.preview).mockResolvedValue({ name: '合成产品', sku: 'SYN-SKU', materials: [], labor: [], input, materialTotal: '0', laborTotal: '0', total: '0', sourceHash: 'fresh-hash', errors: ['无物料须填写原因'] } satisfies CostSnapshot)
  vi.mocked(costsApi.save).mockRejectedValue(new Error('来源已变化'))
  const w = setup(); await flushPromises(); const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await w.get('.cost-parent-toggle').trigger('click'); await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  expect(button('保存草稿').attributes('disabled')).toBeUndefined()
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.preview).toHaveBeenCalledWith('s1', input)
  expect(costsApi.save).toHaveBeenCalledWith('s1', input, 'fresh-hash', null, '新增成本草稿')
  expect(w.get('.cost-editor-error').text()).toContain('来源已变化'); expect(w.find('.cost-editor--simple').exists()).toBe(true)
  await w.get('.cost-simple-summary .cost-optional-note input').setValue('修改备注')
  expect(w.get('.cost-summary-line').text()).toContain('0.000')
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.preview).toHaveBeenLastCalledWith('s1', input); w.unmount()
})
it('does not save if fresh calculation fails', async () => {
  vi.mocked(costsApi.preview).mockRejectedValue(new Error('计算失败'))
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.save).not.toHaveBeenCalled(); expect(w.get('.cost-editor-error').text()).toBe('计算失败'); w.unmount()
})
it('edits former allocation inputs as actual per-set usage and labor', async () => {
  const advanced = { ...input, baseQuantity: 100, materials: [{ materialId: 'm1', quantity: 300, usageUnit: '米', conversion: 1, perProducts: 2, lossPercent: 5, remark: '共用材料' }], labor: [{ operationId: 'o1', price: 20, basis: 'BOX' as const, times: 2, perProducts: 10, remark: '加工' }] }
  vi.mocked(costsApi.initial).mockResolvedValue(advanced)
  vi.mocked(costsApi.preview).mockResolvedValue({ name: '', sku: '', input: advanced, materials: [], labor: [], materialTotal: '1', laborTotal: '4', total: '5', sourceHash: 'hash', errors: [] })
  vi.mocked(costsApi.save).mockRejectedValue(new Error('保留现场'))
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  expect(w.find('.cost-editor-settings').exists()).toBe(false)
  expect(w.find('.cost-advanced-row').exists()).toBe(false)
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.save).toHaveBeenCalledWith('s1', { ...advanced, unit: '套', baseQuantity: 1, materials: [{ ...advanced.materials[0], quantity: 1.575, conversion: 1, perProducts: 1, lossPercent: 0 }], labor: [{ ...advanced.labor[0], price: 4, basis: 'PIECE', times: 1, perProducts: 1 }] }, 'hash', null, '新增成本草稿'); w.unmount()
})
it('does not expose write actions to a read-only account', async () => { access.write = false; const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click'); await w.findAll('button').find(b => b.text() === '详情 / 维护')!.trigger('click'); await flushPromises(); expect(w.text()).not.toContain('新建成本草稿'); expect(w.text()).not.toContain('工序管理'); w.unmount() })
it('keeps optional notes when switching cost tabs and places actions outside the scroll body', async () => {
  const w = setup(); await flushPromises()
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await w.get('.cost-parent-toggle').trigger('click'); await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  await w.get('.cost-simple-summary .cost-optional-note input').setValue('修改备注')
  const tabs = w.findAll('[role="tab"]'); await tabs[1]!.trigger('click'); expect(tabs[1]!.attributes('aria-selected')).toBe('true')
  await tabs[0]!.trigger('click'); expect(w.get('.cost-simple-summary .cost-optional-note input').element).toHaveProperty('value', '修改备注')
  expect(w.get('.cost-sheet__body').find('.cost-sheet__footer').exists()).toBe(false)
  expect(w.get('.cost-sheet__footer').text()).toContain('保存草稿'); w.unmount()
})

it('loads lightweight parent options and applies server filters only on search', async () => {
  vi.mocked(costsApi.parents).mockResolvedValue([group.product, { id: 'p2', name: '第二父体', imageId: null }])
  const w = setup(); await flushPromises()
  expect(w.get('select[aria-label="筛选父体"]').text()).toContain('第二父体')
  expect(costsApi.list).not.toHaveBeenCalled()
  await w.get('select[aria-label="筛选父体"]').setValue('p2')
  expect(costsApi.groups).toHaveBeenCalledTimes(1)
  await w.get('.cost-filters').trigger('submit'); await flushPromises()
  expect(costsApi.groups).toHaveBeenLastCalledWith('', '', 0, 20, 'p2')
  expect(w.findAll('.cost-child-row')).toHaveLength(1)
  await w.get('.filter-reset-button').trigger('click'); await flushPromises()
  expect(costsApi.groups).toHaveBeenLastCalledWith('', '', 0, 20, '')
  w.unmount()
})

function version(total: string, status = 'EFFECTIVE', errors: string[] = []): CostVersion {
  return { id: status, variantId: 's1', versionNumber: 2, status, input, snapshot: { name: row.sku.name, sku: row.sku.code, input, materials: [], labor: [], materialTotal: total, laborTotal: '0.000000', total, sourceHash: 'hash', errors }, revision: 0, reason: '', createdAt: '', publishedAt: null, stale: false }
}
it('groups children behind their parent and shows effective totals ahead of drafts', async () => {
  const children = [
    { ...row, current: version('12.340000'), draft: version('99.000000', 'DRAFT') },
    { ...row, sku: { ...row.sku, id: 's2', name: '第二子体' }, draft: version('3.000000', 'DRAFT') },
    { ...row, sku: { ...row.sku, id: 's3', name: '缺价子体' }, draft: version('0.000000', 'DRAFT', ['缺少价格']) },
  ]
  vi.mocked(costsApi.groups).mockResolvedValue({ items: [{ ...group, skuCount: 3, children }], totalCount: 1, matchingSkuCount: 3 })
  const w = setup(); await flushPromises()
  expect(w.findAll('.cost-parent-row')).toHaveLength(1); expect(w.findAll('.cost-child-row')).toHaveLength(0)
  await w.get('.cost-parent-toggle').trigger('click')
  const rows = w.findAll('.cost-child-row'); expect(rows).toHaveLength(3)
  expect(w.get('thead').text()).toContain('成本合计'); expect(w.get('thead').text()).not.toContain('版本状态')
  expect(rows[0]!.get('.cost-total-cell').text()).toContain('12.340'); expect(rows[0]!.text()).not.toContain('99.000000')
  expect(rows[0]!.text()).toContain('另有草稿')
  expect(rows[1]!.get('.cost-total-cell').text()).toContain('3.000'); expect(rows[1]!.get('.cost-total-cell').text()).toContain('草稿')
  expect(rows[2]!.get('.cost-total-cell').text()).toContain('—'); expect(rows[2]!.text()).not.toContain('0.000000')
  expect(w.get('.cost-parent-row').text()).not.toContain('15.340000')
  await w.get('.cost-parent-toggle').trigger('click'); expect(w.findAll('.cost-child-row')).toHaveLength(0)
  w.unmount()
})
it('uses only draft/effective statuses and preserves rows on a query error', async () => {
  vi.mocked(costsApi.groups).mockResolvedValueOnce({ items: [{ ...group, children: [{ ...row, current: version('2.000000'), stale: true }] }], totalCount: 1, matchingSkuCount: 1 })
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  expect(w.get('.cost-child-row').text()).toContain('已生效')
  vi.mocked(costsApi.groups).mockRejectedValueOnce(new Error('成本查询失败，请重试'))
  await w.get('.cost-filters').trigger('submit'); await flushPromises()
  expect(w.text()).toContain('成本查询失败，请重试'); expect(w.findAll('.cost-child-row')).toHaveLength(1)
  w.unmount()
})

it('saves calculated input with the optional note and returns to the saved draft', async () => {
  const saved = version('7.500000', 'DRAFT')
  vi.mocked(costsApi.preview).mockResolvedValue(saved.snapshot)
  vi.mocked(costsApi.save).mockResolvedValue(saved)
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  await w.get('.cost-simple-summary .cost-optional-note input').setValue('材料调整')
  await button('关闭').trigger('click'); expect(w.text()).toContain('要放弃本次填写吗？'); await w.get('.unsaved-keep').trigger('click')
  vi.mocked(costsApi.versions).mockResolvedValue([saved])
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.save).toHaveBeenCalledWith('s1', input, 'hash', null, '材料调整')
  expect(w.find('.cost-editor--simple').exists()).toBe(false)
  expect(w.text()).toContain('成本草稿已保存'); expect(button('确认生效').exists()).toBe(true); w.unmount()
})

it('selects materials and processing items directly in rows with one-set defaults', async () => {
  vi.mocked(costsApi.initial).mockResolvedValue({ ...input, unit: '件', noMaterialReason: '', noLaborReason: '' })
  vi.mocked(domainApi.materials).mockResolvedValue({ items: [{ id: 'm1', name: '合成布料', materialCode: 'SYN1', materialType: '布料', unit: '米', status: 'ACTIVE' }], mockData: false })
  vi.mocked(costsApi.operations).mockResolvedValue([{ id: 'o1', name: '加工', enabled: true, version: 0 }])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  expect(w.get('.cost-list-toolbar').text()).not.toContain('工序管理')
  expect(w.get('select[aria-label="成本状态"]').findAll('option').map(o => o.text())).toEqual(['全部状态', '草稿', '已生效'])
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  expect(w.text()).not.toContain('计算设置'); expect(w.text()).not.toContain('读取产品辅料')
  await button('保存草稿').trigger('click'); expect(costsApi.save).not.toHaveBeenCalled(); expect(w.get('.cost-editor-error').text()).toContain('请先选择')
  await w.get('select[aria-label="第1行辅料"]').setValue('m1'); await w.get('input[aria-label="材料用量"]').setValue(2)
  await w.get('select[aria-label="第1行加工项目"]').setValue('o1')
  await w.get('input[aria-label="人工单价"]').trigger('focus'); await w.get('input[aria-label="人工单价"]').setValue('1.2345'); await w.get('input[aria-label="人工单价"]').trigger('blur')
  expect(w.get('input[aria-label="人工单价"]').element).toHaveProperty('value', '1.235')
  vi.mocked(costsApi.preview).mockResolvedValue(version('4.000').snapshot)
  await button('保存草稿').trigger('click'); await flushPromises()
  expect(costsApi.preview).toHaveBeenLastCalledWith('s1', expect.objectContaining({ unit: '套', baseQuantity: 1, materials: [expect.objectContaining({ materialId: 'm1', quantity: 2, usageUnit: '米' })], labor: [expect.objectContaining({ operationId: 'o1', price: 1.235 })] }))
  w.unmount()
})

it('groups versions into cards and defaults only the current effective snapshot to expanded', async () => {
  const old = { ...version('4.500', 'HISTORICAL'), id: 'old', versionNumber: 1 }
  const current = { ...version('6.750'), id: 'current', versionNumber: 2 }
  const draft = { ...version('7.125', 'DRAFT'), id: 'draft', versionNumber: 3 }
  vi.mocked(costsApi.versions).mockResolvedValue([old, current, draft])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  await w.findAll('button').find(b => b.text() === '详情 / 维护')!.trigger('click'); await flushPromises()
  const rows = w.findAll('.cost-version-row')
  expect(rows.map(r => r.attributes('data-version-id'))).toEqual(['draft', 'current', 'old'])
  expect(rows[0]!.text()).toContain('7.125'); expect(rows[1]!.text()).toContain('当前使用'); expect(rows[2]!.text()).toContain('已被新版本替换')
  expect(rows.map(r => r.get('.cost-badge').text())).toEqual(['草稿', '已生效', '已过期'])
  expect(w.find('.cost-version-picker').exists()).toBe(false); expect(w.findAll('.cost-version-expanded')).toHaveLength(1)
  expect(w.findAll('.cost-version-group')).toHaveLength(3)
  expect(w.find('#cost-version-detail-current').exists()).toBe(true)
  await rows[2]!.findAll('button').find(b => b.text() === '展开明细')!.trigger('click')
  expect(w.get('#cost-version-detail-old').find('.cost-metrics').exists()).toBe(false)
  expect(w.get('#cost-version-detail-old').text()).toContain('材料'); expect(w.findAll('.cost-version-expanded')).toHaveLength(2)
  await rows[0]!.findAll('button').find(b => b.text() === '展开明细')!.trigger('click')
  expect(w.findAll('.cost-version-expanded')).toHaveLength(3)
  await rows[1]!.findAll('button').find(b => b.text() === '收起')!.trigger('click')
  expect(w.find('#cost-version-detail-current').exists()).toBe(false)
  expect(w.get('.cost-sheet__footer').text()).not.toContain('导出成本明细')
  w.unmount()
})

it('updates amounts immediately during input without preview requests or blocking typing', async () => {
  const data = { ...input, materials: [{ materialId: 'm1', quantity: 0.5, usageUnit: '米', conversion: 1, perProducts: 1, lossPercent: 0, remark: '' }], labor: [{ operationId: 'o1', price: 1, basis: 'PIECE' as const, times: 1, perProducts: 1, remark: '' }] }
  vi.mocked(costsApi.initial).mockResolvedValue(data)
  vi.mocked(domainApi.materials).mockResolvedValue({ items: [{ id: 'm1', name: '合成材料', materialCode: 'SYN1', materialType: '布料', unit: '米', status: 'ACTIVE' }], mockData: false })
  vi.mocked(costsApi.prices).mockResolvedValue([{ materialId: 'm1', netPrice: '5.6', unit: '米', source: 'MANUAL', referenceId: null, reason: '', version: 0 }])
  vi.mocked(costsApi.operations).mockResolvedValue([{ id: 'o1', name: '加工', enabled: true, version: 0 }])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  await w.findAll('button').find(b => b.text() === '详情 / 维护')!.trigger('click'); await flushPromises()
  await w.findAll('button').find(b => b.text() === '新建成本草稿')!.trigger('click'); await flushPromises()
  expect(w.text()).not.toContain('查看合计'); expect(w.get('.cost-summary-total').text()).toContain('3.800')
  await w.get('input[aria-label="材料用量"]').setValue(2)
  expect(w.get('.cost-summary-total').text()).toContain('12.200')
  const price = w.get('input[aria-label="人工单价"]'); await price.trigger('focus'); await price.setValue('1.2345')
  expect(w.get('.cost-summary-total').text()).toContain('12.435')
  expect(price.attributes('disabled')).toBeUndefined(); expect(costsApi.preview).not.toHaveBeenCalled(); expect(costsApi.save).not.toHaveBeenCalled()
  expect(w.get('.cost-manage-operation').text()).toBe('管理加工项目'); w.unmount()
})


it('confirms effectiveness without a reason input and preserves the draft note', async () => {
  const draft = { ...version('7.125', 'DRAFT'), reason: '调整用量', publishedAt: null }
  vi.mocked(costsApi.versions).mockResolvedValue([draft])
  vi.mocked(domainApi.productMaterialRelations).mockResolvedValue([])
  vi.mocked(costsApi.version).mockResolvedValue(draft)
  vi.mocked(costsApi.publish).mockResolvedValue({ ...draft, status: 'EFFECTIVE' })
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (name: string) => w.findAll('button').find(b => b.text() === name)!
  await button('详情 / 维护').trigger('click'); await flushPromises()
  expect(w.get('.cost-version-table thead').text()).toContain('生效时间')
  expect(w.get('.cost-version-row').findAll('td')[4]!.text()).toBe('—')
  await button('确认生效').trigger('click'); await flushPromises()
  expect(w.text()).not.toContain('生效原因')
  expect(button('确认').attributes('disabled')).toBeUndefined()
  await button('确认').trigger('click'); await flushPromises()
  expect(costsApi.publish).toHaveBeenCalledWith(draft, '调整用量')
  w.unmount()
})


it('restores draft notes and disables saving until a real edit or a stale source', async () => {
  const saved = { ...version('0', 'DRAFT'), reason: '原备注' }
  vi.mocked(costsApi.versions).mockResolvedValue([saved])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('编辑草稿').trigger('click'); await flushPromises()
  const note = w.get('.cost-simple-summary .cost-optional-note input')
  expect(note.element).toHaveProperty('value', '原备注'); expect(button('保存草稿').attributes('disabled')).toBeDefined()
  await note.setValue('更改备注'); expect(button('保存草稿').attributes('disabled')).toBeUndefined()
  await note.setValue('原备注'); expect(button('保存草稿').attributes('disabled')).toBeDefined()
  await button('保存草稿').trigger('click'); expect(costsApi.save).not.toHaveBeenCalled(); w.unmount()
})
it('locks duplicate saves and distinguishes a committed save from refresh failure', async () => {
  const saved = { ...version('0', 'DRAFT'), reason: '新增成本草稿' }
  vi.mocked(costsApi.preview).mockResolvedValue(saved.snapshot)
  let finish!: (value: CostVersion) => void
  vi.mocked(costsApi.save).mockImplementation(() => new Promise(resolve => { finish = resolve }))
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  const save = w.get('.cost-save-button'); await save.trigger('click'); await flushPromises(); await save.trigger('click')
  expect(costsApi.save).toHaveBeenCalledTimes(1); expect(save.attributes('disabled')).toBeDefined()
  vi.mocked(costsApi.versions).mockRejectedValueOnce(new Error('列表网络错误'))
  finish(saved); await flushPromises()
  expect(w.text()).toContain('成本草稿已保存'); expect(w.text()).toContain('无需重复提交'); expect(w.find('.cost-editor').exists()).toBe(false)
  expect(w.get('.cost-version-row').text()).toContain('草稿')
  vi.mocked(costsApi.versions).mockResolvedValue([saved]); await button('刷新查看').trigger('click'); await flushPromises()
  expect(costsApi.save).toHaveBeenCalledTimes(1); expect(w.text()).not.toContain('无需重复提交'); w.unmount()
})
it('shows draft prices under the draft filter even when an effective version exists', async () => {
  vi.mocked(costsApi.groups).mockResolvedValue({ items: [{ ...group, children: [{ ...row, current: version('2'), draft: version('9', 'DRAFT') }] }], totalCount: 1, matchingSkuCount: 1 })
  const w = setup(); await flushPromises(); await w.get('select[aria-label="成本状态"]').setValue('DRAFT'); await w.get('.cost-filters').trigger('submit'); await flushPromises()
  expect(w.get('.cost-total-cell').text()).toContain('9.000'); expect(w.get('.cost-total-cell').text()).toContain('草稿金额'); expect(w.text()).toContain('另有生效版本'); w.unmount()
})
it('loads all sibling pages and labels each available copy version', async () => {
  vi.mocked(costsApi.list).mockImplementation(async (_q, _state, page) => page === 0 ? { items: [row], totalCount: 101 } : { items: [{ ...row, sku: { ...row.sku, id: 'last', name: '末页子体' }, current: version('2'), draft: version('3', 'DRAFT') }], totalCount: 101 })
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises(); await button('复制其他子体成本').trigger('click')
  expect(costsApi.list).toHaveBeenCalledWith('', '', 1, 100, 'p1')
  const choices = w.get('select[aria-label="复制同父体成本"]').text()
  expect(choices).toContain('末页子体 · V2 · 已生效'); expect(choices).toContain('末页子体 · V2 · 草稿'); w.unmount()
})
it('explains blocked publication without expanding a version', async () => {
  vi.mocked(costsApi.versions).mockResolvedValue([version('0', 'DRAFT', ['合成布料：缺少价格'])])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click'); await w.findAll('button').find(b => b.text() === '详情 / 维护')!.trigger('click'); await flushPromises()
  expect(w.get('.cost-version-blocker').text()).toContain('缺少价格'); expect(w.get('.cost-version-blocker').text()).toContain('编辑草稿处理'); expect(w.find('.cost-version-expanded').exists()).toBe(false); w.unmount()
})
it('resumes a pending route after discarding and cancels it when keeping edits', async () => {
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('新建成本草稿').trigger('click'); await flushPromises()
  await w.get('.cost-simple-summary .cost-optional-note input').setValue('未保存备注')
  const guard = vi.mocked(onBeforeRouteLeave).mock.calls.at(-1)![0] as () => boolean | Promise<boolean>
  const keep = guard(); await flushPromises(); await w.get('.unsaved-keep').trigger('click'); expect(await keep).toBe(false)
  const leave = guard(); await flushPromises(); await w.get('.unsaved-discard').trigger('click'); expect(await leave).toBe(true); expect(w.find('.cost-editor').exists()).toBe(false); w.unmount()
})

it('locks repeated publication and removes its action even if the follow-up refresh fails', async () => {
  const draft = version('2', 'DRAFT')
  vi.mocked(costsApi.versions).mockResolvedValue([draft]); vi.mocked(costsApi.version).mockResolvedValue(draft)
  vi.mocked(domainApi.productMaterialRelations).mockResolvedValue([])
  let finish!: (value: CostVersion) => void
  vi.mocked(costsApi.publish).mockImplementation(() => new Promise(resolve => { finish = resolve }))
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('确认生效').trigger('click'); await flushPromises()
  const confirm = button('确认'); await confirm.trigger('click'); await confirm.trigger('click')
  expect(costsApi.publish).toHaveBeenCalledTimes(1); expect(confirm.attributes('disabled')).toBeDefined()
  vi.mocked(costsApi.versions).mockRejectedValueOnce(new Error('刷新失败'))
  finish({ ...draft, status: 'EFFECTIVE', revision: 1 }); await flushPromises()
  expect(w.text()).toContain('成本已生效'); expect(w.find('.cost-version-publish').exists()).toBe(false); expect(w.find('.cost-sheet--confirm').exists()).toBe(false); w.unmount()
})
it('rechecks a draft source before showing the publication confirmation', async () => {
  const draft = version('2', 'DRAFT')
  vi.mocked(costsApi.versions).mockResolvedValue([draft]); vi.mocked(costsApi.version).mockResolvedValue({ ...draft, stale: true })
  vi.mocked(domainApi.productMaterialRelations).mockResolvedValue([])
  const w = setup(); await flushPromises(); await w.get('.cost-parent-toggle').trigger('click')
  const button = (text: string) => w.findAll('button').find(b => b.text() === text)!
  await button('详情 / 维护').trigger('click'); await flushPromises(); await button('确认生效').trigger('click'); await flushPromises()
  expect(w.find('.cost-sheet--confirm').exists()).toBe(false); expect(w.text()).toContain('已变化'); expect(costsApi.publish).not.toHaveBeenCalled(); w.unmount()
})
