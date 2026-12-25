vi.mock('@/state/session',()=>({session:{canAccess:vi.fn(()=>true)}}))
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { apiRequest } from '@/api/client'
import WatchStoreDetail from './WatchStoreDetail.vue'
import { session } from '@/state/session'
import { monitoringApi } from '@/api/monitoring'
import type { WatchStoreDto, WatchEventDto } from '@/api/resources'
vi.mock('@/composables/useCollectionStatus',()=>({useCollectionStatus:()=>({state:()=>undefined,label:()=>'',pending:()=>false,collect:vi.fn(async()=>true),error:{value:''}})}))
vi.mock('@/api/client', () => ({ apiRequest: vi.fn(async () => ({ products: [], runs: [], automaticProducts: [{ asin: 'B000000001', title: 'Test product', firstAt: '2026-10-26T12:00:00Z', lastAt: '2026-10-26T12:00:00Z', missingCount: 0 }] })) }))
vi.mock('@/api/monitoring', () => ({ monitoringApi: { create: vi.fn(async () => [{ asin: 'B000000001', status: 'CREATED',id:'demo-monitor' }]) } }))
const store = { id: 'test-store', storeName: 'Test store', status: 'ACTIVE' } as WatchStoreDto
async function open(writable: boolean) {
  HTMLDialogElement.prototype.showModal = vi.fn()
  const wrapper = mount(WatchStoreDetail, { props: { store: undefined, writable }, global: { stubs: { RouterLink: RouterLinkStub } } })
  await wrapper.setProps({ store }); await flushPromises()
  return wrapper
}
afterEach(()=>vi.useRealTimers())
describe('store product monitoring', () => {
  it('shows unavailable event counts instead of zeros on failure and can retry',async()=>{
    vi.mocked(apiRequest).mockResolvedValueOnce({automaticProducts:[]}).mockRejectedValueOnce(new Error('记录读取失败')).mockResolvedValueOnce([])
    const w=await open(true)
    expect(w.findAll('.store-overview strong').map(node=>node.text())).toEqual(['0','—','—','—','—'])
    await w.findAll('button').find(b=>b.text()==='重试')!.trigger('click');await flushPromises()
    expect(w.findAll('.store-overview strong').every(n=>n.text()==='0')).toBe(true)
    w.unmount()
  })
  it('keeps watch write, collection and monitoring permissions separate',async()=>{
    vi.mocked(session.canAccess).mockImplementation(keys=>!!keys?.every(k=>['watch.read','watch.write'].includes(k)))
    try{
      const w=await open(true)
      expect(w.findAll('button').some(b=>b.text()==='加入候选池')).toBe(false)
      expect(w.get('.watch-row-actions button').attributes('disabled')).toBeDefined()
      await w.setProps({newProducts:[{asin:'B000000001',id:'sample',detectedAt:new Date().toISOString(),noveltyStatus:'PENDING'} as WatchEventDto]})
      await w.get('.watch-verify').trigger('click')
      expect(w.findAll('button').find(b=>b.text()==='补采日期')!.attributes('disabled')).toBeDefined()
      expect(w.findAll('button').find(b=>b.text()==='确认新品')!.attributes('disabled')).toBeUndefined()
      w.unmount()
    }finally{vi.mocked(session.canAccess).mockReturnValue(true)}
  })
  it('labels market data without changing a zero offer or losing the fallback image',async()=>{
    vi.mocked(apiRequest).mockResolvedValueOnce({automaticProducts:[{
      provider:'apify-amazon-us',asin:'B000000001',title:'Preserved title',price:0,priceType:'OFFER_FROM',rating:'4.1',
      imageUrl:'https://example.com/main.jpg',fallbackImageUrl:'https://example.com/fallback.jpg',
      oalurFields:['rating'],firstAt:'2026-10-26T12:00:00Z',lastAt:'2026-10-26T12:00:00Z',missingCount:0,
    },{asin:'B000000002',title:'Complete item',provider:'apify-amazon-us',ratingCount:0,missingCount:0,firstAt:'2026-10-26T12:00:00Z',lastAt:'2026-10-26T12:00:00Z'}]}).mockResolvedValueOnce([])
    const wrapper=await open(true)
    expect(wrapper.text()).toContain('Complete item')
    expect(wrapper.text()).toContain('尚无评分（0 人）')
    await wrapper.findAll('button').find(b=>b.text()==='只看鸥鹭补充（1）')!.trigger('click')
    expect(wrapper.text()).not.toContain('Complete item')
    expect(wrapper.text()).toContain('鸥鹭补充评分')
    await wrapper.findAll('button').find(b=>b.text()==='显示全部（2）')!.trigger('click')
    expect(wrapper.text()).toContain('Complete item')
    expect(wrapper.text()).toContain('US$ 0.00 起')
    expect(wrapper.getComponent({name:'ProductImagePreview'}).props('fallbackUrl')).toBe('https://example.com/fallback.jpg')
    wrapper.unmount()
  })
  it('focuses a recent store on the last seven days, preserving the early filter on search',async()=>{
    vi.useFakeTimers({toFake:['Date']});vi.setSystemTime(new Date('2026-12-25T12:00:00Z'))
    const detectedAt='2026-12-25T05:00:00Z'
    const recent={id:'r',asin:'B0TEST0001',detectedAt,noveltyStatus:'CANDIDATE',availableDate:'2026-12-20'}
    const older={...recent,id:'o',asin:'B0TEST0002',availableDate:'2026-11-20'}
    const pending={...recent,id:'p',asin:'B0TEST0003',noveltyStatus:'PENDING',availableDate:null}
    const records=[recent,older,pending]
    const automaticProducts=records.map(e=>({asin:e.asin,provider:'apify-amazon-us',title:'Tray '+e.id,firstAt:detectedAt,lastAt:detectedAt,missingCount:0}))
    vi.mocked(apiRequest).mockResolvedValueOnce({automaticProducts}).mockResolvedValueOnce(records)
    HTMLDialogElement.prototype.showModal=vi.fn()
    const w=mount(WatchStoreDetail,{props:{store,writable:true,initialTab:'recent'},global:{stubs:{RouterLink:RouterLinkStub}}})
    await flushPromises()
    expect(w.get('.store-detail-tabs [aria-pressed=true]').text()).toBe('上架记录')
    expect(w.get('.watch-period [aria-pressed=true]').text()).toBe('近7天')
    await w.get('[data-group=early]').trigger('click')
    expect(w.findAll('tbody tr')).toHaveLength(1)
    expect(w.get('.watch-signal').text()).toContain('优先跟踪')
    await w.get('[aria-label="选择 B0TEST0001"]').setValue(true)
    await w.get('.store-search input').setValue('Tray')
    expect(w.text()).toContain('已选 1 款')
    await w.get('.store-product-filters').trigger('submit')
    expect(w.findAll('tbody tr')).toHaveLength(1)
    expect(w.text()).not.toContain('已选 1 款')
    await w.get('[data-group=pending]').trigger('click')
    expect(w.get('tbody').text()).toContain(pending.asin)
    expect(w.findAll('tbody tr')).toHaveLength(1)
    w.unmount()
  })
  it('opens on first mount and only requests the selected store history',async()=>{
    HTMLDialogElement.prototype.showModal=vi.fn()
    vi.mocked(apiRequest).mockClear()
    const w=mount(WatchStoreDetail,{props:{store,writable:false,initialTab:'novelty'},global:{stubs:{RouterLink:RouterLinkStub}}})
    await flushPromises()
    expect(HTMLDialogElement.prototype.showModal).toHaveBeenCalledTimes(1)
    expect(vi.mocked(apiRequest).mock.calls.map(c=>c[0])).toEqual(['/v1/watch/stores/test-store','/v1/watch/stores/test-store/events'])
    w.unmount()
  })
  it('adds candidates through a separate action and reports duplicates',async()=>{
    const w=await open(true)
    vi.mocked(apiRequest).mockResolvedValueOnce({candidateId:'candidate',reused:true})
    await w.findAll('button').find(b=>b.text()==='加入候选池')!.trigger('click');await flushPromises()
    expect(apiRequest).toHaveBeenCalledWith('/v1/watch/stores/test-store/candidates',expect.objectContaining({method:'POST',body:JSON.stringify({asin:'B000000001'})}))
    expect(w.text()).toContain('已存在 1 个');w.unmount()
  })
  it('paginates beyond twenty products and labels offer prices and unobserved ratings', async () => {
    vi.mocked(apiRequest).mockResolvedValueOnce({products:[],runs:[],automaticProducts:Array.from({length:32},(_,i)=>({provider:'test',asin:`B0TEST${String(i).padStart(4,'0')}`,title:`Synthetic ${i}`,firstAt:'2026-10-26T12:00:00Z',lastAt:'2026-10-26T12:00:00Z',missingCount:0,price:12.99,priceType:'OFFER_FROM'}))})
    const wrapper=await open(true)
    expect(wrapper.text()).toContain('共 32 条');expect(wrapper.findAll('tbody tr')).toHaveLength(20)
    expect(wrapper.text()).toContain('US$ 12.99 起');expect(wrapper.text()).toContain('暂无公开评分')
    await wrapper.findAll('button').find(b=>b.attributes('aria-label')==='下一页')!.trigger('click')
    expect(wrapper.findAll('tbody tr')).toHaveLength(12);expect(wrapper.text()).toContain('Synthetic 31');wrapper.unmount()
  })
  it('renders only today event products with the same product table, including empty days', async () => {
    vi.useFakeTimers({toFake:['Date']});vi.setSystemTime(new Date('2026-10-27T16:00:00Z'))
    const wrapper = await open(true)
    await wrapper.setProps({newProducts:[{asin:'B000000002',title:'Today item',detectedAt:'2026-10-27T16:00:00Z'} as WatchEventDto]})
    expect(wrapper.text()).toContain('今日上架')
    expect(wrapper.text()).toContain('Today item')
    expect(wrapper.text()).not.toContain('Test product')
    expect(wrapper.find('table.mw-table').exists()).toBe(true)
    await wrapper.setProps({newProducts:[]})
    expect(wrapper.findAll('tbody input[type=checkbox]')).toHaveLength(0)
    wrapper.unmount()
  })
  it('clears selected products when filters or tabs change', async () => {
    const wrapper = await open(true)
    const batch = () => wrapper.findAll('button').find(b => b.text() === '批量添加产品监控')!
    await wrapper.get('input[aria-label="选择 B000000001"]').setValue(true)
    expect(batch().attributes('disabled')).toBeUndefined()
    await wrapper.get('input[aria-label="搜索标题或ASIN"]').setValue('not-matched')
    expect(batch().attributes('disabled')).toBeDefined()
    await wrapper.get('input[aria-label="搜索标题或ASIN"]').setValue('')
    await wrapper.get('input[aria-label="选择 B000000001"]').setValue(true)
    await wrapper.findAll('button').find(b => b.text() === '疑似下架产品')!.trigger('click')
    expect(batch().attributes('disabled')).toBeDefined()
    wrapper.unmount()
  })
  it('adds the chosen observed ASIN and keeps absent price unknown', async () => {
    const wrapper = await open(true)
    expect(wrapper.text()).not.toContain('US$ 0')
    await wrapper.findAll('button').find(b => b.text() === '添加产品监控')!.trigger('click')
    await flushPromises()
    expect(monitoringApi.create).toHaveBeenCalledWith(expect.objectContaining({ asins: ['B000000001'] }))
    expect(wrapper.text()).toContain('已添加 1 个')
    expect(wrapper.getComponent(RouterLinkStub).props('to')).toBe('/product-monitoring/demo-monitor')
    wrapper.unmount()
  })
  it('disables monitor mutations for a read-only user', async () => {
    const wrapper = await open(false)
    const buttons = wrapper.findAll('button').filter(b => b.text().includes('添加产品监控'))
    expect(buttons.length).toBeGreaterThan(0)
    expect(buttons.every(b => b.attributes('disabled') !== undefined)).toBe(true)
    wrapper.unmount()
  })
  it('shows four tabs and defaults new-product history to the Beijing current day',async()=>{
    vi.useFakeTimers({toFake:['Date']});vi.setSystemTime(new Date('2026-10-27T12:00:00Z'))
    vi.mocked(apiRequest).mockResolvedValueOnce({automaticProducts:[]}).mockResolvedValueOnce([
      {asin:'B000000001',title:'Today item',detectedAt:'2026-10-27T08:00:00Z'},
      {asin:'B000000002',title:'Yesterday item',detectedAt:'2026-10-26T15:59:00Z'}
    ])
    const w=await open(true);expect(w.findAll('.store-detail-tabs button').map(b=>b.text())).toEqual(['在线产品','疑似下架产品','上架记录','新品记录','店铺设置'])
    await w.findAll('.store-detail-tabs button').find(b=>b.text()==='上架记录')!.trigger('click')
    expect(w.text()).toContain('Today item');expect(w.text()).not.toContain('Yesterday item')
    await w.get('[aria-label="上架开始日期"]').setValue('2026-10-26');expect(w.text()).not.toContain('Yesterday item');await w.findAll('button').find(b=>b.text()==='搜索')!.trigger('click');expect(w.text()).toContain('Yesterday item');await w.get('[aria-label="搜索标题或ASIN"]').setValue('Today');expect(w.text()).toContain('Yesterday item');await w.findAll('button').find(b=>b.text()==='搜索')!.trigger('click');expect(w.text()).not.toContain('Yesterday item');expect(w.findAll('button').some(b=>b.text()==='今日上架')).toBe(false)
    await w.get('[aria-label="上架结束日期"]').setValue('2026-10-25');expect(w.text()).toContain('开始日期不能晚于结束日期');w.unmount()
  })

})
