import {describe,expect,it} from 'vitest'
import type {WatchEventDto} from '@/api/resources'
import {discoveryIndex,discoverySignal,discoveryStart,lastSeen,type StoreProduct} from './watchDiscovery'

const now=Date.parse('2026-12-25T07:30:00Z')
const event:WatchEventDto={id:'one',asin:'B0TEST0001',storeName:'Demo',status:'OPEN',detectedAt:'2026-12-24T16:05:00Z',noveltyStatus:'CANDIDATE',availableDate:'2026-12-10'}
const product:StoreProduct={asin:event.asin,provider:'apify-amazon-us',title:'Sample',firstAt:event.detectedAt,lastAt:event.detectedAt,missingAt:null,missingCount:0}
const assess=(e:Partial<WatchEventDto>={},p:Partial<StoreProduct>={})=>discoverySignal({...event,...e},{...product,...p},now,true)

describe('store discovery signals',()=>{
 it('uses Beijing for event counts but the US site day for first availability',()=>{
  const idx=discoveryIndex([product],[event],now,true)
  expect(idx).toMatchObject({start:'2026-12-19',listed:1,novel:1,early:1,pending:0})
  expect(idx.signals.get(event)).toMatchObject({tone:'early',reason:'首次可用至今 14 天'})
  expect(assess({availableDate:'2026-12-09'}).tone).toBe('watch')
  expect(assess({availableDate:'2026-12-25'}).tone).not.toBe('early')
  expect(assess({availableDate:'2026-02-30'}).tone).not.toBe('early')
  expect(discoveryStart('2026-01-02',7)).toBe('2025-12-27')
 })
 it('respects manual decisions and never replaces the site date with a reference',()=>{
  expect(assess({noveltyStatus:'PENDING',availableDate:''},{oalurListedAt:'2026-12-22'}).tone).toBe('verify')
  expect(assess({noveltyOverride:'EXCLUDED'}).tone).toBe('quiet')
  expect(assess({noveltyStatus:'SUSPECTED'}).tone).toBe('watch')
  expect(assess({noveltyStatus:'PENDING',noveltyOverride:'CONFIRMED'}).tone).toBe('early')
  const events=['PENDING','OLD','SUSPECTED','EXCLUDED'].map((noveltyStatus,i)=>({...event,id:String(i),asin:String(i),noveltyStatus}))
  expect(discoveryIndex([],events,now,true)).toMatchObject({listed:4,novel:1,pending:1,early:0})
 })
 it('keeps a recent discovery when the immutable first observation is older than 48 hours',()=>{
  expect(assess({detectedAt:'2026-12-18T16:00:00Z'},{ratingCount:0,price:0}).tone).toBe('early')
  expect(assess({detectedAt:'2026-12-18T15:59:59Z'},{ratingCount:500}).tone).not.toBe('early')
  expect(assess({},{lastAt:'2026-12-23T07:29:59Z'}).tone).toBe('early')
  expect(assess({},{missingCount:2}).label).toBe('多次未见')
  expect(discoverySignal(event,undefined,now,true).tone).toBe('verify')
  expect(discoverySignal(event,product,now,false).tone).toBe('quiet')
  expect(discoverySignal(undefined,product,now,true).label).toBe('在册商品')
 })
 it('uses the latest observation across rows, independent of product order',()=>{
  expect(lastSeen([product,{...product,lastAt:new Date(now).toISOString()}])).toBe(now)
  expect(lastSeen([])).toBe(0)
 })
})
