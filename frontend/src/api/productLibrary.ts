import { privatePreview } from './privatePreview'
import {apiRequest,getSessionToken} from './client'
import {runtimeConfig} from '@/config/runtime'
import {createRequestId} from '@/utils/requestId'
import type {Requirement} from './visualDevelopment'
export interface Listing {fields:Record<string,string>;mainId:string;fileIds?:string[];complete:boolean;by?:string;at?:string}
export interface ListingInput extends Listing {market:string;checked:boolean}
export interface Media {id:string;name:string;media:string}
export interface LibraryFile extends Media {kind:string;version:number;group:string;skus:string[];all?:boolean;at:string;size:number;project?:string;draft?:boolean;previous?:string;historical?:boolean;note?:string;approvedBy?:string}
export interface SkuLibrary {projectId?:string;styleId?:string;designId?:string;sampleId?:string;designVersion?:number;erp?:string;erpAssetId?:string;order?:string[];requirements?:Requirement[];specifications?:Requirement[];description?:string;listings?:Record<string,Listing>;listingHistory?:Record<string,Listing[]>}
export interface Library {revision:number;document:{files?:Record<string,LibraryFile>;skus?:Record<string,SkuLibrary>};events:{skuId:string;actor:string;detail:string;time:string;revision:number}[]}
const base=(p:string)=>`/v1/products/${encodeURIComponent(p)}/library`
export const readLibrary=(p:string)=>apiRequest<Library>(base(p))
export const saveLibrary=(p:string,skuId:string,revision:number,action:string,data:object,requestId=createRequestId())=>apiRequest<Library>(base(p),{method:'POST',body:JSON.stringify({skuId,revision,requestId,action,data})})
async function raw(p:string,path:string,file?:File,signal?:AbortSignal){
 const response=await fetch(runtimeConfig.apiBaseUrl+base(p)+'/files'+path,{headers:{Authorization:`Bearer ${getSessionToken()}`,...(file?{'Content-Type':'application/octet-stream'}:{})},...(file?{method:'POST',body:file}:{}),...(signal?{signal}:{})})
 if(!response.ok)throw new Error((await response.json().catch(()=>({}))).message||'资料访问失败，请检查权限或重试')
 return response
}
export async function uploadLibrary(p:string,file:File){return (await (await raw(p,'?name='+encodeURIComponent(file.name),file)).json() as {id:string}).id}
export async function libraryBlob(p:string,id:string,thumb=false,signal?:AbortSignal){
 if(thumb)return privatePreview(base(p)+'/files/'+encodeURIComponent(id)+'?thumbnail=true',signal)
 return (await raw(p,'/'+encodeURIComponent(id)+'?thumbnail=false',undefined,signal)).blob()
}
export function downloadBlob(blob:Blob,name:string){const url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),3000)}
