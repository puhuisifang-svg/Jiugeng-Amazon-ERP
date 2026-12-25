import { apiRequest } from './client'
import type { LaunchItem } from './launch'
export interface Progress {id:string;title:string;owner:string;phase:string;total:number;accepted:number;linked:number}
export interface FollowEntry {operation:string;note:string;author:string;added:string}
export interface CandidateItem extends LaunchItem {
 parked?:boolean;developmentProjectId?:string;referenceProjectId?:string;pictureId?:string;followVersion?:number
 version:number;hasDevelopment?:boolean; observation?:Record<string,unknown>; updatedAt?:string }
export interface CandidateFilters { q:string;state:string;source:string;owner:string;page:number;size:number }
export const candidatesApi={
 draft:(id:string,input:object)=>apiRequest<{id:string}>('/v1/selection/workbench/'+id+'/draft',{method:'POST',body:JSON.stringify(input)}),
 progress:(ids:string[])=>apiRequest<Progress[]>('/v1/development/projects/candidate-progress',{method:'POST',body:JSON.stringify(ids)}),
 follow:(id:string,body:object)=>apiRequest<FollowEntry[]>('/v1/selection/workbench/'+id+'/follow',{method:'POST',body:JSON.stringify(body)}),
 remove:(id:string,version:number)=>apiRequest(`/v1/selection/workbench/${id}?version=${version}`,{method:'DELETE'}),
 list:(f:CandidateFilters)=>apiRequest<{items:CandidateItem[];total:number;counts:Record<string,number>;buckets?:Record<string,number>;owners:string[]}>('/v1/selection/workbench?'+new URLSearchParams({...f,page:String(f.page-1),size:String(f.size)})),
 observation:(id:string)=>apiRequest<{observation:Record<string,unknown>;job:Record<string,unknown>[]}>(`/v1/selection/workbench/${id}/observation`),
 collect:(id:string)=>apiRequest(`/v1/selection/workbench/${id}/collect`,{method:'POST'}),
}
