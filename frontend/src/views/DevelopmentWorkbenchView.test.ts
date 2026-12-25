import {mount,flushPromises} from '@vue/test-utils'
import {describe,it,expect,vi,beforeEach} from 'vitest'
import {ApiError} from '@/api/client'
import DevelopmentWorkbenchView from './DevelopmentWorkbenchView.vue'
const h=vi.hoisted(()=>({list:vi.fn(),create:vi.fn(),command:vi.fn(),confirm:vi.fn(),write:true}))
vi.mock('vue-router',()=>({useRoute:()=>({params:{},query:{},fullPath:'/product-development',path:'/product-development'}),useRouter:()=>({push:vi.fn()}),onBeforeRouteLeave:vi.fn(),onBeforeRouteUpdate:vi.fn()}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:h.confirm}))
vi.mock('@/api/candidates',()=>({candidatesApi:{list:vi.fn(async()=>({items:[],total:0}))}}))
vi.mock('@/api/visualDevelopment',async original=>({...await original<typeof import('@/api/visualDevelopment')>(),visualDevelopment:{list:h.list,create:h.create,command:h.command,employees:vi.fn(async()=>[])}}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>h.write,user:{value:{id:'u1'}}}}))
function view(){return mount(DevelopmentWorkbenchView,{global:{stubs:{AccessDialog:{template:'<div><slot/><slot name="footer"/></div>'},DevelopmentImage:true,ListPagination:true,SuccessToast:true,RouterLink:{props:['to'],template:'<a :href="to"><slot/></a>'}}}})}
beforeEach(()=>{vi.clearAllMocks();localStorage.clear();h.write=true;h.confirm.mockResolvedValue(true);h.list.mockResolvedValue({items:[],total:0})})
describe('visual development list',()=>{
 it('shows image cards and independently links project IDs',async()=>{h.list.mockResolvedValue({items:[{project:{id:'new-id',title:'Synthetic',state:'DRAFT',stage:'DESIGN',document:{},updatedAt:'2026-11-29'},owner:'Developer',fileCount:2,nextAction:'完善资料并开始开发'}],total:1});const w=view();await flushPromises();expect(w.find('.np-collection article').text()).toContain('Synthetic');expect(w.get('.np-collection h3 a').attributes('href')).toBe('/product-development/new-id');expect(w.get('.np-collection .listrow a.link').attributes('href')).toBe('/product-development/new-id');expect(w.text()).toContain('2 份资料');w.unmount()})
 it('searches after submit and resets pagination with state changes',async()=>{const w=view();await flushPromises();await w.get('input').setValue('foldable');expect(h.list).toHaveBeenCalledTimes(1);await w.get('form').trigger('submit');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({q:'foldable',page:0}));await w.get('select[aria-label="项目状态"]').setValue('PENDING');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({state:'PENDING',page:0}));w.unmount()})
 it('preserves filters while changing cards to list',async()=>{const w=view();await flushPromises();await w.findAll('button').find(b=>b.text()==='列表')!.trigger('click');expect(w.get('.project-display button:last-child').attributes('aria-pressed')).toBe('true');expect(h.list).toHaveBeenCalledTimes(1);w.unmount()})
 it('displays recoverable request error and hides create for readers',async()=>{h.write=false;h.list.mockRejectedValue(new Error('网络暂时不可用'));const w=view();await flushPromises();expect(w.text()).toContain('网络暂时不可用');expect(w.text()).not.toContain('新建项目');expect(w.text()).toContain('重新加载');expect(w.find('.dev-list-empty').exists()).toBe(false);w.unmount()})
 it('clears applied filters from the no-results action without changing view mode',async()=>{const w=view();await flushPromises();await w.get('input').setValue('missing');await w.get('form').trigger('submit');await flushPromises();expect(w.get('.dev-list-empty').text()).toContain('没有匹配的项目');await w.findAll('button').find(b=>b.text()==='列表')!.trigger('click');await w.findAll('button').find(b=>b.text()==='清除筛选')!.trigger('click');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({q:'',state:'',page:0}));expect(w.get('.dev-list-empty').text()).toContain('从一个产品想法开始');expect(w.get('.project-display button:last-child').attributes('aria-pressed')).toBe('true');w.unmount()})
 it('shows loading separately from empty and error states',async()=>{let finish!:(value:object)=>void;h.list.mockReturnValue(new Promise(resolve=>finish=resolve));const w=view();expect(w.get('[role=status]').text()).toContain('正在加载项目');expect(w.find('.dev-list-empty').exists()).toBe(false);finish({items:[],total:0});await flushPromises();expect(w.find('[role=status]').exists()).toBe(false);expect(w.find('.dev-list-empty').exists()).toBe(true);w.unmount()})

 it('creates from an idea and persists the original goal in a single request',async()=>{
  h.create.mockResolvedValue({id:'new-project'})
  const w=view();await flushPromises()
  await w.findAll('button').find(b=>b.text()==='新建项目')!.trigger('click')
  await w.findAll('button').find(b=>b.text()==='自己的创意')!.trigger('click')
  await w.get('textarea[placeholder="描述你发现的需求"]').setValue('合成用途')
  await w.get('input[placeholder="填写新品名称"]').setValue('新产品')
  await w.get('textarea[placeholder="一句话描述开发方向"]').setValue('方便折叠')
  await w.findAll('button').find(b=>b.text()==='雾灰')!.trigger('click')
  const dimensions=w.findAll('.first-spec input')
  await dimensions[1]!.setValue('130')
  const submit=w.findAll('button').find(b=>b.text()==='进入选品分析')!
  expect(submit.attributes('disabled')).toBeDefined()
  await dimensions[2]!.setValue('90')
  await submit.trigger('click');await flushPromises()
  expect(h.create).toHaveBeenCalledWith(expect.objectContaining({styles:[expect.objectContaining({name:'雾灰 · 130 × 90 cm',width:'130',height:'90'})]}))
  expect(h.create).toHaveBeenCalledWith(expect.objectContaining({title:'新产品',ownerId:'u1',market:'US',idea:'合成用途',goal:'方便折叠',sourceKind:'IDEA'}))
  w.unmount()
 })
})


describe('development list removal',()=>{
 const row={project:{id:'remove-a',revision:7,title:'合成测试项目',state:'ACTIVE',stage:'DESIGN',document:{styles:[]},updatedAt:'2026-12-23'},fileCount:2,owner:'合成',linked:1}
 const page={items:[row],total:1}
 it('checks permission and cancellation before removing from the current list',async()=>{
   h.list.mockResolvedValue(page)
   h.write=false
   const readonly=view();await flushPromises()
   expect(readonly.find('.project-remove').exists()).toBe(false)
   readonly.unmount()
   h.write=true
   h.confirm.mockResolvedValueOnce(false)
   const w=view();await flushPromises()
   await w.get('.project-remove').trigger('click');await flushPromises()
   expect(h.confirm).toHaveBeenCalledWith(expect.stringContaining('已有 1 款建档'),{title:'删除开发项目',destructiveLabel:'确认删除'})
   expect(h.command).not.toHaveBeenCalled()
   expect(w.get('.np-collection').text()).toContain('合成测试项目')
   w.unmount()
 })
 it('preserves applied filters and goes back one page after removing its only project',async()=>{
   h.list.mockResolvedValue({...page,total:21})
   h.command.mockResolvedValueOnce({deleted:true})
   const w=view();await flushPromises()
   await w.get('select[aria-label="项目状态"]').setValue('ACTIVE')
   await flushPromises()
   w.getComponent({name:'ListPagination'}).vm.$emit('update:page',2)
   await flushPromises()
   expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({page:1,state:'ACTIVE'}))
   h.list.mockResolvedValueOnce({items:[],total:0})
   await w.get('.project-remove').trigger('click');await flushPromises()
   expect(h.command).toHaveBeenCalledWith('remove-a',{action:'DELETE',revision:7,requestId:expect.any(String),data:{}})
   expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({page:0,state:'ACTIVE'}))
   expect(w.find('.np-collection').exists()).toBe(false)
   w.unmount()
 })
 it('retries only the original removal on a lost response and refreshes on version conflicts',async()=>{
   h.list.mockResolvedValue(page)
   h.command.mockRejectedValueOnce(new Error('请求中断')).mockRejectedValueOnce(new ApiError(409,'CONFLICT','项目已变更'))
   const w=view();await flushPromises()
   await w.get('.project-remove').trigger('click');await flushPromises()
   expect(w.get('.project-remove').attributes('disabled')).toBeDefined()
   await w.get('.project-remove-alert button').trigger('click');await flushPromises()
   expect(h.command.mock.calls[0]).toEqual(h.command.mock.calls[1])
   expect(h.confirm).toHaveBeenCalledTimes(1)
   expect(h.list).toHaveBeenCalledTimes(2)
   expect(w.get('.project-remove-alert').text()).toContain('项目已变更')
   expect(w.get('.project-remove').attributes('disabled')).toBeUndefined()
   w.unmount()
 })
})
