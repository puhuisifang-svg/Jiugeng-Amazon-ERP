<script setup lang="ts">
import {computed,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import {devStates,type Bundle} from '@/api/visualDevelopment'
import {beijingDateTime} from '@/utils/dateTime'
import AccessDialog from '@/components/AccessDialog.vue'
import DeskIcon from './DeskIcon.vue'

const props=defineProps<{bundle:Bundle;busy:boolean;uncertain:boolean;error:string}>()
const emit=defineEmits<{close:[];navigate:[target:'info'|'archive'];retry:[]}>()
const project=computed(()=>props.bundle.project)
const search=ref(''),oldestFirst=ref(false)
const activity=ref<HTMLElement>(),input=ref<HTMLInputElement>(),pinned=ref(false)
const heading=ref<HTMLElement>(),expanded=ref(false),clipped=ref(false)
let observer:ResizeObserver|undefined
function measureTitle(){
  const el=heading.value
  if(el&&!expanded.value)clipped.value=el.scrollHeight>el.clientHeight+1
}
onMounted(()=>{
  measureTitle()
  if(heading.value&&typeof ResizeObserver!=='undefined'){
    observer=new ResizeObserver(measureTitle)
    observer.observe(heading.value)
  }
})
watch(expanded,measureTitle,{flush:'post'})
onBeforeUnmount(()=>observer?.disconnect())
const entries=computed(()=>props.bundle.records.filter(record=>record.kind==='HISTORY').map(record=>{
  const {action,actor,detail}=record.document
  const at=beijingDateTime(record.createdAt)
  // Some entries store the reason in both fields, without a separate action code.
  const repeated=!!detail?.trim()&&detail.trim()===action?.trim()
  return {
    id:record.id,day:at.slice(0,10),time:at.slice(11),actor:actor||'未记录操作人',
    title:repeated||!action?'项目变更':action,detail,
  }
}))
const visible=computed(()=>{
  const term=search.value.trim().toLowerCase()
  // The server provides the history sequence in descending order.
  const rows=entries.value.filter(row=>!term||[row.actor,row.title,row.detail,row.day,row.time].some(part=>part?.toLowerCase().includes(term)))
  return oldestFirst.value?rows.reverse():rows
})
watch([search,oldestFirst],()=>{
  // Return to the first match without displacing a pinned search field.
  const list=activity.value,scroller=list?.parentElement
  if(!list||!scroller)return
  const offset=list.getBoundingClientRect().top-scroller.getBoundingClientRect().top
  pinned.value=!!search.value.trim()&&offset<=0
  if(offset<0)scroller.scrollTop+=offset
})
watch([()=>props.error,()=>props.uncertain],()=>{
  const scroller=activity.value?.parentElement
  if(scroller&&(props.error||props.uncertain))scroller.scrollTop=0
},{flush:'post'})
function clear(){
  search.value=''
  input.value?.focus()
}
</script>

<template>
  <AccessDialog
    title="项目记录"
    :dialog-class="'project-log-dialog'+(entries.length>3?' has-history':entries.length?' short-history':'')"
    :busy="busy"
    @close="emit('close')"
  >
    <section class="log-project">
      <div class="log-identity">
        <h3
          ref="heading"
          :class="{abridged:!expanded}"
        >
          {{ project.title }}
        </h3>
        <span :class="['log-state',project.state]">{{ devStates[project.state]||project.state }}</span>
        <button
          v-if="clipped||expanded"
          type="button"
          :aria-expanded="expanded"
          @click="expanded=!expanded"
        >
          {{ expanded?'收起标题':'展开标题' }}
        </button>
      </div>
      <dl class="log-meta">
        <div><dt>负责人</dt><dd>{{ bundle.owner||'未分配' }}</dd></div>
        <div><dt>站点</dt><dd>{{ project.document.market||'未填写' }}</dd></div>
        <div><dt>计划完成</dt><dd>{{ project.document.endDate||'待安排' }}</dd></div>
      </dl>
      <div class="log-links">
        <button
          type="button"
          :disabled="busy||uncertain"
          @click="emit('navigate','info')"
        >
          <DeskIcon name="layers" />项目资料与文件 · {{ bundle.files.length }}
        </button>
        <button
          type="button"
          :disabled="busy||uncertain"
          @click="emit('navigate','archive')"
        >
          <DeskIcon name="handover" />项目归档与导出
        </button>
      </div>
    </section>
    <div
      v-if="uncertain||error"
      class="log-warning"
      role="alert"
    >
      <span>{{ error }}{{ uncertain?' 请核对上次操作结果。':'' }}</span>
      <button
        v-if="uncertain"
        type="button"
        :disabled="busy"
        @click="emit('retry')"
      >
        核对原请求结果
      </button>
    </div>

    <section
      ref="activity"
      :class="{'log-pinned':pinned}"
    >
      <div class="log-tools">
        <h3>变更记录 <span aria-live="polite">{{ search.trim()?visible.length+' / ':'' }}{{ entries.length }}</span></h3>
        <template v-if="entries.length">
          <div class="log-search">
            <svg
              viewBox="0 0 20 20"
              aria-hidden="true"
              width="16"
              height="16"
              fill="none"
              stroke="currentColor"
              stroke-width="1.7"
              stroke-linecap="round"
            >
              <circle
                cx="8.5"
                cy="8.5"
                r="5.8"
              /><path d="M13 13l4 4" />
            </svg>
            <input
              ref="input"
              v-model="search"
              aria-label="搜索记录、操作人或日期"
              placeholder="搜索记录、操作人或日期"
            >
            <button
              v-if="search"
              type="button"
              aria-label="清空搜索"
              @click="clear"
            >
              ×
            </button>
          </div>
          <button
            v-if="entries.length>1"
            type="button"
            class="log-sort"
            @click="oldestFirst=!oldestFirst"
          >
            <svg
              viewBox="0 0 20 20"
              width="16"
              height="16"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            >
              <path d="M3 5h7M3 10h5M3 15h3" />
              <path :d="oldestFirst?'M14 16V4m-3 3 3-3 3 3':'M14 4v12m-3-3 3 3 3-3'" />
            </svg>{{ oldestFirst?'最早在前':'最新在前' }}
          </button>
        </template>
      </div>
      <ol
        v-if="visible.length"
        class="log-timeline"
        aria-label="项目变更记录（北京时间）"
      >
        <li
          v-for="(row,i) in visible"
          :key="row.id"
        >
          <div
            v-if="row.day!==visible[i-1]?.day"
            class="log-day"
          >
            {{ row.day==='—'?'日期未记录':row.day }}
            <small v-if="i===0">北京时间</small>
          </div>
          <div class="log-event">
            <time>{{ row.time||'—' }}</time>
            <div class="log-description">
              <strong>{{ row.title }}</strong>
              <p v-if="row.detail">
                {{ row.detail }}
              </p>
            </div>
            <span class="log-actor">
              <svg
                viewBox="0 0 20 20"
                width="15"
                height="15"
                fill="none"
                stroke="currentColor"
                stroke-width="1.5"
                stroke-linecap="round"
                aria-hidden="true"
              >
                <circle
                  cx="10"
                  cy="6"
                  r="3.2"
                /><path d="M3.5 17a6.5 5.5 0 0 1 13 0" />
              </svg>{{ row.actor }}
            </span>
          </div>
        </li>
      </ol>
      <div
        v-else
        class="log-empty"
        role="status"
      >
        <DeskIcon
          name="history"
          :size="28"
        />
        <strong>{{ entries.length?'没有匹配的记录':'暂无变更记录' }}</strong>
        <button
          v-if="entries.length"
          type="button"
          @click="clear"
        >
          查看全部记录
        </button>
      </div>
    </section>
    <template #footer>
      <slot name="actions" />
      <button
        type="button"
        :disabled="busy"
        @click="emit('close')"
      >
        关闭
      </button>
    </template>
  </AccessDialog>
</template>

<style>
.access-dialog.project-log-dialog{
  --log-line:#e4eaf3;--log-text:#1a3051;--log-muted:#5c708c;--log-blue:#235abf;
  width:min(792px,calc(100vw - 24px));border-radius:12px;overflow:hidden;
  color:var(--log-text);font-size:13px;line-height:1.55;overflow-wrap:anywhere;
}
.project-log-dialog.has-history{height:min(670px,calc(100dvh - 32px))}
.project-log-dialog.short-history{height:min(520px,calc(100dvh - 32px))}
.project-log-dialog>.access-dialog-body{padding:0;overscroll-behavior:contain}
.project-log-dialog:is(.has-history,.short-history)>.access-dialog-body{flex:1}
.project-log-dialog>header,.project-log-dialog>footer{padding:10px 20px;border-color:var(--log-line)}
.project-log-dialog>header button{display:grid;place-items:center;color:#52647f;border:0;min-width:32px;padding:0;line-height:1}
.project-log-dialog>header button:hover{background:#f1f5fb}
.project-log-dialog .log-project{background:#f5f8fd;padding:17px 22px 14px;border-bottom:1px solid var(--log-line)}
.project-log-dialog :is(.log-identity,.log-meta,.log-links,.log-tools,.log-warning){display:flex;flex-wrap:wrap;align-items:center;gap:8px 12px}
.project-log-dialog h3{font-size:14px;margin:0;line-height:1.5;font-weight:650}
.project-log-dialog .log-identity h3{font-size:17px;min-width:0;max-width:100%;text-wrap:pretty}
.project-log-dialog .log-identity h3.abridged{display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.project-log-dialog .log-identity button{border:0;background:transparent;color:var(--log-blue);padding:0 4px;font-size:12px}
.project-log-dialog .log-state{background:#e5ecf8;color:#3e587d;font-weight:550;padding:2px 9px;border-radius:5px;font-size:12px}
.project-log-dialog .log-state.ACTIVE{background:#e0f3ed;color:#0b715a}
.project-log-dialog .log-state.PAUSED{background:#fff0d8;color:#90520b}
.project-log-dialog .log-state.COMPLETED{background:#e3ecff;color:var(--log-blue)}
.project-log-dialog .log-meta{margin:9px 0 13px;gap:6px 0}
.project-log-dialog .log-meta div{display:flex;align-items:baseline;gap:7px;padding-right:16px;min-width:0}
.project-log-dialog .log-meta div+div{border-left:1px solid #d9e2f0;padding-left:16px}
.project-log-dialog dt{color:var(--log-muted);font-size:12px;flex:none}
.project-log-dialog dd{margin:0;font-weight:520;min-width:0}
.project-log-dialog :is(.log-links button,.log-sort,.log-empty button,.log-warning button){
  background:#fff;color:var(--log-blue);display:inline-flex;align-items:center;justify-content:center;gap:6px;
  min-height:var(--ui-control-height);border:1px solid #d9e3f2;border-radius:6px;padding:5px 11px;font-size:13px;font-weight:530
}
.project-log-dialog :is(.log-links button,.log-sort,.log-empty button,.log-warning button):hover:not(:disabled){background:#edf4ff;border-color:#adc6ea}
.project-log-dialog .log-warning{background:#fff4e9;color:#93471c;padding:10px 22px}
.project-log-dialog .log-pinned{min-height:100%}
.project-log-dialog .log-tools{padding:14px 22px 10px;background:white;position:sticky;top:0;z-index:1;border-bottom:1px solid var(--log-line)}
.project-log-dialog .log-tools h3{display:flex;gap:7px;align-items:center;margin-right:auto}
.project-log-dialog .log-tools h3 span{color:var(--log-muted);background:#f1f5fa;font-size:12px;font-weight:550;min-width:22px;text-align:center;padding:1px 6px;border-radius:5px}
.project-log-dialog .log-sort{color:#415879;border-color:transparent;padding-inline:6px}
.project-log-dialog .log-search{position:relative;display:flex;align-items:center;min-width:0;flex:0 1 242px;color:#7587a2}
.project-log-dialog .log-search svg{position:absolute;left:10px;pointer-events:none}
.project-log-dialog .log-search input{width:100%;min-width:0;background:white;padding:0 32px;border:1px solid #d9e2ed;border-radius:6px;font-size:13px;min-height:var(--ui-control-height);color:var(--log-text)}
.project-log-dialog .log-search input:focus{border-color:#6697e9}
.project-log-dialog .log-search button{position:absolute;right:4px;border:0;background:transparent;padding:0;min-height:26px;min-width:26px;color:var(--log-muted);font-size:18px}
.project-log-dialog .log-timeline{list-style:none;margin:0;padding:0 22px 18px;font-variant-numeric:tabular-nums}
.project-log-dialog .log-day{display:flex;gap:12px;align-items:center;color:#3c577c;padding:17px 0 6px;font-weight:630}
.project-log-dialog .log-day small{color:#74849a;font-size:12px;font-weight:400}
.project-log-dialog .log-day::after{content:"";flex:1;height:1px;background:#edf1f6}
.project-log-dialog .log-event{display:grid;grid-template-columns:85px minmax(0,1fr) minmax(82px,18%);align-items:start;gap:0 14px;padding:10px 0 10px 18px;position:relative;min-width:0}
.project-log-dialog .log-event::before{content:"";position:absolute;left:4px;top:0;bottom:0;border-left:1px solid #dce5f2}
.project-log-dialog .log-event::after{content:"";position:absolute;left:1px;top:17px;width:7px;height:7px;background:#b5c5da;box-shadow:0 0 0 3px white;border-radius:50%}
.project-log-dialog li:first-child .log-event::after{background:#3673de;box-shadow:0 0 0 4px #e6efff}
.project-log-dialog .log-day+.log-event::before{top:18px}
.project-log-dialog li:last-child .log-event::before,.project-log-dialog li:has(+ li>.log-day) .log-event::before{bottom:calc(100% - 18px)}
.project-log-dialog .log-event time,.project-log-dialog .log-actor{color:var(--log-muted);line-height:21px;font-size:12px}
.project-log-dialog .log-actor{display:flex;align-items:flex-start;justify-content:flex-end;gap:5px}
.project-log-dialog .log-actor svg{flex:none;margin-top:3px;color:#8597b0}
.project-log-dialog .log-description{white-space:pre-wrap;min-width:0}
.project-log-dialog .log-description strong{font-weight:560}
.project-log-dialog .log-description p{margin:3px 0 0;color:#536983;line-height:1.65}
.project-log-dialog .log-empty{display:grid;justify-items:center;align-content:center;gap:9px;padding:32px 14px;color:#657892;min-height:148px}
.project-log-dialog .log-empty svg{color:#94a9c7}
.project-log-dialog .log-empty strong{font-weight:500}
.project-log-dialog .log-management{margin-right:auto;display:flex;flex-wrap:wrap;gap:8px}
#app .project-log-dialog .log-management .log-delete:not(:disabled){color:#b23830;background:transparent;border-color:transparent;padding-inline:6px}
#app .project-log-dialog .log-management .log-delete:hover:not(:disabled){background:#fff3f1}
@media(max-width:600px){
 .project-log-dialog :is(.log-project,.log-tools,.log-timeline),.project-log-dialog>header,.project-log-dialog>footer{padding-inline:13px}
 .project-log-dialog .log-search{order:3;flex-basis:100%}
 .project-log-dialog .log-meta{gap:4px 14px}
 .project-log-dialog .log-meta div,.project-log-dialog .log-meta div+div{border:0;padding:0}
 .project-log-dialog .log-links{gap:6px}
 .project-log-dialog .log-links button{padding-inline:7px;font-size:12px}
 .project-log-dialog .log-event{grid-template-columns:1fr 1fr;row-gap:3px}
 .project-log-dialog .log-description{grid-column:1/-1;grid-row:2}
 .project-log-dialog .log-management{gap:5px}
 #app .project-log-dialog .log-management button{padding-inline:9px}
}
@media(max-height:460px){.project-log-dialog .log-tools{position:static}}
</style>
