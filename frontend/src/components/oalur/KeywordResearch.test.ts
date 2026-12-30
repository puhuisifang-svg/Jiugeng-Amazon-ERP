import {afterEach,describe,expect,it,vi} from 'vitest'
import {flushPromises,mount} from '@vue/test-utils'
import {createMemoryHistory,createRouter} from 'vue-router'
import {market,type Answer,type Recent,type Term} from '@/api/market'
import {session} from '@/state/session'
import MarketWords from './MarketWords.vue'

const ids=['B0DEMO0011','B0DEMO0012','B0DEMO0013']
const rows:Term[][]=[
 [{term:'pet steps',organic:3,searchVolume:120},{term:'low',organic:8,searchVolume:0},{term:'unknown'}],
 [{term:'PET  STEPS',organic:28,sponsored:7,searchVolume:90},{term:'low',organic:4}],
 [{term:'pet steps',organic:1,sponsored:26},{term:'cat ramp',organic:3,searchVolume:15}],
]
const local=(i:number):Answer=>({state:'HIT',requests:0,note:'',data:{keywords:rows[i]??[]}})
const recent:Recent[]=ids.map(asin=>({kind:'REVERSE',term:'',period:'',page:1,label:asin,at:'',asin}))
async function setup(write=true,items=recent,answers=ids.map((_,i)=>local(i))){
 const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
 await router.push('/selection/keywords')
 vi.spyOn(session,'canAccess').mockReturnValue(write)
 vi.spyOn(market,'recent').mockResolvedValue(items)
 const library=vi.spyOn(market,'library').mockResolvedValue({rows:[],more:false})
 const mine=vi.spyOn(market,'mine').mockResolvedValue([])
 const save=vi.spyOn(market,'save').mockResolvedValue()
 const lookup=vi.spyOn(market,'query').mockImplementation(async q=>answers[ids.indexOf(String(q.asin))]??local(0))
 const w=mount(MarketWords,{props:{opportunity:false},global:{plugins:[router],stubs:{AuthenticatedCatalogImage:true}}})
 const click=async(name:string)=>{
  const b=w.findAll('button').find(x=>x.text()===name&&x.isVisible())
  expect(b,name).toBeDefined()
  await b!.trigger('click')
  await flushPromises()
 }
 await flushPromises()
 return {w,click,lookup,library,mine,save}
}

afterEach(()=>vi.restoreAllMocks())
describe('竞品对照选词',()=>{
 it('首次仅读取本地反查，不重复查商品库，同词去重但每款排名独立',async()=>{
  const {w,lookup,library,click}=await setup(true,[...recent,...recent])
  expect(library).not.toHaveBeenCalled()
  expect(lookup).toHaveBeenCalledTimes(3)
  expect(lookup.mock.calls.every(([,onlyLocal])=>onlyLocal)).toBe(true)
  expect(w.findAll('.filters span').map(x=>x.text())).toEqual(['4','1','1','2'])
  const first=w.get('tr.word')
  expect(first.get('.volume').text()).toBe('120')
  expect(first.findAll('td.ordinal').map(x=>x.text())).toEqual(['3','28','1'])
  await click('广告位')
  expect(first.findAll('td.ordinal').map(x=>x.text())).toEqual(['未标','7','26'])
  await w.findAll('.filters button')[2]!.trigger('click')
  expect(w.get('.wordbtn').text()).toBe('low')
  expect(w.get('.word').findAll('td.ordinal').map(x=>x.text())).toEqual(['未标','未标','—'])
  w.unmount()
 })
 it('零值可排序，缺失值始终在末尾，机会分析关联实际命中的 ASIN',async()=>{
  const {w}=await setup()
  await w.get('th.vol button').trigger('click')
  const words=w.findAll('.word')
  expect(words.map(row=>row.get('.volume').text())).toEqual(['0','15','120','—'])
  expect(words[1]!.get('a').attributes('href')).toContain('product='+ids[2])
  await w.get('th.ordinal button').trigger('click')
  expect(w.get('.wordbtn').text()).toBe('pet steps')
  w.unmount()
 })
 it('缺失和请求失败不会被当成单款未命中，保留成功数据与诊断',async()=>{
  const {w,lookup,click}=await setup()
  lookup.mockResolvedValueOnce(local(0)).mockRejectedValueOnce(new Error('暂时不可用')).mockResolvedValueOnce({state:'MISS',requests:0,note:''})
  await click('仅查本地')
  expect(w.get('.filters').text()).not.toContain('单款词')
  expect(w.get('.fail').text()).toContain('读取失败')
  expect(w.get('.word').findAll('td.ordinal').map(x=>x.text())).toEqual(['3','待查','待查'])
  await click('数据说明')
  expect(w.text()).toContain('暂时不可用')
  w.unmount()
 })
 it('编辑竞品限制 6 个，按需预估标明过期与缺失，取消不外查',async()=>{
  const {w,lookup,click}=await setup(true,[],[local(0),{...local(1),state:'STALE'},{state:'MISS',note:'',requests:0}])
  const input=w.get('[aria-label="输入 ASIN"]')
  await input.setValue(Array.from({length:7},(_,i)=>'B0DEMO001'+i).join('\n'))
  await click('按需查询')
  expect(w.text()).toContain('1–6')
  expect(lookup).not.toHaveBeenCalled()
  await input.setValue([...ids,ids[0]!.toLowerCase()].join('，'))
  await click('按需查询')
  expect(w.findAll('.metrics strong').map(x=>x.text())).toEqual(['3','1','2','2 次'])
  await click('取消')
  expect(lookup.mock.calls.every(([,l])=>l)).toBe(true)
  await click('按需查询')
  await click('确认按需查询')
  expect(lookup.mock.calls.filter(([,l])=>!l).map(([q])=>q.asin)).toEqual(ids)
  expect(w.findAll('.product')).toHaveLength(3)
  w.unmount()
 })
 it('只读用户能带词查本地，不能收藏或执行外查',async()=>{
  const {w,click,lookup,save}=await setup(false)
  expect(w.get('button.fav').attributes('disabled')).toBeDefined()
  expect(w.text()).not.toContain('按需查询')
  await w.get('[aria-label="全选当前页"]').setValue(true)
  expect(w.text()).not.toContain('批量收藏')
  await click('带去精准查词 →')
  expect(lookup).toHaveBeenLastCalledWith(expect.objectContaining({kind:'EXACT_MONTH',term:'pet steps,cat ramp,low,unknown'}),true)
  expect(save).not.toHaveBeenCalled()
  w.unmount()
 })
 it('跨页选择，批量收藏中断后只重试未保存的词',async()=>{
  const terms=Array.from({length:9},(_,i)=>({term:'test '+i,searchVolume:100-i}))
  const {w,click,save,mine}=await setup(true,recent.slice(0,1),[{state:'HIT',requests:0,note:'',data:{keywords:terms}}])
  const pick=async(i:number)=>w.get('[aria-label="选择 test '+i+'"]').setValue(true)
  await pick(0)
  await pick(1)
  await click('2')
  await pick(8)
  expect(w.text()).toContain('已选 3 词')
  save.mockResolvedValueOnce().mockRejectedValueOnce(new Error('连接异常'))
  mine.mockResolvedValue([{key:'test 0',at:'',data:terms[0]}])
  await click('批量收藏')
  expect(w.text()).toContain('剩余 2 词未确认')
  expect(w.text()).toContain('已选 2 词')
  await click('批量收藏')
  expect(save.mock.calls.map(c=>c[1])).toEqual(['test 0','test 1','test 1','test 8'])
  expect(w.find('.multi').exists()).toBe(false)
  w.unmount()
 })
 it('恢复周查询时保留周期与原始页，单词关联和批量带词都沿用对应的周六',async()=>{
  const week='2026-11-14'
  const {w,lookup,click}=await setup(true,[{kind:'WEEK',term:'dog',label:'dog',asin:'',period:week,page:3,at:''}])
  lookup.mockResolvedValue({state:'HIT',requests:0,note:'',data:{rows:[{term:'dog ramp',period:week}]}})
  await click('最近查询')
  await w.get('.og-recent').trigger('click');await flushPromises()
  expect(lookup).toHaveBeenLastCalledWith(expect.objectContaining({kind:'WEEK',period:week,page:3}),true)
  expect(w.get('tr.word a').attributes('href')).toContain('kind=EXACT_WEEK')
  expect(w.get('tr.word a').attributes('href')).toContain('period='+week)
  await w.get('[aria-label="全选当前页"]').setValue(true)
  await click('带去精准查词 →')
  expect(lookup).toHaveBeenLastCalledWith(expect.objectContaining({kind:'EXACT_WEEK',term:'dog ramp',period:week,page:1}),true)
  w.unmount()
 })
})
