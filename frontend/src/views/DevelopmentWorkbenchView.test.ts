import {mount,flushPromises} from '@vue/test-utils'
import {describe,it,expect,vi,beforeEach} from 'vitest'
import DevelopmentWorkbenchView from './DevelopmentWorkbenchView.vue'
const h=vi.hoisted(()=>({list:vi.fn(),write:true}))
vi.mock('vue-router',()=>({useRoute:()=>({params:{},query:{},fullPath:'/product-development',path:'/product-development'}),useRouter:()=>({push:vi.fn()}),onBeforeRouteLeave:vi.fn(),onBeforeRouteUpdate:vi.fn()}))
vi.mock('@/api/visualDevelopment',async original=>({...await original<typeof import('@/api/visualDevelopment')>(),visualDevelopment:{list:h.list,employees:vi.fn(async()=>[])}}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>h.write,user:{value:{id:'u1'}}}}))
function view(){return mount(DevelopmentWorkbenchView,{global:{stubs:{DevelopmentImage:true,ListPagination:true,SuccessToast:true,RouterLink:{props:['to'],template:'<a :href="to"><slot/></a>'}}}})}
beforeEach(()=>{vi.clearAllMocks();h.write=true;h.list.mockResolvedValue({items:[],total:0})})
describe('visual development list',()=>{
 it('shows image cards and independently links project IDs',async()=>{h.list.mockResolvedValue({items:[{project:{id:'new-id',title:'Synthetic',state:'DRAFT',stage:'DESIGN',document:{},updatedAt:'2026-11-29'},owner:'Developer',fileCount:2,nextAction:'完善资料并开始开发'}],total:1});const w=view();await flushPromises();expect(w.find('.dev-project-card').text()).toContain('Synthetic');expect(w.get('.dev-title').attributes('href')).toBe('/product-development/new-id');expect(w.text()).toContain('2 份资料');w.unmount()})
 it('searches after submit and resets pagination with state changes',async()=>{const w=view();await flushPromises();await w.get('input').setValue('foldable');expect(h.list).toHaveBeenCalledTimes(1);await w.get('form').trigger('submit');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({q:'foldable',page:0}));await w.findAll('nav button').find(b=>b.text()==='待确认')!.trigger('click');await flushPromises();expect(h.list).toHaveBeenLastCalledWith(expect.objectContaining({state:'PENDING',page:0}));w.unmount()})
 it('preserves filters while changing cards to list',async()=>{const w=view();await flushPromises();await w.findAll('button').find(b=>b.text()==='列表')!.trigger('click');expect(w.find('.dev-projects-list').exists()).toBe(true);expect(h.list).toHaveBeenCalledTimes(1);w.unmount()})
 it('displays recoverable request error and hides create for readers',async()=>{h.write=false;h.list.mockRejectedValue(new Error('网络暂时不可用'));const w=view();await flushPromises();expect(w.text()).toContain('网络暂时不可用');expect(w.text()).not.toContain('新建开发项目');expect(w.text()).toContain('重新加载');w.unmount()})
})
