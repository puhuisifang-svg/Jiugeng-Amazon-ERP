import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
const api=vi.hoisted(()=>({list:vi.fn(),get:vi.fn(),export:vi.fn(),remove:vi.fn(),canAccess:vi.fn(),confirm:vi.fn()}))
vi.mock('@/api/customsDocuments',()=>({customsDocumentsApi:api}))
vi.mock('@/state/session',()=>({session:{canAccess:api.canAccess}}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:api.confirm}))
vi.mock('@/components/CustomsDocumentEditor.vue',()=>({default:{
  name:'EditorStub',props:['document','writable','copy','exportable'],emits:['close'],template:'<div />',
}}))
import View from './CustomsDocumentsView.vue'
const row={id:'syn',documentNo:'SYN-DELETE',status:'VOID',seller:'Synthetic',buyer:'',destination:'',itemCount:1,version:4,createdAt:'2026-10-01T00:00:00Z',screenshotUploaded:true,invoiceUploaded:false,updatedAt:'2026-11-04T00:00:00Z'}
beforeEach(()=>{vi.clearAllMocks();api.canAccess.mockReturnValue(true);api.confirm.mockResolvedValue(true);api.remove.mockResolvedValue(undefined);api.list.mockResolvedValue({items:[row],totalCount:1})})
const removeButton=(w:ReturnType<typeof mount>)=>w.findAll('tbody button').find(b=>b.text()==='删除')!
describe('报关单据打开模式', () => {
  const draft = { ...row, status: 'DRAFT', fileStatus: 'PENDING_FILES' }
  const document = { ...draft, fields: {}, items: [] }
  beforeEach(() => {
    api.list.mockResolvedValue({ items: [draft], totalCount: 1 })
    api.get.mockResolvedValue(document)
  })

  it('有写权限时单号和详情仍只读，编辑、复制和新建分开处理', async () => {
    const w = mount(View)
    await flushPromises()
    for (const [label, writable, copy] of [
      [row.documentNo, false, false], ['编辑', true, false], ['详情', false, false],
      ['复制', true, true], ['新建报关单据', true, false], ['详情', false, false],
    ] as const) {
      await w.findAll('button').find(b => b.text() === label)!.trigger('click')
      await flushPromises()
      const editor = w.getComponent({ name: 'EditorStub' })
      expect(editor.props()).toMatchObject({
        document: label === '新建报关单据' ? undefined : document, writable, copy, exportable: true,
      })
      editor.vm.$emit('close')
      await flushPromises()
    }
    expect(api.get).toHaveBeenCalledTimes(5)
    w.unmount()
  })

  it.each([
    [draft, false], [row, true], [{ ...draft, fileStatus: 'COMPLETED' }, true],
  ] as const)('无写权限或单据锁定时隐藏编辑并允许查看 %o', async (record, canWrite) => {
    api.list.mockResolvedValue({ items: [record], totalCount: 1 })
    api.get.mockResolvedValue({ ...document, ...record })
    api.canAccess.mockImplementation((permissions: string[]) => canWrite || !permissions.includes('products.write'))
    const w = mount(View)
    await flushPromises()
    const actions = w.findAll('tbody button')
    expect(actions.some(b => b.text() === '编辑')).toBe(false)
    await actions.find(b => b.text() === '详情')!.trigger('click')
    await flushPromises()
    expect(w.getComponent({ name: 'EditorStub' }).props()).toMatchObject({ writable: false, copy: false })
    w.unmount()
  })

  it('详情读取失败时不重新打开上一次的编辑窗口', async () => {
    const w = mount(View)
    await flushPromises()
    await w.findAll('tbody button').find(b => b.text() === '编辑')!.trigger('click')
    await flushPromises()
    w.getComponent({ name: 'EditorStub' }).vm.$emit('close')
    await flushPromises()
    api.get.mockRejectedValueOnce(new Error('读取失败'))
    await w.findAll('tbody button').find(b => b.text() === row.documentNo)!.trigger('click')
    await flushPromises()
    expect(w.get('[role="alert"]').text()).toContain('读取失败')
    expect(w.findComponent({ name: 'EditorStub' }).exists()).toBe(false)
    w.unmount()
  })
})

describe('报关单据删除',()=>{
 it('shows category status and creation time instead of the later update time',async()=>{const w=mount(View);await flushPromises();expect(w.get('thead').text()).toContain('创建时间');expect(w.get('tbody').text()).toContain('2026-10-01');expect(w.get('tbody').text()).not.toContain('2026-11-04');expect(w.get('.customs-file-badge.uploaded').text()).toContain('申报订单截图');expect(w.get('.customs-file-badge.pending').text()).toContain('发票');w.unmount()})
 it('confirms deletion and removes the row after success',async()=>{
  const w=mount(View);await flushPromises();api.confirm.mockResolvedValueOnce(false);await removeButton(w).trigger('click');await flushPromises();expect(api.remove).not.toHaveBeenCalled()
  api.list.mockResolvedValue({items:[],totalCount:0});await removeButton(w).trigger('click');await flushPromises()
  expect(api.confirm).toHaveBeenCalledWith(expect.stringContaining('SYN-DELETE'));expect(api.remove).toHaveBeenCalledWith('syn',4);expect(w.get('tbody').text()).not.toContain('SYN-DELETE');expect(w.text()).toContain('单据已删除');w.unmount()
 })
 it('keeps the row and shows deletion failures',async()=>{
  const w=mount(View);await flushPromises();api.remove.mockRejectedValueOnce(new Error('单据已变化，请刷新后再删除'));await removeButton(w).trigger('click');await flushPromises()
  expect(w.get('[role="alert"]').text()).toContain('单据已变化');expect(w.get('tbody').text()).toContain('SYN-DELETE');expect(removeButton(w).attributes('disabled')).toBeUndefined();w.unmount()
 })
 it('returns to the previous page after deleting its last row',async()=>{
  api.list.mockResolvedValue({items:[row],totalCount:21});const w=mount(View);await flushPromises();await w.get('[aria-label="下一页"]').trigger('click');await flushPromises()
  api.list.mockResolvedValueOnce({items:[],totalCount:20}).mockResolvedValueOnce({items:[{...row,id:'other',documentNo:'SYN-OTHER'}],totalCount:20})
  await removeButton(w).trigger('click');await flushPromises();expect(api.list).toHaveBeenLastCalledWith('','',0,20,'');expect(w.get('tbody').text()).toContain('SYN-OTHER');w.unmount()
 })
 it('hides deletion for read-only users',async()=>{api.canAccess.mockReturnValue(false);const w=mount(View);await flushPromises();expect(removeButton(w)).toBeUndefined();w.unmount()})
})

describe('列表导出报关资料分组提示', () => {
  const incomplete = new Error('请完善后导出或标记已核对：商品1：品名、商品1：申报要素、商品2：单价须大于0、商品3：SKU、商品4：商品编号')
  function prepare() {
    api.list.mockResolvedValue({ items: [{ ...row, status: 'DRAFT', itemCount: 4 }], totalCount: 1 })
    api.export.mockRejectedValueOnce(incomplete)
  }
  const exportButton = (w: ReturnType<typeof mount>) => w.findAll('tbody button').find(b => b.text() === '导出')!
  it('同版本补充 SKU，长列表可展开，普通导出失败保持原文', async () => {
    prepare()
    api.get.mockResolvedValueOnce({ ...row, items: [{ sku: 'SYN-ONE' }] })
    const w = mount(View)
    await flushPromises()
    await exportButton(w).trigger('click')
    await flushPromises()
    expect(api.get).toHaveBeenCalledWith(row.id)
    expect(w.get('.check-summary').text()).toContain(row.documentNo)
    expect(w.get('.check-product').text()).toContain('SYN-ONE')
    expect(w.get('.check-fields').text()).toBe('中文申报品名、申报要素')
    expect(w.findAll('.check-product')).toHaveLength(3)
    await w.get('.check-expand').trigger('click')
    expect(w.findAll('.check-product')).toHaveLength(4)
    expect(w.text()).toContain('商品编号（HS）')
    api.export.mockRejectedValueOnce(new Error('导出失败，请重试'))
    await exportButton(w).trigger('click')
    await flushPromises()
    expect(w.get('[role="alert"]').text()).toBe('导出失败，请重试')
    expect(api.get).toHaveBeenCalledTimes(1)
    w.unmount()
  })
  it('无读取权限时显示项号，不请求详情', async () => {
    prepare()
    api.canAccess.mockImplementation((permissions: string[]) => permissions.includes('products.export'))
    const w = mount(View)
    await flushPromises()
    await exportButton(w).trigger('click')
    await flushPromises()
    expect(api.get).not.toHaveBeenCalled()
    expect(w.get('.check-product').text()).toContain('第 1 项')
    w.unmount()
  })
  it('版本不符或无法读取详情时仅显示项号和问题', async () => {
    prepare()
    api.get.mockResolvedValueOnce({ ...row, version: 5, items: [{ sku: 'SYN-STALE' }] })
    const w = mount(View)
    await flushPromises()
    await exportButton(w).trigger('click')
    await flushPromises()
    expect(w.get('.check-product').text()).not.toContain('SYN-STALE')
    api.get.mockRejectedValueOnce(new Error('读取失败'))
    api.export.mockRejectedValueOnce(incomplete)
    await exportButton(w).trigger('click')
    await flushPromises()
    expect(w.get('.check-product').text()).toContain('第 1 项')
    expect(w.get('.customs-checks').text()).toContain('单价须大于0')
    w.unmount()
  })
})
