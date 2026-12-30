import {expect,test} from '@playwright/test'

test('关键词研究 · 竞品对照选词与研判返回',async({page},info)=>{
  const user={id:'keyword-demo',loginName:'demo',displayName:'本地验收',role:'ADMIN',status:'ENABLED',mustChangePassword:false,capabilities:['selection.read','selection.write']}
  const products=['木质调节斜坡','三阶海绵楼梯','折叠防滑斜坡','米色软楼梯','实木防滑斜坡','绿色宠物台阶'].map((title,i)=>({
    title,site:'US',asin:'B0DEMO240'+(i+1),imageUrl:'https://example.invalid/'+i
  }))
  const names=['dog stairs for bed','dog ramp for couch','dog ramp for bed','foam dog stairs','dog steps for small dogs','foldable dog ramp','pet stairs for high beds','adjustable dog ramp','dog ramp for car','non slip dog ramp','pet steps for couch','wooden dog ramp']
  const positions=[[24,3,36],[2,26,6],[5,18,0],[0,4,0],[31,7,23],[12,0,1],[0,9,0],[3,0,16],[0,0,12],[8,32,4],[0,14,29],[1,0,0]]
  const rows=names.map((term,i)=>({term,searches:[42780,28640,21590,16230,12400,8620,7410,6590,5340,4720,3570,2620][i]!,
    cpcPrice:[1.12,.74,.89,.92,.66,.83,1.05,.69,.75,.79,.57,.96][i],period:'2026-11',searchesRatio:i===2?-4.2:12.8,oppIndex:73,purchaseRatio:9.4,topClickRatio:51.6,topConvertRatio:37.2}))
  const library=new Set([names[1],names[4]])
  const errors:string[]=[]
  let calls=0
  await page.setViewportSize({width:1280,height:800})
  await page.addInitScript(u=>{
    localStorage.setItem('jiugeng.session.user',JSON.stringify(u))
    localStorage.setItem('jiugeng.session.token','synthetic-ui-fixture')
  },user)
  page.on('pageerror',err=>errors.push(err.message))
  await page.route('**/api/v1/**',route=>{
    const request=route.request(),url=new URL(request.url()),path=url.pathname
    const ok=(json:unknown)=>route.fulfill({json})
    if(path.endsWith('/auth/me'))return ok(user)
    if(path.endsWith('/market/mine')){
      if(request.method()==='PUT'){
        const {key,remove}=request.postDataJSON()
        if(remove)library.delete(key)
        else library.add(key)
        return ok({})
      }
      return ok(url.searchParams.get('type')==='TERM'?rows.filter(r=>library.has(r.term)).map(data=>({key:data.term,data})):[])
    }
    if(path.endsWith('/market/library'))return ok({rows:products,more:false})
    if(path.endsWith('/market/recent'))return ok(products.slice(0,3).map(p=>({asin:p.asin,label:p.title,kind:'REVERSE',term:'',period:'',page:1,at:'2026-12-29T08:40:00Z'})))
    if(path.endsWith('/market/local')||path.endsWith('/market/query')){
      if(path.endsWith('/query'))calls++
      const {kind,asin,term}=request.postDataJSON()
      const k=products.findIndex(r=>r.asin===asin)
      const meta={state:'HIT',requests:0,note:'',observedAt:'2026-12-29T08:40:00Z',subjectId:'kw-fixture',revision:1,product:products[k]}
      if(kind==='REVERSE')return ok({...meta,data:{keywords:rows.flatMap((r,i)=>{
        const organic=positions[i]![k]??i+6
        return organic?[{term:r.term,searchVolume:r.searches,avgDaily:Math.round(r.searches/30),cpc:r.cpcPrice,organic,sponsored:i===1?[5,undefined,3][k]:k+1}]:[]
      })}})
      if(kind==='FREQUENCY'||kind==='DISTRIBUTION')return ok({...meta,data:{rows:[{term:kind==='FREQUENCY'?'dog':'自然搜索',count:6,per:37.5}]}})
      return ok({...meta,data:{rows:rows.filter(r=>kind==='MONTH'?r.term.includes(term):term?.split(',').includes(r.term))}})
    }
    if(path.endsWith('/external/resolve'))return ok({id:'kw-'+request.postDataJSON().url.split('/').pop()})
    if(path.endsWith('/thumbnail')){
      const steps=path.includes('kw-1')||path.includes('kw-3')
      const body=steps?'<path fill="#b6bfc8" d="M12 49 34 44V33l22-5V17l27-6 32 8v37L43 75l-31-9Z"/><path fill="#737f8c" d="m43 58 23-6V41l23-6V25l26-6v37L43 75Z"/><path fill="#dae0e6" d="m12 49 22-5 32 8-23 6Zm22-16 22-5 33 7-23 6Zm22-16 27-6 32 8-26 6Z"/>':'<path d="M20 65L96 45 110 49 39 71Z M96 45V16M110 49V19L80 58" stroke="currentColor" stroke-width="5" fill="none"/><path d="M9 60 84 9 116 17 41 71 9 65Z" fill="#525966" stroke="currentColor" stroke-width="4"/><path d="M24 54 47 60m-11-15 23 6m-10-15 23 6m-10-15 23 6m-9-15 23 6" stroke="#93999d" stroke-width="2"/>'
      return route.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 84" color="'+(path.includes('kw-2')?'#73859d':'#cf9051')+'">'+body+'</svg>'})
    }
    errors.push(path)
    return route.abort()
  })
  const button=(name:string)=>page.getByRole('button',{name,exact:true})
  const tab=(name:string)=>page.locator('.kw-desk .lane').getByText(name,{exact:true})
  const row=page.locator('.kw-desk .word').filter({hasText:'dog ramp for couch'})
  const fit=async()=>expect(await page.locator('.kw-desk').evaluate(el=>[el,...el.querySelectorAll('.kw-scroll,.bar,.sources,.modes,.kw-query,.inline td,.name')].filter(t=>t.scrollWidth>t.clientWidth+2).map(t=>t.className))).toEqual([])
  await page.goto('/selection/keywords')
  await expect(page.locator('.kw-desk .products img')).toHaveCount(3)
  await expect(row.locator('td.ordinal')).toHaveText(['2','26','6'])
  await fit()
  await page.screenshot({path:info.outputPath('compare.png')})
  await page.locator('.filters button').filter({hasText:'共同词'}).click()
  await expect(page.locator('tr.word')).toHaveCount(4)
  await button('广告位').click()
  await expect(row.locator('td.ordinal')).toHaveText(['5','未标','3'])
  await row.locator('.wordbtn').click()
  await expect(page.locator('.inline')).toContainText('覆盖 3 / 3 款')
  await page.screenshot({path:info.outputPath('details.png')})
  await row.getByRole('link').click()
  await expect(page.locator('.op-market h2')).toHaveText('dog ramp for couch')
  await page.getByText('← 返回关键词研究').click()
  await expect(page.locator('.inline')).toContainText('覆盖 3 / 3 款')
  await expect(button('广告位')).toHaveAttribute('aria-pressed','true')
  await page.getByRole('link',{name:'搜相关产品'}).click()
  await expect(page.getByLabel('组合筛选值')).toHaveValue('dog ramp for couch')
  await page.getByText('← 返回关键词研究').click()
  await expect(page.locator('.inline')).toContainText('覆盖 3 / 3 款')
  await row.getByRole('checkbox').check()
  await page.locator('tr.word').first().getByRole('checkbox').check()
  await button('带去精准查词 →').click()
  await expect(page.locator('tr.word')).toHaveCount(2)
  await page.setViewportSize({width:992,height:800})
  await fit()
  await page.screenshot({path:info.outputPath('exact.png')})
  await button('按需查询').click()
  await expect(page.locator('.metrics')).toContainText('0 次')
  await page.screenshot({path:info.outputPath('preview.png')})
  await button('取消').click()
  await button('按需查询').click()
  expect(calls).toBe(0)
  await button('复用并保存查询组').click()
  await expect(page.locator('.metrics')).toHaveCount(0)
  expect(calls).toBe(1)
  await tab('竞品反查').click()
  await button('编辑竞品').click()
  await expect(page.locator('.choice')).toHaveCount(6)
  await fit()
  await page.screenshot({path:info.outputPath('pick.png')})
  await page.locator('.choice').last().click()
  await page.locator('.choice').nth(3).click()
  await page.locator('.choice').nth(4).click()
  await button('仅查本地').click()
  await expect(page.locator('.products .product')).toHaveCount(6)
  await expect(row.locator('td.ordinal')).toHaveCount(6)
  await fit()
  await page.screenshot({path:info.outputPath('six.png')})
  await page.setViewportSize({width:360,height:800})
  await row.locator('.wordbtn').click()
  await fit()
  await page.screenshot({path:info.outputPath('phone.png')})
  await tab('词频与流量').click()
  await expect(page.locator('tbody')).toContainText('dog')
  await expect(page.locator('select[aria-label="选择单款商品"] option')).toHaveCount(6)
  await fit()
  await button('流量分布').click()
  await expect(page.locator('tbody')).toContainText('自然搜索')
  await fit()
  await button('词频').click()
  await page.locator('.traffic-table .link').click()
  await expect(page.getByLabel('种子词')).toHaveValue('dog')
  await expect(page.locator('tr.word')).toHaveCount(8)
  await fit()
  await page.setViewportSize({width:992,height:800})
  await page.screenshot({path:info.outputPath('discover.png')})
  await page.locator('.modes button').filter({hasText:'我的词库'}).click()
  await expect(page.locator('tr.word')).toHaveCount(2)
  await button('返回研究').click()
  await expect(page.locator('tr.word')).toHaveCount(8)
  expect(calls).toBe(1)
  expect(errors).toEqual([])
})
