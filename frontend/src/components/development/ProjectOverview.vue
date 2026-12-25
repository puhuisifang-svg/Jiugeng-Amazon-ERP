<script setup lang="ts">
import {computed,ref,inject,nextTick} from 'vue'
import {type Bundle} from '@/api/visualDevelopment'
import type {Handover} from '@/api/developmentHandover'
import {jobStatus,progress,shade,tabs,type DeskJob} from './deskProgress'
import DeskIcon from './DeskIcon.vue'
import OverviewNote from './OverviewNote.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import {candidateReference} from './candidateReference'
import CandidatePicture from '../launch/CandidatePicture.vue'
import {session} from '@/state/session'
import type {Listing} from '@/api/productLibrary'
import WorkOrderReply from './WorkOrderReply.vue'
import SamplingDrawing from './SamplingDrawing.vue'
import {imageIds} from './sampling'
import {marketName} from './assetMarkets'
import {createDeskState,deskStateKey} from './workOrderDrafts'
const props=defineProps<{bundle:Bundle;rows:Handover[];jobs:DeskJob[];styleId:string;writable:boolean;writer:boolean;reviewer:boolean}>()
const emit=defineEmits<{sourcePreview:[];go:[page:string,id?:string];preview:[id:string];pick:[id:string];job:[j:DeskJob];changed:[bundle:Bundle];dirty:[value:boolean]}>()
const p=computed(()=>props.bundle.project)
const styles=computed(()=>progress(props.bundle,props.rows))
const current=computed(()=>styles.value.find(s=>s.id===props.styleId)||styles.value[0])
const ready=computed(()=>p.value.document.analysis?.confirmed==='yes')
const multiple=computed(()=>styles.value.length>1)
const inactive=computed(()=>['PAUSED','TERMINATED','COMPLETED'].includes(p.value.state))
const approved=computed(()=>props.bundle.records.find(e=>e.kind==='DESIGN'&&e.state==='CONFIRMED'))
type Row=ReturnType<typeof progress>[number]
const desk=inject(deskStateKey,createDeskState,true)
const canvas=ref<HTMLElement>()

const canFactory=computed(()=>session.canAccess(['dashboard.read']))
const byId=computed(()=>new Map(props.bundle.files.map(f=>[f.id,f])))
const originImage=computed(()=>candidateReference(p.value.document))
const sources=computed(()=>props.bundle.files.filter(f=>['PRODUCT','REFERENCE'].includes(f.category)).map(f=>f.id))
function filesFor(s:Row){
 const result=s.sample?.document.results?.find(r=>r.styleId===s.id)
 const photos=s.receipt?.photoIds??result?.photoIds??[]
 const drawings=s.sample?.document.previewIds??s.design?.document.previewIds??[]
 const dims=s.receipt?.dimensionFileIds??imageIds(s.design?.document.dimensionIds)
 const order=[...photos,...drawings,p.value.document.coverId,...sources.value]
 return [...new Set(order)].flatMap(id=>{
   const file=id&&byId.value.get(id)
   if(!file||file.styleId&&file.styleId!==s.id||!file.mediaType.startsWith('image/'))return []
   const label=photos.includes(file.id)?'样品实拍'+(photos.length>1?' '+(photos.indexOf(file.id)+1):''):dims.includes(file.id)?'尺寸图':file.name.replace(/\.[^.]+$/,'')
   return [{...file,label}]
 })
}
const pictures=computed(()=>new Map(styles.value.map(s=>[s.id,filesFor(s)])))
function thumb(s:Row){
 const list=pictures.value.get(s.id)||[]
 return list.find(f=>/实拍|立体|效果/.test(f.label))||list[0]
}
const gallery=computed(()=>pictures.value.get(current.value?.id||'')||[])
const ticket=computed(()=>current.value?.question)
const key=computed(()=>[p.value.id,current.value?.id,current.value?.sample?.id,current.value?.sample?.state,ticket.value?.id].join('/'))
const picture=computed(()=>gallery.value.find(f=>f.id===(desk.images.get(key.value)||ticket.value?.document.fileId))||gallery.value[0])
const pin=computed(()=>{
 const q=ticket.value?.document
 return q&&q.fileId===picture.value?.id&&typeof q.x==='number'&&typeof q.y==='number'?{x:q.x,y:q.y}:undefined
})
async function locate(){
 const id=ticket.value?.document.fileId
 if(!id||!gallery.value.some(f=>f.id===id)){emit('go','reply',current.value?.id);return}
 desk.images.set(key.value,id)
 await nextTick()
 canvas.value?.scrollIntoView?.({block:'nearest'})
 canvas.value?.focus({preventScroll:true})
}
const reply=computed(()=>current.value?.notes.filter(n=>n.document.reply).at(-1)?.document.reply)
const listingProgress=computed(()=>{
 const data=current.value?.listing?.document as Listing|undefined
 const fields=data?.fields||{}
 return [!!data?.mainId,...['title','bullets','description','keywords','intro','ad','aplus'].map(k=>!!fields[k]?.trim())]
})
function step(s:Row){
 if(s.question)return '待答复'
 if(s.receipt)return s.receipt.locationCode?'已入库':'待入库'
 if(s.final)return '待交接'
 if(!s.sample&&!approved.value)return ready.value?'待设计':'待分析'
 return s.status
}
const tone=(s:Row)=>s.question?'var(--warm)':s.final?'var(--good)':s.review?'var(--ind)':s.version?'var(--brand)':'var(--sub)'
const assessing=computed(()=>!ready.value&&!approved.value&&!current.value?.sample&&!current.value?.final&&!current.value?.receipt&&!ticket.value&&!inactive.value)
const idea=computed(()=>p.value.document.analysis?.decision?.trim()||p.value.document.idea?.trim()||'')
const direction=computed(()=>(p.value.document.analysis?.improvement??p.value.document.goal??p.value.document.target??'').trim())
const notes=computed(()=>{
 const d=p.value.document,a=d.analysis
 return [
  {key:'decision',title:'选品依据',text:idea.value||'尚未记录选品依据'},
  {key:'improvement',title:'改款方向',text:direction.value||'还没有改款想法，可在选品分析中补充。'},
  {key:'risk',title:'风险核查',text:a?.risk?.trim()||'尚未记录风险线索'},
  ...(a?.proof?.trim()?[{key:'proof',title:'人工核查意见',text:a.proof}]:[]),
 ].map(n=>({...n,origin:d.analysisOrigins?.[n.key]}))
})
const actionHint=computed(()=>{
 if(!props.writable)return '查看市场依据、改款方向和人工核查记录。'
 if(!direction.value)return '先写清准备怎么改，再记录人工核查依据。'
 if(!p.value.document.analysis?.proof?.trim())return '核对改款方向，补充人工核查依据后即可进入设计。'
 return '核对已填写的依据，在选品分析中确认后进入设计。'
})
const canIssue=computed(()=>props.writable&&p.value.state==='ACTIVE'&&!!approved.value)
function rowTarget(s:Row){
 if(inactive.value)return 'history'
 if(s.target==='issue'&&(!canIssue.value||s.status==='免打样'))return 'sampling'
 if((s.target==='review'&&(!props.reviewer||!props.writable))||(s.target==='reply'&&!props.writable))return 'sampling'
 return s.target
}
const nextStep=computed(()=>{
 const s=current.value
 if(inactive.value)return {title:p.value.state==='PAUSED'?'项目已暂缓':p.value.state==='COMPLETED'?'项目已完成':'项目已终止',hint:p.value.state==='PAUSED'?'在项目记录中查看暂缓原因和恢复操作。':'可查阅项目资料和历史记录。',cta:'查看项目记录',page:'history'}
 if(!s)return {title:'项目款式',hint:'先确定产品方向，再添加需要设计的款式。',cta:ready.value?(props.writable?'添加款式':'查看款式'):'查看选品分析',page:ready.value?'styles':'analysis'}
 if(s.receipt)return {title:s.receipt.locationCode?'已交接入库':'定样已交接',hint:[s.receipt.productName,s.receipt.skuCode,s.receipt.sampleRemoved?'样品已移除':s.receipt.locationCode?'库位 '+s.receipt.locationCode:'尚未登记库位'].join(' · '),cta:s.receipt.locationCode||!props.writable?'查看交接回执':'登记库位',page:'handover'}
 if(s.final)return {title:'实样已通过',hint:'确认图纸和合格实拍已就绪。交接时可以创建产品及 SKU，或关联现有档案。',cta:props.writable?'定样交接':'查看交接资料',page:'handover'}
 if(s.review)return {title:'样品已回传',hint:'对照本轮确认图，逐项核对打样要求。',cta:rowTarget(s)==='review'?'打开对照验收':'查看样品',page:rowTarget(s)}
 if(s.sample)return {title:'打样跟进',hint:String(s.sample.document.workNote||s.design?.document.description||s.sample.document.results?.[0]?.reason||s.status),cta:'查看打样进度',page:'sampling'}
 if(!approved.value)return {title:'准备设计图纸',hint:'确认成品尺寸、材料和制作要求，选好需要先试的款式。',cta:'进入设计图纸',page:'design'}
 if(s.status==='免打样')return {title:'已确认免打样',hint:'此款按已确认的图纸免打样。',cta:'查看打样记录',page:'sampling'}
 return {title:'准备打样',hint:'可共用图纸 V'+approved.value.sequence+'，只下发这次选中的款式。',cta:canIssue.value?'选款打样':'查看打样',page:canIssue.value?'issue':'sampling'}
})
function updated(next:Bundle){
 emit('changed',next)
}
const tasks=computed(()=>{
 const list:{title:string;detail:string;label:string;page:string;icon:string;id:string;tone:string;job?:DeskJob}[]=[]
 function add(title:string,detail:string,label:string,page:string,icon=page,id='',tone='info',job?:DeskJob){list.push({title,detail,label,page,icon,id,tone,...(job?{job}:{})})}
 if(inactive.value||!multiple.value)return list
 for(const s of styles.value)if(s.question)add('工厂等答复 · '+s.name,s.question.document.description||'查看工单',props.writable?'答复':'查看',rowTarget(s),'issue',s.id,'warn')
 for(const s of styles.value){
 if(s.review)add('验收样品 · '+s.name,'第 '+s.round+' 轮实拍已回传'+(s.version?'，按 V'+s.version+' 对照':''),rowTarget(s)==='review'?'验收':'查看',rowTarget(s),'sampling',s.id)
 if(props.writable&&s.final&&!s.receipt)add('定样并确认 SKU',s.name,'建档','handover','handover',s.id,'ok')
 if(props.writable&&s.receipt&&!s.receipt.locationCode)add('补充样品库位',s.name,'登记','handover','handover',s.id,'ok')
 }
 for(const j of props.jobs)add(tabs[j.kind]+' · '+jobStatus(j),j.state==='RETURNED'?'逐项比较，保留或修改原稿':'在开发机 Codex 手动处理','查看',j.kind,'codex',j.styleId,'info',j)
 const pending=styles.value.find(s=>!s.version&&!s.final&&s.status!=='免打样')
 if(canIssue.value&&pending&&list.length<3)add('选款打样',pending.name,'去安排','issue','send',pending.id)
 const listing=styles.value.find(s=>s.version&&s.label!=='已定稿')
 if(props.writable&&listing&&list.length<3)add(listing.final?'按实样核定上架素材':'打样期间可先准备上架素材',listing.name+' · 标题、五点、图片、视频与高级 A+','看素材','listing','listing',listing.id,'ok')
 return list
})
</script>
<template>
  <details
    v-if="multiple"
    class="npd all-progress"
  >
    <summary>查看 {{ styles.length }} 款进度对照 <span v-if="tasks.length">待处理 {{ tasks.length }} 项</span></summary>
    <div class="pad stack">
      <div>
        <section
          v-if="tasks.length"
          class="box workqueue"
        >
          <div class="spread">
            <h2>待处理事项</h2><button
              v-if="writer"
              class="link"
              @click="emit('go','new')"
            >
              <DeskIcon name="plus" />新建项目
            </button>
          </div>
          <button
            v-for="t in tasks"
            :key="t.id+t.title"
            class="queueLine"
            @click="t.job?emit('job',t.job):emit('go',t.page,t.id)"
          >
            <span
              class="qGlyph"
              :class="t.tone"
            ><DeskIcon
              :name="t.icon"
              :size="18"
            /></span><span><strong>{{ t.title }}</strong><small>{{ t.detail }}</small></span><span class="qgo">{{ t.label }}<DeskIcon
              name="next"
              :size="14"
            /></span>
          </button>
        </section>
      </div>
      <section class="box vlist">
        <div class="spread">
          <h2>款式进度<span class="matrixCount">{{ styles.length }} 款</span></h2>
          <div class="row">
            <button
              class="back"
              @click="emit('go','styles')"
            >
              <DeskIcon name="layers" />{{ writable?'管理款式':'查看款式' }}
            </button>
            <button
              v-if="writable&&(!approved||canIssue)"
              class="go"
              @click="emit('go',approved?'issue':ready?'design':'analysis')"
            >
              <DeskIcon :name="approved?'send':'next'" />{{ approved?'选款打样':ready?'确认图纸':'选品分析' }}
            </button>
          </div>
        </div>
        <div class="vgrid header">
          <span>款式 / 尺寸（cm）</span><span>图纸与轮次</span><span>打样进度</span><span>上架素材</span><span>样品库位</span><span>下一步</span>
        </div>
        <div
          v-for="s in styles"
          :key="s.id"
          class="vgrid"
          :class="{selected:current?.id===s.id}"
        >
          <button
            class="rowname"
            :aria-pressed="current?.id===s.id"
            @click="emit('pick',s.id)"
          >
            <span
              class="swatch"
              :style="{background:shade(s)}"
            /><b>{{ s.name.split(' · ')[0] }}</b><span>{{ s.name.split(' · ').slice(1).join(' · ')||s.size }}</span>
          </button>
          <span class="subtle">{{ s.version?'V'+s.version+(s.round?' · 第 '+s.round+' 轮':''):'未下发' }}</span>
          <button
            class="cell"
            @click="emit('go','sampling',s.id)"
          >
            <span class="mLabel">打样</span><span
              class="pill"
              :class="s.question?'warn':s.final?'ok':s.version?'info':''"
            >{{ s.status }}</span>
          </button>
          <button
            class="cell"
            @click="emit('go','listing',s.id)"
          >
            <span class="mLabel">上架素材</span><span :class="{'pill ok':s.label==='已定稿'}">{{ s.label }}</span>
          </button>
          <button
            class="cell"
            @click="emit('go','handover',s.id)"
          >
            <span class="mLabel">留样</span>{{ s.receipt?.locationCode||(s.receipt?'待入库':s.final?'待建档':'—') }}
          </button>
          <button
            class="plain endBtn"
            @click="emit('go',rowTarget(s),s.id)"
          >
            {{ inactive?'查看记录':rowTarget(s)!==s.target?'查看打样':!writable?'查看':s.action }}
          </button>
        </div>
      </section>
    </div>
  </details>
  <div class="ndx style-overview">
    <div class="narea">
      <div
        class="nwork"
        :class="{solo:!multiple,assessing}"
      >
        <aside
          v-if="multiple"
          class="nbox nrail"
          aria-label="项目款式"
        >
          <div class="nl nbetween nrailhead">
            <h3>项目款式<small>{{ styles.length }} 款</small></h3>
            <button
              class="nicon"
              :aria-label="writable?'管理款式':'查看款式'"
              @click="emit('go','styles')"
            >
              <DeskIcon name="design" />
            </button>
          </div>
          <div class="style-items">
            <button
              v-for="s in styles"
              :key="s.id"
              class="nstyle"
              :aria-pressed="current?.id===s.id"
              :disabled="desk.sending"
              @click="emit('pick',s.id)"
            >
              <span class="nmini"><DevelopmentImage
                v-if="thumb(s)"
                :project="p.id"
                :file="thumb(s)?.id"
                :alt="s.name"
              /><span
                v-else
                class="nswatch"
                :style="{'--tone':shade(s)}"
              /></span>
              <span class="ngrow"><strong>{{ s.name.split(' · ')[0] }}</strong><small>{{ s.name.split(' · ').slice(1).join(' · ')||s.size }}</small>
                <span
                  class="nstext"
                  :style="{'--t':tone(s)}"
                ><span class="ndot" />{{ step(s) }}</span>
              </span><DeskIcon
                v-if="current?.id===s.id"
                name="next"
                :size="14"
              />
            </button>
          </div>
          <div
            v-if="writable"
            class="nrailfoot"
          >
            <button
              class="nquiet nblock"
              @click="emit('go','styles')"
            >
              <DeskIcon name="plus" />添加款式
            </button>
          </div>
        </aside>
        <section class="nbox nmain">
          <div class="nl nbetween nmainhead">
            <div
              v-if="assessing"
              class="nl project-origin"
            >
              <span
                v-if="p.document.sourceCandidateId"
                class="origin-tag"
              >来自候选池</span>
              <span>{{ marketName(p.document.market||'US') }}</span>
              <span v-if="bundle.owner">负责人 {{ bundle.owner }}</span>
              <span v-if="p.document.endDate">计划完成 {{ p.document.endDate }}</span>
            </div>
            <div
              v-else-if="current"
              class="nl"
            >
              <span
                class="nswatch"
                :style="{'--tone':shade(current)}"
              /><h2>{{ current.name }}</h2>
              <small v-if="current.design">图纸 V{{ current.design.sequence }}{{ current.round?' · 第 '+current.round+' 轮':'' }}</small>
            </div>
            <h2 v-else>
              {{ p.title }}
            </h2>
            <button
              v-if="!multiple"
              class="nlink manage-style"
              @click="emit('go','styles')"
            >
              <DeskIcon name="layers" />{{ assessing && current?.name && current.name!=='默认款'?current.name+' · ':'' }}{{ writable?'管理款式':'查看款式' }}
            </button>
            <button
              v-else-if="!assessing&&approved"
              class="nlink"
              @click="emit('go','design',current?.id)"
            >
              <DeskIcon name="design" />查看图纸
            </button>
          </div>
          <div class="nmid">
            <div class="nview">
              <figure
                v-if="picture"
                ref="canvas"
                tabindex="-1"
                class="nscene"
                :class="{grid:picture.category==='DESIGN'}"
              >
                <SamplingDrawing
                  :project="p.id"
                  :file="picture.id"
                  :alt="picture.name"
                  :marking="false"
                  :point="pin"
                  @zoom="emit('preview',picture.id)"
                />
                <span class="ncaption">{{ picture.label }}</span>
                <button
                  class="nexpand"
                  aria-label="放大当前款图纸"
                  @click="emit('preview',picture.id)"
                >
                  <DeskIcon name="zoom" />
                </button>
              </figure>
              <button
                v-else-if="originImage"
                class="nscene source-photo"
                aria-label="放大候选参考图"
                @click="emit('sourcePreview')"
              >
                <CandidatePicture
                  v-bind="originImage"
                  gallery
                />
                <span class="ncaption">候选参考图</span>
                <span class="nexpand"><DeskIcon name="zoom" /></span>
              </button>
              <button
                v-else
                class="nscene nempty"
                @click="emit('go',ready?'design':'analysis')"
              >
                <DeskIcon
                  name="design"
                  :size="40"
                />{{ ready?'添加第一张设计图':'查看产品来源与改款方向' }}
              </button>
              <div
                v-if="gallery.length"
                class="nthumbstrip"
              >
                <button
                  v-for="f in gallery"
                  :key="f.id"
                  :title="f.name"
                  :aria-pressed="picture?.id===f.id"
                  @click="desk.images.set(key,f.id)"
                >
                  <span class="nmini"><DevelopmentImage
                    :project="p.id"
                    :file="f.id"
                    :alt="f.name"
                  /></span><span class="thumb-text">{{ f.label }}</span>
                </button>
              </div>
            </div>
            <WorkOrderReply
              v-if="ticket"
              :key="ticket.id"
              :bundle="bundle"
              :question="ticket"
              :writable="writable"
              :reviewer="reviewer"
              @changed="updated"
              @preview="emit('preview',$event)"
              @dirty="emit('dirty',$event)"
              @locate="locate"
            />
            <section
              v-else-if="assessing"
              class="project-brief"
            >
              <OverviewNote
                v-for="note in notes"
                :key="note.key"
                :title="note.title"
                :text="note.text"
                :origin="note.origin"
                :lines="3"
              />
              <div class="assessment-action">
                <div>
                  <h3>{{ writable?'下一步 · 确认开发方向':'选品分析' }}</h3>
                  <p>{{ actionHint }}</p>
                </div>
                <button
                  type="button"
                  class="nsolid"
                  @click="emit('go','analysis',current?.id)"
                >
                  {{ writable?'去选品分析':'查看选品分析' }}<DeskIcon name="next" />
                </button>
              </div>
            </section>
            <div
              v-else
              class="nanswer"
            >
              <div class="nl nbetween">
                <h3>{{ nextStep.title }}</h3><span
                  v-if="current&&!inactive"
                  class="nchip"
                  :style="{'--t':tone(current)}"
                >{{ step(current) }}</span>
              </div>
              <div class="nfill nstack">
                <strong v-if="current?.review">第 {{ current.round }} 轮 · {{ current.sample?.document.results?.find(r=>r.styleId===current?.id)?.photoIds.length||0 }} 张实拍</strong>
                <p>{{ nextStep.hint }}</p>
                <small v-if="current?.review">{{ current.design?.document.requirements?.length||0 }} 项制作要求</small>
              </div>
              <div
                v-if="reply&&!nextStep.hint.includes(reply)"
                class="nextra"
              >
                <strong>我的答复</strong><p>{{ reply }}</p>
              </div>
              <button
                class="nsolid nblock"
                @click="emit('go',nextStep.page,current?.id)"
              >
                <DeskIcon :name="nextStep.page==='review'?'sampling':'next'" />{{ nextStep.cta }}
              </button>
              <RouterLink
                v-if="current?.sample?.state==='SENT'&&canFactory"
                class="nlink"
                :to="{name:'home',query:{sample:current.sample.id}}"
                target="_blank"
              >
                查看工厂打样 <DeskIcon name="link" />
              </RouterLink>
              <RouterLink
                v-if="current?.receipt&&session.canAccess(['products.read'])"
                class="nlink"
                :to="{name:'products',query:{library:current.receipt.skuCode}}"
              >
                查看产品资料 <DeskIcon name="link" />
              </RouterLink>
              <details class="project-summary-notes">
                <summary>选品依据、改款方向与风险核查</summary>
                <OverviewNote
                  v-for="note in notes"
                  :key="note.key"
                  :title="note.title"
                  :text="note.text"
                  :origin="note.origin"
                  :lines="3"
                />
              </details>
            </div>
          </div>
          <div
            v-if="current && (approved||current.sample||current.listing||current.receipt)"
            class="nl nbetween nfoot"
          >
            <div class="nl">
              <DeskIcon name="listing" /><strong>{{ marketName(p.document.market||'US') }}上架素材</strong>
              <div class="nprogress">
                <i
                  v-for="(done,i) in listingProgress"
                  :key="i"
                  :class="{ok:done}"
                /><small>{{ current?.label==='已定稿'?'已定稿':listingProgress.filter(Boolean).length+' / 8' }}</small>
              </div>
            </div>
            <button
              class="nlink"
              @click="emit('go','listing',current?.id)"
            >
              {{ !writable||current?.receipt||current?.label==='已定稿'?'查看素材':'准备素材' }}<DeskIcon name="next" />
            </button>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>
