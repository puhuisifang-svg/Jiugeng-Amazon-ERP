import {apiRequest} from './client'
export interface OalurData {
  asin:string;site:'US';parent?:string;observedAt:string;asOf:string;channel?:'API'|'WEB'
  fieldTimes?:Record<string,string>;stale?:string[];growth?:number;fbaFee?:number;commission?:number;revenue?:number;sellerCount?:number;variants?:number;historicMonth?:string
  availability?:'AVAILABLE'|'UNAVAILABLE';title?:string;brand?:string;listedAt?:string;dimensions?:string;weight?:string;imageUrl?:string;bullets?:string[]
  price?:number;rating?:number;ratingCount?:number;reviewCount?:number;bsr?:number;subBsr?:number
  sales30?:number;last1?:number;purchases?:string;daily?:Record<string,number>;monthly?:Record<string,number>
  keywords?:{term:string;searches30?:number;organic?:number;sponsored?:number;cpc?:number;change?:number;avgDaily?:number;searchVolume?:number}[]
}
export interface OalurSettings {
 automatic:boolean;hour:number;monitoring:boolean;candidates:boolean;revision:number
 monthly:boolean;dailyPoint:boolean;keywords:boolean
}
export interface OalurRun {
 id:string;started:string;finished:string|null;kind:string;state:string;detail:string;total:number;done:number
 sales:number;partial:number;empty:number;skipped:number;failed:number;warnings:number;channel:'API'|'WEB'
}
export interface ErpQuota {
 total:number;consumed:number;requests:number;reserved:number;remaining:number;revision:number;startedAt:string
}
export interface OalurStatus {
 keyState?:'NEW'|'MANAGED'|'EXTERNAL'|'RESTORE'
 erpQuota?:ErpQuota
 settings:OalurSettings;account:string|null;connection:'UNBOUND'|'READY'|'EXPIRED'|'TOKEN_REQUIRED';accessKind:'SHARED'|'DEDICATED'|'APP'|null
 verifiedAt:string|null;completedAt:string|null;installed:boolean;run:OalurRun|null
 remaining:number|null;invokes:number|null;quotaAt:string|null
}
export interface OalurItem {asin:string;title:string;image:string;scope:number;state:string;note?:string|null;data:OalurData|null}
const base='/v1/oalur/'
export const oalurApi={
 status:()=>apiRequest<OalurStatus>(base+'status'),
 initializeKey:(revision:number)=>apiRequest<OalurStatus>(base+'key/initialize?revision='+revision,{method:'POST'}),
 erpQuota:()=>apiRequest<ErpQuota>(base+'erp-quota'),
 setErpQuota:(total:number,revision:number)=>apiRequest<ErpQuota>(base+'erp-quota',{method:'PUT',body:JSON.stringify({total,revision})}),
 runs:()=>apiRequest<OalurRun[]>(base+'runs'),
 items:(page:number)=>apiRequest<{items:OalurItem[];total:number;candidateCount:number}>(base+'items?page='+page),
 useToken:(token:string,revision:number)=>apiRequest<void>(base+'access-token?revision='+revision,{method:'PUT',body:JSON.stringify({token})}),
 authorize:(revision:number,confirmIssue:boolean,credentials?:{appId:string;secret:string})=>apiRequest<void>(base+'application?revision='+revision,{method:'PUT',body:JSON.stringify({useSaved:!credentials,confirmIssue,...credentials})}),
 quota:()=>apiRequest<void>(base+'quota',{method:'POST'}),
 configure:(settings:OalurSettings)=>apiRequest<void>(base+'settings',{method:'PUT',body:JSON.stringify(settings)}),
 estimate:(mode:string)=>apiRequest<number>(base+'estimate?mode='+mode),
 start:(mode='SMART')=>apiRequest<void>(base+'sync'+(mode==='SMART'?'':'?mode='+mode+(mode==='FORCE'?'&confirmed=true':'')),{method:'POST'}),
 facts:(kind:'monitoring'|'candidates',asins:string[])=>apiRequest<Record<string,OalurData>>(base+kind,{method:'POST',body:JSON.stringify(asins)}),
}
export const syncError=(e:unknown)=>e instanceof Error?e.message:'同步请求失败，请重试'

export function runMessage(detail:string){
 return detail==='鸥鹭 API 暂时无法访问，请检查网络后重试'
  ?'上次同步未完成，旧版未记录接口错误码。':detail
}
