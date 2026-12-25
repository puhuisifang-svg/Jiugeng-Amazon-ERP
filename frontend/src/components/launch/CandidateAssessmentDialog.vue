<script setup lang="ts">
import {useOalurRefresh} from '@/components/oalur/refresh'
import {computed,nextTick,onMounted,onBeforeUnmount,ref,watch} from 'vue'
import {onBeforeRouteLeave,onBeforeRouteUpdate} from 'vue-router'
import {launchApi,attachmentList,type Workspace,type Document,type LaunchAttachment} from '@/api/launch'
import CandidateBrief from './CandidateBrief.vue'
import CandidatePicture from './CandidatePicture.vue'
import {candidatesApi,type CandidateItem} from '@/api/candidates'
import {session} from '@/state/session'
import {confirmAction} from '@/state/uiConfirmation'
import '@/styles/candidateWorkbench.css'
import '@/styles/candidateDesk.css'
import {safeLink} from '@/utils/candidatePresentation'
import AccessDialog from '@/components/AccessDialog.vue'
import type {OalurData} from '@/api/oalur'
const props=defineProps<{researchEvidence?:string|undefined;market?:OalurData|undefined;candidateId:string;inline?:boolean;toolsTarget?:HTMLElement|undefined;referenceOnly?:boolean;item?:CandidateItem|undefined;previous?:boolean;next?:boolean}>(),emit=defineEmits<{close:[];changed:[];saved:[item:CandidateItem];move:[n:number]}>(),api=launchApi(false)
const body=ref<HTMLElement>(),heading=ref<HTMLElement>()
const titleOpen=ref(false),titleClipped=ref(false)
let headingSize:ResizeObserver|undefined
function measureTitle(){
 if(heading.value&&!titleOpen.value)titleClipped.value=heading.value.scrollHeight>heading.value.clientHeight+1
}
const hasDevelopment=ref(false)
const dialog=ref<HTMLDialogElement>(),workspace=ref<Workspace>(),loading=ref(true),busy=ref(false),error=ref(''),notice=ref('')
const doc=computed(()=>workspace.value?.document??props.item?.document??{}),writer=computed(()=>!props.referenceOnly&&session.canAccess(['selection.write'])),editable=computed(()=>writer.value&&!hasDevelopment.value&&!!workspace.value)
const jobReason=ref(''),lastJobKey=ref(''),awaitingJob=ref(false)
let pendingChecks=0
const brief=ref<InstanceType<typeof CandidateBrief>>(),briefDirty=ref(false),zoom=ref(false)
const photoIds=computed(()=>attachments.value.filter(f=>/\.(jpe?g|png)$/i.test(f.name)).map(f=>f.id))
const pictureId=computed(()=>props.item?.pictureId||attachments.value.find(f=>/\.(jpe?g|png)$/i.test(f.name))?.id)
const dirty=briefDirty,attachments=ref<LaunchAttachment[]>([]),observation=ref<Record<string,unknown>>({}),job=ref('')
const observed=ref(false)
const latestObservation=computed(()=>observed.value?observation.value:props.item?.observation??{})
let returnFocus:HTMLElement|null=null,poll:ReturnType<typeof setTimeout>|undefined,alive=true
const current=computed<CandidateItem|undefined>(()=>{
 const item=props.item,w=workspace.value
 if(!item||!w)return item
 return {...item,document:w.document,version:w.version,state:w.state,
  title:String(w.document.name||item.title),owner:String(w.document.owner||item.owner),
  hasDevelopment:hasDevelopment.value||!!item.hasDevelopment,
  observation:latestObservation.value}
})
const locked=computed(()=>busy.value||loading.value||!!brief.value?.assistantOpen)
const failed=computed(()=>!workspace.value&&!!error.value)
async function persist(){
 if(locked.value)return false
 if(!brief.value?.changed)return true
 const doc=brief.value.document()
 return doc?saveBrief(doc):false
}
defineExpose({persist,current,locked,photoIds,failed,referenceAsin:computed(()=>brief.value?.referenceAsin)})
function accept(w:Workspace){
 const stateChanged=workspace.value&&workspace.value.state!==w.state
 workspace.value=w
 if(props.inline&&current.value)emit('saved',current.value)
 if(!props.inline||stateChanged)emit('changed')
}
async function load(){loading.value=true;error.value='';try{const result=await api.get(props.candidateId);if(!alive)return
 hasDevelopment.value=result.hasDevelopment===true||!!props.item?.hasDevelopment||!!props.item?.developmentProjectId;if('version'in result.workspace)workspace.value=result.workspace as Workspace;else workspace.value=undefined}catch(e){error.value=message(e)}finally{loading.value=false}}
const message=(e:unknown)=>e instanceof Error?e.message:'操作失败，请重试'
async function initialize(){busy.value=true;try{accept(await api.initialize(props.candidateId))}catch(e){error.value=message(e)}finally{busy.value=false}}
let observationRequest=0
useOalurRefresh(()=>{if(!loading.value&&!awaitingJob.value&&(doc.value.asin||props.item?.asin))void readObservation()})
async function readObservation(){const request=++observationRequest;try{const data=await candidatesApi.observation(props.candidateId);if(!alive||request!==observationRequest)return;observation.value=data.observation??{};observed.value=true;const key=String(data.job?.[0]?.created_at??'');if(awaitingJob.value&&key===lastJobKey.value&&pendingChecks++<24){poll=setTimeout(()=>void readObservation(),5000);return}awaitingJob.value=false;lastJobKey.value=key;jobReason.value=String(data.job?.[0]?.reason??'');job.value=String(data.job?.[0]?.status??'');if(['QUEUED','RUNNING','PENDING','RETRY'].includes(job.value)){clearTimeout(poll);poll=setTimeout(()=>void readObservation(),5000)}}catch(e){if(alive)error.value=message(e)}}
async function collect(){busy.value=true;try{await candidatesApi.collect(props.candidateId);notice.value='已提交采集任务';awaitingJob.value=true;pendingChecks=0;job.value='QUEUED';clearTimeout(poll);poll=setTimeout(()=>void readObservation(),3000)}catch(e){error.value=message(e)}finally{busy.value=false}}
async function files(){try{attachments.value=await attachmentList('CANDIDATE',props.candidateId)}catch(e){error.value=message(e)}}
async function guard(){if(props.inline)return !busy.value&&!brief.value?.assistantOpen&&(!brief.value?.changed||await persist());return !brief.value?.assistantOpen&&!busy.value&&(!dirty.value||await confirmAction('放弃未保存的评估修改？', { unsaved: true, discardLabel: '放弃并关闭' }))}
async function close(){
 if(await guard()){briefDirty.value=false;emit('close')}
}
async function saveBrief(value:Document){
 if(!workspace.value||busy.value||!editable.value)return false
 busy.value=true;error.value=''
 try{
  accept(await api.save(props.candidateId,workspace.value.version,value))
  briefDirty.value=false;notice.value='评估已保存';return true
 }catch(e){error.value=message(e);return false}finally{busy.value=false}
}
function unload(e:BeforeUnloadEvent){if(dirty.value||busy.value){e.preventDefault();e.returnValue=''}}
onBeforeRouteLeave(guard);onBeforeRouteUpdate(guard)
watch(()=>doc.value.name,async()=>{titleOpen.value=false;await nextTick();measureTitle()})
watch(briefDirty,value=>{if(value){notice.value=''}})
watch(error,async value=>{if(value){await nextTick();if(body.value)body.value.scrollTop=0}})
watch(()=>props.item?.version,version=>{
 if(props.inline&&version!=null&&version>(workspace.value?.version??0)&&!brief.value?.changed&&!busy.value&&!loading.value)void load()
})
watch(error,async failure=>{
 if(!props.inline||!failure)return
 await nextTick()
 body.value?.querySelector('[role=alert]')?.scrollIntoView?.({block:'nearest'})
})
onMounted(()=>{if(!props.inline){returnFocus=document.activeElement as HTMLElement;dialog.value?.showModal()}
 if(heading.value&&typeof ResizeObserver!=='undefined'){
  headingSize=new ResizeObserver(measureTitle)
  headingSize.observe(heading.value)
 }
 void load().then(()=>{if(doc.value.asin||props.item?.asin)void readObservation();if(workspace.value||props.inline)void files()});window.addEventListener('beforeunload',unload)})
onBeforeUnmount(()=>{headingSize?.disconnect();alive=false;clearTimeout(poll);window.removeEventListener('beforeunload',unload);if(!props.inline)dialog.value?.close();returnFocus?.focus({preventScroll:true})})
</script>
<template>
  <!-- eslint-disable vue/max-attributes-per-line, vue/singleline-html-element-content-newline -->
  <component :is="inline?'section':'dialog'" ref="dialog" :class="inline?'pick-assessment':'candidate-detail candidate-ui opportunity-detail'" aria-label="候选评估详情" @cancel.prevent="close">
    <header v-if="!inline" class="candidate-detail-header">
      <div class="assessment-heading">
        <h2 ref="heading" :class="{'title-clamped':!titleOpen}">{{ doc.name||item?.title||'候选评估' }}</h2>
        <div class="assessment-meta">
          <span v-if="doc.asin||item?.asin">ASIN {{ doc.asin||item?.asin }}</span>
          <span v-else>候选资料</span>
          <button v-if="titleClipped" type="button" :aria-expanded="titleOpen" @click="titleOpen=!titleOpen">{{ titleOpen?'收起标题':'展开完整标题' }}</button>
        </div>
      </div><div class="brief-navigation"><button v-if="previous||next" :disabled="!previous||busy" @click="emit('move',-1)">上一款</button><button v-if="previous||next" :disabled="!next||busy" @click="emit('move',1)">下一款</button><button aria-label="关闭详情" :disabled="busy" @click="close">×</button></div>
    </header>
    <div ref="body" :class="inline?'pick-assessment-body':'candidate-detail-body'">
      <p v-if="error" role="alert" class="data-state--error">{{ error }} <button v-if="!workspace" @click="load">重试</button></p><p v-if="notice" role="status" class="candidate-notice">{{ notice }}</p>
      <p v-if="loading">正在加载评估资料…</p>
      <div v-else-if="!workspace&&!error" class="data-state"><h3>尚未填写选品资料</h3><p v-if="writer&&!hasDevelopment">可补充选品依据、改款想法与风险信息。</p><button v-if="writer&&!hasDevelopment" :disabled="busy" class="candidate-primary" @click="initialize">填写资料</button></div>
      <template v-else-if="workspace">
        <p v-if="['RETRY','PARTIAL','CANCELLED','FAILED'].includes(job)" role="status" class="candidate-notice">
          {{ ({RETRY:'等待自动重试',PARTIAL:'采集数据不完整',CANCELLED:'采集已取消',FAILED:'采集失败，请稍后重试'} as Record<string,string>)[job] }}
          <span v-if="jobReason"> · {{ jobReason }}</span>
        </p>
        <CandidateBrief ref="brief" :research-evidence="researchEvidence" :market="market" :inline="inline" :workspace="workspace" :editable="editable" :busy="busy" :item="current" :picture-id="pictureId" :file-ids="photoIds" :observation="latestObservation" :loading="['QUEUED','RUNNING','PENDING','RETRY'].includes(job)" @zoom="zoom=true" @dirty="briefDirty=$event" @collect="collect" />
        <Teleport v-if="inline" :to="toolsTarget || 'body'" :disabled="!toolsTarget">
          <div class="pick-tools">
            <button v-if="editable&&briefDirty" type="button" :disabled="busy" class="text-link pick-save" @click="persist">保存修改</button>
          </div>
        </Teleport>
      </template>
    </div>
    <footer v-if="!inline" class="ui-dialog-actions candidate-detail-footer">
      <span aria-live="polite">{{ referenceOnly?'候选资料只读，修改开发方向请前往选品分析':editable?(briefDirty?'有未保存的修改':notice):'资料只读' }}</span>
      <button v-if="editable" :disabled="busy||!briefDirty" @click="persist">保存评估</button>
    </footer>
  </component>
  <AccessDialog v-if="zoom" wide title="竞品参考图" @close="zoom=false">
    <CandidatePicture :id="candidateId" :title="String(doc.name)" :url="safeLink(doc.imageUrl)||safeLink(observation.imageUrl)" :file="pictureId" style="height:min(65vh,670px)" large />
  </AccessDialog>
</template>
