import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Bundle, Entry } from '@/api/visualDevelopment'
import SamplingDesk from './SamplingDesk.vue'
import SamplingTask from './SamplingTask.vue'
import FactorySamplingBoard from './FactorySamplingBoard.vue'
import type {HomePendingProduct} from '@/api/dashboard'
import ProjectOverview from './ProjectOverview.vue'
import WorkOrderReply from './WorkOrderReply.vue'
import {createDeskState,deskStateKey} from './workOrderDrafts'

const mocks = vi.hoisted(() => ({ command: vi.fn(), get: vi.fn(), upload: vi.fn() }))
vi.mock('@/api/visualDevelopment', () => ({
  visualDevelopment: {command: mocks.command, get: mocks.get}, uploadDevelopmentFile: mocks.upload, devBlob: vi.fn(), devDownload: vi.fn(),
}))
vi.mock('@/state/session', () => ({session:{canAccess:()=>true}}))
const shared = {
  stubs: {
    DevelopmentImage: true,
    SamplingDrawing: true,
    AccessDialog: {template:'<aside><slot /><slot name="footer" /></aside>'},
  },
}
function data(): Bundle {
  const styles = [{id:'a',name:'合成黑款'},{id:'b',name:'合成灰款'}]
  return {
    project:{id:'project',ownerId:'owner',title:'合成项目',state:'ACTIVE',stage:'SAMPLE',revision:4,document:{styles,requirements:[],specifications:[]},updatedAt:''},
    files:[],owner:'合成开发员',readiness:[],
    records:[{id:'design',kind:'DESIGN',state:'CONFIRMED',sequence:1,createdAt:'',document:{styles}}],
  }
}
function sample(state='SENT'): Entry {
  return {id:'round',kind:'SAMPLE',state,sequence:1,createdAt:'',document:{designId:'design',styleId:'a',styleName:'合成黑款',factoryOrder:true,round:1,previewIds:['file']}}
}
describe('factory sampling controls', () => {
  beforeEach(() => { vi.clearAllMocks() })
  it('issues selected styles as a group and protects an in-progress style',async () => {
    const bundle=data()
    bundle.records.push(sample())
    mocks.command.mockResolvedValue(bundle)
    const wrapper=mount(SamplingDesk,{props:{bundle,styleId:'b',writable:true,reviewer:false},global:shared})
    await wrapper.findAll('button').find(b => b.text().includes('＋ 选款打样'))!.trigger('click')
    const boxes=wrapper.findAll('input[type="checkbox"]')
    expect(boxes[0]?.attributes('disabled')).toBeDefined()
    await wrapper.get('textarea').setValue('加固包边')
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({
      action:'ISSUE_SAMPLES',revision:4,data:{designId:'design',styleIds:['b'],workNote:'加固包边',replaceEarlier:false},
    }))
    expect(wrapper.emitted('changed')).toHaveLength(1)
    wrapper.unmount()
  })
  it('exposes the original submitted order to a reviewer only',async () => {
    const bundle=data(),order=sample('RECEIVED')
    bundle.records.push(order)
    const wrapper=mount(SamplingDesk,{props:{bundle,styleId:'a',writable:true,reviewer:false},global:shared})
    expect(wrapper.find('.ndx-review-form').exists()).toBe(false)
    await wrapper.setProps({reviewer:true})
    expect(wrapper.text()).toContain('样品验收')
    expect(wrapper.get('.ndx-review-form button.nsolid').attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })
  it('blocks production until the answer is received, read, and confirmed',async () => {
    const bundle=data(),entry=sample()
    const question: Entry={id:'question',kind:'ANNOTATION',state:'OPEN',sequence:1,createdAt:'',document:{sampleId:entry.id,fileId:'file',description:'缝几道线？'}}
    bundle.records.push(entry,question)
    const wrapper=mount(SamplingTask,{props:{bundle,entry,writable:true,factory:true},global:shared})
    expect(wrapper.text()).toContain('等待答复')
    expect(wrapper.text()).not.toContain('开始打样')
    const answer={...question,state:'RESOLVED',document:{...question.document,reply:'改双线'}}
    const answered={...bundle,records:[bundle.records[0]!,entry,answer]}
    await wrapper.setProps({bundle:answered})
    expect(wrapper.text()).toContain('改双线')
    expect(wrapper.text()).not.toContain('开始打样')
    mocks.command.mockResolvedValue(answered)
    await wrapper.get('.sampling-actions .sampling-action').trigger('click')
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({
      action:'ACK_SAMPLE_REPLY',data:expect.objectContaining({id:'question',sampleId:'round'}),
    }))
    await flushPromises()
    await wrapper.setProps({writable:false})
    expect(wrapper.text()).not.toContain('确认答复，继续打样')
    wrapper.unmount()
  })
  it('retains the chosen style and comments if the server detects a stale design',async () => {
    const bundle=data()
    mocks.command.mockRejectedValue(new Error('设计版本已变化'))
    const wrapper=mount(SamplingDesk,{props:{bundle,styleId:'a',writable:true,reviewer:false},global:shared})
    await wrapper.findAll('button').find(b => b.text().includes('＋ 选款打样'))!.trigger('click')
    await wrapper.get('textarea').setValue('请加厚')
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toContain('设计版本已变化')
    expect(wrapper.get('textarea').element.value).toBe('请加厚')
    expect(wrapper.emitted('changed')).toBeUndefined()
    wrapper.unmount()
  })
  it('sends the actual uploaded photo ID using the project revision after upload',async () => {
    const bundle=data(),entry=sample()
    entry.document.startedAt='time'
    bundle.records.push(entry)
    mocks.upload.mockResolvedValue('photo-id')
    mocks.get.mockResolvedValue({...bundle,project:{...bundle.project,revision:5}})
    mocks.command.mockResolvedValue(bundle)
    const objectUrl=URL.createObjectURL, revoke=URL.revokeObjectURL
    URL.createObjectURL=vi.fn(()=> 'blob:synthetic')
    URL.revokeObjectURL=vi.fn()
    const wrapper=mount(SamplingTask,{props:{bundle,entry,writable:true,factory:true},global:shared})
    try {
      await wrapper.get('.sampling-actions .sampling-action').trigger('click')
      const input=wrapper.get('input[type="file"]')
      Object.defineProperty(input.element,'files',{value:[new File(['test'],'photo.png',{type:'image/png'})]})
      await input.trigger('change')
      await wrapper.get('button.primary-action').trigger('click')
      await flushPromises()
      expect(mocks.upload).toHaveBeenCalledWith('project',expect.any(File),'SAMPLE','a',expect.any(Function))
      expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({
        action:'RETURN_SAMPLE',revision:5,data:{sampleId:'round',photoIds:['photo-id']},
      }))
      expect(wrapper.emitted('changed')).toHaveLength(1)
    } finally {
      wrapper.unmount()
      URL.createObjectURL=objectUrl
      URL.revokeObjectURL=revoke
    }
  })

  it('checks the version issued to this style and never substitutes photos from other orders', async () => {
    const bundle = data(), entry = sample('RECEIVED')
    const prior = bundle.records[0]!
    prior.state = 'HISTORICAL'
    prior.document.requirements = [{id:'old-check',name:'核对旧版边线'}]
    const current = {...prior, id:'latest', sequence:2, state:'CONFIRMED', document:{...prior.document,requirements:[{id:'new-check',name:'核对新版底布'}]}}
    entry.document.results = [{styleId:'a',photoIds:['returned'],conclusion:'',evidence:'',reason:'',final:false}]
    bundle.records.push(current, entry)
    mocks.command.mockResolvedValue(bundle)
    const wrapper = mount(SamplingDesk, {props:{bundle,styleId:'a',writable:true,reviewer:true},global:shared})
    expect(wrapper.text()).toContain('核对旧版边线')
    expect(wrapper.text()).not.toContain('核对新版底布')
    expect(wrapper.get('.ndx-review-form button.nsolid').attributes('disabled')).toBeDefined()
    for (const input of wrapper.findAll('.ndx-review-form input[type=checkbox]')) await input.setValue(true)
    await wrapper.get('.ndx-review-form button.nsolid').trigger('click')
    expect(mocks.command).not.toHaveBeenCalled()
    expect(wrapper.get('button.primary-action').text()).toBe('确认通过')
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({action:'REVIEW_SAMPLE', data:{
      id:'round',reissue:false,results:[expect.objectContaining({styleId:'a',photoIds:['returned'],conclusion:'PASS',final:true,
        checks:[expect.objectContaining({requirementId:'old-check',result:'PASS'})]})],
    }}))
    expect(wrapper.emitted('navigate')).toBeUndefined()
    expect(wrapper.emitted('changed')).toHaveLength(1)
    const accepted = {...entry,state:'REVIEWED',document:{...entry.document,results:[{...entry.document.results[0]!,final:true,conclusion:'PASS'}]}}
    await wrapper.setProps({bundle:{...bundle,records:[prior,current,accepted]}})
    await wrapper.get('.nreview .nsolid').trigger('click')
    expect(wrapper.emitted('navigate')?.[0]).toEqual(['handover','a'])
    wrapper.unmount()
  })
  it('compares only the selected round and keeps a separate draft for each style',async () => {
    const bundle=data(),entry=sample('RECEIVED')
    bundle.records[0]!.document.requirements=[{id:'check',name:'厚度'}]
    entry.document.previewIds=['main','seam']
    entry.document.results=[{styleId:'a',photoIds:['front','detail'],conclusion:'',evidence:'',reason:'',final:false}]
    const old={...entry,id:'first',sequence:0,state:'REVIEWED',document:{...entry.document,previewIds:['old']}}
    bundle.records.push(entry,old)
    const wrapper=mount(SamplingDesk,{props:{bundle,styleId:'a',writable:true,reviewer:true},global:shared})
    const files=()=>wrapper.findAll('.bluegrid sampling-drawing-stub').map(el=>el.attributes('file'))
    expect(files()).toEqual(['main','front'])
    await wrapper.get('.nlabtools button:last-child').trigger('click')
    expect(files()).toEqual(['seam','detail'])
    await wrapper.get('.nselect button:first-child').trigger('click')
    expect(files()).toEqual(['main'])
    await wrapper.get('.nthumbstrip button:last-child').trigger('click')
    expect(files()).toEqual(['detail'])
    await wrapper.get('textarea').setValue('请核对边角')
    await wrapper.get('.nfilm button:last-child').trigger('click')
    expect(wrapper.find('textarea').exists()).toBe(false)
    await wrapper.get('.nfilm button:first-child').trigger('click')
    expect(wrapper.get('textarea').element.value).toBe('请核对边角')
    await wrapper.findAll('button').find(b=>b.text()==='历次打样')!.trigger('click')
    await wrapper.get('.sampling-option:last-child').trigger('click')
    expect(files()[0]).toBe('old')
    expect(wrapper.find('.ndx-review-form').exists()).toBe(false)
    expect(mocks.command).not.toHaveBeenCalled()
    wrapper.unmount()
  })
  it('requires a reason before reopening the same style and drawing', async () => {
    const bundle = data(), entry = sample('RECEIVED')
    bundle.records[0]!.document.requirements = [{id:'check',name:'核对厚度'}]
    entry.document.results = [{styleId:'a',photoIds:['returned'],conclusion:'',evidence:'',reason:'',final:false}]
    bundle.records.push(entry)
    mocks.command.mockResolvedValue(bundle)
    const wrapper = mount(SamplingDesk,{props:{bundle,styleId:'a',writable:true,reviewer:true},global:shared})
    const reject = wrapper.findAll('button').find(b => b.text()==='退回重打')!
    await reject.trigger('click')
    expect(mocks.command).not.toHaveBeenCalled()
    await wrapper.get('textarea').setValue('右角再加固一道线')
    await reject.trigger('click')
    await flushPromises()
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({action:'REVIEW_SAMPLE',data:{
      id:'round',reissue:true,results:[expect.objectContaining({styleId:'a',reason:'右角再加固一道线',conclusion:'FIX',final:false})],
    }}))
    expect(wrapper.emitted('navigate')).toBeUndefined()
    wrapper.unmount()
  })
})


describe('style workbench',()=>{
  const ticket:Entry={id:'ticket',kind:'ANNOTATION',sequence:1,createdAt:'2026-12-23T05:20:00Z',state:'OPEN',document:{sampleId:'round',styleId:'a',fileId:'file',x:0.2,y:0.6,description:'可以改成双线吗？'}}
  beforeEach(()=>vi.clearAllMocks())
  it('pins the issued drawing, isolates drafts by ticket and transfers only the selected style to review',async()=>{
    const bundle=data()
    bundle.records.push(sample(),ticket,{...sample('RECEIVED'),id:'grey',document:{designId:'design',styleId:'b',factoryOrder:true,results:[{styleId:'b',photoIds:['proof'],final:false,evidence:'',reason:'',conclusion:''}]}})
    bundle.files=['file','proof'].map((id,i)=>({id,name:id+'.png',category:i?'SAMPLE':'DESIGN',styleId:i?'b':'a',mediaType:'image/png',sha256:'',sortOrder:0,sizeBytes:64}))
    const state=createDeskState()
    const global={...shared,provide:{[deskStateKey as symbol]:state},stubs:{...shared.stubs,RouterLink:true}}
    const w=mount(ProjectOverview,{props:{bundle,styleId:'a',rows:[],jobs:[],writable:true,writer:true,reviewer:true},global})
    expect(w.findAll('.nrail .nstyle')).toHaveLength(2)
    expect(w.getComponent({name:'SamplingDrawing'}).props()).toMatchObject({file:'file',point:{x:0.2,y:0.6}})
    await w.get('textarea').setValue('双线加固')
    await w.setProps({styleId:'b'})
    expect(w.find('textarea').exists()).toBe(false)
    expect(w.getComponent({name:'SamplingDrawing'}).props('file')).toBe('proof')
    await w.get('.nanswer .nsolid').trigger('click')
    expect(w.emitted('go')?.at(-1)).toEqual(['review','b'])
    await w.setProps({styleId:'a'})
    expect(w.get('textarea').element.value).toBe('双线加固')
    await w.get('input[type=checkbox]').setValue(true)
    mocks.command.mockRejectedValueOnce(new Error('请核对版本')).mockResolvedValueOnce(bundle)
    await w.get('.nanswer .nsolid').trigger('click');await flushPromises()
    expect(w.get('[role=alert]').text()).toContain('请核对版本')
    expect(w.get('textarea').element.value).toBe('双线加固')
    await w.get('.nanswer .nsolid').trigger('click');await flushPromises()
    expect(mocks.command.mock.calls[0]).toEqual(mocks.command.mock.calls[1])
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({action:'RESOLVE_ANNOTATION',revision:4,data:{sampleId:'round',id:'ticket',reply:'双线加固',reviseInstruction:true,photoIds:[]}}))
    expect(w.emitted('changed')).toHaveLength(1)
    w.unmount()
  })
  it('requires an active open order, and prevents an upload from resolving a changed order',async()=>{
    const bundle=data()
    bundle.records.push(sample(),ticket)
    const w=mount(WorkOrderReply,{props:{bundle,question:ticket,writable:false,reviewer:false},global:shared})
    expect(w.find('textarea').exists()).toBe(false)
    await w.setProps({writable:true})
    expect(w.find('input[type=checkbox]').exists()).toBe(false)
    await w.get('textarea').setValue('同意')
    const input=w.get('input[type=file]')
    Object.defineProperty(input.element,'files',{value:[new File(['proof'],'photo.png',{type:'image/png'})]})
    await input.trigger('change')
    mocks.upload.mockResolvedValueOnce('id')
    mocks.get.mockResolvedValueOnce({...bundle,records:bundle.records.filter(r=>r.id!==ticket.id)})
    await w.get('.nsolid').trigger('click');await flushPromises()
    expect(w.get('[role=alert]').text()).toContain('已更新')
    expect(mocks.command).not.toHaveBeenCalled()
    w.unmount()
  })
})

it('keeps the last photo receipt accessible when the final factory task leaves the queue',async()=>{
  const bundle=data(),order=sample()
  bundle.records.push(order)
  mocks.get.mockResolvedValueOnce(bundle)
  const item={id:order.id,developmentId:'project',productName:'合成项目 · 黑款'} as HomePendingProduct
  const w=mount(FactorySamplingBoard,{props:{items:[item]},global:shared})
  await flushPromises()
  const updated=structuredClone(bundle)
  const row=updated.records[1]!
  row.state='RECEIVED'
  row.document.results=[{styleId:'a',photoIds:['proof-a'],final:false,evidence:'',reason:'',conclusion:''}]
  w.getComponent(SamplingTask).vm.$emit('changed',updated)
  await w.setProps({items:[]})
  expect(w.text()).toContain('暂无待打样任务')
  await w.get('.factory-result button').trigger('click')
  expect(w.text()).toContain('1 张')
  expect(w.text()).not.toContain('通过验收')
  w.unmount()
})
