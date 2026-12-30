import {computed,onBeforeUnmount,onMounted,ref,shallowRef} from 'vue'
import {useRoute} from 'vue-router'
import {session} from '@/state/session'
import {market,receipt,type Term,type Answer,type Saved,type Recent} from '@/api/market'
import {syncError} from '@/api/oalur'

const types:Record<string,string>={REVERSE:'ASIN 反查词',FREQUENCY:'词频',DISTRIBUTION:'流量分布',MONTH:'月度挖词',WEEK:'周度挖词',EXACT_MONTH:'精准查词 · 月',EXACT_WEEK:'精准查词 · 周'}
const normalizedWords=(value:string)=>[...new Set(value.split(/[,，\r\n\t]/).map(x=>x.trim().replace(/ +/g,' ').toLowerCase()).filter(Boolean))]
export type Search={kind:string;term:string;asin:string;period:string;local:boolean}
export const splitAsins=(s:string)=>[...new Set(s.trim().toUpperCase().split(/[,，\s]+/).filter(Boolean))]
export const keywordId=(text:string)=>text.trim().replace(/ +/g,' ').toLowerCase()
export type WordPart={asin:string;answer:Answer;failure?:string}
export type MarketWordsSource=ReturnType<typeof useMarketWords>
export function useMarketWords(opportunity:boolean){
const route=useRoute(),can=computed(()=>session.canAccess(['selection.write']))
const asin=ref(String(route.query.asin||'')),term=ref(String(route.query.term||'')),period=ref(opportunity?String(route.query.period||''):''),kind=ref(opportunity?(route.query.kind==='EXACT_WEEK'?'EXACT_WEEK':'EXACT_MONTH'):asin.value?'REVERSE':term.value?'MONTH':'REVERSE')
const exact=computed(()=>kind.value.startsWith('EXACT'))
const batch=computed(()=>exact.value?normalizedWords(term.value):[])
const byAsin=computed(()=>['REVERSE','FREQUENCY','DISTRIBUTION'].includes(kind.value))
const rows=ref<Term[]>([]),saved=ref<Saved<Term>[]>([]),selected=ref<Term>()
const response=ref<Answer>(),snapshot=ref(false),last=ref<Search>()
const result=computed(()=>snapshot.value?undefined:response.value)
const resultKind=computed(()=>snapshot.value?'SAVED':last.value?.kind??'')
const words=computed(()=>snapshot.value?saved.value.map(s=>s.data):rows.value)
const notice=ref(''),report=computed(()=>snapshot.value?'我的词库 · 收藏时快照，精准查询可复核最新周期':notice.value)
const sort=ref('searches'),note=ref(''),error=ref(''),busy=ref(false),page=ref(1)
const parts=shallowRef<WordPart[]>([])
const coverage=ref<string[]>([]),hits=ref<Record<string,string[]>>({})
const compared=computed(()=>snapshot.value?[]:coverage.value)
const matches=computed<Record<string,string[]>>(()=>snapshot.value?{}:hits.value)
const recent=ref<Recent[]>([]),recentReady=ref(false)
const traffic=computed(()=>['DISTRIBUTION','FREQUENCY'].includes(resultKind.value))
const distribution=computed(()=>resultKind.value==='DISTRIBUTION')
const list=computed(()=>{
 const metric=(r:Term)=>traffic.value?r.count??-Infinity:sort.value==='cpc'?-(r.cpcPrice??r.cpc??Infinity):sort.value==='growth'?r.searchesRatio??-Infinity:sort.value==='opp'?r.oppIndex??-Infinity:r.searches??r.searchVolume??r.count??-Infinity
 return [...words.value].sort((a,b)=>metric(b)-metric(a))
})
const max=computed(()=>Math.max(1,...list.value.map(x=>x.searches??x.searchVolume??x.count??0)))
const destination=computed(()=>{
 const t=selected.value
 const period=t?.period
 const product=t?matches.value[t.term]?.[0]:undefined
 return {term:t?.term,product,period,kind:period?.length===10?'EXACT_WEEK':'EXACT_MONTH'}
})
const focus=computed(()=>selected.value?.searches??selected.value?.searchVolume)
const scale=computed(()=>resultKind.value!=='SAVED'&&focus.value!=null&&max.value>0?100*focus.value/max.value:undefined)
async function run(f:()=>Promise<void>){
 if(busy.value)return
 busy.value=true;error.value='';note.value=''
 try{await f()}catch(e){error.value=syncError(e)}finally{busy.value=false}
}
let previousWord:Term|undefined
function choose(t?:Term){selected.value=t}
function clear(){
 rows.value=[];coverage.value=[];hits.value={};parts.value=[];page.value=1
 response.value=undefined;last.value=undefined;notice.value='';snapshot.value=false;previousWord=undefined;choose()
}
function restore(row:Recent){
 if(row.kind==='REVERSE'&&opportunity){
  query(true,1,{kind:row.kind,term:'',asin:row.asin,period:'',local:true})
 }else{
  kind.value=row.kind;asin.value=row.asin;term.value=row.term;period.value=row.period;query(true,row.page)
 }
}
const preview=ref<{search:Search;page:number;answer:Answer;checks:Answer[]}>()
function query(local:boolean,n=1,previous:boolean|Search=false,confirmed=false){
 if(!local&&(!can.value||(confirmed&&(!preview.value||previous!==preview.value.search||n!==preview.value.page))))return
 const savedQuery=previous===true?last.value:previous||undefined
 const f=savedQuery?{...savedQuery,local}:{kind:kind.value,term:byAsin.value?'':term.value.trim(),asin:byAsin.value?asin.value.trim().toUpperCase():'',period:period.value,local}
 return run(async()=>{
  if(f.kind.startsWith('EXACT')){
   const items=normalizedWords(f.term)
   if(!items.length||items.length>500)throw new Error('一次可提交 1–500 个不同的词，超出请拆分查询')
   if(items.some(x=>x.length>140))throw new Error('每个词最多 140 个字符，请检查输入')
   f.term=items.join(',')
   if(f.term.length>16000)throw new Error('输入过长，请拆分后查询')
  }else if(f.term.length>140)throw new Error('挖词仅支持一个关键词，最多 140 个字符')
  const multi=f.kind==='REVERSE'
  const productMode=multi||['FREQUENCY','DISTRIBUTION'].includes(f.kind)
  const ids=productMode?splitAsins(f.asin):['']
  if(!ids.length||ids.length>(multi?6:1)||(productMode?ids.some(a=>!a.match(/^[A-Z0-9]{10}$/)):!f.term))throw new Error(productMode?(multi?'请输入 1–6 个有效的 ASIN，每个为 10 位字母或数字':'请输入单个有效 ASIN'):'请输入关键词')
  if(productMode){f.asin=ids.join(',');f.period=''}
  const request=(a:string,onlyLocal:boolean)=>market.query({module:opportunity?'opportunity':'keywords',kind:f.kind,asin:a,term:f.term,period:f.period,page:n},onlyLocal)
  if(!local&&!confirmed){
   const checks=await Promise.all(ids.map(id=>request(id,true)))
   preview.value={search:f,page:n,answer:checks[0]!,checks}
   return
  }
  const found=new Map<string,Term>(),map:Record<string,string[]>=Object.create(null),notes:string[]=[]
  const answers:WordPart[]=[]
  for(const a of ids){
   let answer:Answer
   try{answer=await request(a,local)}
   catch(e){
    if(ids.length===1)throw e
    const failure=syncError(e)
    answers.push({asin:a,answer:{state:'MISS',note:failure,requests:0},failure})
    notes.push(a+' · 查询失败 · '+failure)
    continue
   }
   answers.push({asin:a,answer});notes.push((a?a+' · ':'')+receipt(answer))
   for(const x of answer.data?.rows??answer.data?.keywords??[]){
    const id=f.kind==='DISTRIBUTION'?String(found.size):multi?keywordId(x.term):x.term
    if(!found.has(id))found.set(id,x)
    if(a){const group=map[found.get(id)!.term]??=[];if(!group.includes(a))group.push(a)}
   }
  }
  const keepTerm=selected.value?.term
  clear();parts.value=answers;response.value=answers[0]?.answer;page.value=n;last.value=f;preview.value=undefined
  coverage.value=ids.filter(Boolean);hits.value=map;rows.value=[...found.values()];notice.value=notes.join('\n')
  choose((opportunity&&list.value.find(t=>t.term===keepTerm))||list.value[0])
  if(opportunity&&f.kind!=='REVERSE'){
   kind.value=f.kind;term.value=f.term;period.value=f.period
  }
  if(!local)loadRecent()
 })
}
function keep(t:Term){
 if(!can.value)return
 void run(async()=>{
  const remove=saved.value.some(x=>x.key===t.term)
  await market.save('TERM',t.term,t,remove);saved.value=await market.mine<Term>('TERM')
  if(snapshot.value)choose(words.value.find(w=>w.term===selected.value?.term)??list.value[0])
  note.value=remove?'已从我的词库移除':'已保存到我的词库'
 })
}
function library(show=true){
 if(snapshot.value===show||busy.value)return
 if(show)previousWord=selected.value
 snapshot.value=show
 choose(!show&&previousWord?previousWord:list.value[0])
}
function loadRecent(){
 return market.recent().then(r=>{recent.value=opportunity?r.filter(x=>!['DISTRIBUTION','FREQUENCY'].includes(x.kind)):r})
  .catch(()=>{note.value='近期查询读取失败，仍可手动输入条件'})
  .finally(()=>{recentReady.value=true})
}
let autoOpen=true
function stopAutoOpen(){autoOpen=false}
onBeforeUnmount(stopAutoOpen)
function idleOnEntry(){
 return autoOpen&&!term.value&&!asin.value&&!last.value&&!busy.value&&!route.query.product&&(!opportunity||(!period.value&&kind.value==='EXACT_MONTH'))
}
onMounted(()=>{
 const favorites=market.mine<Term>('TERM').then(s=>{
  saved.value=s
  if(opportunity&&s.length&&idleOnEntry())library()
 }).catch(e=>{error.value=syncError(e)})
 if(term.value||asin.value)query(true)
 void Promise.all([favorites,loadRecent()]).then(()=>{
  if(!opportunity||!idleOnEntry()||saved.value.length||error.value)return
  // Reopen a local keyword group only. Never start a billable search on entry.
  const latest=recent.value.find(r=>r.term&&['MONTH','WEEK','EXACT_MONTH','EXACT_WEEK'].includes(r.kind))
  if(latest)restore(latest)
 })
})
return {can,asin,term,period,kind,types,exact,batch,byAsin,words,saved,selected,result,resultKind,report,error,busy,page,compared,matches,parts,recent,recentReady,sort,note,traffic,distribution,list,max,destination,scale,run,choose,clear,last,restore,query,keep,library,rows,snapshot,preview,stopAutoOpen}
}
