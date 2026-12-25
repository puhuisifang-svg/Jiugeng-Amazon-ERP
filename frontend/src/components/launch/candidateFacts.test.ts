import {describe,expect,it} from 'vitest'
import {candidateAnalysis} from './candidateAnalysis'
import {marketError,setMetric} from './candidateMarket'
import type {CandidateItem} from '@/api/candidates'
import {candidateTitle,canAssess,compactReference,candidateStatus,facts,sourceLabel,projectId} from './candidateFacts'

const candidate:CandidateItem={
 id:'example',title:'示例候选',owner:'评估员',version:3,state:'NEW',legacy_state:'NEW',
 source:'MANUAL',document:{channel:'PHOTO',ratingCount:'',referencePrice:'',simpleRisk:'CLEAR',reason:'改为防滑底面'},
 observation:{price:0,currency:'USD',rating:0,ratingCount:0,salesValue:0,monthlySales:9},
}
describe('候选信息展示与交接',()=>{
 it('only replaces default ASIN labels in the read-only view',()=>{
  const item={...candidate,asin:'B0DEMO0001',title:'B0DEMO0001',document:{name:'B0DEMO0001'},observation:{title:'Demo product'}}
  expect(candidateTitle(item)).toBe('Demo product')
  expect(candidateTitle({...item,document:{name:'用户名称'}})).toBe('用户名称')
  expect(item.title).toBe(item.asin)
 })
 it('skips missing markers without hiding observed zero or manual values',()=>{
  expect(facts({...candidate,document:{rating:'N/A',salesValue:'--',referencePrice:'未知',ratingCount:'—'}})).toMatchObject({price:'0 USD',rating:'0',count:'0',sales:'0'})
 })
 it('给补充项保留独立来源，手填后移除该项的补充标记',()=>{
  const d={...candidate.document}
  const o={ratingCount:0,price:21,observedAt:'2026-11-13',oalurObservedAt:'2026-12-23T02:00:00Z',oalurFields:['ratingCount']}
  expect(facts({...candidate,document:d,observation:o}).supplement).toBe('鸥鹭补充 · 评分数 2026-12-23')
  setMetric(d,'ratingCount','0',o)
  expect(d).toMatchObject({observedAt:'2026-12-23',oalurDate_ratingCount:'2026-12-23'})
  setMetric(d,'ratingCount','5')
  expect(facts({...candidate,document:d,observation:o}).supplement).toBe('')
  expect(d).not.toHaveProperty('oalurDate_ratingCount')
 })
 it('保留采集到的零值，区分未采集，不覆盖手填资料',()=>{
  expect(facts(candidate)).toMatchObject({price:'0 USD',rating:'0',count:'0',sales:'0',rank:'—'})
  expect(facts({...candidate,document:{ratingCount:12,salesValue:0,referencePrice:7}})).toMatchObject({count:'12',price:'7',sales:'0'})
  expect(facts({...candidate,observation:{currency:'USD'}}).price).toBe('—')
 })
 it('保留手填的购买下限和来源，采纳后只替换对应项',()=>{
  const d={...candidate.document,salesPeriod:'过期期间',salesSource:'旧采集'}
  setMetric(d,'referencePrice','27.99 USD')
  setMetric(d,'salesValue','100+')
  expect(d).not.toHaveProperty('salesPeriod')
  expect(d).toMatchObject({salesType:'MANUAL',salesSource:'候选池 · 人工录入近月购买'})
  expect(JSON.parse(candidateAnalysis(candidate,d).values.facts)).toMatchObject({
   sales:'100+',price:'27.99 USD',manualFields:'参考售价、近月购买',
  })
  setMetric(d,'salesValue','0',{salesSource:'采集',salesType:'OBSERVED'})
  expect(d).toMatchObject({salesSource:'采集',salesType:'OBSERVED',manualMetrics:'referencePrice',salesValue:'0'})
 })
 it('允许未知留空、零和购买下限，拒绝无效的手填指标',()=>{
  for(const value of ['','0','27.99 USD','¥100','USD 1,000.00'])expect(marketError('referencePrice',value)).toBe('')
  for(const value of ['-1','27.991','USD'])expect(marketError('referencePrice',value)).toBeTruthy()
  for(const value of ['0','100+','1K+','1,000+'])expect(marketError('salesValue',value)).toBe('')
  for(const value of ['-1','2.5','abc'])expect(marketError('salesValue',value)).toBeTruthy()
  for(const value of ['1','60','#60 in Example'])expect(marketError('rank',value)).toBe('')
  for(const value of ['-1','#0','1.5'])expect(marketError('rank',value)).toBeTruthy()
 })
 it('对比只带参考信息，不复制风险结论和审核状态',()=>{
  expect(compactReference(candidate)).toMatchObject({title:candidate.title,reason:'改为防滑底面'})
  expect(compactReference(candidate)).not.toHaveProperty('simpleRisk')
  expect(compactReference(candidate)).not.toHaveProperty('state')
  expect(sourceLabel(candidate)).toBe('图片选品')
  expect(sourceLabel({...candidate,source:'WATCH'})).toBe('上新监控')
 })
 it('按暂存和实际开发关联区分三个状态，作为参考不影响挑选',()=>{
  expect(candidateStatus(candidate)).toBe('待挑选')
  expect(candidateStatus({...candidate,parked:true})).toBe('暂不做')
  expect(candidateStatus({...candidate,parked:true,developmentProjectId:'own'})).toBe('已转开发')
  expect(canAssess({...candidate,hasDevelopment:true})).toBe(false)
  expect(canAssess({...candidate,referenceProjectId:'ref'})).toBe(true)
  expect(projectId({...candidate,referenceProjectId:'ref',developmentProjectId:'own'})).toBe('own')
  expect(projectId({...candidate,referenceProjectId:'ref'})).toBe('ref')
 })
})
