<script setup lang="ts">
import { computed, getCurrentInstance, onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { samplesApi, type SampleLocation } from '@/api/samples'
import DevelopmentImage from './DevelopmentImage.vue'
import { session } from '@/state/session'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import '@/styles/assetVault.css'
import { getSampleHandovers, getPendingHandovers, registerHandover, type Handover } from '@/api/developmentHandover'
import AccessDialog from '@/components/AccessDialog.vue'
import ListPagination from '@/components/ListPagination.vue'
import SampleImage from '@/components/SampleImage.vue'
import { beijingDateTime } from '@/utils/dateTime'

const props = defineProps<{ writable: boolean; disabled: boolean }>()
const emit = defineEmits<{ registered: [location: string]; edit: [row:SampleLocation] }>()
const instance = getCurrentInstance()
const canEdit = !!instance?.vnode.props?.onEdit
const open = ref(false)
const archive = ref(false)
const focused = ref<Handover>()
const selectedFile = ref('')
const evidence = computed(() => {
  const row=focused.value
  if (!row || !session.canAccess(['development.read'])) return []
  const photos=row.photoIds||[]
  const cover=photos.includes(row.mainFileId)?row.mainFileId:photos[0]
  return [...new Set([...photos.filter(id=>id!==cover), ...(row.dimensionFileIds||[])])]
})
watch(focused, () => { selectedFile.value='' })
const history = ref<Handover[]>([])
const count = ref(0)
const archivePage = ref(1)
const archiveSize = ref(20)
const archivedQuery = ref('')
const archiveFailure = ref('')
const reading = ref(false)
let latest = 0
async function loadHistory(reset=false, code='', handoverId='') {
  const n=++latest
  if(reset)archivePage.value=1
  reading.value=true;archiveFailure.value=''
  try{
    const result=await getSampleHandovers(archivedQuery.value,archivePage.value,archiveSize.value)
    if(n!==latest)return
    history.value=result.items
    count.value=result.total
    if(code&&archive.value){
      const exact=result.items.filter(item=>item.skuCode===code&&(!handoverId||item.id===handoverId))
      if(exact.length===1)focused.value=exact[0]
    }
  }catch(e){if(n===latest)archiveFailure.value=e instanceof Error?e.message:'定样清单读取失败'}
  finally{if(n===latest)reading.value=false}
}
function showArchive(code='', handoverId=''){
  if (busy.value || dirty.value) return
  focused.value=undefined
  rowError.value=undefined
  notice.value=''
  if(failure.value)void refresh()
  archivedQuery.value=code
  archive.value=true
  void loadHistory(true,code,handoverId)
}
const busy = ref('')
const loading = ref(false)
const rows = ref<Handover[]>([])
const locations = ref<Record<string, string>>({})
const page = ref(1)
const size = ref(10)
const query = ref('')
const failure = ref('')
const notice = ref('')
const rowError = ref<{ id: string; message: string }>()
const dirty = computed(() => Object.values(locations.value).some(value => value.trim()))
const matches = computed(() => {
  const keyword = query.value.trim().toLowerCase()
  return keyword ? rows.value.filter(row =>
    [row.productName, row.styleName, row.skuCode, row.skuName].some(value => value.toLowerCase().includes(keyword))) : rows.value
})
const visible = computed(() => matches.value.slice((page.value - 1) * size.value, page.value * size.value))
let sequence = 0
let mounted = false
function fitPage() {
  page.value = Math.max(1, Math.min(page.value, Math.ceil(matches.value.length / size.value)))
}
async function refresh() {
  if (busy.value || loading.value) return
  const request = ++sequence
  loading.value = true
  failure.value = ''
  try {
    const result = await getPendingHandovers()
    if (request !== sequence) return
    rows.value = result
    fitPage()
  } catch (error) {
    if (request === sequence) failure.value = error instanceof Error ? error.message : '待入库清单加载失败'
  } finally {
    if (request === sequence) loading.value = false
  }
}
function show() {
  open.value = true
  query.value = notice.value = ''
  page.value = 1
  rowError.value = undefined
  void refresh()
}
function close() {
  if (busy.value) return
  open.value = false
  locations.value = {}
}
async function editLocation(row:Handover) {
  if (!canEdit || !row.sampleLocationId || row.sampleRemoved || props.disabled || !props.writable || busy.value) return
  busy.value = row.id
  rowError.value = undefined
  try {
    const current = await samplesApi.detail(row.sampleLocationId)
    if (current.deletedAt || current.id!==row.sampleLocationId || current.variantId!==row.skuId) throw new Error('样品登记已变化，请重新打开定样清单核对。')
    if (props.disabled || !props.writable) return
    focused.value=undefined
    archive.value=false
    emit('edit',current)
  } catch(error) {
    rowError.value = {id:row.id,message:error instanceof Error?error.message:'样品详情加载失败，请重试'}
  } finally { busy.value = '' }
}
async function register(row: Handover) {
  const location = locations.value[row.id]?.trim()
  if (!location || row.sampleRemoved || row.sampleLocationId || busy.value || loading.value || props.disabled || !props.writable) return
  busy.value = row.id
  rowError.value = undefined
  notice.value = ''
  try {
    const saved = await registerHandover(row.id, location)
    rows.value = rows.value.filter(item => item.id !== row.id)
    delete locations.value[row.id]
    fitPage()
    notice.value = `${row.skuCode} 已登记到 ${saved.locationCode}`
    emit('registered', saved.locationCode)
    if (archive.value) {focused.value=undefined;void loadHistory()}
    else if (!rows.value.length) closeAfterSave()
  } catch (error) {
    rowError.value = { id: row.id, message: error instanceof Error ? error.message : '登记失败，请重试' }
  } finally {
    busy.value = ''
  }
}
function closeAfterSave() {
  open.value = false
  locations.value = {}
}
function beforeUnload(event: BeforeUnloadEvent) {
  if (dirty.value || busy.value) {
    event.preventDefault()
    event.returnValue = ''
  }
}
function openLinkedSample() {
  const params=new URLSearchParams(window.location.search)
  const code=params.get('pendingSku')||params.get('sampleSku')
  if(code)showArchive(code,params.get('handoverId')||'')
}
watch(()=>instance?.appContext.config.globalProperties.$route?.fullPath,()=>{
  if(mounted&&instance?.appContext.config.globalProperties.$route?.path==='/samples')openLinkedSample()
})
defineExpose({ refresh })
onMounted(() => {
  mounted = true
  openLinkedSample()
  window.addEventListener('beforeunload', beforeUnload)
  void refresh()
})
onActivated(() => { if (mounted && !open.value) void refresh() })
onBeforeUnmount(() => {
  mounted = false
  latest++
  sequence++
  window.removeEventListener('beforeunload', beforeUnload)
})
</script>

<template>
  <button
    type="button"
    class="pending-trigger"
    :class="{ 'has-pending': rows.length }"
    :disabled="disabled"
    @click="showArchive()"
  >
    定样样品<span v-if="failure"> · 重试</span><span v-else-if="rows.length"> · {{ rows.length }} 待入库</span>
  </button>
  <AccessDialog
    v-if="archive&&!focused"
    wide
    dialog-class="business-dialog sample-ledger"
    title="样品管理 · 定样样品"
    :busy="!!busy"
    @close="archive=false"
  >
    <div class="jg-vault col">
      <div class="between">
        <form
          class="row lookup"
          @submit.prevent="loadHistory(true)"
        >
          <input
            v-model.trim="archivedQuery"
            maxlength="200"
            aria-label="搜索定样样品"
            placeholder="搜索父体、款式或 SKU"
          >
          <button class="btnx">
            搜索
          </button>
          <button
            v-if="archivedQuery"
            type="button"
            class="link"
            @click="archivedQuery='';loadHistory(true)"
          >
            全部
          </button>
        </form>
        <div class="row">
          <button
            v-if="writable&&rows.length"
            type="button"
            class="link bulk-receive"
            @click="archive=false;show()"
          >
            批量登记库位
          </button>
          <small>{{ count }} 款{{ archivedQuery?'匹配':'' }}</small>
          <span :class="['pill',rows.length?'warn':'ok']">{{ rows.length }} 款待入库</span>
        </div>
      </div>
      <p
        v-if="notice"
        class="note ok"
        role="status"
      >
        {{ notice }}
      </p>
      <p
        v-if="archiveFailure"
        role="alert"
        class="receipt-error"
      >
        {{ archiveFailure }} <button
          class="link"
          @click="loadHistory()"
        >
          重试
        </button>
      </p>
      <p v-else-if="reading">
        正在读取定样记录…
      </p>
      <p
        v-else-if="!history.length"
        class="note"
      >
        暂无匹配的定样样品
      </p>
      <div v-else>
        <article
          v-for="item in history"
          :key="item.id"
          class="between sample-row"
        >
          <button
            class="sample-open"
            type="button"
            :aria-label="'查看 '+item.skuCode+' 定样详情'"
            @click="focused=item;rowError=undefined"
          >
            <span class="sample-thumb"><AuthenticatedCatalogImage
              :image-id="item.sampleImageId"
              :alt="item.styleName"
            /></span>
            <span class="fill">
              <b>{{ item.productName }} · {{ item.styleName }}</b><small>{{ item.skuCode }} · 图纸 V{{ item.designVersion }} · 第 {{ item.sampleRound }} 轮定样</small>
            </span>
          </button>
          <span
            class="pill"
            :class="item.locationCode&&!item.sampleRemoved?'ok':'warn'"
          >{{ item.sampleRemoved?'已移除':item.locationCode||'待入库' }}</span>
          <RouterLink
            v-if="session.canAccess(['development.read'])"
            class="link"
            :to="{path:'/product-development/'+item.projectId,query:{styleId:item.styleId,tab:'handover'}}"
          >
            交接记录
          </RouterLink>
          <button
            class="btnx"
            @click="focused=item;rowError=undefined"
          >
            {{ item.sampleRemoved||item.sampleLocationId||!writable?'查看样品':'补充库位' }}
          </button>
        </article>
      </div>
    </div>
    <template #pagination>
      <ListPagination
        :page="archivePage"
        :page-size="archiveSize"
        :total="count"
        :disabled="reading||!!busy"
        @update:page="archivePage=$event;loadHistory()"
        @update:page-size="archiveSize=$event;loadHistory(true)"
      />
    </template>
  </AccessDialog>
  <AccessDialog
    v-if="focused"
    title="定样样品"
    wide
    dialog-class="business-dialog sample-ledger"
    :busy="!!busy"
    :dirty="!!locations[focused.id]"
    @close="delete locations[focused.id];focused=undefined"
  >
    <div class="jg-vault sample-box">
      <div>
        <div class="evidence">
          <DevelopmentImage
            v-if="selectedFile&&evidence.includes(selectedFile)"
            :project="focused.projectId"
            :file="selectedFile"
            original
          />
          <AuthenticatedCatalogImage
            v-else
            variant="original"
            :image-id="focused.sampleImageId"
            :alt="focused.styleName"
          />
        </div>
        <div
          v-if="evidence.length"
          class="evidence-tabs"
        >
          <button
            type="button"
            :aria-pressed="!selectedFile"
            @click="selectedFile=''"
          >
            验收实拍
          </button>
          <button
            v-for="(file,i) in evidence"
            :key="file"
            type="button"
            :aria-pressed="selectedFile===file"
            @click="selectedFile=file"
          >
            {{ focused.dimensionFileIds?.includes(file)?'尺寸图':'实拍' }} {{ i+1 }}
          </button>
        </div>
        <small>验收实拍 · 图纸 V{{ focused.designVersion }} · 第 {{ focused.sampleRound }} 轮</small>
      </div>
      <div class="col">
        <h2>{{ focused.productName }}</h2><h3>{{ focused.styleName }}</h3><small>{{ focused.skuCode }}</small>
        <div
          v-if="focused.sampleLocationId||focused.sampleRemoved"
          class="note"
          :class="focused.sampleRemoved?'warn':'ok'"
        >
          {{ focused.sampleRemoved?'样品已移除':'已入库 · '+focused.locationCode }}
        </div>
        <label
          v-else-if="writable"
          class="field"
        >样品库位<input
          v-model="locations[focused.id]"
          maxlength="100"
          placeholder="填写放置位置"
          :disabled="!!busy"
        ></label>
        <div
          v-else
          class="note warn"
        >
          待入库
        </div>
        <div class="row">
          <RouterLink
            v-if="session.canAccess(['development.read'])&&!busy&&!dirty"
            class="link"
            :to="{path:'/product-development/'+focused.projectId,query:{styleId:focused.styleId,tab:'handover'}}"
          >
            交接记录 ↗
          </RouterLink>
          <RouterLink
            v-if="session.canAccess(['products.read'])&&!busy&&!dirty"
            class="link"
            :to="{name:'products',query:{library:focused.skuCode}}"
          >
            查看产品资料 ↗
          </RouterLink>
          <button
            v-if="focused.sampleLocationId&&!focused.sampleRemoved&&writable&&canEdit"
            class="pri"
            :disabled="!!busy||disabled"
            @click="editLocation(focused)"
          >
            更新库位
          </button>
          <button
            v-if="!focused.sampleLocationId&&!focused.sampleRemoved&&writable"
            class="pri"
            :disabled="!!busy||loading||disabled||!locations[focused.id]?.trim()"
            @click="register(focused)"
          >
            确认入库
          </button>
        </div>
        <small v-if="dirty">已填写库位。请先确认入库，或关闭并放弃修改后再跳转。</small>
        <p
          v-if="rowError?.id===focused.id"
          class="receipt-error"
          role="alert"
        >
          {{ rowError.message }}
        </p>
      </div>
    </div>
  </AccessDialog>
  <AccessDialog
    v-if="open"
    title="定样待入库"
    dialog-class="business-dialog pending-receipts"
    wide
    :busy="!!busy"
    :dirty="dirty"
    @close="close"
  >
    <div class="receipt-filters">
      <input
        v-model="query"
        type="search"
        aria-label="搜索待入库样品"
        placeholder="搜索父体、款式或 SKU"
        maxlength="200"
        :disabled="!!busy"
        @input="page = 1"
      >
      <button
        type="button"
        :disabled="!!busy || loading"
        @click="refresh"
      >
        刷新
      </button>
    </div>
    <p
      v-if="notice"
      class="receipt-success"
      role="status"
    >
      {{ notice }}
    </p>
    <p
      v-if="failure"
      class="receipt-error"
      role="alert"
    >
      {{ failure }}
    </p>
    <p
      v-else-if="loading"
      role="status"
    >
      正在加载待入库样品…
    </p>
    <p v-else-if="!visible.length">
      {{ rows.length ? '没有匹配的样品，请调整搜索条件。' : '暂无待入库的定样。' }}
    </p>
    <template v-else>
      <article
        v-for="row in visible"
        :key="row.id"
        class="receipt-line"
      >
        <SampleImage
          :image-id="row.sampleImageId"
          :alt="row.styleName + ' 定样实拍'"
        />
        <div class="receipt-description">
          <strong>{{ row.productName }} · {{ row.styleName }}</strong>
          <span>{{ row.skuCode }}<template v-if="row.skuName !== row.styleName"> · {{ row.skuName }}</template></span>
          <small>第 {{ row.sampleRound }} 轮定样 · 图纸 V{{ row.designVersion }} · {{ beijingDateTime(row.createdAt) }}</small>
        </div>
        <form
          v-if="writable"
          class="receipt-entry"
          @submit.prevent="register(row)"
        >
          <input
            v-model="locations[row.id]"
            :aria-label="row.skuCode + ' 库位编码'"
            placeholder="库位编码"
            autocomplete="off"
            required
            maxlength="100"
            :disabled="!!busy || disabled"
          >
          <button
            type="submit"
            class="primary-button"
            :disabled="!!busy || disabled || !locations[row.id]?.trim()"
          >
            {{ busy === row.id ? '登记中…' : '确认入库' }}
          </button>
          <span
            v-if="rowError?.id === row.id"
            class="receipt-error"
            role="alert"
          >{{ rowError.message }}</span>
        </form>
      </article>
    </template>
    <template #pagination>
      <ListPagination
        v-model:page="page"
        v-model:page-size="size"
        :total="matches.length"
        :disabled="!!busy || loading"
      />
    </template>
  </AccessDialog>
</template>

<style scoped>
:global(#app .sample-toolbar .access-dialog[open] > header button[aria-label="关闭"]) {color:#36445d!important; font-size:22px;min-width:32px;padding:0;min-height:32px;background:transparent!important;border:none}
:global(#app .sample-toolbar .access-dialog[open] > header button[aria-label="关闭"]:hover) {color:#2457c4!important;background:#f0f5ff!important}

.jg-vault{--solid:#3459d8;--action:#365bd6;--over:#eff3ff}
.sample-row{border-top:1px solid #e2e7f0;padding:11px 0}
.jg-vault .sample-open{flex:1 1 280px;justify-content:flex-start;text-align:left;gap:13px;padding:3px;border-radius:8px}
.jg-vault .sample-open:hover{background:#f7f9fc}
.jg-vault .sample-open b{font-size:14px}
.jg-vault .sample-open small{display:block;margin-top:4px}
.jg-vault .evidence-tabs{display:flex;gap:5px;margin:5px 0 8px;flex-wrap:wrap}
.jg-vault .evidence-tabs button{border-radius:7px;padding:5px 8px;border:1px solid var(--line);font-size:12px}
.jg-vault .evidence-tabs button[aria-pressed=true]{background:var(--over);border-color:#adc1f5;color:var(--action)}
.sample-ledger .lookup{display:flex;flex-wrap:nowrap;gap:9px;flex:1}
.sample-ledger .lookup input{width:clamp(125px,24vw,320px);min-width:0}
.sample-ledger .lookup button{flex:none}
:global(dialog.access-dialog.sample-ledger[open]){height:fit-content!important;min-height:0;max-height:90dvh}
:global(dialog.access-dialog.sample-ledger[open] .access-dialog-body){min-height:0;height:auto!important;flex:0 1 auto}

.sample-thumb,.evidence{display:grid;place-items:center;background:#f5f7fc;border-radius:8px;overflow:hidden}
.sample-thumb,.sample-thumb :deep(img){width:92px;height:69px;object-fit:contain}
.sample-box{display:grid;grid-template-columns:1fr 1fr;gap:24px;align-items:center}
.evidence,.evidence :deep(img){width:100%;height:clamp(185px,30vh,310px);object-fit:contain}
@media(max-width:720px){.sample-box{grid-template-columns:1fr}.sample-row .fill{min-width:50%}}

#app .samples-ui .sample-toolbar .pending-trigger.has-pending { color: #205bac; background: #edf5ff; border-color: #bfd6f6; }
.receipt-filters, .receipt-entry { display: flex; align-items: center; gap: 8px; }
.receipt-filters { position: sticky; top: -16px; z-index: 1; padding: 8px 0; background: white; }
.receipt-filters input, .receipt-entry input { min-width: 0; flex: 1; height: var(--ui-control-height, 34px); border: 1px solid var(--line); border-radius: 4px; padding: 0 10px; }
.receipt-line { display: grid; grid-template-columns: 72px minmax(0, 1fr) auto; align-items: center; gap: 14px; padding: 12px 0; border-top: 1px solid var(--line); }
.receipt-line :deep(.image-button), .receipt-line :deep(.image-button img) { width: 68px; height: 68px; object-fit: contain; padding: 0; }
.receipt-description { display: grid; gap: 5px; overflow-wrap: anywhere; text-align: left; font-size: 13px; color: var(--ink); }
.receipt-description span { color: #28599a; }
.receipt-description small { color: var(--muted); font-size: 12px; }
.receipt-entry { width: 270px; flex-wrap: wrap; }
.receipt-success { color: #197747; }
.receipt-error { color: #b42318; overflow-wrap: anywhere; flex-basis: 100%; font-size: 13px; }
@media (max-width: 720px) {
  .receipt-line { grid-template-columns: 64px minmax(0, 1fr); }
  .receipt-entry { grid-column: 1 / -1; width: 100%; }
}
</style>
