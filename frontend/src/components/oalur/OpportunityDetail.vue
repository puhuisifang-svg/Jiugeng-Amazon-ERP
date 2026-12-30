<script setup lang="ts">
import {computed,nextTick,onMounted,ref,watch} from 'vue'
import {useRoute,RouterLink} from 'vue-router'
import {market,num,time,usd,type Saved} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import CodexTasks from '../development/CodexTasks.vue'
import MarketTrial from './MarketTrial.vue'
import {calculate,checkReference,evidence,preset,type Cost} from './research'
import Icon from '../WatchScanIcon.vue'
import AuthenticatedCatalogImage from '../AuthenticatedCatalogImage.vue'
import {vSingleSelect} from '@/directives/singleSelect'
import OpportunityReference from './OpportunityReference.vue'
import type {MarketWordsSource} from './useMarketWords'
const {source}=defineProps<{source:MarketWordsSource}>()
const {can,types,words,result,resultKind,selected,matches,compared,destination,scale,list,report,choose,run,busy,error,note}=source
const emit=defineEmits<{top:[]}>()
const route=useRoute()
const pages={cost:'调整试算',product:'参考商品',ai:'AI 机会分析',source:'数据来源',judgment:'指标与试算'}
const page=ref<keyof typeof pages>()
const tasks=ref<InstanceType<typeof CodexTasks>>()
const blocking=computed(()=>busy.value||!!tasks.value?.busy)
defineExpose({blocking})
function showTask(visible:boolean){
 ai.value=visible
 nextTick(()=>emit('top'))
}
function open(target?:keyof typeof pages){
 page.value=target
 nextTick(()=>emit('top'))
}
const product=ref<OalurData>(),cost=ref<Cost>(preset()),draft=ref<Cost>({})
const ask=ref(''),ai=ref(false),linked=ref(''),include=ref(true)
const opinions=ref<Saved<{text:Record<string,string>;signature:string}>[]>([]),pending=ref<{key:string;signature:string;fields:Record<string,string>}>()
const goal=ref('综合判断'),promptOptions=['综合判断','为什么不追高增速','广告能花多少','还缺什么证据']
const labels:Record<string,string>={opportunity:'机会判断',direction:'改款方向',risk:'风险',verify:'验证计划'}
const trial=computed(()=>calculate(cost.value))
const referenceChanged=computed(()=>linked.value.trim().toUpperCase()!==(product.value?.asin||''))
const confirmReference=ref(false)
const weakMatch=computed(()=>!!product.value&&!!selected.value&&resultKind.value!=='REVERSE'&&checkReference(selected.value.term,product.value.title))
watch([product,selected,linked],()=>{confirmReference.value=false},{flush:'sync'})
const proof=computed(()=>evidence(include.value?product.value:undefined,include.value?cost.value:undefined,[],selected.value))
const comparison=computed(()=>words.value.filter(t=>t.term!==selected.value?.term).slice(0,5))
const inputs=computed(()=>({opportunity:'',direction:'',risk:'',verify:'',evidence:JSON.stringify({目标:goal.value,补充问题:ask.value,统计口径:types[resultKind.value],采集:result.value?.observedAt,资料:JSON.parse(proof.value||'{}'),同批对照:comparison.value})}))
const key=computed(()=>[result.value?.subjectId,product.value?.asin,selected.value?.term].filter(Boolean).join('/').slice(0,150))
const opinion=computed(()=>opinions.value.find(x=>x.key===key.value)?.data)
const signature=computed(()=>JSON.stringify([inputs.value.evidence,result.value?.revision]))
const advice=computed(()=>{
 const t=selected.value,d=trial.value
 if(!t)return []
 const coverage=t.topConvertRatio
 return [
  ['需求',t.searches==null?'缺少同周期搜索量，先精准查词。':(t.period||'本期')+' 搜索 '+num(t.searches)+' 次，环比 '+num(t.searchesRatio,'%')+'。增长不代表成交。'],
  ['竞争',coverage==null?'缺少头部集中度，请核实前三商品的点击和转化份额。':'前三转化份额 '+num(coverage,'%')+'，其余商品合计 '+num(100-coverage,'%')+'。需验证差异化空间。'],
  ['成本',d?(d.met?'达到目标，':'未达到目标，')+(d.adTarget<0?'即使不投广告也需先降本。':'广告费率上限 '+num(d.adTarget,'%')+'。'):'补齐成本再评估。CPC 需结合实际转化率，不能直接当作单件广告费。'],
  ['下一步',!product.value?'关联一款参考 ASIN，复核价格、履约费与评论。':!d?'请确认采购、包装、头程与广告假设。':d.met&&d.down>0?'小批打样，优先验证负评中的使用场景。':'先核对降价压力和采购上限，再决定是否打样。']
 ]
})
const validResult=computed(()=>result.value?.subjectId&&['HIT','UPDATED'].includes(result.value.state))
const correct=computed(()=>validResult.value&&opinion.value?.signature===signature.value)
watch(result,()=>{ai.value=false;open()})
const summary=computed(()=>opinion.value?.text.opportunity||Object.values(opinion.value?.text??{})[0])
const focus=computed(()=>selected.value?.searches??selected.value?.searchVolume??selected.value?.count)
const cycle=computed(()=>selected.value?.period||selected.value?.reported)
const bars=computed(()=>[
 {label:'点击份额',value:selected.value?.topClickRatio},
 {label:'转化份额',value:selected.value?.topConvertRatio},
])
const fields=computed(()=>[
 {label:cycle.value?.length===10?'周搜索量':cycle.value?.length===7?'月搜索量':'搜索量',value:num(focus.value)},
 {label:'购买率',value:num(selected.value?.purchaseRatio,'%'),hint:selected.value?.purchaseRatio==null?'暂无数据':'搜索后购买'},
 {label:'点击成本',value:usd(selected.value?.cpcPrice??selected.value?.cpc),hint:'CPC · 美元'},
 {label:'机会指数',value:num(selected.value?.oppIndex),hint:'鸥鹭指标'},
])
// A local group can acquire a subjectId when saved. Keep the draft but always
// check the server revision and evidence signature before reusing advice.
const memoKey=computed(()=>JSON.stringify([resultKind.value,compared.value,selected.value?.term,selected.value?.period]))
type Context={product:OalurData|undefined;linked:string;cost:Cost;goal:string;ask:string;include:boolean;pending:typeof pending.value}
const contexts=new Map<string,Context>()
const plans=ref<Saved<{cost:Cost}>[]>()
let loadPlans:Promise<Saved<{cost:Cost}>[]>|undefined
function fetchPlans(){
 if(plans.value)return Promise.resolve(plans.value)
 return loadPlans??=market.mine<{cost:Cost}>('CALC').then(data=>plans.value=data).finally(()=>{loadPlans=undefined})
}
function applyReference(p:OalurData|undefined,confirmed=false,message=''){
 product.value=p;linked.value=p?.asin??'';confirmReference.value=confirmed;include.value=true
 cost.value=plans.value?.find(row=>row.key===p?.asin)?.data.cost??preset(p)
 if(message)note.value=message
}
function link(p:OalurData|undefined,confirmed:boolean,message:string){
 void run(async()=>{
  if(p)await fetchPlans()
  applyReference(p,confirmed,message)
  open()
 })
}
let epoch=0,restoring=false
watch(memoKey,async(id,old)=>{
 if(old)contexts.set(old,{product:product.value,linked:linked.value,cost:cost.value,goal:goal.value,ask:ask.value,include:include.value,pending:pending.value})
 const turn=++epoch
 const prior=contexts.get(id)
 if(!restoring){ai.value=false;open()}
 goal.value=prior?.goal??'综合判断';ask.value=prior?.ask??'';pending.value=prior?.pending
 product.value=prior?.product;linked.value=prior?.linked??'';cost.value=prior?.cost??preset();include.value=prior?.include??true
 confirmReference.value=false
 if(restoring||prior||(!selected.value&&route.query.term))return
 const reverse=resultKind.value==='REVERSE'
 const fromRoute=String(route.query.term??'').trim().toLowerCase()===(selected.value?.term.toLowerCase()??'')&&resultKind.value!=='SAVED'
 const requested=reverse&&selected.value?matches.value[selected.value.term]?.[0]:fromRoute?String(route.query.product??'').toUpperCase():''
 if(!requested||!/^[A-Z0-9]{10}$/.test(requested))return
 linked.value=requested
 try{
  const [r]=await Promise.all([reverse?result.value:market.query({module:'opportunity',kind:'MARKET',asin:requested},true),fetchPlans()])
  if(turn!==epoch||linked.value!==requested||page.value||ai.value)return
  if(r?.product)applyReference(r.product)
  else note.value='没有找到对应的本地商品，请重新选择或解除关联'
 }catch{if(turn===epoch)note.value='参考商品未能自动关联，仍可手动选择'}
},{immediate:true})
function editCost(){draft.value={...cost.value};open('cost')}
function quote(){
 const {price,fba,commission}=preset(product.value)
 draft.value={...draft.value,price:price??'',fba:fba??'',commission:commission??''}
}
function saveCost(persist:boolean){
 void run(async()=>{
  if(persist&&product.value&&can.value){
   const a=product.value.asin,old=(await market.mine<Record<string,unknown>>('CALC')).find(s=>s.key===a)
   await market.save('CALC',a,{...old?.data,cost:draft.value,include:true})
   plans.value=[{key:a,data:{cost:draft.value},at:new Date().toISOString()},...(plans.value??[]).filter(row=>row.key!==a)]
   note.value='已按 ASIN 保存我的试算'
  }
  cost.value=draft.value
  open()
 })
}
function restoreEvidence(raw:string){
 let snapshot
 try{snapshot=JSON.parse(raw)}catch{error.value='无法读取本次分析条件';return}
 const evidence=snapshot?.资料
 const original=words.value.find(t=>t.term===evidence?.term?.term&&t.period===evidence.term.period)
 if(!original||!evidence?.term){error.value='本次查词结果已变化，请重新选择。';ai.value=false;return}
 restoring=true
 choose(original)
 nextTick(()=>{
 restoring=false
 include.value=!!(evidence.product||evidence.assumptions)
 product.value=evidence.product
 linked.value=product.value?.asin??''
 cost.value=evidence.assumptions??preset(product.value)
 goal.value=snapshot.目标??'综合判断';ask.value=snapshot.补充问题??''
 })
}
function adopt(fields:Record<string,string>){
 pending.value={key:key.value,signature:signature.value,fields};ai.value=false;open()
 retryOpinion()
}
function retryOpinion(){
 const draft=pending.value
 if(!draft)return
 void run(async()=>{
  if(draft.key!==key.value||draft.signature!==signature.value||referenceChanged.value)throw new Error('参考资料已修改，不能将旧建议保存到当前分析。')
  const row={text:{...opinion.value?.signature===draft.signature?opinion.value.text:{},...draft.fields},signature:draft.signature}
  await market.save('OPINION',draft.key,row)
  opinions.value=[{key:draft.key,data:row,at:new Date().toISOString()},...opinions.value.filter(x=>x.key!==draft.key)]
  if(pending.value===draft){pending.value=undefined;note.value='已保存采纳的建议，仅本人可见'}
 })
}
onMounted(()=>{
 void market.mine<{text:Record<string,string>;signature:string}>('OPINION').then(rows=>{opinions.value=rows}).catch(e=>{error.value=syncError(e)})
})
</script>
<template>
  <section
    v-if="ai&&validResult&&result?.subjectId"
    class="op-box op-page"
  >
    <div class="op-row op-back">
      <h3>AI 机会分析</h3><small class="fill">{{ selected?.term }}</small>
      <button
        :disabled="blocking"
        @click="showTask(false)"
      >
        <Icon name="back" />返回
      </button>
    </div>
    <label
      v-if="weakMatch"
      class="op-row warn"
    >
      <input
        v-model="confirmReference"
        type="checkbox"
      >标题与关键词匹配较弱。已核对为同类商品，可纳入分析。
    </label>
    <CodexTasks
      ref="tasks"
      embedded
      :project-id="'opportunity:'+result.subjectId"
      style-id=""
      kind="analysis"
      :revision="result.revision"
      :values="inputs"
      :labels="labels"
      :file-ids="[]"
      :readonly="!can||referenceChanged||(weakMatch&&!confirmReference)"
      @restore-evidence="restoreEvidence"
      @apply="adopt"
    />
  </section>
  <section
    v-else-if="page"
    class="op-box op-page"
  >
    <div class="op-row op-back">
      <h3>{{ pages[page] }}</h3><small class="fill">{{ selected?.term }}</small>
      <button
        :disabled="busy"
        @click="open()"
      >
        <Icon name="back" />返回
      </button>
    </div>
    <template v-if="page==='source'&&selected">
      <div class="op-surface op-stack">
        <div class="op-row spread">
          <small>来源</small><b>鸥鹭 · 美国站 · {{ types[resultKind]||'收藏时快照' }}</b>
        </div>
        <div class="op-row spread">
          <small>统计周期</small><b>{{ selected.period||'接口周期未标明' }}</b>
        </div>
        <div
          v-if="selected.reported"
          class="op-row spread"
        >
          <small>接口标注时间</small><b>{{ selected.reported }}</b>
        </div>
        <div class="op-row spread">
          <small>采集时间</small><b>{{ time(result?.observedAt) }}</b>
        </div>
        <p class="og-txt">
          {{ report }}
        </p>
      </div>
      <p v-if="scale!=null&&list.length>1">
        本词搜索量为当前列表最大值的 {{ num(scale,'%') }}，仅比较本批同口径数据。
      </p>
      <p v-if="compared.length">
        覆盖 {{ matches[selected.term]?.join('、') }}。同词指标取首个命中商品，排名不能跨商品相加。流量词不代表商品成交。
      </p>
      <h4>指标说明</h4>
      <p>搜索量反映关键词需求，不等于商品销量。前三份额越高，点击或转化越集中在少数商品。</p>
      <p>机会指数沿用鸥鹭口径。缺失值显示为「—」。</p>
    </template>
    <OpportunityReference
      v-else-if="page==='product'"
      :key="memoKey"
      :term="selected?.term||''"
      :busy="busy"
      :current="linked"
      @link="link"
    />
    <template v-else-if="page==='cost'">
      <MarketTrial
        v-model="draft"
        grouped
        review
      >
        <button
          v-if="product"
          :disabled="busy"
          @click="quote"
        >
          带入参考价与费用
        </button>
      </MarketTrial>
      <div class="op-row op-bottom">
        <button
          :disabled="busy"
          class="end"
          @click="open()"
        >
          取消
        </button>
        <button
          :disabled="busy"
          :class="{'op-primary':!product||!can}"
          @click="saveCost(false)"
        >
          仅用于本次
        </button>
        <button
          v-if="product&&can"
          :disabled="busy"
          class="op-primary"
          @click="saveCost(true)"
        >
          保存我的试算
        </button>
      </div>
    </template>
    <template v-else-if="page==='judgment'">
      <small>依据本次市场指标与成本假设计算</small>
      <div
        v-for="[label,body] in advice"
        :key="label"
        class="op-surface op-stack"
      >
        <b>{{ label }}</b>{{ body }}
      </div>
      <div class="op-row">
        <button @click="editCost">
          调整试算
        </button>
        <button
          class="op-purple end"
          @click="open('ai')"
        >
          <Icon name="ai" /> AI 机会分析
        </button>
      </div>
    </template>
    <template v-else>
      <section
        v-if="opinion||pending"
        class="op-stack"
      >
        <b class="op-violet">{{ pending?'采纳内容待保存':'已采纳建议 · 仅本人可见' }}</b>
        <span
          v-if="opinion&&!correct"
          class="warn"
        >历史资料或假设已变化，建议重新分析</span>
        <div
          v-for="(value,k) in pending?.fields||opinion?.text"
          :key="k"
          class="op-surface op-stack"
        >
          <b>{{ labels[k] }}</b><p class="og-txt">
            {{ value }}
          </p>
        </div>
        <button
          v-if="pending&&can"
          :disabled="busy"
          @click="retryOpinion"
        >
          重试保存
        </button>
      </section>
      <div class="op-surface op-stack">
        <div class="op-row spread">
          <b>本次分析</b><span>鸥鹭 · 美国站 · {{ cycle||types[resultKind]||'收藏时快照' }}</span>
        </div>
        <span>同批对照（{{ comparison.length }}） {{ comparison.map(t=>t.term).join('、')||'无' }}</span>
        <label class="op-row"><input
          v-model="include"
          type="checkbox"
        >附带{{ product?'参考商品 '+product.asin+' 与':'' }}个人试算</label>
        <small v-if="include">{{ product?.title||'未关联商品' }} · {{ trial?'含成本试算':'成本未齐，不能判断利润' }}</small>
        <details>
          <summary>核对本次分析资料</summary><p class="og-txt">
            {{ inputs.evidence }}
          </p>
        </details>
      </div>
      <label class="op-stack">希望解决什么问题
        <select
          v-model="goal"
          v-single-select
          aria-label="分析目标"
        >
          <option
            v-for="g in promptOptions"
            :key="g"
            :value="g"
          >{{ g }}</option>
        </select>
      </label>
      <label class="op-stack">补充问题（选填）<textarea
        v-model="ask"
        maxlength="400"
        rows="3"
        placeholder="还想核实什么？"
      /></label>
      <label
        v-if="weakMatch"
        class="op-row warn"
      >
        <input
          v-model="confirmReference"
          type="checkbox"
        >标题与关键词匹配较弱。已核对为同类商品，可纳入分析。
      </label>
      <div
        v-if="referenceChanged||weakMatch"
        class="op-row"
      >
        <span class="warn">{{ referenceChanged?'输入的 ASIN 尚未关联，请核对。':'若用途不同，请更换或解除关联。' }}</span>
        <button @click="open('product')">
          选择参考商品
        </button>
      </div>
      <div class="op-row spread">
        <small>由配对的 Codex 领取，人工逐项核对后采纳</small>
        <button
          v-if="can&&validResult"
          class="op-primary"
          :disabled="busy||referenceChanged||(weakMatch&&!confirmReference)"
          @click="showTask(true)"
        >
          打开 Codex 分析
        </button>
        <span v-else-if="!can">需要选品写入权限才能提交。</span>
        <RouterLink
          v-else-if="resultKind==='SAVED'"
          :to="{path:'/selection/opportunity',query:destination}"
        >
          先精准查词 →
        </RouterLink>
        <span v-else>需要有效的查词结果。请通过“按需查询”补查或保存查询组。</span>
      </div>
    </template>
  </section>
  <div
    v-else
    class="op-detail"
    aria-live="polite"
  >
    <article
      v-if="selected"
      class="op-box op-market"
    >
      <div class="op-row spread">
        <div class="fill">
          <h2>{{ selected.term }}</h2>
          <div class="op-row">
            <small>{{ cycle||'接口周期未标明' }} · 搜索排名 {{ selected.searchesRank==null?'—':'#'+num(selected.searchesRank) }}</small>
            <button
              class="op-plain op-small"
              @click="open('source')"
            >
              鸥鹭数据 <Icon name="next" />
            </button>
          </div>
        </div>
        <button
          class="op-find"
          @click="open('product')"
        >
          <Icon name="search" />找参考商品
        </button>
      </div>
      <small v-if="selected.period&&selected.reported&&selected.reported!==selected.period">接口标注时间 {{ selected.reported }}</small>
      <div
        v-if="['REVERSE','SAVED'].includes(resultKind)"
        class="op-row"
      >
        <small v-if="resultKind==='REVERSE'">日均 {{ num(selected.avgDaily) }} · 自然 / 广告位 {{ num(selected.organic) }} / {{ num(selected.sponsored) }} · 覆盖商品 {{ matches[selected.term]?.length }} / {{ compared.length }}</small>
        <small v-else>收藏时快照</small>
        <RouterLink :to="{path:'/selection/opportunity',query:destination}">
          先精准查词 →
        </RouterLink>
      </div>
      <div
        v-if="result&&(!validResult||result.note?.includes('待补查'))"
        class="op-notice"
      >
        {{ result.note||'当前为历史资料，请核对数据时效。' }}
      </div>
      <div class="op-metrics">
        <div
          v-for="(m,i) in fields"
          :key="m.label"
        >
          <small>{{ m.label }}</small><strong>{{ m.value }}</strong>
          <small v-if="i===0">环比 <b :class="{'good':(selected.searchesRatio??0)>0,'warn':(selected.searchesRatio??0)<0}">{{ (selected.searchesRatio??0)>0?'↑ ':(selected.searchesRatio??0)<0?'↓ ':'' }}{{ num(selected.searchesRatio==null?null:Math.abs(selected.searchesRatio),'%') }}</b></small>
          <small v-else>{{ m.hint }}</small>
        </div>
      </div>
      <div class="op-bars">
        <div class="op-row spread">
          <h4>头部商品集中度</h4><small><i class="op-dot" />前三商品 <i class="op-dot rest" />其他商品</small>
        </div>
        <div
          v-for="b in bars"
          :key="b.label"
          class="op-barline"
        >
          <small>{{ b.label }}</small>
          <span
            v-if="b.value!=null"
            class="op-meter"
          ><i :style="{width:Math.max(0,Math.min(100,b.value))+'%'}" /></span>
          <small v-else>暂无数据</small><b>{{ num(b.value,'%') }}</b>
        </div>
      </div>
    </article>
    <article class="op-box op-analysis">
      <div class="op-row spread">
        <h3>单件试算</h3>
        <button
          class="op-soft"
          @click="editCost"
        >
          <svg
            width="15"
            height="15"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            aria-hidden="true"
          ><path d="M4 2h16v20H4ZM8 7h8M8 12h1m3 0h1m3 0h1M8 17h1m3 0h1m3 0h1" /></svg>{{ trial?'调整试算':'补充成本' }}
        </button>
      </div>
      <div
        v-if="product"
        class="op-row op-product"
      >
        <AuthenticatedCatalogImage
          :image-url="product.imageUrl"
          :alt="product.asin"
        />
        <div class="fill">
          <b>{{ product.title||'缺少商品标题，请先核对用途' }}</b>
          <div class="op-row">
            <small>{{ product.asin }}</small>
            <button
              class="op-link op-small"
              @click="open('product')"
            >
              更换
            </button>
            <RouterLink :to="{path:'/selection/search',query:{asin:product.asin}}">
              查商品 →
            </RouterLink>
          </div>
          <small>参考价 {{ usd(product.price) }} · FBA {{ usd(product.fbaFee) }} · 佣金 {{ usd(product.commission) }} <span
            v-if="product.stale?.length"
            class="warn"
          >· 含过期字段</span></small>
          <p
            v-if="weakMatch&&!confirmReference"
            class="warn"
          >
            标题与关键词匹配较弱，提交分析前需核对。
          </p>
        </div>
      </div>
      <div
        v-else
        class="op-row op-empty-ref"
      >
        <div class="fill">
          <b>{{ linked?linked+' 尚未关联':'尚未关联参考商品' }}</b>
          <p>选择相近商品，带入售价和履约费用。</p>
        </div>
        <button
          class="op-soft"
          @click="open('product')"
        >
          选择参考商品
        </button>
      </div>
      <div class="op-row op-costsum">
        <template v-if="trial">
          <span>单件贡献 <strong>{{ usd(trial.profit) }}</strong></span>
          <span>贡献率 <strong :class="trial.met?'good':'warn'">{{ num(trial.margin,'%') }}</strong></span>
          <small>目标 {{ cost.target }}%</small><b
            class="op-status"
            :class="trial.met?'good':'warn'"
          >{{ trial.met?'达标 · 可验证':'未达标 · 需降本' }}</b>
        </template>
        <template v-else>
          <b class="warn">待补成本</b><small>未填项不按 0 计算</small>
        </template>
        <button
          v-if="selected"
          class="op-link op-small end"
          @click="open('judgment')"
        >
          指标与试算 <Icon name="next" />
        </button>
      </div>
    </article>
    <section
      v-if="selected"
      class="op-box op-row op-assistant"
    >
      <div class="fill">
        <div class="op-row">
          <b class="op-badge"><Icon name="ai" />{{ opinion||pending?'AI 建议':'Codex 机会分析' }}</b>
          <b v-if="pending">待重试保存</b>
          <b v-else-if="opinion">{{ correct?'已采纳 '+Object.keys(opinion.text).length+' 项':'历史建议 · 条件已变化' }}</b>
        </div>
        <p v-if="pending">
          选中的建议尚未保存，请核对后重试。
        </p>
        <p
          v-else-if="opinion&&correct"
          class="op-excerpt"
        >
          {{ summary }}
        </p>
        <p v-else>
          结合对照词与试算，判断是否值得做、怎么改、先验证什么。
        </p>
      </div>
      <button
        class="op-purple"
        :disabled="busy"
        @click="open('ai')"
      >
        {{ opinion||pending?'查看建议':'开始分析' }}<Icon name="next" />
      </button>
    </section>
  </div>
</template>
