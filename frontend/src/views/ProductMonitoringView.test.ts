import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import { monitoringApi, type MonitorTarget } from '@/api/monitoring'
import {monitorMarket} from '@/components/oalur/monitorMarket'
import {oalurApi} from '@/api/oalur'
import {session} from '@/state/session'
const createCandidate=vi.hoisted(()=>vi.fn())
vi.mock('@/api/launch',async original=>({...await original<typeof import('@/api/launch')>(),launchApi:()=>({create:createCandidate})}))
import ProductMonitoringView from './ProductMonitoringView.vue'

vi.mock('@/state/session', () => ({ session: { canAccess: () => true, user: { value: null } } }))
vi.mock('@/api/monitoring', () => ({ monitoringApi: { list: vi.fn(), preferences: vi.fn(), create: vi.fn(), detail: vi.fn(), batch: vi.fn(), history: vi.fn(), snapshot: vi.fn(), follow: vi.fn(), columns: vi.fn() } }))
const row: MonitorTarget = { id: 'one', marketplace: 'US', asin: 'B0TEST0001', enabled: true, ownerId: null, ownerName: null, tags: [], remark: '', version: 0, fields: {}, source: null, observedAt: null, lastStatus: 'PENDING', lastReason: null, lastAttemptAt: null, createdAt: '2026-01-01T00:00:00Z', followed: false }
const mounted: ReturnType<typeof mount>[] = []
beforeEach(() => {
  vi.resetAllMocks()
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', '') }
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open') }
  vi.mocked(monitoringApi.list).mockResolvedValue({ items: [row], total: 40, activeCount: 1, limit: 1000 })
  vi.mocked(monitoringApi.preferences).mockResolvedValue({ columns: ['price', 'source'], followed: [] })
  vi.mocked(monitoringApi.history).mockResolvedValue({ items: [], total: 0, activeCount: 0, limit: 0 })
  vi.mocked(monitoringApi.detail).mockResolvedValue({ target: row, snapshots: [] })
})
afterEach(() => mounted.splice(0).forEach(w => w.unmount()))
async function setup(path = '/product-monitoring') {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/product-monitoring/:id?', component: ProductMonitoringView }] })
  await router.push(path); await router.isReady()
  const wrapper = mount(ProductMonitoringView, { global: { plugins: [router] } }); mounted.push(wrapper); await flushPromises(); return wrapper
}
describe('product monitoring workflow', () => {
  it('uses Oalur for invalid covers and empty points, preserving valid galleries and other sites',()=>{
    const market={asin:row.asin,site:'US' as const,availability:'AVAILABLE' as const,imageUrl:'https://m.media-amazon.com/images/I/demo.jpg',bullets:['demo'],asOf:'2026-12-22',observedAt:'2026-12-23T01:00:00Z'}
    const target={...row,enabled:true,fields:{imageUrl:'—',bullets:[]}}
    expect(monitorMarket(target,market).fields).toMatchObject({imageUrl:market.imageUrl,bullets:market.bullets,availability:'AVAILABLE'})
    expect(monitorMarket({...target,fields:{availability:'UNAVAILABLE'}},market).fields.availability).toBe('UNAVAILABLE')
    expect(monitorMarket({...target,fields:{imageUrls:['https://example.invalid/gallery.jpg']}},market).added.has('imageUrl')).toBe(false)
    expect(monitorMarket({...target,marketplace:'CA'},market).added.size).toBe(0)
    expect(target.fields).toEqual({imageUrl:'—',bullets:[]})
  })
  it('shows missing facts in the list and direct detail while keeping zeros, manual sales and failed history',async()=>{
    const target={...row,lastStatus:'FAILED',lastReason:'上次采集失败',sales30Days:0,fields:{price:0,ratingCount:'0',brand:'—'}}
    const market={asin:row.asin,site:'US' as const,price:25,ratingCount:99,rating:4.8,subBsr:6,bsr:25,brand:'Demo',sales30:141,purchases:'50+',asOf:'2026-12-22',observedAt:'2026-12-23T01:00:00Z'}
    const fetch=vi.spyOn(oalurApi,'facts').mockResolvedValue({[row.asin]:market})
    try{
      vi.mocked(monitoringApi.list).mockResolvedValueOnce({items:[target],total:1,activeCount:1,limit:100})
      vi.mocked(monitoringApi.detail).mockResolvedValueOnce({target,snapshots:[]})
      const list=await setup()
      expect(list.text()).toContain('US$ 0.00')
      expect(list.text()).toContain('鸥鹭补充')
      expect(list.text()).toContain('#6')
      expect(list.text()).toContain('Demo')
      const detail=await setup('/product-monitoring/one')
      expect(detail.text()).toContain('上次采集失败')
      expect(detail.text()).toContain('父体近 30 天预估 141')
      expect(detail.text()).toContain('子体近月购买 50+')
      expect(detail.get('.pmd-metrics').text()).toContain('4.8')
      expect(detail.get('.pmd-metrics').text()).not.toContain('99')
      expect(detail.get('.pmd-metrics').text()).toContain('近30天销量0')
      expect(fetch).toHaveBeenCalledTimes(2)
      expect(target.fields).toEqual({price:0,ratingCount:'0',brand:'—'})
    }finally{fetch.mockRestore()}
  })
  it('orders this page locally without losing checks and returns to the server order',async()=>{
    const observedAt=new Date().toISOString()
    const second={...row,id:'two',asin:'B0TEST0002',observedAt,fields:{rating:'4.1',ratingCount:'130'}}
    vi.mocked(monitoringApi.list).mockResolvedValueOnce({items:[row,second],total:2,activeCount:2,limit:100})
    const facts=vi.spyOn(oalurApi,'facts').mockResolvedValue({[second.asin]:{site:'US',asin:second.asin,channel:'API',observedAt,asOf:'2026-12-25',sales30:105}})
    try{
      const w=await setup()
      await w.get('[aria-label="选择 B0TEST0001"]').setValue(true)
      await w.get('.radar-priority').trigger('click')
      expect(w.get('tbody tr').text()).toContain('B0TEST0002')
      expect(w.get('tbody tr').text()).toContain('优先跟进')
      await w.get('.radar-priority').trigger('click')
      expect(w.get('tbody tr').text()).toContain('B0TEST0001')
      expect(w.get<HTMLInputElement>('[aria-label="选择 B0TEST0001"]').element.checked).toBe(true)
      expect(monitoringApi.list).toHaveBeenCalledTimes(1)
      expect(facts).toHaveBeenCalledTimes(1)
    }finally{facts.mockRestore()}
  })
  it('reviews in visible order and keeps the scroll offsets when returning',async()=>{
    const second={...row,id:'two',asin:'B0TEST0002',observedAt:new Date().toISOString(),sales30Days:120,fields:{rating:'4',ratingCount:'40'}}
    vi.mocked(monitoringApi.list).mockResolvedValue({items:[row,second],total:2,activeCount:2,limit:100})
    vi.mocked(monitoringApi.detail).mockResolvedValueOnce({target:second,snapshots:[]})
    const facts=vi.spyOn(oalurApi,'facts').mockResolvedValue({})
    try{
      const w=await setup()
      await w.get('.radar-priority').trigger('click')
      const viewport=w.get('.table-viewport').element
      viewport.scrollTop=370
      viewport.scrollLeft=32
      await w.get('.radar-signal a').trigger('click')
      await flushPromises()
      expect(monitoringApi.detail).toHaveBeenLastCalledWith('two')
      await w.get('[aria-label="下一款"]').trigger('click')
      await flushPromises()
      expect(monitoringApi.detail).toHaveBeenLastCalledWith('one')
      await w.get('.pmd-back').trigger('click')
      await flushPromises()
      expect(w.get('tbody tr').text()).toContain(second.asin)
      expect(w.get('.table-viewport').element).toMatchObject({scrollTop:370,scrollLeft:32})
    }finally{facts.mockRestore()}
  })
  it('clears previously returned market values on a failed local read',async()=>{
    const target={...row,fields:{title:'Retained title'}}
    vi.mocked(monitoringApi.list).mockResolvedValue({items:[target],total:1,activeCount:1,limit:100})
    const facts=vi.spyOn(oalurApi,'facts').mockResolvedValueOnce({[row.asin]:{site:'US',asin:row.asin,channel:'API',observedAt:new Date().toISOString(),asOf:'2026-12-25',sales30:723}}).mockRejectedValueOnce(new Error('unavailable'))
    try{
      const w=await setup()
      expect(w.get('.radar-number').text()).toContain('723')
      await w.get('.monitor-filters').trigger('submit');await flushPromises()
      expect(w.text()).toContain('鸥鹭补充数据暂时无法读取')
      expect(w.get('.radar-number').text()).not.toContain('723')
      expect(w.text()).toContain('Retained title')
    }finally{facts.mockRestore()}
  })
  it('uses the existing monitor candidate contract from a single detail',async()=>{
    createCandidate.mockResolvedValue({id:'candidate-one'})
    const w=await setup('/product-monitoring/one')
    await w.get('.pmd-candidate').trigger('click');await flushPromises()
    expect(createCandidate).toHaveBeenCalledExactlyOnceWith(expect.objectContaining({type:'AMAZON',channel:'MONITOR',asinOrUrl:row.asin,requestId:expect.any(String)}))
    expect(w.get('.just-added a').attributes('href')).toBe('/selection/candidates/candidate-one')
    await w.get('.pmd-back').trigger('click');await flushPromises()
    expect(w.find('.radar-table').exists()).toBe(true)
    expect(w.find('.just-added').exists()).toBe(false)
  })
  it('keeps write, collect, candidate and remove actions hidden for readers including the empty state',async()=>{
    const permission=vi.spyOn(session,'canAccess').mockImplementation((p=[])=>p.every(key=>key==='monitoring.read'))
    try{
      const w=await setup('/product-monitoring/one')
      expect(w.find('.pmd-candidate,.pmd-update,.mw-remark-edit').exists()).toBe(false)
      vi.mocked(monitoringApi.list).mockResolvedValueOnce({items:[],total:0,activeCount:0,limit:1000})
      await w.get('.pmd-back').trigger('click');await flushPromises()
      expect(w.get('.monitor-empty').find('button').exists()).toBe(false)
      expect(w.find('.radar-create,.monitor-batch,.monitor-text-button').exists()).toBe(false)
    }finally{permission.mockRestore()}
  })
  it('shows honest source status and clears selection when paging', async () => {
    const w = await setup()
    expect(w.find('[title="亚马逊前台观测 · 每日更新"]').exists()).toBe(true)
    expect(w.text()).toContain('待首次观测')
    await w.get('[aria-label="选择 B0TEST0001"]').setValue(true)
    expect(w.text()).toContain('已选 1 条')
    await w.get('[aria-label="下一页"]').trigger('click'); await flushPromises()
    expect(w.text()).toContain('已选 0 条')
    expect(monitoringApi.list).toHaveBeenLastCalledWith(expect.objectContaining({ page: 1 }))
  })
  it('retains the same request key after an uncertain create failure', async () => {
    const w = await setup()
    await w.findAll('button').find(b => b.text().includes('添加监控'))!.trigger('click')
    await w.get('dialog textarea').setValue('b0test0001')
    vi.mocked(monitoringApi.create).mockRejectedValueOnce(new Error('网络中断'))
    await w.get('dialog form').trigger('submit'); await flushPromises()
    expect(w.get('dialog').text()).toContain('网络中断')
    const key = vi.mocked(monitoringApi.create).mock.calls[0]![0].requestId
    vi.mocked(monitoringApi.create).mockResolvedValue([{ asin: 'B0TEST0001', id: 'one', status: 'CREATED', message: '已添加' }])
    await w.get('dialog form').trigger('submit'); await flushPromises()
    expect(vi.mocked(monitoringApi.create).mock.calls[1]![0].requestId).toBe(key)
    expect(w.get('dialog').text()).toContain('已添加')
  })
  it('reports batch conflicts without pretending all rows succeeded', async () => {
    const w = await setup()
    await w.get('[aria-label="选择 B0TEST0001"]').setValue(true)
    vi.mocked(monitoringApi.batch).mockResolvedValue([{ asin: row.asin, id: row.id, status: 'CONFLICT', message: '记录已更新' }])
    await w.findAll('button').find(b => b.text() === '应用')!.trigger('click'); await flushPromises()
    expect(w.text()).toContain('已更新 0 条')
    expect(w.text()).toContain('记录已更新')
  })
  it('uses fixed identity columns and removes redundant list controls',async()=>{
    const w=await setup()
    expect(w.findAll('th').map(t=>t.text())).toContain('机会初筛')
    expect(w.findAll('th.fixed-title')).toHaveLength(1)
    await w.findAll('.radar-modes button')[1]!.trigger('click')
    const labels=w.findAll('th').map(t=>t.text())
    expect(labels).toHaveLength(19)
    expect(labels).toContain('近30天销量')
    expect(labels).toContain('产品尺寸&重量')
    expect(w.findAll('th.fixed-title')).toHaveLength(1)
    expect(monitoringApi.list).toHaveBeenCalledTimes(1)
    for(const label of ['刷新列表','更多','关注','取消关注'])expect(w.findAll('button').some(b=>b.text()===label)).toBe(false)
    const button=w.get('[aria-label="更新所选产品"]');expect(button.attributes('disabled')).toBeDefined();await w.get('[aria-label="选择 B0TEST0001"]').setValue(true);expect(button.classes()).toContain('mw-selected-update');expect(button.attributes('disabled')).toBeUndefined()
  })
  it('disables observation for a paused target and keeps history visible', async () => {
    vi.mocked(monitoringApi.detail).mockResolvedValue({ target: { ...row, enabled: false }, snapshots: [] })
    const w = await setup('/product-monitoring/one')
    expect(w.findAll('button').find(b => b.text() === '人工补录')!.attributes('disabled')).toBeDefined()
    await w.findAll('button').find(b=>b.text().startsWith('变化记录'))!.trigger('click')
    expect(w.text()).toContain('商品变化与历史快照')
    expect(w.text()).not.toContain('人员操作历史')
  })
  it('keeps explicit unknown fields in a submitted observation', async () => {
    const w = await setup('/product-monitoring/one')
    await w.findAll('button').find(b => b.text() === '人工补录')!.trigger('click')
    await w.get('#field-title').setValue('测试商品')
    vi.mocked(monitoringApi.snapshot).mockRejectedValue(new Error('校验失败'))
    await w.get('dialog form').trigger('submit'); await flushPromises()
    expect(monitoringApi.snapshot).toHaveBeenCalledWith('one', expect.objectContaining({ fields: { title: '测试商品', brand: null, imageUrl: null, bullets: null, price: null, currency: 'USD', availability: null } }))
    expect(w.get('dialog').text()).toContain('校验失败')
  })
})

describe('monitor controls',()=>{
  it('asks before stopping and does not change anything on cancellation',async()=>{
    const {settleConfirmation,uiConfirmation}=await import('@/state/uiConfirmation')
    const w=await setup();await w.get('[role="switch"]').trigger('click');expect(uiConfirmation.value?.message).toContain('是否停止监控');settleConfirmation(null);await flushPromises();expect(monitoringApi.batch).not.toHaveBeenCalled()
    await w.get('[role="switch"]').trigger('click');vi.mocked(monitoringApi.batch).mockResolvedValue([{asin:row.asin,id:row.id,status:'UPDATED',message:''}]);settleConfirmation('');await flushPromises();expect(monitoringApi.batch).toHaveBeenCalledWith([{id:row.id,version:0}],'PAUSE',[])
  })
})
