import {session} from '@/state/session'
import {safeLink} from '@/utils/candidatePresentation'
import type {ProjectDocument} from '@/api/visualDevelopment'

export function candidateReference(doc:ProjectDocument) {
 if(!doc.sourceCandidateId||!session.canAccess(['selection.read']))return
 try{
  const raw=JSON.parse(doc.sourceSnapshot||'{}')
  const file=Array.isArray(raw.attachments)?raw.attachments.find((x:{name:string})=>/\.(png|jpe?g)$/i.test(x.name))?.id:undefined
  const fallbackUrl=safeLink(raw.oalur?.imageUrl)||safeLink(raw.observation?.oalurImageUrl)
  const url=safeLink(raw.workspace?.imageUrl)||safeLink(raw.observation?.imageUrl)||fallbackUrl
  if(file||url)return {id:doc.sourceCandidateId,file:file as string|undefined,url,fallbackUrl,title:'候选参考图'}
 }catch{ /* Older projects need not have a structured source. */ }
}
