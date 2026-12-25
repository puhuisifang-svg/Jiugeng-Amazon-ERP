<script setup lang="ts">
import CandidateLinks from '@/components/launch/CandidateLinks.vue'
import { beijingDateTimeInput, beijingInputToIso } from '@/utils/dateTime'

import { createRequestId } from '@/utils/requestId'

import { vSingleSelect } from '@/directives/singleSelect'
import MonitorImageGallery from '@/components/MonitorImageGallery.vue'
import { monitorImages } from '@/utils/monitorImages'
import DatePicker from '@/components/DatePicker.vue'
import { launchApi } from '@/api/launch'
import { useCollectionStatus } from '@/composables/useCollectionStatus'
import '@/styles/monitoringWorkbench.css'
import '@/styles/productMonitor.css'
import { confirmAction } from '@/state/uiConfirmation'
import ProductMonitorDetail from '@/components/ProductMonitorDetail.vue'
import MonitorInlineEditor from '@/components/MonitorInlineEditor.vue'
import ListPagination from '@/components/ListPagination.vue'
import SuccessToast from "@/components/SuccessToast.vue"
import HorizontalTableViewport from '@/components/HorizontalTableViewport.vue'
import MonitoringPencil from '@/components/MonitoringPencil.vue'
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import {useOalurRefresh} from '@/components/oalur/refresh'
import {monitorInsight} from '@/components/oalur/monitorInsight'
import {monitorMarket,marketColumns} from '@/components/oalur/monitorMarket'
import {oalurApi,type OalurData} from '@/api/oalur'
import { monitoringApi, type FieldName, type MonitorDetail, type MonitorFields, type MonitorResult, type MonitorSnapshot, type MonitorTarget, type SnapshotInput } from '@/api/monitoring'
import { session } from '@/state/session'

const route = useRoute()
const router = useRouter()
const market=ref<Record<string,OalurData>>({})
const rows = ref<MonitorTarget[]>([]), total = ref(0), active = ref(0)
const loading = ref(false), busy = ref(false), error = ref(''), notice = ref('')
const filters = reactive({ q: '', searchBy: 'ASIN', status: 'ALL', owner: '', tag: '', followed: false, page: 0, size: 20 })
let appliedFilters = { ...filters }
const selected = ref<string[]>([]), batchAction = ref('PAUSE'), batchTags = ref('')
const detail = ref<MonitorDetail>(), history = ref<MonitorSnapshot[]>([]), historyPage = ref(0), historyTotal = ref(0)
const modal = ref<HTMLDialogElement>(), modalKind = ref<'create' | 'columns' | 'snapshot'>('create')
const createAsins = ref(''), createTags = ref(''), createRemark = ref(''), results = ref<MonitorResult[]>([])
const columnLabels: Record<string, string> = { brand: '品牌', price: '价格', availability: '可售状态', owner: '监控人', tags: '标签', updated: '最近观测', source: '来源' }
const columns = ref(Object.keys(columnLabels)), draftColumns = ref<string[]>([]), columnSearch = ref('')
const fieldLabels: Record<FieldName, string> = { title: '标题', brand: '品牌', imageUrl: '主图 URL', bullets: '五点描述', price: '价格', currency: '币种', availability: '可售状态' }
const fieldNames = Object.keys(fieldLabels) as FieldName[]
const modes = reactive<Record<FieldName, string>>({ title: 'VALUE', brand: 'UNKNOWN', imageUrl: 'UNKNOWN', bullets: 'UNKNOWN', price: 'UNKNOWN', currency: 'VALUE', availability: 'UNKNOWN' })
const values = reactive<Record<FieldName, string>>({ title: '', brand: '', imageUrl: '', bullets: '', price: '', currency: 'USD', availability: 'AVAILABLE' })
const observation = reactive({ source: 'MANUAL', quality: 'COMPLETE', at: '', reason: '' })
let createRequest: { signature: string; id: string } | undefined
let snapshotRequest: { signature: string; id: string } | undefined
let loadSerial = 0
const isDetail = computed(() => typeof route.params.id === 'string')
const refreshPending = ref(false)
const collection = useCollectionStatus('PRODUCT', () => { refreshPending.value = true }, undefined,
  () => isDetail.value ? [String(route.params.id)] : rows.value.map(row => row.id))

const selectedRows = computed(() => rows.value.filter(row => selected.value.includes(row.id)))
const allSelected = computed(() => rows.value.length > 0 && selected.value.length === rows.value.length)
const statusLabels: Record<string, string> = { PENDING: '待首次观测', BASELINE: '已建立基线', SOURCE_BASELINE: '来源切换，重建基线', CHANGED: '发现变化', UNCHANGED: '无变化', PARTIAL: '部分观测', FAILED: '更新失败', OUT_OF_ORDER: '旧观测未采纳' }
const display = (value: unknown) => value === undefined ? '未观测' : value === null ? '未知' : Array.isArray(value) ? (value.join('\n') || '明确为空') : value === 'AVAILABLE' ? '可售' : value === 'UNAVAILABLE' ? '不可售' : String(value)
const split = (value: string) => [...new Set(value.split(/[\s,，]+/).map(v => v.trim()).filter(Boolean))]
const fail = (e: unknown) => { error.value = e instanceof Error ? e.message : '请求失败，请重试。' }
function requestKey(signature: string, previous?: { signature: string; id: string }) { return previous?.signature === signature ? previous : { signature, id: createRequestId() } }

const marketError=ref('')
const full = ref(false), prioritize = ref(false), marketLoading = ref(false)
const quota = ref(1000)
const tableWrap = ref<HTMLElement>()
let listPosition = { top: 0, left: 0 }
let listMarket: Record<string, OalurData> = {}
const reviewOrder = ref<string[]>([])
const reviewIndex = computed(()=>reviewOrder.value.indexOf(String(route.params.id)))
function moveInPage(delta:number){
  const id=reviewOrder.value[reviewIndex.value+delta]
  if(id&&reviewIndex.value>=0&&!busy.value&&!loading.value)void router.replace('/product-monitoring/'+encodeURIComponent(id))
}
const displayRows = computed(() => {
  const list = rows.value.map(row => {
    const summary = monitorMarket(row,market.value[row.asin])
    return {...summary, insight:monitorInsight(summary)}
  })
  return prioritize.value && !full.value
    ? list.sort((a,b)=>Number(b.insight.tone==='lead')-Number(a.insight.tone==='lead')) : list
})
const leads = computed(()=>displayRows.value.filter(r=>r.insight.tone==='lead').length)
function switchView(all:boolean) {
  full.value=all
  const viewport=tableWrap.value?.querySelector('.table-viewport')
  if(viewport)viewport.scrollLeft=0
}

let marketRequest=0
useOalurRefresh(()=>{if(!loading.value)loadMarket(isDetail.value?(detail.value?[detail.value.target]:[]):rows.value,loadSerial)})
function loadMarket(items:MonitorTarget[],serial:number){
  const turn=++marketRequest
  const asins=items.filter(r=>r.enabled&&r.marketplace==='US').map(r=>r.asin)
  marketError.value=''
  marketLoading.value=!!asins.length
  if(!asins.length)market.value={}
  if(asins.length)void oalurApi.facts('monitoring',asins).then(data=>{
    if(serial===loadSerial&&marketRequest===turn)market.value=data
  }).catch(()=>{
    if(serial!==loadSerial||marketRequest!==turn)return
    market.value={}
    marketError.value='鸥鹭补充数据暂时无法读取，已保留原采集结果'
  }).finally(()=>{if(marketRequest===turn)marketLoading.value=false})
}
async function load() {
  refreshPending.value = false
  const serial = ++loadSerial
  loading.value = true; error.value = ''; selected.value = []
  try {
    if (isDetail.value) {
      const value = await monitoringApi.detail(String(route.params.id))
      if (serial !== loadSerial) return
      if(detail.value?.target.id!==value.target.id){historyPage.value=0;history.value=[];historyTotal.value=0}
      detail.value = value
      loadMarket([value.target],serial)
      const page = await monitoringApi.history(value.target.id, historyPage.value)
      if (serial !== loadSerial) return
      history.value = page.items; historyTotal.value = page.total
    } else {
      const value = await monitoringApi.list({ ...appliedFilters, page: filters.page, size: filters.size })
      if (serial !== loadSerial) return
      rows.value = value.items; total.value = value.total; active.value = value.activeCount; quota.value=value.limit??1000
      loadMarket(value.items,serial)
    }
  } catch (e) { if (serial === loadSerial) fail(e) }
  finally { if (serial === loadSerial) loading.value = false }
}
const candidateLinks=ref<{id:string;asin:string}[]>([])
async function addCandidates(targets:MonitorTarget[]){
  if(!targets.length||busy.value||!session.canAccess(['selection.write']))return
  candidateLinks.value=[]
  busy.value=true;error.value='';const outcome:string[]=[]
  for(const row of targets){try{const added=await launchApi(false).create({type:'AMAZON',asinOrUrl:row.asin,title:monitorMarket(row,market.value[row.asin]).fields.title||row.asin,owner:row.ownerName||session.user.value?.displayName||'选品负责人',channel:'MONITOR',reason:'',requestId:createRequestId()});candidateLinks.value.push({id:added.id,asin:row.asin})}catch(e){outcome.push(`${row.asin}：${e instanceof Error?e.message:'加入失败'}`)}}
  notice.value=[candidateLinks.value.length?'已关联 '+candidateLinks.value.length+' 个候选':'',...outcome].filter(Boolean).join('；');busy.value=false
}
async function search() { filters.page = 0; appliedFilters = { ...filters }; await load() }
async function reset() { Object.assign(filters, { q: '', searchBy: 'ASIN', status: 'ALL', owner: '', tag: '', followed: false, page: 0 }); await search() }
async function turnPage(delta: number) { filters.page += delta; await load() }
function toggleAll() { selected.value = allSelected.value ? [] : rows.value.map(r => r.id) }
async function show(kind: typeof modalKind.value) {
  error.value = ''; results.value = []; modalKind.value = kind
  if (kind === 'columns') { draftColumns.value = [...columns.value]; columnSearch.value = '' }
  if (kind === 'snapshot') {
    observation.at = beijingDateTimeInput(); observation.reason = ''; observation.quality = 'COMPLETE'
    observation.source = detail.value?.target.source === 'SYNTHETIC' ? 'SYNTHETIC' : 'MANUAL'
    for (const field of fieldNames) {
      const value = detail.value?.target.fields[field]
      modes[field] = value == null ? 'UNKNOWN' : 'VALUE'
      values[field] = Array.isArray(value) ? value.join('\n') : value == null ? '' : String(value)
    }
    values.currency = 'USD'; values.availability ||= 'AVAILABLE'
    if (!detail.value?.target.observedAt) { modes.title = 'VALUE'; modes.currency = 'VALUE' }
  }
  await nextTick(); modal.value?.showModal()
}
function close() { if (!busy.value) modal.value?.close() }
async function create() {
  busy.value = true; notice.value = String(); error.value = ''
  try {
    const input = { asins: split(createAsins.value).map(s => s.toUpperCase()), tags: split(createTags.value), remark: createRemark.value }
    if (!input.asins.length || input.asins.length > 100) throw new Error('每批请输入 1～100 个 ASIN。')
    createRequest = requestKey(JSON.stringify(input), createRequest)
    results.value = await monitoringApi.create({ ...input, requestId: createRequest.id })
    notice.value = `新增 ${results.value.filter(r => r.status === 'CREATED').length} 条，已存在 ${results.value.filter(r => r.status === 'EXISTS').length} 条。`
    await load()
  } catch (e) { fail(e) } finally { busy.value = false }
}
async function batch(action = batchAction.value, targets = selectedRows.value) {
  if (!targets.length) return
  busy.value = true; notice.value = String(); error.value = ''
  try {
    const result = await monitoringApi.batch(targets.map(({ id, version }) => ({ id, version })), action, split(batchTags.value))
    const failed = result.filter(r => r.status !== 'UPDATED')
    notice.value = `已${action==='REMOVE'?'移除':'更新'} ${result.length - failed.length} 条。${failed.map(r => `${r.asin}：${r.message}`).join('；')}`
    await load()
  } catch (e) { fail(e) } finally { busy.value = false }
}
const editAnchor=ref<HTMLElement>()
const editing=ref<MonitorTarget>(), editField=ref<'remark'|'sales30Days'>('remark')
watch([refreshPending, busy, loading, editing, () => selected.value.length], () => {
  if (refreshPending.value && !busy.value && !loading.value && !editing.value && !selected.value.length) void load()
})
function edit(row:MonitorTarget,field:'remark'|'sales30Days',event:Event){editAnchor.value=event.currentTarget as HTMLElement;editing.value=row;editField.value=field}
async function toggleMonitor(row:MonitorTarget){if(row.enabled&&!await confirmAction(`是否停止监控 ${row.asin}？历史数据将保留。`))return;await batch(row.enabled?'PAUSE':'ENABLE',[row])}
async function remove(row:MonitorTarget){if(await confirmAction(`移除 ${row.asin}？将停止监控，历史记录保留，重新添加相同 ASIN 可恢复。`))await batch('REMOVE',[row])}
async function updateSelected(){if(!selectedRows.value.length||busy.value)return;busy.value=true;notice.value='';error.value='';let count=0,skipped=0;const failed:string[]=[];
 try{for(const row of [...selectedRows.value]){if(!row.enabled||collection.pending(row.id)){skipped++;continue}if(await collection.collect(row.id))count++;else failed.push(row.asin)}notice.value=`已提交 ${count} 条更新${skipped?`，跳过 ${skipped} 条暂停或采集中的商品`:''}`;if(failed.length)error.value=`提交失败：${failed.join('、')}`}finally{busy.value=false}}
const changeLabels:Record<string,string>={...fieldLabels,imageUrls:'商品图片',rating:'星级评分',ratingCount:'评分数',smallCategoryRank:'小类目排名',largeCategoryRank:'大类目排名',listedAt:'上架时间',dimensions:'尺寸',weight:'重量'}
function changes(row:MonitorTarget){return row.latestChanges?.length?row.latestChanges.map(c=>`${changeLabels[c.field]??c.field}变化`).join('、'):'暂无变动'}
async function saveColumns() {
  busy.value = true; notice.value = String(); error.value = ''
  try { const p = await monitoringApi.columns(draftColumns.value); columns.value = p.columns; modal.value?.close() } catch (e) { fail(e) } finally { busy.value = false }
}
function moveColumn(index: number, offset: number) {
  const to = index + offset
  if (to < 0 || to >= draftColumns.value.length) return
  const copy = [...draftColumns.value], item = copy.splice(index, 1)[0]
  if (item) copy.splice(to, 0, item)
  draftColumns.value = copy
}
async function saveSnapshot() {
  if (!detail.value) return
  busy.value = true; notice.value = String(); error.value = ''
  try {
    const fields: Record<string, unknown> = {}
    for (const field of fieldNames) {
      if (modes[field] === 'UNOBSERVED') continue
      if (modes[field] === 'UNKNOWN') { fields[field] = null; continue }
      const value = values[field].trim()
      if (!value && field !== 'bullets') throw new Error(`${fieldLabels[field]}为空，请明确选择“未知”。`)
      fields[field] = field === 'bullets' ? value.split('\n').filter(Boolean) : field === 'price' ? Number(value) : value
    }
    const input = { version: detail.value.target.version, observedAt: beijingInputToIso(observation.at), source: observation.source, quality: observation.quality, fields: fields as MonitorFields, reason: observation.reason }
    snapshotRequest = requestKey(JSON.stringify({ id: detail.value.target.id, ...input }), snapshotRequest)
    const result = await monitoringApi.snapshot(detail.value.target.id, { ...input, requestId: snapshotRequest.id } as SnapshotInput)
    notice.value = `观测已保存：${statusLabels[result.decision] ?? result.decision}`
    modal.value?.close(); snapshotRequest = undefined; await load()
  } catch (e) { fail(e) } finally { busy.value = false }
}
async function historyTurn(delta: number) {
  if (!detail.value || loading.value) return
  const serial = loadSerial, requestedPage = historyPage.value + delta
  loading.value = true
  try {
    const page = await monitoringApi.history(detail.value.target.id, requestedPage)
    if (serial !== loadSerial) return
    history.value = page.items
    historyTotal.value = page.total
    historyPage.value = requestedPage
  } catch (e) { if (serial === loadSerial) fail(e) }
  finally { if (serial === loadSerial) loading.value = false }
}
watch(() => route.params.id, async (id,previous) => {
  if(!previous){
    const viewport = tableWrap.value?.querySelector('.table-viewport')
    listPosition = { top: viewport?.scrollTop ?? 0, left: viewport?.scrollLeft ?? 0 }
    reviewOrder.value = displayRows.value.map(item => item.row.id)
    listMarket = market.value
  } else if (!id) {
    // Restore the page's sort inputs before the first paint, then refresh as usual.
    market.value = listMarket
    listMarket = {}
  }
  editAnchor.value=undefined;editing.value=undefined;candidateLinks.value=[];notice.value=''
  detail.value=undefined;history.value=[];historyPage.value=0;historyTotal.value=0
  await load()
  if (!id && (listPosition.top || listPosition.left)) {
    await nextTick()
    const viewport = tableWrap.value?.querySelector('.table-viewport')
    if (viewport) {
      viewport.scrollTop = listPosition.top
      viewport.scrollLeft = listPosition.left
    }
  }
}, {flush:'pre'})
watch(() => JSON.stringify(filters), () => { selected.value = [] })
onMounted(async () => { await load(); try { columns.value = (await monitoringApi.preferences()).columns } catch (e) { fail(e) } })
</script>

<template>
  <section class="monitor-page page-stack monitor-workbench product-radar">
    <SuccessToast :message="notice" /><CandidateLinks
      v-if="candidateLinks.length"
      :links="candidateLinks"
      @close="candidateLinks=[]"
    /><MonitorInlineEditor
      v-if="editing"
      :target="editing"
      :anchor="editAnchor"
      :field="editField"
      @close="editing=undefined"
      @saved="editing=undefined;notice='已保存';load()"
    />
    <p
      v-if="error || collection.error.value || marketError"
      class="data-state data-state--error"
      role="alert"
    >
      {{ error || collection.error.value || marketError }}
    </p>
    <template v-if="!isDetail">
      <form
        class="panel monitor-filters mw-filters"
        @submit.prevent="search"
      >
        <div class="monitor-search">
          <select
            v-model="filters.searchBy"
            v-single-select
            aria-label="搜索字段"
          >
            <option value="ASIN">
              ASIN
            </option><option value="TITLE">
              标题
            </option>
          </select><input
            v-model="filters.q"
            aria-label="搜索内容"
            :placeholder="filters.searchBy === 'ASIN' ? 'ASIN 用空格或逗号分隔' : '搜索商品标题'"
            maxlength="2000"
          ><button
            type="submit"
            :disabled="loading"
          >
            搜索
          </button><button
            type="button"
            :disabled="loading"
            @click="reset"
          >
            重置
          </button>
        </div>
        <label>监控状态<select
          v-model="filters.status"
          v-single-select
        ><option value="ALL">全部状态</option><option value="ACTIVE">监控中</option><option value="PAUSED">已暂停</option></select></label>
        <label>监控人<select
          v-model="filters.owner"
          v-single-select
        ><option value="">全部人员</option><option :value="session.user.value?.id">我负责的</option></select></label>
        <label>标签<input
          v-model="filters.tag"
          maxlength="50"
          placeholder="精确匹配标签"
        ></label>
      </form>
      <article class="panel monitor-list">
        <div class="monitor-toolbar mw-toolbar">
          <div
            class="radar-modes"
            role="group"
            aria-label="列表视图"
          >
            <button
              :aria-pressed="!full"
              @click="switchView(false)"
            >
              机会速览
            </button>
            <button
              :aria-pressed="full"
              @click="switchView(true)"
            >
              全部字段
            </button>
          </div>
          <button
            v-if="!full"
            class="radar-priority"
            :aria-pressed="prioritize"
            :disabled="marketLoading||loading"
            title="只调整本页顺序，再次点击恢复"
            @click="prioritize=!prioritize"
          >
            {{ prioritize?'恢复原序':'本页优先跟进' }} <b v-if="!prioritize">{{ marketLoading?'…':leads+' 款' }}</b>
            <span aria-hidden="true">{{ prioritize?'↓':'↑' }}</span>
          </button>
          <span
            class="monitor-quota"
            title="亚马逊前台观测 · 每日更新"
          >
            美国站 · USD <i /> 启用 <strong>{{ active }}</strong> / {{ quota.toLocaleString() }}
          </span>
          <RouterLink
            v-if="session.canAccess(['system.users.manage'])"
            class="mw-link"
            to="/selection/oalur"
          >
            鸥鹭同步
          </RouterLink>
          <button
            v-if="session.canAccess(['monitoring.collect'])"
            aria-label="更新所选产品"
            :class="{'mw-selected-update':selected.length>0}"
            :disabled="!selected.length||busy||loading"
            @click="updateSelected"
          >
            更新所选<span v-if="selected.length">（{{ selected.length }}）</span>
          </button><button
            v-if="session.canAccess(['selection.write'])"
            :disabled="!selected.length||busy"
            class="secondary-button"
            @click="addCandidates(selectedRows)"
          >
            加入候选
          </button>
          <button
            v-if="session.canAccess(['monitoring.write'])"
            class="primary radar-create"
            :disabled="busy"
            @click="show('create')"
          >
            ＋ 添加监控
          </button>
        </div>
        <div
          v-if="session.canAccess(['monitoring.write'])"
          v-show="selected.length"
          class="monitor-batch"
        >
          <span>已选 {{ selected.length }} 条</span>
          <button
            class="mw-link"
            :disabled="busy"
            @click="selected=[]"
          >
            取消选择
          </button><select
            v-model="batchAction"
            v-single-select
            aria-label="批量操作"
          >
            <option value="PAUSE">
              暂停监控
            </option><option value="ENABLE">
              恢复监控
            </option><option value="ASSIGN_SELF">
              设为我负责
            </option><option value="CLEAR_OWNER">
              清除监控人
            </option><option value="ADD_TAGS">
              追加标签
            </option><option value="REMOVE_TAGS">
              移除标签
            </option>
          </select><input
            v-if="batchAction.includes('TAGS')"
            v-model="batchTags"
            aria-label="批量标签"
            placeholder="标签以逗号分隔"
          ><button
            :disabled="!selected.length || busy || loading"
            @click="batch()"
          >
            应用
          </button>
        </div>
        <p
          v-if="loading&&!rows.length"
          class="data-state"
        >
          正在加载监控清单…
        </p>
        <div
          v-else
          ref="tableWrap"
          :aria-busy="loading"
          :inert="loading"
          class="monitor-table-wrap"
        >
          <HorizontalTableViewport>
            <table :class="['monitor-table',full?'competitor-table':'radar-table']">
              <thead>
                <tr>
                  <th class="fixed-select">
                    <input
                      type="checkbox"
                      aria-label="选择本页全部"
                      :checked="allSelected"
                      :disabled="busy"
                      @change="toggleAll"
                    >
                  </th><th class="fixed-monitor">
                    {{ full?'监控状态':'监控' }}
                  </th><th class="fixed-image">
                    图片
                  </th><th class="fixed-title">
                    标题 / ASIN
                  </th>
                  <template v-if="!full">
                    <th class="radar-judgment">
                      机会初筛
                    </th>
                    <th class="radar-sales">
                      近30天销量
                    </th>
                    <th class="radar-price">
                      售价 / 评分
                    </th>
                  </template>
                  <th class="radar-status">
                    采集状态
                  </th>
                  <template v-if="full">
                    <th>站点</th><th>可售状态</th><th>品牌</th><th>最新变动</th><th>近30天销量</th><th>价格</th><th>小类目排名</th><th>大类目排名</th><th>星级评分</th><th>评分数</th><th>上架时间</th><th>产品尺寸&amp;重量</th><th>备注</th>
                  </template>
                  <th
                    v-else
                    class="radar-availability"
                  >
                    可售状态
                  </th>
                  <th class="radar-actions">
                    操作
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="{row,fields,added,note,data,insight} in displayRows"
                  :key="row.id"
                  :class="{'is-selected':selected.includes(row.id)}"
                >
                  <td class="fixed-select">
                    <input
                      v-model="selected"
                      type="checkbox"
                      :value="row.id"
                      :aria-label="`选择 ${row.asin}`"
                      :disabled="busy"
                    >
                  </td>
                  <td class="fixed-monitor">
                    <button
                      class="mw-switch"
                      role="switch"
                      :aria-checked="row.enabled"
                      :aria-label="`监控 ${row.asin}`"
                      :disabled="busy || !session.canAccess(['monitoring.write'])"
                      @click="toggleMonitor(row)"
                    />
                  </td>
                  <td class="fixed-image">
                    <MonitorImageGallery
                      :images="monitorImages(fields)"
                      :fallback-url="data?.imageUrl"
                      :alt="row.asin + ' 商品图片'"
                    />
                  </td>
                  <td class="fixed-title">
                    <RouterLink
                      :to="`/product-monitoring/${row.id}`"
                      :title="fields.title||row.asin"
                    >
                      {{ fields.title||'等待首次观测' }}
                    </RouterLink><p class="monitor-asin">
                      <a
                        :href="`https://www.amazon.com/dp/${row.asin}`"
                        target="_blank"
                        rel="noopener noreferrer"
                      >{{ row.asin }} ↗</a>
                      <span v-if="!full&&fields.brand">{{ fields.brand }}</span>
                    </p>
                    <small
                      v-if="note"
                      class="oalur-supplement"
                      :title="note"
                    >{{ full?note:'鸥鹭补充 · '+added.size+' 项' }}</small>
                  </td>
                  <template v-if="!full">
                    <td class="radar-signal">
                      <template v-if="marketLoading&&row.enabled">
                        <small>核对数据中…</small>
                      </template>
                      <template v-else>
                        <RouterLink
                          :to="`/product-monitoring/${row.id}`"
                          :data-tone="insight.tone"
                          :title="insight.next"
                        >
                          {{ insight.label }}
                        </RouterLink>
                        <small>{{ insight.reason }}</small>
                      </template>
                    </td>
                    <td class="radar-number">
                      <strong>{{ insight.sales?.toLocaleString()??'—' }}</strong>
                      <button
                        v-if="session.canAccess(['monitoring.write'])"
                        class="mw-link mw-remark-edit"
                        :aria-label="`编辑 ${row.asin} 近30天销量`"
                        :disabled="busy"
                        @click="edit(row,'sales30Days',$event)"
                      >
                        <MonitoringPencil />
                      </button>
                      <small :title="!insight.manual?insight.salesDate:undefined">{{ insight.salesSource }}{{ !insight.manual&&insight.salesDate?' · '+insight.salesDate.slice(5):'' }}</small>
                    </td>
                    <td class="radar-number">
                      <strong>{{ insight.price }}</strong>
                      <small :title="[fields.rating,fields.ratingCount].filter(Boolean).join(' · ')"><span class="radar-star">★</span> {{ insight.ratingText }} · {{ insight.countText }}</small>
                    </td>
                  </template>
                  <td
                    class="product-collection-status"
                    :aria-label="`${row.asin} 采集状态`"
                    aria-live="polite"
                  >
                    <span
                      class="mw-status"
                      :class="{good:row.enabled&&collection.state(row.id)?.status==='SUCCEEDED',warn:['FAILED','PARTIAL','RETRY','UNKNOWN'].includes(collection.state(row.id)?.status??'')}"
                      :title="collection.state(row.id)?.reason??row.lastReason??''"
                      :aria-busy="collection.pending(row.id)"
                    >
                      <span
                        v-if="collection.pending(row.id)"
                        class="mw-spinner"
                        aria-hidden="true"
                      />{{ row.enabled?(collection.state(row.id)?collection.label(row.id):statusLabels[row.lastStatus]):'已暂停' }}
                    </span>
                    <small
                      v-if="['FAILED','PARTIAL','UNKNOWN'].includes(collection.state(row.id)?.status??row.lastStatus)"
                      class="collection-status-reason"
                      :title="collection.state(row.id)?.reason||row.lastReason||undefined"
                    >{{ collection.state(row.id)?.reason||row.lastReason }}</small>
                  </td>
                  <td
                    v-if="!full"
                    class="radar-stock"
                  >
                    {{ display(fields.availability) }}
                    <small
                      v-if="fields.smallCategoryRank"
                      :title="fields.smallCategoryRank"
                    >小类 {{ insight.rank }}</small>
                  </td>
                  <template v-else>
                    <td>美国</td><td>{{ display(fields.availability) }}</td>
                    <td>{{ display(fields.brand) }}</td><td>{{ changes(row) }}</td>
                    <td>
                      {{ row.sales30Days??'未填写' }}<button
                        v-if="session.canAccess(['monitoring.write'])"
                        class="mw-link mw-remark-edit"
                        :aria-label="`编辑 ${row.asin} 近30天销量`"
                        :disabled="busy"
                        @click="edit(row,'sales30Days',$event)"
                      >
                        <MonitoringPencil />
                      </button>
                      <small
                        v-if="data"
                        style="display:block;color:#255fca;white-space:nowrap"
                        :title="data?.observedAt"
                      >
                        鸥鹭{{ data.channel==='API'?'近 30 天销量':'父体预估' }} {{ data?.sales30??'—' }} · 子体购买 {{ data?.purchases??'—' }}
                      </small>
                    </td>
                    <td
                      v-for="key in marketColumns"
                      :key="key"
                    >
                      {{ key==='price' ? fields.price==null?'未观测':`US$ ${fields.price.toFixed(2)}` : display(fields[key]) }}
                      <small
                        v-if="added.has(key)"
                        class="oalur-supplement"
                        :title="note"
                      >鸥鹭补充</small>
                    </td>
                    <td><div>尺寸：{{ display(fields.dimensions) }}</div><div>重量：{{ display(fields.weight) }}</div></td>
                    <td>
                      <span class="competitor-remark">{{ row.remark||'—' }}</span><button
                        v-if="session.canAccess(['monitoring.write'])"
                        class="mw-link mw-remark-edit"
                        :aria-label="`编辑 ${row.asin} 备注`"
                        :disabled="busy"
                        @click="edit(row,'remark',$event)"
                      >
                        <MonitoringPencil />
                      </button>
                    </td>
                  </template>
                  <td class="radar-action-cell">
                    <RouterLink :to="`/product-monitoring/${row.id}`">
                      详情
                    </RouterLink><button
                      v-if="session.canAccess(['monitoring.remove'])"
                      class="monitor-text-button"
                      :disabled="busy"
                      @click="remove(row)"
                    >
                      移除
                    </button>
                  </td>
                </tr><tr v-if="!rows.length">
                  <td
                    :colspan="full?19:10"
                    class="monitor-empty"
                  >
                    <h3>暂无监控商品</h3><p>添加美国站子 ASIN 后自动采集，首次成功后建立基线。</p><button
                      v-if="session.canAccess(['monitoring.write'])"
                      @click="show('create')"
                    >
                      添加监控
                    </button>
                  </td>
                </tr>
              </tbody>
            </table>
          </HorizontalTableViewport>
        </div>
        <ListPagination
          v-model:page-size="filters.size"
          :page="filters.page + 1"
          :total="total"
          :disabled="loading || busy"
          @update:page="turnPage($event - 1 - filters.page)"
        />
      </article>
    </template>
    <ProductMonitorDetail
      v-else-if="detail"
      :key="detail.target.id"
      :target="detail.target"
      :market="market[detail.target.asin]"
      :market-loading="marketLoading"
      :review-index="reviewIndex"
      :review-count="reviewOrder.length"
      :history="history"
      :history-page="historyPage"
      :history-total="historyTotal"
      :loading="loading"
      :busy="busy"
      :pending="collection.pending(detail.target.id)"
      :collection-enabled="collection.enabled.value"
      :collection-label="collection.state(detail.target.id)?.status?collection.label(detail.target.id):(statusLabels[detail.target.lastStatus]??detail.target.lastStatus)"
      :collection-reason="collection.state(detail.target.id)?.reason??null"
      @move="moveInPage"
      @back="router.push('/product-monitoring')"
      @candidate="addCandidates([detail.target])"
      @toggle="toggleMonitor(detail.target)"
      @collect="collection.collect(detail.target.id)"
      @manual="show('snapshot')"
      @page="historyTurn($event-1-historyPage)"
      @edit="(field,event)=>edit(detail!.target,field,event)"
    />
    <p
      v-else-if="loading"
      class="data-state"
    >
      正在加载详情…
    </p>
    <dialog
      ref="modal"
      class="monitor-dialog"
      @cancel="busy && $event.preventDefault()"
    >
      <div class="monitor-dialog-heading">
        <h2>{{ modalKind === 'create' ? '添加产品监控' : modalKind === 'columns' ? '自定义列' : '录入商品观测' }}</h2><button
          aria-label="关闭弹窗"
          :disabled="busy"
          @click="close"
        >
          ×
        </button>
      </div>
      <p
        v-if="error"
        class="data-state data-state--error"
        role="alert"
      >
        {{ error }}
      </p>
      <form
        v-if="modalKind === 'create'"
        class="monitor-form"
        @submit.prevent="create"
      >
        <p>美国站 · 每批最多 100 条。新增后自动排队读取亚马逊前台，请在列表查看采集状态。</p><label>ASIN<textarea
          v-model="createAsins"
          required
          rows="5"
          maxlength="2000"
          placeholder="每行一个 ASIN，或用空格、逗号分隔"
        /></label><label>标签<input
          v-model="createTags"
          placeholder="逗号分隔，最多 20 个"
        ></label><label>备注<textarea
          v-model="createRemark"
          maxlength="1000"
          rows="2"
        /></label><ul
          v-if="results.length"
          class="monitor-results"
        >
          <li
            v-for="(result, index) in results"
            :key="index"
          >
            {{ result.asin }} — {{ result.message }}
          </li>
        </ul><footer class="ui-dialog-actions">
          <button
            type="button"
            :disabled="busy"
            @click="close"
          >
            关闭
          </button><button
            v-if="session.canAccess(['monitoring.write'])"
            class="primary"
            :disabled="busy"
          >
            {{ busy ? '保存中…' : '校验并添加' }}
          </button>
        </footer>
      </form>
      <form
        v-else-if="modalKind === 'columns'"
        class="monitor-form"
        @submit.prevent="saveColumns"
      >
        <p>仅影响你的列表。商品标识、监控状态和操作列始终保留。</p><input
          v-model="columnSearch"
          aria-label="搜索列"
          placeholder="搜索字段"
        ><div class="monitor-column-options">
          <label
            v-for="(label, key) in columnLabels"
            v-show="label.includes(columnSearch)"
            :key="key"
            class="monitor-check"
          ><input
            v-model="draftColumns"
            type="checkbox"
            :value="key"
          >{{ label }}</label>
        </div><ol>
          <li
            v-for="(col, index) in draftColumns"
            :key="col"
          >
            {{ columnLabels[col] }} <button
              type="button"
              :disabled="index === 0"
              :aria-label="`上移${columnLabels[col]}`"
              @click="moveColumn(index, -1)"
            >
              ↑
            </button><button
              type="button"
              :disabled="index === draftColumns.length - 1"
              :aria-label="`下移${columnLabels[col]}`"
              @click="moveColumn(index, 1)"
            >
              ↓
            </button>
          </li>
        </ol><footer class="ui-dialog-actions">
          <button
            type="button"
            :disabled="busy"
            @click="draftColumns = Object.keys(columnLabels)"
          >
            恢复默认
          </button><button
            type="button"
            :disabled="busy"
            @click="close"
          >
            取消
          </button><button
            v-if="session.canAccess(['monitoring.write'])"
            class="primary"
            :disabled="busy"
          >
            保存并应用
          </button>
        </footer>
      </form>
      <form
        v-else
        class="monitor-form"
        @submit.prevent="saveSnapshot"
      >
        <div class="monitor-field-grid">
          <label>来源<select
            v-model="observation.source"
            v-single-select
          ><option value="MANUAL">人工观测</option><option value="SYNTHETIC">合成演示</option></select></label><label>观测时间（北京时间）<DatePicker
            v-model="observation.at"
            type="datetime-local"
            step="1"
            required
          /></label><label>完整性<select
            v-model="observation.quality"
            v-single-select
          ><option value="COMPLETE">完整观测</option><option value="PARTIAL">部分观测</option><option value="FAILED">失败记录</option></select></label>
        </div><p>完整观测需逐项确认；“未知”是明确观测结果，“未观测”不会覆盖旧值。部分和失败记录不会更新基线。</p><div
          v-for="field in fieldNames"
          :key="field"
          class="monitor-input-row"
        >
          <label :for="`field-${field}`">{{ fieldLabels[field] }}</label><select
            v-model="modes[field]"
            v-single-select
            :aria-label="`${fieldLabels[field]}观测状态`"
          >
            <option value="VALUE">
              有值
            </option><option value="UNKNOWN">
              明确未知
            </option><option value="UNOBSERVED">
              未观测
            </option>
          </select><template v-if="modes[field] === 'VALUE'">
            <textarea
              v-if="field === 'bullets'"
              :id="`field-${field}`"
              v-model="values[field]"
              placeholder="每行一条，最多五条"
            /><select
              v-else-if="field === 'availability'"
              :id="`field-${field}`"
              v-model="values[field]"
              v-single-select
            >
              <option value="AVAILABLE">
                可售
              </option><option value="UNAVAILABLE">
                不可售
              </option>
            </select><input
              v-else
              :id="`field-${field}`"
              v-model="values[field]"
              :type="field === 'price' ? 'number' : field === 'imageUrl' ? 'url' : 'text'"
              :readonly="field === 'currency'"
              :min="field === 'price' ? 0 : undefined"
              :step="field === 'price' ? '0.01' : undefined"
              :maxlength="2000"
              required
            >
          </template><span
            v-else
            class="muted"
          >{{ modes[field] === 'UNKNOWN' ? '保存为未知值' : '本次没有观测此项' }}</span>
        </div><label>原因 / 说明<textarea
          v-model="observation.reason"
          maxlength="500"
          :required="observation.quality !== 'COMPLETE'"
          rows="2"
        /></label><footer class="ui-dialog-actions">
          <button
            type="button"
            :disabled="busy"
            @click="close"
          >
            取消
          </button><button
            v-if="session.canAccess(['monitoring.write'])"
            class="primary"
            :disabled="busy"
          >
            {{ busy ? '保存中…' : '保存观测' }}
          </button>
        </footer>
      </form>
    </dialog>
  </section>
</template>

<style scoped>
.monitor-page{color:#24334b}.monitor-intro{display:flex;align-items:center;justify-content:space-between;gap:24px;padding:8px 0}.monitor-intro h2{margin:6px 0;font-size:25px}.monitor-intro p{color:#728097;margin:0}.monitor-eyebrow{font-size:11px;font-weight:700;letter-spacing:2px;color:#4166ad}.monitor-source-note{font-size:12px;background:#fff8e7;color:#8a6723;padding:9px 14px;border-radius:6px}.monitor-filters{display:flex;flex-wrap:wrap;gap:16px;padding:20px}.monitor-filters label,.monitor-form label{display:flex;flex-direction:column;gap:7px;font-size:13px}.monitor-check{flex-direction:row!important;align-items:center}.monitor-check input{width:auto}.monitor-search{display:flex;gap:10px;width:100%}.monitor-search input{flex:1}.monitor-search select{width:100px}.monitor-list{padding:0;overflow:hidden}.monitor-toolbar,.monitor-batch,.monitor-pagination{display:flex;align-items:center;gap:12px;padding:16px 20px;flex-wrap:wrap}.monitor-batch{padding-top:0;font-size:13px;color:#6e7d93}.monitor-spacer{flex:1}.monitor-quota{font-size:13px;color:#768398}.monitor-quota strong{color:#253d66}.monitor-page button.primary{background:#3069df;border-color:#3069df;color:white}.monitor-page button:disabled{opacity:.45;cursor:not-allowed}.monitor-table-wrap{overflow:auto}.monitor-table{width:100%;border-collapse:collapse;font-size:13px}.monitor-table th{background:#f5f7fb;text-align:left;color:#697992;font-weight:500;white-space:nowrap;padding:14px 16px}.monitor-table td{padding:16px;border-top:1px solid #edf0f5;min-width:110px}.monitor-table td:first-child{min-width:30px}.monitor-table td:last-child{position:sticky;right:0;background:white;box-shadow:-2px 0 4px #23395808;min-width:120px}.monitor-product{display:flex;align-items:center;gap:14px;min-width:300px;max-width:430px}.monitor-product img,.monitor-image-empty{width:56px;height:64px;object-fit:contain;flex-shrink:0;border:1px solid #edf0f5;border-radius:6px}.monitor-image-empty{font-size:10px;display:grid;place-items:center;color:#9ba5b5;background:#f6f8fb}.monitor-product a{display:block;max-width:300px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;font-weight:500;color:#2e4e7f}.monitor-asin{color:#6481ab;font-size:12px;margin:6px 0 0;letter-spacing:.5px}.monitor-pill{background:#edf8f4;color:#268262;border-radius:4px;padding:5px 7px;font-size:12px;white-space:nowrap}.monitor-pill.paused{background:#f0f2f5;color:#778197}.monitor-star{border:0;background:none;font-size:21px;color:#ca982d;padding:4px}.monitor-stale{display:block;color:#b47a1f;font-size:12px;margin-top:5px}.monitor-tag{display:inline-block;border:1px solid #e0e7f3;padding:2px 7px;border-radius:4px;color:#6681a6;margin:2px}.monitor-text-button{border:0;background:none;color:#456db8;margin-left:10px}.monitor-empty{text-align:center;padding:56px!important;color:#7b889c}.monitor-empty h3{color:#415573;font-weight:500}.monitor-pagination{border-top:1px solid #edf0f5;font-size:13px;color:#6e7d93}.monitor-detail{padding:24px}.monitor-detail .monitor-product{max-width:none}.monitor-detail .monitor-product img{width:90px;height:100px}.monitor-field-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px;margin:20px 0}.monitor-field-grid dt{color:#7b879a;font-size:12px;margin-bottom:6px}.monitor-field-grid dd{margin:0;white-space:pre-wrap;overflow-wrap:anywhere;font-size:14px}.monitor-history{border-top:1px solid #e8edf5;padding:16px 0}.monitor-history summary{display:flex;gap:20px;cursor:pointer;align-items:center;font-size:13px}.monitor-history summary strong{color:#345fa5}.monitor-history summary span{color:#78869b}.monitor-change{display:grid;grid-template-columns:100px 1fr 1fr;gap:16px;margin:12px 0;background:#f5f8fc;padding:12px}.monitor-change span{font-size:12px;color:#7e8da1}.monitor-change pre{white-space:pre-wrap;overflow-wrap:anywhere;font-family:inherit}.monitor-dialog{border:0;border-radius:12px;padding:0;width:min(780px,90vw);max-height:88vh;box-shadow:0 24px 80px #172e4b30;color:#273d5e}.monitor-dialog::backdrop{background:#14284466}.monitor-dialog-heading{display:flex;align-items:center;justify-content:space-between;padding:18px 24px;border-bottom:1px solid #e7edf6}.monitor-dialog-heading h2{font-size:18px;margin:0}.monitor-dialog-heading button{border:0;background:none;font-size:24px}.monitor-form{display:flex;flex-direction:column;gap:16px;padding:24px}.monitor-form p{font-size:13px;color:#79879c;line-height:1.6;margin:0}.monitor-form textarea{resize:vertical;width:100%;box-sizing:border-box}.monitor-form footer{display:flex;justify-content:flex-end;gap:10px;border-top:1px solid #edf0f5;padding-top:18px;margin-top:6px}.monitor-input-row{display:grid;grid-template-columns:90px 130px 1fr;gap:12px;align-items:center}.monitor-input-row input,.monitor-input-row select{min-width:0;width:100%}.monitor-column-options{display:flex;gap:16px;flex-wrap:wrap}.monitor-form ol li{padding:5px}.monitor-results{max-height:170px;overflow:auto;padding:12px 25px;background:#f6f8fc;font-size:13px}.muted{color:#8792a5;font-size:12px}@media(max-width:900px){.monitor-intro{align-items:flex-start;flex-direction:column}.monitor-input-row{grid-template-columns:80px 110px 1fr}.monitor-field-grid{grid-template-columns:1fr}}
.monitor-page .panel { min-height: 0; }
.monitor-filters { align-items: end; align-content: start; }
.monitor-page button { min-height: 34px; padding: 6px 12px; border: 1px solid #d9e1ed; border-radius: 5px; background: #fff; color: #425572; cursor: pointer; font-size: 13px; }
.monitor-page input:not([type=checkbox]), .monitor-page select, .monitor-page textarea { min-height: 36px; padding: 7px 10px; border: 1px solid #d9e1ed; border-radius: 5px; color: #30435e; background-color: #fff; font-size: 13px; }
.monitor-page select { min-width: 120px; }
.monitor-page input[type=checkbox] { width: 15px; height: 15px; accent-color: #3069df; }
.monitor-search { align-items: center; }
.monitor-search input { min-width: 140px; }
.monitor-page .monitor-star { min-height: 28px; padding: 3px 6px; border: 0; background: none; color: #ca982d; font-size: 21px; }
.monitor-page .monitor-text-button { border: 0; color: #456db8; background: none; }
.monitor-page .monitor-dialog-heading button { border: 0; font-size: 24px; }
.monitor-page .monitor-input-row select { min-width: 0; }

.monitor-workbench .monitor-filters{padding:8px 12px;gap:8px 16px}.monitor-workbench .monitor-filters label{flex-direction:row;align-items:center;gap:8px}.monitor-workbench .monitor-search{width:auto;flex:1 1 400px;min-width:0}.monitor-workbench .monitor-search input{min-width:110px}.monitor-workbench .monitor-toolbar,.monitor-workbench .monitor-batch{padding:8px 12px;gap:8px}.monitor-workbench .monitor-batch{border-bottom:1px solid #e7ebf0;background:#fafbfd}.monitor-workbench .monitor-table th{padding:8px 12px;height:36px}.monitor-workbench .monitor-table td{padding:10px 12px}.monitor-workbench .monitor-product a{white-space:normal;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;line-height:1.5}.monitor-workbench .monitor-detail{padding:16px}.monitor-workbench .monitor-field-grid{gap:12px}.monitor-workbench .monitor-detail h2{font-size:18px}.monitor-workbench .monitor-table td:last-child{min-width:150px}.monitor-workbench .monitor-dialog{border-radius:8px}.monitor-workbench .monitor-dialog-heading{padding:14px 20px}.monitor-workbench .monitor-form{padding:20px}
@media(max-width:800px){.monitor-workbench .monitor-filters label{flex-direction:column;align-items:flex-start}.monitor-workbench .monitor-search{min-width:100%;flex-wrap:wrap}.monitor-workbench .monitor-filters input{width:140px}}
.monitor-workbench .monitor-detail{min-height:0}.monitor-workbench .monitor-detail .monitor-product p{font-size:13px;color:#728097;margin:8px 0}.monitor-workbench .monitor-detail .monitor-product h2{line-height:1.5}.monitor-workbench .monitor-field-grid{grid-template-columns:repeat(4,minmax(0,1fr));border-top:1px solid #e7ebf0;padding-top:16px}.monitor-workbench .monitor-field-wide{grid-column:1 / -1}.monitor-workbench .monitor-field-grid dd{line-height:1.6}.monitor-workbench .monitor-product a{text-decoration:none}@media(max-width:800px){.monitor-workbench .monitor-field-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.monitor-workbench .monitor-product{min-width:0}.monitor-workbench .monitor-detail .monitor-product{align-items:flex-start}.monitor-workbench .monitor-detail .monitor-product img{width:56px;height:64px}}
.monitor-workbench .monitor-filters label.monitor-check{flex:0 0 auto;flex-direction:row;align-items:center;gap:8px}.monitor-workbench .monitor-filters label.monitor-check input{width:16px;height:16px;min-height:16px}

.oalur-supplement{display:block;font-size:11px;line-height:16px;color:#186c62;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%}
</style>
