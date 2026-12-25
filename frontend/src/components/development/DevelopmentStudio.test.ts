import {flushPromises,mount} from '@vue/test-utils'
import {describe,expect,it,vi} from 'vitest'
import type {Bundle} from '@/api/visualDevelopment'
import {oalurApi} from '@/api/oalur'
import {market} from '@/api/market'
import DevelopmentStudio from './DevelopmentStudio.vue'
import ListingEditor from './ListingEditor.vue'
import StyleTransfer from './StyleTransfer.vue'

const h=vi.hoisted(()=>({load:vi.fn().mockResolvedValue([]),create:vi.fn(),products:vi.fn().mockResolvedValue({items:[]})}))
vi.mock('@/api/developmentHandover',()=>({getProjectHandovers:h.load,createHandover:h.create}))
vi.mock('@/state/session',()=>({session:{canAccess:()=>true}}))
vi.mock('@/api/domain',()=>({domainApi:{products:h.products}}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:vi.fn().mockResolvedValue(true)}))
const global={stubs:{AccessDialog:{template:'<aside><slot/><slot name="footer"/></aside>'},DevelopmentSource:true,DevelopmentImage:true,CodexTasks:true,RouterLink:true,LibraryThumb:true}}
const styles=[{id:'black',name:'黑色'},{id:'grey',name:'灰色'}]
const bundle:Bundle={
 project:{id:'demo',ownerId:'user',revision:5,state:'ACTIVE',stage:'SAMPLE',updatedAt:'',title:'合成测试项目',document:{market:'US',styles,requirements:[],specifications:[],finalSamples:{black:'passed'}}},
 owner:'测试',readiness:[],records:[
  {kind:'DESIGN',id:'version',state:'CONFIRMED',sequence:2,createdAt:'',document:{styles,previewIds:['drawing']}},
  {kind:'SAMPLE',id:'passed',state:'REVIEWED',sequence:1,createdAt:'',document:{designId:'version',results:[{styleId:'black',photoIds:['blackPhoto'],conclusion:'PASS',evidence:'合成',reason:'',final:true}]}},
 ],files:['blackPhoto','greyPhoto','drawing','reference'].map((id,i)=>({id,name:id+'.png',category:['SAMPLE','SAMPLE','DESIGN','REFERENCE'][i]!,styleId:['black','grey','',''][i]!,sizeBytes:40,mediaType:'image/png',sortOrder:i,sha256:''})),
}
describe('development studio',()=>{
 it('shows read-only hints for empty fields on older projects and keeps edited zero and child sales separate',async()=>{
  const data=structuredClone(bundle),asin='B0DEMO0001'
  Object.assign(data.project.document,{asin,sourceCandidateId:'demo',analysis:{rating:'0'}})
  const read=vi.spyOn(oalurApi,'facts').mockResolvedValue({[asin]:{asin,site:'US',observedAt:'2026-12-21T08:00:00Z',asOf:'2026-12-21',price:12,rating:5,reviewCount:0,ratingCount:222,sales30:141,purchases:'50+'}})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  await flushPromises()
  const text=w.get('.market-fields').text()
  expect(text).toContain('鸥鹭补充 · 12 USD')
  expect(text).toContain('鸥鹭补充 · 0 ·')
  expect(text).toContain('子体购买 50+')
  expect(text).not.toContain('141')
  expect(text).not.toContain('222')
  expect(text).not.toContain('鸥鹭补充 · 5 ·')
  expect(data.project.document.analysis).toEqual({rating:'0'})
  read.mockRestore();w.unmount()
 })
 it('can compare frozen market facts with the latest US snapshot without changing analysis',async()=>{
  const data=structuredClone(bundle)
  const asin='B0DEMO0001'
  const fact={asin,source:'鸥鹭',site:'US' as const,observedAt:'2026-12-12T00:00:00Z',asOf:'2026-12-11',sales30:141}
  const read=vi.spyOn(oalurApi,'facts').mockResolvedValue({[asin]:{...fact,sales30:200}})
  Object.assign(data.project.document,{asin,sourceCandidateId:'demo',sourceSnapshot:JSON.stringify({oalur:fact}),analysis:{monthlySales:'50+'}})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  expect(w.get('.oalur-frozen .demand-metrics').text()).toContain('141')
  await w.get('.oalur-choices button:last-of-type').trigger('click');await flushPromises()
  expect(w.get('.oalur-frozen .demand-metrics').text()).toContain('200')
  expect(w.get('.market-compare').text()).toContain('141 件（父体预估）')
  expect(w.get('.market-compare').text()).toContain('200 件（父体预估）')
  expect(data.project.document.analysis?.monthlySales).toBe('50+')
  await w.get('.oalur-choices button:first-of-type').trigger('click')
  expect(w.find('.market-compare').exists()).toBe(false)
  expect(w.get('.oalur-frozen .demand-metrics').text()).toContain('141')
  read.mockRestore();w.unmount()
 })
 it('formats transferred notes without modifying the original text or the saved project',async()=>{
  const data=structuredClone(bundle)
  const marketEvidence='鸥鹭 · 亚马逊子体公开购买量 · 近一个月 · 鸥鹭补充 子体购买 · 2026-12-20T16:12:13Z · 评分数 (0) · 排名 #7 in Demo · 采集 2026-12-20T10:00:00Z · 需验证 · 保留换行\n第二段'
  Object.assign(data.project.document,{sourceCandidateId:'demo',analysis:{marketEvidence}})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  const box=w.get('.observation')
  expect(box.text()).toContain('亚马逊子体公开购买量（近一个月）')
  expect(box.text()).toContain('2026-12-21 00:12:13 北京时间')
  expect(box.text()).toContain('2026-12-20 18:00:00 北京时间')
  expect(box.text()).toContain('#7 in Demo')
  expect(box.findAll('dd').map(d=>d.text())).toContain('0')
  expect(box.text()).toContain('需验证 · 保留换行\n第二段')
  await box.get('button').trigger('click')
  expect(box.get<HTMLTextAreaElement>('textarea').element.value).toBe(marketEvidence)
  await box.get('button').trigger('click')
  expect(w.emitted('dirty')).toBeUndefined()
  await w.get('.market-fields input').setValue('12')
  await w.get('.analysis-bar .go').trigger('click')
  expect(w.emitted('save')?.[0]?.[1]).toMatchObject({marketEvidence})
  await box.get('button').trigger('click')
  await box.get('textarea').setValue('新的人工观察')
  await w.get('.analysis-bar .go').trigger('click')
  expect(w.emitted('save')?.[1]?.[1]).toMatchObject({marketEvidence:'新的人工观察'})
  w.unmount()
 })
 it('keeps AI observations as attributed text and protects read-only project notes',async()=>{
  const data=structuredClone(bundle)
  const marketEvidence='评分数 0 · 排名 #7 in Demo'
  Object.assign(data.project.document,{sourceCandidateId:'demo',analysis:{marketEvidence},analysisOrigins:{marketEvidence:'AI'}})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'analysis',styleId:'',writable:false,reviewer:false,busy:false},global})
  expect(w.get('.observation .suggestion-badge').text()).toBe('AI 建议')
  expect(w.get<HTMLTextAreaElement>('.observation textarea').element.readOnly).toBe(true)
  expect(w.find('.observation button').exists()).toBe(false)
  const plain=structuredClone(data)
  delete plain.project.document.analysisOrigins
  await w.setProps({bundle:plain})
  expect(w.get('.observation button').text()).toBe('查看原文')
  await w.get('.observation button').trigger('click')
  expect(w.get<HTMLTextAreaElement>('.observation textarea').element.readOnly).toBe(true)
  w.unmount()
 })
 it('keeps the trial draft when collapsing or changing tools, without a paid market query',async()=>{
  const data=structuredClone(bundle),asin='B0DEMO0001'
  const fact={asin,source:'鸥鹭',channel:'API',site:'US',observedAt:'2026-12-12T01:02:03Z',asOf:'2026-12-11',sales30:0,ratingCount:0,purchases:'25+'}
  Object.assign(data.project.document,{asin,sourceCandidateId:'demo',sourceSnapshot:JSON.stringify({oalur:fact})})
  const mine=vi.spyOn(market,'mine').mockResolvedValue([])
  const query=vi.spyOn(market,'query')
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  try{
   const panel=w.get<HTMLDetailsElement>('.oalur-frozen')
   expect(panel.get('.market-metrics strong').text()).toBe('0')
   expect(panel.get('.market-facts').text()).toContain('25+')
   expect(mine).not.toHaveBeenCalled()
   const tool=(name:string)=>panel.findAll('.research-nav button').find(b=>b.text()===name)!
   panel.element.open=true
   await tool('成本试算').trigger('click');await flushPromises()
   await panel.get('.grouped-trial input').setValue('35')
   panel.element.open=false
   panel.element.open=true
   await tool('数据来源').trigger('click')
   await tool('成本试算').trigger('click')
   expect(panel.get<HTMLInputElement>('.grouped-trial input').element.value).toBe('35')
   expect(mine).toHaveBeenCalledOnce()
   expect(query).not.toHaveBeenCalled()
   expect(w.emitted('dirty')).toBeUndefined()
  }finally{w.unmount();mine.mockRestore();query.mockRestore()}
 })
 it('gives one draft a single analysis action, the latest direction and original source image',async()=>{
  const data=structuredClone(bundle)
  data.files=[];data.records=[]
  Object.assign(data.project.document,{styles:[styles[0]],finalSamples:{},goal:'旧方向',analysis:{decision:'适用范围',improvement:'最近保存的方向',risk:'待比对结构'},analysisOrigins:{decision:'AI',risk:'AI_EDITED'},sourceCandidateId:'source',sourceSnapshot:JSON.stringify({workspace:{imageUrl:'https://example.invalid/reference.png'}})})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'overview',styleId:'',writable:true,reviewer:true,busy:false},global:{stubs:{...global.stubs,CandidatePicture:true}}})
  await flushPromises()
  expect(w.find('.nrail,.all-progress,.nfoot').exists()).toBe(false)
  expect(w.text()).toContain('最近保存的方向')
  expect(w.text()).toContain('待比对结构')
  expect(w.findAll('.suggestion-badge').map(b=>b.text())).toEqual(['AI 建议','AI 建议 · 已调整'])
  expect(w.text()).not.toContain('旧方向')
  expect(w.text()).not.toContain('未下发')
  expect(w.getComponent({name:'CandidatePicture'}).props('gallery')).toBe(true)
  await w.get('.source-photo').trigger('click')
  expect(w.find('aside candidate-picture-stub').exists()).toBe(true)
  expect(w.findAllComponents({name:'CandidatePicture'}).some(image=>image.props('large'))).toBe(true)
  expect(w.emitted('tab')).toBeUndefined()
  await w.get('.assessment-action button').trigger('click')
  expect(w.emitted('tab')).toEqual([['analysis']])
  w.unmount()
 })
 it('keeps a paused project on its records instead of offering a new assessment',async()=>{
  const data=structuredClone(bundle)
  data.project.state='PAUSED'
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'overview',styleId:'',writable:false,reviewer:false,busy:false},global})
  await flushPromises()
  expect(w.find('.workqueue').exists()).toBe(false)
  await w.get('.nanswer .nsolid').trigger('click')
  expect(w.emitted('tab')).toEqual([['history']])
  w.unmount()
 })
 it('pins the completed style so another accepted style cannot replace its receipt',async()=>{
  const data=structuredClone(bundle)
  data.project.document.finalSamples={black:'passed',grey:'another'}
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'handover',styleId:'',writable:true,reviewer:true,busy:false},global:{stubs:{...global.stubs,StyleTransfer:true}}})
  await flushPromises()
  expect(w.getComponent(StyleTransfer).props('styleId')).toBe('black')
  w.getComponent(StyleTransfer).vm.$emit('done',{id:'receipt',styleId:'black'})
  expect(w.emitted('pick')).toEqual([['black']])
  await w.setProps({styleId:String(w.emitted('pick')![0]![0])})
  expect(w.getComponent(StyleTransfer).props('styleId')).toBe('black')
  expect(w.emitted('changed')).toHaveLength(1)
  w.unmount()
 })
 it('keeps the accepted image and approved artwork separate from competitor references and sibling photos',async()=>{
  const w=mount(StyleTransfer,{props:{bundle,rows:[],styleId:'black',writable:true},global})
  await flushPromises()
  expect(w.text()).toContain('blackPhoto.png')
  expect(w.text()).toContain('drawing.png')
  expect(w.text()).not.toContain('greyPhoto.png')
  expect(w.text()).not.toContain('reference.png')
  expect(h.products).not.toHaveBeenCalled()
  await w.setProps({styleId:'grey'})
  expect(w.text()).toContain('还没有合格的最终样品')
  expect(w.text()).not.toContain('确认定样并交接')
  w.unmount()
 })
 it('routes actions per style and surfaces the factory question',async()=>{
  const data=structuredClone(bundle)
  data.records.push({kind:'ANNOTATION',id:'note',state:'OPEN',sequence:1,createdAt:'',document:{styleId:'grey',sampleId:'order',description:'请核对包边宽度'}})
  const w=mount(DevelopmentStudio,{props:{bundle:data,tab:'overview',styleId:'',writable:true,reviewer:true,busy:false},global})
  await flushPromises()
  expect(w.get('.workqueue').text()).toContain('请核对包边宽度')
  await w.get('.workqueue .queueLine').trigger('click')
  expect(w.emitted('pick')).toEqual([['grey']])
  expect(w.emitted('tab')).toEqual([['reply']])
  const rows=w.findAll('.vgrid:not(.header)')
  expect(rows[0]!.text()).toContain('确认建档')
  expect(rows[1]!.text()).toContain('工单待答复')
  w.unmount()
 })
 it('opens analysis at the point of use and saves only the selected suggestion with its source',async()=>{
  const w=mount(DevelopmentStudio,{props:{bundle,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  await flushPromises()
  expect(w.find('codex-tasks-stub').exists()).toBe(false)
  await w.get('.ai-trigger').trigger('click')
  const panel=w.getComponent({name:'CodexTasks'})
  expect(panel.props('embedded')).toBe(true)
  panel.vm.$emit('adopted',{risk:'样例风险'},{id:'task-1',answer:{decision:'未选择',risk:'样例风险'}})
  await flushPromises()
  expect(w.find('codex-tasks-stub').exists()).toBe(false)
  expect(w.get('.suggestion-badge').text()).toBe('AI 建议')
  await w.get('textarea[aria-label="风险核查"]').setValue('补充核查范围')
  expect(w.get('.suggestion-badge').text()).toBe('AI 建议 · 已调整')
  await w.findAll('button').find(b=>b.text()==='保存资料')!.trigger('click')
  const saved=w.emitted('save')?.[0]?.[1]
  expect(saved).toMatchObject({risk:'补充核查范围',codexAdopted_risk:'task-1',proof:''})
  expect(saved).not.toHaveProperty('codexAdopted_decision')
  w.unmount()
 })
 it('requires a human check before confirmation and passes market evidence to the project',async()=>{
  const w=mount(DevelopmentStudio,{props:{bundle,tab:'analysis',styleId:'',writable:true,reviewer:true,busy:false},global})
  await flushPromises()
  const button=w.findAll('button').find(b=>b.text()==='确认并交给设计')!
  expect(button.attributes('disabled')).toBeDefined()
  await w.get('.market-fields input').setValue('20 USD')
  await w.get('textarea[placeholder="具体改款方向"]').setValue('改用可拆式固定带')
  await w.get('textarea[placeholder^="记录检索范围"]').setValue('合成核对依据')
  await w.get('input[type=checkbox]').setValue(true)
  await button.trigger('click')
  expect(w.emitted('save')?.[0]).toEqual(['SAVE_ANALYSIS',expect.objectContaining({price:'20 USD',confirmed:true,proof:'合成核对依据'})])
  w.unmount()
 })
 it('keeps site media, draft fields and final approval independent',async()=>{
  const w=mount(ListingEditor,{props:{projectId:'demo',styleId:'black',site:'US',context:'',list:{},history:{},media:[{id:'pic',name:'demo.png',media:'image/png'}],busy:false,writable:true,canFinalize:false},global})
  await w.findAll('button').find(b=>b.text()==='设主图')!.trigger('click')
  await w.findAll('button').find(b=>b.text()==='标题')!.trigger('click')
  await w.get('textarea').setValue('Synthetic title')
  await w.findAll('.listing aside button').find(b=>b.text()==='广告建议')!.trigger('click')
  await w.get('textarea').setValue('测试关键词和复盘条件')
  await w.findAll('.listing aside button').find(b=>b.text()==='广告视频')!.trigger('click')
  expect(w.get<HTMLTextAreaElement>('textarea').element.value).toBe('')
  await w.findAll('button').find(b=>b.text()==='保存草稿')!.trigger('click')
  expect(w.emitted('save')?.[0]).toEqual([expect.objectContaining({market:'US',complete:false,mainId:'pic',fileIds:['pic'],fields:expect.objectContaining({title:'Synthetic title',adAdvice:'测试关键词和复盘条件'})})])
  await w.findAll('button').find(b=>b.text()==='核对定稿')!.trigger('click')
  expect(w.findAll('button').find(b=>b.text()==='确认定稿')!.attributes('disabled')).toBeDefined()
  await w.findAll('button').find(b=>b.text()==='取消')!.trigger('click')
  await w.get('select').setValue('DE')
  await flushPromises()
  await w.findAll('button').find(b=>b.text()==='标题')!.trigger('click')
  expect((w.get('textarea').element as HTMLTextAreaElement).value).toBe('')
  expect(w.text()).not.toContain('✓ 主图')
  w.unmount()
 })
})
