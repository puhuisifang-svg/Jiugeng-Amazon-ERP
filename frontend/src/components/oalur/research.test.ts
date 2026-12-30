import {describe,it,expect,vi} from 'vitest'
import {mount,flushPromises} from '@vue/test-utils'
import {createRouter,createMemoryHistory} from 'vue-router'
import {calculate,checkReference,evidence,evidenceLabel,marketPrompt,signals} from './research'
import {market} from '@/api/market'
import type {OalurData} from '@/api/oalur'
import MarketProducts from './MarketProducts.vue'
import MarketWords from './MarketWords.vue'
import PoolAdmin from './PoolAdmin.vue'
const cost={price:50,purchase:42,pack:7,freight:21,fx:7,fba:5,other:0,commission:15,ad:10,loss:5,volume:100,invest:400,target:30}
const p:OalurData={asin:'B0DEMO0100',site:'US',asOf:'2026-11-01',observedAt:'2026-11-01T12:00:00Z',sales30:0,price:50,bsr:100}
describe('market contributions and evidence',()=>{
 it('rejects missing costs and keeps true zero',()=>{
  expect(calculate({...cost,other:''})).toBeUndefined()
  expect(calculate({...cost,fx:0})).toBeUndefined()
  expect(calculate({...cost,ad:90})).toBeUndefined()
  expect(calculate(cost)).toMatchObject({profit:20,margin:40,adTarget:20,met:true,units:20,month:2000})
  expect(calculate({...cost,price:10})?.units).toBeNull()
 })
 it('separates observations from guesses and never divides by missing baselines',()=>{
  expect(evidence()).toBe('')
  const f=JSON.parse(evidence(p,cost))
  expect(f.product.sales30).toBe(0)
  expect(f.trial.profit).toBe(20)
  expect(signals([{...p,price:40,sales30:4,bsr:125},p],10,10,20)).toEqual(['价格 -20.0%','大类 BSR +25.0%'])
 })
 it('keeps snapshot and API semantics, stale flags, zero and sample scope in the model input',()=>{
  const raw=evidence({...p,channel:'WEB',parent:'B0DEMO0101',revenue:0,stale:['price'],subBsr:12,sellerCount:4,daily:{'2026-11-01':3}},undefined,[{id:'demo',scope:'父体',asin:p.asin,title:'sample',star:3,helpful:1,date:1,content:'test'}],undefined,'转入快照')
  expect(JSON.parse(raw)).toMatchObject({商品来源:'转入快照',product:{revenue:0,parent:'B0DEMO0101',stale:['price'],sellerCount:4,subBsr:12,sales30:0},reviews:[{scope:'父体'}]})
  expect(raw).toContain('父体近30天预估')
  expect(evidenceLabel(raw)).toContain('父体预估 0')
  expect(marketPrompt(true)).toContain('搜索量不是订单')
 })
 it('flags off-topic results and identifies stale sales before submission',()=>{
  expect(checkReference('washable dog bed','Pet Hair Remover for Dog Bedding')).toBe(true)
  expect(checkReference('washable dog bed','Washable beds for dogs')).toBe(false)
  expect(evidenceLabel(evidence({...p,channel:'API',stale:['sales30']}))).toContain('历史值 · 近30天销量 0')
 })
 it('preserves the chosen week and only links the ASIN that supplied the term',async()=>{
  const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
  const global={plugins:[router]}
  vi.spyOn(market,'mine').mockResolvedValue([])
  vi.spyOn(market,'recent').mockResolvedValue([])
  const q=vi.spyOn(market,'query').mockResolvedValueOnce({state:'HIT',requests:0,note:'',data:{keywords:[]}}).mockResolvedValue({state:'HIT',requests:0,note:'',data:{keywords:[{term:'single'}]}})
  await router.push('/selection/keywords?asin=B0DEMO0100,B0DEMO0101')
  const w=mount(MarketWords,{props:{opportunity:false},global})
  await flushPromises()
  expect(w.get('a[href*="opportunity"]').attributes('href')).toContain('product=B0DEMO0101')
  w.unmount()
  await router.push('/selection/opportunity?term=single&kind=EXACT_WEEK&period=2026-11-14')
  const page=mount(MarketWords,{props:{opportunity:true},global})
  await flushPromises()
  expect(q).toHaveBeenLastCalledWith(expect.objectContaining({kind:'EXACT_WEEK',period:'2026-11-14'}),true)
  page.unmount();vi.restoreAllMocks()
 })
 it('deduplicates multiline exact terms and previews large batches locally on both pages',async()=>{
  const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
  vi.spyOn(market,'mine').mockResolvedValue([])
  vi.spyOn(market,'recent').mockResolvedValue([])
  const q=vi.spyOn(market,'query').mockResolvedValue({state:'MISS',requests:0,note:'待补查 101 词（预计 2 次）'})
  for(const opportunity of [true,false]){
   await router.push(opportunity?'/selection/opportunity':'/selection/keywords')
   const page=mount(MarketWords,{props:{opportunity},global:{plugins:[router]}})
   await flushPromises()
   const kind=opportunity?'EXACT_MONTH':'EXACT_WEEK'
   if(opportunity)await page.get('select[aria-label="研究方式"]').setValue(kind)
   else{
    await page.findAll('button').find(b=>b.text()==='精准查词')!.trigger('click')
    await page.findAll('button').find(b=>b.text()==='按周')!.trigger('click')
   }
   const input=page.get('textarea[aria-label="批量精准查词"]')
   const words=Array.from({length:101},(_,i)=>'test word '+i)
   await input.setValue('TEST  WORD 0，\t'+words.join('\n'))
   expect(page.text()).toContain('101 / 500')
   const local=page.findAll('button').find(b=>b.text()==='仅查本地')!
   await local.trigger('click');await flushPromises()
   expect(q).toHaveBeenLastCalledWith(expect.objectContaining({kind,term:words.join(',')}),true)
   expect(page.text()).toContain('预计 2 次')
   q.mockClear()
   await input.setValue(Array.from({length:501},(_,i)=>'word '+i).join(','))
   await local.trigger('click');await flushPromises()
   expect(page.text()).toContain('请拆分查询')
   expect(q).not.toHaveBeenCalled()
   if(!opportunity){
    await page.findAll('button').find(b=>b.text()==='竞品反查')!.trigger('click')
    await page.get('textarea[aria-label="输入 ASIN"]').setValue('B0DEMO0100')
    await page.findAll('button').find(b=>b.text()==='仅查本地')!.trigger('click');await flushPromises()
    expect(q).toHaveBeenLastCalledWith(expect.objectContaining({kind:'REVERSE',term:'',asin:'B0DEMO0100'}),true)
   }
   page.unmount()
  }
  vi.restoreAllMocks()
 })
 it('queries a combined product page only once and keeps fresh-product filters',async()=>{
  const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
  await router.push('/selection/search')
  vi.spyOn(market,'mine').mockResolvedValue([])
  vi.spyOn(market,'library').mockResolvedValue({more:false,rows:[]})
  const q=vi.spyOn(market,'query').mockResolvedValue({state:'MISS',requests:0,note:''})
  for(const fresh of [false,true]){
   const page=mount(MarketProducts,{props:{fresh},global:{plugins:[router]}})
   await flushPromises()
   await page.get('select[aria-label="搜索类型"]').setValue('brands')
   await page.get('textarea.og-term').setValue('demo a，demo b')
   await page.findAll('button').find(b=>b.text()==='查相同条件缓存')!.trigger('click')
   await flushPromises()
   expect(q).toHaveBeenCalledTimes(1)
   expect(q).toHaveBeenCalledWith(expect.objectContaining({kind:'SEARCH',brands:'demo a，demo b',age:fresh?'RECENT_90_DAY':''}),true)
   q.mockClear();page.unmount()
  }
  vi.restoreAllMocks()
 })
 it('opens the local library without a billable request',async()=>{
  const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
  await router.push('/selection/search')
  vi.spyOn(market,'mine').mockResolvedValue([])
  vi.spyOn(market,'recent').mockResolvedValue([{kind:'REVERSE',asin:p.asin,term:'',period:'',page:1,label:p.asin,at:p.observedAt}])
  vi.spyOn(market,'library').mockResolvedValue({more:false,rows:[p]})
  const q=vi.spyOn(market,'query').mockResolvedValue({state:'MISS',requests:0,note:''})
  const global={plugins:[router],stubs:{AuthenticatedCatalogImage:true}}
  const w=mount(MarketProducts,{props:{fresh:false},global})
  await flushPromises()
  expect(w.text()).toContain('B0DEMO0100')
  expect(q).not.toHaveBeenCalled()
  w.unmount()
  await router.push('/selection/keywords?asin=B0DEMO0100')
  const words=mount(MarketWords,{props:{opportunity:false},global})
  await flushPromises()
  expect(q).toHaveBeenCalledWith(expect.objectContaining({kind:'REVERSE'}),true)
  expect(words.text()).toContain('本地暂无记录')
  words.unmount()
  await router.push('/selection/opportunity')
  q.mockResolvedValue({state:'HIT',requests:0,note:'',product:p,data:{keywords:[{term:'sample word',searchVolume:19}]}})
  const opportunities=mount(MarketWords,{props:{opportunity:true},global})
  await flushPromises()
  await opportunities.get('.og-recent').trigger('click')
  await flushPromises()
  expect(q).toHaveBeenLastCalledWith(expect.objectContaining({module:'opportunity',kind:'REVERSE',asin:p.asin}),true)
  expect(opportunities.text()).toContain('sample word')
  expect(opportunities.text()).toContain('先精准查词')
  expect(opportunities.text()).toContain('0 次外部查询')
  opportunities.unmount();vi.restoreAllMocks()
 })
 it('keeps unlabelled and duplicate traffic groups separate from keyword actions',async()=>{
  const router=createRouter({history:createMemoryHistory(),routes:[{path:'/:pathMatch(.*)*',component:{template:'<div/>'}}]})
  await router.push('/selection/keywords')
  vi.spyOn(market,'mine').mockResolvedValue([])
  vi.spyOn(market,'recent').mockResolvedValue([{kind:'DISTRIBUTION',asin:p.asin,term:'',period:'',page:1,label:p.asin,at:p.observedAt}])
  const q=vi.spyOn(market,'query').mockResolvedValue({state:'HIT',requests:0,note:'',data:{rows:[
   {term:'TYPE_A',count:2,per:1.85},{term:'其他',count:1,per:0},{term:'其他',count:3,per:3.29}
  ]}})
  const w=mount(MarketWords,{props:{opportunity:false},global:{plugins:[router]}})
  await flushPromises()
  await w.findAll('button').find(b=>b.text()==='最近查询')!.trigger('click')
  await w.get('.og-recent').trigger('click')
  await flushPromises()
  expect(q).toHaveBeenLastCalledWith(expect.objectContaining({kind:'DISTRIBUTION',asin:p.asin}),true)
  expect(w.findAll('tbody tr')).toHaveLength(3)
  expect(w.text()).toContain('1.85%')
  expect(w.text()).toContain('0%')
  expect(w.text()).not.toContain('搜相关产品')
  expect(w.get('table').text()).not.toContain('CPC')
  w.unmount();vi.restoreAllMocks()
 })
 it('displays the two 72-hour policies and edits only on save',async()=>{
  vi.spyOn(market,'pool').mockResolvedValue({policy:{PROFILE:72,REVERSE:72},total:0,products:0,reviews:0,history:0,rows:[],usage:[]})
  const save=vi.spyOn(market,'policy').mockResolvedValue()
  const w=mount(PoolAdmin,{props:{tab:'数据时效'}})
  await flushPromises()
  expect(w.text().match(/3 天/g)).toHaveLength(2)
  expect(save).not.toHaveBeenCalled()
  await w.get('button.og-primary').trigger('click')
  expect(save).toHaveBeenCalledWith({PROFILE:72,REVERSE:72})
  w.unmount();vi.restoreAllMocks()
 })
})
