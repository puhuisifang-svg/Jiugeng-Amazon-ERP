import {mount,flushPromises} from '@vue/test-utils'
import {it,expect,vi,beforeEach} from 'vitest'
import PurchaseTrackingDialog from './PurchaseTrackingDialog.vue'
const h=vi.hoisted(()=>({tracking:vi.fn()}))
vi.mock('@/api/purchaseManagement',()=>({purchaseManagementApi:h}))
beforeEach(()=>{vi.clearAllMocks()})
const mountDialog=()=>mount(PurchaseTrackingDialog,{props:{orderId:'order',shipment:{id:'ship',carrier:'中通',trackingNumber:'SYN123',completed:false}},global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
it('queries once and displays the timeline without treating arrival as receipt confirmation',async()=>{
 h.tracking.mockResolvedValue({carrier:'中通',trackingNumber:'SYN123',state:'已签收',message:'',events:[{time:'2026-12-01 10:00:00',context:'包裹已签收'}],queriedAt:'2026-12-01T02:00:00Z'})
 const w=mountDialog();await flushPromises();expect(h.tracking).toHaveBeenCalledOnce();expect(w.text()).toContain('已签收');expect(w.findAll('li')).toHaveLength(1);expect(w.text()).not.toContain('确认收货');w.unmount()
})
it('shows query failures with corrective inputs instead of a false empty timeline',async()=>{
 h.tracking.mockRejectedValue(new Error('顺丰需要手机号后4位'))
 const w=mountDialog();await flushPromises();expect(w.get('[role="alert"]').text()).toContain('后4位');expect(w.find('ol').exists()).toBe(false)
 await w.get('input').setValue('1234');h.tracking.mockResolvedValue({state:'暂无轨迹',events:[],message:'暂未查到物流轨迹',queriedAt:'2026-12-01T02:00:00Z'})
 await w.get('form').trigger('submit');await flushPromises();expect(h.tracking).toHaveBeenLastCalledWith('order','ship','','1234');expect(w.text()).toContain('暂未查到物流轨迹');w.unmount()
})
