import {expect,test} from '@playwright/test'

// Only local browser fixtures, including the submission and adoption of Codex suggestions.
test('机会分析 · 逐词研判、试算、核对 AI 建议和查询确认', async ({page},info)=>{
  const account={id:'op-demo',loginName:'op-demo',displayName:'本地验收',role:'ADMIN',status:'ENABLED',mustChangePassword:false,capabilities:['selection.read','selection.write']}
  const product={asin:'B0DEMO2401',title:'Adjustable Wooden Dog Ramp for Couch, Non-Slip Surface, 4 Heights',site:'US',imageUrl:'https://example.invalid/reference.jpg',price:49.99,fbaFee:8.60,commission:7.50}
  const cost={price:49.99,purchase:78,pack:6,freight:21,fx:7.2,fba:8.60,other:.75,commission:15,ad:12,loss:3,volume:200,invest:500,target:15}
  const rows=['dog stairs for bed','dog ramp for couch','dog ramp for bed','foam dog stairs','dog steps for small dogs','foldable dog ramp'].map((term,i)=>({
    term,period:'2026-11',searches:[42780,28640,21590,16230,12400,8620][i],searchesRatio:[5.3,12.8,-4.2,24.6,8.9,31.7][i],
    purchaseRatio:9.4,cpcPrice:.74,oppIndex:73,searchesRank:2751,topClickRatio:51.6,topConvertRatio:37.2,
  }))
  const answer={state:'HIT',requests:0,note:'共 6 词，复用 6 词，返回 6 词',observedAt:'2026-12-07T12:12:00Z',data:{rows},subjectId:'op-demo',revision:3}
  const errors:string[]=[]
  let calls=0
  let task:Record<string,unknown>={},adopted:Record<string,string>={}
  await page.setViewportSize({width:1280,height:800})
  await page.addInitScript(user=>{
    localStorage.setItem('jiugeng.session.user',JSON.stringify(user))
    localStorage.setItem('jiugeng.session.token','synthetic-ui-fixture')
  },account)
  page.on('pageerror',error=>errors.push(error.message))
  await page.route('**/api/v1/**',route=>{
    const req=route.request(),url=new URL(req.url()),path=url.pathname
    const ok=(json:unknown)=>route.fulfill({json})
    if(path.endsWith('/auth/me'))return ok(account)
    if(path.endsWith('/market/mine')){
      if(req.method()==='PUT'){
        adopted=req.postDataJSON().data.text
        return ok({})
      }
      const kind=url.searchParams.get('type')
      if(kind==='TERM')return ok([rows[1]!,rows[4]!].map(data=>({key:data.term,data})))
      return ok(kind==='CALC'?[{key:product.asin,data:{cost}}]:[])
    }
    if(path.endsWith('/market/recent'))return ok([{label:'宠物斜坡和台阶',term:rows.map(t=>t.term).join(','),kind:'EXACT_MONTH',page:1,period:'2026-11',asin:'',at:answer.observedAt}])
    if(path.endsWith('/market/local')||path.endsWith('/market/query')){
      if(path.endsWith('/query'))calls++
      return ok(req.postDataJSON().kind==='MARKET'?{...answer,product}:answer)
    }
    if(path.endsWith('/market/library'))return ok({rows:[product],more:false})
    if(path.endsWith('/external/resolve'))return ok({id:'test-picture'})
    if(path.endsWith('/test-picture/thumbnail'))return route.fulfill({contentType:'image/svg+xml',body:'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 128 84"><path d="M20 65L96 45 110 49 39 71Z M96 45V16M110 49V19" stroke="#b57941" stroke-width="5" fill="none"/><path d="M9 60 84 9 116 17 41 71 9 65Z" fill="#525966" stroke="#d4a565" stroke-width="4"/><path d="M24 54 47 60m-11-15 23 6m-10-15 23 6m-10-15 23 6m-9-15 23 6" stroke="#93999d" stroke-width="2"/></svg>'})
    if(path.endsWith('/codex/pair'))return ok({fingerprint:'synthetic-device'})
    if(path.endsWith('/codex/current'))return ok(task)
    if(path.endsWith('/codex/submit')){
      task={id:'test-job',state:'QUEUED',source:{...req.postDataJSON(),title:'市场机会',variant:'',files:[]},revision:3,stale:false}
      return ok(task)
    }
    if(path.endsWith('/codex/resolve'))return ok(req.postDataJSON().selected)
    errors.push(path)
    return route.abort()
  })
  const button=(name:string)=>page.getByRole('button',{name,exact:true})
  await page.goto('/selection/opportunity?term=dog%20ramp%20for%20couch&product='+product.asin)
  await page.locator('.op-word').nth(1).click()
  await expect(page.locator('.op-product img')).toBeVisible()
  await expect(page.locator('.op-costsum')).toContainText('$11.06')
  await button('调整试算').click()
  await expect(button('保存我的试算')).toBeInViewport()
  await button('返回').click()
  await button('找参考商品').click()
  await expect(page.locator('.op-grid')).toContainText(product.title)
  await button('返回').click()
  await button('开始分析').click()
  await button('打开 Codex 分析').click()
  await button('提交任务').click()
  await expect(page.getByLabel('领取指令',{exact:true})).toBeVisible()
  const suggestion='前三以外的商品占转化的 62.8%。建议先验证小型犬上沙发时的防滑性，再测试折叠收纳。'
  task={...task,state:'RETURNED',answer:{opportunity:suggestion,risk:'核对承重'}}
  await button('刷新状态').click()
  await page.getByLabel('采用 · 机会判断').check()
  await button('采用勾选项到草稿').click()
  await expect(page.locator('.op-excerpt')).toHaveText(suggestion)
  expect(adopted).toEqual({opportunity:suggestion})
  await button('关闭提示').click()
  await page.screenshot({path:info.outputPath('review.png')})
  await button('按需查询').click()
  await expect(page.locator('.op-confirm')).toBeVisible()
  expect(calls).toBe(0)
  await button('确认复用并保存查询组').click()
  await expect(page.locator('.op-confirm')).toBeHidden()
  expect(calls).toBe(1)
  await page.setViewportSize({width:360,height:800})
  await page.locator('.op-mobile').click()
  await page.locator('.op-word').nth(2).click()
  await expect(page.locator('.op-market h2')).toHaveText(rows[2]!.term)
  await expect(page.locator('.op-terms')).toBeHidden()
  expect(await page.locator('.op-desk').evaluate(el=>el.scrollWidth-el.clientWidth)).toBeLessThanOrEqual(1)
  expect(errors).toEqual([])
})
