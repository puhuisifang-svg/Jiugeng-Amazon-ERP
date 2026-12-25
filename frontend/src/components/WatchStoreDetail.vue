<script setup lang="ts">
import { marketTitle } from './oalur/marketFacts'
import CandidateLinks from '@/components/launch/CandidateLinks.vue'
import { beijingDateTime, beijingDate } from '@/utils/dateTime'


import { createRequestId } from '@/utils/requestId'

import { vSingleSelect } from '@/directives/singleSelect'
import ProductImagePreview from './ProductImagePreview.vue'
import DatePicker from '@/components/DatePicker.vue'
import { computed, nextTick, onBeforeUnmount, ref, shallowRef, watch } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { useCollectionStatus } from '@/composables/useCollectionStatus'
import { discoveryIndex, discoverySignal, discoveryStart, lastSeen, type StoreProduct as Product } from '@/composables/watchDiscovery'
import { isNovel, noveltyStatus, noveltyLabel } from '@/composables/watchNovelty'
import { confirmAction } from '@/state/uiConfirmation'
import { session } from '@/state/session'
import { monitoringApi } from '@/api/monitoring'
import { apiRequest } from '@/api/client'
import type { WatchStoreDto, WatchEventDto } from '@/api/resources'
import SuccessToast from './SuccessToast.vue'
import ListPagination from './ListPagination.vue'
import HorizontalTableViewport from './HorizontalTableViewport.vue'
import UnsavedChangesDialog from './UnsavedChangesDialog.vue'
import StoreTimingForm from './StoreTimingForm.vue'
import '@/styles/monitoringWorkbench.css'
import '@/styles/watchDiscovery.css'
const props=defineProps<{store:WatchStoreDto|undefined;writable:boolean;newProducts?:WatchEventDto[]|undefined;initialTab?:string}>()
const candidateWritable=computed(()=>session.canAccess(['watch.read','selection.write']))
const emit=defineEmits<{close:[];changed:[]}>()
const monitorIds=ref(new Map<string,string>())
const monitorWritable=computed(()=>props.writable && session.canAccess(['monitoring.write']))
const activeStore=ref(false)
const mayRetry=computed(()=>props.writable && activeStore.value && session.canAccess(['watch.collect']))
const clock = ref(Date.now())
const expanded=ref('')
const earlyOnly = ref(false), showRules=ref(false)
const liveProducts = computed(()=>detail.value?.automaticProducts ?? [])
const lastObservation = computed(()=>lastSeen(liveProducts.value))
const index = computed(()=>discoveryIndex(liveProducts.value,events.value,clock.value,activeStore.value))
function signal(product:Product) {
 const event = product.event ?? index.value.latest.get(product.asin)
 return event ? index.value.signals.get(event)! : discoverySignal(undefined,product,clock.value,false)
}
function hasProduct(p:Product){ return index.value.byAsin.has(p.asin) }
interface Detail {automaticProducts:Product[]}
const detail=shallowRef<Detail>(), events=shallowRef<WatchEventDto[]>([]), dialog=ref<HTMLDialogElement>(), timing=ref<InstanceType<typeof StoreTimingForm>>()
const error=ref(''), eventError=ref(''), busy=ref(false), loading=ref(false), tab=ref('online'), q=ref(''), page=ref(1), size=ref(20), unsaved=ref(false), notice=ref(''), settingsVisited=ref(false)
const judgement=ref('NOVEL')
const applied=ref({q:'',from:'',to:'',judgement:'NOVEL'})
const isRecord=computed(()=>['new','novelty'].includes(tab.value))
const filters=computed(()=>isRecord.value?applied.value:{q:q.value,from:from.value,to:to.value,judgement:judgement.value})
function search(){
 if(invalidRange.value)return
 if(judgement.value!=='NOVEL'||!activePreset(7))earlyOnly.value=false
 applied.value={q:q.value.trim(),from:from.value,to:to.value,judgement:judgement.value}
 page.value=1
 chosen.value=[]
}
const chosen=ref<string[]>([]), from=ref(''), to=ref(''), version=ref(0)
const draft=ref({name:'',owner:'',remark:'',enabled:true}), baseline=ref('')
function day(value:string){return beijingDate(value)}
function date(value:string){return beijingDateTime(value)}
const today=()=>beijingDate(clock.value)
function todayRange(){from.value=today();to.value=today()}
const online=computed(()=>detail.value?.automaticProducts.filter(p=>p.missingCount<2)??[])
const eventDays = computed(()=>index.value.days)
const eventsReady = computed(()=>!!detail.value && !loading.value && !eventError.value)
const overview = computed(()=>[
 {id:'online',label:'在线产品',value:detail.value?online.value.length:null},
 {id:'new',label:'今日上架',value:eventsReady.value?index.value.listed:null},
 {id:'novelty',label:'今日新品',value:eventsReady.value?index.value.novel:null},
 {id:'early',label:'近7天优先跟踪',value:eventsReady.value?index.value.early:null},
 {id:'pending',label:'近7天待核实',value:eventsReady.value?index.value.pending:null},
])
const shortcuts=[{days:1,label:'今天'},{days:7,label:'近7天'},{days:30,label:'近30天'},{days:0,label:'全部'}]
function preset(days:number) {
 from.value=days?discoveryStart(today(),days):''
 to.value=days?today():''
 earlyOnly.value=false
 search()
}
function activePreset(days:number) {
 return from.value===(days?discoveryStart(today(),days):'') && to.value===(days?today():'')
}
function openGroup(id:string) {
 switchTab(id==='pending'||id==='early'?'novelty':id)
 if(id==='pending'||id==='early'){
  judgement.value=id==='pending'?'PENDING':'NOVEL'
  preset(7)
  earlyOnly.value=id==='early'
 }
}
const activeGroup = computed(()=>{
 if (tab.value==='online'&&!from.value&&!to.value&&!q.value) return 'online'
 if (!isRecord.value||filters.value.q||onlySupplement.value) return ''
 if (earlyOnly.value) return 'early'
 if (filters.value.to!==today()) return ''
 if (tab.value==='novelty'&&filters.value.judgement==='PENDING'&&filters.value.from===index.value.start)return 'pending'
 if (filters.value.from===today()&&(tab.value==='new'||filters.value.judgement==='NOVEL'))return tab.value
 return ''
})
const fieldLabels:Record<string,string>={title:'标题',imageUrl:'图片',price:'价格',rating:'评分',ratingCount:'评分人数'}
function supplementLabel(p:Product){
 const fields=p.oalurFields?.map(k=>fieldLabels[k]).filter(Boolean).join('、')
 return [p.provider==='oalur-us'?'鸥鹭购物车匹配':'',fields?'鸥鹭补充'+fields:''].filter(Boolean).join(' · ')
}
const sourceProducts = computed<Product[]>(() => {
 const products = detail.value?.automaticProducts ?? []
 if (!isRecord.value) return products
 const byAsin = index.value.byAsin
 return events.value.map(e => {
  const product = byAsin.get(e.asin)
  const eventTitle = e.title?.trim() === '监控新品 '+e.asin ? '' : e.title
  return { ...product, event: e, provider: product?.provider ?? 'event', asin: e.asin, title: marketTitle(e.asin, product?.title, eventTitle),
   firstAt: e.detectedAt, lastAt: product?.lastAt ?? '', missingCount: product?.missingCount ?? 0, missingAt: product?.missingAt ?? null }
 })
})
const invalidRange=computed(()=>!!from.value&&!!to.value&&from.value>to.value)
const onlySupplement = ref(false)
const matchingProducts = computed(() => {
 const { q, from, to, judgement } = filters.value
 if (from && to && from > to) return []
 const asin = q.toUpperCase(), title = q.toLowerCase()
 return sourceProducts.value.filter(p => {
  if (!isRecord.value && (tab.value === 'missing' ? p.missingCount < 2 : p.missingCount >= 2)) return false
  if (earlyOnly.value && signal(p).tone!=='early') return false
  if (tab.value === 'novelty' && (!p.event || (judgement !== 'ALL' &&
    !(judgement === 'NOVEL' ? isNovel(p.event) : noveltyStatus(p.event) === judgement)))) return false
  if (q && !p.asin.includes(asin) && !p.title.toLowerCase().includes(title)) return false
  if (!from && !to) return true
  const first = p.event ? eventDays.value.get(p.event)! : day(p.firstAt)
  return (!from || first >= from) && (!to || first <= to)
 })
})
const supplemented = computed(() => matchingProducts.value.filter(p=>p.provider==='oalur-us'||p.oalurFields?.length))
const auto = computed(() => onlySupplement.value ? supplemented.value : matchingProducts.value)
const total=computed(()=>auto.value.length)
const dirty=computed(()=>JSON.stringify(draft.value)!==baseline.value||!!timing.value?.dirty)
const locked=computed(()=>busy.value||!!timing.value?.busy)
const visible=computed(()=>auto.value.slice((page.value-1)*size.value,page.value*size.value))
const displayRows=computed(()=>visible.value.map(p=>({p,signal:signal(p),record:p.event??index.value.latest.get(p.asin)})))
function switchTab(id:string){earlyOnly.value=false;onlySupplement.value=false;tab.value=id;if(id==='settings')settingsVisited.value=true;if(['new','novelty'].includes(id))todayRange();else{from.value='';to.value=''}q.value='';judgement.value='NOVEL';applied.value={q:'',from:from.value,to:to.value,judgement:'NOVEL'}}
const results=ref<HTMLElement>()
function scrollToFirst(){
 expanded.value=''
 const viewport=results.value?.querySelector('.table-viewport')
 if(viewport){viewport.scrollTop=0;viewport.scrollLeft=0}
}
watch([filters,tab,size,onlySupplement,earlyOnly],()=>{page.value=1;chosen.value=[];scrollToFirst()})
watch(page,()=>{chosen.value=[];scrollToFirst()})
watch(total,value=>{page.value=Math.min(page.value,Math.max(1,Math.ceil(value/size.value)))})
watch(visible,rows=>{
 const ids = new Set(rows.map(p=>p.asin))
 if(chosen.value.some(id=>!ids.has(id)))chosen.value=chosen.value.filter(id=>ids.has(id))
})
function togglePage(checked:boolean){chosen.value=checked?[...new Set(visible.value.map(p=>p.asin))]:[]}
const addable = computed(()=>chosen.value.filter(asin=>index.value.byAsin.has(asin)))
watch(()=>props.newProducts,value=>{if(value!==undefined){events.value=value;switchTab(props.initialTab==='novelty'?'novelty':'new')}})
const candidateLinks=ref<{id:string;asin:string}[]>([])
let request = 0, eventSerial = 0
const novelty = useCollectionStatus('WATCH_NOVELTY', () => {
 if (props.store) void loadEvents(props.store.id, request)
}, undefined, () => isRecord.value ? visible.value.flatMap(p => p.event?.id ? [p.event.id] : []) : [])
async function loadEvents(id: string, current: number) {
 const serial = ++eventSerial
 try {
  const result = await apiRequest<WatchEventDto[]>(`/v1/watch/stores/${id}/events`)
  if (current !== request || serial !== eventSerial || !Array.isArray(result)) return
  clock.value=Date.now()
  events.value = result
  eventError.value = ''
 } catch (e) {
  if (current === request && serial === eventSerial) eventError.value = e instanceof Error ? e.message : '上架记录加载失败'
 }
}
onBeforeUnmount(() => { request++ })
watch(()=>props.store,async value=>{
 const current = ++request
 if(!value)return
 clock.value=Date.now();candidateLinks.value=[];monitorIds.value.clear()
 detail.value=undefined;events.value=props.newProducts??[];error.value='';eventError.value='';notice.value='';settingsVisited.value=false;chosen.value=[];page.value=1;switchTab(props.initialTab==='recent'?'online':props.initialTab??(props.newProducts===undefined?'online':'new'))
 activeStore.value=value.status==='ACTIVE';version.value=value.version??0;draft.value={name:value.storeName,owner:value.owner??'',remark:value.remark??'',enabled:value.status==='ACTIVE'};baseline.value=JSON.stringify(draft.value)
 await nextTick()
 if (current !== request) return
 dialog.value?.showModal();loading.value=true
 try{
  const result=await apiRequest<Detail>(`/v1/watch/stores/${value.id}`)
  if(current!==request)return
  detail.value=result
  await loadEvents(value.id,current)
  if(current===request&&props.initialTab==='recent'&&tab.value==='online'&&!q.value&&!from.value&&!to.value&&!chosen.value.length&&!onlySupplement.value &&
   events.value.some(e=>eventDays.value.get(e)!>=index.value.start&&eventDays.value.get(e)!<=index.value.end)){
   switchTab('new')
   preset(7)
  }
 }catch(e){if(current===request)error.value=e instanceof Error?e.message:'店铺详情加载失败'}
 finally{if(current===request)loading.value=false}
}, { immediate: true })
onBeforeRouteLeave(()=>{if(props.store&&locked.value)return false;if(props.store&&dirty.value){unsaved.value=true;return false}return true})
function close(){if(locked.value)return;if(dirty.value)unsaved.value=true;else discard()}
function discard(){request++;unsaved.value=false;dialog.value?.close();emit('close')}
async function save(){if(!props.store||!props.writable||locked.value)return;busy.value=true;error.value='';try{const result=await apiRequest<WatchStoreDto>(`/v1/watch/stores/${props.store.id}`,{method:'PUT',body:JSON.stringify({...draft.value,version:version.value})});activeStore.value=result.status==='ACTIVE';version.value=result.version??version.value;baseline.value=JSON.stringify(draft.value);notice.value='店铺信息已保存';emit('changed')}catch(e){error.value=e instanceof Error?e.message:'保存失败'}finally{busy.value=false}}
async function monitor(asins:string[]){
 if(!monitorWritable.value||locked.value||!asins.length)return
 busy.value=true
 error.value=''
 try{
  const result=await monitoringApi.create({requestId:createRequestId(),asins,tags:[],remark:''})
  const created=result.filter(r=>r.status==='CREATED')
  const existing=result.filter(r=>r.status==='EXISTS')
  for(const item of [...created,...existing])if(item.id)monitorIds.value.set(item.asin,item.id)
  notice.value=`已添加 ${created.length} 个，已存在 ${existing.length} 个`
  const failed=result.filter(r=>!['CREATED','EXISTS'].includes(r.status))
  if(failed.length)error.value=failed.map(r=>r.message).join('；')
  chosen.value=[]
 }catch(e){error.value=e instanceof Error?e.message:'添加监控失败'}
 finally{busy.value=false}
}
async function addCandidates(asins:string[]){
 candidateLinks.value=[]
 if(!props.store||!candidateWritable.value||locked.value||!asins.length)return
 busy.value=true;error.value='';let created=0,reused=0;const failed:string[]=[]
 for(const asin of asins)try{const result=await apiRequest<{candidateId:string;reused:boolean}>(`/v1/watch/stores/${props.store.id}/candidates`,{method:'POST',body:JSON.stringify({asin})});if(result.candidateId)candidateLinks.value.push({id:result.candidateId,asin});if(result.reused)reused++;else created++}catch(e){failed.push(`${asin}：${e instanceof Error?e.message:'加入失败'}`)}
 notice.value=`候选池：新增 ${created} 个，已存在 ${reused} 个`;error.value=failed.join('；');chosen.value=[];busy.value=false
}
async function retryNovelty(event:WatchEventDto){if(!mayRetry.value||locked.value||novelty.pending(event.id))return;if(await novelty.collect(event.id))notice.value='日期补采已排队，上架记录不受影响';else error.value=novelty.error.value}
async function markNovelty(event:WatchEventDto,action:string){
 if(!props.writable||locked.value||!await confirmAction(action==='RESET'?'撤销人工标记，恢复自动判定？':action==='EXCLUDED'?'将此商品排除出新品统计？上架记录会保留。':'确认此商品为新品？该人工判断会计入首次发现当天的新品统计。'))return
 busy.value=true;error.value=''
 try{const result=await apiRequest<WatchEventDto>(`/v1/watch/events/${event.id}/novelty`,{method:'PUT',body:JSON.stringify({version:event.noveltyVersion??0,action})});eventSerial++;events.value=events.value.map(e=>e.id===result.id?result:e);notice.value='新品标记已保存';emit('changed')}catch(e){error.value=e instanceof Error?e.message:'保存失败'}finally{busy.value=false}
}
</script>
<template>
  <dialog
    ref="dialog"
    class="store-detail monitor-workbench watch-review"
    aria-label="店铺监控详情"
    @cancel.prevent="close"
  >
    <header class="store-detail-header">
      <div class="store-identity">
        <span
          class="store-avatar"
          aria-hidden="true"
        >店</span><div>
          <h2>{{ draft.name && !dirty?draft.name:store?.storeName }} <small>{{ activeStore?'监控中':'已暂停' }}</small></h2>
          <p class="store-subtitle">
            美国站 · {{ store?.storeKey }} · {{ (!dirty?draft.owner:store?.owner)||'未分配' }}
          </p>
        </div>
      </div>
      <span class="watch-last">最近观测 <b>{{ lastObservation?beijingDateTime(lastObservation):loading?'加载中…':'暂无观测' }}</b></span>
      <button
        class="watch-close"
        :disabled="locked"
        @click="close"
      >
        关闭
      </button>
    </header>
    <div
      class="store-overview"
      role="group"
      aria-label="快速查看店铺商品"
    >
      <button
        v-for="entry in overview"
        :key="entry.id"
        :data-group="entry.id"
        :aria-pressed="activeGroup===entry.id"
        :disabled="entry.value==null||locked"
        @click="openGroup(entry.id)"
      >
        <span>{{ entry.label }}</span><strong>{{ entry.value?.toLocaleString()??'—' }}</strong>
      </button>
    </div>
    <nav
      class="store-detail-tabs"
      aria-label="店铺详情页签"
    >
      <button
        v-for="t in [{id:'online',label:'在线产品'},{id:'missing',label:'疑似下架产品'},{id:'new',label:'上架记录'},{id:'novelty',label:'新品记录'},{id:'settings',label:'店铺设置'}]"
        :key="t.id"
        :aria-pressed="tab===t.id"
        @click="switchTab(t.id)"
      >
        {{ t.label }}
      </button>
    </nav>
    <SuccessToast :message="notice" /><CandidateLinks
      v-if="candidateLinks.length"
      :links="candidateLinks"
      @close="candidateLinks=[]"
    />
    <div
      ref="results"
      class="store-body"
      :class="{'store-body-products':tab!=='settings'}"
    >
      <p
        v-if="error"
        class="mw-error"
        role="alert"
      >
        {{ error }}
      </p><p
        v-if="loading"
        role="status"
      >
        正在加载店铺数据…
      </p>
      <template v-if="tab!=='settings'">
        <form
          class="store-product-filters"
          :class="{'store-record-filters':isRecord}"
          @submit.prevent="search"
        >
          <div
            class="watch-period"
            role="group"
            aria-label="快速选择发现日期"
          >
            <button
              v-for="range in shortcuts"
              :key="range.days"
              type="button"
              :aria-pressed="activePreset(range.days)"
              @click="preset(range.days)"
            >
              {{ range.label }}
            </button>
          </div>
          <label class="date-range-filter"><span class="store-date-label">发现日期</span><DatePicker
            v-model="from"
            v-model:end="to"
            range
            type="date"
            :start-label="isRecord?'上架开始日期':'首次发现开始日期'"
            :end-label="isRecord?'上架结束日期':'首次发现结束日期'"
          /></label><label class="store-search"><input
            v-model="q"
            placeholder="商品标题 / ASIN"
            aria-label="搜索标题或ASIN"
          ></label><label v-if="tab==='novelty'">判断结果<select
            v-model="judgement"
            v-single-select
            aria-label="新品判断结果"
          ><option value="NOVEL">新品候选 / 疑似 / 已确认</option><option value="PENDING">待核实</option><option value="OLD">老链接</option><option value="EXCLUDED">已排除</option><option value="ALL">全部记录</option></select></label><button
            v-if="isRecord"
            class="mw-primary"
            :disabled="loading||invalidRange"
            type="submit"
            @click.prevent="search"
          >
            搜索
          </button>
        </form>
        <div class="store-product-actions">
          <button
            v-if="earlyOnly"
            class="watch-clear"
            @click="earlyOnly=false"
          >
            只看优先跟踪 ×
          </button>
          <span
            v-if="!chosen.length"
            class="watch-explain"
          >{{ tab==='novelty'?'新品窗口为 60 天，补采不改变首次发现日。':isRecord?'发现日按北京时间统计，初次建档不计入上架。':tab==='missing'?'连续多次未见，无法确认下架。':'“起”为其他卖家最低报价，鸥鹭仅补充部分商品。' }}</span>
          <span
            v-else
            class="watch-picked"
          >已选 {{ chosen.length }} 款 <button
            class="mw-link"
            @click="chosen=[]"
          >取消选择</button></span>
          <button
            class="mw-link"
            :aria-expanded="showRules"
            @click="showRules=!showRules"
          >
            {{ showRules?'收起说明':'判断依据' }}
          </button>
          <div
            v-show="chosen.length"
            class="watch-batch"
          >
            <button
              class="mw-primary"
              :disabled="!monitorWritable||!chosen.length||locked||loading"
              @click="monitor(chosen)"
            >
              批量添加产品监控
            </button><button
              v-if="candidateWritable"
              class="mw-primary"
              :disabled="!addable.length||locked||loading"
              @click="addCandidates(addable)"
            >
              批量加入候选池
            </button>
            <small v-if="candidateWritable&&addable.length<chosen.length">仅 {{ addable.length }} 款有商品快照可加入候选</small>
          </div>
          <button
            v-if="supplemented.length||onlySupplement"
            class="mw-link"
            :aria-pressed="onlySupplement"
            @click="onlySupplement=!onlySupplement"
          >
            {{ onlySupplement?'显示全部（'+matchingProducts.length+'）':'只看鸥鹭补充（'+supplemented.length+'）' }}
          </button>
        </div>
        <div
          v-if="showRules"
          class="watch-rules"
        >
          <p>首次发现按北京时间归档，不代表实际首次上架。按美国西部日期计算首次可用到发现的天数，0–60 天计为新品候选。缺日期不自动认定，人工标记优先。</p>
          <p>优先跟踪为近 7 天发现、首次可用至今不超过 14 天、近 48 小时见过的新品候选或已确认新品。排除暂停店铺、多次未见、无快照及日期异常的商品。</p>
          <p>最近观测指最近看到该商品的时间。鸥鹭上架日与报价仅供参考，购物车匹配只覆盖部分在售商品。评分人数不能用于推算销量。</p>
        </div>
        <p
          v-if="invalidRange"
          class="mw-error"
          role="alert"
        >
          开始日期不能晚于结束日期。
        </p>
        <p
          v-if="eventError"
          class="mw-error"
          role="alert"
        >
          {{ eventError }} <button @click="store&&loadEvents(store.id,request)">
            重试
          </button>
        </p>
        <HorizontalTableViewport>
          <table
            class="mw-table ui-action-table watch-products"
          >
            <thead>
              <tr>
                <th>
                  <input
                    type="checkbox"
                    aria-label="选择本页商品"
                    :checked="!!visible.length&&visible.every(p=>chosen.includes(p.asin))"
                    @change="togglePage(($event.target as HTMLInputElement).checked)"
                  >
                </th><th>商品 / ASIN</th><th>跟踪建议</th>
                <th>价格 / 星级评分</th>
                <th>首次发现 / 最近观测</th>
                <th v-if="isRecord">
                  亚马逊首次可用日期
                </th>
                <th>操作</th>
              </tr>
            </thead><tbody>
              <template
                v-for="{p,signal:hint,record} in displayRows"
                :key="p.event?.id||p.provider+p.asin"
              >
                <tr
                  :class="{'watch-checked':chosen.includes(p.asin)}"
                >
                  <td>
                    <input
                      v-model="chosen"
                      type="checkbox"
                      :value="p.asin"
                      :aria-label="`选择 ${p.asin}`"
                    >
                  </td><td>
                    <div class="mw-cell-product">
                      <ProductImagePreview
                        v-if="p.imageUrl"
                        :src="p.imageUrl"
                        :fallback-url="p.fallbackImageUrl"
                        :alt="p.asin + ' 商品图片'"
                      /><span
                        v-else
                        class="store-image-empty"
                      >暂无图片</span><div>
                        <a
                          :title="p.title"
                          :href="`https://www.amazon.com/dp/${p.asin}`"
                          target="_blank"
                          rel="noopener noreferrer"
                        >{{ p.title }}</a><small>{{ p.asin }}</small>
                        <small v-if="supplementLabel(p)">{{ supplementLabel(p) }}</small>
                      </div>
                    </div>
                  </td>
                  <td class="watch-signal">
                    <span :data-tone="hint.tone">{{ hint.label }}</span>
                    <small>{{ hint.reason }}</small>
                    <small v-if="record?.noveltyOverride&&hint.label!==noveltyLabel(record)">{{ noveltyLabel(record) }}</small>
                    <small v-if="record&&novelty.state(record.id)">{{ novelty.label(record.id) }} {{ novelty.state(record.id)?.reason }}</small>
                  </td>
                  <td class="store-price">
                    <b>{{ p.price!=null?`US$ ${Number(p.price).toFixed(2)}${p.priceType==='OFFER_FROM'?' 起':''}`:'暂无公开报价' }}</b>
                    <small v-if="p.ratingCount===0">尚无评分（0 人）</small>
                    <small v-else><span
                      v-if="p.rating"
                      class="store-rating"
                    >★ {{ p.rating }}</span><span v-else>暂无公开评分</span>{{ p.ratingCount!=null?' · '+p.ratingCount.toLocaleString()+' 人':'' }}</small>
                  </td>
                  <td class="watch-dates">
                    <span :title="'首次发现 '+date(p.firstAt)">{{ isRecord?date(p.firstAt).slice(0,16):day(p.firstAt) }}</span>
                    <small :title="p.lastAt?'最近观测 '+date(p.lastAt):'未匹配到商品快照'">{{ !p.lastAt?'暂无商品快照':p.lastAt===p.firstAt?'同次观测':date(p.lastAt).slice(0,16) }}</small>
                    <small v-if="p.missingCount>=2">未见 {{ p.missingCount }} 次</small>
                  </td>
                  <td
                    v-if="isRecord"
                    class="watch-check"
                  >
                    <span>{{ record?.availableDate||'未观测' }}</span>
                    <small v-if="!record?.availableDate&&p.oalurListedAt">鸥鹭上架日 {{ p.oalurListedAt }}（仅供参考）</small>
                    <button
                      v-if="record"
                      class="mw-link watch-verify"
                      :aria-expanded="expanded===record.id"
                      :aria-label="'核实 '+p.asin"
                      @click="expanded=expanded===record.id?'':record.id"
                    >
                      {{ expanded===record.id?'收起核实':noveltyStatus(record)==='PENDING'?'核实日期':'查看判定' }} {{ expanded===record.id?'⌃':'⌄' }}
                    </button>
                  </td>
                  <td class="watch-row-actions">
                    <RouterLink
                      v-if="monitorIds.has(p.asin)&&session.canAccess(['monitoring.read'])"
                      :to="'/product-monitoring/'+encodeURIComponent(monitorIds.get(p.asin)!)"
                      class="watch-monitor-link"
                      target="_blank"
                      rel="noopener"
                    >
                      查看产品监控 ↗
                    </RouterLink>
                    <button
                      v-else
                      class="mw-link"
                      :disabled="!monitorWritable||locked||loading"
                      @click="monitor([p.asin])"
                    >
                      添加产品监控
                    </button><button
                      v-if="candidateWritable"
                      class="mw-link"
                      :disabled="locked||loading||!hasProduct(p)"
                      :title="!hasProduct(p)?'没有匹配的商品快照，暂时无法加入候选池':undefined"
                      @click="addCandidates([p.asin])"
                    >
                      加入候选池
                    </button>
                  </td>
                </tr>
                <tr
                  v-if="isRecord&&record&&expanded===record.id"
                  class="watch-evidence-row"
                >
                  <td colspan="7">
                    <div class="watch-evidence">
                      <div>
                        <b>{{ noveltyLabel(record) }}</b>
                        <span v-if="record.noveltyOverride"> · 人工标记</span>
                        <small>{{ record.noveltyReason||'等待补采亚马逊首次可用日期' }}</small>
                        <small v-if="record.noveltyCheckedAt">核实于 {{ date(record.noveltyCheckedAt) }}</small>
                        <a
                          :href="`https://www.amazon.com/dp/${p.asin}`"
                          target="_blank"
                          rel="noopener noreferrer"
                        >查看来源 ↗</a>
                      </div>
                      <div class="watch-mark">
                        <button
                          class="mw-link"
                          :disabled="!mayRetry||locked||novelty.pending(record.id)"
                          @click="retryNovelty(record)"
                        >
                          补采日期
                        </button>
                        <button
                          v-if="record.noveltyOverride"
                          class="mw-link"
                          :disabled="!writable||locked"
                          @click="markNovelty(record,'RESET')"
                        >
                          撤销标记
                        </button>
                        <template v-else>
                          <button
                            class="mw-link"
                            :disabled="!writable||locked"
                            @click="markNovelty(record,'CONFIRMED')"
                          >
                            确认新品
                          </button>
                          <button
                            class="mw-link"
                            :disabled="!writable||locked"
                            @click="markNovelty(record,'EXCLUDED')"
                          >
                            排除
                          </button>
                        </template>
                      </div>
                    </div>
                  </td>
                </tr>
              </template>
              <tr v-if="!loading&&!total&&detail&&!(isRecord&&eventError)">
                <td
                  :colspan="isRecord?7:6"
                  class="mw-empty"
                >
                  <strong>{{ earlyOnly?'近期没有符合优先跟踪条件的新品':tab==='novelty'?'暂无符合条件的新品记录':isRecord?'所选时段暂无上架记录':'暂无符合条件的产品' }}</strong>{{ tab==='novelty'?'可切换“待核实”或“全部记录”，查看日期补采与判断结果。':isRecord?'可调整日期范围查看历史上架。':'可调整搜索条件，或等待店铺采集完成。' }}
                </td>
              </tr>
            </tbody>
          </table>
        </HorizontalTableViewport>
      </template>
      <div
        v-if="settingsVisited"
        v-show="tab==='settings'"
        class="store-settings-layout"
      >
        <section class="store-settings-card">
          <div class="store-card-heading">
            <div><h3>店铺基本信息</h3><p>维护名称、负责人和备注，暂停监控会保留历史记录。</p></div>
          </div><form
            id="store-basic-form"
            class="store-basic-form"
            @submit.prevent="save"
          >
            <fieldset :disabled="!writable||locked">
              <div class="store-settings-grid">
                <label>店铺名称<input
                  v-model="draft.name"
                  required
                  maxlength="200"
                ></label><label>监控人<input
                  v-model="draft.owner"
                  maxlength="100"
                ></label><label>监控状态<select
                  v-model="draft.enabled"
                  v-single-select
                ><option :value="true">监控中</option><option :value="false">暂停监控</option></select></label><label class="store-form-wide">备注<textarea
                  v-model="draft.remark"
                  maxlength="1000"
                  rows="3"
                  placeholder="记录该店铺的关注重点"
                /></label>
              </div>
            </fieldset>
          </form>
        </section>
        <StoreTimingForm
          v-if="store"
          ref="timing"
          :store-id="store.id"
          :writable="writable&&!busy"
          hide-actions
          @saved="emit('changed')"
        />
      </div>
    </div>
    <footer class="ui-dialog-actions">
      <ListPagination
        v-if="tab!=='settings'"
        v-model:page="page"
        v-model:page-size="size"
        :total="total"
        :disabled="loading"
      /><div
        v-else
        class="store-settings-footer"
      >
        <span class="store-footer-hint">店铺信息与采集计划分别保存</span><div>
          <button
            :disabled="!writable||locked||JSON.stringify(draft)===baseline"
            form="store-basic-form"
            type="submit"
          >
            {{ busy?'保存中…':'保存店铺信息' }}
          </button><button
            class="mw-primary"
            :disabled="!writable||locked||!timing?.dirty"
            @click="timing?.save()"
          >
            {{ timing?.busy?'保存中…':'保存采集计划' }}
          </button>
        </div>
      </div>
    </footer>
    <UnsavedChangesDialog
      v-if="unsaved"
      @keep="unsaved=false"
      @discard="discard"
    />
  </dialog>
</template>
