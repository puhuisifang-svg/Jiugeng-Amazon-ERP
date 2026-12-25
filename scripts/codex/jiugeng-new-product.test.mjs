import { test } from 'node:test'
import assert from 'node:assert/strict'
import { createHash, randomUUID } from 'node:crypto'
import { bridge } from './jiugeng-new-product.mjs'

const origin='http://127.0.0.1:8080'
const rpc=(method,params={})=>({jsonrpc:'2.0',method,params,id:1})
const call=(dispatch,name,args={})=>dispatch(rpc('tools/call',{name,arguments:args})).then(r=>r.result)
const content=r=>JSON.parse(r.content[0].text)

test('initialization, discovery and pairing use no network and expose only a public challenge',async()=>{
  let hits=0
  const dispatch=bridge(origin,async(url,options)=>{
    hits++
    assert.equal(url.toString(),origin+'/api/v1/development/codex/bridge')
    assert.equal(options.redirect,'error')
    assert.equal(options.method,'POST')
    assert.deepEqual(JSON.parse(options.body),{operation:'list'})
    const header=options.headers.Authorization
    assert.match(header,/^Codex [a-f0-9]{64}$/)
    const expected='JG-'+createHash('sha256').update(header.substring(6)).digest('hex')
    const pairing=await call(dispatch,'jg_pair')
    assert.equal(content(pairing).challenge,expected)
    assert.equal(JSON.stringify(pairing).includes(header.substring(6)),false)
    return Response.json([])
  })
  const negotiated=await dispatch(rpc('initialize',{protocolVersion:'2025-06-18'}))
  assert.equal(negotiated.result.protocolVersion,'2025-06-18')
  assert.equal(await dispatch({jsonrpc:'2.0',method:'notifications/initialized'}),null)
  const tools=(await dispatch(rpc('tools/list'))).result.tools
  assert.deepEqual(tools.map(t=>t.name),['jg_pair','jg_list','jg_claim','jg_preview','jg_return'])
  const first=content(await call(dispatch,'jg_pair'))
  assert.equal(first.origin,origin)
  assert.match(first.challenge,/^JG-[a-f0-9]{64}$/)
  assert.equal(first.challenge,content(await call(dispatch,'jg_pair')).challenge)
  assert.notEqual(first.challenge,content(await call(bridge(origin),'jg_pair')).challenge)
  assert.equal(hits,0)
  assert.deepEqual(content(await call(dispatch,'jg_list')),[])
  assert.equal(hits,1)
})

test('rejects unsafe endpoints, arbitrary URL arguments and malformed batches before network',async()=>{
  for(const bad of ['http://external.invalid','https://a@external.invalid','https://external.invalid/path','https://external.invalid/?override=true']){
    assert.throws(()=>bridge(bad))
  }
  const id=randomUUID()
  let hits=0
  const dispatch=bridge(origin,async()=>{hits++;return Response.json({})})
  for(const [name,args] of [
    ['jg_claim',{ids:[id,id]}],['jg_claim',{ids:[id,'invalid']}],
    ['jg_claim',{ids:Array.from({length:11},()=>randomUUID())}],
    ['jg_list',{url:'https://external.invalid'}],['jg_return',{id,suggestions:{x:' '}}],
    ['jg_return',{id,suggestions:{x:'a'.repeat(16001)}}],['jg_preview',{id,fileId:'not-a-file'}],
    ['jg_delete',{id}],
  ])assert.equal((await call(dispatch,name,args)).isError,true)
  assert.equal(hits,0)
})

test('manual batch keeps partial failures separate, returns one image and explicit suggestions',async()=>{
  const first=randomUUID(), second=randomUUID(), fileId=randomUUID()
  const requests=[]
  const dispatch=bridge(origin,async(_url,options)=>{
    const body=JSON.parse(options.body)
    requests.push(body)
    if(body.id===second)return Response.json({message:'来源已更新'},{status:409})
    if(body.operation==='preview')return Response.json({mimeType:'image/jpeg',data:'ZmFrZQ=='})
    if(body.operation==='return')return Response.json({id:first,state:'RETURNED'})
    return Response.json({id:first,source:{labels:{risk:'风险点'}}})
  })
  const batch=await call(dispatch,'jg_claim',{ids:[first,second]})
  assert.equal(batch.isError,false)
  assert.deepEqual(content(batch),[
    {id:first,source:{labels:{risk:'风险点'}}},{id:second,error:'来源已更新'},
  ])
  assert.deepEqual((await call(dispatch,'jg_preview',{id:first,fileId})).content,
    [{type:'image',mimeType:'image/jpeg',data:'ZmFrZQ=='}])
  const suggestions={risk:'待人工核对'}
  assert.equal(content(await call(dispatch,'jg_return',{id:first,suggestions})).state,'RETURNED')
  assert.deepEqual(requests,[{operation:'claim',id:first},{operation:'claim',id:second},
    {operation:'preview',id:first,fileId},{operation:'return',id:first,suggestions}])
})

test('network and authorization errors never print response secrets or request details',async()=>{
  const marker=randomUUID()
  for(const send of [
    async()=>{throw new Error(marker)},
    async()=>Response.json({message:marker},{status:401}),
    async()=>Response.json({message:marker},{status:500}),
  ]){
    const reply=await call(bridge(origin,send),'jg_list')
    assert.equal(reply.isError,true)
    assert.equal(JSON.stringify(reply).includes(marker),false)
  }
})
