import { defineComponent, ref } from 'vue'
import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { apiRequest } from '@/api/client'
import { useCollectionStatus, type CollectionState } from './useCollectionStatus'
vi.mock('@/config/runtime', () => ({ runtimeConfig: { authMode: 'password' } }))
vi.mock('@/api/client', () => ({ apiRequest: vi.fn() }))
let next: CollectionState[], status: ReturnType<typeof useCollectionStatus>
const completed = vi.fn(), updated = vi.fn()
function row(targetId='s1', state='SUCCEEDED', createdAt='old'): CollectionState { return { targetId, status:state, createdAt, reason:null } }
async function setup(kind: 'PRODUCT' | 'STORE' = 'STORE', scope = () => ['s1','s2']) {
 const wrapper=mount(defineComponent({setup(){status=useCollectionStatus(kind,updated,completed,scope);return()=>null}}))
 await flushPromises();return wrapper
}
beforeEach(()=>{vi.useFakeTimers();vi.clearAllMocks();next=[row()];vi.mocked(apiRequest).mockImplementation(async(path)=>path==='/v1/collection/status'?{sources:[{provider:'amazon-public-us',approved:true,kinds:['PRODUCT']},{provider:'oalur-us',approved:true,kinds:['STORE']}]}:path.includes('/targets')?next:undefined)})
afterEach(()=>vi.useRealTimers())
describe('manual collection feedback',()=>{
 it('recognizes Apify and distinguishes budget protection from collection errors',async()=>{
  vi.mocked(apiRequest).mockImplementation(async(path)=>path==='/v1/collection/status'?{sources:[{provider:'apify-amazon-us',approved:true,kinds:['PRODUCT']}]}:next)
  next=[{...row('s1','FAILED','new'),reason:'Apify今日采集额度已达到保护上限，请调整额度或明日重试'}]
  const w=await setup('PRODUCT');expect(status.enabled.value).toBe(true);expect(status.label('s1')).toBe('今日预算已预留完')
  next=[{...row('s1','RETRY','new'),reason:'Apify正在采集'}];await status.refresh();expect(status.label('s1')).toBe('采集中…');expect(status.pending('s1')).toBe(true);w.unmount()
 })
 it('keeps historical provenance readable but does not authorize Apify for stores',async()=>{
  vi.mocked(apiRequest).mockImplementation(async path=>path==='/v1/collection/status'?{sources:[{provider:'apify-amazon-us',approved:true,kinds:['PRODUCT','STORE']}]}:next)
  next=[{...row('s1','PARTIAL'),reason:'鸥鹭补查匹配 2 件购物车商品，非全店清单。Apify连接失败'}]
  const w=await setup();expect(status.enabled.value).toBe(false);expect(status.label('s1')).toBe('鸥鹭补查')
  next=[{...row('s1','SUCCEEDED','new'),reason:'鸥鹭补充 11 件'}];await status.refresh()
  expect(status.label('s1')).toBe('已更新 · 鸥鹭补充');w.unmount()
 })
 it('does not advertise Apify when the backend only approves products',async()=>{
  vi.mocked(apiRequest).mockImplementation(async path=>path==='/v1/collection/status'?{sources:[{provider:'apify-amazon-us',approved:true,kinds:['PRODUCT']}]}:[])
  const w=await setup();expect(status.enabled.value).toBe(false);w.unmount()
 })
 it('keeps queued feedback over the previous completion and prevents duplicate submissions',async()=>{
  const w=await setup();await status.collect('s1')
  expect(status.label('s1')).toBe('排队中…');expect(status.pending('s1')).toBe(true)
  await status.collect('s1');expect(vi.mocked(apiRequest).mock.calls.filter(c=>c[1]?.method==='POST')).toHaveLength(1)
  expect(completed).not.toHaveBeenCalled()
  next=[row('s1','RUNNING','new')];await status.refresh();expect(status.label('s1')).toBe('采集中…')
  next=[row('s1','SUCCEEDED','new')];await status.refresh();expect(status.pending('s1')).toBe(false)
  expect(completed).toHaveBeenCalledExactlyOnceWith('s1',next[0]);await status.refresh();expect(completed).toHaveBeenCalledTimes(1);w.unmount()
 })
 it('reports a fast completion without requiring an intermediate running poll',async()=>{
  const w=await setup();await status.collect('s1');next=[row('s1','PARTIAL','new')];await status.refresh()
  expect(completed).toHaveBeenCalledWith('s1',next[0]);w.unmount()
 })
 it('tracks different stores independently and retains failure reasons',async()=>{
  const w=await setup();await status.collect('s1');await status.collect('s2')
  next=[{...row('s1','FAILED','new'),reason:'网络失败'},row('s2','RUNNING','new')];await status.refresh()
  expect(status.pending('s1')).toBe(false);expect(status.pending('s2')).toBe(true)
  expect(completed).toHaveBeenCalledWith('s1',expect.objectContaining({reason:'网络失败'}));w.unmount()
 })
 it('keeps the current request pending when status polling fails',async()=>{
  const w=await setup();await status.collect('s1');vi.mocked(apiRequest).mockRejectedValueOnce(new Error('状态连接中断'))
  await status.refresh();expect(status.error.value).toBe('状态连接中断');expect(status.pending('s1')).toBe(true);expect(completed).not.toHaveBeenCalled();w.unmount()
 })
 it('releases submit failures and permits retry',async()=>{
  const w=await setup();vi.mocked(apiRequest).mockRejectedValueOnce(new Error('排队失败'))
  expect(await status.collect('s1')).toBe(false);expect(status.error.value).toBe('排队失败');expect(status.pending('s1')).toBe(false)
  expect(await status.collect('s1')).toBe(true);w.unmount()
 })
 it('does not claim success when no new job starts; continues polling after two minutes',async()=>{
  const w=await setup();await status.collect('s1');await vi.advanceTimersByTimeAsync(125000)
  expect(status.label('s1')).toBe('尚未确认启动');expect(status.pending('s1')).toBe(false);expect(completed).not.toHaveBeenCalled()
  next=[row('s1','SUCCEEDED','new')];await status.refresh();expect(completed).toHaveBeenCalledTimes(1);w.unmount()
 })
})

describe('scoped collection polling', () => {
 it('starts with a baseline, keeps omitted rows and batches only the visible ids', async () => {
  const ids = ref(Array.from({length:101}, (_,i) => 'id'+i))
  const queries: URLSearchParams[] = []
  let job = 'a'
  vi.mocked(apiRequest).mockImplementation(async path => {
   if(path==='/v1/collection/status')return {sources:[]}
   const search = new URL(path, 'https://example.test').searchParams
   queries.push(search)
   const known = search.get('known')?.split(',') ?? []
   return search.get('ids')!.split(',').flatMap(id =>
    known.includes(job+id+':SUCCEEDED') ? [] : [{...row(id), jobId:job+id}])
  })
  const w = await setup('STORE', () => ids.value)
  try {
   await flushPromises()
   expect(queries.map(q => q.get('ids')?.split(',').length)).toEqual([50,50,1])
   expect(updated).not.toHaveBeenCalled()
   await status.refresh()
   expect(queries[3]?.get('known')).toContain('aid0:SUCCEEDED')
   expect(status.label('id0')).toBe('已更新')
   expect(updated).not.toHaveBeenCalled()
   job = 'b'
   await status.refresh()
   expect(updated).toHaveBeenCalledTimes(1)
   ids.value = []
   await flushPromises()
   expect(status.state('id0')).toBeUndefined()
   expect(queries).toHaveLength(9)
  } finally { w.unmount() }
 })
 it('pauses in the background and follows a manual job across pages, even with identical timestamps', async () => {
  const hidden = vi.spyOn(document, 'hidden', 'get').mockReturnValue(false)
  const ids = ref(['s1'])
  next = [{...row(),jobId:'a'}]
  const w = await setup('STORE', () => ids.value)
  try {
   await flushPromises()
   await status.collect('s1')
   ids.value = ['s2']
   await flushPromises()
   const calls = vi.mocked(apiRequest).mock.calls
   expect(calls.at(-1)?.[0]).toContain('ids=s2%2Cs1')
   const previous = calls.length
   hidden.mockReturnValue(true)
   document.dispatchEvent(new Event('visibilitychange'))
   await vi.advanceTimersByTimeAsync(65000)
   expect(calls.length).toBe(previous)
   next = [{...row(),jobId:'b'}]
   hidden.mockReturnValue(false)
   document.dispatchEvent(new Event('visibilitychange'))
   await flushPromises()
   expect(completed).toHaveBeenCalledExactlyOnceWith('s1',next[0])
   expect(updated).toHaveBeenCalledTimes(1)
  } finally { w.unmount(); hidden.mockRestore() }
 })
 it('does not let slow source discovery or an obsolete response block the current page', async () => {
  const ids = ref(['s1'])
  let resolveSource!: (data: {sources: []}) => void
  let resolveOld!: (data: CollectionState[]) => void
  const source = new Promise<{sources: []}>(resolve => { resolveSource = resolve })
  vi.mocked(apiRequest).mockImplementation(async path => path.includes('/status') ? source : next)
  const w = await setup('PRODUCT', () => ids.value)
  try {
   expect(status.label('s1')).toBe('已更新')
   vi.mocked(apiRequest).mockImplementationOnce(() => new Promise<CollectionState[]>(resolve => { resolveOld = resolve }))
   const old = status.refresh()
   ids.value = ['s2']
   next = [row('s2')]
   await flushPromises()
   resolveOld([row('s1','SUCCEEDED','new')])
   await old
   expect(status.state('s1')).toBeUndefined()
   expect(status.label('s2')).toBe('已更新')
   expect(updated).not.toHaveBeenCalled()
  } finally { resolveSource({sources:[]}); w.unmount() }
 })
 it('does not lose a fast completion returned before the enqueue response', async () => {
  next = [{...row(),jobId:'old'}]
  const w = await setup()
  let finish!: () => void
  vi.mocked(apiRequest).mockImplementationOnce(() => new Promise<void>(resolve => { finish = resolve }))
  const submitting = status.collect('s1')
  next = [{...row(),jobId:'new'}]
  await status.refresh()
  expect(completed).not.toHaveBeenCalled()
  finish()
  await submitting
  await status.refresh()
  expect(completed).toHaveBeenCalledExactlyOnceWith('s1',next[0])
  expect(updated).toHaveBeenCalledTimes(1)
  w.unmount()
 })
})
