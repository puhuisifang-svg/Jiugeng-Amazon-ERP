import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { CandidateItem } from '@/api/candidates'
import { candidateAnalysis, analysisLabels } from './candidateAnalysis'
import CandidateAssistant from './CandidateAssistant.vue'

const h=vi.hoisted(()=>({request:vi.fn()}))
vi.mock('@/api/client',()=>({apiRequest:h.request}))
vi.mock('./CandidatePicture.vue',()=>({default:{template:'<span />'}}))

const row:CandidateItem={id:'fixture',title:'Test item',document:{name:'Test item',reason:'original',market:'US'},
  version:4,legacy_state:'NEW',state:'NEW',source:'MANUAL',owner:'tester',observation:{price:0,currency:'USD'}}
const model=candidateAnalysis(row,row.document)
const props={item:row,document:row.document,revision:4,readonly:false,fileIds:['photo-1']}
const result={id:'job',revision:4,stale:false,state:'RETURNED',
  source:{values:model.values,labels:analysisLabels,title:row.title,files:[],prompt:'test'},
  answer:{conclusion:'proposal',reason:'keep unchecked'}}
function api(active:unknown={},paired=false){
  h.request.mockImplementation(async(path:string,init?:RequestInit)=>{
    if(path.includes('/current?'))return active
    const data=init?.body?JSON.parse(String(init.body)):{}
    if(path.endsWith('/pair'))return paired||data.challenge?{fingerprint:'example'}:{}
    if(path.endsWith('/submit'))return {...result,source:{...data,files:[]},state:'QUEUED',answer:null}
    if(path.endsWith('/resolve'))return data.selected
    throw new Error('Unexpected route')
  })
}
async function display(){
  const wrapper=mount(CandidateAssistant,{props,global:{stubs:{
    AccessDialog:{template:'<section><slot/><footer><slot name="footer"/></footer></section>'},
  }}})
  await flushPromises()
  wrapper.vm.openCodex()
  await flushPromises()
  return wrapper
}
beforeEach(()=>vi.clearAllMocks())
describe('guided candidate analysis',()=>{
  it('shows the pairing command and validates public challenges before authorization',async()=>{
    api()
    const w=await display()
    expect(w.get('.assist-command').text()).toContain('jg_pair')
    await w.get('#candidate-pair').setValue('not a pairing code')
    expect(w.get('footer .primary-button').attributes()).toHaveProperty('disabled')
    expect(h.request.mock.calls.some(([,init])=>init?.method==='POST')).toBe(false)
    await w.get('#candidate-pair').setValue('JG-'+'a'.repeat(64))
    await w.get('footer .primary-button').trigger('click')
    await flushPromises()
    expect(w.get('.assist-goals').text()).toContain('怎么改款')
    expect(w.find('#candidate-pair').exists()).toBe(false)
    w.unmount()
  })
  it('sends only selected previews and offers a claim instruction without automatically claiming',async()=>{
    api({},true)
    const w=await display()
    expect(w.get<HTMLInputElement>('.assist-photos input').element.checked).toBe(false)
    await w.findAll('.assist-goals button')[1]!.trigger('click')
    await w.get('footer .primary-button').trigger('click')
    await flushPromises()
    const request=h.request.mock.calls.find(([url])=>url.endsWith('/submit'))!
    expect(JSON.parse(request[1].body)).toMatchObject({fileIds:[],revision:4,projectId:'candidate:fixture',labels:analysisLabels,values:model.values,prompt:expect.stringContaining('打样')})
    expect(w.get('.assist-command').text()).toContain('jg_claim')
    expect(h.request.mock.calls.filter(([,init])=>init?.method==='POST')).toHaveLength(1)
    w.unmount()
  })
  it('reviews only explicitly selected suggestions and blocks text longer than the target field',async()=>{
    api(result)
    const w=await display()
    const submit=w.get('footer .primary-button')
    expect(submit.attributes()).toHaveProperty('disabled')
    await w.get('input[value=conclusion]').setValue(true)
    await w.get('.assist-answer textarea').setValue('x'.repeat(2001))
    expect(submit.attributes()).toHaveProperty('disabled')
    await w.get('.assist-answer textarea').setValue('edited')
    await submit.trigger('click')
    await flushPromises()
    expect(w.emitted('apply')).toEqual([[{conclusion:'edited'},{id:result.id,answer:result.answer}]])
    w.unmount()
  })
  it('accepts matching legacy quick-pick tasks, never stale or changed snapshots',async()=>{
    const legacy=model.legacyInputs[0]!
    api({...result,source:{...result.source,...legacy},answer:{conclusion:'proposal'}})
    const w=await display()
    await w.get('input[value=conclusion]').setValue(true)
    await w.get('footer .primary-button').trigger('click')
    await flushPromises()
    const req=h.request.mock.calls.find(([url])=>url.endsWith('/resolve'))!
    expect(JSON.parse(req[1].body).current).toEqual(legacy.values)
    w.unmount()
    for(const task of [{...result,revision:3},{...result,stale:true},{...result,source:{...result.source,values:{...model.values,reason:'replacement'}}}]){
      api(task)
      const panel=await display()
      expect(panel.get('[role=alert]').text()).toContain('商品资料已更新')
      expect(panel.find('.assist-answer').exists()).toBe(false)
      panel.unmount()
    }
  })
})
