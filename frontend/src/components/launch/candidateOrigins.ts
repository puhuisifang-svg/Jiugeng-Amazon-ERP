import {ref,watch} from 'vue'
import {apiRequest} from '@/api/client'
import type {Document} from '@/api/launch'

export type Adoption={id:string;answer:Record<string,string>}
type Origin='AI'|'AI_EDITED'|'REVISED'
type Sources=Record<string,Origin>
export const originLabels:Record<Origin,string>={AI:'AI 建议',AI_EDITED:'AI 建议 · 已调整',REVISED:'AI 采纳后已修改'}
export function useCandidateOrigins(id:()=>string,version:()=>number,saved:()=>Document){
  const sources=ref<Sources>({})
  const pending=ref<Record<string,string>>({})
  watch([id,version],async([candidate,revision],_,cleanup)=>{
    sources.value={}
    pending.value={}
    if(!candidate||revision<1)return
    const controller=new AbortController()
    cleanup(()=>controller.abort())
    try{
      const result=await apiRequest<{version:number;fields:Sources}>(
        '/v1/development/codex/candidate-origins/'+encodeURIComponent(candidate),{signal:controller.signal})
      if(!controller.signal.aborted&&result.version===revision)sources.value=result.fields
    }catch{
      // Unavailable or unmatched evidence must not turn historical text into an AI claim.
    }
  },{immediate:true})
  function adopt(fields:Record<string,string>,source:Adoption){
    const markers:Record<string,string>={}
    for(const key of Object.keys(fields)){
      if(!Object.hasOwn(source.answer,key))continue
      markers['codexAdopted_'+key]=source.id
      pending.value[key]=source.answer[key]!
    }
    return markers
  }
  function badge(key:string,value:unknown){
    const text=String(value??'').trim()
    if(!text)return ''
    const original=pending.value[key]
    if(original!=null)return original.trim()===text?originLabels.AI:originLabels.AI_EDITED
    const origin=sources.value[key]
    if(!origin)return ''
    return text===String(saved()[key]??'').trim()?originLabels[origin]:originLabels.REVISED
  }
  return {adopt,badge}
}
