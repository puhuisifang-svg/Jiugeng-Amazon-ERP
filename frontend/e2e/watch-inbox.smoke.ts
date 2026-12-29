import { expect, test, type Locator, type Page, type TestInfo } from '@playwright/test'

// Verify the actual painted pair. A missing background can leave white text on the shell.
async function expectReadable(control: Locator, background: string) {
  await expect(control).toHaveCSS('background-color', background)
  await expect.poll(() => control.evaluate(el => {
    const { color, backgroundColor } = getComputedStyle(el)
    function luminance(rgb: string) {
      if (!rgb.startsWith('rgb(')) return NaN
      const [r, g, b] = rgb.match(/\d+/g)!.map(value => {
        const c = Number(value) / 255
        return c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4
      })
      return 0.2126 * r! + 0.7152 * g! + 0.0722 * b!
    }
    const a = luminance(color), b = luminance(backgroundColor)
    return (Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05)
  })).toBeGreaterThanOrEqual(4.5)
}

for (const [width, height, columns] of [[1440, 900, 5], [1280, 800, 5], [800, 600, 4], [360, 800, 2]] as const) {
  test(`watch scan groups before paging, previews decisions and reuses single and batch jobs at ${width}x${height}`, async ({ page }, info) => {
    await page.setViewportSize({ width, height })
    await checkWatchScan(page, info, columns)
  })
}

async function checkWatchScan(page: Page, info: TestInfo, columns: number) {
  const user={id:'watch-inbox-test',loginName:'watch-inbox-test',displayName:'合成验收',role:'ADMIN',status:'ENABLED',mustChangePassword:false,capabilities:['watch.read','watch.write','watch.collect','selection.write','monitoring.write']}
  const stores=Array.from({length:25},(_,i)=>({id:'shop'+i,storeKey:'SELLER000'+i,storeName:['Northfield Studio','Lake House','Willow Home'][i]||'对标店铺 '+(i+1),status:i===3?'DISABLED':'ACTIVE',lastRunAt:'2026-12-26T00:05:00Z',version:0}))
  const records=Array.from({length:16},(_,i)=>({
    storeId:stores[i%3]!.id,storeName:stores[i%3]!.storeName,asin:'B0TEST'+String(i).padStart(4,'0'),
    imageUrl:'https://images.example.invalid/sample-'+i+'.png',firstAt:'2026-12-26T00:05:00Z',
    title:['Stackable Canvas Storage Basket with Cotton Handles','Organizer Tray for Entryway and Office Desk','Foldable Linen Bin for Shelf Storage with Removable Insert'][i%3],
    price:19.98+i,rating:4.4,ratingCount:i*3,sales30:i%3?i*29:null,provider:'oalur-us',choice:'UNREAD',
    discovery:i%2?'UNKNOWN':'RECENT',listedAt:i%2?null:'2026-12-16',parentAsin:i===3||i===6?'B0FAMILY01':null
  }))
  const writes:string[]=[],errors:string[]=[]
  const tasks=new Map<string,{key:string;id:string;asin:string;state:string;answer:unknown;hasImage:boolean}>()
  const submissions:string[][]=[]
  let paired=false
  const versions=new Map<string,number>()
  const answer={decision:'建议关注',summary:'可尝试更换提手',feature:'双侧提手',idea:'设计可拆提手',risk:'需核对承重',next:'先确认尺寸'}
  const families=()=>{
    const groups=new Map<string,typeof records>()
    for(const r of records){
      const key=r.parentAsin||r.asin
      groups.set(key,[...(groups.get(key)||[]),r])
    }
    return Array.from(groups,([key,members])=>({key,variants:members.map(r=>({
      product:{...r,shops:[{id:r.storeId,name:r.storeName}],color:'',category:'收纳'},
      mark:{choice:r.choice,version:versions.get(r.asin)||0},
    }))}))
  }
  page.on('pageerror',error=>errors.push(error.message))
  await page.route('**/api/v1/**',route=>{
    const request=route.request(),url=new URL(request.url()),path=url.pathname
    const json=(value:unknown)=>route.fulfill({json:value})
    if(path.includes('/catalog-images/')&&request.method()==='POST')return json({id:request.postDataJSON().url.split('/').pop()})
    if(request.method()!=='GET'){
      writes.push(path)
      if(request.method()==='PUT'&&path.endsWith('/decisions')){
        for(const update of request.postDataJSON()){
          const r=records.find(i=>i.asin===update.asin)!
          if(update.version!==(versions.get(r.asin)??0))return route.fulfill({status:409,body:'{}'})
          r.choice=update.choice
          versions.set(r.asin,update.version+1)
        }
        return route.fulfill({status:200,body:''})
      }
      if(path.endsWith('/discovery/ai')){
        const batch=request.postDataJSON() as {key:string;asin:string}[]
        submissions.push(batch.map(i=>i.key))
        for(const g of batch)tasks.set(g.key,{...g,id:g.key,state:'QUEUED',answer:null,hasImage:true})
        return json(batch.map(g=>tasks.get(g.key)))
      }
      if(path.endsWith('/candidates'))return json({reused:true})
      return route.abort()
    }
    if(path.endsWith('/development/codex/pair'))return json(paired?{fingerprint:'test-device'}:{})
    if(path.endsWith('/discovery/ai')){
      const entries=[...tasks.values()]
      return json({tasks:entries,families:families().filter(f=>tasks.has(f.key)),total:entries.length,pending:entries.filter(t=>!t.answer).length})
    }
    if(path.endsWith('/auth/me'))return json(user)
    if(path.includes('/catalog-images/')){
      const color=['#b1cad4','#8fabba','#c9bdae'][Number(path.match(/sample-(\d+)/)?.[1]||0)%3]
      return route.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" width="360" height="260" viewBox="0 0 360 260"><path fill="'+color+'" d="M48 80 218 40l88 44-14 119-164 22-67-32Z"/><path fill="#223c5c" opacity=".18" d="M48 80l87 42-7 103-67-32ZM48 80 218 40l88 44-171 38Z"/><path fill="none" stroke="white" stroke-width="10" d="M190 133q22 45 53-9"/></svg>'})
    }
    if(path.endsWith('/watch/stores'))return json(stores)
    if(path.endsWith('/collection/status'))return json({sources:[{provider:'oalur-us',approved:true,kinds:['STORE']}]})

    if(path.endsWith('/watch/discovery')){
      const view=url.searchParams.get('view'),store=url.searchParams.get('store'),q=url.searchParams.get('q')||''
      const groups=families().filter(f=>f.variants.some(v=>(!store||v.product.storeId===store)&&v.product.asin.includes(q)))
      const filtered=groups.map(f=>({...f,variants:f.variants.filter(v=>view==='ALL'||(view==='UNREAD')===(v.mark.choice==='UNREAD'))})).filter(f=>f.variants.length)
      const start=(Number(url.searchParams.get('page'))-1)*10
      const numberOf=(choice:string)=>groups.filter(f=>f.variants.some(v=>v.mark.choice===choice)).length
      const shops=Object.fromEntries(stores.map(s=>{
        const local=records.filter(r=>r.storeId===s.id)
        return [s.id,{all:local.length,unread:local.filter(r=>r.choice==='UNREAD').length,archive:0,processed:0}]
      }))
      return json({counts:{...shops,all:{unread:numberOf('UNREAD'),all:groups.length,processed:numberOf('SEEN'),archive:numberOf('ARCHIVE')}},items:filtered.slice(start,start+10),total:filtered.length,categories:['收纳']})
    }
    return json([])
  })
  await page.addInitScript(account=>{
    localStorage.setItem('jiugeng.session.user',JSON.stringify(account))
    localStorage.setItem('jiugeng.session.token','synthetic-ui-fixture')
  },user)
  await page.goto('/watch/stores')
  const root=page.locator('#jg-scan-ai')
  const button=(name:string)=>root.getByRole('button',{name,exact:true})
  const cards=root.locator('article.tile')
  await expect(cards).toHaveCount(10)
  await expect(cards.first().locator('img')).toBeVisible()
  await expect.poll(()=>cards.first().locator('img').evaluate(img=>(img as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
  expect(await root.evaluate(el=>el.getBoundingClientRect().bottom<=innerHeight)).toBeTruthy()
  expect(await cards.evaluateAll(rows=>rows.filter(r=>r.getBoundingClientRect().top===rows[0]!.getBoundingClientRect().top).length)).toBe(columns)
  await expectReadable(button('逐款快看'), 'rgb(37, 91, 201)')
  await expectReadable(button('AI 批量分析'), 'rgb(242, 239, 255)')
  await expectReadable(root.locator('.tabs [aria-pressed=true]'), 'rgb(234, 241, 255)')
  await expect(cards.first()).toHaveCSS('border-top-color', 'rgb(223, 230, 239)')
  await expect(root.locator('.bar')).toHaveCSS('background-color', 'rgb(255, 255, 255)')
  expect(await root.evaluate(el => el.querySelector('.bar')!.getBoundingClientRect().top - el.getBoundingClientRect().top)).toBeLessThanOrEqual(2)
  expect(await root.evaluate(el => el.scrollWidth <= el.clientWidth + 1)).toBeTruthy()
  expect(await page.locator('#main-content').evaluate(el => el.scrollHeight - el.clientHeight)).toBeLessThanOrEqual(1)
  await page.screenshot({path:info.outputPath('gallery.png')})
  await cards.first().locator('.aiclick').click()
  const fly=root.getByRole('dialog',{name:'AI 快速分析'})
  await expect(fly.getByLabel('开发机配对码')).toBeVisible()
  await expect(fly).toHaveCSS('background-color', 'rgb(255, 255, 255)')
  await expect(fly.locator('.fly-head')).toHaveCSS('background-color', 'rgb(250, 249, 255)')
  await expect(fly).toBeInViewport({ratio:0.99})
  await expect(fly.getByText('复制领取指令')).toHaveCount(0)
  paired=true
  await fly.getByText('刷新状态').click()
  await expect(fly.getByText(/已配对 · test-device/)).toBeVisible()
  await expect(fly.getByText('复制领取指令')).toBeVisible()
  await fly.getByText('查看指令').click()
  await expect(fly.locator('.noteText')).toContainText('B0TEST0000')
  const task=tasks.get('B0TEST0000')!
  task.answer=answer;task.state='RETURNED'
  await fly.getByText('刷新状态').click()
  await expect(fly.getByText('开发机会')).toBeVisible()
  await page.screenshot({path:info.outputPath('quick.png')})
  await page.keyboard.press('Escape')
  await expect(fly).not.toBeVisible()
  await button('AI 批量分析').click()
  for(let i=0;i<3;i++)await cards.nth(i).locator('.face').click()
  await expectReadable(button('提交分析 2 款'), 'rgb(104, 67, 199)')
  await expect(cards.first().locator('.selectbox')).toHaveCSS('background-color', 'rgb(104, 67, 199)')
  await page.screenshot({path:info.outputPath('selection.png')})
  await button('提交分析 2 款').click()
  await expect(root.getByText('复用 1 份')).toBeVisible()
  await expect(root.getByText('复制领取指令')).toBeVisible()
  paired=false
  await button('刷新').click()
  await expect(root.getByLabel('开发机配对码')).toBeVisible()
  await expect(root.getByText('复制领取指令')).toHaveCount(0)
  paired=true
  await button('刷新').click()
  await expect(root.getByText('复制领取指令')).toBeVisible()
  expect(submissions).toEqual([['B0TEST0000'],['B0TEST0001','B0TEST0002']])
  for(const t of tasks.values()){t.state='RETURNED';t.answer=answer}
  await button('刷新').click()
  await expect(root.getByText('已返回 3 / 3')).toBeVisible()
  await button('查看依据').first().click()
  await expect(root.getByText('先确认尺寸')).toBeVisible()
  await page.screenshot({path:info.outputPath('analysis.png')})
  // Only the sheet should scroll. A clipped grid row used to hide the last results.
  await root.locator('.sheet-ai').evaluate(el => { el.scrollTop = el.scrollHeight })
  await expect(root.locator('.result-line').last().locator('.act-ai')).toBeInViewport({ratio:0.99})
  await page.screenshot({path:info.outputPath('analysis-end.png')})
  await button('返回列表').click()
  expect(writes.filter(p=>!p.endsWith('/discovery/ai'))).toEqual([])
  await button('AI 分析记录').click()
  await expect(root.getByText('已返回 3 / 3')).toBeVisible()
  await button('返回列表').click()
  await button('逐款快看').click()
  await button('放大 B0TEST0000').click()
  const dialog=page.getByRole('dialog',{name:'商品图片预览'})
  await expect(dialog.locator('img')).toBeVisible()
  await page.keyboard.press('Escape')
  await expect(dialog).not.toBeVisible()
  await root.locator('.ai-detail-closed').click()
  await expect(root.getByText('可尝试更换提手')).toBeVisible()
  await expect(root.locator('.inline-analysis')).toHaveCSS('background-color', 'rgb(250, 249, 255)')
  await page.keyboard.press('ArrowRight')
  await expect(root.locator('.compact-id')).toContainText('B0TEST0001')
  await button('返回列表').click()
  await button('选择变体').click()
  await expect(root.locator('.swatch')).toHaveCount(2)
  await root.locator('.swatch').nth(1).click()
  await expectReadable(root.locator('.swatch[aria-pressed=true]'), 'rgb(234, 241, 255)')
  await page.screenshot({path:info.outputPath('detail.png')})
  await button('加入候选池').click()
  await expect(root.getByText(/已在候选池中/)).toBeVisible()
  expect(records[6]!.choice).toBe('CANDIDATE')
  expect(records[3]!.choice).toBe('UNREAD')
  await button('返回列表').click()
  await button('本页看过').click()
  await button('确认看过').click()
  await button('撤销').click()
  await expect(cards).toHaveCount(10)
  await button('店铺管理').click()
  await expect(root.getByText('关注店铺',{exact:true})).toBeVisible()
  await expectReadable(button('关注店铺'), 'rgb(37, 91, 201)')
  await page.screenshot({path:info.outputPath('stores.png')})
  await button('返回上新监控').click()
  await page.setViewportSize({width:710,height:845})
  await expect(root.getByLabel('选择店铺')).toBeVisible()
  expect(await root.evaluate(el=>el.scrollWidth<=el.clientWidth+1)).toBeTruthy()
  await expect(cards.first().locator('img')).toBeVisible()
  await expect.poll(()=>cards.first().locator('img').evaluate(img=>(img as HTMLImageElement).naturalWidth)).toBeGreaterThan(0)
  expect(await root.evaluate(el=>el.getBoundingClientRect().bottom<=innerHeight)).toBeTruthy()
  await page.screenshot({path:info.outputPath('compact.png')})
  for(const r of records)r.choice='ARCHIVE'
  await page.reload()
  await expect(root.getByText(/已有 15 款历史商品/)).toBeVisible()
  await button('浏览全部商品').click()
  await expect(cards).toHaveCount(10)
  await expect(button('AI 批量分析')).toBeEnabled()
  expect(errors).toEqual([])
}
