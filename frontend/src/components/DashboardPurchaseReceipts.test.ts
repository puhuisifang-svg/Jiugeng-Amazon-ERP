import {mount,flushPromises} from '@vue/test-utils'
import {beforeEach,it,expect,vi} from 'vitest'
import DashboardPurchaseReceipts from './DashboardPurchaseReceipts.vue'
const h=vi.hoisted(()=>({page:vi.fn(),shipmentSummaries:vi.fn(),allowed:true}))
vi.mock('@/api/purchaseManagement',async original=>({...await original<object>(),purchaseManagementApi:h}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>h.allowed}}))
vi.mock('vue-router',()=>({onBeforeRouteLeave:vi.fn(),RouterLink:{props:['to'],template:'<a :href="to"><slot/></a>'}}))
beforeEach(()=>{vi.clearAllMocks();h.allowed=true;h.shipmentSummaries.mockResolvedValue({});h.page.mockResolvedValue({items:[{id:'o1',orderNo:'SYN',supplierName:'合成供应商',status:'SUBMITTED',lines:[]}],total:51})})
it('requests only open server-paged orders and uses the shared receiving flow',async()=>{const w=mount(DashboardPurchaseReceipts,{props:{visible:true},global:{stubs:{PurchaseReceiveFlow:{props:['id'],template:'<div>共用收货 {{id}}</div>'}}}});await flushPromises();expect(h.page).toHaveBeenCalledWith(expect.objectContaining({status:'OPEN',type:''}),0,10);expect(w.emitted('count')?.[0]).toEqual([51]);await w.findAll('button').find(b=>b.text()==='确认收货')!.trigger('click');expect(w.text()).toContain('共用收货 o1');w.findComponent({name:'ListPagination'}).vm.$emit('update:page',2);await flushPromises();expect(h.page).toHaveBeenLastCalledWith(expect.anything(),1,10);w.unmount()})
it('does not request purchase data without reading permission',async()=>{h.allowed=false;const w=mount(DashboardPurchaseReceipts,{props:{visible:true}});await flushPromises();expect(h.page).not.toHaveBeenCalled();w.unmount()})

it('shows purchase date and item notes and keeps success visible after receiving closes',async()=>{
 h.page.mockResolvedValue({items:[{id:'o1',orderNo:'SYN',createdAt:'2026-11-26T17:00:00Z',supplierName:'合成供应商',status:'SUBMITTED',remark:'整单包装要求',lines:[{id:'l1',itemName:'合成商品',remark:'逐件贴标',orderedQuantity:2,receivedQuantity:0,unit:'件'}]}],total:1})
 const w=mount(DashboardPurchaseReceipts,{props:{visible:true},global:{stubs:{PurchaseItemImage:true,PurchaseReceiveFlow:{name:'PurchaseReceiveFlow',props:['id'],template:'<div>共用收货</div>'}}}});await flushPromises()
 expect(w.get('thead').text()).toContain('采购日期 / 供应商');expect(w.findAll('th')).toHaveLength(7);expect(w.get('tbody a').text()).toBe('2026-11-27');expect(w.get('.purchase-group-note').text()).not.toContain('合成商品');expect(w.text()).toContain('2026-11-27');expect(w.text()).toContain('逐件贴标');expect(w.text()).toContain('整单包装要求')
 await w.findAll('button').find(b=>b.text()==='确认收货')!.trigger('click');const flow=w.findComponent({name:'PurchaseReceiveFlow'})
 flow.vm.$emit('updated','收货成功，已登记本次 1 项商品。');flow.vm.$emit('completed','收货成功，已登记本次 1 项商品。');await flushPromises()
 expect(w.findComponent({name:'PurchaseReceiveFlow'}).exists()).toBe(false);expect(w.get('.success-toast').text()).toContain('收货成功');w.unmount()
})


it('shows all pending purchase items and places the order note after the last item',async()=>{
 const lines=Array.from({length:4},(_,i)=>({id:`line-${i}`,itemName:`合成商品${i+1}`,remark:`备注${i+1}`,orderedQuantity:10+i,receivedQuantity:i,unit:'件'}))
 h.page.mockResolvedValue({items:[{id:'o1',supplierName:'合成供应商',status:'SUBMITTED',remark:'整单说明',lines},{id:'o2',status:'SUBMITTED',lines:[]}],total:2})
 const w=mount(DashboardPurchaseReceipts,{props:{visible:true},global:{stubs:{PurchaseItemImage:true}}});await flushPromises()
 const rows=w.findAll('tbody tr')
 expect(rows).toHaveLength(5)
 lines.forEach((line,i)=>{
  expect(rows[i]!.get('.purchase-group-product').text()).toContain(line.itemName)
  expect(rows[i]!.get('.purchase-group-note').text()).toContain(line.remark)
 })
 expect(rows[0]!.findAll('[rowspan]').every(cell=>cell.attributes('rowspan')==='4')).toBe(true)
 expect(rows[4]!.get('[rowspan]').attributes('rowspan')).toBe('1')
 expect(rows[1]!.find('.dashboard-purchase-order-note').exists()).toBe(false)
 expect(rows[3]!.get('.dashboard-purchase-order-note').text()).toContain('整单说明')
 expect(w.text()).not.toContain('进入收货查看全部')
 expect(w.findAll('button').filter(b=>b.text()==='确认收货')).toHaveLength(2)
 w.unmount()
})

it('puts tracking after remarks and opens the shared tracking dialog on click',async()=>{
 h.shipmentSummaries.mockResolvedValue({o1:[{id:'ship1',carrier:'中通',trackingNumber:'SYN123',completed:false}]})
 const w=mount(DashboardPurchaseReceipts,{props:{visible:true},global:{stubs:{PurchaseTrackingDialog:{name:'PurchaseTrackingDialog',props:['orderId','shipment'],template:'<div>物流详情 {{shipment.trackingNumber}}</div>'}}}})
 await flushPromises();expect(w.findAll('th').map(h=>h.text()).slice(2,4)).toEqual(['备注','物流'])
 expect(w.findComponent({name:'PurchaseTrackingDialog'}).exists()).toBe(false)
 await w.get('.purchase-tracking-link').trigger('click');expect(w.text()).toContain('物流详情 SYN123');w.unmount()
})

it.each([[false,false],[true,false],[false,true]])('opens original waybill images from the homepage (legacy %s, tracking %s)',async (legacy,tracking)=>{
 h.page.mockResolvedValue({items:[{id:'o1',orderNo:'SYN',supplierName:'合成供应商',status:'SUBMITTED',lines:[],...(legacy?{waybillImageId:'synthetic-waybill'}:{})}],total:1})
 h.shipmentSummaries.mockResolvedValue(legacy?{}:{o1:[{id:'ship-image',carrier:'合成物流',trackingNumber:tracking?'SYN-1':'',imageId:'synthetic-waybill',completed:false}]})
 const w=mount(DashboardPurchaseReceipts,{props:{visible:true},global:{stubs:{
  AuthenticatedCatalogImage:{name:'AuthenticatedCatalogImage',props:['imageId','variant'],template:'<span>合成鉴权图片</span>'},
  ImagePreviewDialog:{name:'ImagePreviewDialog',props:['title'],template:'<div role="dialog"><slot/><button @click="$emit(\'close\')">关闭</button></div>'},
 }}})
 await flushPromises()
 expect(w.findComponent({name:'AuthenticatedCatalogImage'}).exists()).toBe(false)
 if(tracking)expect(w.text()).toContain('SYN-1')
 await w.get('button[aria-label="查看运单图片"]').trigger('click')
 expect(w.findComponent({name:'ImagePreviewDialog'}).props('title')).toBe('运单图片预览')
 expect(w.findComponent({name:'AuthenticatedCatalogImage'}).props()).toMatchObject({imageId:'synthetic-waybill',variant:'original'})
 expect(w.findComponent({name:'PurchaseTrackingDialog'}).exists()).toBe(false)
 await w.get('[role="dialog"] button').trigger('click')
 expect(w.findComponent({name:'AuthenticatedCatalogImage'}).exists()).toBe(false)
 w.unmount()
})
