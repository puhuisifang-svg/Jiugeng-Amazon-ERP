<script setup lang="ts">
import {computed,defineAsyncComponent,nextTick,onBeforeUnmount,ref,watch,provide} from 'vue'
import {useRoute,useRouter,onBeforeRouteLeave,onBeforeRouteUpdate} from 'vue-router'
import {visualDevelopment as api,devStates,devStages,fileCategories,devDownload,devBlob,type Bundle,type Project,type Entry,type EntryDocument,type DevFile} from '@/api/visualDevelopment'
import {ApiError} from '@/api/client'
import {beijingDateTime} from '@/utils/dateTime'
import {createRequestId} from '@/utils/requestId'
import {session} from '@/state/session'
import {confirmAction} from '@/state/uiConfirmation'
import {vSingleSelect} from '@/directives/singleSelect'
import ListPagination from '@/components/ListPagination.vue'
import AccessDialog from '@/components/AccessDialog.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import DevelopmentImage from '@/components/development/DevelopmentImage.vue'
import DevelopmentSource from '@/components/development/DevelopmentSource.vue'
import DevelopmentUpload from '@/components/development/DevelopmentUpload.vue'
import DevelopmentStudio from '@/components/development/DevelopmentStudio.vue'
import SamplingDesk from '@/components/development/SamplingDesk.vue'
import DevelopmentEditor from '@/components/development/DevelopmentEditor.vue'
import {apiRequest} from '@/api/client'
import ProjectCreate from '@/components/development/ProjectCreate.vue'
import DeskIcon from '@/components/development/DeskIcon.vue'
import DesignWorkspace from '@/components/development/DesignWorkspace.vue'
import {tabs,phase,source,jobStatus,type DeskJob} from '@/components/development/deskProgress'
import '@/styles/newProductDesk.css'
import '@/styles/unifiedDevelopment.css'
import {createDeskState, deskStateKey} from '@/components/development/workOrderDrafts'
const deskState=createDeskState()
provide(deskStateKey,deskState)
const fromOverview=ref(false)
const pendingReply=computed(()=>Object.values(deskState.reviews).some(d=>d.checked.length||d.reason.trim())||[...deskState.drafts.values()].some(d=>d.reply.trim()||d.photos.length))
const route=useRoute(),router=useRouter(),id=computed(()=>String(route.params.id??''))
const bundle=ref<Bundle>(),items=ref<{project:Project;owner:string;fileCount:number;nextAction:string;thumbnail?:string;linked?:number;actions?:{id:string;label:string;tab:string}[]}[]>([]),employees=ref<{id:string;name:string}[]>([]),total=ref(0)
const query=ref(''),state=ref(''),owner=ref(''),stage=ref(''),market=ref(''),sort=ref('updated'),page=ref(1),size=ref(20),view=ref(localStorage.getItem('jg.development.view')||'cards'),tab=ref('overview'),fileCategory=ref(''),loading=ref(false),error=ref(''),success=ref(''),busy=ref(false),uploadBusy=ref(false)
const applied=ref({q:'',state:'',owner:'',stage:'',market:'',sort:'updated'}),createOpen=ref(false),editor=ref<{action:string;title:string;seed?:EntryDocument}>(),editError=ref('')
const metadataRequest=ref<{requestId:string;revision:number;remove?:boolean;previewId?:string;sortOrder?:number}>()
const pending=ref<{requestId:string;revision:number;action:string;data:object}>(),uncertain=ref(false)
const selectedFiles=ref<string[]>([]),preview=ref<DevFile>(),compare=ref(false),pdfUrl=ref(''),exportJob=ref<Entry>(),fileEdit=ref<DevFile>(),previewId=ref(''),sortOrder=ref(0)
let read=0,poll:ReturnType<typeof setTimeout>|undefined
const sharedProof=ref('')
watch(()=>[session.user.value?.id,session.canAccess(['selection.read']),bundle.value?.project.id,bundle.value?.project.document.asin,bundle.value?.project.document.market].join('/'),()=>{sharedProof.value=''},{flush:'sync'})
const writer=computed(()=>session.canAccess(['development.write'])),reviewer=computed(()=>session.canAccess(['development.review'])),editable=computed(()=>writer.value&&bundle.value&&['DRAFT','ACTIVE'].includes(bundle.value.project.state))
const project=computed(()=>bundle.value?.project),annotations=computed(()=>bundle.value?.records.filter(r=>r.kind==='ANNOTATION')??[]),handover=computed(()=>bundle.value?.records.find(r=>r.kind==='HANDOVER'))
const visibleFiles=computed(()=>bundle.value?.files.filter(f=>!fileCategory.value||f.category===fileCategory.value)??[])
const stateLabel=(s:string)=>({CONFIRMED:'当前方案',HISTORICAL:'历史方案',PENDING:'待确认',DRAFT:'草稿',SENT:'已寄样',RECEIVED:'已收到',REVIEWED:'已验收',PASS:'合格',FIX:'需改进',FAIL:'不合格',OPEN:'待处理',RESOLVED:'已处理'} as Record<string,string>)[s]??s
const date=beijingDateTime
const pickedStyle=ref(''),studioDirty=ref(false)
const hasFilters=computed(()=>Object.entries(applied.value).some(([key,value])=>key!=='sort'&&!!value))
function resetFilters(){query.value='';owner.value='';stage.value='';market.value='';state.value='';apply()}
async function tabKey(e:KeyboardEvent){
 const keys=['ArrowLeft','ArrowRight','Home','End'];if(!keys.includes(e.key))return
 e.preventDefault();const tabs=detailTabs,index=tabs.findIndex(t=>t.id===tab.value)
 const target=e.key==='Home'?0:e.key==='End'?tabs.length-1:(index+(e.key==='ArrowRight'?1:-1)+tabs.length)%tabs.length
 await switchTab(tabs[target]!.id);await nextTick();document.getElementById(`dev-tab-${tab.value}`)?.focus()
}
const styleName=(value:string)=>project.value?.document.styles.find(s=>s.id===value)?.name??'款式'
const file=(value:string)=>bundle.value?.files.find(f=>f.id===value)
function apply(){applied.value={q:query.value,state:state.value,owner:owner.value,stage:stage.value,market:market.value,sort:sort.value};page.value=1;void load()}
async function load(){const n=++read;loading.value=true;error.value='';try{if(id.value){if(route.query.source==='candidate'){const linked=await api.candidate(id.value);if(!linked.id)throw new Error('该候选尚未关联新版开发项目');await router.replace(`/product-development/${linked.id}`);return}const result=await api.get(id.value);if(n===read)bundle.value=result}else{const result=await api.list({...applied.value,page:page.value-1,size:size.value});if(n===read){
 const last=Math.max(1,Math.ceil(result.total/size.value))
 if(page.value>last){page.value=last;await load();return}
 items.value=result.items;total.value=result.total
}}}catch(e){if(n===read)error.value=message(e)}finally{if(n===read)loading.value=false}}
type ProjectRemoval={id:string;title:string;command:{requestId:string;revision:number;action:'DELETE';data:Record<string,never>}}
const unconfirmedRemoval=ref<ProjectRemoval>()
const removalError=ref('')
const deleteOptions={title:'删除开发项目',destructiveLabel:'确认删除'}
function deletionPrompt(project:Project,linked=0){
 const linkedText=linked?'已有 '+linked+' 款建档，请先确认所需上架资料已交接。\n':''
 return '确定删除「'+project.title+'」吗？删除后无法在页面恢复。\n\n'+linkedText+'系统将解除候选关联，保留历史资料和已建档产品。'
}
async function removeFromList(project:Project,linked=0){
 if(!writer.value||id.value||busy.value||loading.value||unconfirmedRemoval.value)return
 if(!await confirmAction(deletionPrompt(project,linked),deleteOptions))return
 if(id.value||busy.value||!writer.value||!items.value.some(row=>row.project.id===project.id&&row.project.revision===project.revision))return
 await submitRemoval({id:project.id,title:project.title,command:{action:'DELETE',requestId:createRequestId(),revision:project.revision,data:{}}})
}
async function submitRemoval(request:ProjectRemoval){
 if(busy.value||!writer.value||id.value)return
 busy.value=true
 removalError.value='';success.value=''
 try{
   const result=await api.command(request.id,request.command)
   if(!result.deleted)throw new Error('服务端未返回删除结果')
   unconfirmedRemoval.value=undefined
   const visible=items.value.some(row=>row.project.id===request.id)
   if(visible){
     items.value=items.value.filter(row=>row.project.id!==request.id)
     total.value=Math.max(0,total.value-1)
     if(!items.value.length&&page.value>1)page.value--
   }
   success.value='项目已删除'
   await load()
   if(error.value)error.value='项目已删除，列表刷新失败。'+error.value
 }catch(e){
   if(e instanceof ApiError&&e.status>=400&&e.status<500){
     unconfirmedRemoval.value=undefined
     removalError.value='删除失败。'+message(e)
     if([404,409,410].includes(e.status))await load()
   }else{
     unconfirmedRemoval.value=request
     removalError.value='「'+request.title+'」的删除结果尚未确认。'+message(e)
   }
 }finally{busy.value=false}
}
function message(e:unknown){return e instanceof Error?e.message:'操作失败，请重试'}
function edit(action:string,title:string,seed?:EntryDocument){if(uncertain.value||busy.value||uploadBusy.value)return;editor.value={action,title,...(seed?{seed}:{})};editError.value='';pending.value=undefined}
async function execute(action:string,data:object={}){if(!bundle.value||busy.value||uploadBusy.value)return;busy.value=true;error.value='';editError.value='';
 const command=pending.value??{requestId:createRequestId(),revision:bundle.value.project.revision,action,data};pending.value=command
 try{const result=await api.command(id.value,command);pending.value=undefined;uncertain.value=false;editor.value=undefined;preview.value=undefined;if(result.deleted){busy.value=false;await router.push('/product-development');success.value='项目已删除'}else{bundle.value=result;success.value='已保存';if(action==='SAVE_ANALYSIS'||action==='SAVE_LISTING')studioDirty.value=false;if(action==='SAVE_ANALYSIS'&&(data as {confirmed?:boolean}).confirmed)tab.value='design'
 if(['DELETE','PAUSE','TERMINATE','RESUME','COMPLETE'].includes(action))panel.value=''
 ;if(action==='COMPLETE')tab.value='handover'}}
 catch(e){const text=message(e);editError.value=text;error.value=text;uncertain.value=!(e instanceof ApiError&&e.status>=400&&e.status<500);if(!uncertain.value)pending.value=undefined}
 finally{busy.value=false}}
async function quick(action:string,title:string,data:object={}){if(busy.value||uncertain.value)return;if(await (action==='DELETE'?confirmAction(title,deleteOptions):confirmAction(title)))await execute(action,data)}
let refreshSeq=0
async function refreshedUpload(next?:Bundle){
 if(next?.project?.id===id.value&&(!bundle.value||next.project.revision>=bundle.value.project.revision)){bundle.value=next;return}
 const key=id.value,revision=read,seq=++refreshSeq
 const current=()=>key===id.value&&revision===read&&seq===refreshSeq
 try{
  const result=await api.get(key)
  if(current()&&(!bundle.value||result.project.revision>=bundle.value.project.revision))bundle.value=result
 }catch(e){if(current())error.value='操作已完成，列表刷新失败：'+message(e)}
}
async function show(f:DevFile){if(f.mediaType==='application/octet-stream'){if(f.previewId&&file(f.previewId))return show(file(f.previewId)!);error.value='此源稿尚未关联预览图，可下载后打开';return}preview.value=f;selectedFiles.value=[];if(pdfUrl.value)URL.revokeObjectURL(pdfUrl.value);pdfUrl.value='';if(['application/pdf','video/mp4'].includes(f.mediaType))try{const blob=await devBlob(`${id.value}/files/${f.id}/preview`);if(preview.value?.id===f.id)pdfUrl.value=URL.createObjectURL(blob)}catch(e){if(preview.value?.id===f.id)error.value=message(e)}}
watch(preview,file=>{if(!file&&pdfUrl.value){URL.revokeObjectURL(pdfUrl.value);pdfUrl.value=''}})
function stepPreview(delta:number){const files=bundle.value?.files.filter(f=>f.mediaType.startsWith('image/')||['application/pdf','video/mp4'].includes(f.mediaType))??[];const index=files.findIndex(f=>f.id===preview.value?.id);if(files.length)void show(files[(index+delta+files.length)%files.length]!)}
async function download(f:DevFile){try{await devDownload(`${id.value}/files/${f.id}/download`,f.name)}catch(e){error.value=message(e)}}
function point(e:MouseEvent){if(!preview.value||!editable.value||uncertain.value)return;const rect=(e.currentTarget as HTMLElement).getBoundingClientRect();edit('ANNOTATE','添加图片标注',{fileId:preview.value.id,x:(e.clientX-rect.left)/rect.width,y:(e.clientY-rect.top)/rect.height})}
async function cover(f:DevFile){if(!project.value)return;await execute('SAVE_PROJECT',{...project.value.document,title:project.value.title,ownerId:project.value.ownerId,coverId:f.id})}
async function metadata(remove=false){if(!fileEdit.value||busy.value)return;if(remove&&!await confirmAction('移除此文件？已被设计或样品引用的文件不能移除。'))return;busy.value=true;editError.value='';try{metadataRequest.value??={requestId:createRequestId(),revision:bundle.value!.project.revision,...(remove?{remove:true}:{previewId:previewId.value,sortOrder:sortOrder.value})};bundle.value=await api.metadata(id.value,fileEdit.value.id,metadataRequest.value);metadataRequest.value=undefined;fileEdit.value=undefined;success.value='文件展示已更新'}catch(e){editError.value=message(e);if(e instanceof ApiError&&e.status<500)metadataRequest.value=undefined}finally{busy.value=false}}
async function startExport(){if(busy.value)return;busy.value=true;try{const result=await api.export(id.value);await checkExport(result.id)}catch(e){error.value=message(e)}finally{busy.value=false}}
async function checkExport(job:string){try{exportJob.value=await api.exportState(id.value,job);if(exportJob.value.state==='QUEUED')poll=setTimeout(()=>void checkExport(job),3000)}catch(e){error.value=message(e)}}
async function downloadExport(){if(!exportJob.value)return;try{await devDownload(`${id.value}/exports/${exportJob.value.id}/download`,`${project.value?.title||'新品'}-交接包.zip`)}catch(e){error.value=message(e)}}
async function canLeave(){if(deskState.sending||busy.value||uploadBusy.value||uncertain.value)return false;return !pendingReply.value&&!studioDirty.value&&!editor.value&&!createOpen.value&&!fileEdit.value||await confirmAction('离开页面并放弃当前未保存内容？',{unsaved:true,discardLabel:'放弃并离开'})}
onBeforeRouteLeave(canLeave);onBeforeRouteUpdate(canLeave)
function beforeUnload(e:BeforeUnloadEvent){if(deskState.sending||pendingReply.value||studioDirty.value||busy.value||uploadBusy.value||editor.value||createOpen.value||uncertain.value||fileEdit.value){e.preventDefault();e.returnValue=''}}
window.addEventListener('beforeunload',beforeUnload)
onBeforeUnmount(()=>{window.removeEventListener('beforeunload',beforeUnload);read++;if(poll)clearTimeout(poll);if(pdfUrl.value)URL.revokeObjectURL(pdfUrl.value)})
watch(view,v=>localStorage.setItem('jg.development.view',v))
const CandidateAssessmentDialog=defineAsyncComponent(()=>import('@/components/launch/CandidateAssessmentDialog.vue'))
const sourceCandidate=computed(()=>session.canAccess(['selection.read'])?project.value?.document.sourceCandidateId:undefined)
const panel=ref(''),desk=ref<InstanceType<typeof DevelopmentStudio>>(),designPage=ref<InstanceType<typeof DesignWorkspace>>(),samplingPage=ref<InstanceType<typeof SamplingDesk>>()
const taskList=ref<DeskJob[]>([]),taskFailure=ref(''),taskCount=computed(()=>taskList.value.filter(j=>j.state==='RETURNED').length)
const taskTitle=computed(()=>taskCount.value?'核对 Codex 草稿 · '+taskCount.value:taskList.value.length?'Codex 任务 · '+taskList.value.length:'提交 Codex 任务')
const activeCount=computed(()=>new Set(bundle.value?.records.filter(e=>e.kind==='SAMPLE'&&e.state==='RECEIVED'||e.kind==='ANNOTATION'&&e.state==='OPEN'&&e.document.sampleId).map(e=>e.document.styleId||e.id)).size)
const detailTabs=Object.entries(tabs).map(([id,name])=>({id,name}))
const selected=computed(()=>project.value?.document.styles.find(s=>s.id===pickedStyle.value)||project.value?.document.styles[0])
const fileMode=ref('media')
let taskEpoch=0
async function loadJobs(){
 const epoch=++taskEpoch
 if(!id.value||!writer.value)return
 try{const result=await apiRequest<DeskJob[]>('/v1/development/codex/tasks?projectId='+encodeURIComponent(id.value));if(epoch===taskEpoch){taskList.value=result;taskFailure.value=''}}
 catch(e){if(epoch===taskEpoch)taskFailure.value=message(e)}
}
window.addEventListener('jg:codex-tasks',loadJobs)
window.addEventListener('focus',loadJobs)
onBeforeUnmount(()=>{window.removeEventListener('jg:codex-tasks',loadJobs);window.removeEventListener('focus',loadJobs)})
function openCreate(){createOpen.value=true}
function created(key:string,existing:boolean){
 createOpen.value=false;busy.value=false
 if(key===id.value){void switchTab('overview');return}
 void router.push('/product-development/'+key+(existing?'':'?tab=analysis'))
}
function previewFile(key:string){const f=file(key);if(f)void show(f)}
async function switchTab(target:string,style?:string){
 if(deskState.sending||busy.value||uploadBusy.value||uncertain.value)return false
 if(target==='new'){openCreate();return false}
 if(['info','reference','media','history','archive','codex'].includes(target)){
  if(['info','reference','media'].includes(target)){fileMode.value=target;fileCategory.value=target==='reference'?'REFERENCE':target==='media'?'PRODUCT':'';panel.value='files'}
  else panel.value=target
  if(target==='codex')void loadJobs()
  return false
 }
 const next=({issue:'sampling',reply:'sampling',review:'sampling',styles:'design',samples:'sampling',designs:'design',transfer:'handover'} as Record<string,string>)[target]||target
 if(!Object.hasOwn(tabs,next))return false
 if(studioDirty.value&&(next!==tab.value||(style&&selected.value?.id!==style))&&!await confirmAction('离开后未保存的修改将丢失，继续吗？',{unsaved:true}))return false
 panel.value=''
 if(style)pickedStyle.value=style
 if(tab.value!==next){fromOverview.value=tab.value==='overview';studioDirty.value=false;tab.value=next;await nextTick();document.getElementById('np-desk-top')?.scrollIntoView?.({block:'nearest'})}
 await nextTick()
 if(target==='issue')samplingPage.value?.openIssue()
 if(target==='reply')samplingPage.value?.openReply()
 if(target==='review')samplingPage.value?.openReview()
 if(target==='styles')designPage.value?.openStyles()
 return true
}
async function openJob(job:DeskJob){
 if(!await switchTab(job.kind,job.styleId))return
 await nextTick()
 if(job.kind==='design')designPage.value?.openCodex()
 else desk.value?.openCodex()
}
function selectInitialTab(){
 const name=String(route.query.tab||'overview')
 tab.value=Object.hasOwn(tabs,name)?name:'overview'
 if(name!==tab.value)void switchTab(name)
}
watch(()=>route.fullPath,async()=>{
 const target=route.fullPath
 unconfirmedRemoval.value=undefined;removalError.value=''
 deskState.images.clear();deskState.drafts.clear();deskState.reviews={};fromOverview.value=false
 studioDirty.value=false;pickedStyle.value=String(route.query.styleId||route.query.style||'')
 bundle.value=undefined;editor.value=undefined;preview.value=undefined;selectedFiles.value=[];exportJob.value=undefined;panel.value='';taskList.value=[];taskFailure.value='';taskEpoch++
 if(poll)clearTimeout(poll)
 await load()
 if(route.fullPath!==target)return
 selectInitialTab()
 if(id.value)void loadJobs()
 if(route.path.endsWith('/new')&&writer.value)openCreate()
},{immediate:true})
void api.employees().then(v=>employees.value=v).catch(e=>error.value=message(e))
</script>
<template>
  <section class="dev-page">
    <SuccessToast :message="success" /><p
      v-if="error"
      role="alert"
      class="dev-error"
    >
      {{ error }} <button
        v-if="!uncertain"
        class="dev-secondary"
        @click="load"
      >
        重新加载
      </button>
    </p><div
      v-if="uncertain"
      class="dev-warning"
      role="alert"
    >
      上次操作结果尚未确认，请保留当前内容。<button
        class="dev-secondary"
        :disabled="busy"
        @click="execute(pending!.action,pending!.data)"
      >
        核对原请求结果
      </button>
    </div>
    <template v-if="!id">
      <div
        v-if="removalError"
        class="project-remove-alert"
        role="alert"
      >
        <span>{{ removalError }}</span>
        <button
          v-if="unconfirmedRemoval"
          class="dev-secondary"
          :disabled="busy||loading"
          @click="submitRemoval(unconfirmedRemoval)"
        >
          核对原请求结果
        </button>
        <button
          v-else
          class="dev-secondary"
          @click="removalError=''"
        >
          关闭
        </button>
      </div>
      <div class="npd sheet np-index">
        <div class="spread">
          <h1>全部项目 <span class="matrixCount">{{ total }} 个开发项目</span></h1>
          <div class="dev-view-switch project-options">
            <label>排序<select
              v-model="sort"
              v-single-select
              :disabled="busy"
              @change="apply"
            >
              <option value="updated">最近更新</option><option value="due">计划完成日</option>
            </select></label>
            <div
              class="project-display"
              role="group"
              aria-label="项目显示方式"
            >
              <button
                type="button"
                :aria-pressed="view==='cards'"
                @click="view='cards'"
              >
                <DeskIcon
                  name="cards"
                  :size="15"
                />卡片
              </button>
              <button
                type="button"
                :aria-pressed="view==='list'"
                @click="view='list'"
              >
                <DeskIcon
                  name="rows"
                  :size="15"
                />列表
              </button>
            </div>
            <button
              v-if="writer"
              class="go"
              :disabled="busy"
              @click="openCreate"
            >
              <DeskIcon name="plus" />新建项目
            </button>
          </div>
        </div>
      </div>
      <form
        class="filter-panel dev-filter ui-filter-row project-filters"
        :inert="busy"
        @submit.prevent="apply"
      >
        <label class="dev-search-field">搜索<input
          v-model="query"
          placeholder="项目名称"
        ></label><label>负责人<select
          v-model="owner"
          v-single-select
        ><option value="">全部负责人</option><option
          v-for="e in employees"
          :key="e.id"
          :value="e.id"
        >{{ e.name }}</option></select></label>
        <label class="project-state">状态<select
          v-model="state"
          v-single-select
          aria-label="项目状态"
          @change="apply"
        >
          <option value="">全部状态</option>
          <option
            v-for="(name,key) in devStates"
            :key="key"
            :value="key"
          >{{ name }}</option>
        </select></label>
        <label>阶段<select
          v-model="stage"
          v-single-select
        ><option value="">全部阶段</option><option
          v-for="(name,key) in devStages"
          :key="key"
          :value="key"
        >{{ name }}</option></select></label><label>站点<select
          v-model="market"
          v-single-select
        ><option value="">全部站点</option><option
          v-for="s in ['US','CA','MX','UK','DE','FR','IT','ES','JP','AU']"
          :key="s"
        >{{ s }}</option></select></label><button
          class="dev-primary"
          :disabled="loading"
        >
          搜索
        </button><button
          type="button"
          class="filter-reset-button"
          @click="resetFilters"
        >
          重置
        </button>
      </form>
      <div
        v-if="loading"
        class="dev-loading"
        role="status"
      >
        正在加载项目…
      </div>
      <div
        v-else-if="!items.length&&!error"
        class="dev-empty dev-list-empty"
      >
        <strong>{{ hasFilters?'没有匹配的项目':'从一个产品想法开始' }}</strong>
        <p>{{ hasFilters?'试试调整搜索条件，或清除筛选查看全部项目。':'创建开发项目，逐步整理图片、确认方案和记录打样。' }}</p>
        <button
          v-if="hasFilters"
          class="dev-secondary"
          @click="resetFilters"
        >
          清除筛选
        </button>
        <button
          v-else-if="writer"
          class="dev-primary"
          @click="openCreate"
        >
          ＋ 新建项目
        </button>
      </div>
      <div
        v-if="items.length"
        class="npd"
      >
        <section
          class="box np-collection"
          :class="{compact:view==='list'}"
        >
          <article
            v-for="item in items"
            :key="item.project.id"
          >
            <div class="listrow">
              <span class="mini"><DevelopmentImage
                v-if="item.project.document.coverId||item.thumbnail"
                :project="item.project.id"
                :file="item.project.document.coverId||item.thumbnail"
              /><DeskIcon
                v-else
                name="handover"
                :size="28"
              /></span>
              <div class="grow">
                <h3>
                  <RouterLink :to="'/product-development/'+item.project.id">
                    {{ item.project.title }}
                  </RouterLink>
                </h3>
                <small>{{ source(item.project) }} · {{ item.project.document.styles?.length||0 }} 个款式 · {{ item.linked||0 }} 个已建档</small>
              </div>
              <div class="np-owner">
                <strong>{{ item.owner||'未分配' }} · {{ item.project.document.market||'—' }}</strong><small>{{ item.project.document.endDate?'计划 '+item.project.document.endDate:'更新 '+date(item.project.updatedAt) }} · {{ item.fileCount }} 份资料</small>
              </div>
              <span class="pill info">{{ phase(item.project) }}</span>
              <div class="project-row-actions">
                <RouterLink
                  class="link"
                  :to="'/product-development/'+item.project.id"
                >
                  进入项目 <DeskIcon
                    name="next"
                    :size="14"
                  />
                </RouterLink>
                <button
                  v-if="writer"
                  class="project-remove"
                  type="button"
                  :aria-label="'删除项目「'+item.project.title+'」'"
                  :disabled="loading||busy||!!unconfirmedRemoval"
                  @click="removeFromList(item.project,item.linked)"
                >
                  <DeskIcon
                    name="trash"
                    :size="15"
                  />删除
                </button>
              </div>
            </div>
            <div class="blurb row">
              <RouterLink
                v-for="k in (['analysis','design','listing'] as const)"
                :key="k"
                class="link"
                :to="{path:'/product-development/'+item.project.id,query:{tab:k}}"
              >
                <DeskIcon name="link" />{{ tabs[k] }}
              </RouterLink>
              <RouterLink
                v-for="a in item.actions"
                :key="a.id+a.label"
                class="link"
                :to="{path:'/product-development/'+item.project.id,query:{tab:a.tab,styleId:a.id}}"
              >
                <DeskIcon name="link" />{{ item.project.document.styles.find(s=>s.id===a.id)?.name }} · {{ a.label }}
              </RouterLink>
            </div>
          </article>
        </section>
      </div>
      <ListPagination
        :page="page"
        :page-size="size"
        :total="total"
        :disabled="loading||busy"
        @update:page="page=$event;load()"
        @update:page-size="size=$event;page=1;load()"
      />
    </template>
    <template v-else-if="bundle&&project">
      <header
        id="np-desk-top"
        class="ndx np-head"
      >
        <div class="nhead">
          <div class="nl nbetween ntitle">
            <div class="nl project-identity">
              <RouterLink
                class="ntoprojects"
                to="/product-development"
                aria-label="全部项目"
              >
                <DeskIcon name="back" /><span>全部项目</span>
              </RouterLink>
              <h1>{{ project.title }}</h1><span class="nchip">{{ phase(project) }}</span>
            </div>
            <div class="nl project-tools">
              <button
                v-if="sourceCandidate"
                class="candidate-details"
                type="button"
                aria-haspopup="dialog"
                title="查看来源候选的选品资料"
                @click="panel='candidate'"
              >
                <DeskIcon name="rows" />更多资料
              </button>
              <button
                class="nquiet"
                aria-label="项目记录"
                @click="switchTab('history')"
              >
                <DeskIcon name="history" /><span class="nhide">项目记录</span>
              </button>
              <button
                v-if="writer"
                class="nplain"
                :title="taskTitle"
                aria-label="Codex 助手"
                @click="switchTab('codex')"
              >
                <DeskIcon name="codex" /><span class="nhide">Codex 助手{{ taskList.length?' · '+taskList.length:'' }}</span>
              </button>
            </div>
          </div>
          <nav
            role="tablist"
            class="nnav"
            aria-label="新品开发"
          >
            <button
              v-for="t in detailTabs"
              :id="'dev-tab-'+t.id"
              :key="t.id"
              role="tab"
              :tabindex="tab===t.id?0:-1"
              :aria-pressed="tab===t.id"
              :aria-selected="tab===t.id"
              aria-controls="np-desk-panel"
              @keydown="tabKey"
              @click="switchTab(t.id)"
            >
              <DeskIcon :name="t.id" />{{ t.name }}<span
                v-if="t.id==='sampling'&&activeCount"
                class="nbadge"
              >{{ activeCount }}</span>
            </button>
          </nav>
        </div>
      </header>
      <section
        id="np-desk-panel"
        class="np-content"
        role="tabpanel"
        :aria-labelledby="'dev-tab-'+tab"
      >
        <DesignWorkspace
          v-if="tab==='design'"
          ref="designPage"
          :shared-proof="sharedProof"
          :bundle="bundle"
          :style-id="pickedStyle"
          :writable="!!editable&&!uncertain"
          :reviewer="reviewer"
          @back="switchTab('overview')"
          @pick="pickedStyle=$event"
          @changed="refreshedUpload"
          @navigate="switchTab"
          @dirty="studioDirty=$event"
        />
        <SamplingDesk
          v-else-if="tab==='sampling'"
          ref="samplingPage"
          :focused="fromOverview"
          :bundle="bundle"
          :style-id="pickedStyle"
          :writable="!!editable&&!uncertain"
          :reviewer="reviewer"
          @back="switchTab('overview')"
          @dirty="studioDirty=$event"
          @changed="refreshedUpload"
          @navigate="switchTab"
        />
        <DevelopmentStudio
          v-else
          ref="desk"
          :key="tab"
          :shared-proof="sharedProof"
          :jobs="taskList"
          :tab="tab"
          :style-id="pickedStyle"
          :bundle="bundle"
          :writable="!!editable&&!uncertain"
          :writer="writer"
          :reviewer="reviewer"
          :busy="busy||uploadBusy"
          @market-proof="sharedProof=$event"
          @tab="switchTab"
          @pick="pickedStyle=$event"
          @save="execute"
          @changed="refreshedUpload"
          @dirty="studioDirty=$event"
          @preview="previewFile"
          @job="openJob"
        />
      </section>
      <CandidateAssessmentDialog
        v-if="panel==='candidate'&&sourceCandidate"
        :key="sourceCandidate"
        :candidate-id="sourceCandidate"
        reference-only
        @close="panel=''"
      />
      <AccessDialog
        v-if="panel==='codex'"
        title="Codex 任务"
        dialog-class="npd-modal"
        @close="panel=''"
      >
        <div class="npd sheet stack">
          <div class="spread">
            <h2>当前项目</h2><button
              class="link"
              @click="loadJobs"
            >
              刷新状态
            </button>
          </div>
          <p
            v-if="taskFailure"
            role="alert"
            class="warn"
          >
            {{ taskFailure }}
          </p>
          <button
            v-for="j in taskList"
            :key="j.kind+j.styleId"
            class="queueLine"
            @click="openJob(j)"
          >
            <span class="qGlyph info"><DeskIcon name="codex" /></span><span><strong>{{ tabs[j.kind] }} · {{ j.styleId?styleName(j.styleId):project.title }}</strong><small>{{ jobStatus(j) }}</small></span><span class="qgo">{{ j.state==='RETURNED'?'核对草稿':'查看任务' }} <DeskIcon name="next" /></span>
          </button>
          <p
            v-if="!taskFailure&&!taskList.length"
            class="blurb"
          >
            暂无进行中的任务。选择任务后核对资料，在开发机 Codex 手动领取，回传的草稿由你逐项确认。
          </p>
          <div
            v-if="editable"
            class="rule stack smallgap"
          >
            <h2>提交新任务</h2>
            <button
              v-for="k in (['analysis','design','listing'] as const)"
              :key="k"
              class="queueLine"
              @click="openJob({kind:k,styleId:k==='analysis'?'':selected?.id||'',state:''})"
            >
              <span class="qGlyph info"><DeskIcon :name="k" /></span>
              <span><strong>{{ tabs[k] }}</strong><small>{{ k==='analysis'?'判断市场机会、改款方向和风险':(selected?.name||'')+' · '+(k==='design'?'生成设计草图或核查已有图纸':'准备上架素材与广告建议') }}</small></span><span class="qgo">核对资料 <DeskIcon name="next" /></span>
            </button>
          </div>
        </div>
      </AccessDialog>
      <AccessDialog
        v-if="panel==='history'"
        title="项目记录"
        wide
        @close="panel=''"
      >
        <div class="npd sheet stack">
          <div class="spread">
            <h2>{{ project.title }}</h2><span class="pill info">{{ devStates[project.state] }}</span>
          </div>
          <small>负责人 {{ bundle.owner }} · {{ project.document.market }} 站 · 计划完成 {{ project.document.endDate||'待安排' }}</small>
          <div class="row">
            <button
              class="plain"
              @click="switchTab('info')"
            >
              项目资料与文件 · {{ bundle.files.length }}
            </button><button
              class="plain"
              @click="switchTab('archive')"
            >
              项目归档与导出
            </button>
          </div>
        </div>
        <div
          v-if="writer&&!uncertain"
          class="dev-inline"
        >
          <button
            v-if="project.state==='DRAFT'"
            class="dev-primary"
            :disabled="busy"
            @click="quick('START','开始这个项目的开发？')"
          >
            开始开发
          </button><button
            class="dev-danger"
            :disabled="busy||uploadBusy"
            @click="quick('DELETE',deletionPrompt(project))"
          >
            删除项目
          </button><button
            v-if="project.state==='ACTIVE'"
            class="dev-secondary"
            :disabled="busy"
            @click="edit('PAUSE','暂停开发')"
          >
            暂停
          </button><button
            v-if="project.state==='PAUSED'"
            class="dev-primary"
            :disabled="busy"
            @click="execute('RESUME')"
          >
            恢复开发
          </button><button
            v-if="editable"
            class="dev-danger"
            :disabled="busy"
            @click="edit('TERMINATE','终止项目')"
          >
            终止
          </button>
        </div>
        <p
          v-if="!bundle.records.some(r=>r.kind==='HISTORY')"
          class="dev-empty"
        >
          暂无变更记录
        </p>
        <article
          v-for="h in bundle.records.filter(r=>r.kind==='HISTORY')"
          :key="h.id"
          class="dev-history"
        >
          <span>{{ date(h.createdAt) }}</span><strong>{{ h.document.action }}</strong><span>{{ h.document.actor }}</span><p v-if="h.document.detail">
            {{ h.document.detail }}
          </p>
        </article>
      </AccessDialog>
      <AccessDialog
        v-if="panel==='files'"
        title="项目资料与文件"
        wide
        :busy="uploadBusy"
        @close="panel=''"
      >
        <div class="dev-section">
          <div class="dev-section-head">
            <h2>产品资料</h2><button
              v-if="editable"
              class="dev-secondary"
              @click="edit('SAVE_PROJECT','编辑产品资料')"
            >
              编辑资料
            </button>
          </div><p>{{ project.document.goal||'补充开发目标，让设计与打样有明确方向。' }}</p><div class="dev-summary">
            <span>计划完成 <b>{{ project.document.endDate||'待安排' }}</b></span><span>类别 <b>{{ project.document.category||'未填写' }}</b></span><span>参考 ASIN <b>{{ project.document.asin||'未填写' }}</b></span>
          </div><div class="dev-style-tags">
            <span
              v-for="s in project.document.styles"
              :key="s.id"
            >{{ s.name }}</span>
          </div>
        </div>
        <DevelopmentSource :document="project.document" />
        <DevelopmentUpload
          v-if="editable&&!uncertain"
          :project="id"
          :initial-category="fileMode==='reference'?'REFERENCE':'PRODUCT'"
          :initial-style="fileMode==='media'?selected?.id||'':''"
          :styles="project.document.styles"
          :disabled="busy"
          @busy="uploadBusy=$event"
          @changed="refreshedUpload"
        />
        <div class="dev-section-head">
          <nav
            class="dev-tabs dev-file-tabs"
            aria-label="资料分类"
          >
            <button
              :aria-pressed="!fileCategory"
              @click="fileCategory=''"
            >
              全部图片与文件
            </button><button
              v-for="(name,key) in fileCategories"
              :key="key"
              :aria-pressed="fileCategory===key"
              @click="fileCategory=key"
            >
              {{ name }}
            </button>
          </nav><button
            class="dev-secondary"
            :disabled="selectedFiles.length!==2"
            @click="compare=true"
          >
            对比所选两张图
          </button>
        </div>
        <div class="dev-gallery">
          <article
            v-for="f in visibleFiles"
            :key="f.id"
            class="dev-file-card"
          >
            <button
              class="dev-file-cover"
              @click="show(f)"
            >
              <DevelopmentImage
                v-if="f.mediaType.startsWith('image/')||f.mediaType==='application/pdf'||f.previewId"
                :project="id"
                :file="f.mediaType.startsWith('image/')||f.mediaType==='application/pdf'?f.id:f.previewId"
                :alt="f.name"
              /><span
                v-else
                class="dev-file-icon"
              >{{ f.mediaType==='application/pdf'?'PDF':f.mediaType==='video/mp4'?'▶ MP4':'设计源稿' }}</span>
            </button><div class="dev-file-info">
              <strong>{{ f.name }}</strong><small>{{ fileCategories[f.category] }} · {{ (f.sizeBytes/1048576).toFixed(1) }} MB {{ f.styleId?'· '+styleName(f.styleId):'' }}</small><div class="dev-inline">
                <label
                  v-if="f.mediaType.startsWith('image/')"
                  class="dev-checkbox"
                ><input
                  v-model="selectedFiles"
                  type="checkbox"
                  :value="f.id"
                >对比</label><button
                  v-if="session.canAccess(['development.download'])"
                  class="dev-link"
                  @click="download(f)"
                >
                  下载
                </button><button
                  v-if="editable&&f.mediaType.startsWith('image/')"
                  class="dev-link"
                  :disabled="busy"
                  @click="cover(f)"
                >
                  {{ project.document.coverId===f.id?'当前封面':'设为封面' }}
                </button><button
                  v-if="editable"
                  class="dev-link"
                  @click="fileEdit=f;metadataRequest=undefined;previewId=f.previewId||'';sortOrder=f.sortOrder;editError=''"
                >
                  设置
                </button>
              </div>
            </div>
          </article><p
            v-if="!visibleFiles.length"
            class="dev-empty"
          >
            还没有此类资料，可在上方上传。
          </p>
        </div>
        <section
          v-if="annotations.length"
          class="dev-section"
        >
          <h2>图片标注</h2><div
            v-for="note in annotations"
            :key="note.id"
            class="dev-note"
          >
            <span class="dev-badge">{{ stateLabel(note.state) }}</span><button
              class="dev-link"
              @click="file(String(note.document.fileId))&&show(file(String(note.document.fileId))!)"
            >
              查看图片
            </button><strong>{{ note.document.description }}</strong><span>{{ employees.find(e=>e.id===note.document.ownerId)?.name }}</span><p v-if="note.document.reply">
              处理结果：{{ note.document.reply }}
            </p><button
              v-if="editable&&note.state==='OPEN'"
              class="dev-secondary"
              @click="edit('RESOLVE_ANNOTATION','处理标注',{id:note.id})"
            >
              记录处理结果
            </button>
          </div>
        </section>
      </AccessDialog>
      <AccessDialog
        v-if="panel==='archive'"
        title="项目归档与导出"
        wide
        @close="panel=''"
      >
        <section class="dev-section">
          <h2>项目归档</h2><template v-if="!handover">
            <p>设计方案、样品验收和款式对应 SKU 准备齐全后，交给接收人。</p><ul
              v-if="bundle.readiness.length"
              class="dev-checklist"
            >
              <li
                v-for="issue in bundle.readiness"
                :key="issue"
              >
                {{ issue }}
              </li>
            </ul><p
              v-else
              class="dev-ready"
            >
              ✓ 设计与样品资料齐全，可以关联产品并交接。
            </p><button
              v-if="editable&&reviewer"
              class="dev-primary"
              :disabled="busy||!!bundle.readiness.length"
              @click="edit('COMPLETE','确认项目归档')"
            >
              核对各款并归档
            </button>
          </template><template v-else>
            <p class="dev-ready">
              ✓ 已完成项目归档，资料已冻结
            </p><dl class="dev-specs">
              <dt>产品</dt><dd>{{ handover.document.productName }}</dd><dt>接收人</dt><dd>{{ handover.document.receiver }}</dd><dt>完成时间</dt><dd>{{ date(String(handover.document.completedAt)) }}</dd>
            </dl><div
              v-if="session.canAccess(['development.export'])"
              class="dev-inline"
            >
              <button
                class="dev-primary"
                :disabled="busy||exportJob?.state==='QUEUED'"
                @click="startExport"
              >
                {{ exportJob?.state==='QUEUED'?'正在生成交接包…':'生成交接包' }}
              </button><button
                v-if="exportJob?.state==='READY'"
                class="dev-secondary"
                @click="downloadExport"
              >
                下载 ZIP 交接包
              </button><span
                v-if="exportJob?.state==='FAILED'"
                role="alert"
              >{{ exportJob.document.error }}</span>
            </div>
          </template>
        </section>
      </AccessDialog>
    </template>
    <ProjectCreate
      v-if="createOpen"
      :employees="employees"
      @busy="busy=$event"
      @close="createOpen=false"
      @created="created"
    />
    <DevelopmentEditor
      v-if="editor&&bundle"
      :key="editor.action"
      :action="editor.action"
      :title="editor.title"
      :seed="editor.seed"
      :bundle="bundle"
      :employees="employees"
      :busy="busy"
      :uncertain="uncertain"
      :error="editError"
      @close="editor=undefined"
      @save="execute(editor.action,$event)"
      @retry="execute(pending!.action,pending!.data)"
    />
    <AccessDialog
      v-if="preview"
      :title="preview.name"
      wide
      dialog-class="dev-preview"
      @close="preview=undefined"
    >
      <template v-if="preview.mediaType.startsWith('image/')">
        <p
          v-if="editable"
          class="dev-muted"
        >
          点击图片位置添加改进标注。
        </p><div
          class="dev-annotated-image"
          @click="point"
        >
          <DevelopmentImage
            :project="id"
            :file="preview.id"
            original
          /><span
            v-for="(note,i) in annotations.filter(a=>a.document.fileId===preview?.id)"
            :key="note.id"
            class="dev-pin"
            :style="{left:`${Number(note.document.x)*100}%`,top:`${Number(note.document.y)*100}%`}"
            :title="note.document.description"
          >{{ i+1 }}</span>
        </div>
      </template><video
        v-else-if="pdfUrl&&preview.mediaType==='video/mp4'"
        :src="pdfUrl"
        controls
        style="width:100%;max-height:65vh"
      />
      <iframe
        v-else-if="pdfUrl"
        :src="pdfUrl"
        title="PDF预览"
      /><p
        v-else
        role="status"
      >
        {{ error||'正在加载预览…' }}
      </p><template #footer>
        <button
          class="dev-secondary"
          @click="stepPreview(-1)"
        >
          上一张 / 份
        </button><button
          class="dev-secondary"
          @click="stepPreview(1)"
        >
          下一张 / 份
        </button>
        <button
          class="dev-secondary"
          @click="preview=undefined"
        >
          关闭
        </button>
      </template>
    </AccessDialog>
    <AccessDialog
      v-if="compare"
      title="图片对比"
      wide
      dialog-class="dev-preview"
      @close="compare=false"
    >
      <div class="dev-compare">
        <figure
          v-for="f in selectedFiles"
          :key="f"
        >
          <DevelopmentImage
            :project="id"
            :file="f"
            original
          /><figcaption>{{ file(f)?.name }}</figcaption>
        </figure>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="fileEdit&&bundle"
      title="文件设置"
      :busy="busy||!!metadataRequest"
      dialog-class="dev-editor"
      @close="fileEdit=undefined"
    >
      <div class="dev-form">
        <p
          v-if="editError"
          role="alert"
          class="dev-error"
        >
          {{ editError }}
        </p><p>{{ fileEdit.name }}</p><label>显示顺序<input
          v-model.number="sortOrder"
          type="number"
          min="0"
          max="9999"
        ></label><label v-if="!fileEdit.mediaType.startsWith('image/')">源稿预览图<select
          v-model="previewId"
          v-single-select
        ><option value="">未关联</option><option
          v-for="f in bundle.files.filter(f=>f.mediaType.startsWith('image/')||f.mediaType==='application/pdf')"
          :key="f.id"
          :value="f.id"
        >{{ f.name }}</option></select></label><p class="dev-muted">
          已被设计或样品引用的文件不可改动，可上传新文件建立新版。
        </p>
      </div><template #footer>
        <button
          class="dev-danger"
          :disabled="busy"
          @click="metadata(true)"
        >
          移除未引用文件
        </button><button
          class="dev-primary"
          :disabled="busy"
          @click="metadata()"
        >
          保存设置
        </button>
      </template>
    </AccessDialog>
  </section>
</template>
<style src="@/styles/visualDevelopment.css"></style>
