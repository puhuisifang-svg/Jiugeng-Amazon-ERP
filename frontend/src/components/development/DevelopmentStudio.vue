<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import type {Bundle} from '@/api/visualDevelopment'
import type {Listing,ListingInput} from '@/api/productLibrary'
import {getProjectHandovers,type Handover} from '@/api/developmentHandover'
import {confirmAction} from '@/state/uiConfirmation'
import CandidatePicture from '../launch/CandidatePicture.vue'
import AccessDialog from '@/components/AccessDialog.vue'
import {oalurApi,type OalurData} from '@/api/oalur'
import CandidateDemand from '../launch/CandidateDemand.vue'
import {candidateReference} from './candidateReference'
import {session} from '@/state/session'
import {source,tabs,progress,shade,type DeskJob} from './deskProgress'
import ProjectOverview from './ProjectOverview.vue'
import SuggestionBadge from './SuggestionBadge.vue'
import type {Adoption} from '../launch/candidateOrigins'
import DeskIcon from './DeskIcon.vue'
import MarketExtras from '../oalur/MarketExtras.vue'
import {evidence} from '../oalur/research'
import CodexTasks from './CodexTasks.vue'
import DevelopmentSource from './DevelopmentSource.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import StyleTransfer from './StyleTransfer.vue'
import ListingEditor from './ListingEditor.vue'
import '@/styles/developmentStudio.css'
const props=defineProps<{sharedProof?:string;bundle:Bundle;tab:string;styleId:string;writable:boolean;reviewer:boolean;busy:boolean;writer?:boolean;jobs?:DeskJob[]}>()
const emit=defineEmits<{marketProof:[proof:string];pick:[id:string];tab:[id:string];save:[action:string,data:object];changed:[bundle?:Bundle];preview:[id:string];job:[job:DeskJob];dirty:[value:boolean]}>()
const p=computed(()=>props.bundle.project),doc=computed(()=>p.value.document),design=computed(()=>props.bundle.records.find(e=>e.kind==='DESIGN'&&e.state==='CONFIRMED'))
const styles=computed(()=>doc.value.styles),selected=computed(()=>styles.value.find(s=>s.id===props.styleId)??(props.tab==='handover'?styles.value.find(s=>doc.value.finalSamples?.[s.id]&&!rows.value.some(r=>r.styleId===s.id)):undefined)??styles.value[0])
const rows=ref<Handover[]>([]),loading=ref(false),error=ref(''),listingDirty=ref(false)
const loaded=ref(false)
let seq=0
async function fetchRows(){const key=++seq;loading.value=true;error.value='';try{const data=await getProjectHandovers(p.value.id);if(key===seq){rows.value=data;loaded.value=true}}
 catch(e){if(key===seq)error.value=e instanceof Error?e.message:'交接记录加载失败'}finally{if(key===seq)loading.value=false}}
watch(()=>[p.value.id,p.value.revision],()=>void fetchRows(),{immediate:true})
function done(row:Handover){
 emit('pick',row.styleId)
 rows.value=[row,...rows.value.filter(r=>r.id!==row.id)]
 emit('changed')
}
const frozenMarket=computed<OalurData|undefined>(()=>{
 if(!doc.value.sourceCandidateId||!session.canAccess(['selection.read']))return undefined
 try{
  const raw=JSON.parse(doc.value.sourceSnapshot||'{}')
  if(raw.oalur?.source==='鸥鹭'&&raw.oalur.site==='US'&&raw.oalur.asin===doc.value.asin)return raw.oalur
 }catch{ /* Older source records may be plain text. */ }
 return undefined
})
const marketKey=computed(()=>(doc.value.market||'US')==='US'&&session.canAccess(['selection.read'])&&/^[A-Z0-9]{10}$/.test(doc.value.asin||'')?doc.value.asin:'')
const liveMarket=ref<OalurData>(),marketNote=ref(''),showLatest=ref(false)
const displayedMarket=computed(()=>showLatest.value?liveMarket.value:frozenMarket.value)
const proof=ref('')
const marketOrigin=computed(()=>showLatest.value?'本地数据池':'转入快照')
const developmentEvidence=computed(()=>marketKey.value?((props.tab==='listing'&&props.sharedProof)||proof.value||evidence(displayedMarket.value,undefined,[],undefined,marketOrigin.value)):'')
watch(developmentEvidence,value=>{if(props.tab==='analysis')emit('marketProof',value)},{immediate:true})
const aiExtras=computed<Record<string,string>>(()=>developmentEvidence.value?{oalurEvidence:developmentEvidence.value}:{} as Record<string,string>)
const candidateContext=computed(()=>{
 const s=doc.value.sourceSnapshot||''
 try{
  const data=JSON.parse(s)
  if(!data||typeof data!=='object')return ''
  const pick=(row:Record<string,unknown>|null)=>Object.fromEntries(
   ['name','title','asin','market','reason','conclusion','comparison','simpleRiskNote','directions'].flatMap(k=>typeof row?.[k]==='string'?[[k,row[k].slice(0,450)]]:[]))
  return JSON.stringify({候选:pick(data.workspace),转入方向:typeof data.quickDirection==='string'?data.quickDirection.slice(0,500):'',
   竞品:Array.isArray(data.references)?data.references.slice(0,5).map((r:Record<string,unknown>)=>({asin:String(r.asin||'').slice(0,10),title:String(r.title||'').slice(0,180),reason:String(r.reason||'').slice(0,300)})):[]})
 }catch{return ''}
})
watch(displayedMarket,()=>{proof.value=''}, {flush:'sync'})
let marketSerial=0
watch(()=>[p.value.id,marketKey.value],()=>{marketSerial++;proof.value='';liveMarket.value=undefined;marketNote.value='';showLatest.value=false})
async function latestMarket(){
 const asin=marketKey.value
 if(!asin)return
 const serial=++marketSerial
 showLatest.value=true;marketNote.value='正在读取…';liveMarket.value=undefined
 try{
  const snapshot=doc.value.sourceCandidateId?(await oalurApi.facts('candidates',[asin]))[asin]:undefined
  if(serial!==marketSerial)return
  const item=snapshot??(await (await import('@/api/market')).market.query({kind:'MARKET',module:'development',asin},true)).product
  if(serial!==marketSerial)return
  liveMarket.value=item?.site==='US'&&item.asin===asin?item:undefined;marketNote.value=liveMarket.value?'':'暂无鸥鹭记录'
 }catch{if(serial===marketSerial)marketNote.value='读取失败，请稍后重试'}
}
function openMarket(event:Event){
 if((event.target as HTMLDetailsElement).open&&!frozenMarket.value&&!showLatest.value)void latestMarket()
}
const marketLabels={price:'参考售价',rating:'评分',reviews:'评论数',monthlySales:'近月购买 / 销量'}
watch(()=>[p.value.id,marketKey.value,props.tab],()=>{
 if((props.tab==='analysis'||props.tab==='listing'&&!props.sharedProof)&&marketKey.value&&!frozenMarket.value&&!showLatest.value)void latestMarket()
},{immediate:true})
function marketHint(key:keyof typeof marketLabels){
 const m=displayedMarket.value
 if(!m||m.site!=='US'||m.asin!==marketKey.value||String(analysis.value[key]??'').trim())return ''
 const value={price:m.price==null?undefined:m.price+' USD',rating:m.rating,reviews:m.reviewCount,monthlySales:m.purchases}[key]
 if(value==null)return ''
 return '鸥鹭补充 · '+(key==='monthlySales'?'子体购买 ':'')+value+' · '+m.observedAt.slice(0,10)
}
const labels={source:'来源与产品创意',marketEvidence:'市场表现与证据',cost:'成本、售价与利润假设',decision:'是否值得做，为什么',improvement:'具体改款方向',risk:'外观、专利与版权风险',proof:'人工核查依据与未决问题'}
const showAssistant=ref(false)
const picked=ref<Record<string,{task:string;answer:string}>>({})
function applyAnalysis(fields:Record<string,string>,source:Adoption){
 for(const [key,value] of Object.entries(fields)){
  if(!Object.hasOwn(labels,key)||key==='proof'||!source.answer[key])continue
  analysis.value[key]=value
  picked.value[key]={task:source.id,answer:source.answer[key]!}
 }
 showAssistant.value=false
}
function origin(key:string){
 const value=analysis.value[key]?.trim()
 if(!value)return ''
 const adoption=picked.value[key]
 if(adoption)return value===adoption.answer.trim()?'AI':'AI_EDITED'
 const prior=doc.value.analysisOrigins?.[key]
 return prior&&value!==doc.value.analysis?.[key]?.trim()?'REVISED':prior
}
function payload(){
 const markers=Object.fromEntries(Object.entries(picked.value).map(([key,v])=>['codexAdopted_'+key,v.task]))
 return {...analysis.value,...markers}
}
const checked=ref(false)
const analysis=ref<Record<string,string>>({}),baseline=ref('')
watch(()=>JSON.stringify([p.value.id,doc.value.analysis,doc.value.analysisOrigins]),()=>{
 picked.value={}
 const saved=doc.value.analysis
 analysis.value={...Object.fromEntries(Object.keys({...marketLabels,...labels}).map(k=>[k,saved?.[k]||''])),source:saved?.source||[doc.value.asin,doc.value.sourceUrl,doc.value.idea,doc.value.sourceTransferNote].filter(Boolean).join(' · '),improvement:saved?.improvement??doc.value.goal??doc.value.target??'',verdict:saved?.verdict||'待判断'}
 baseline.value=JSON.stringify(analysis.value)
},{immediate:true})
const dirty=computed(()=>Object.keys(picked.value).length>0||JSON.stringify(analysis.value)!==baseline.value)
watch(()=>dirty.value||listingDirty.value,v=>emit('dirty',v))
watch(analysis,()=>{checked.value=false},{deep:true})
function saveAnalysis(pause=false){
 emit('save','SAVE_ANALYSIS',{...payload(),confirmed:false,...(pause?{pause:true,verdict:'暂缓评估'}:{})})
}
const previews=computed(()=>props.bundle.files.filter(f=>!f.styleId&&['REFERENCE','PRODUCT'].includes(f.category)&&(f.mediaType.startsWith('image/')||f.mediaType==='application/pdf')).slice(0,6).map(f=>f.id))
const listingEntries=computed(()=>props.bundle.records.filter(e=>e.kind==='LISTING'&&e.document.styleId===selected.value?.id))
const listingData=computed(()=>{
 const list:Record<string,Listing>={},history:Record<string,Listing[]>={}
 for(const e of [...listingEntries.value].sort((a,b)=>b.sequence-a.sequence)){
  const market=String(e.document.market),v=e.document as unknown as Listing
  if(!list[market])list[market]=v
  else (history[market]??=[]).push(v)
 }
 return {list,history}
})
const media=computed(()=>props.bundle.files.filter(f=>(!f.styleId||f.styleId===selected.value?.id)&&['PRODUCT','HANDOVER'].includes(f.category)).map(f=>({id:f.id,name:f.name,media:f.mediaType})))
function saveListing(input:ListingInput){emit('save','SAVE_LISTING',{...input,styleId:selected.value?.id})}
const linked=computed(()=>rows.value.find(r=>r.styleId===selected.value?.id))
const tasks=ref<InstanceType<typeof CodexTasks>>(),listing=ref<InstanceType<typeof ListingEditor>>()
const ready=computed(()=>doc.value.analysis?.confirmed==='yes'&&!dirty.value)
const sourceCover=computed(()=>candidateReference(doc.value)),showSource=ref(false)
const reference=computed(()=>props.bundle.files.find(f=>f.category==='REFERENCE'&&f.mediaType.startsWith('image/')))
const view=computed(()=>progress(props.bundle,rows.value).find(s=>s.id===selected.value?.id))
const selectedDesign=computed(()=>view.value?.design||design.value)
const activeMarket=ref(doc.value.market||'US')
watch(()=>selected.value?.id,()=>{activeMarket.value=doc.value.market||'US'})
function openCodex(){if(props.tab==='analysis')showAssistant.value=true;else if(props.tab==='listing'){if(linked.value)return;if(!loaded.value){openListingOnLoad.value=true;return}listing.value?.openCodex()}}
const openListingOnLoad=ref(false)
watch(listing,editor=>{if(openListingOnLoad.value&&editor){openListingOnLoad.value=false;editor.openCodex()}})
defineExpose({openCodex})
async function pick(id:string){if(listingDirty.value&&!await confirmAction('切换款式将放弃未保存的上架草稿，继续吗？',{unsaved:true}))return;listingDirty.value=false;emit('pick',id)}
function navigate(page:string,id?:string){if(id)emit('pick',id);emit('tab',page)}
async function confirmDirection(){
 if(ready.value){emit('tab','design');return}
 if(!checked.value||!analysis.value.proof?.trim()||!analysis.value.improvement?.trim())return
 if(!await confirmAction('确认改款方向并进入设计图纸？请先核对市场依据、改款要点和风险。'))return
 emit('save','SAVE_ANALYSIS',{...payload(),verdict:'同意开发',confirmed:true})
}
</script>
<template>
  <section
    class="np-studio"
    :aria-label="tabs[tab as keyof typeof tabs]"
  >
    <div
      v-if="error"
      class="dev-error"
      role="alert"
    >
      {{ error }} <button
        class="dev-link"
        @click="fetchRows"
      >
        重新加载交接记录
      </button>
    </div>
    <AccessDialog
      v-if="showSource&&sourceCover"
      title="候选参考图"
      wide
      @close="showSource=false"
    >
      <CandidatePicture
        v-bind="sourceCover"
        large
        style="height:min(70dvh,740px);background:white"
      />
    </AccessDialog>
    <ProjectOverview
      v-if="tab==='overview'"
      :bundle="bundle"
      :rows="rows"
      :jobs="jobs||[]"
      :style-id="styleId"
      :writable="writable"
      :writer="writer??writable"
      :reviewer="reviewer"
      @changed="emit('changed',$event)"
      @dirty="emit('dirty',$event)"
      @go="navigate"
      @source-preview="showSource=true"
      @pick="emit('pick',$event)"
      @job="emit('job',$event)"
      @preview="emit('preview',$event)"
    />
    <template v-else-if="tab==='analysis'">
      <div class="npd project-analysis">
        <div class="spread analysis-bar">
          <div class="line">
            <h2>选品分析</h2>
            <span :class="['pill',ready?'ok':'info']">{{ ready?'已确认开发':p.state==='PAUSED'?'已暂缓':dirty?'有未保存的修改':'待人工核查' }}</span>
          </div>
          <div class="line">
            <button
              v-if="writable&&!design"
              class="link"
              :disabled="busy"
              @click="saveAnalysis(true)"
            >
              暂缓评估
            </button>
            <button
              v-if="p.state==='PAUSED'&&writer"
              class="plain"
              :disabled="busy"
              @click="emit('save','RESUME',{})"
            >
              恢复评估
            </button>
            <button
              v-if="writable"
              class="plain ai-trigger"
              :disabled="busy"
              @click="openCodex"
            >
              <DeskIcon name="codex" />{{ jobs?.some(j=>j.kind==='analysis'&&j.state==='RETURNED')?'核对 AI 建议':'Codex 选品分析' }}
            </button>
            <button
              v-if="writable"
              class="go"
              :disabled="busy||!dirty"
              @click="saveAnalysis()"
            >
              保存资料
            </button>
          </div>
        </div>
        <fieldset
          class="analysis-columns"
          :disabled="busy"
        >
          <section class="analysis-pane">
            <div class="row source-head">
              <button
                class="mini np-source"
                :aria-label="reference||sourceCover?'放大参考图':'打开参考文件'"
                @click="reference?emit('preview',reference.id):sourceCover?showSource=true:emit('tab','reference')"
              >
                <DevelopmentImage
                  v-if="reference"
                  :project="p.id"
                  :file="reference.id"
                />
                <CandidatePicture
                  v-else-if="sourceCover"
                  v-bind="sourceCover"
                  gallery
                  style="width:100%;height:100%"
                />
                <template v-else>
                  <DeskIcon name="plus" />参考图
                </template>
              </button>
              <div class="grow">
                <h3 :title="p.title">
                  {{ p.title }}
                </h3>
                <small>{{ source(p) }} · {{ doc.market||'未指定站点' }}</small>
              </div>
              <button
                class="link"
                @click="emit('tab','reference')"
              >
                参考文件
              </button>
            </div>
            <details
              class="source-details"
              :open="!doc.sourceCandidateId||!!origin('source')"
            >
              <summary>来源与产品创意 <SuggestionBadge :origin="origin('source')" /></summary>
              <textarea
                v-model="analysis.source"
                :readonly="!writable"
                rows="2"
                maxlength="4000"
                aria-label="来源与产品创意"
                placeholder="选品线索、来源链接或使用场景"
              />
            </details>
            <DevelopmentSource
              v-if="doc.sourceCandidateId"
              :document="doc"
            />
            <h3 class="analysis-section">
              <DeskIcon name="analysis" />市场依据
            </h3>
            <details
              v-if="marketKey"
              :key="p.id"
              class="oalur-frozen"
              style="--pick-ink:#172b49;--pick-muted:#5b6b80;--pick-line:#e3e8ef;--pick-accent:#255fca;--pick-soft:#edf4ff"
              @toggle="openMarket"
            >
              <summary style="cursor:pointer;color:#255fca;padding:8px 0">
                鸥鹭市场参考 · 美国站
                <span v-if="frozenMarket"> · 转入时近 30 天{{ frozenMarket.channel==='API'?'销量':'父体预估' }} {{ frozenMarket.sales30??'—' }} 件</span>
              </summary>
              <div class="oalur-choices">
                <button
                  v-if="frozenMarket"
                  type="button"
                  :aria-pressed="!showLatest"
                  @click="showLatest=false"
                >
                  转入时
                </button>
                <button
                  type="button"
                  :aria-pressed="showLatest"
                  @click="latestMarket"
                >
                  最新同步
                </button>
                <small>仅供核对，不修改项目资料</small>
              </div>
              <p v-if="showLatest&&marketNote">
                {{ marketNote }}
              </p>
              <template v-if="displayedMarket">
                <p>售价 USD {{ displayedMarket.price??'—' }} · 子体购买 {{ displayedMarket.purchases??'—' }} · 大类 BSR {{ displayedMarket.bsr??'—' }}</p>
                <p>评分 {{ displayedMarket.rating??'—' }} · 评分数 {{ displayedMarket.ratingCount??'—' }} · 评论数 {{ displayedMarket.reviewCount??'—' }}</p>
                <CandidateDemand :data="displayedMarket" />
              </template>
            </details>
            <MarketExtras
              v-if="marketKey"
              :key="p.id+marketKey"
              :asin="marketKey"
              :product="displayedMarket"
              :origin="marketOrigin"
              module="development"
              @evidence="proof=$event"
              @updated="liveMarket=$event;showLatest=true"
            />
            <p
              v-if="liveMarket&&frozenMarket&&showLatest"
              class="og-band"
            >
              转入 → 最新 · 售价 {{ frozenMarket.price??'—' }} → {{ liveMarket.price??'—' }} 近30天销量 {{ frozenMarket.sales30??'—' }} → {{ liveMarket.sales30??'—' }} 大类 BSR {{ frozenMarket.bsr??'—' }} → {{ liveMarket.bsr??'—' }}
            </p>
            <div class="market-fields">
              <label
                v-for="(label,key) in marketLabels"
                :key="key"
                class="field"
              >
                <span>{{ label }}</span><input
                  v-model.trim="analysis[key]"
                  :readonly="!writable"
                  maxlength="80"
                  placeholder="未知"
                >
                <small
                  v-if="marketHint(key)"
                  style="color:#186c62"
                >{{ marketHint(key) }}</small>
              </label>
            </div>
            <label class="field"><span>市场观察与疑问 <SuggestionBadge :origin="origin('marketEvidence')" /></span>
              <textarea
                v-model="analysis.marketEvidence"
                :readonly="!writable"
                rows="3"
                maxlength="4000"
                placeholder="记录评论中的使用问题、销量线索和证据来源"
              />
            </label>
            <label class="field"><span>成本、售价与利润假设 <SuggestionBadge :origin="origin('cost')" /></span>
              <textarea
                v-model="analysis.cost"
                :readonly="!writable"
                rows="2"
                maxlength="4000"
                placeholder="记录成本估算和未确认项"
              />
            </label>
          </section>
          <section class="analysis-pane choices">
            <h3 class="analysis-section">
              <DeskIcon name="edit" />开发判断
            </h3>
            <label class="field"><span>选品依据 <SuggestionBadge :origin="origin('decision')" /></span>
              <textarea
                v-model="analysis.decision"
                :readonly="!writable"
                rows="3"
                maxlength="4000"
                placeholder="是否值得做？写下要验证的需求、收益和假设"
              />
            </label>
            <label class="field"><span>改款方向 <SuggestionBadge :origin="origin('improvement')" /><small v-if="writable&&!ready">确认前必填</small></span>
              <textarea
                v-model="analysis.improvement"
                :readonly="!writable"
                rows="3"
                maxlength="4000"
                placeholder="具体改款方向"
              />
            </label>
            <h3 class="analysis-section">
              <DeskIcon name="sampling" />风险核查 <SuggestionBadge :origin="origin('risk')" />
            </h3>
            <textarea
              v-model="analysis.risk"
              :readonly="!writable"
              rows="2"
              maxlength="4000"
              aria-label="风险核查"
              placeholder="记录外观、专利、商标和素材版权风险"
            />
            <label class="field human-check"><span>人工核查依据与处理意见 <small v-if="writable&&!ready">确认前必填</small></span>
              <textarea
                v-model="analysis.proof"
                :readonly="!writable"
                rows="2"
                maxlength="4000"
                placeholder="记录检索范围、证据链接和待复核项"
              />
            </label>
            <div class="spread review-actions">
              <label
                v-if="!ready&&writable"
                class="ck"
              ><input
                v-model="checked"
                type="checkbox"
              >已人工复核，同意进入设计</label>
              <span
                v-if="ready"
                class="pill ok"
              >已人工复核 · {{ doc.analysis?.confirmedBy }}</span>
              <button
                v-if="writable||ready"
                class="go"
                :disabled="!ready&&(!checked||!analysis.proof?.trim()||!analysis.improvement?.trim())"
                @click="confirmDirection"
              >
                {{ ready?'查看设计图纸':'确认并交给设计' }}<DeskIcon name="next" />
              </button>
            </div>
            <small v-if="!ready&&writable&&(!analysis.improvement?.trim()||!analysis.proof?.trim())">
              还需填写{{ [!analysis.improvement?.trim()?'改款方向':'',!analysis.proof?.trim()?'人工核查依据与处理意见':''].filter(Boolean).join('、') }}。
            </small>
          </section>
        </fieldset>
      </div>
      <AccessDialog
        v-if="showAssistant&&writable"
        title="Codex 选品分析"
        :busy="!!tasks?.busy"
        wide
        @close="showAssistant=false"
      >
        <CodexTasks
          ref="tasks"
          embedded
          :project-id="p.id"
          style-id=""
          kind="analysis"
          :revision="p.revision"
          :values="{...analysis,market:doc.market||'',candidate:candidateContext,...aiExtras}"
          :labels="{source:labels.source,marketEvidence:labels.marketEvidence,cost:labels.cost,decision:labels.decision,improvement:labels.improvement,risk:labels.risk}"
          :file-ids="previews"
          :readonly="busy||marketNote==='正在读取…'"
          @adopted="applyAnalysis"
        />
      </AccessDialog>
    </template>
    <template v-else-if="selected">
      <div
        v-if="loading&&!loaded"
        class="dev-loading"
      >
        正在核对交接记录…
      </div>
      <template v-if="!error&&loaded">
        <template v-if="tab==='handover'">
          <StyleTransfer
            :key="selected.id"
            :bundle="bundle"
            :style-id="selected.id"
            :rows="rows"
            :writable="writable&&reviewer&&p.state==='ACTIVE'&&!busy"
            @done="done"
            @samples="emit('tab','sampling')"
            @pick="pick"
          />
          <div class="npd sheet">
            <div class="spread rule">
              <small>已交接 {{ rows.length }} / {{ styles.length }} 款</small><button
                class="back"
                @click="emit('tab','archive')"
              >
                <DeskIcon name="handover" />项目归档与导出
              </button>
            </div>
          </div>
        </template>
        <div
          v-if="tab==='listing'"
          class="project-listing"
        >
          <div class="npd sheet">
            <div class="spread">
              <div class="marks">
                <button
                  v-for="s in styles"
                  :key="s.id"
                  :aria-pressed="selected.id===s.id"
                  @click="pick(s.id)"
                >
                  <span
                    class="swatch"
                    :style="{background:shade(s)}"
                  />{{ s.name }}
                </button>
              </div>
              <span
                class="pill"
                :class="listingData.list[activeMarket]?.complete?'ok':'info'"
              >{{ listingData.list[activeMarket]?.complete?'此款已定稿':listingData.list[activeMarket]?'素材草稿':'待准备' }}</span>
            </div>
            <div
              v-if="linked"
              class="blurb spread"
            >
              <span>此款已交接 · {{ linked.skuCode }}，后续更新在产品资料中维护。</span><RouterLink
                v-if="session.canAccess(['products.read'])"
                :to="{name:'products',query:{library:linked.skuCode}}"
              >
                查看产品资料 →
              </RouterLink>
            </div>
          </div>
          <ListingEditor
            ref="listing"
            :key="'listing'+selected.id"
            :revision="p.revision"
            :project-id="p.id"
            :style-id="selected.id"
            :site="doc.market||'US'"
            :market-proof="developmentEvidence"
            :context="[p.title,selected.name,doc.goal,selectedDesign?.document.description,JSON.stringify(selectedDesign?.document.specifications||doc.specifications)].filter(Boolean).join(' · ').slice(0,12000)"
            :list="listingData.list"
            :history="listingData.history"
            :media="media"
            :busy="busy"
            :writable="writable&&!linked"
            :can-finalize="reviewer&&!!doc.finalSamples?.[selected.id]"
            @site="activeMarket=$event"
            @dirty="listingDirty=$event"
            @media="emit('tab','media')"
            @save="saveListing"
          />
        </div>
      </template>
    </template>
  </section>
</template>

<style scoped>
.oalur-choices{display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin:6px 0}
.oalur-choices button{background:#fff;border:1px solid #cfd9ea;border-radius:4px;font:inherit;padding:5px 10px;min-height:32px;cursor:pointer}
.oalur-choices [aria-pressed=true]{color:#255fca;border-color:#8aade9;background:#edf4ff}
.oalur-frozen p,.oalur-choices small{font-size:12px;color:#526480;margin:5px 0}
.project-analysis { --fine:#e2e8f2; background:transparent; overflow:visible; container-type:inline-size }
.project-analysis .analysis-bar { position:sticky; top:0; z-index:3; background:white; padding:10px 16px; border-bottom:1px solid var(--fine) }
.project-analysis .analysis-bar h2 { font-size:15px; margin-right:4px }
.project-analysis .ai-trigger { color:#5340b8; background:#f3f1ff; border-color:#ddd8ff; font-weight:600 }
.project-analysis .analysis-columns { display:grid; grid-template-columns:minmax(0, .85fr) minmax(0,1.15fr); align-items:start; gap:14px; min-width:0; margin:14px 0 }
.analysis-pane { background:white; border-radius:12px; border:1px solid var(--fine); padding:18px; display:grid; gap:13px; grid-template-columns:minmax(0,1fr); min-width:0 }
.analysis-pane .source-head h3 { display:-webkit-box; -webkit-line-clamp:2; -webkit-box-orient:vertical; overflow:hidden; line-height:1.5; font-size:14px; margin-bottom:4px }
.analysis-pane .source-head .np-source { height:68px; width:68px; min-width:0; background:#f6f8fc; border:1px solid var(--fine); border-radius:9px }
.analysis-pane .analysis-section { display:flex; align-items:center; flex-wrap:wrap; gap:7px; font-size:15px; color:#192f51 }
.analysis-pane .analysis-section:not(:first-child) { border-top:1px solid var(--fine); padding-top:16px; margin-top:2px }
.analysis-pane .analysis-section svg { color:#4766ce }
.project-analysis .analysis-pane .field>span { display:flex; gap:6px; align-items:center; flex-wrap:wrap; font-size:13px; color:#364965; font-weight:570 }
.project-analysis .analysis-pane .field>span small { font-weight:400; color:#8f602c }
.project-analysis .analysis-pane textarea { width:100%; min-height:64px; line-height:1.65; font-size:13px; padding:9px 11px; border:1px solid #d9e2ee; border-radius:7px; resize:vertical }
.project-analysis .analysis-pane :is(textarea,input):focus { outline:2px solid #bfd1ff; outline-offset:1px }
.project-analysis :is(.market-fields,.review-actions) { background:#f5f8fc; border-radius:9px; padding:12px }
.project-analysis .market-fields { grid-template-columns:1.2fr .8fr 1fr 1fr }
.project-analysis .review-actions { background:#f2f8f7 }
.project-analysis .source-details summary,.project-analysis :deep(.dev-source summary) { cursor:pointer; color:#38548e; font-weight:550; font-size:13px }
.project-analysis .source-details textarea { margin-top:8px }
.project-analysis :deep(.dev-source) { margin:0; padding:0; border:0; background:transparent }
@container (max-width:1020px) { .project-analysis .market-fields { grid-template-columns:1fr 1fr } }
@container (max-width:840px) { .project-analysis .analysis-columns { grid-template-columns:minmax(0,1fr) } .analysis-pane { padding:14px } }
@container (max-width:540px) { .project-analysis .analysis-bar { position:static; padding:9px } }
</style>
