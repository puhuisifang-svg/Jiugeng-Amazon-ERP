import {mount,flushPromises} from '@vue/test-utils'
import {describe,it,expect,vi,beforeEach} from 'vitest'
import CandidateWorkbenchView from './CandidateWorkbenchView.vue'
const h=vi.hoisted(()=>({list:vi.fn(),remove:vi.fn(),confirm:vi.fn(),write:true}))
vi.mock('vue-router',()=>({useRoute:()=>({params:{}}),useRouter:()=>({push:vi.fn()}),onBeforeRouteLeave:vi.fn(),onBeforeRouteUpdate:vi.fn()}))
vi.mock('@/api/candidates',()=>({candidatesApi:{list:h.list,remove:h.remove}}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:h.confirm}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>h.write,user:{value:{displayName:'Synthetic'}}}}))
function view(){return mount(CandidateWorkbenchView,{global:{stubs:{TableViewport:{template:'<div><slot/></div>'},ListPagination:true,SuccessToast:true,RouterLink:true,QuickDraft:true}}})}
beforeEach(()=>{vi.clearAllMocks();h.write=true;h.list.mockResolvedValue({items:[],total:0,counts:{TODO:2,PARKED:1,DEVELOPMENT:3},owners:['Researcher']})})
describe('candidate list',()=>{
 it('confirms deletion, sends displayed version and refreshes the list',async()=>{h.list.mockResolvedValue({items:[{id:'one',title:'Example',state:'NEW',document:{},version:7}],total:1,counts:{NEW:1}});h.confirm.mockResolvedValue(false);const w=view();await flushPromises();await w.get('.candidate-delete').trigger('click');await flushPromises();expect(h.remove).not.toHaveBeenCalled();h.confirm.mockResolvedValue(true);await w.get('.candidate-delete').trigger('click');await flushPromises();expect(h.remove).toHaveBeenCalledWith('one',7);expect(h.list).toHaveBeenCalledTimes(2);w.unmount()})
 it('shows deletion failure without removing the row',async()=>{h.list.mockResolvedValue({items:[{id:'one',title:'Example',state:'NEW',document:{},version:7}],total:1,counts:{NEW:1}});h.confirm.mockResolvedValue(true);h.remove.mockRejectedValueOnce(new Error('候选已更新'));const w=view();await flushPromises();await w.get('.candidate-delete').trigger('click');await flushPromises();expect(w.text()).toContain('候选已更新');expect(w.find('.candidate-delete').exists()).toBe(true);w.unmount()})
 it('searches only after submit, sends source and owner filters together',async()=>{const w=view();await flushPromises();await w.get('input').setValue('foldable');await w.get('.pick-filters select').setValue('OTHER');expect(h.list).toHaveBeenCalledTimes(1);await w.get('form').trigger('submit');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({q:'foldable',source:'OTHER',page:1}));w.unmount()})
 it('switches state with counts and resets pagination',async()=>{const w=view();await flushPromises();await w.get('.pick-head select').setValue('PARKED');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({state:'PARKED',page:1}));expect(w.findAll('.pick-head select option').map(o=>o.text())).toEqual(['待挑选 2','暂不做 1','已转开发 3']);w.unmount()})
 it('displays a recoverable request error and hides create for readers',async()=>{h.write=false;h.list.mockRejectedValue(new Error('网络暂时不可用'));const w=view();await flushPromises();expect(w.text()).toContain('网络暂时不可用');expect(w.findAll('button').some(b=>b.text().includes('收集'))).toBe(false);expect(w.text()).toContain('重试');w.unmount()})
 it('keeps zero purchases distinct from missing data and groups source dates beside the card facts',async()=>{
  const items=[{id:'one',title:'Item',version:1,state:'NEW',document:{},observation:{
   price:30,currency:'USD',rating:4.2,salesValue:0,oalurFields:['price','rating'],oalurObservedAt:'2026-12-10',
  }},{id:'two',title:'No facts',version:1,state:'NEW',document:{}}]
  h.list.mockResolvedValue({items,total:items.length})
  const w=view();await flushPromises()
  const [one,two]=w.findAll('.pick-copy')
  expect(one!.get('.tile-facts b').text()).toBe('30 USD')
  expect(one!.get('.tile-rating').text()).toContain('4.2')
  expect(one!.get('.tile-context').text()).toContain('近月 0')
  expect(one!.get('.tile-source').attributes('title')).toContain('售价 2026-12-10、评分 2026-12-10')
  expect(two!.get('.tile-context').text()).toBe('近月 —')
  expect(two!.find('.tile-source').exists()).toBe(false)
  w.unmount()
 })
 it('starts with photos, limits comparison to six and combines the selected notes in a single draft',async()=>{
  const items=Array.from({length:7},(_,i)=>({id:'item'+i,title:'Item '+i,state:'NEW',version:3,document:{name:'Item '+i,conclusion:'idea'+i}}))
  h.list.mockResolvedValue({items,total:7,buckets:{TODO:7}})
  const w=view();await flushPromises()
  expect(h.list).toHaveBeenCalledWith(expect.objectContaining({state:'TODO'}))
  expect(w.get('.pick-filters').attributes('style')).toContain('display: none')
  expect(w.findAll('.pick-picture')).toHaveLength(7)
  const boxes=w.findAll<HTMLInputElement>('.pick-check')
  for(const box of boxes.slice(0,6))await box.setValue(true)
  expect(boxes[6]!.element.disabled).toBe(true)
  for(const box of boxes.slice(2,6))await box.setValue(false)
  await w.get('.pick-actions .pick-main').trigger('click')
  expect(w.findAll('.pick-compare-grid article')).toHaveLength(2)
  await w.findAll('.pick-compare-grid article')[1]!.get('button').trigger('click')
  await w.get('.pick-compare-grid textarea').setValue('new direction')
  await w.get('.pick-actions .pick-main').trigger('click')
  expect(w.getComponent({name:'QuickDraft'}).props()).toMatchObject({
   primary:{id:'item1'},others:[{id:'item0'}],direction:'new direction；idea1',
  })
  w.unmount()
 })
})
