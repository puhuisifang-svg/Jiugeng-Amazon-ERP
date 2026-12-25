import {flushPromises,mount} from '@vue/test-utils'
import {beforeEach,describe,expect,it,vi} from 'vitest'
import type {Bundle} from '@/api/visualDevelopment'
import type {ProductDetailDto} from '@/api/domain'
import type {Library,LibraryFile} from '@/api/productLibrary'
import StyleTransfer from './StyleTransfer.vue'
import ProductLibrary from './ProductLibrary.vue'
import ListingEditor from './ListingEditor.vue'

const api=vi.hoisted(()=>({receipts:vi.fn(),read:vi.fn(),save:vi.fn(),create:vi.fn(),access:vi.fn(()=>true)}))
vi.mock('vue-router',()=>({onBeforeRouteLeave:vi.fn()}))
vi.mock('@/state/session',()=>({session:{canAccess:api.access}}))
vi.mock('@/api/domain',()=>({domainApi:{products:vi.fn()}}))
vi.mock('@/api/productLibrary',()=>({readLibrary:api.read,saveLibrary:api.save,libraryBlob:vi.fn(),downloadBlob:vi.fn(),uploadLibrary:vi.fn()}))
vi.mock('@/api/developmentHandover',()=>({getProductHandovers:api.receipts,createHandover:api.create}))
vi.mock('@/state/uiConfirmation',()=>({confirmAction:vi.fn(async()=>true)}))
vi.mock('@/components/SkuDocumentsPanel.vue',()=>({default:{template:'<div/>'}}))
vi.mock('@/directives/singleSelect',()=>({vSingleSelect:{}}))
const global={stubs:{AccessDialog:{template:'<div class="test-dialog"><slot/><slot name="footer"/></div>'},AuthenticatedCatalogImage:true,AssetArtwork:true,CodexTasks:true,RouterLink:true,DevelopmentImage:true}}
const product:ProductDetailDto={
 id:'product',productCode:'P',productName:'测试父体',nameZh:'测试父体',status:'ACTIVE',version:1,skuCount:2,supplierDetailsAvailable:false,
 variants:['black','grey'].map(id=>({id,skuCode:'test-'+id,variantName:id,status:'ACTIVE',attributes:[],materials:[],suppliers:[]})),
}
function picture(id:string,sku='black'):LibraryFile{
 return {id,name:id+'.png',kind:'产品图',version:1,group:id,media:'image/png',skus:[sku],at:'',size:400}
}
function data():Library{return {
 revision:7,events:[],document:{
 files:{old:picture('old'),next:picture('next'),grey:picture('grey','grey')},
 skus:{black:{listings:{US:{fields:{title:'Existing title'},complete:true,fileIds:['old'],mainId:'old'}}}},
 },
}}
beforeEach(()=>{
 vi.clearAllMocks();api.receipts.mockResolvedValue([]);api.read.mockResolvedValue(data());api.save.mockResolvedValue(data());api.access.mockReturnValue(true)
})
describe('product assets and handover',()=>{
 it('clears the previous SKU filter when opening another row in a cached library',async()=>{
  const lib=data()
  lib.document.files!.next!.kind='设计图'
  api.read.mockResolvedValue(lib)
  const w=mount(ProductLibrary,{props:{product,initialSku:'black'},global})
  await flushPromises()
  await w.get('.galleryhead select').setValue('设计图')
  expect(w.get('.galleryhead').text()).toContain('test-black')
  await w.setProps({initialSku:'test-grey'})
  await flushPromises()
  expect(w.get('.galleryhead').text()).toContain('test-grey')
  expect(w.find('.galleryhead select').exists()).toBe(false)
  expect(w.text()).toContain('grey.png')
  expect(api.read).toHaveBeenCalledTimes(1)
  w.unmount()
 })
 it('imports only an empty market from the selected receipt and leaves the ERP cover alone',async()=>{
  api.receipts.mockResolvedValue([{id:'r-black',skuId:'black',includeListing:false}])
  const w=mount(ProductLibrary,{props:{product,initialSku:'black'},global})
  await flushPromises()
  await w.findAll('.subbar button').find(b=>b.text()==='亚马逊上架')!.trigger('click')
  await flushPromises()
  expect(w.text()).not.toContain('从开发资料带入草稿')
  await w.get('select[aria-label="站点"]').setValue('DE')
  await flushPromises()
  const updated=data()
  updated.document.skus!.black!.listings!.DE={fields:{title:'补带的德国站草稿'},complete:false,fileIds:[],mainId:''}
  api.save.mockResolvedValueOnce(updated)
  await w.findAll('button').find(b=>b.text()==='从开发资料带入草稿')!.trigger('click')
  await flushPromises()
  expect(api.save).toHaveBeenCalledWith('product','black',7,'IMPORT_LISTING',{handoverId:'r-black',market:'DE'})
  expect(w.text()).not.toContain('从开发资料带入草稿')
  expect(w.emitted('cover')).toBeUndefined()
  w.unmount()
 })
 it('confirms a site image as a draft without mutating the ERP cover or replacing the title',async()=>{
  const w=mount(ProductLibrary,{props:{product,initialSku:'black'},global})
  await flushPromises()
  expect(w.findAll('.pictures .tile')).toHaveLength(2)
  await w.findAll('.pictures .tile')[1]!.trigger('click')
  await w.findAll('button').find(b=>b.text()==='设为美国站主图')!.trigger('click')
  expect(api.save).not.toHaveBeenCalled()
  expect(w.get('.test-dialog').text()).toContain('当前已定稿')
  await w.findAll('button').find(b=>b.text()==='确认更换美国站主图')!.trigger('click')
  await flushPromises()
  expect(api.save).toHaveBeenCalledWith('product','black',7,'LISTING',{market:'US',mainId:'next',fileIds:['next','old'],fields:{title:'Existing title'},checked:false,complete:false})
  expect(w.emitted('cover')).toBeUndefined()
  w.unmount()
 })
 it('does not commit a rearrangement until the user confirms and keeps sibling assets out of the order',async()=>{
  const w=mount(ProductLibrary,{props:{product,initialSku:'black'},global})
  await flushPromises()
  await w.findAll('button').find(b=>b.text()==='排序与下载')!.trigger('click')
  await w.findAll('.batch .tile')[1]!.trigger('click')
  await w.findAll('button').find(b=>b.text().includes('左移'))!.trigger('click')
  expect(api.save).not.toHaveBeenCalled()
  await w.findAll('button').find(b=>b.text()==='保存顺序')!.trigger('click')
  await flushPromises()
  expect(api.save).toHaveBeenCalledWith('product','black',7,'ORDER',{ids:['next','old']})
  w.unmount()
 })
 it('allows browsing only when the product is read-only',async()=>{
  api.access.mockReturnValue(false)
  const w=mount(ProductLibrary,{props:{product,initialSku:'grey'},global})
  await flushPromises()
  expect(w.get('.pictures').text()).toContain('grey.png')
  expect(w.text()).not.toContain('添加图片')
  expect(w.text()).not.toContain('设为 ERP')
  w.unmount()
 })
 it('separates a finalized site from an editable market and requires all content before confirmation',async()=>{
  const w=mount(ListingEditor,{props:{projectId:'sku:product',styleId:'black',site:'US',context:'',list:data().document.skus!.black!.listings!,history:{},media:[picture('old')],busy:false,writable:true,canFinalize:true},global})
  expect(w.text()).toContain('已定稿')
  expect(w.text()).not.toContain('保存草稿')
  await w.get('select').setValue('DE')
  await flushPromises()
  expect(w.emitted('site')).toEqual([['DE']])
  await w.findAll('button').find(b=>b.text()==='核对定稿')!.trigger('click')
  expect(w.get('.test-dialog').text()).toContain('站点主图')
  expect(w.findAll('button').find(b=>b.text()==='确认定稿')!.attributes('disabled')).toBeDefined()
  w.unmount()
 })
 it('reviews the actual sample drawing even if a newer sibling design exists, then retries with the same request ID',async()=>{
  const styles=[{id:'black',name:'黑色'},{id:'grey',name:'灰色'}]
  const bundle:Bundle={
   owner:'Demo',project:{id:'p',title:'测试项目',ownerId:'u',state:'ACTIVE',stage:'HANDOVER',revision:12,updatedAt:'',document:{styles,requirements:[],specifications:[],finalSamples:{black:'s1'}}},
   readiness:[],records:[
    {id:'d2',kind:'DESIGN',state:'CONFIRMED',sequence:2,createdAt:'',document:{styles:[styles[1]!],previewIds:['other']}},
    {id:'d1',kind:'DESIGN',state:'HISTORICAL',sequence:1,createdAt:'',document:{styles,previewIds:['drawing'],dimensionIds:['drawing']}},
    {id:'s1',kind:'SAMPLE',state:'REVIEWED',sequence:3,createdAt:'',document:{round:1,designId:'d1',results:[{styleId:'black',photoIds:['photo'],conclusion:'PASS',evidence:'OK',reason:'',final:true}]}},
   ],files:['drawing','photo','other'].map(id=>({id,category:id==='photo'?'SAMPLE':'DESIGN',name:id+'.png',styleId:id==='other'?'grey':'black',mediaType:'image/png',sizeBytes:300,sortOrder:0,sha256:''})),
  }
  api.create.mockRejectedValue(new Error('保存失败，请重试'))
  const w=mount(StyleTransfer,{props:{bundle,rows:[],styleId:'black',writable:true},global})
  expect(w.text()).toContain('第 1 轮')
  expect(w.text()).toContain('drawing.png');expect(w.text()).not.toContain('other.png')
  await w.get('.strip .tile').trigger('click')
  expect(w.get('.bigimg development-image-stub').attributes('file')).toBe('drawing')
  expect(w.text()).toContain('ERP 识别图 · photo.png')
  await w.findAll('button').find(b=>b.text().includes('选择封面'))!.trigger('click')
  await w.get('.cover-gallery .tile').trigger('click')
  expect(w.text()).toContain('ERP 识别图 · drawing.png')
  await w.findAll('button').find(b=>b.text().includes('选择封面'))!.trigger('click')
  await w.findAll('.cover-gallery .tile')[1]!.trigger('click')
  await w.findAll('button').find(b=>b.text().includes('核对交接'))!.trigger('click')
  expect(api.create).not.toHaveBeenCalled()
  const confirm=w.findAll('button').find(b=>b.text()==='确认建档并交接')!
  await confirm.trigger('click');await flushPromises()
  expect(w.get('.test-dialog').text()).toContain('保存失败，请重试')
  await confirm.trigger('click');await flushPromises()
  expect(api.create.mock.calls[0]?.[1]).toMatchObject({styleId:'black',sampleId:'s1',designId:'d1',mainFileId:'photo',locationCode:''})
  expect(api.create.mock.calls[1]?.[1].requestId).toBe(api.create.mock.calls[0]?.[1].requestId)
  w.unmount()
 })
})
