import {computed,ref,watch} from 'vue'
import type {Term} from '@/api/market'
import {keywordId,type MarketWordsSource} from './useMarketWords'

export const volume=(t:Term)=>t.searches??t.searchVolume
export const clickCost=(t:Term)=>t.cpcPrice??t.cpc
export const sortOptions={volume:'搜索量优先',cost:'低 CPC 优先',growth:'增速优先',opportunity:'机会指数优先',purchase:'购买率优先'}
type Rank='organic'|'sponsored'
export function useKeywordTable(source:MarketWordsSource){
 const {parts,words,resultKind,compared,matches,last,snapshot,traffic}=source
 const reverse=computed(()=>resultKind.value==='REVERSE')
 const rank=ref<Rank>('organic')
 const scope=ref('all'),sort=ref('volume'),ascending=ref(false)
 const picked=ref<Term[]>([]),expanded=ref(''),page=ref(1)
 const size=8
 const keys=computed(()=>new Set(picked.value.map(t=>t.term)))
 const count=(t:Term)=>matches.value[t.term]?.length??0
 const columns=computed(()=>!reverse.value?[]:parts.value.map(({asin,answer,failure},i)=>{
  const index=new Map<string,Term>()
  for(const t of answer.data?.rows??answer.data?.keywords??[]){
   const id=keywordId(t.term)
   if(!index.has(id))index.set(id,t)
  }
  const title=answer.product?.title
  const unavailable=!!failure||answer.state==='MISS'||!index.size
  const stale=answer.state==='EMPTY'||answer.state==='STALE'
  return {asin,letter:'ABCDEF'[i],title,short:title?.trim().slice(0,4)||asin.slice(-4),index,unavailable,stale}
 }))
 const incomplete=computed(()=>columns.value.some(c=>c.unavailable))
 const filters=computed(()=>{
  const n=compared.value.length,rows=words.value
  const all={key:'all',name:'全部词',rows}
  if(n<=1||incomplete.value)return [all]
  const result=[all,{key:'shared',name:'共同词',rows:rows.filter(t=>count(t)===n)}]
  if(n>2)result.push({key:'partial',name:'部分共有',rows:rows.filter(t=>count(t)>1&&count(t)<n)})
  result.push({key:'single',name:'单款词',rows:rows.filter(t=>count(t)===1)})
  return result
 })
 const metric=(t:Term)=>{
  if(traffic.value)return t.count
  switch(sort.value){
   case 'cost':return clickCost(t)
   case 'growth':return t.searchesRatio
   case 'opportunity':return t.oppIndex
   case 'purchase':return t.purchaseRatio
   case 'volume':return volume(t)??t.count
   default:return columns.value.find(c=>c.asin===sort.value)?.index.get(keywordId(t.term))?.[rank.value]
  }
 }
 const ordered=computed(()=>{
  const rows=filters.value.find(f=>f.key===scope.value)?.rows??words.value
  return [...rows].sort((a,b)=>{
   const x=metric(a),y=metric(b)
   return x==null?(y==null?0:1):y==null?-1:ascending.value?x-y:y-x
  })
 })
 const maxVolume=computed(()=>Math.max(1,...words.value.map(t=>volume(t)??0)))
 const pages=computed(()=>Math.max(1,Math.ceil(ordered.value.length/size)))
 const pageNumbers=computed(()=>{
  const start=Math.max(1,Math.min(pages.value-4,page.value-2))
  return Array.from({length:Math.min(5,pages.value)},(_,i)=>start+i)
 })
 const visible=computed(()=>ordered.value.slice((page.value-1)*size,page.value*size))
 const checked=computed(()=>visible.value.filter(t=>keys.value.has(t.term)).length)
 function sortBy(field:string,changeDirection=true){
  ascending.value=field===sort.value&&changeDirection?!ascending.value:field==='cost'||compared.value.includes(field)
  sort.value=field
  page.value=1;expanded.value=''
 }
 function toggle(t:Term){
  picked.value=keys.value.has(t.term)?picked.value.filter(x=>x.term!==t.term):[...picked.value,t]
 }
 function selectPage(){
  const current=new Set(visible.value.map(t=>t.term))
  const prior=picked.value.filter(t=>!current.has(t.term))
  picked.value=checked.value===visible.value.length?prior:[...prior,...visible.value]
 }
 function destination(t:Term){
  return {path:'/selection/opportunity',query:{term:t.term,period:t.period,kind:t.period?.length===10?'EXACT_WEEK':'EXACT_MONTH',product:matches.value[t.term]?.[0]}}
 }
 watch([last,snapshot],()=>{
  scope.value='all';rank.value='organic';sort.value='volume';ascending.value=false
  picked.value=[];page.value=1;expanded.value=''
 })
 watch(words,rows=>{
  const current=new Set(rows.map(t=>t.term))
  picked.value=picked.value.filter(t=>current.has(t.term))
  if(!current.has(expanded.value))expanded.value=''
 })
 watch(pages,n=>{page.value=Math.min(page.value,n)})
 watch(scope,()=>{page.value=1;expanded.value=''})
 watch(page,()=>{expanded.value=''})
 return {reverse,columns,incomplete,filters,scope,rank,count,picked,keys,visible,ordered,expanded,sort,ascending,sortBy,maxVolume,page,pages,pageNumbers,checked,toggle,selectPage,destination}
}
