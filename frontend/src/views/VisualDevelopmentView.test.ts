import {mount,flushPromises} from '@vue/test-utils'
import {beforeEach,describe,expect,it,vi} from 'vitest'
import {visualDevelopment,type Bundle} from '@/api/visualDevelopment'
import {confirmAction} from '@/state/uiConfirmation'
import DevelopmentWorkbenchView from './DevelopmentWorkbenchView.vue'
const context=vi.hoisted(()=>({route:{params:{id:'p1'},fullPath:'/product-development/p1',path:'/product-development/p1',query:{}},write:true,push:vi.fn()}))
vi.mock('vue-router',()=>({useRoute:()=>context.route,useRouter:()=>({push:context.push,replace:vi.fn()}),onBeforeRouteLeave:vi.fn(),onBeforeRouteUpdate:vi.fn()}))
vi.mock('@/api/client',async importOriginal=>({...await importOriginal<typeof import('@/api/client')>(),apiRequest:vi.fn().mockResolvedValue([])}))
vi.mock('@/api/developmentHandover',()=>({getProjectHandovers:vi.fn().mockResolvedValue([])}))
vi.mock('@/state/session',()=>({session:{user:{value:{id:'u1'}},canAccess:(permissions:string[])=>context.write||permissions.every(p=>p==='development.read')}}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:vi.fn().mockResolvedValue(true)}))
vi.mock('@/api/visualDevelopment',async importOriginal=>({...await importOriginal<typeof import('@/api/visualDevelopment')>(),visualDevelopment:{get:vi.fn(),list:vi.fn(),employees:vi.fn(),command:vi.fn(),metadata:vi.fn(),create:vi.fn(),export:vi.fn(),exportState:vi.fn()}}))
const data:Bundle={project:{id:'p1',title:'合成新品',ownerId:'u1',state:'ACTIVE',stage:'DESIGN',revision:1,updatedAt:'2026-11-29T10:00:00Z',document:{styles:[{id:'s1',name:'灰色'}],requirements:[],specifications:[],market:'US'}},owner:'开发员',records:[],files:[],readiness:['尚未确认设计方案']}
function setup(){
  return mount(DevelopmentWorkbenchView,{
    global:{
      stubs:{
        RouterLink:{template:'<a><slot/></a>'},
        DevelopmentImage:true,DevelopmentUpload:true,CodexTasks:true,StyleTransfer:true,
        DevelopmentEditor:{
          props:['action','busy','error','uncertain'],emits:['save','close','retry'],
          template:`<div class="editor" :data-action="action">
            <span>{{error}}</span>
            <button class="submit" :disabled="busy || uncertain" @click="$emit('save',{title:'合成新品更新',ownerId:'u1'})">save</button>
            <button v-if="uncertain" class="retry" @click="$emit('retry')">retry</button>
          </div>`,
        },
        AccessDialog:{props:['title'],template:'<section role="dialog" :aria-label="title"><slot/><slot name="footer"/></section>'},
        ListPagination:true,
        SuccessToast:{props:['message'],template:'<p role="status">{{message}}</p>'},
      },
      directives:{singleSelect:{}},
    },
  })
}
type Workbench = ReturnType<typeof setup>
async function click(w: Workbench, text:string) {
  const button=w.findAll('button').find(b=>b.text()===text)
  expect(button,'操作按钮 '+text).toBeDefined()
  await button!.trigger('click')
  await flushPromises()
}
async function history(w: Workbench) {
  await click(w,'项目记录')
  expect(w.get('[role=dialog]').attributes('aria-label')).toBe('项目记录')
}
async function files(w: Workbench) {
  await history(w)
  await click(w,'项目资料与文件 · 0')
  expect(w.get('[role=dialog]').attributes('aria-label')).toBe('项目资料与文件')
}
async function edit(w: Workbench) {
  await files(w)
  await click(w,'编辑资料')
  expect(w.get('.editor').attributes('data-action')).toBe('SAVE_PROJECT')
}
beforeEach(()=>{
  vi.clearAllMocks()
  context.write=true
  context.route.query={}
  vi.mocked(visualDevelopment.get).mockResolvedValue(structuredClone(data))
  vi.mocked(visualDevelopment.employees).mockResolvedValue([{id:'u1',name:'开发员'}])
})
describe('visual development',()=>{
  it('only offers direct access to the source candidate with selection permission',async()=>{
    const linked=structuredClone(data)
    linked.project.document.sourceCandidateId='candidate'
    vi.mocked(visualDevelopment.get).mockResolvedValue(linked)
    context.write=false
    const restricted=setup()
    await flushPromises()
    expect(restricted.find('.candidate-details').exists()).toBe(false)
    restricted.unmount()
    context.write=true
    const allowed=setup()
    await flushPromises()
    expect(allowed.get('.project-tools .candidate-details').text()).toBe('更多资料')
    allowed.unmount()
  })
  it('opens the overview and hides modifying actions from read-only users across tabs and dialogs',async()=>{
    context.write=false
    const w=setup()
    await flushPromises()
    expect(w.get('#np-desk-top h1').text()).toBe('合成新品')
    expect(w.get('[role=tab][aria-selected=true]').text()).toBe('项目总览')
    expect(w.find('.all-progress').exists()).toBe(false)
    expect(w.get('.assessment-action button').text()).toContain('查看选品分析')
    await w.get('#dev-tab-design').trigger('click')
    await flushPromises()
    expect(w.get('[role=tabpanel]').text()).toContain('共用图纸')
    expect(w.get('[role=tabpanel]').text()).not.toContain('保存草稿')
    expect(w.get('[role=tabpanel]').text()).not.toContain('更新设计图')
    expect(w.get('[role=tabpanel] textarea').attributes('disabled')).toBeDefined()
    await history(w)
    expect(w.get('[role=dialog]').text()).not.toContain('删除项目')
    await click(w,'项目资料与文件 · 0')
    expect(w.get('[role=dialog]').text()).not.toContain('编辑资料')
    expect(visualDevelopment.command).not.toHaveBeenCalled()
    w.unmount()
  })
  it('locks a double submit synchronously and shows success after saving project information',async()=>{
    let finish!:(value:Bundle)=>void
    vi.mocked(visualDevelopment.command).mockReturnValue(new Promise(resolve=>finish=resolve))
    const w=setup()
    await flushPromises()
    await edit(w)
    const submit=w.get('.submit')
    await Promise.all([submit.trigger('click'),submit.trigger('click')])
    expect(visualDevelopment.command).toHaveBeenCalledTimes(1)
    expect(visualDevelopment.command).toHaveBeenCalledWith('p1',expect.objectContaining({
      action:'SAVE_PROJECT',revision:1,data:{title:'合成新品更新',ownerId:'u1'},
    }))
    expect(w.get('.submit').attributes('disabled')).toBeDefined()
    const updated=structuredClone(data)
    updated.project.title='合成新品更新'
    updated.project.revision++
    finish(updated)
    await flushPromises()
    expect(w.find('.editor').exists()).toBe(false)
    expect(w.get('#np-desk-top h1').text()).toBe(updated.project.title)
    expect(w.get('[role=status]').text()).toContain('已保存')
    w.unmount()
  })
  it('retains the exact original command for uncertain network outcomes',async()=>{
    vi.mocked(visualDevelopment.command).mockRejectedValueOnce(new TypeError('网络中断')).mockResolvedValue(structuredClone(data))
    const w=setup()
    await flushPromises()
    await edit(w)
    await w.get('.submit').trigger('click')
    await flushPromises()
    expect(w.get('.editor').text()).toContain('网络中断')
    expect(w.get('.submit').attributes('disabled')).toBeDefined()
    await w.get('.retry').trigger('click')
    await flushPromises()
    expect(visualDevelopment.command).toHaveBeenCalledTimes(2)
    const calls=vi.mocked(visualDevelopment.command).mock.calls
    expect(calls[0]?.[1]).toMatchObject({requestId:expect.any(String),revision:1,action:'SAVE_PROJECT'})
    expect(calls[0]).toEqual(calls[1])
    expect(w.find('.editor').exists()).toBe(false)
    w.unmount()
  })
  it('navigates six workflow tabs by keyboard and keeps records and project files in dialogs',async()=>{
    const w=setup()
    await flushPromises()
    expect(w.findAll('[role=tab]')).toHaveLength(6)
    const activate=async(key:string,tab:string)=>{
      await w.get('[role=tab][aria-selected=true]').trigger('keydown',{key})
      await flushPromises()
      const active=w.get('[role=tab][aria-selected=true]')
      expect(active.attributes('id')).toBe('dev-tab-'+tab)
      expect(active.attributes('tabindex')).toBe('0')
      expect(w.get('[role=tabpanel]').attributes('id')).toBe(active.attributes('aria-controls'))
      expect(w.get('[role=tabpanel]').attributes('aria-labelledby')).toBe(active.attributes('id'))
    }
    expect(w.get('[role=tab][aria-selected=true]').text()).toBe('项目总览')
    await activate('ArrowRight','analysis')
    await activate('ArrowRight','design')
    await activate('ArrowRight','sampling')
    await activate('End','handover')
    await activate('Home','overview')
    expect(w.find('.all-progress').exists()).toBe(false)
    expect(w.get('.assessment-action button').text()).toContain('去选品分析')
    await history(w)
    expect(w.get('[role=dialog]').text()).toContain('暂无变更记录')
    await click(w,'项目资料与文件 · 0')
    expect(w.get('[role=dialog]').text()).toContain('编辑资料')
    expect(w.get('[role=tabpanel]').attributes('aria-labelledby')).toBe('dev-tab-overview')
    expect(visualDevelopment.command).not.toHaveBeenCalled()
    w.unmount()
  })
  it.each(['DRAFT','ACTIVE','PAUSED','TERMINATED','COMPLETED'])('offers confirmed deletion for %s projects',async(state)=>{
    vi.mocked(visualDevelopment.get).mockResolvedValue({...structuredClone(data),project:{...structuredClone(data.project),state}})
    vi.mocked(visualDevelopment.command).mockResolvedValue({deleted:true} as never)
    const w=setup()
    await flushPromises()
    await history(w)
    await click(w,'删除项目')
    expect(confirmAction).toHaveBeenCalledWith(expect.stringContaining('无法在页面恢复'),{title:'删除开发项目',destructiveLabel:'确认删除'})
    expect(visualDevelopment.command).toHaveBeenCalledWith('p1',expect.objectContaining({action:'DELETE',revision:1}))
    expect(context.push).toHaveBeenCalledWith('/product-development')
    expect(w.get('[role=status]').text()).toContain('项目已删除')
    w.unmount()
  })
  it('does not delete when the confirmation is cancelled',async()=>{
    vi.mocked(confirmAction).mockResolvedValueOnce(false)
    const w=setup()
    await flushPromises()
    await history(w)
    await click(w,'删除项目')
    expect(confirmAction).toHaveBeenCalledOnce()
    expect(visualDevelopment.command).not.toHaveBeenCalled()
    w.unmount()
  })
  it('retries an uncertain deletion with its original payload',async()=>{
    vi.mocked(visualDevelopment.command).mockRejectedValueOnce(new TypeError('网络中断')).mockResolvedValue({deleted:true} as never)
    const w=setup()
    await flushPromises()
    await history(w)
    await click(w,'删除项目')
    expect(context.push).not.toHaveBeenCalled()
    await click(w,'核对原请求结果')
    expect(visualDevelopment.command).toHaveBeenCalledTimes(2)
    expect(vi.mocked(visualDevelopment.command).mock.calls[1]).toEqual(vi.mocked(visualDevelopment.command).mock.calls[0])
    expect(context.push).toHaveBeenCalledWith('/product-development')
    w.unmount()
  })
})
