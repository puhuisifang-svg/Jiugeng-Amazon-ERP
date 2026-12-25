import { vi } from 'vitest'
vi.mock('@/state/session', () => ({ session: { canAccess: () => true } }))
import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import ProductMonitorDetail from './ProductMonitorDetail.vue'
import MonitorImageGallery from './MonitorImageGallery.vue'
import type { MonitorTarget, MonitorSnapshot } from '@/api/monitoring'
const target:MonitorTarget={id:'synthetic',marketplace:'US',asin:'B0TEST0001',enabled:true,ownerId:null,ownerName:null,tags:[],remark:'Review packaging',version:0,fields:{title:'Synthetic product',price:19.99,currency:'USD',rating:'4.5 out of 5 stars',ratingCount:'100',smallCategoryRank:'#1 in Synthetic',largeCategoryRank:'#10 in Testing',dimensions:'12 x 10 inches',weight:'2 pounds',listedAt:'September 1, 2026',bullets:['First feature','Second feature']},source:'EXTERNAL:amazon-public-us',observedAt:'2026-10-27T12:00:00Z',lastStatus:'CHANGED',lastReason:null,lastAttemptAt:null,createdAt:'2026-10-20T12:00:00Z',followed:false}
const snapshot:MonitorSnapshot={id:'snapshot',targetId:'synthetic',requestId:'r',observedAt:'2026-10-27T12:00:00Z',recordedAt:'2026-10-27T12:01:00Z',source:'EXTERNAL:amazon-public-us',quality:'PARTIAL',decision:'CHANGED',reason:'Partial fields',fields:target.fields,changes:[{field:'price',before:10,after:19.99}]}
function open(extra={}){return mount(ProductMonitorDetail,{props:{target,history:[snapshot],historyPage:0,historyTotal:21,loading:false,busy:false,pending:false,collectionEnabled:true,collectionLabel:'已更新',...extra}})}
describe('product monitoring detail layout',()=>{
 it('exposes the complete gallery in overview and secondary-image history',async()=>{
  const images=['https://example.com/one.jpg','https://example.com/two.jpg','https://example.com/three.jpg']
  const multi={...target,fields:{...target.fields,imageUrl:images[0]!,imageUrls:images}}
  const w=mount(ProductMonitorDetail,{props:{target:multi,history:[{...snapshot,fields:multi.fields,changes:[{field:'imageUrls',before:[images[0]],after:images}]}],historyPage:0,historyTotal:1,loading:false,busy:false,pending:false,collectionEnabled:true,collectionLabel:'已更新'},global:{stubs:{MonitorImageGallery:true}}})
  expect(w.findAllComponents(MonitorImageGallery).filter(g=>g.props('expanded'))[0]!.props('images')).toEqual(images)
  await w.findAll('nav button').find(b=>b.text().startsWith('变化记录'))!.trigger('click')
  expect(w.findAllComponents(MonitorImageGallery).map(g=>g.props('images'))).toContainEqual(images)
  expect(w.text()).toContain('商品图片');w.unmount()
 })
 it('groups all observed fields, keeps unknowns explicit and exposes shared editors',async()=>{
  const w=open();expect(w.text()).toContain('#1 in Synthetic');expect(w.text()).toContain('#10 in Testing');expect(w.text()).toContain('2 pounds');expect(w.text()).toContain('September 1, 2026');expect(w.text()).toContain('未填写');expect(w.findAll('.pmd-bullets li')).toHaveLength(2)
  expect(w.get('a[href="https://www.amazon.com/dp/B0TEST0001"]').attributes('target')).toBe('_blank')
  await w.get('[aria-label="编辑产品备注"]').trigger('click');expect(w.emitted('edit')?.[0]?.[0]).toBe('remark')
  await w.get('[aria-label="编辑近30天销量"]').trigger('click');expect(w.emitted('edit')?.[1]?.[0]).toBe('sales30Days');w.unmount()
 })
 it('separates history, compares before/after values and keeps server pagination',async()=>{
  const w=open();expect(w.find('.pmd-history').exists()).toBe(false)
  await w.findAll('nav button').find(b=>b.text().startsWith('变化记录'))!.trigger('click')
  expect(w.text()).toContain('1 项变化 · 价格');expect(w.findAll('.pmd-comparison p').map(e=>e.text())).toEqual(['10','19.99']);expect(w.text()).toContain('查看本次观测字段')
  await w.get('[aria-label="下一页"]').trigger('click');expect(w.emitted('page')).toEqual([[2]])
  await w.setProps({loading:true});expect(w.get('[aria-label="下一页"]').attributes('disabled')).toBeDefined();w.unmount()
 })
 it('keeps the monitoring page focused on available evidence, even after local data refresh',async()=>{
  const market={asin:target.asin,site:'US' as const,channel:'API' as const,asOf:'2026-12-25',observedAt:'2026-12-25T00:00:00Z'}
  const w=open({market,reviewIndex:0,reviewCount:2})
  expect(w.find('.candidate-demand').exists()).toBe(false)
  expect(w.find('.pmd-overview').exists()).toBe(true)
  expect(w.get('[aria-label="上一款"]').attributes('disabled')).toBeDefined()
  await w.get('[aria-label="下一款"]').trigger('click')
  expect(w.emitted('move')).toEqual([[1]])
  await w.setProps({market:{...market,monthly:{'2024-12':50},daily:{'2025-10-01':30}}})
  expect(w.find('.candidate-demand').exists()).toBe(false)
  await w.setProps({market:{...market,keywords:[{term:'desk tray',searchVolume:52}]}})
  expect(w.get('.pmd-tabs button').text()).toBe('搜索关键词')
  expect(w.get('.candidate-demand').text()).toContain('desk tray')
  expect(w.find('.trend-slot').exists()).toBe(false)
  expect(w.find('.ai').exists()).toBe(false)
  await w.setProps({market:{...market,daily:{'2026-12-24':0}}})
  expect(w.get('.pmd-tabs button').text()).toBe('销量趋势')
  expect(w.get('.chart-line').text()).toContain('0 件')
  expect(w.find('.keyword-head').exists()).toBe(false)
  await w.findAll('.pmd-tabs button').find(b=>b.text()==='商品资料')!.trigger('click')
  await w.setProps({market:{...market,monthly:{'2026-11':230}}})
  expect(w.find('.pmd-overview').exists()).toBe(true)
  await w.get('.pmd-verdict summary').trigger('click')
  expect(w.text()).toContain('100 件')
  w.unmount()
 })
 it('shows running state and prevents duplicate updates, while paused target cannot collect',async()=>{
  const w=open({pending:true,collectionLabel:'采集中…'});expect(w.text()).toContain('采集中…');expect(w.findAll('button').find(b=>b.text()==='正在更新…')!.attributes('disabled')).toBeDefined()
  await w.setProps({pending:false,target:{...target,enabled:false}});expect(w.findAll('button').find(b=>b.text()==='立即更新')!.attributes('disabled')).toBeDefined();expect(w.findAll('button').find(b=>b.text()==='人工补录')!.attributes('disabled')).toBeDefined();w.unmount()
 })
})
