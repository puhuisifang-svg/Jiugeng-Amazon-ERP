<script setup lang="ts">
import {firstFact,supplementDate} from './candidateFacts'
import {examples,manualMetrics,marketError,metricKeys as keys,metrics,setMetric,type Metric} from './candidateMarket'
import {computed,nextTick,ref,watch,type Directive} from 'vue'
import {rows,type Document,type Workspace} from '@/api/launch'
import type {CandidateItem} from '@/api/candidates'
import {safeLink,riskLabels} from '@/utils/candidatePresentation'
import {vSingleSelect} from '@/directives/singleSelect'
import CandidatePicture from './CandidatePicture.vue'
import MarketExtras from '../oalur/MarketExtras.vue'
import CandidateAssistant from './CandidateAssistant.vue'
import CandidateNote from './CandidateNote.vue'
import {useCandidateOrigins,type Adoption} from './candidateOrigins'
import {beijingDate} from '@/utils/dateTime'
import {riskNames} from './schema'
import DeskIcon from '@/components/development/DeskIcon.vue'
import type {OalurData} from '@/api/oalur'
const props=defineProps<{researchEvidence?:string|undefined;market?:OalurData|undefined;inline?:boolean;item?:CandidateItem|undefined;workspace:Workspace;editable:boolean;busy:boolean;observation:Record<string,unknown>;loading:boolean;pictureId?:string|undefined;fileIds?:string[]}>()
const emit=defineEmits<{dirty:[dirty:boolean];collect:[];zoom:[]}>()
type Brief = Document & Partial<Record<'name'|'reason'|'conclusion'|'comparison'|'simpleRiskNote',string>>
const draft=ref<Brief>({}),baseline=ref(''),codex=ref<InstanceType<typeof CandidateAssistant>>()
const marketProof=ref('')
const referenceAsin=computed(()=>{
 const a=String(draft.value.asin||props.item?.asin||'')
 return /^[A-Z0-9]{10}$/.test(a)&&String(draft.value.market||'US')==='US'&&String(draft.value.platform||'Amazon').toLowerCase()==='amazon'?a:''
})
const updatedMarket=ref<OalurData>()
const market=computed(()=>{
 const m=updatedMarket.value??props.market
 return m&&m.asin===referenceAsin.value&&m.site==='US'?m:undefined
})
watch(()=>props.market,()=>{updatedMarket.value=undefined})
watch(referenceAsin,()=>{marketProof.value='';updatedMarket.value=undefined})
const notes=[
 {key:'reason',title:'选品依据',hint:'解决什么问题？有哪些需求证据？',limit:4000},
 {key:'conclusion',title:'改款想法',hint:'准备改哪里？如何验证效果？',limit:2000},
 {key:'comparison',title:'竞品对比',hint:'哪些差异值得验证？',limit:4000},
] as const
const visibleNotes=computed(()=>notes.filter(n=>n.key!=='comparison'||draft.value.comparison||rows(draft.value,'references').length))
const {badge,adopt}=useCandidateOrigins(()=>props.workspace.id,()=>props.workspace.version,()=>props.workspace.document)
function apply(fields:Record<string,string>,source:Adoption){
 Object.assign(draft.value,fields,adopt(fields,source))
 if(fields.simpleRiskNote)riskOpen.value=true
}
const riskOpen=ref(false)
const decisions=Object.fromEntries(Object.entries(riskLabels).filter(([key])=>key!=='PENDING'))
// Keep existing blockers in view until saved, even while their decision is being edited.
const blocked=computed(()=>rows(props.workspace.document,'risks').flatMap((r,i)=>{
 const issue=['DOUBT','REMEDIATE','BLOCKED'].includes(String(r.conclusion))||
   r.conclusion==='LICENSED'&&(!String(r.licenseScope||'').trim()||String(r.expires||'')<beijingDate())
 const entry=rows(draft.value,'risks')[i]
 return issue&&entry?[entry]:[]
}))
const risks:Record<string,string>={PENDING:'待人工确认',CLEAR:'暂未发现阻断问题',BLOCKED:'存在阻断问题'}
watch(()=>props.workspace.version,()=>{
 draft.value=JSON.parse(JSON.stringify(props.workspace.document))
 if(!draft.value.simpleRisk)draft.value.simpleRisk='PENDING'
 if(draft.value.reason==null&&draft.value.idea)draft.value.reason=String(draft.value.idea)
 baseline.value=JSON.stringify(draft.value)
},{immediate:true})
const changed=computed(()=>baseline.value!==JSON.stringify(draft.value))
watch(changed,v=>emit('dirty',v))
const useOalur=ref(false)
watch(()=>props.item?.id,()=>{useOalur.value=false})
const channel=computed<Record<string,unknown>>(()=>{
 const m=market.value
 if(!m||!useOalur.value)return props.observation
 return {price:m.price,currency:'USD',rating:m.rating,ratingCount:m.ratingCount,salesValue:m.purchases,
  rank:m.subBsr?'#'+m.subBsr+' 小类':m.bsr?'#'+m.bsr+' 大类':'',
  oalurFields:['price','rating','ratingCount','rank','salesValue'],oalurFieldTimes:m.fieldTimes,oalurObservedAt:m.observedAt,observedAt:m.observedAt,salesSource:'鸥鹭 · 亚马逊子体公开购买量',salesType:'PUBLIC_LOWER_BOUND',salesPeriod:'近一个月'}
})
const fresh=computed(()=>{
 const o=channel.value
 return {referencePrice:firstFact(o.price)?[o.price,o.currency].filter(v=>v!=null).join(' '):'',rating:o.rating,ratingCount:o.ratingCount,salesValue:firstFact(o.salesValue,o.monthlySales,o.purchasedLastMonth),rank:o.rank}
})
const salesSource=computed(()=>firstFact(draft.value.salesValue)
 ? firstFact(draft.value.salesSource)
 : firstFact(fresh.value.salesValue)?firstFact(channel.value.salesSource):'')
function marketDate(key:Metric){
 return firstFact(draft.value[key])?firstFact(draft.value['oalurDate_'+key]):supplementDate(channel.value,key)
}
const compare=ref(false)
const hasNew=(key:Metric)=>!!firstFact(fresh.value[key])&&firstFact(draft.value[key])!==firstFact(fresh.value[key])
const blanks=computed(()=>keys.filter(k=>hasNew(k)&&!firstFact(draft.value[k])))
const basicsOpen=ref(false)
watch(()=>props.workspace.version,()=>{
 if(!draft.value.name||!draft.value.owner||!draft.value.market)basicsOpen.value=true
 compare.value=false
 riskOpen.value=!!blocked.value.length||draft.value.simpleRisk==='BLOCKED'
},{immediate:true})
// Fit typed text, initial data and suggestions. Observe width only to avoid a resize loop.
const fitObservers=new WeakMap<HTMLTextAreaElement,ResizeObserver>()
function fit(el:HTMLTextAreaElement){
 if(!el.clientWidth)return
 el.style.height='auto'
 el.style.height=(el.scrollHeight+el.offsetHeight-el.clientHeight)+'px'
}
const vFit:Directive<HTMLTextAreaElement,unknown>={
 mounted(el){
  if(typeof CSS!=='undefined'&&CSS.supports?.('field-sizing','content'))return
  fit(el)
  if(typeof ResizeObserver==='undefined')return
  let width=el.clientWidth
  const observer=new ResizeObserver(()=>{
   if(width!==el.clientWidth){width=el.clientWidth;fit(el)}
  })
  observer.observe(el)
  fitObservers.set(el,observer)
 },
 updated(el,{value,oldValue}){
  if(value!==oldValue&&el.style.height)fit(el)
 },
 beforeUnmount(el){fitObservers.get(el)?.disconnect();fitObservers.delete(el)},
}
const candidate=computed<CandidateItem>(()=>props.item??{
 id:props.workspace.id,title:String(draft.value.name||''),document:draft.value,version:props.workspace.version,
 source:'',owner:String(draft.value.owner||''),state:props.workspace.state,legacy_state:'',observation:props.observation,asin:String(draft.value.asin||''),
})
const images=computed(()=>[...new Set([props.pictureId,...(props.fileIds||[])].filter((f):f is string=>!!f))])
const url=computed(()=>safeLink(draft.value.imageUrl)||safeLink(props.observation.imageUrl))
const link=computed(()=>safeLink(draft.value.sourceUrl)||(draft.value.asin?'https://www.amazon.com/dp/'+encodeURIComponent(String(draft.value.asin)):''))
const manual=computed(()=>manualMetrics(draft.value))
const supplemented=computed(()=>keys.filter(key=>!manual.value.includes(key)&&marketDate(key)&&firstFact(draft.value[key],fresh.value[key])))
const sourceDetails=ref(false)
const capturedDate=computed(()=>firstFact(channel.value.observedAt,channel.value.oalurObservedAt,draft.value.observedAt).slice(0,10))
const hasObservation=computed(()=>keys.some(key=>firstFact(fresh.value[key])))
const hasValues=computed(()=>hasObservation.value||keys.some(key=>firstFact(draft.value[key])))
const review=ref<HTMLElement>()
const errors=computed(()=>Object.fromEntries(manual.value.map(key=>[key,marketError(key,String(draft.value[key]))])))
function assessmentDocument():Document|undefined{
 if(manual.value.some(key=>errors.value[key])){
  compare.value=true
  void nextTick(()=>review.value?.querySelector<HTMLInputElement>('[aria-invalid="true"]')?.focus())
  return
 }
 const result:Document={...draft.value,assessmentMode:'SIMPLE'}
 for(const key of manual.value)result[key]=String(result[key]).trim()
 return result
}
function use(key:Metric){
 const value=firstFact(fresh.value[key])
 if(value)setMetric(draft.value,key,value,channel.value)
}
function fill(){for(const key of blanks.value)use(key)}
defineExpose({referenceAsin,assistantOpen:computed(()=>!!codex.value?.opened),document:assessmentDocument,changed})
</script>
<template>
  <div
    class="brief"
    :class="{'one-page':inline}"
  >
    <section
      v-if="editable||draft.asin||(!inline&&(link||url||pictureId))||hasValues"
      class="brief-panel market-panel"
      aria-label="市场参考"
    >
      <div class="brief-intro">
        <button
          v-if="!inline&&(pictureId||item?.pictureId||url)"
          class="brief-photo"
          aria-label="查看候选参考图片"
          @click="emit('zoom')"
        >
          <CandidatePicture
            :id="workspace.id"
            :title="String(draft.name)"
            :url="url"
            :file="pictureId||item?.pictureId"
            gallery
          />
          <span v-if="pictureId||item?.pictureId||url"><DeskIcon
            name="zoom"
            :size="14"
          /></span>
        </button>
        <div class="brief-market">
          <div class="brief-line market-heading">
            <div class="market-title">
              <h3>市场参考</h3>
              <small v-if="capturedDate">{{ channel.observedAt||channel.oalurObservedAt?'采集于':'记录于' }} {{ capturedDate }}</small>
            </div>
            <a
              v-if="link&&!inline"
              :href="link"
              target="_blank"
              rel="noopener noreferrer"
            >原商品 <DeskIcon
              name="link"
              :size="13"
            /></a>
            <button
              v-if="editable&&draft.asin"
              class="brief-link"
              :disabled="loading||busy"
              @click="emit('collect')"
            >
              {{ loading?'采集中…':'更新数据' }}
            </button>
            <button
              v-if="editable"
              type="button"
              class="brief-link manual-toggle"
              :aria-expanded="compare"
              :disabled="busy"
              @click="compare=!compare"
            >
              {{ compare?'收起录入':'手动录入' }}<DeskIcon
                name="next"
                :size="14"
              />
            </button>
          </div>
          <template v-if="!compare||!editable">
            <small v-if="!hasValues&&editable">暂无市场数据，可手动填写已知指标。</small>
            <div
              v-else
              class="market-values"
            >
              <div
                v-for="key in keys.filter(k=>k!=='rank')"
                :key="key"
              >
                <small>
                  {{ key==='salesValue'&&salesSource==='产品监控 · 人工录入近30天销量'?'近30天销量':metrics[key] }}
                  <em v-if="manual.includes(key)">手填</em>
                  <i
                    v-else-if="supplemented.includes(key)"
                    class="source-dot"
                    role="img"
                    :title="'鸥鹭补充 · '+marketDate(key)"
                    :aria-label="'鸥鹭补充 · '+marketDate(key)"
                  />
                </small>
                <strong>{{ firstFact(draft[key],fresh[key]) || (key==='salesValue'?'暂无数据':'—') }}</strong>
              </div>
            </div>
            <div
              v-if="(!inline&&hasValues)||firstFact(draft.rank,fresh.rank)"
              class="market-rank"
            >
              <small>类目排名<em v-if="manual.includes('rank')">手填</em><i
                v-else-if="supplemented.includes('rank')"
                role="img"
                class="source-dot"
                :title="'鸥鹭补充 · '+marketDate('rank')"
                :aria-label="'鸥鹭补充 · '+marketDate('rank')"
              /></small><span>{{ firstFact(draft.rank,fresh.rank,'—') }}</span>
            </div>
          </template>
        </div>
      </div>
      <div
        v-if="compare&&editable"
        ref="review"
        class="market-review"
      >
        <div class="market-toolbar brief-line">
          <small>{{ hasObservation?'手填值优先，采纳会替换该项。':'只填已知项，未知留空。' }}</small>
          <button
            v-if="blanks.length"
            class="brief-fill push"
            :disabled="busy"
            @click="fill"
          >
            只填空项（{{ blanks.length }}）
          </button>
        </div>
        <div :class="{'manual-grid':!hasObservation}">
          <div
            v-if="hasObservation"
            class="review-line review-labels"
          >
            <span>指标</span><span>评估值</span><span>最新采集</span><span>操作</span>
          </div>
          <div
            v-for="key in keys"
            :key="key"
            class="review-line"
          >
            <b>{{ metrics[key] }}</b>
            <div class="metric-input">
              <input
                :aria-label="metrics[key]+'评估值'"
                :value="firstFact(draft[key])"
                :inputmode="key==='ratingCount'?'numeric':key==='rating'?'decimal':'text'"
                :maxlength="key==='rank'?300:40"
                :placeholder="examples[key]"
                :disabled="busy"
                :aria-invalid="!!errors[key]"
                @input="setMetric(draft,key,($event.target as HTMLInputElement).value)"
              >
              <small
                v-if="errors[key]"
                role="alert"
              >{{ errors[key] }}</small>
            </div>
            <template v-if="hasObservation">
              <span>{{ firstFact(fresh[key],'—') }}<em v-if="firstFact(fresh[key])&&supplementDate(channel,key)">鸥鹭 · {{ supplementDate(channel,key) }}</em></span>
              <button
                v-if="hasNew(key)"
                :aria-label="'采纳'+metrics[key]"
                class="brief-link"
                :disabled="busy"
                @click="use(key)"
              >
                采纳
              </button>
              <small v-else>{{ firstFact(fresh[key])?'一致':'—' }}</small>
            </template>
          </div>
        </div>
      </div>
      <div
        v-if="supplemented.length||market||(salesSource&&!manual.includes('salesValue'))"
        class="source-footer"
      >
        <button
          v-if="supplemented.length"
          type="button"
          class="source-summary"
          :aria-expanded="sourceDetails"
          @click="sourceDetails=!sourceDetails"
        >
          <i class="source-dot" />鸥鹭补充 · {{ supplemented.length }} 项
          <DeskIcon
            name="next"
            :size="13"
          />
        </button>
        <small v-if="salesSource&&!manual.includes('salesValue')">{{ salesSource }}</small>
        <button
          v-if="market"
          type="button"
          class="brief-link push"
          :aria-pressed="useOalur"
          @click="useOalur=!useOalur"
        >
          {{ useOalur?'鸥鹭 · 切回原采集':'核对鸥鹭数据' }}
        </button>
      </div>
      <div
        v-if="sourceDetails&&supplemented.length"
        class="source-dates"
      >
        <small
          v-for="key in supplemented"
          :key="key"
        >{{ metrics[key] }} · {{ marketDate(key) }}</small>
      </div>
    </section>
    <section class="brief-panel brief-basics">
      <button
        type="button"
        class="basics-toggle"
        :aria-expanded="basicsOpen"
        @click="basicsOpen=!basicsOpen"
      >
        <b>基础信息</b>
        <span class="basics-owner">负责人 · {{ draft.owner||'待填写' }}</span>
        <span>{{ draft.market||'未选站点' }}</span>
        <span class="push">{{ basicsOpen?'收起':editable?'编辑':'查看' }} <DeskIcon
          name="next"
          :size="14"
        /></span>
      </button>
      <fieldset
        v-if="basicsOpen"
        class="basic-fields"
        :disabled="busy||!editable"
      >
        <label>候选名称<textarea
          v-model.trim="draft.name"
          v-fit="draft.name"
          rows="1"
          maxlength="300"
        /></label>
        <label>负责人<input
          v-model.trim="draft.owner"
          maxlength="100"
        ></label>
        <label>目标站点<select
          v-model="draft.market"
          v-single-select
          :disabled="busy||!editable"
        >
          <option
            v-for="s in ['US','CA','MX','UK','DE','FR','IT','ES','JP','AU']"
            :key="s"
          >{{ s }}</option>
        </select></label>
      </fieldset>
    </section>
    <section
      v-if="rows(draft,'references').length"
      class="brief-panel ref-strip"
    >
      <h3>参考竞品 · {{ rows(draft,'references').length }}</h3>
      <div
        v-for="x in rows(draft,'references')"
        :key="String(x.id)"
        class="brief-line"
      >
        <span>{{ x.title }} · {{ x.price }} · 评分 {{ x.rating }} · 近月 {{ x.sales }}</span>
        <button
          v-if="editable"
          class="brief-link push"
          :disabled="busy"
          @click="draft.references=rows(draft,'references').filter(r=>r.id!==x.id)"
        >
          移除
        </button>
      </div>
    </section>
    <section class="brief-panel brief-plan">
      <div class="brief-line">
        <h3 v-if="!inline">
          选品与改款
        </h3>
        <div
          v-if="editable"
          class="brief-line push"
        >
          <small v-if="changed">{{ inline?'切款时自动保存':'保存后可分析' }}</small>
          <small v-else-if="inline&&codex?.status==='待领取'">复制领取指令，发给开发机上的 Codex</small>
          <button
            type="button"
            class="brief-assist"
            :disabled="busy||changed"
            @click="codex?.openCodex()"
          >
            <DeskIcon name="codex" /> Codex {{ codex?.status==='开始分析'?'选品助手':codex?.status||'选品助手' }}
          </button>
        </div>
      </div>
      <fieldset :disabled="busy||!editable">
        <CandidateNote
          v-for="note in visibleNotes"
          :key="workspace.version+note.key"
          :class="{'pick-notes':note.key==='conclusion'}"
          :title="note.title"
          :value="draft[note.key]||''"
          :origin="badge(note.key,draft[note.key])"
          :editable="editable"
          :disabled="busy"
          :limit="note.limit"
          :placeholder="editable?note.hint:'暂未填写'"
          @change="draft[note.key]=$event"
        />
      </fieldset>
    </section>
    <section class="brief-panel brief-basics brief-risk">
      <button
        class="basics-toggle"
        type="button"
        :aria-expanded="riskOpen"
        @click="riskOpen=!riskOpen"
      >
        <b>风险核查</b>
        <span :class="{warning:blocked.length||draft.simpleRisk==='BLOCKED'}">
          {{ blocked.length?blocked.length+' 项待处理':risks[String(draft.simpleRisk)] }}
        </span>
        <span class="push">{{ riskOpen?'收起':editable?'核查':'查看' }} <DeskIcon
          name="next"
          :size="14"
        /></span>
      </button>
      <fieldset
        v-show="riskOpen"
        class="risk-inputs"
        :disabled="busy||!editable"
      >
        <label>人工判断<select
          v-model="draft.simpleRisk"
          v-single-select
          :disabled="busy||!editable"
        >
          <option
            v-for="(name,key) in risks"
            :key="key"
            :value="key"
          >{{ name }}</option>
        </select></label>
        <CandidateNote
          :key="workspace.version"
          title="风险初判依据"
          :value="draft.simpleRiskNote||''"
          :origin="badge('simpleRiskNote',draft.simpleRiskNote)"
          :editable="editable"
          :disabled="busy"
          :limit="3900"
          :placeholder="editable?'写下核查依据，AI 建议需人工核实。':'暂无依据'"
          @change="draft.simpleRiskNote=$event"
        />
        <div
          v-for="(risk,index) in blocked"
          :key="String(risk.id||index)"
          class="open-risk"
        >
          <label>{{ riskNames[String(risk.type)]||'待核查风险' }}
            <select
              v-model="risk.conclusion"
              v-single-select
              :disabled="busy||!editable"
            >
              <option
                v-for="(name,key) in decisions"
                :key="key"
                :value="key"
              >{{ name }}</option>
            </select>
          </label>
          <label>核查及处理依据<textarea
            v-model="risk.reason"
            v-fit="risk.reason"
            rows="2"
          /></label>
          <template v-if="risk.conclusion==='LICENSED'">
            <label>授权截止日期<input
              v-model="risk.expires"
              type="date"
            ></label>
            <label>授权范围<input v-model="risk.licenseScope"></label>
          </template>
          <span v-if="risk.scope||risk.evidence">{{ [risk.scope,risk.evidence].filter(Boolean).join(' · ') }}</span>
        </div>
      </fieldset>
    </section>
    <MarketExtras
      v-if="referenceAsin&&!inline"
      :key="referenceAsin"
      :asin="referenceAsin"
      :product="market?.asin===referenceAsin?market:undefined"
      module="candidate"
      @updated="updatedMarket=$event"
      @evidence="marketProof=$event"
    />
    <CandidateAssistant
      v-if="editable"
      ref="codex"
      :market-proof="inline ? researchEvidence || '' : marketProof"
      :item="candidate"
      :document="draft"
      :revision="workspace.version"
      :file-ids="images"
      :readonly="busy||changed"
      @apply="apply"
    />
  </div>
</template>
<style scoped>
.brief { display:grid; gap:12px; grid-template-columns:minmax(0,1fr); color:#253b55; font-size:13px; line-height:1.55 }
.brief-panel { background:white; border:1px solid #e0e7ef; border-radius:12px; padding:16px 18px; min-width:0; overflow-wrap:anywhere }
.brief h3 { font-size:15px; font-weight:680; margin:0; color:#182d47 }
.brief small { font-size:12px; color:#65768c; font-weight:400 }
.brief-line { display:flex; align-items:center; flex-wrap:wrap; gap:8px }
.brief-line a,.brief button { display:inline-flex; align-items:center; justify-content:center; gap:4px; color:#2859b4; background:transparent; text-decoration:none; font:inherit; font-size:12px; font-weight:550; cursor:pointer; padding:5px 9px; border-radius:7px; border:1px solid transparent; min-height:30px; line-height:18px }
.brief button:not(:disabled):hover,.brief-line a:hover { color:#164dae; background:#eff5ff }
.brief button:disabled { opacity:.56; cursor:default }
.brief :is(button,textarea,input,a):focus-visible { outline:2px solid #87ace8; outline-offset:2px }
.brief .push { margin-left:auto }
.brief .brief-link { padding-inline:5px }
.brief button[aria-expanded] svg { transform:rotate(90deg) }
.brief button[aria-expanded=true] svg { transform:rotate(-90deg) }
.market-panel { padding-bottom:14px }
.brief-intro { display:grid; grid-template-columns:115px minmax(0,1fr); gap:20px; align-items:center }
.brief button.brief-photo { position:relative; width:100%; height:115px; padding:0; background:white; overflow:hidden; cursor:zoom-in; border:1px solid #e7edf3; border-radius:10px }
.brief-photo .idea-picture { width:100%; height:100%; background:white }
.brief-photo>span:last-child { position:absolute; bottom:4px; right:4px; padding:4px; border-radius:5px; color:#456080; background:#ffffffef; display:grid; box-shadow:0 1px 4px #2744661a }
.brief-market { display:grid; gap:10px; min-width:0 }
.brief-market a { padding:2px 4px; font-weight:500 }
.market-values { display:grid; grid-template-columns:repeat(4,minmax(0,1fr)) }
.market-values>div { display:grid; align-content:start; gap:2px; padding:0 14px; border-left:1px solid #e6ebf1; min-width:0 }
.market-values>div:first-child { padding-left:0; border:none; color:#12695e }
.market-values strong { font-size:18px; line-height:24px; font-weight:650; font-variant-numeric:tabular-nums }
.market-rank { display:flex; align-items:baseline; gap:12px; font-size:13px; line-height:20px }
.market-rank small { flex:none }
.brief button.manual-toggle,.brief button.brief-fill { background:#e9f0fe; color:#2059b8; padding-inline:9px }
.market-toolbar { margin:5px 0; min-height:30px }
.brief .market-review { border-top:1px solid #e2eaf3; margin-top:8px }
.market-panel em { display:inline-block; margin-left:4px; color:#077366; font-size:11px; font-style:normal; white-space:nowrap }
.market-title { display:flex; align-items:baseline; gap:5px 9px; flex-wrap:wrap; margin-right:auto }
.market-title small { font-size:11px; font-weight:400 }
.market-values small,.market-rank small { display:inline-flex; align-items:center; flex-wrap:wrap; gap:3px; line-height:18px }
.market-values small em,.market-rank small em { margin:0; color:#805511; font-size:10px; background:#fff1d6; padding:0 4px; border-radius:4px }
.source-dot { display:inline-block; width:6px; height:6px; flex:none; background:#159886; border-radius:50% }
.source-footer,.source-dates { display:flex; gap:4px 12px; align-items:center; flex-wrap:wrap; margin-top:7px; padding-top:6px; border-top:1px solid #e1e9f1 }
.source-footer small,.source-dates small { font-size:11px; line-height:17px }
.brief .source-footer button { font-size:12px; min-height:26px; padding:2px 0 }
.brief button.source-summary { color:#157469; gap:5px }
.source-dates { margin-top:4px; padding:6px 0 3px }
.market-rank>span { color:#314d69; overflow-wrap:anywhere }
.review-line { display:grid; grid-template-columns:64px minmax(0,1.2fr) minmax(0,1fr) 46px; align-items:center; gap:10px; padding:5px 0; border-bottom:1px solid #e7edf6; font-size:12px; line-height:1.5; font-variant-numeric:tabular-nums }
.review-line>:nth-child(4) { justify-self:center }
.metric-input { min-width:0 }
.brief .market-review .metric-input input { min-height:32px; padding:5px 8px; font-size:13px; line-height:20px; border-radius:6px; font-variant-numeric:tabular-nums }
.brief .market-review .metric-input input[aria-invalid=true] { border-color:#cb4444 }
.metric-input small { color:#b42318; display:block; margin-top:3px }
.manual-grid { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:10px 14px }
.brief .manual-grid .review-line { grid-template-columns:minmax(0,1fr); gap:4px; padding:0; border:0 }
.manual-grid .review-line:last-child { grid-column:1/-1 }
.review-line:last-child { border:none }
.review-labels { color:#65778e; background:#f6f8fc }
.brief .brief-basics { padding:0 }
.brief button.basics-toggle { width:100%; display:flex; justify-content:flex-start; padding:12px 18px; gap:16px; border-radius:12px; text-align:left; font-size:13px; color:#60728b; font-weight:450 }
.basics-toggle b { font-size:14px; color:#1e334f; white-space:nowrap }
.basics-toggle .basics-owner { text-overflow:ellipsis; white-space:nowrap; overflow:hidden }
.basics-toggle .push { display:flex; align-items:center; font-size:12px; color:#2059b8; flex:none; gap:4px }
.brief fieldset,.brief label,.ref-strip { display:grid; gap:13px; min-width:0 }
.brief fieldset { margin:0; border:0; padding:0 }
.brief label { gap:6px; align-content:start; font-weight:580; font-size:13px; color:#354b66 }
.brief fieldset.basic-fields { padding:0 18px 16px; grid-template-columns:2fr 1fr 1fr }
.brief fieldset.risk-inputs { grid-template-columns:minmax(180px,1fr) minmax(0,2fr) }
.brief-intro:not(:has(.brief-photo)) { grid-template-columns:minmax(0,1fr) }
.brief-plan>.brief-line { margin-bottom:10px }
.brief-plan .candidate-note+.candidate-note { border-top:1px solid #e9eef4; padding-top:10px }
.brief .risk-inputs { padding:0 18px 16px }
.open-risk { grid-column:1/-1; display:grid; grid-template-columns:inherit; gap:10px; padding-top:12px; border-top:1px solid #e6ebf1 }
.open-risk span { grid-column:1/-1; color:#556782 }
.warning { color:#a3500d }
.brief button.brief-assist { color:#4457be; border-color:#dfe3fc; background:#f3f5ff }
.brief input:not([type=checkbox]):not([type=radio]),.brief textarea,.brief select:not(.single-select-native),.brief :deep(.single-select-trigger) { width:100%; min-width:0; border:1px solid #d8e1ed; padding:8px 11px; border-radius:7px; min-height:38px; font:inherit; font-weight:400; color:#213553; line-height:1.6; background:white }
.brief :deep(.single-select-trigger) { justify-content:space-between }
.brief textarea { resize:none; overflow:hidden; field-sizing:content; white-space:pre-wrap; overflow-wrap:anywhere }
.brief textarea[rows="2"] { min-height:60px!important }
.brief textarea[rows="3"] { min-height:81px!important }
.brief input:disabled:not([type=checkbox]),.brief textarea:disabled,.brief select:disabled,.brief :deep(.single-select-trigger:disabled) { background:#f7f9fc; color:#425573; opacity:1 }
.ref-strip .brief-line>span { flex:1; min-width:0 }
@media(max-width:740px) {
  .brief-panel { padding:13px }
  .brief-intro { grid-template-columns:86px minmax(0,1fr); gap:11px; align-items:start }
  .brief button.brief-photo { height:86px }
  .market-values { grid-template-columns:1fr 1fr; gap:9px }
  .market-values>div { padding:0; border:none }
  .market-values strong { font-size:15px; line-height:20px }
  .brief fieldset.basic-fields,.brief fieldset.risk-inputs { grid-template-columns:minmax(0,1fr) }
  .brief button.basics-toggle { gap:9px; padding:12px }
  .review-line { grid-template-columns:54px minmax(0,1fr) minmax(0,1fr) 42px; gap:4px; padding-inline:0 }
}
@media(max-width:490px) {
  .brief-intro { grid-template-columns:75px minmax(0,1fr) }
  .brief button.brief-photo { height:75px }
  .brief-intro:has(.brief-photo) .brief-market { display:contents }
  .brief-intro:has(.brief-photo) .brief-market>.brief-line { grid-row:1; grid-column:2; align-content:center; gap:3px }
  .market-values,.market-rank { grid-column:1/-1 }
  .market-values { grid-template-columns:1.4fr .85fr 1fr 1fr; gap:4px }
  .market-values strong { font-size:14px }
  .market-rank { gap:7px }
  .brief button.brief-assist { font-size:12px }
}
.brief.one-page { gap:9px; container:brief / inline-size }
.one-page .brief-panel { padding:0; border:0 }
.one-page .brief-basics { border-block:1px solid #e9eef4; border-radius:0 }
.one-page .brief-basics+.brief-basics { border-top:0 }
.one-page .brief-plan { grid-row:auto; display:flex; flex-direction:column-reverse; gap:9px }
.one-page .brief-plan>.brief-line { margin:0 }
.one-page .brief-plan .brief-line.push { margin-left:0; width:100%; justify-content:space-between }
.one-page button.brief-assist { margin-left:auto; gap:6px }
.one-page button.basics-toggle { padding:6px 3px; gap:12px; border-radius:6px }
.one-page fieldset.basic-fields,.one-page fieldset.risk-inputs { padding:8px 2px 12px }
.one-page .market-panel { padding:10px 13px; border-radius:10px; background:#f5f8fc }
.one-page .brief-market { gap:10px }
.one-page .market-values { grid-template-columns:minmax(0,1.3fr) minmax(0,.85fr) minmax(0,1fr) minmax(0,1.15fr) }
.one-page .market-values>div { padding-inline:8px; align-content:space-between }
@supports (grid-template-rows:subgrid) {
  .one-page .market-values>div { grid-row:span 2; grid-template-rows:subgrid }
  .one-page .market-values small { align-self:start }
}
.one-page .market-values>div:last-child { padding-right:0 }
.one-page .market-values>div:first-child { padding-left:0 }
.one-page .market-values strong { font-size:15px; line-height:21px }
.one-page .brief-market h3 { font-size:14px; color:#253c59 }
.one-page .brief-market .brief-line { gap:6px }
.one-page .ref-strip { padding-block:8px }
@container brief (max-width:490px) {
  .one-page .review-line { grid-template-columns:54px minmax(0,1.3fr) minmax(0,1fr) 40px; padding-inline:0; gap:5px }
  .one-page .market-values>div { padding-inline:6px }
  .one-page .market-values strong { font-size:14px }
  .one-page .market-rank { gap:6px; font-size:12px }
  .one-page fieldset.basic-fields,.one-page fieldset.risk-inputs { grid-template-columns:minmax(0,1fr) }
}
@container brief (max-width:425px) {
  .one-page .market-values { grid-template-columns:1fr 1fr; gap:9px }
  .one-page .market-values>div { padding:0; border:0 }
  .market-title { display:grid; gap:0 }
  .brief .market-heading { row-gap:3px }
}
@container brief (max-width:350px) {
  .one-page .market-review>div:not(.manual-grid)>.review-line { grid-template-columns:50px minmax(0,1.3fr) minmax(0,1fr) 36px }
  .one-page .market-values { grid-template-columns:1fr 1fr; gap:9px }
  .one-page .market-values>div { padding:0; border:0 }
  .one-page fieldset.basic-fields,.one-page fieldset.risk-inputs { grid-template-columns:minmax(0,1fr) }
  .one-page .brief-market { display:grid }
}
</style>
