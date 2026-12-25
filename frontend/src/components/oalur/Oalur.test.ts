import {describe,expect,it,vi} from 'vitest'
import {flushPromises,mount} from '@vue/test-utils'
import {seasonality,timeline} from './demand'
import CandidateDemand from '../launch/CandidateDemand.vue'
import OalurSyncView from '@/views/OalurSyncView.vue'
import OalurAccount from './OalurAccount.vue'
import {oalurApi,type OalurStatus,type OalurData} from '@/api/oalur'

const d:OalurData={asin:'B0DEMO0001',asOf:'2026-12-23',site:'US',observedAt:'2026-12-23T08:00:00Z',purchases:'50+'}
const status:OalurStatus={
 connection:'EXPIRED',accessKind:'SHARED',installed:true,account:'•••• 1234',invokes:0,remaining:20,quotaAt:null,verifiedAt:null,completedAt:null,
 settings:{automatic:true,hour:8,monthly:true,keywords:false,dailyPoint:false,revision:5,monitoring:true,candidates:true},
 run:{id:'run',started:'',finished:null,done:2,total:6,kind:'DAILY',state:'PAUSED',detail:'已暂停',sales:1,partial:1,empty:0,skipped:0,failed:0,warnings:0,channel:'API'},
}
describe('鸥鹭独立数据',()=>{
 it('leaves partial periods empty and preserves zero without fabricating daily values',()=>{
  const data={...d,monthly:{'2025-12':0,'2026-12':1000},sales30:23}
  expect(timeline(data,true)[0]).toEqual({key:'2025-12',value:0})
  expect(timeline(data,true).at(-1)?.key).toBe('2026-11')
  expect(timeline(data,false).every(p=>p.value==null)).toBe(true)
  expect(seasonality(data)).toBeUndefined()
  const monthly=Object.fromEntries(timeline(d,true).map((p,i)=>[p.key,i===0?24:0]))
  expect(seasonality({...d,monthly})).toMatchObject({mean:2,peak:24,peakMonth:'12月',peakTotal:24})
 })
 it('keeps the public lower bound separate and does not pass observed keywords to the AI tab',async()=>{
  const w=mount(CandidateDemand,{props:{data:{...d,keywords:[{term:'demo term',searches30:0,organic:2}]}}})
  expect(w.get('.demand-metrics').text()).not.toContain('50+')
  expect(w.get('.word').text()).toContain('demo term')
  await w.get('button.ai').trigger('click')
  expect(w.text()).not.toContain('demo term')
  w.unmount()
 })
 it('checks only the supplied token, clears it on submit and never requests a grant',async()=>{
  let finish!:()=>void
  const use=vi.spyOn(oalurApi,'useToken').mockImplementation(()=>new Promise<void>(resolve=>{finish=resolve}))
  const issue=vi.spyOn(oalurApi,'authorize').mockResolvedValue(undefined)
  const w=mount(OalurAccount,{props:{status},global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
  const token=crypto.randomUUID()
  await w.get('input[type=password]').setValue(token)
  await w.get('.ui-button-primary').trigger('click')
  expect(w.get('[role=status]').text()).toContain('查询额度')
  expect(w.get('.ui-button-primary').attributes('disabled')).toBeDefined()
  expect(w.get<HTMLInputElement>('input[type=password]').element.value).toBe('')
  expect(w.text()).not.toContain(token)
  expect(use).toHaveBeenCalledWith(token,5)
  expect(issue).not.toHaveBeenCalled()
  finish();await flushPromises()
  expect(w.emitted('verified')).toHaveLength(1)
  use.mockRestore();issue.mockRestore();w.unmount()
 })
 it('requires deliberate application confirmation and clears secrets when switching',async()=>{
  const grant=vi.spyOn(oalurApi,'authorize').mockRejectedValueOnce(new Error('获取访问令牌 · HTTP 403 · 请核对接口权限'))
  const w=mount(OalurAccount,{props:{status},global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
  await w.get('input[type=password]').setValue(crypto.randomUUID())
  await w.get('.switch').trigger('click')
  expect(w.get<HTMLInputElement>('input[type=password]').element.value).toBe('')
  await w.get('input[placeholder="请输入 AppID"]').setValue('demo-app')
  await w.get('input[type=password]').setValue(crypto.randomUUID())
  await w.get('.ui-button-primary').trigger('click')
  expect(grant).not.toHaveBeenCalled()
  await w.get('input[type=checkbox]').setValue(true)
  await w.get('.ui-button-primary').trigger('click');await flushPromises()
  expect(grant).toHaveBeenCalledTimes(1)
  expect(w.text()).toContain('2 / 6')
  expect(w.get('[role=alert]').text()).toContain('HTTP 403')
  expect(w.get<HTMLInputElement>('input[type=password]').element.value).toBe('')
  expect(w.emitted('verified')).toBeUndefined()
  grant.mockRestore();w.unmount()
 })
 it('shows the precise sanitized detail, preserves the old run and confirms even retries',async()=>{
  const detail='商品详情 · HTTP 200 · 业务码 50535 · 鸥鹭判定请求参数错误'
  const state:OalurStatus={...status,connection:'TOKEN_REQUIRED',accessKind:null,run:{...status.run!,state:'ERROR',detail:'鸥鹭 API 暂时无法访问，请检查网络后重试'}}
  const read=vi.spyOn(oalurApi,'status').mockResolvedValue(state)
  const items=vi.spyOn(oalurApi,'items').mockResolvedValue({items:[],total:6,candidateCount:3})
  const sync=vi.spyOn(oalurApi,'start').mockResolvedValue(undefined)
  const w=mount(OalurSyncView,{global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
  await flushPromises()
  expect(w.text()).toContain('旧版未记录接口错误码')
  expect(w.text()).toContain('使用原绑定')
  expect(w.text()).not.toContain('刷新额度')
  await w.get('button.start').trigger('click')
  expect(w.find('input[type=password]').exists()).toBe(false)
  const grant=vi.spyOn(oalurApi,'authorize').mockResolvedValue(undefined)
  expect(w.get('.ui-button-primary').attributes('disabled')).toBeDefined()
  await w.get('input[type=checkbox]').setValue(true)
  await w.get('.ui-button-primary').trigger('click');await flushPromises()
  expect(grant).toHaveBeenCalledWith(5,true,undefined)
  grant.mockRestore()
  expect(sync).not.toHaveBeenCalled()
  w.unmount()
  read.mockResolvedValue({...state,connection:'READY',run:{...state.run!,detail}})
  const v=mount(OalurSyncView,{global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
  await flushPromises()
  expect(v.text()).toContain(detail)
  await v.get('button.start').trigger('click')
  expect(sync).not.toHaveBeenCalled()
  expect(v.text()).toContain('仅重试未完成和失败的商品')
  await v.get('.ui-button-primary').trigger('click');await flushPromises()
  expect(sync).toHaveBeenCalledTimes(1)
  v.unmount();read.mockRestore();items.mockRestore();sync.mockRestore()
 })
 it('distinguishes partial data, quota, estimates and confirmation from actual requests',async()=>{
  const ready:OalurStatus={...status,connection:'READY',run:{...status.run!,done:6,sales:0,partial:6,state:'PARTIAL',detail:'未返回近 30 天销量'}}
  const read=vi.spyOn(oalurApi,'status').mockResolvedValue(ready)
  const items=vi.spyOn(oalurApi,'items').mockResolvedValue({items:[{asin:d.asin,title:'Demo',image:'',scope:3,state:'PARTIAL',data:d}],total:6,candidateCount:3})
  const sync=vi.spyOn(oalurApi,'start').mockResolvedValue(undefined)
  const w=mount(OalurSyncView,{global:{stubs:{AccessDialog:{template:'<section><slot/><slot name="footer"/></section>'}}}})
  await flushPromises()
  expect(w.text()).toContain('0 / 6')
  expect(w.text()).toContain('仅资料 6')
  expect(w.text()).toContain('缺少销量')
  await w.get('button.start').trigger('click')
  expect(w.text()).toContain('预计 9 次')
  expect(sync).not.toHaveBeenCalled()
  await w.get('.ui-button-primary').trigger('click');await flushPromises()
  expect(sync).toHaveBeenCalledTimes(1)
  w.unmount();read.mockRestore();items.mockRestore();sync.mockRestore()
 })
 it('shows all returned terms even without metrics and separates zero from missing',()=>{
  const keywords=Array.from({length:92},(_,i)=>i===0?{term:'without metrics'}:{term:'term '+i,avgDaily:0})
  const w=mount(CandidateDemand,{props:{data:{...d,channel:'API',keywords}}})
  expect(w.text()).toContain('关键词（92）')
  expect(w.findAll('.word')).toHaveLength(92)
  expect(w.findAll('.word')[0]!.findAll('span').map(cell=>cell.text())).toEqual(['without metrics','—','—','—'])
  expect(w.findAll('.word').at(-1)!.findAll('span').map(cell=>cell.text())).toEqual(['term 91','—','0','—'])
  w.unmount()
 })
 it('uses rolling observation dates and preserves the published keyword units',()=>{
  const data:OalurData={...d,channel:'API',daily:{[d.asOf]:0},keywords:[{term:'Demo',avgDaily:7,searchVolume:101,sponsored:2,cpc:1.3}]}
  expect(timeline(data,false).at(-1)?.value).toBe(0)
  const w=mount(CandidateDemand,{props:{data}})
  expect(w.text()).toContain('日均搜索')
  expect(w.text()).not.toContain('30 天搜索量')
  expect(w.get('.word').text()).toContain('101')
  expect(w.get('.word').text()).toContain('SP 广告位 2 · 建议 CPC $1.30')
  w.unmount()
 })
})
