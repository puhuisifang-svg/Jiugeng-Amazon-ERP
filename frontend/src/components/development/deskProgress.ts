import type {Bundle,Project,Style} from '@/api/visualDevelopment'
import type {Handover} from '@/api/developmentHandover'
import {ticketsFor,awaitingAck} from './sampling'
export interface DeskJob {kind:'analysis'|'design'|'listing';styleId:string;state:string}
export const tabs={overview:'项目总览',analysis:'选品分析',design:'设计图纸',sampling:'打样跟进',listing:'上架素材',handover:'定样入库'}
export const source=(p:Project)=>p.document.sourceCandidateId?'候选池':p.document.sourceUrl||p.document.asin?'商品链接':'自己的创意'
export const jobStatus=(j:DeskJob)=>j.state==='RETURNED'?'草稿待核对':j.state==='QUEUED'?'待人工领取':'已领取'
export const phase=(p:Project)=>p.state==='PAUSED'?'已暂缓':p.state==='TERMINATED'?'已终止':p.state==='COMPLETED'?'已完成':p.document.styles?.length&&p.document.styles.every(s=>p.document.finalSamples?.[s.id])?'已定样':p.stage==='SAMPLE'?'打样中':p.stage==='HANDOVER'?'定样中':p.document.analysis?.confirmed==='yes'?'待设计':'待分析'
export function shade(s:Style){
 const v=s.color||''
 if(/^#[0-9a-f]{6}$/i.test(v))return v
 return Object.entries({'黑':'#343a45','灰':'#9ba8b0','沙':'#c4a783','蓝':'#517dc2','绿':'#6a9f89','白':'#fafafa','红':'#d36363','粉':'#e5b5bf','棕':'#8e6959'}).find(([k])=>(v+s.name).includes(k))?.[1]||'#c0cede'
}
export function progress(b:Bundle,rows:Handover[]){
 const d=b.project.document
 const current=b.records.find(e=>e.kind==='DESIGN'&&e.state==='CONFIRMED')
 const samples=b.records.filter(e=>e.kind==='SAMPLE'&&e.state!=='SUPERSEDED').sort((a,b)=>b.sequence-a.sequence)
 return d.styles.map(s=>{
  const receipt=rows.find(r=>r.styleId===s.id)
  const final=d.finalSamples?.[s.id]
  const sample=samples.find(e=>final?e.id===final:e.document.styleId===s.id||e.document.results?.some(r=>r.styleId===s.id))
  const designId=receipt?.designId||sample?.document.designId||d.styleDesignIds?.[s.id]
  const design=b.records.find(e=>e.kind==='DESIGN'&&e.id===designId)
  const notes=sample?ticketsFor(b,sample):[]
  const question=notes.find(n=>n.state==='OPEN')||b.records.find(n=>n.kind==='ANNOTATION'&&n.state==='OPEN'&&n.document.styleId===s.id&&n.document.sampleId&&!sample)
  const review=sample?.state==='RECEIVED'
  const waived=b.records.some(e=>e.kind==='EXEMPTION'&&e.document.designId===(designId||current?.id)&&Array.isArray(e.document.styleIds)&&e.document.styleIds.includes(s.id))
  const status=receipt||final?'已定样':question?'工单待答复':review?'待验收':waived?'免打样':!sample?'未下发':sample.state==='REVIEWED'?'待改样':notes.some(awaitingAck)?'答复待确认':sample.document.startedAt?'制作中':'待开始'
  const listing=b.records.filter(e=>e.kind==='LISTING'&&e.document.styleId===s.id).sort((a,b)=>b.sequence-a.sequence).find(e=>e.document.market===(d.market||'US'))
  const label=listing?.document.complete?'已定稿':listing?'草稿中':'待准备'
  const [action,target]=receipt?[receipt.locationCode?'查看资料':'登记库位','handover']:final?['确认建档','handover']:question?['答复工单','reply']:review?['验收样品','review']:sample?['查看打样','sampling']:current?['安排打样','issue']:d.analysis?.confirmed==='yes'?['去设计','design']:['去分析','analysis']
  return {...s,sample,listing,notes,version:receipt?.designVersion||design?.sequence,round:receipt?.sampleRound||sample?.document.round||sample?.sequence,question,review,receipt,final,status,label,action:action!,target:target!,design:design||current}
 })
}

export const standardColors = [{name:'炭黑',hex:'#343a45'},{name:'雾灰',hex:'#9ba8b0'},{name:'浅沙',hex:'#c4a783'}]
