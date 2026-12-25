import {reactive, type InjectionKey} from 'vue'

export interface ReplyDraft {
  reply:string
  revise:boolean
  photos:{file:File; id?:string}[]
  requestId:string
  error:string
}
export function createDeskState(){
  return reactive({
    drafts:new Map<string,ReplyDraft>(),
    images:new Map<string,string>(),
    reviews:{} as Record<string,{checked:string[];reason:string}>,
    sending:false,
  })
}
export const deskStateKey:InjectionKey<ReturnType<typeof createDeskState>>=Symbol('developmentDesk')
