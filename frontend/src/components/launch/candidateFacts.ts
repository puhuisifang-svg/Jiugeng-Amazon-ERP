import {marketTitle,missingMarketValue} from '../oalur/marketFacts'
import type { CandidateItem } from '@/api/candidates'
import { safeLink } from '@/utils/candidatePresentation'

export const channels:Record<string,string>={MONITOR:'产品监控',PHOTO:'图片选品',IDEA:'原创灵感',LINK:'其他平台',AMAZON:'亚马逊'}
export function sourceLabel(x:CandidateItem){return x.source==='WATCH'?'上新监控':channels[String(x.document.channel)]||(x.asin?'亚马逊':'其他来源')}
export function candidateTitle(x:CandidateItem,latest?:string){
 return marketTitle(x.asin,x.document.name,x.title,x.observation?.title,latest)
}
export const picture=(x:CandidateItem)=>safeLink(x.document.imageUrl)||safeLink(x.observation?.imageUrl)
export function alternatePicture(x:CandidateItem){
 const primary=picture(x)
 return [safeLink(x.observation?.imageUrl),safeLink(x.observation?.oalurImageUrl)].find(url=>url&&url!==primary)
}
export const projectId=(x:CandidateItem)=>x.developmentProjectId||x.referenceProjectId
export const canAssess=(x:CandidateItem)=>!x.hasDevelopment&&!x.developmentProjectId
export const candidateStatus=(x:CandidateItem)=>!canAssess(x)?'已转开发':x.parked?'暂不做':'待挑选'
// An observed zero is meaningful. Empty form values should fall back to the next source.
export function firstFact(...values:unknown[]){
 const selected=values.find(v=>(typeof v==='number'&&Number.isFinite(v))||(typeof v==='string'&&!missingMarketValue(v)))
 return selected===undefined?(values.at(-1)==='—'?'—':''):String(selected)
}
export function supplementDate(o:Record<string,unknown>|undefined,key:string){
 const field=key==='referencePrice'?'price':key
 const times=o?.oalurFieldTimes as Record<string,string>|undefined
 const source=field==='salesValue'?'purchases':field==='rank'?(String(o?.rank).includes('小类')?'subBsr':'bsr'):field
 return Array.isArray(o?.oalurFields)&&o.oalurFields.includes(field)?firstFact(times?.[source],o.oalurObservedAt).slice(0,10):''
}
export function supplementNote(x:CandidateItem){
 const names={referencePrice:'售价',rating:'评分',ratingCount:'评分数',salesValue:'子体购买',rank:'排名',imageUrl:'主图'}
 const sources=Object.entries(names).flatMap(([key,label])=>{
  const date=firstFact(x.document[key])?firstFact(x.document['oalurDate_'+key]):supplementDate(x.observation,key)
  return date?[label+' '+date]:[]
 })
 return sources.length?'鸥鹭补充 · '+sources.join('、'):''
}
export function facts(x:CandidateItem){
 const d=x.document,o=x.observation||{}
 return {price:firstFact(d.referencePrice,firstFact(o.price)?[o.price,o.currency].filter(v=>v!=null).join(' '):'','—'),
  rating:firstFact(d.rating,o.rating,'—'),count:firstFact(d.ratingCount,o.ratingCount,'—'),
  sales:firstFact(d.salesValue,o.salesValue,o.monthlySales,o.purchasedLastMonth,'—'),
  rank:firstFact(d.rank,o.rank,'—'),date:firstFact(d.observedAt,o.observedAt,o.oalurObservedAt).slice(0,10),supplement:supplementNote(x)}
}
export const compactReference=(x:CandidateItem)=>({id:x.id,title:x.title,asin:x.asin||'',...facts(x),reason:String(x.document.reason||'').slice(0,600),conclusion:String(x.document.conclusion||'').slice(0,600)})
export function readError(e:unknown){return e instanceof Error?e.message:'操作失败，请重试'}
