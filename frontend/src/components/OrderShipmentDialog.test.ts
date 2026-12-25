import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, expect, it, vi } from 'vitest'
const state=vi.hoisted(()=>({allowed:true}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>state.allowed}}))
vi.mock('@/api/orders',()=>({ordersApi:{get:vi.fn(),arrange:vi.fn()}}))
import {ordersApi,type CustomerOrder} from '@/api/orders'
import OrderShipmentDialog from './OrderShipmentDialog.vue'
const order = { id: 'o1', orderNumber: 'SYN-ORDER', customerName: '合成客户', status: 'CONFIRMED', version: 2, details: { source: 'OFFLINE', externalNumber:'SYN-CLIENT-ORDER', recipient: '合成人', phone: 'SYN-PHONE', address: '合成地址', invoiceRequired: true, orderDate: '2026-10-26', deliveryDate: '2026-10-27', lines: [] }, lines: [{ id: 'l1', product: { customerProductCode: 'CLIENT-ORDER' }, details: { name: '合成SKU', quantity: 10.5, unit: '米', deliveryDate: '2026-10-27', remark: '' }, allocatedQuantity: 2, shippedQuantity: 3 }], invoiceTitle: { invoiceTitle: '合成抬头' }, totalAmount: '101.00' } as unknown as CustomerOrder

beforeEach(()=>{HTMLDialogElement.prototype.showModal=function(){this.open=true};HTMLDialogElement.prototype.close=function(){this.open=false};vi.resetAllMocks();state.allowed=true;vi.mocked(ordersApi.get).mockResolvedValue(order);vi.mocked(ordersApi.arrange).mockResolvedValue([])})
it('seeds each new shipment once and submits the edited or cleared note unchanged', async () => {
 const source=order.lines[0]!
 const header='分两批发出\r\n周五到货'
 const lines=['', '单独装箱', '分两批发出\n周五到货', '轻放'].map((remark,i)=>({
   ...source,id:'item-'+i,details:{...source.details,quantity:8,remark},
 }))
 vi.mocked(ordersApi.get).mockResolvedValueOnce({...order,details:{...order.details,remark:header},lines})
 const w=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}})
 await flushPromises()
 const notes=w.findAll<HTMLTextAreaElement>('[aria-label="发货备注"]')
 const shared='分两批发出\n周五到货'
 expect(notes.map(n=>n.element.value)).toEqual([shared,shared+'\n单独装箱',shared,shared+'\n轻放'])
 await notes[2]!.setValue('')
 await notes[3]!.setValue('只按本次要求包装')
 await w.findAll('[aria-label="本次数量"]')[3]!.setValue(2)
 await w.get('form').trigger('submit')
 expect(vi.mocked(ordersApi.arrange).mock.calls[0]![1].items.map(row=>row.remark))
   .toEqual([shared,shared+'\n单独装箱','','只按本次要求包装'])
 expect(lines[3]!.details.remark).toBe('轻放')
 w.unmount()
})
it('keeps an overlong order note visible and requires shortening only on selected rows', async () => {
 const source=order.lines[0]!
 const header='甲'.repeat(500)
 const lines=['打包', ''].map((remark,i)=>({...source,id:'item-'+i,details:{...source.details,quantity:8,remark}}))
 vi.mocked(ordersApi.get).mockResolvedValueOnce({...order,details:{...order.details,remark:header},lines})
 const w=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}})
 await flushPromises()
 const input=w.get<HTMLTextAreaElement>('[aria-label="发货备注"]')
 expect(input.element.value).toBe(header+'\n打包')
 expect(input.attributes('aria-invalid')).toBe('true')
 await w.get('form').trigger('submit')
 expect(ordersApi.arrange).not.toHaveBeenCalled()
 expect(w.get('[role=alert]').text()).toContain('超出 3 字')
 await w.get('input[type=checkbox]').setValue(false)
 expect(w.find('[role=alert]').exists()).toBe(false)
 await w.get('input[type=checkbox]').setValue(true)
 await input.setValue('精简内容')
 await w.get('form').trigger('submit')
 expect(vi.mocked(ordersApi.arrange).mock.calls[0]![1].items.map(row=>row.remark)).toEqual(['精简内容',header])
 w.unmount()
})
it('prefills remaining quantities and recipient, then saves through the order association API',async()=>{
 const w=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}});await flushPromises()
 expect((w.get('[aria-label="本次数量"]').element as HTMLInputElement).value).toBe('5.5')
 expect(w.text()).toContain('CLIENT-ORDER')
 await w.get('[aria-label="本次数量"]').setValue(6);await w.get('form').trigger('submit');expect(ordersApi.arrange).not.toHaveBeenCalled()
 await w.get('[aria-label="本次数量"]').setValue(1.25);await w.get('form').trigger('submit');await flushPromises()
 expect(ordersApi.arrange).not.toHaveBeenCalled()
 expect(w.get('[role=alert]').text()).toContain('正整数')
 expect(w.get('[aria-label="本次数量"]').attributes('step')).toBe('1')
 await w.get('[aria-label="本次数量"]').setValue(1);await w.get('form').trigger('submit');await flushPromises()
 expect(ordersApi.arrange).toHaveBeenCalledWith('o1',expect.objectContaining({version:2,recipient:'合成人',items:[expect.objectContaining({lineId:'l1',quantity:1})]}),expect.any(String))
 expect(w.emitted('saved')).toHaveLength(1);w.unmount()
})
it('shows the exact balance below one unit and prevents a fractional shipment', async () => {
 const line=order.lines[0]!
 vi.mocked(ordersApi.get).mockResolvedValueOnce({...order,lines:[{...line,details:{...line.details,quantity:0.3},allocatedQuantity:0.1,shippedQuantity:0}]})
 const wrapper=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}})
 await flushPromises()
 expect((wrapper.get('[aria-label="本次数量"]').element as HTMLInputElement).value).toBe('0.2')
 expect(wrapper.text()).toContain('余量不足 1 米')
 expect(wrapper.get('[aria-label="本次数量"]').attributes('disabled')).toBeDefined()
 expect(wrapper.get('input[type=checkbox]').attributes('disabled')).toBeDefined()
 expect(wrapper.get('button[type=submit]').attributes('disabled')).toBeDefined()
 await wrapper.get('form').trigger('submit')
 expect(ordersApi.arrange).not.toHaveBeenCalled()
 wrapper.unmount()
})
it('does not let a sub-unit balance block other whole lines', async () => {
 const line=order.lines[0]!
 vi.mocked(ordersApi.get).mockResolvedValueOnce({...order,lines:[
   {...line,details:{...line.details,quantity:5.75}},
   {...line,id:'l2',details:{...line.details,unit:'公斤',quantity:9}},
 ]})
 const wrapper=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}})
 await flushPromises()
 await wrapper.get('form').trigger('submit')
 expect(ordersApi.arrange).toHaveBeenCalledWith('o1',expect.objectContaining({items:[expect.objectContaining({lineId:'l2',quantity:4})]}),expect.any(String))
 wrapper.unmount()
})
it('blocks fractional counted goods and boxes without rounding the order balance', async () => {
 const line=order.lines[0]!
 vi.mocked(ordersApi.get).mockResolvedValueOnce({...order,lines:[{...line,details:{...line.details,unit:'件'}}]})
 const wrapper=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}})
 await flushPromises()
 const quantity=wrapper.get('[aria-label="本次数量"]')
 expect((quantity.element as HTMLInputElement).value).toBe('5.5')
 expect(quantity.attributes('step')).toBe('1')
 await wrapper.get('form').trigger('submit')
 expect(wrapper.text()).toContain('正整数')
 await quantity.setValue(4)
 await wrapper.get('[aria-label="箱数"]').setValue(1.5)
 await wrapper.get('form').trigger('submit')
 expect(ordersApi.arrange).not.toHaveBeenCalled()
 await wrapper.get('[aria-label="箱数"]').setValue(1)
 await wrapper.get('form').trigger('submit')
 expect(ordersApi.arrange).toHaveBeenCalledTimes(1)
 wrapper.unmount()
})
it('retains the original request and disables edits after an uncertain failure',async()=>{
 vi.mocked(ordersApi.arrange).mockRejectedValueOnce(new Error('网络异常'))
 const w=mount(OrderShipmentDialog,{props:{orderId:'o1'},global:{stubs:{CustomerProductImage:true}}});await flushPromises()
 await w.get('[aria-label="本次数量"]').setValue(5)
 await w.get('form').trigger('submit');await flushPromises();expect(w.get('[role=alert]').text()).toContain('网络异常')
 expect(w.get('[aria-label="本次数量"]').attributes('disabled')).toBeDefined()
 await w.get('form').trigger('submit');await flushPromises()
 expect(vi.mocked(ordersApi.arrange).mock.calls[1]).toEqual(vi.mocked(ordersApi.arrange).mock.calls[0]);w.unmount()
})
it('rejects unauthorized access and non-confirmed source orders',async()=>{
 state.allowed=false;const w=mount(OrderShipmentDialog,{props:{orderId:'o1'}});await flushPromises();expect(ordersApi.get).not.toHaveBeenCalled();expect(w.text()).toContain('没有安排订单发货的权限');w.unmount()
 state.allowed=true;vi.mocked(ordersApi.get).mockResolvedValue({...order,status:'CANCELLED'});const draft=mount(OrderShipmentDialog,{props:{orderId:'o1'}});await flushPromises();expect(draft.text()).toContain('当前订单状态不可安排发货');expect(ordersApi.arrange).not.toHaveBeenCalled();draft.unmount()
})
