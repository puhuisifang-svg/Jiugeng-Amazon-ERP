import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Bundle, Entry } from '@/api/visualDevelopment'
import DesignWorkspace from './DesignWorkspace.vue'

const mocks = vi.hoisted(() => ({command:vi.fn()}))
vi.mock('@/api/visualDevelopment', () => ({
  visualDevelopment: {command:mocks.command}, uploadDevelopmentFile: vi.fn(), devBlob: vi.fn(), devDownload: vi.fn(),
}))
vi.mock('@/state/session', () => ({session:{canAccess:()=>true}}))
const global = {
  stubs: {
    CodexTasks:true, DevelopmentImage:true, SamplingDrawing:true,
    AccessDialog:{template:'<aside><slot /><slot name="footer" /></aside>'},
  },
}
function fixture(state = 'DRAFT', revision = 1): Bundle {
  const styles = [{id:'a',name:'合成黑款'},{id:'b',name:'合成灰款'}]
  const design: Entry = {
    id:'d',kind:'DESIGN',sequence:1,state,createdAt:'',
    document:{styles,previewIds:['common','b-only'],dimensionIds:['common'],sourceIds:['source'],
      requirements:[{id:'r',name:'材料与工艺',value:'双线包边'}]},
  }
  return {
    project:{id:'project',ownerId:'owner',title:'合成项目',state:'ACTIVE',stage:'DESIGN',revision,
      document:{analysis:{confirmed:'yes'},styles,requirements:[],specifications:[]},updatedAt:''},
    files:[{id:'b-only',category:'DESIGN',styleId:'b',mediaType:'image/png',name:'灰款专用.png',sizeBytes:1,sha256:'',sortOrder:1}],
    records:[design],owner:'合成开发员',readiness:[],
  }
}
describe('design and selective factory release', () => {
  beforeEach(() => { mocks.command.mockReset() })
  it('saves the draft then confirms it and waits for explicit selection before issuing any task',async () => {
    mocks.command.mockResolvedValueOnce(fixture('DRAFT',2)).mockResolvedValueOnce(fixture('PENDING',3))
      .mockResolvedValueOnce(fixture('CONFIRMED',4)).mockResolvedValueOnce(fixture('CONFIRMED',5))
    const wrapper=mount(DesignWorkspace,{props:{bundle:fixture(),styleId:'a',writable:true,reviewer:true},global})
    expect(wrapper.text()).not.toContain('灰款专用')
    await wrapper.get('textarea').setValue('双线包边，四角加固')
    await wrapper.get('.sampling-action').trigger('click')
    expect(mocks.command).not.toHaveBeenCalled()
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(mocks.command.mock.calls.map(call => [call[1].action,call[1].revision])).toEqual([
      ['SAVE_DESIGN',1],['SUBMIT_DESIGN',2],['CONFIRM_DESIGN',3],
    ])
    expect(mocks.command.mock.calls[0]?.[1].data).toMatchObject({dimensionIds:['common'],requirements:[{id:'r',value:'双线包边，四角加固'}]})
    expect(wrapper.text()).toContain('发给工厂的款式')
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(mocks.command).toHaveBeenLastCalledWith('project',expect.objectContaining({
      action:'ISSUE_SAMPLES',revision:4,data:expect.objectContaining({designId:'d',styleIds:['a']}),
    }))
    expect(wrapper.emitted('navigate')?.[0]).toEqual(['sampling','a'])
    wrapper.unmount()
  })
  it('submits without confirming when reviewer permission is absent',async () => {
    mocks.command.mockResolvedValueOnce(fixture('PENDING',2))
    const wrapper=mount(DesignWorkspace,{props:{bundle:fixture(),styleId:'a',writable:true,reviewer:false},global})
    await wrapper.get('.sampling-action').trigger('click')
    expect(mocks.command).not.toHaveBeenCalled()
    await wrapper.get('button.primary-action').trigger('click')
    await flushPromises()
    expect(mocks.command).toHaveBeenCalledTimes(1)
    expect(mocks.command).toHaveBeenCalledWith('project',expect.objectContaining({action:'SUBMIT_DESIGN'}))
    expect(wrapper.text()).toContain('等待审核人员确认')
    expect(wrapper.text()).not.toContain('发给工厂的款式')
    wrapper.unmount()
  })
  it('retains the edit after a revision conflict and keeps approval locked without risk confirmation',async () => {
    const bundle=fixture()
    bundle.project.document.analysis={confirmed:'no'}
    mocks.command.mockRejectedValueOnce(new Error('资料已被更新'))
    const wrapper=mount(DesignWorkspace,{props:{bundle,styleId:'a',writable:true,reviewer:true},global})
    expect(wrapper.text()).not.toContain('确认图纸并选款')
    await wrapper.get('textarea').setValue('线距 3 mm')
    await wrapper.findAll('button').find(b=>b.text()==='保存草稿')!.trigger('click')
    await flushPromises()
    expect(wrapper.get('[role=alert]').text()).toContain('资料已被更新')
    expect(wrapper.get('textarea').element.value).toBe('线距 3 mm')
    expect(wrapper.emitted('changed')).toBeUndefined()
    wrapper.unmount()
  })
  it('switches the filmstrip to the correct drawings without discarding factory instructions',async () => {
    const wrapper=mount(DesignWorkspace,{props:{bundle:fixture(),styleId:'a',writable:true,reviewer:true},global})
    expect(wrapper.findAll('.nfilm .nstyle')).toHaveLength(2)
    expect(wrapper.findAll('.sampling-strip button')).toHaveLength(1)
    await wrapper.get('textarea').setValue('保留制作说明')
    await wrapper.findAll('.nfilm .nstyle')[1]!.trigger('click')
    expect(wrapper.get('.nfilm [aria-pressed=true]').text()).toContain('合成灰款')
    expect(wrapper.emitted('pick')?.[0]).toEqual(['b'])
    expect(wrapper.findAll('.sampling-strip button')).toHaveLength(2)
    expect(wrapper.get('textarea').element.value).toBe('保留制作说明')
    await wrapper.get('.nentry').trigger('click')
    expect(wrapper.emitted('back')).toHaveLength(1)
    expect(wrapper.emitted('dirty')?.[0]).toEqual([true])
    expect(mocks.command).not.toHaveBeenCalled()
    wrapper.unmount()
  })
  it('can return from the version check without issuing or discarding edits',async () => {
    const wrapper=mount(DesignWorkspace,{props:{bundle:fixture(),styleId:'a',writable:true,reviewer:true},global})
    await wrapper.get('textarea').setValue('加强包边')
    await wrapper.get('.sampling-action').trigger('click')
    expect(wrapper.get('.design-check').text()).toContain('加强包边')
    expect(wrapper.get('.design-check').text()).not.toContain('灰款专用')
    await wrapper.get('button.secondary-action').trigger('click')
    expect(wrapper.find('.design-check').exists()).toBe(false)
    expect(wrapper.get('textarea').element.value).toBe('加强包边')
    expect(mocks.command).not.toHaveBeenCalled()
    wrapper.unmount()
  })
})
