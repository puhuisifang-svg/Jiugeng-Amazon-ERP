import { privatePreview } from './privatePreview'
import {apiRequest,getSessionToken} from './client'
import {runtimeConfig} from '@/config/runtime'
import {createRequestId} from '@/utils/requestId'
export interface Style {id:string;name:string;color?:string;width?:string;height?:string;size?:string}
export interface Requirement {id:string;name:string;value?:string;required?:boolean}
export interface ProjectDocument {styleDesignIds?:Record<string,string>;idea?:string;target?:string;sourceKind?:string;analysis?:Record<string,string>;analysisOrigins?:Record<string,string>;sourceSnapshot?:string;sourceCandidateId?:string;sourceTransferNote?:string;goal?:string;market?:string;category?:string;endDate?:string;sourceUrl?:string;asin?:string;coverId?:string;finalSamples?:Record<string,string>;styles:Style[];requirements:Requirement[];specifications:Requirement[]}
export interface Project {id:string;title:string;ownerId:string;state:string;stage:string;revision:number;document:ProjectDocument;updatedAt:string}
export interface DevFile {id:string;name:string;category:string;styleId?:string;mediaType:string;sizeBytes:number;previewId?:string;sortOrder:number;sha256:string}
export interface SampleResult {styleId:string;photoIds:string[];conclusion:string;evidence:string;reason:string;final:boolean;checks?:{requirementId:string;result:string;note:string}[]}
export interface EntryDocument {name?:string;description?:string;styles?:Style[];requirements?:Requirement[];specifications?:Requirement[];previewIds?:string[];sourceIds?:string[];noSourceReason?:string;designId?:string;supplier?:string;status?:string;sentDate?:string;receivedDate?:string;results?:SampleResult[];reason?:string;reviewer?:string;confirmedBy?:string;confirmedAt?:string;actor?:string;action?:string;detail?:string;fileId?:string;x?:number;y?:number;ownerId?:string;required?:boolean;reply?:string;error?:string;receiver?:string;productName?:string;completedAt?:string;[key:string]:unknown}
export interface Entry {id:string;kind:string;state:string;sequence:number;document:EntryDocument;createdAt:string}
export interface Bundle {project:Project;owner:string;records:Entry[];files:DevFile[];readiness:string[]}
export const devStates:Record<string,string>={DRAFT:'草稿',PENDING:'待确认',ACTIVE:'开发中',PAUSED:'已暂停',COMPLETED:'已完成',TERMINATED:'已终止'}
export const devStages:Record<string,string>={DESIGN:'设计方案',SAMPLE:'打样验收',HANDOVER:'定型交接'}
export const fileCategories:Record<string,string>={REFERENCE:'参考图',PRODUCT:'产品图',DESIGN:'设计预览',SOURCE:'设计源稿',SAMPLE:'样品实拍',HANDOVER:'交接资料'}
const base='/v1/development/projects'
export const visualDevelopment={
 list:(query:Record<string,string|number>)=>apiRequest<{items:{project:Project;owner:string;fileCount:number;nextAction:string}[];total:number}>(base+'?'+new URLSearchParams(Object.entries(query).map(([k,v])=>[k,String(v)]))),
 get:(id:string)=>apiRequest<Bundle>(`${base}/${id}`),
 employees:()=>apiRequest<{id:string;name:string}[]>(`${base}/employees`),
 create:(input:object)=>apiRequest<{id:string}>(base,{method:'POST',body:JSON.stringify(input)}),
 command:(id:string,input:object)=>apiRequest<Bundle&{deleted?:boolean}>(`${base}/${id}/commands`,{method:'POST',body:JSON.stringify(input)}),
 metadata:(id:string,file:string,input:object)=>apiRequest<Bundle>(`${base}/${id}/files/${file}`,{method:'PUT',body:JSON.stringify(input)}),
 export:(id:string)=>apiRequest<{id:string}>(`${base}/${id}/exports`,{method:'POST'}),
 exportState:(id:string,job:string)=>apiRequest<Entry>(`${base}/${id}/exports/${job}`),
 candidate:(id:string)=>apiRequest<{id:string}>(`${base}/candidate/${id}`),
}
export async function devBlob(path:string,signal?:AbortSignal){
 if(path.endsWith('/thumbnail'))return privatePreview(base+'/'+path,signal)
 const response=await fetch(`${runtimeConfig.apiBaseUrl}${base}/${path}`,{headers:{Authorization:`Bearer ${getSessionToken()}`},...(signal?{signal}:{})});if(!response.ok)throw new Error('文件加载失败，请重试');return response.blob()}
export async function devDownload(path:string,name:string){const blob=await devBlob(path),url=URL.createObjectURL(blob);const a=document.createElement('a');a.href=url;a.download=name;a.click();setTimeout(()=>URL.revokeObjectURL(url),1000)}
interface UploadState {id:string;offset:number;state:string}
export async function uploadDevelopmentFile(project:string,file:File,category:string,styleId:string,progress:(n:number)=>void){
 const key=`jg.development.upload:${project}:${category}:${styleId}:${file.name}:${file.size}:${file.lastModified}`;let id=localStorage.getItem(key)||createRequestId();localStorage.setItem(key,id)
 let state=await apiRequest<UploadState>(`${base}/${project}/uploads`,{method:'POST',body:JSON.stringify({id,name:file.name,size:file.size,category,styleId})})
 if(['EXPIRED','REMOVED'].includes(state.state)){id=createRequestId();localStorage.setItem(key,id);state=await apiRequest<UploadState>(`${base}/${project}/uploads`,{method:'POST',body:JSON.stringify({id,name:file.name,size:file.size,category,styleId})})}
 while(state.state==='UPLOADING'&&state.offset<file.size){const offset=state.offset,body=file.slice(offset,offset+4*1024*1024);const response=await fetch(`${runtimeConfig.apiBaseUrl}${base}/${project}/uploads/${id}?offset=${offset}`,{method:'PUT',headers:{Authorization:`Bearer ${getSessionToken()}`,'Content-Type':'application/octet-stream'},body});if(!response.ok){const e=await response.json().catch(()=>({}));throw new Error(e.message||'上传中断，点击重试继续')}state=await response.json() as UploadState;progress(Math.round(state.offset/file.size*100))}
 await apiRequest(`${base}/${project}/uploads/${id}/complete`,{method:'POST'});localStorage.removeItem(key);progress(100);return id
}
