import {expect,test} from '@playwright/test'

// All business data belongs to the browser fixture. No request reaches a live ERP account.
test('per-style acceptance opens the matching product library and keeps ERP and listing images separate',async({page},testInfo)=>{
 await page.setViewportSize({width:1366,height:820})
 const errors:string[]=[]
 page.on('pageerror',e=>errors.push(e.message))
 const user={id:'ui-fixture',loginName:'ui-fixture',displayName:'界面验收',role:'ADMIN',status:'ENABLED',mustChangePassword:false,capabilities:['products.read','products.write','development.read','development.write','development.review','samples.read','samples.write']}
 const styles=[{id:'a',name:'雾灰款 · 标准'},{id:'b',name:'炭黑款 · 加大'}]
 const project={id:'project-fixture',title:'折叠式围栏垫',revision:9,ownerId:user.id,state:'ACTIVE',stage:'SAMPLE',updatedAt:'2026-12-21T03:00:00Z',document:{styles,requirements:[],specifications:[],analysis:{confirmed:'yes'},styleDesignIds:{a:'design'},finalSamples:{a:'sample'},market:'US',goal:'调整四角固定带，收纳时可折叠。'}}
 const product={id:'product-fixture',productName:project.title,productCode:'DEMO-P',nameZh:project.title,status:'ACTIVE',version:1,skuCount:2,supplierDetailsAvailable:false,variants:styles.map(s=>({id:s.id,skuCode:'DEMO-'+s.id,variantName:s.name,status:'ACTIVE',version:1,suppliers:[],materials:[],imageAssetId:'fixture-image'}))}
 const receipt={id:'transfer',projectId:project.id,styleId:'a',productId:product.id,styleName:styles[0]!.name,skuId:'a',skuName:styles[0]!.name,skuCode:'DEMO-a',productName:project.title,designId:'design',designVersion:2,sampleId:'sample',sampleRound:1,photoIds:['photo'],dimensionFileIds:['plan'],mainFileId:'photo',sampleImageId:'fixture-image',locationCode:'A-02',sampleLocationId:'fixture-location',includeDesign:true,includeListing:true,createdAt:project.updatedAt}
 const files=[
  {id:'photo',name:'验收实拍.png',mediaType:'image/png',sizeBytes:240,category:'SAMPLE',styleId:'a'},
  {id:'plan',name:'定样尺寸图.png',mediaType:'image/png',sizeBytes:220,category:'DESIGN',styleId:''},
  {id:'listing',name:'美国站图片.png',mediaType:'image/png',sizeBytes:260,category:'PRODUCT',styleId:'a'},
 ]
 const listing={fields:{title:'Synthetic sample title'},mainId:'listing',fileIds:['listing'],complete:false}
 const libraryFiles=Object.fromEntries(files.map(f=>[f.id,{
   id:f.id,media:f.mediaType,name:f.name,kind:f.id==='photo'?'实拍':f.id==='plan'?'尺寸图':'产品图',
   version:2,group:f.id,at:project.updatedAt,skus:['a'],size:f.sizeBytes,project:project.id,
 }]))
 const bundle={project,owner:'界面验收',files,readiness:['炭黑款待打样'],records:[
  {id:'design',kind:'DESIGN',sequence:2,state:'CONFIRMED',document:{styles,previewIds:['plan'],dimensionIds:['plan'],requirements:[{id:'seam',name:'检查固定带'}]}},
  {id:'sample',kind:'SAMPLE',sequence:1,state:'REVIEWED',document:{factoryOrder:true,styleId:'a',styleName:styles[0]!.name,round:1,designVersion:2,designId:'design',previewIds:['plan'],results:[{styleId:'a',photoIds:['photo'],conclusion:'PASS',final:true}]}},
  {id:'listing-draft',kind:'LISTING',sequence:1,state:'DRAFT',document:{styleId:'a',market:'US',...listing}},
 ]}
 const png=Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M/wHwAF/gL+4zxWPgAAAABJRU5ErkJggg==','base64')
 let transferred=false, transferCount=0
 await page.route('**/api/v1/**',route=>{
  const path=new URL(route.request().url()).pathname.replace('/api/v1','')
  const json=(data:unknown)=>route.fulfill({json:data})
  if(path==='/auth/me')return json(user)
  if(path==='/products/page')return json({items:[product],totalCount:1,matchingSkuCount:2,matchingVariantIds:['a','b'],balances:[],page:0,size:20})
  if(path==='/products')return json([product])
  if(path==='/development/projects/project-fixture')return json(bundle)
  if(path.endsWith('/employees'))return json([{id:user.id,name:user.displayName}])
  if(path.endsWith('/handovers')){
   if(route.request().method()==='POST'){
    expect(path).toBe('/development/projects/project-fixture/handovers')
    expect(route.request().postDataJSON()).toMatchObject({
      revision:project.revision,styleId:'a',mainFileId:'photo',designId:'design',sampleId:'sample',
      includeDesign:true,includeListing:true,productName:project.title,skuName:styles[0]!.name,locationCode:'A-02',
    })
    transferCount++
    transferred=true
    return json(receipt)
   }
   return json(transferred?[receipt]:[])
  }
  if(path.includes('/files/')||path.includes('/catalog-images/'))return route.fulfill({contentType:'image/png',body:png})
  if(path==='/development/codex/tasks')return json([])
  if(path.includes('/development/codex/'))return json({})
  if(path.endsWith('/library')){
    expect(path).toBe('/products/product-fixture/library')
    expect(route.request().method()).toBe('GET')
    return json({revision:1,events:[],document:{files:libraryFiles,skus:{a:{
      erp:'photo',erpAssetId:'fixture-image',order:['photo','plan','listing'],listings:{US:listing},
    }}}})
  }
  return route.abort()
 })
 await page.addInitScript(account=>{localStorage.setItem('jiugeng.session.user',JSON.stringify(account));localStorage.setItem('jiugeng.session.token','synthetic-ui-fixture')},user)
 await page.goto('/product-development/project-fixture?tab=overview')
 const rail=page.locator('.nrail .nstyle')
 await expect(rail).toHaveCount(2)
 await rail.filter({hasText:'雾灰款'}).click()
 await expect(page.locator('.nmainhead')).toContainText('雾灰款')
 await expect(page.locator('.nanswer')).toContainText('实样已通过')
 await page.setViewportSize({width:410,height:865})
 const artwork=page.locator('.style-overview .drawing-canvas img')
 await expect(artwork).toBeVisible()
 await expect.poll(()=>artwork.evaluate(el=>el.getBoundingClientRect().height)).toBeGreaterThan(0)
 await page.setViewportSize({width:1366,height:820})
 await page.locator('details.all-progress summary').click()
 const rows=page.locator('.vlist .vgrid:not(.header)')
 await expect(rows).toHaveCount(2)
 const approved=rows.filter({hasText:'雾灰款'})
 await expect(approved).toContainText('已定样')
 await expect(approved).toContainText('V2 · 第 1 轮')
 await expect(rows.filter({hasText:'炭黑款'})).toContainText('未下发')
 await page.screenshot({path:testInfo.outputPath('overview.png')})
 await approved.getByRole('button',{name:'确认建档',exact:true}).click()
 await expect(page.getByRole('heading',{name:'定样交接',exact:true})).toBeVisible()
 await expect(page.locator('.stageSwitch [aria-pressed=true]')).toContainText(styles[0]!.name)
 await expect(page.getByRole('checkbox',{name:'定样实拍与尺寸图'})).toBeChecked()
 await expect(page.getByRole('checkbox',{name:'定样实拍与尺寸图'})).toBeDisabled()
 await page.getByRole('button',{name:'查看明细'}).click()
 const inventory=page.getByRole('dialog',{name:'本款交接明细'})
 await expect(inventory).toContainText('验收实拍.png')
 await expect(inventory).toContainText('定样尺寸图.png')
 await inventory.locator('header').getByRole('button',{name:'关闭'}).click()
 await page.getByLabel('样品库位（选填）').fill('A-02')
 const review=page.getByRole('button',{name:/核对交接/})
 await expect(review).toBeEnabled()
 await page.screenshot({path:testInfo.outputPath('transfer.png')})
 await review.click()
 const confirmation=page.getByRole('dialog',{name:'核对定样交接'})
 await expect(confirmation).toContainText('验收合格 · 图纸 V2 · 第 1 轮')
 await expect(confirmation).toContainText('ERP 识别图 · 验收实拍.png')
 await expect(confirmation).toContainText('A-02')
 expect(transferCount).toBe(0)
 await confirmation.getByRole('button',{name:'确认建档并交接'}).click()
 await expect(page.getByText('已建档 · 已入库',{exact:true})).toBeVisible()
 expect(transferCount).toBe(1)
 await page.getByRole('link',{name:'查看产品资料'}).click()
 await expect(page).toHaveURL(/library=DEMO-a/)
 const library=page.locator('.library-pane')
 await expect(library.locator('.skus [aria-pressed=true]')).toContainText(styles[0]!.name)
 await expect(library.locator('.pictures .tile')).toHaveCount(3)
 await expect(library.locator('.pictures .tile[aria-pressed=true]')).toHaveAttribute('title','验收实拍.png')
 await expect(library.locator('.rolemark')).toHaveText('ERP 识别图')
 await expect(library.locator('.tile[title="美国站图片.png"]')).toContainText('美国站主图')
 await page.screenshot({path:testInfo.outputPath('library.png')})
 await library.getByRole('button',{name:'亚马逊上架'}).click()
 await expect(library.getByRole('button',{name:'预览站点主图 美国站图片.png'})).toBeVisible()
 await library.getByRole('button',{name:/^标题/}).click()
 await expect(library.getByLabel('商品标题')).toHaveValue('Synthetic sample title')
 await page.screenshot({path:testInfo.outputPath('listing.png')})
 await library.getByRole('button',{name:'产品图库'}).click()
 await expect(library.locator('.rolemark')).toHaveText('ERP 识别图')
 await expect(library.locator('.pictures .tile[aria-pressed=true]')).toHaveAttribute('title','验收实拍.png')
 await page.getByRole('navigation',{name:'产品视图'}).getByRole('button',{name:'子体列表'}).click()
 await expect(page.locator('.sku-master-table')).toBeVisible()
 expect(errors).toEqual([])
})
