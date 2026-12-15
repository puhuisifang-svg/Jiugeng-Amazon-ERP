<script setup lang="ts">
import {computed,nextTick,onBeforeUnmount,ref,watch} from 'vue'
import {useRoute,useRouter,onBeforeRouteLeave,onBeforeRouteUpdate} from 'vue-router'
import {visualDevelopment as api,devStates,devStages,fileCategories,devDownload,devBlob,type Bundle,type Project,type Entry,type EntryDocument,type DevFile} from '@/api/visualDevelopment'
import {ApiError} from '@/api/client'
import {beijingDate,beijingDateTime} from '@/utils/dateTime'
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
import DevelopmentEditor from '@/components/development/DevelopmentEditor.vue'
const route=useRoute(),router=useRouter(),id=computed(()=>String(route.params.id??''))
const bundle=ref<Bundle>(),items=ref<{project:Project;owner:string;fileCount:number;nextAction:string}[]>([]),employees=ref<{id:string;name:string}[]>([]),total=ref(0)
const query=ref(''),state=ref(''),owner=ref(''),stage=ref(''),market=ref(''),sort=ref('updated'),page=ref(1),size=ref(20),view=ref(localStorage.getItem('jg.development.view')||'cards'),tab=ref('info'),fileCategory=ref(''),loading=ref(false),error=ref(''),success=ref(''),busy=ref(false),uploadBusy=ref(false)
const applied=ref({q:'',state:'',owner:'',stage:'',market:'',sort:'updated'}),createOpen=ref(false),createDraft=ref({title:'',ownerId:'',market:'US',requestId:''}),editor=ref<{action:string;title:string;seed?:EntryDocument}>(),editError=ref('')
const metadataRequest=ref<{requestId:string;revision:number;remove?:boolean;previewId?:string;sortOrder?:number}>()
const createRequest=ref<object>(),createUncertain=ref(false)
const pending=ref<{requestId:string;revision:number;action:string;data:object}>(),uncertain=ref(false)
const selectedFiles=ref<string[]>([]),preview=ref<DevFile>(),compare=ref(false),pdfUrl=ref(''),exportJob=ref<Entry>(),fileEdit=ref<DevFile>(),previewId=ref(''),sortOrder=ref(0)
let read=0,poll:ReturnType<typeof setTimeout>|undefined
const writer=computed(()=>session.canAccess(['development.write'])),reviewer=computed(()=>session.canAccess(['development.review'])),editable=computed(()=>writer.value&&bundle.value&&['DRAFT','ACTIVE'].includes(bundle.value.project.state))
const project=computed(()=>bundle.value?.project),designs=computed(()=>bundle.value?.records.filter(r=>r.kind==='DESIGN')??[]),samples=computed(()=>bundle.value?.records.filter(r=>r.kind==='SAMPLE')??[]),annotations=computed(()=>bundle.value?.records.filter(r=>r.kind==='ANNOTATION')??[]),handover=computed(()=>bundle.value?.records.find(r=>r.kind==='HANDOVER'))
const currentDesign=computed(()=>designs.value.find(r=>r.state==='CONFIRMED')),draftDesign=computed(()=>designs.value.find(r=>['DRAFT','PENDING'].includes(r.state)))
const visibleFiles=computed(()=>bundle.value?.files.filter(f=>!fileCategory.value||f.category===fileCategory.value)??[])
const stateLabel=(s:string)=>({CONFIRMED:'当前方案',HISTORICAL:'历史方案',PENDING:'待确认',DRAFT:'草稿',SENT:'已寄样',RECEIVED:'已收到',REVIEWED:'已验收',PASS:'合格',FIX:'需改进',FAIL:'不合格',OPEN:'待处理',RESOLVED:'已处理'} as Record<string,string>)[s]??s
const date=beijingDateTime
const detailTabs=computed(()=>[
 {id:'info',name:'产品资料',count:bundle.value?.files.length??0},
 {id:'designs',name:'设计方案',count:designs.value.length},
 {id:'samples',name:'打样验收',count:samples.value.length},
 {id:'handover',name:'定型交接'},
 {id:'history',name:'变更记录'},
])
const hasFilters=computed(()=>Object.entries(applied.value).some(([key,value])=>key!=='sort'&&!!value))
function resetFilters(){query.value='';owner.value='';stage.value='';market.value='';state.value='';apply()}
async function tabKey(e:KeyboardEvent){
 const keys=['ArrowLeft','ArrowRight','Home','End'];if(!keys.includes(e.key))return
 e.preventDefault();const tabs=detailTabs.value,index=tabs.findIndex(t=>t.id===tab.value)
 const target=e.key==='Home'?0:e.key==='End'?tabs.length-1:(index+(e.key==='ArrowRight'?1:-1)+tabs.length)%tabs.length
 tab.value=tabs[target]!.id;await nextTick();document.getElementById(`dev-tab-${tab.value}`)?.focus()
}
const styleName=(value:string)=>project.value?.document.styles.find(s=>s.id===value)?.name??'款式'
const file=(value:string)=>bundle.value?.files.find(f=>f.id===value)
function apply(){applied.value={q:query.value,state:state.value,owner:owner.value,stage:stage.value,market:market.value,sort:sort.value};page.value=1;void load()}
async function load(){const n=++read;loading.value=true;error.value='';try{if(id.value){if(route.query.source==='candidate'){const linked=await api.candidate(id.value);if(!linked.id)throw new Error('该候选尚未关联新版开发项目');await router.replace(`/product-development/${linked.id}`);return}const result=await api.get(id.value);if(n===read)bundle.value=result}else{const result=await api.list({...applied.value,page:page.value-1,size:size.value});if(n===read){items.value=result.items;total.value=result.total}}}catch(e){if(n===read)error.value=message(e)}finally{if(n===read)loading.value=false}}
function message(e:unknown){return e instanceof Error?e.message:'操作失败，请重试'}
function openCreate(){createDraft.value={title:'',ownerId:session.user.value?.id??'',market:localStorage.getItem('jg.development.market')||'US',requestId:createRequestId()};createOpen.value=true}
async function cancelCreate(){if(busy.value||createUncertain.value)return;if(!createDraft.value.title||await confirmAction('放弃未保存的项目？',{unsaved:true,discardLabel:'放弃并关闭'}))createOpen.value=false}
async function create(){if(busy.value)return;busy.value=true;editError.value='';try{const result=await api.create(createRequest.value??=JSON.parse(JSON.stringify(createDraft.value)));localStorage.setItem('jg.development.market',createDraft.value.market);createUncertain.value=false;createRequest.value=undefined;createOpen.value=false;busy.value=false;await router.push(`/product-development/${result.id}`);success.value='项目已创建，可上传产品图片'}catch(e){editError.value=message(e);createUncertain.value=!(e instanceof ApiError&&e.status>=400&&e.status<500);if(!createUncertain.value)createRequest.value=undefined}finally{busy.value=false}}
function edit(action:string,title:string,seed?:EntryDocument){if(uncertain.value||busy.value||uploadBusy.value)return;editor.value={action,title,...(seed?{seed}:{})};editError.value='';pending.value=undefined}
async function execute(action:string,data:object={}){if(!bundle.value||busy.value||uploadBusy.value)return;busy.value=true;error.value='';editError.value='';
 const command=pending.value??{requestId:createRequestId(),revision:bundle.value.project.revision,action,data};pending.value=command
 try{const result=await api.command(id.value,command);pending.value=undefined;uncertain.value=false;editor.value=undefined;preview.value=undefined;if(result.deleted){busy.value=false;await router.push('/product-development');success.value='项目已删除'}else{bundle.value=result;success.value='已保存';if(action==='CONFIRM_DESIGN')tab.value='samples';if(action==='COMPLETE')tab.value='handover'}}
 catch(e){const text=message(e);editError.value=text;error.value=text;uncertain.value=!(e instanceof ApiError&&e.status>=400&&e.status<500);if(!uncertain.value)pending.value=undefined}
 finally{busy.value=false}}
async function quick(action:string,title:string,data:object={}){if(busy.value||uncertain.value)return;if(await confirmAction(title))await execute(action,data)}
async function refreshedUpload(){try{bundle.value=await api.get(id.value)}catch(e){error.value='文件已上传，列表刷新失败：'+message(e)}}
async function show(f:DevFile){if(f.mediaType==='application/octet-stream'){if(f.previewId&&file(f.previewId))return show(file(f.previewId)!);error.value='此源稿尚未关联预览图，可下载后打开';return}preview.value=f;selectedFiles.value=[];if(pdfUrl.value)URL.revokeObjectURL(pdfUrl.value);pdfUrl.value='';if(f.mediaType==='application/pdf')try{pdfUrl.value=URL.createObjectURL(await devBlob(`${id.value}/files/${f.id}/preview`))}catch(e){error.value=message(e)}}
function stepPreview(delta:number){const files=bundle.value?.files.filter(f=>f.mediaType.startsWith('image/')||f.mediaType==='application/pdf')??[];const index=files.findIndex(f=>f.id===preview.value?.id);if(files.length)void show(files[(index+delta+files.length)%files.length]!)}
async function download(f:DevFile){try{await devDownload(`${id.value}/files/${f.id}/download`,f.name)}catch(e){error.value=message(e)}}
function reuseSample(round:Entry){const results=(round.document.results??[]).filter(r=>currentDesign.value?.document.styles?.some(s=>s.id===r.styleId)).map(r=>({...r,conclusion:'PASS',final:false,evidence:'',reason:'',checks:[]}));if(!results.length){error.value='原样品款式不在当前方案中，请登记新样品';return}edit('SAVE_SAMPLE','复核复用样品',{supplier:round.document.supplier||'',status:'RECEIVED',receivedDate:beijingDate(),results,reuseFrom:round.id})}
function point(e:MouseEvent){if(!preview.value||!editable.value||uncertain.value)return;const rect=(e.currentTarget as HTMLElement).getBoundingClientRect();edit('ANNOTATE','添加图片标注',{fileId:preview.value.id,x:(e.clientX-rect.left)/rect.width,y:(e.clientY-rect.top)/rect.height})}
async function cover(f:DevFile){if(!project.value)return;await execute('SAVE_PROJECT',{...project.value.document,title:project.value.title,ownerId:project.value.ownerId,coverId:f.id})}
async function metadata(remove=false){if(!fileEdit.value||busy.value)return;if(remove&&!await confirmAction('移除此文件？已被设计或样品引用的文件不能移除。'))return;busy.value=true;editError.value='';try{metadataRequest.value??={requestId:createRequestId(),revision:bundle.value!.project.revision,...(remove?{remove:true}:{previewId:previewId.value,sortOrder:sortOrder.value})};bundle.value=await api.metadata(id.value,fileEdit.value.id,metadataRequest.value);metadataRequest.value=undefined;fileEdit.value=undefined;success.value='文件展示已更新'}catch(e){editError.value=message(e);if(e instanceof ApiError&&e.status<500)metadataRequest.value=undefined}finally{busy.value=false}}
async function startExport(){if(busy.value)return;busy.value=true;try{const result=await api.export(id.value);await checkExport(result.id)}catch(e){error.value=message(e)}finally{busy.value=false}}
async function checkExport(job:string){try{exportJob.value=await api.exportState(id.value,job);if(exportJob.value.state==='QUEUED')poll=setTimeout(()=>void checkExport(job),3000)}catch(e){error.value=message(e)}}
async function downloadExport(){if(!exportJob.value)return;try{await devDownload(`${id.value}/exports/${exportJob.value.id}/download`,`${project.value?.title||'新品'}-交接包.zip`)}catch(e){error.value=message(e)}}
async function canLeave(){if(busy.value||uploadBusy.value||uncertain.value||createUncertain.value)return false;return !editor.value&&!createOpen.value&&!fileEdit.value||await confirmAction('离开页面并放弃当前未保存内容？',{unsaved:true,discardLabel:'放弃并离开'})}
onBeforeRouteLeave(canLeave);onBeforeRouteUpdate(canLeave)
function beforeUnload(e:BeforeUnloadEvent){if(busy.value||uploadBusy.value||editor.value||createOpen.value||uncertain.value||fileEdit.value){e.preventDefault();e.returnValue=''}}
window.addEventListener('beforeunload',beforeUnload)
onBeforeUnmount(()=>{window.removeEventListener('beforeunload',beforeUnload);read++;if(poll)clearTimeout(poll);if(pdfUrl.value)URL.revokeObjectURL(pdfUrl.value)})
watch(view,v=>localStorage.setItem('jg.development.view',v))
function selectInitialTab(){const requested=String(route.query.tab??'');tab.value=detailTabs.value.some(t=>t.id===requested)?requested:bundle.value?.project.state==='DRAFT'?'info':({DESIGN:'designs',SAMPLE:'samples',HANDOVER:'handover'} as Record<string,string>)[bundle.value?.project.stage??'']??'info'}
watch(()=>route.fullPath,async()=>{bundle.value=undefined;editor.value=undefined;preview.value=undefined;selectedFiles.value=[];exportJob.value=undefined;if(poll)clearTimeout(poll);await load();selectInitialTab();if(route.path.endsWith('/new')&&writer.value)openCreate()},{immediate:true})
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
      <form
        class="filter-panel dev-filter ui-filter-row"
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
        >{{ e.name }}</option></select></label><label>阶段<select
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
      <div class="dev-toolbar">
        <button
          v-if="writer"
          class="dev-primary"
          @click="openCreate"
        >
          ＋ 新建开发项目
        </button><nav
          class="dev-tabs"
          aria-label="项目状态"
        >
          <button
            :aria-pressed="!state"
            @click="state='';apply()"
          >
            全部
          </button><button
            v-for="(name,key) in devStates"
            :key="key"
            :aria-pressed="state===key"
            @click="state=key;apply()"
          >
            {{ name }}
          </button>
        </nav><div class="dev-view-switch">
          <label>排序<select
            v-model="sort"
            v-single-select
            @change="apply"
          ><option value="updated">最近更新</option><option value="due">计划完成日</option></select></label>
          <button
            class="dev-secondary"
            :aria-pressed="view==='cards'"
            @click="view='cards'"
          >
            卡片
          </button><button
            class="dev-secondary"
            :aria-pressed="view==='list'"
            @click="view='list'"
          >
            列表
          </button>
        </div>
      </div>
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
          ＋ 新建开发项目
        </button>
      </div>
      <div
        class="dev-projects"
        :aria-busy="loading"
        :class="{'dev-projects-list':view==='list'}"
      >
        <article
          v-for="item in items"
          :key="item.project.id"
          class="dev-project-card"
        >
          <RouterLink
            class="dev-card-cover"
            :to="`/product-development/${item.project.id}`"
          >
            <DevelopmentImage
              :project="item.project.id"
              :file="item.project.document.coverId"
              :alt="item.project.title"
            />
          </RouterLink><div class="dev-card-body">
            <div class="dev-section-head">
              <span
                class="dev-badge"
                :data-state="item.project.state"
              >{{ devStates[item.project.state] }}</span><small>{{ item.project.document.market }} · {{ item.fileCount }} 份资料</small>
            </div><RouterLink
              class="dev-title"
              :to="`/product-development/${item.project.id}`"
            >
              {{ item.project.title }}
            </RouterLink><dl class="dev-card-meta">
              <div><dt>当前阶段</dt><dd>{{ devStages[item.project.stage] }}</dd></div>
              <div><dt>负责人</dt><dd>{{ item.owner }}</dd></div>
            </dl><p class="dev-card-date">
              <span>计划完成</span> {{ item.project.document.endDate||'待安排' }}<span
                v-if="item.project.document.endDate&amp;&amp;item.project.document.endDate&lt;beijingDate()&amp;&amp;['DRAFT','ACTIVE'].includes(item.project.state)"
                class="dev-overdue"
              >已逾期</span>
            </p><RouterLink
              class="dev-next"
              :to="`/product-development/${item.project.id}`"
            >
              <span>{{ item.nextAction }}</span><span aria-hidden="true">→</span>
            </RouterLink>
          </div>
        </article>
      </div>
      <ListPagination
        :page="page"
        :page-size="size"
        :total="total"
        :disabled="loading"
        @update:page="page=$event;load()"
        @update:page-size="size=$event;page=1;load()"
      />
    </template>
    <template v-else-if="bundle&&project">
      <header class="dev-detail-header">
        <RouterLink
          to="/product-development"
          class="dev-secondary"
        >
          ← 新品开发
        </RouterLink><div class="dev-header-title">
          <h1>{{ project.title }}</h1><div class="dev-header-meta">
            <span>负责人 {{ bundle.owner }}</span><span>{{ project.document.market }} 站</span><span>计划完成 {{ project.document.endDate||'待安排' }}</span><span>更新于 {{ date(project.updatedAt) }}</span>
          </div>
        </div><span
          class="dev-badge"
          :data-state="project.state"
        >{{ devStates[project.state] }}</span><div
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
            @click="quick('DELETE',`删除项目「${project.title}」？删除后将从新品开发列表移除，无法在页面恢复。历史资料保留，候选关联解除，已关联的产品不受影响。`)"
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
      </header>
      <div class="dev-stage-summary">
        <span>当前阶段</span><strong>{{ devStages[project.stage] }}</strong><span class="dev-muted">{{ project.state==='DRAFT'?'完善产品资料后开始开发':project.state==='COMPLETED'?'已完成交接，资料保留可查':project.state==='PAUSED'?'项目已暂停，恢复后可继续开发':project.state==='TERMINATED'?'项目已终止，历史资料保留':project.stage==='DESIGN'?'整理设计图片，确认采用方案':project.stage==='SAMPLE'?'依据确认方案打样，记录各款验收结果':'核对资料与产品关联，完成定型交接' }}</span>
      </div>
      <nav
        class="dev-tabs dev-detail-tabs"
        aria-label="开发资料"
        role="tablist"
        @keydown="tabKey"
      >
        <button
          v-for="t in detailTabs"
          :id="`dev-tab-${t.id}`"
          :key="t.id"
          role="tab"
          :aria-selected="tab===t.id"
          :aria-controls="`dev-panel-${t.id}`"
          :tabindex="tab===t.id?0:-1"
          @click="tab=t.id"
        >
          {{ t.name }}<span
            v-if="t.count"
            class="dev-tab-count"
          >{{ t.count }}</span>
        </button>
      </nav>
      <div
        v-if="tab==='info'"
        id="dev-panel-info"
        role="tabpanel"
        aria-labelledby="dev-tab-info"
        tabindex="0"
        class="dev-detail-content"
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
              >{{ f.mediaType==='application/pdf'?'PDF':'设计源稿' }}</span>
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
      </div>
      <div
        v-if="tab==='designs'"
        id="dev-panel-designs"
        role="tabpanel"
        aria-labelledby="dev-tab-designs"
        tabindex="0"
        class="dev-detail-content"
      >
        <div class="dev-section-head">
          <div>
            <h2>设计方案</h2><p class="dev-muted">
              图片与源稿一起确认；确认后的内容保留为独立版本。
            </p>
          </div><button
            v-if="editable&&!draftDesign"
            class="dev-primary"
            @click="edit('SAVE_DESIGN','新建设计版本',currentDesign?.document)"
          >
            ＋ 新建设计版本
          </button>
        </div><p
          v-if="!designs.length"
          class="dev-empty"
        >
          上传设计图和源稿后，新建第一版方案。
        </p><article
          v-for="v in designs"
          :key="v.id"
          class="dev-version"
        >
          <div class="dev-section-head">
            <div>
              <strong>V{{ v.sequence }} · {{ v.document.name||'设计方案' }}</strong> <span
                class="dev-badge"
                :data-state="v.state"
              >{{ stateLabel(v.state) }}</span><p class="dev-muted">
                {{ v.document.confirmedBy?'确认人 '+v.document.confirmedBy:'创建于 '+date(v.createdAt) }}
              </p>
            </div><div
              v-if="editable"
              class="dev-inline"
            >
              <button
                v-if="v.state==='DRAFT'"
                class="dev-secondary"
                @click="edit('SAVE_DESIGN','编辑设计草稿',{...v.document,id:v.id})"
              >
                编辑
              </button><button
                v-if="v.state==='DRAFT'"
                class="dev-primary"
                :disabled="busy"
                @click="quick('SUBMIT_DESIGN','提交此设计版本确认？',{id:v.id})"
              >
                提交确认
              </button><button
                v-if="v.state==='PENDING'"
                class="dev-secondary"
                :disabled="busy"
                @click="quick('WITHDRAW_DESIGN','撤回后继续修改？',{id:v.id})"
              >
                撤回
              </button><button
                v-if="v.state==='PENDING'&&reviewer"
                class="dev-primary"
                :disabled="busy"
                @click="quick('CONFIRM_DESIGN','确认这版方案？后续打样将依据这版方案。',{id:v.id})"
              >
                确认方案
              </button>
            </div>
          </div><div class="dev-design-layout">
            <div class="dev-design-previews">
              <button
                v-for="f in v.document.previewIds??[]"
                :key="f"
                @click="file(f)&&show(file(f)!)"
              >
                <DevelopmentImage
                  :project="id"
                  :file="f"
                />
              </button>
            </div><div class="dev-design-description">
              <p v-if="v.document.description">
                {{ v.document.description }}
              </p><div class="dev-style-tags">
                <span
                  v-for="s in v.document.styles??[]"
                  :key="s.id"
                >{{ s.name }}</span>
              </div><h3 v-if="v.document.specifications?.length">
                规格参数
              </h3><dl
                v-if="v.document.specifications?.length"
                class="dev-specs"
              >
                <template
                  v-for="s in v.document.specifications??[]"
                  :key="s.id"
                >
                  <dt>{{ s.name }}</dt><dd>{{ s.value }}</dd>
                </template>
              </dl><h3 v-if="v.document.requirements?.length">
                验收要求
              </h3><ul v-if="v.document.requirements?.length">
                <li
                  v-for="r in v.document.requirements??[]"
                  :key="r.id"
                >
                  {{ r.name }}
                </li>
              </ul><div class="dev-inline">
                <button
                  v-for="f in v.document.sourceIds??[]"
                  :key="f"
                  class="dev-link"
                  :disabled="!session.canAccess(['development.download'])"
                  @click="file(f)&&download(file(f)!)"
                >
                  {{ file(f)?.name||'源稿' }} ↓
                </button><span
                  v-if="!(v.document.sourceIds?.length)"
                  class="dev-muted"
                >无需源稿：{{ v.document.noSourceReason }}</span>
              </div>
            </div>
          </div>
        </article>
      </div>
      <div
        v-if="tab==='samples'"
        id="dev-panel-samples"
        role="tabpanel"
        aria-labelledby="dev-tab-samples"
        tabindex="0"
        class="dev-detail-content"
      >
        <div class="dev-section-head">
          <div>
            <h2>打样与验收</h2><p class="dev-muted">
              每轮对应一个供应商和设计版本；实拍图按款式留存。
            </p>
          </div><div class="dev-inline">
            <button
              v-if="editable&&reviewer&&currentDesign"
              class="dev-secondary"
              @click="edit('EXEMPT_SAMPLE','批准免打样')"
            >
              无需打样
            </button><button
              v-if="editable&&currentDesign"
              class="dev-primary"
              @click="edit('SAVE_SAMPLE','登记新一轮打样')"
            >
              ＋ 登记打样
            </button>
          </div>
        </div><p
          v-if="!currentDesign"
          class="dev-empty"
        >
          先在设计方案中确认当前版本。
        </p><article
          v-for="round in samples"
          :key="round.id"
          class="dev-version"
        >
          <div class="dev-section-head">
            <div>
              <strong>第 {{ round.sequence }} 轮 · {{ round.document.supplier }}</strong> <span class="dev-badge">{{ stateLabel(round.state) }}</span><p class="dev-muted">
                依据方案 V{{ designs.find(v=>v.id===round.document.designId)?.sequence }} · 收到日期 {{ round.document.receivedDate||'待收样' }}
              </p>
            </div><div class="dev-inline">
              <button
                v-if="editable&&round.state!=='REVIEWED'&&round.document.designId===currentDesign?.id"
                class="dev-secondary"
                @click="edit('SAVE_SAMPLE','更新打样进度',{...round.document,id:round.id})"
              >
                编辑
              </button><button
                v-if="editable&&reviewer&&round.state==='RECEIVED'&&round.document.designId===currentDesign?.id"
                class="dev-primary"
                @click="edit('REVIEW_SAMPLE','样品验收',{...round.document,id:round.id})"
              >
                验收样品
              </button><button
                v-if="editable&&currentDesign&&round.state==='REVIEWED'"
                class="dev-secondary"
                @click="reuseSample(round)"
              >
                复核复用
              </button>
            </div>
          </div><div class="dev-sample-styles">
            <section
              v-for="r in round.document.results??[]"
              :key="r.styleId"
            >
              <h3>
                {{ styleName(r.styleId) }} <span
                  v-if="round.state==='REVIEWED'"
                  class="dev-badge"
                >{{ stateLabel(r.conclusion) }}{{ project.document.finalSamples?.[r.styleId]===round.id?' · 最终样品':'' }}</span>
              </h3><div class="dev-design-previews">
                <button
                  v-for="f in r.photoIds"
                  :key="f"
                  @click="file(f)&&show(file(f)!)"
                >
                  <DevelopmentImage
                    :project="id"
                    :file="f"
                  />
                </button>
              </div><ul v-if="r.checks?.length">
                <li
                  v-for="check in r.checks"
                  :key="check.requirementId"
                >
                  {{ designs.find(v=>v.id===round.document.designId)?.document.requirements?.find(q=>q.id===check.requirementId)?.name }}：{{ check.result==='PASS'?'符合':'不符合' }} {{ check.note }}
                </li>
              </ul><p>{{ r.evidence }}</p><p
                v-if="r.reason"
                class="dev-error"
              >
                {{ r.reason }}
              </p>
            </section>
          </div><small v-if="round.document.reviewer">验收人：{{ round.document.reviewer }}</small>
        </article><article
          v-for="r in bundle.records.filter(r=>r.kind==='EXEMPTION')"
          :key="r.id"
          class="dev-version"
        >
          <strong>免打样批准 · {{ r.document.reviewer }}</strong><p>{{ r.document.reason }}</p>
        </article>
      </div>
      <div
        v-if="tab==='handover'"
        id="dev-panel-handover"
        role="tabpanel"
        aria-labelledby="dev-tab-handover"
        tabindex="0"
        class="dev-detail-content"
      >
        <section class="dev-section">
          <h2>定型交接</h2><template v-if="!handover">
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
              @click="edit('COMPLETE','确认定型交接')"
            >
              关联产品并确认交接
            </button>
          </template><template v-else>
            <p class="dev-ready">
              ✓ 已完成定型交接，资料已冻结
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
      </div>
      <div
        v-if="tab==='history'"
        id="dev-panel-history"
        role="tabpanel"
        aria-labelledby="dev-tab-history"
        tabindex="0"
        class="dev-detail-content"
      >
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
      </div>
    </template>
    <AccessDialog
      v-if="createOpen"
      title="新建开发项目"
      :dirty="!!createDraft.title"
      :busy="busy||createUncertain"
      dialog-class="dev-editor"
      @close="createOpen=false"
    >
      <form
        id="dev-create"
        class="dev-form"
        @submit.prevent="create"
      >
        <p
          v-if="editError"
          class="dev-error"
          role="alert"
        >
          {{ editError }}
        </p><label>项目名称<input
          v-model.trim="createDraft.title"
          maxlength="300"
          required
          placeholder="给这个产品想法起个好识别的名字"
        ></label><div class="dev-fields">
          <label>负责人<select
            v-model="createDraft.ownerId"
            v-single-select
            required
          ><option
            v-for="e in employees"
            :key="e.id"
            :value="e.id"
          >{{ e.name }}</option></select></label><label>Amazon 站点<select
            v-model="createDraft.market"
            v-single-select
          ><option
            v-for="s in ['US','CA','MX','UK','DE','FR','IT','ES','JP','AU']"
            :key="s"
          >{{ s }}</option></select></label>
        </div><p class="dev-muted">
          创建后上传产品参考图、设计图和源稿。
        </p>
      </form><template #footer>
        <button
          class="dev-secondary"
          :disabled="busy||createUncertain"
          @click="cancelCreate"
        >
          取消
        </button><button
          form="dev-create"
          class="dev-primary"
          :disabled="busy"
        >
          {{ busy?'创建中…':createUncertain?'核对原创建结果':'创建项目' }}
        </button>
      </template>
    </AccessDialog>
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
      </template><iframe
        v-else-if="pdfUrl"
        :src="pdfUrl"
        title="PDF预览"
      /><template #footer>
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
