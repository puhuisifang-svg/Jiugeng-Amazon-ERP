import {describe,it,expect,vi,afterEach} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import {createMemoryHistory,createRouter} from 'vue-router'
import {market,type Answer,type Term} from '@/api/market'
import {session} from '@/state/session'
import MarketWords from './MarketWords.vue'
import CodexTasks from '../development/CodexTasks.vue'

const rows:Term[]=[
 {term:'dog ramp',searches:30,searchesRatio:-5,period:'2026-11',reported:'2026-12',topClickRatio:0,topConvertRatio:30,purchaseRatio:0,cpcPrice:0},
 {term:'dog steps',searches:20,searchesRatio:20,period:'2026-11'},
]
const hit:Answer={state:'HIT',requests:0,subjectId:'group',revision:1,note:'复用 2 词',data:{rows}}
const product={site:'US' as const,asin:'B0DEMO0003',title:'Foldable dog ramp',price:50,fbaFee:6,commission:7.5,observedAt:'2026-12-01T10:00:00Z',asOf:'2026-12-01'}
const cost={price:50,purchase:42,pack:7,freight:21,fx:7,fba:5,other:0,commission:15,ad:10,loss:5,volume:100,invest:400,target:30}
async function setup(write=true,params='?term=dog+ramp',response=hit,hasFavorites=true){
 const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
 await router.push('/selection/opportunity'+params)
 vi.spyOn(session,'canAccess').mockReturnValue(write)
 vi.spyOn(market,'mine').mockImplementation(async type=>{
  if(type==='TERM'&&hasFavorites)return [{key:rows[1]!.term,at:'',data:rows[1]}]
  if(type==='CALC')return [{key:product.asin,at:'',data:{cost,samples:['unchanged']}}]
  return []
 })
 vi.spyOn(market,'recent').mockResolvedValue([{kind:'EXACT_MONTH',term:'dog ramp,dog steps',period:'2026-11',page:1,asin:'',at:'',label:'本地词组'}])
 vi.spyOn(market,'library').mockResolvedValue({rows:[product],more:false})
 const lookup=vi.spyOn(market,'query').mockImplementation(async q=>q.kind==='MARKET'?{...hit,product}:response)
 const save=vi.spyOn(market,'save').mockResolvedValue()
 const wrapper=mount(MarketWords,{props:{opportunity:true},global:{plugins:[router],stubs:{
  AuthenticatedCatalogImage:true,CodexTasks:true,AccessDialog:{template:'<section><slot/></section>'},
 }}})
 await flushPromises()
 const button=(text:string)=>wrapper.findAll('button').find(b=>b.text()===text&&b.isVisible())
 const click=async(text:string)=>{
  const target=button(text)
  expect(target,'按钮不可用 '+text).toBeDefined()
  await target!.trigger('click')
  await flushPromises()
 }
 return {wrapper,lookup,save,button,click}
}
afterEach(()=>vi.restoreAllMocks())

describe('机会分析逐词研判',()=>{
 it('首页优先显示收藏，没有收藏时只从本地恢复最近词组',async()=>{
  const saved=await setup(true,'')
  expect(saved.wrapper.get('.op-market').text()).toContain('收藏时快照')
  expect(saved.lookup).not.toHaveBeenCalled()
  saved.wrapper.unmount()
  vi.restoreAllMocks()
  const {wrapper:w,lookup}=await setup(true,'',hit,false)
  expect(lookup).toHaveBeenCalledTimes(1)
  expect(lookup).toHaveBeenCalledWith(expect.objectContaining({kind:'EXACT_MONTH',term:'dog ramp,dog steps',period:'2026-11'}),true)
  expect(w.get('h2').text()).toBe('dog ramp')
  w.unmount()
 })
 it('改为相关词模式只带入首词，切回精准查词保留批量输入',async()=>{
  const {wrapper:w,click}=await setup(true,'',hit,false)
  await w.get('button[aria-label="编辑关键词"]').trigger('click')
  const pasted='dog ramp\ndog steps\npet ramp'
  await w.get('textarea').setValue(pasted)
  await click('发现相关词')
  expect((w.get('input[placeholder="输入一个关键词"]').element as HTMLInputElement).value).toBe('dog ramp')
  await click('精准查词')
  expect((w.get('textarea').element as HTMLTextAreaElement).value).toBe(pasted)
  w.unmount()
 })
 it('区分真实零和缺项，切换词库后恢复本组和选中词，保留原始对照顺序',async()=>{
  const {wrapper:w,click,lookup}=await setup()
  expect(w.get('.op-market').text()).toContain('接口标注时间 2026-12')
  expect(w.get('.op-metrics').text()).toContain('购买率0%')
  expect(w.get('.op-metrics').text()).toContain('$0.00')
  await w.get('select[aria-label="排序"]').setValue('growth')
  await w.get('.op-word').trigger('click')
  expect(w.get('h2').text()).toBe('dog steps')
  expect(w.get('.op-metrics').text()).toContain('购买率—')
  await click('我的词库 1')
  expect(w.get('.op-market').text()).toContain('收藏时快照')
  await click('本次结果 2')
  expect(w.get('h2').text()).toBe('dog steps')
  await click('开始分析')
  expect(w.get('.op-page').text()).toContain('同批对照（1） dog ramp')
  expect(lookup).toHaveBeenCalledTimes(1)
  w.unmount()
 })
 it('按需查询先读本地，取消不外查，全命中未生成查询组时仍可确认保存',async()=>{
  const {wrapper:w,click,lookup}=await setup(true,'?term=dog+ramp',{...hit,subjectId:''})
  await click('按需查询')
  expect(lookup.mock.calls.every(([,local])=>local)).toBe(true)
  await click('返回')
  expect(w.find('.op-confirm').exists()).toBe(false)
  await click('按需查询')
  await click('确认复用并保存查询组')
  expect(lookup.mock.calls.filter(([,local])=>!local)).toHaveLength(1)
  expect(lookup.mock.calls.at(-1)?.[0]).toEqual(lookup.mock.calls.at(-2)?.[0])
  w.unmount()
 })
 it('缺项预估由服务端给出，不按返回行数计算，取消后保留关键词',async()=>{
  const {wrapper:w,lookup,click}=await setup()
  lookup.mockResolvedValue({state:'MISS',requests:0,note:'待补查 101 词（预计 2 次）'})
  await click('按需查询')
  expect(w.get('.op-confirm').text()).toContain('预计新增请求2 次')
  await click('重新编辑')
  expect((w.get('textarea').element as HTMLTextAreaElement).value).toBe('dog ramp')
  expect(lookup.mock.calls.every(([,local])=>local)).toBe(true)
  w.unmount()
 })
 it('只读用户能查本地和试算，不能保存、收藏、按需请求或提交 AI',async()=>{
  const {wrapper:w,button,click,save,lookup}=await setup(false,'?term=dog+ramp&product='+product.asin)
  expect(button('按需查询')).toBeUndefined()
  expect(w.get('.op-star').attributes('disabled')).toBeDefined()
  await click('调整试算')
  expect(button('保存我的试算')).toBeUndefined()
  await click('取消')
  await click('开始分析')
  expect(button('打开 Codex 分析')).toBeUndefined()
  expect(lookup.mock.calls.every(([,local])=>local)).toBe(true)
  expect(save).not.toHaveBeenCalled()
  w.unmount()
 })
 it('保存按 ASIN 合并原资料，切换关键词隔离假设，取消编辑不覆盖',async()=>{
  const {wrapper:w,click,save}=await setup(true,'?term=dog+ramp&product='+product.asin)
  await click('调整试算')
  await w.get('input[aria-label="采购 ¥"]').setValue(70)
  await click('取消')
  expect(w.get('.op-costsum').text()).toContain('$20.00')
  await click('调整试算')
  await w.get('input[aria-label="采购 ¥"]').setValue(70)
  await click('保存我的试算')
  expect(save).toHaveBeenCalledWith('CALC',product.asin,{samples:['unchanged'],include:true,cost:{...cost,purchase:70}})
  await w.findAll('.op-word')[1]!.trigger('click')
  expect(w.get('.op-costsum').text()).toContain('待补成本')
  await w.get('.op-word').trigger('click')
  expect(w.get('.op-costsum').text()).toContain('$16.00')
  w.unmount()
 })
 it('商品弱匹配须确认，允许解除关联，查询本地无付费请求',async()=>{
  const {wrapper:w,click,lookup}=await setup()
  await w.findAll('.op-word')[1]!.trigger('click')
  await click('找参考商品')
  await click('用作参考')
  expect(w.get('.op-page').text()).toContain('匹配度较低')
  await click('已核对为同类，确认关联')
  expect(w.get('.op-product').text()).toContain(product.title)
  await click('更换')
  await click('解除关联 · '+product.asin)
  expect(w.find('.op-product').exists()).toBe(false)
  expect(lookup.mock.calls.every(([,local])=>local)).toBe(true)
  w.unmount()
 })
 it('AI 回传采纳失败可以重试，更改条件后保留历史标识',async()=>{
  const {wrapper:w,click,save}=await setup()
  await click('开始分析')
  await click('打开 Codex 分析')
  const task=w.getComponent(CodexTasks)
  expect(JSON.parse(task.props('values').evidence!)).toMatchObject({资料:{term:rows[0]},同批对照:[rows[1]]})
  save.mockRejectedValueOnce(new Error('稍后重试'))
  task.vm.$emit('apply',{direction:'仅保留这一项'})
  await flushPromises()
  expect(w.text()).toContain('待重试保存')
  await click('查看建议')
  await click('重试保存')
  expect(save).toHaveBeenLastCalledWith('OPINION','group/dog ramp',expect.objectContaining({text:{direction:'仅保留这一项'}}))
  await w.get('.op-page textarea').setValue('验证材料')
  expect(w.get('.op-page').text()).toContain('历史资料或假设已变化')
  w.unmount()
 })
})
