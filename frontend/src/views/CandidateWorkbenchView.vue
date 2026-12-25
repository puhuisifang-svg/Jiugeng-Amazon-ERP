<script setup lang="ts">
import {useOalurRefresh} from '@/components/oalur/refresh'
import {computed,ref,watch,nextTick,onBeforeUnmount} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {candidatesApi,type CandidateItem,type Progress} from '@/api/candidates'
import {launchApi} from '@/api/launch'
import {session} from '@/state/session'
import {confirmAction} from '@/state/uiConfirmation'
import {vSingleSelect} from '@/directives/singleSelect'
import ListPagination from '@/components/ListPagination.vue'
import CandidateCapture from '@/components/launch/CandidateCapture.vue'
import CandidatePicture from '@/components/launch/CandidatePicture.vue'
import CandidateCompare from '@/components/launch/CandidateCompare.vue'
import CandidateQuickPick from '@/components/launch/CandidateQuickPick.vue'
import QuickDraft from '@/components/launch/QuickDraft.vue'
import DeskIcon from '@/components/development/DeskIcon.vue'
import {projectId,facts,picture,alternatePicture,candidateTitle,readError} from '@/components/launch/candidateFacts'
import '@/styles/candidateWorkbench.css'
import '@/styles/candidateDesk.css'

const route=useRoute(),router=useRouter(),id=computed(()=>String(route.params.candidateId??''))
const writable=computed(()=>session.canAccess(['selection.write'])),readDev=computed(()=>session.canAccess(['development.read']))
const canDraft=computed(()=>readDev.value&&session.canAccess(['development.write']))
const items=ref<CandidateItem[]>([]),total=ref(0),counts=ref<Record<string,number>>({}),buckets=ref<Record<string,number>>({}),owners=ref<string[]>([])
const busy=ref(false),loading=ref(false),error=ref(''),message=ref(''),progressError=ref('')
const query=ref(''),owner=ref(''),source=ref(''),state=ref('TODO'),page=ref(1),size=ref(20),applied=ref({q:'',owner:'',source:''})
const createOpen=ref(false),compare=ref(false),selected=ref<CandidateItem[]>([])
const filters=ref(false),external=ref<CandidateItem>(),grid=ref<HTMLElement>(),searchInput=ref<HTMLInputElement>()
const draft=ref<{primary:CandidateItem;direction:string;others?:CandidateItem[]|undefined}>()
const undo=ref<CandidateItem>(),progress=ref<Record<string,Progress>>({})
const queues=[['TODO','待挑选'],['PARKED','暂不做'],['DEVELOPMENT','已转开发']] as const
const count=(key:string)=>buckets.value[key]??counts.value[key]??0
const tiles=computed(()=>items.value.map(row=>({row,info:facts(row),title:candidateTitle(row)})))
const selection=(item:CandidateItem)=>selected.value.some(x=>x.id===item.id)
const current=computed(()=>items.value.find(x=>x.id===id.value)||(external.value?.id===id.value?external.value:undefined))
const index=computed(()=>items.value.findIndex(x=>x.id===id.value))
const position=computed(()=>index.value<0?-1:(page.value-1)*size.value+index.value)
const phase=(x:CandidateItem)=>progress.value[projectId(x)||'']
const path=(key:string)=>'/selection/candidates/'+key
const blocked=computed(()=>busy.value||!!draft.value)
let request=0,detailRequest=0,scrollTop=0
async function load(reset=false){
 const n=++request;loading.value=true;error.value='';progressError.value=''
 try{
  const result=await candidatesApi.list({...applied.value,state:state.value,page:page.value,size:size.value})
  if(n!==request)return
  items.value=result.items;total.value=result.total;counts.value=result.counts??{};buckets.value=result.buckets??{};owners.value=result.owners??[]
  if(page.value>1&&!items.value.length){page.value=Math.max(1,Math.ceil(result.total/size.value));await load(true);return}
  if(reset){scrollTop=0;if(grid.value)grid.value.scrollTop=0}
  selected.value=selected.value.map(x=>items.value.find(i=>i.id===x.id)||x)
  const ids=[...new Set(items.value.map(projectId).filter((x):x is string=>!!x))]
  if(ids.length&&readDev.value){
   try{const rows=await candidatesApi.progress(ids);if(n===request)progress.value=Object.fromEntries(rows.map(p=>[p.id,p]))}
   catch{if(n===request)progressError.value='开发进度暂时无法读取'}
  }
 }catch(e){if(n===request)error.value=readError(e)}finally{if(n===request)loading.value=false}
}
async function resolveDetail(){
 const n=++detailRequest,key=id.value
 if(!key){
  await nextTick()
  if(grid.value)grid.value.scrollTop=scrollTop
  return
 }
 if(items.value.some(x=>x.id===key))return
 try{
  const r=await candidatesApi.list({q:key,owner:'',source:'',state:'',page:1,size:10})
  if(n!==detailRequest)return
  external.value=r.items.find(i=>i.id===key)
  if(!external.value)error.value='候选不存在或已移除'
 }catch(e){if(n===detailRequest)error.value=readError(e)}
}
function search(){applied.value={q:query.value.trim(),owner:owner.value,source:source.value};page.value=1;void load(true)}
function reset(){query.value='';owner.value='';source.value='';search()}
function changeState(key:string){state.value=key;page.value=1;void load(true)}
function toggle(x:CandidateItem){
 if(selection(x))selected.value=selected.value.filter(i=>i.id!==x.id)
 else if(selected.value.length<6)selected.value.push(x)

}
async function remove(x:CandidateItem){
 if(busy.value||!await confirmAction('确定移除「'+candidateTitle(x)+'」吗？历史评估和已生成的开发项目保留。',{title:'删除候选',destructiveLabel:'确认删除'}))return
 busy.value=true
 try{await candidatesApi.remove(x.id,x.version);message.value='候选已删除';undo.value=undefined;selected.value=selected.value.filter(i=>i.id!==x.id);await load()}
 catch(e){error.value=readError(e)}finally{busy.value=false}
}
function open(x:CandidateItem){
 message.value='';error.value='';undo.value=undefined
 if(!id.value){scrollTop=grid.value?.scrollTop||0;void router.push(path(x.id))}
 else if(x.id!==id.value)void router.replace(path(x.id))
}
function saved(x:CandidateItem){
 if(index.value>=0)items.value[index.value]=x
 else external.value=x
 selected.value=selected.value.map(row=>row.id===x.id?x:row)
}
async function back(){
 compare.value=false;error.value=''
 if(id.value)await router.replace('/selection/candidates')
 await nextTick();if(grid.value)grid.value.scrollTop=scrollTop
}
async function created(key:string,existing:boolean){
 createOpen.value=false;compare.value=false
 if(existing){message.value='已有这款商品，已打开原候选';await router.push(path(key));return}
 selected.value=[];state.value='TODO';query.value='';owner.value='';source.value='';search()
 undo.value=undefined;message.value='已收下，稍后可以再判断'
}
async function move(delta:number){
 if(index.value<0||loading.value)return
 let target=items.value[index.value+delta]
 if(!target){
  const pos=position.value+delta
  if(pos<0||pos>=total.value)return
  external.value=current.value;page.value=Math.floor(pos/size.value)+1;await load(true)
  if(error.value)return
  target=items.value[pos%size.value]
 }
 if(target)open(target)
}
async function follow(x:CandidateItem,action:string){
 if(busy.value)return
 busy.value=true;error.value=''
 const oldIndex=index.value
 try{
  const version=x.document.name?x.version:(await launchApi(false).initialize(x.id)).version
  await candidatesApi.follow(x.id,{action,version,followVersion:x.followVersion||0})
  const other=oldIndex>=0?(items.value[oldIndex+1]||items.value[oldIndex-1]):undefined
  undo.value=action!=='RESUME'&&!x.parked?{...x,version,followVersion:(x.followVersion||0)+1}:undefined
  message.value=action==='PARK'?'已放入「暂不做」':'已放回待挑选'
  external.value=x
  await load()
  const target=items.value.find(i=>i.id===other?.id)??items.value.find(i=>i.id!==x.id)
  if(action==='RESUME'||oldIndex<0||!target)await back()
  else await router.replace(path(target.id))
 }catch(e){error.value=readError(e)}finally{busy.value=false}
}
async function undoDecision(){
 const x=undo.value
 if(!x||busy.value)return
 busy.value=true
 try{
  await candidatesApi.follow(x.id,{action:'RESUME',version:x.version,followVersion:x.followVersion})
  undo.value=undefined;message.value='';await load()
  if(id.value)await router.replace(path(x.id));else await router.push(path(x.id))
 }catch(e){error.value=readError(e)}finally{busy.value=false}
}
function want(x:CandidateItem,direction:string,others?:CandidateItem[]){
 if(x.document.simpleRisk==='BLOCKED'||(Array.isArray(x.document.risks)&&x.document.risks.some(r=>r.conclusion==='BLOCKED'))){error.value='候选已标记阻断风险，请先展开风险核查并处理。';return}
 draft.value={primary:x,direction,others}
}
async function project(key:string){
 draft.value=undefined;selected.value=[];compare.value=false
 await router.push('/product-development/'+key)
}
async function refresh(){
 if(current.value)external.value=current.value
 await load();await resolveDetail()
}
function showFilters(){filters.value=!filters.value;if(filters.value)void nextTick(()=>searchInput.value?.focus())}
useOalurRefresh(()=>{if(!id.value&&!loading.value&&!busy.value&&!draft.value)void load()})
watch(id,()=>{void resolveDetail()})
onBeforeUnmount(()=>{request++;detailRequest++})
void load().then(resolveDetail)
</script>
<template>
  <section class="page-stack pick-page">
    <div
      v-if="error||progressError"
      role="alert"
      class="pick-banner warning"
    >
      {{ error||progressError }}<button @click="refresh">
        重试
      </button><button
        aria-label="关闭提示"
        @click="error='';progressError=''"
      >
        ×
      </button>
    </div>
    <div
      v-if="message"
      role="status"
      class="pick-banner"
    >
      {{ message }}<button
        v-if="undo"
        :disabled="busy"
        @click="undoDecision"
      >
        撤销
      </button><button
        v-else
        aria-label="关闭提示"
        @click="message=''"
      >
        ×
      </button>
    </div>
    <template v-if="id">
      <CandidateQuickPick
        v-if="current"
        :key="id"
        :item="current"
        :index="position"
        :total="total"
        :writable="writable"
        :can-draft="canDraft"
        :blocked="blocked"
        @back="back"
        @move="move"
        @changed="refresh"
        @saved="saved"
        @draft="want"
        @follow="follow"
        @project="project"
      />
      <div
        v-else
        class="pick-empty"
      >
        {{ error?'暂时无法查看':'正在打开商品…' }} <button @click="back">
          返回挑款
        </button>
      </div>
    </template>
    <CandidateCompare
      v-else-if="compare"
      :items="selected"
      :can-draft="canDraft"
      :writable="writable"
      @close="back"
      @open="key=>{compare=false;selected=[];router.push(path(key));load()}"
      @draft="want"
    />
    <template v-else>
      <header class="pick-head">
        <h1>候选池</h1>
        <select
          v-model="state"
          v-single-select
          aria-label="候选范围"
          @change="changeState(state)"
        >
          <option
            v-for="[key,text] in queues"
            :key="key"
            :value="key"
          >
            {{ text }} {{ count(key) }}
          </option>
        </select>
        <div class="pick-actions">
          <button
            v-if="selected.length"
            class="plain"
            @click="selected=[]"
          >
            清空
          </button>
          <button
            v-if="selected.length"
            class="pick-main"
            :disabled="selected.length<2"
            @click="scrollTop=grid?.scrollTop||0;compare=true"
          >
            <DeskIcon name="layers" />{{ selected.length===1?'再选一款对比':'对比 '+selected.length+' 款' }}
          </button>
          <button
            :aria-expanded="filters"
            :class="{applied:applied.q||applied.source||applied.owner}"
            @click="showFilters"
          >
            <DeskIcon name="analysis" />筛选
          </button>
          <button
            v-if="session.canAccess(['system.users.manage'])"
            @click="router.push('/selection/oalur')"
          >
            鸥鹭同步
          </button>
          <button
            v-if="writable"
            class="pick-main"
            @click="createOpen=true"
          >
            <DeskIcon name="plus" />收集
          </button>
        </div>
      </header>
      <form
        v-show="filters"
        class="filter-panel ui-filter-row pick-filters"
        @submit.prevent="search"
      >
        <label>搜索<input
          ref="searchInput"
          v-model="query"
          type="search"
          placeholder="名称、ASIN 或负责人"
        ></label>
        <label>来源<select
          v-model="source"
          v-single-select
        ><option value="">全部来源</option><option value="AMAZON">亚马逊商品</option><option value="WATCH">上新监控</option><option value="OTHER">非亚马逊产品</option></select></label>
        <label>负责人<select
          v-model="owner"
          v-single-select
        ><option value="">全部负责人</option><option
          v-for="name in owners"
          :key="name"
        >{{ name }}</option></select></label>
        <button type="submit">
          搜索
        </button><button
          type="button"
          @click="reset"
        >
          重置
        </button>
      </form>
      <div
        ref="grid"
        class="pick-scroll"
        :aria-busy="loading"
      >
        <div
          v-if="!items.length"
          class="pick-empty"
        >
          <DeskIcon
            name="analysis"
            :size="30"
          /><b>{{ loading?'正在读取候选…':error?'暂时无法读取候选':state==='TODO'?'这一批已经挑完了':'没有符合条件的候选' }}</b><button
            v-if="!loading&&(applied.q||applied.source||applied.owner)"
            @click="reset"
          >
            清除筛选
          </button>
        </div>
        <div
          v-else
          class="pick-wall"
        >
          <article
            v-for="{row,info,title} in tiles"
            :key="row.id"
            class="pick-tile"
            :class="{chosen:selection(row)}"
          >
            <button
              class="pick-picture"
              :aria-label="'查看'+title"
              @click="open(row)"
            >
              <CandidatePicture
                :id="row.id"
                gallery
                :file="row.pictureId"
                :url="picture(row)"
                :fallback-url="alternatePicture(row)"
                :title="title"
              />
              <span class="pick-copy">
                <strong :title="title">{{ title }}</strong>
                <span class="tile-facts">
                  <b>{{ info.price }}</b>
                  <span class="tile-rating"><span aria-hidden="true">★</span> {{ info.rating }}</span>
                </span>
                <span class="tile-context">
                  <small>近月 {{ info.sales }}</small>
                  <small
                    v-if="info.supplement"
                    class="tile-source"
                    :title="info.supplement"
                    :aria-label="info.supplement"
                  >鸥鹭补充</small>
                </span>
              </span>
            </button>
            <input
              type="checkbox"
              class="pick-check"
              :checked="selection(row)"
              :disabled="selected.length>=6&&!selection(row)"
              :title="selected.length>=6&&!selection(row)?'一次最多对比 6 款':'加入对比'"
              :aria-label="'对比'+candidateTitle(row)"
              @change="toggle(row)"
            >
            <button
              v-if="writable"
              class="candidate-delete"
              :disabled="busy"
              :aria-label="'删除候选 '+candidateTitle(row)"
              title="删除候选"
              @click="remove(row)"
            >
              <DeskIcon name="trash" />
            </button>
            <button
              v-if="projectId(row)&&readDev"
              class="pick-progress"
              :title="phase(row)?.title"
              @click="project(projectId(row)!)"
            >
              {{ row.hasDevelopment?'':'参考项目 · ' }}{{ phase(row)?.phase||'查看开发' }}<span v-if="phase(row)"> · {{ phase(row)?.total }} 款 · {{ phase(row)?.accepted }} 定样 · {{ phase(row)?.linked }} 建档</span> ↗
            </button>
          </article>
        </div>
      </div>
      <ListPagination
        :page="page"
        :page-size="size"
        :total="total"
        :disabled="loading"
        @update:page="page=$event;load(true)"
        @update:page-size="size=$event;page=1;load(true)"
      />
    </template>
    <CandidateCapture
      v-if="createOpen"
      @created="created"
      @close="createOpen=false"
    />
    <QuickDraft
      v-if="draft"
      :primary="draft.primary"
      :others="draft.others"
      :direction="draft.direction"
      @close="draft=undefined"
      @created="project"
    />
  </section>
</template>
