import {apiRequest} from './client'
import type {OalurData} from './oalur'
import {createRequestId} from '@/utils/requestId'
export type Query=Record<string,unknown> & {kind:string;module:string}
export type Term={term:string;period?:string;reported?:string;searches?:number;searchesRatio?:number;topClickRatio?:number;topConvertRatio?:number;oppIndex?:number;cpcPrice?:number;searchesRank?:number;purchaseRatio?:number;count?:number;per?:number}&NonNullable<OalurData['keywords']>[number]
export type Review={scope?:'父体'|'子体';id:string;asin:string;date:number;title:string;star:number;helpful:number;content:string}
export type Answer<T=Term>={state:'HIT'|'UPDATED'|'MISS'|'EMPTY'|'STALE';note:string;requests:number;observedAt?:string;expiresAt?:string;data?:{rows?:T[];keywords?:Term[];total?:number}|null;subjectId?:string;revision?:number;product?:OalurData}
export type Pool={policy:Record<string,number>;total:number;history:number;products:number;reviews:number;rows:{kind:string;subject:string;at?:string;until:string;negative:boolean;note?:string}[];usage:{module:string;kind:string;outcome:string;count:number}[]}
export type Recent={kind:string;asin:string;term:string;period:string;page:number;label:string;at:string}
export type Saved<T>={key:string;at:string;data:T}
const base='/v1/oalur/'
const put=(data:unknown)=>({method:'PUT',body:JSON.stringify(data)})
export const market={
 query:<T=Term>(q:Query,local=false)=>apiRequest<Answer<T>>(base+'market/'+(local?'local':'query'),{method:'POST',body:JSON.stringify({site:'US',...q})}),
 recent:()=>apiRequest<Recent[]>(base+'market/recent'),
 library:(q:string,page=0)=>apiRequest<{more:boolean;rows:OalurData[]}>(base+'market/library?'+new URLSearchParams({q,page:String(page)})),
 reviews:(asin:string,parent=false)=>apiRequest<Review[]>(base+'market/reviews?asin='+encodeURIComponent(asin)+'&parent='+parent),
 history:(asin:string)=>apiRequest<(OalurData&{day:string})[]>(base+'market/history?asin='+encodeURIComponent(asin)),
 mine:<T>(type:string)=>apiRequest<Saved<T>[]>(base+'market/mine?type='+type),
 save:(type:string,key:string,data:unknown,remove=false)=>apiRequest<void>(base+'market/mine',put({type,key,data,remove})),
 pool:(page=0)=>apiRequest<Pool>(base+'pool?page='+page),
 policy:(settings:Pool['policy'])=>apiRequest<void>(base+'pool',put(settings)),
 monitor:(asin:string)=>apiRequest<{id?:string;status:string;message:string}[]>('/v1/product-monitoring/from-market',{method:'POST',body:JSON.stringify({requestId:createRequestId(),asins:[asin],tags:[],remark:'来自鸥鹭选品'})}),
}
export const states={HIT:'复用数据池',UPDATED:'已更新并入库',MISS:'本地暂无记录',EMPTY:'暂无新数据',STALE:'历史资料'}
export function receipt(r:Pick<Answer,'state'|'note'|'requests'|'observedAt'|'expiresAt'>){
 return [states[r.state],r.requests+' 次外部查询',r.observedAt&&'采集 '+time(r.observedAt),r.expiresAt&&(r.state==='EMPTY'?'下次可查 ':'到期 ')+time(r.expiresAt),r.note].filter(Boolean).join(' · ')
}
export const time=(s?:string)=>s?new Date(s).toLocaleString('zh-CN',{timeZone:'Asia/Shanghai',hour12:false}):'—'
export const num=(v?:number|null,unit='')=>v==null?'—':v.toLocaleString('zh-CN',{maximumFractionDigits:2})+unit
export const usd=(v?:number|null)=>v==null?'—':'$'+v.toFixed(2)
