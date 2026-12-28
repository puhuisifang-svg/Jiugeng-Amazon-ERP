import {apiRequest} from '@/api/client'
import {monitoringApi} from '@/api/monitoring'
import {createRequestId} from '@/utils/requestId'
import {beijingDate} from '@/utils/dateTime'

export type View='UNREAD'|'PROCESSED'|'ALL'|'ARCHIVE'
export type Choice='UNREAD'|'SEEN'|'ARCHIVE'|'MONITOR'|'CANDIDATE'|'BOTH'
export interface Product{
  asin:string;title:string;imageUrl:string|null;price:number|null;priceType:string|null
  rating:string|null;ratingCount:number|null;provider:string;firstAt:string;listedAt:string|null
  discovery:string|null;sales30:number|null;shops:{id:string;name:string}[];category:string;color:string
}
export interface Variant{product:Product;mark:{choice:Choice;version:number}}
export interface Family{key:string;variants:Variant[]}
export interface Counts{unread:number;processed:number;all:number;archive:number}
export interface Page{items:Family[];counts:Record<string,Counts>;total:number;categories:string[]}
export type Decision='建议关注'|'可入候选'|'暂不优先'|'资料不足'
export interface Answer{decision:Decision;summary:string;feature:string;idea:string;risk:string;next:string}
export interface Task{id:string;key:string;asin:string;state:'QUEUED'|'CLAIMED'|'RETURNED';answer:Answer|null;hasImage:boolean}
export interface History{tasks:Task[];families:Family[];total:number;pending:number}
export const scanPath='/v1/watch/discovery'
export const chosen=(f:Family,id?:string)=>f.variants.find(v=>v.product.asin===id)??f.variants[0]!
export const price=(p:Product)=>p.price==null?'价格待补':(p.priceType==='OFFER_FROM'?'低至 ':'')+'$'+Number(p.price).toFixed(2)
export const stateName=(v:Variant)=>({UNREAD:'待看',SEEN:'已看过',MONITOR:'已加监控',CANDIDATE:'已入候选',BOTH:'已监控且已入候选',ARCHIVE:'历史记录'})[v.mark.choice]
export const handled=(v:Variant)=>!['UNREAD','ARCHIVE'].includes(v.mark.choice)
export const has=(v:Variant,c:Choice)=>v.mark.choice==='BOTH'||v.mark.choice===c||c==='SEEN'&&handled(v)
export const taskLabel=(t?:Task)=>t?.answer?.decision??(t?.state==='CLAIMED'?'分析中':t?'待领取':'AI 快速分析')
export const tone=(a:Answer)=>({'建议关注':'watch','可入候选':'idea','资料不足':'missing','暂不优先':'low'})[a.decision]
export function colorOnly(f:Family){
  const variants=f.variants
  return variants.length>1&&variants.every(v=>v.product.color)&&new Set(variants.map(v=>v.product.color)).size===variants.length&&
    new Set(variants.map(v=>v.product.title.toLowerCase().replace(/\b(black|white|gr[ae]y|blue|green|brown|red|pink|purple|yellow|orange|beige|navy|cream)\b|[黑白灰蓝绿棕红粉紫黄橙米]色/g,''))).size===1
}
export function variantName(f:Family,v:Variant){
  return colorOnly(f)?v.product.color:[v.product.color,v.product.asin].filter(Boolean).join(' · ')
}
export function found(p:Product){
  const d=beijingDate(p.firstAt),today=beijingDate(new Date().toISOString()),yesterday=beijingDate(new Date(Date.now()-86400000).toISOString())
  return (d===today?'今天':d===yesterday?'昨天':d.slice(5))+'发现'
}
export function shopFor(p:Product,id:string){return p.shops.find(s=>s.id===id)??p.shops[0]!}
export function actionName(c:Choice){return c==='MONITOR'?'加入产品监控':c==='CANDIDATE'?'加入候选池':'标为看过'}
export async function forward(p:Product,shop:string,action:'MONITOR'|'CANDIDATE'){
  if(action==='MONITOR'){
    const [row]=await monitoringApi.create({requestId:createRequestId(),asins:[p.asin],tags:[],remark:''})
    if(!row||!['CREATED','EXISTS'].includes(row.status))throw new Error(row?.message||'添加失败')
    return row.status==='EXISTS'?'已在产品监控中':'已添加至产品监控'
  }
  const result=await apiRequest<{reused:boolean}>( '/v1/watch/stores/'+encodeURIComponent(shopFor(p,shop).id)+'/candidates',{method:'POST',body:JSON.stringify({asin:p.asin})})
  return result.reused?'已在候选池中':'已加入候选池'
}
export function message(e:unknown){return e instanceof Error?e.message:'操作失败，请重试'}
