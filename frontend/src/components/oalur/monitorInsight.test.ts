import {describe,expect,it} from 'vitest'
import type {MonitorTarget} from '@/api/monitoring'
import type {OalurData} from '@/api/oalur'
import {monitorMarket} from './monitorMarket'
import {monitorInsight} from './monitorInsight'

const observedAt='2026-12-25T00:00:00Z'
const old='2026-12-12T00:00:00Z'
const now=Date.parse(observedAt)+3600_000
const row:MonitorTarget={
  id:'one',asin:'B0TEST0001',marketplace:'US',enabled:true,ownerId:null,ownerName:null,
  tags:[],remark:'',version:2,fields:{rating:'4.2 out of 5 stars',ratingCount:'30',smallCategoryRank:'#42 in Example'},
  observedAt,source:'EXTERNAL:amazon-public-us',lastStatus:'CHANGED',lastReason:null,lastAttemptAt:null,createdAt:observedAt,followed:false,
}
const monthly={'2026-09':100,'2026-10':110,'2026-11':120}
function assess(product:Partial<OalurData>={},target:Partial<MonitorTarget>={}){
  return monitorInsight(monitorMarket({...row,...target},{asin:row.asin,site:'US',asOf:'2026-12-25',channel:'API',observedAt,sales30:100,...product}),now)
}
describe('monitoring opportunity screening',()=>{
  it('uses explicit demand and rating thresholds, independent of review count or ranking',()=>{
    expect(assess()).toMatchObject({tone:'lead',rank:'#42',sales:100,ratingText:'4.2'})
    expect(assess({sales30:99})).toMatchObject({tone:'watch'})
    expect(assess({reviewCount:200},{fields:{rating:'3.9',ratingCount:'29'}}).tone).toBe('watch')
    expect(assess({reviewCount:200},{fields:{rating:'4.2',ratingCount:'1,200 ratings'}}).tone).toBe('lead')
    expect(assess({},{fields:{rating:'4.3',ratingCount:'300'}}).tone).toBe('watch')
    expect(assess({},{fields:{rating:'—',ratingCount:'99'}}).tone).toBe('watch')
  })
  it('compares consecutive complete months and never fills gaps or reads partial current month',()=>{
    const target={fields:{}}
    expect(assess({monthly},target).tone).toBe('lead')
    expect(assess({monthly:{...monthly,'2026-11':119}},target).tone).toBe('watch')
    expect(assess({monthly:{'2026-08':30,'2026-09':50,'2026-11':85,'2026-12':125}},target).tone).toBe('watch')
    expect(assess({monthly,stale:['monthly']},target).tone).toBe('watch')
    expect(assess({monthly:{'2026-09':130,'2026-10':120,'2026-11':90}}).reason).toContain('回落')
  })
  it('keeps manual zero and does not use parent estimates or lower bounds as exact sales',()=>{
    expect(assess({sales30:220},{sales30Days:0})).toMatchObject({sales:0,manual:true,tone:'verify'})
    expect(assess({sales30:0})).toMatchObject({tone:'quiet',sales:0})
    expect(assess({channel:'WEB',monthly,purchases:'100+'})).toMatchObject({sales:undefined,tone:'verify'})
    expect(assess({channel:'WEB',sales30:12},{sales30Days:145})).toMatchObject({sales:145,manual:true,tone:'lead'})
    expect(assess({site:'US',asin:'B0TEST0002'}).sales).toBeUndefined()
    expect(assess({},{marketplace:'CA'}).sales).toBeUndefined()
  })
  it('rejects stale evidence field by field and respects original observations',()=>{
    expect(assess({stale:['sales30']})).toMatchObject({oldSales:true,tone:'verify'})
    expect(assess({fieldTimes:{sales30:old}}).tone).toBe('verify')
    expect(assess({stale:['rating'],rating:4.8}).tone).toBe('lead')
    expect(assess({rating:4, ratingCount:65,fieldTimes:{rating:old}},{fields:{}}).tone).toBe('verify')
    expect(assess({}, {observedAt:old}).tone).toBe('verify')
    expect(assess({monthly,stale:['keywords']},{fields:{}}).tone).toBe('lead')
    expect(assess({},{enabled:false}).tone).toBe('quiet')
    expect(assess({availability:'UNAVAILABLE'}).label).toBe('先核实')
    expect(assess({},{source:'SYNTHETIC'}).tone).toBe('quiet')
  })
})
