<script setup lang="ts">
import {computed,ref,useSlots,watch} from 'vue'
import {RouterLink} from 'vue-router'
import {market,receipt,time,usd,type Review} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import {session} from '@/state/session'
import MarketTrial from './MarketTrial.vue'
import {calculate,evidence,preset,type Cost} from './research'
import '@/styles/oalurResearch.css'
const props=defineProps<{asin:string;product?:OalurData|undefined;module:string;origin?:'转入快照'|'本地数据池';initial?:boolean}>()
const emit=defineEmits<{evidence:[data:string];updated:[product:OalurData];navigate:[]}>()
const can=computed(()=>session.canAccess(['selection.write','selection.read']))
const current=ref<OalurData>(),cost=ref<Cost>({}),selected=ref<Review[]>([]),reviews=ref<Review[]>([])
const display:Record<string,string>={price:'售价',rating:'评分',ratingCount:'评分数',reviewCount:'评论数',subBsr:'小类排名',bsr:'大类排名',growth:'销量增速',last1:'近1天销量',sales30:'近30天销量',daily:'日趋势',monthly:'月趋势',keywords:'反查关键词',availability:'在售状态',dimensions:'尺寸',weight:'重量',brand:'品牌',title:'标题',imageUrl:'主图',commission:'佣金',fbaFee:'履约费',parent:'父 ASIN',historicMonth:'参考月份',revenue:'销售额',listedAt:'上架日期',purchases:'购买标识',sellerCount:'卖家数',variants:'变体数',bullets:'五点描述'}
const data=computed(()=>current.value??props.product)
watch(()=>props.product,()=>{current.value=undefined})
const busy=ref(false),message=ref(''),tab=ref('试算'),opened=ref(!!props.initial),loaded=ref(false)
const desk=!!useSlots().overview
const tabs=['试算','评论样本','数据来源'] as const
async function selectTool(key:string){
 if(busy.value)return
 emit('navigate')
 opened.value=key!=='概览'
 if(!opened.value)return
 tab.value=key
 await init()
 if(key==='评论样本'&&opened.value&&tab.value===key&&loaded.value)loadReviews()
}
const parent=ref(false),stars=ref(0),filter=ref(''),page=ref(1),includeCost=ref(false)
const visible=computed(()=>reviews.value.filter(r=>(!stars.value||r.star<=stars.value)&&(r.title+' '+r.content).toLowerCase().includes(filter.value.trim().toLowerCase())))
const low=computed(()=>reviews.value.filter(r=>r.star<=3).length)
const baseline=computed(()=>calculate(cost.value))
const atMarket=computed(()=>data.value?.price!=null?calculate({...cost.value,price:data.value.price}):undefined)
const includeWords=ref(true),includeReviews=ref(true)
const proof=computed(()=>{
 const p=data.value
 const source=p&&!includeWords.value?{...p,keywords:[]}:p
 return evidence(source,includeCost.value?cost.value:undefined,includeReviews.value?selected.value:[],undefined,current.value?'本地数据池':props.origin)
})
watch(proof,s=>emit('evidence',s),{immediate:true})
let version=0
async function run(fn:(v:number)=>Promise<void>){
 if(busy.value)return
 const v=version;busy.value=true;message.value=''
 try{await fn(v)}catch(e){if(v===version)message.value=syncError(e)}finally{if(v===version)busy.value=false}
}
async function init(){
 if(!opened.value||loaded.value)return
 await run(async v=>{
  const list=await market.mine<{cost:Cost;selected?:Review[];include?:boolean}>('CALC')
  if(v!==version)return
  const saved=list.find(x=>x.key===props.asin)?.data
  cost.value=saved?.cost??preset(data.value)
  selected.value=saved?.selected??[]
  includeCost.value=saved?.include??false;loaded.value=true
 })
}
watch(()=>props.asin,()=>{version++;busy.value=false;loaded.value=false;current.value=undefined;cost.value=preset(props.product);selected.value=[];reviews.value=[];page.value=1;message.value='';includeCost.value=false;void init()},{immediate:true})
function save(){
 void run(async v=>{
  await market.save('CALC',props.asin,{cost:cost.value,selected:selected.value.map(r=>({...r,content:r.content.slice(0,500)})),include:includeCost.value})
  if(v===version)message.value='已保存到我的试算，可在候选池、机会分析和新品开发中按 ASIN 复用'
 })
}
function loadReviews(remote=false,n=1){
 void run(async v=>{
  const a=props.asin,group=parent.value
  const result=remote?await market.query<Review>({module:props.module,asin:a,kind:'REVIEWS',page:n,parent:group}):null
  const items=await market.reviews(a,group)
  if(v!==version)return
  reviews.value=items.map(x=>({...x,scope:group?'父体':'子体'}));page.value=n;message.value=result?receipt(result):'仅查看本地已保存样本'
 })
}
function supplement(kind:string){
 void run(async v=>{
  const r=await market.query({module:props.module,asin:props.asin,kind})
  if(v!==version)return
  if(r.product){current.value=r.product;emit('updated',r.product)}
  message.value=receipt(r)
 })
}
function pick(r:Review){
 if(selected.value.some(x=>x.id===r.id))selected.value=selected.value.filter(x=>x.id!==r.id)
 else if(selected.value.length<5)selected.value.push(r)
}
function reference(){
 const next=preset(data.value)
 for(const k of ['price','fba','commission'] as const)if(next[k]!==''&&next[k]!=null)cost.value[k]=next[k]
}
</script>
<template>
  <div :class="desk?'research-desk':'og-panel'">
    <nav
      v-if="desk"
      class="research-nav"
      aria-label="选品研究"
    >
      <button
        type="button"
        :aria-pressed="!opened"
        :disabled="busy"
        @click="selectTool('概览')"
      >
        销量与关键词
      </button>
      <button
        v-for="key in tabs"
        :key="key"
        type="button"
        :aria-pressed="opened&&tab===key"
        :disabled="busy"
        @click="selectTool(key)"
      >
        {{ key==='试算'?'成本试算':key }}
      </button>
      <RouterLink :to="{path:'/selection/keywords',query:{asin}}">
        反查关键词 ↗
      </RouterLink>
    </nav>
    <div
      v-if="desk"
      v-show="!opened"
    >
      <slot name="overview" />
    </div>
    <div
      v-else
      class="og-line"
    >
      <button
        class="og-link"
        :aria-expanded="opened"
        @click="opened=!opened;init()"
      >
        {{ opened?'▾':'▸' }} 鸥鹭 · 成本与评论证据
      </button><span class="og-pill">US · {{ asin }}</span>
      <small v-if="data">参考价 {{ usd(data.price) }} · FBA {{ usd(data.fbaFee) }} · 佣金 {{ usd(data.commission) }}</small>
      <RouterLink
        class="og-end"
        :to="{path:'/selection/keywords',query:{asin}}"
      >
        反查关键词
      </RouterLink>
    </div>
    <div
      v-if="opened"
      class="research-body"
      :class="{'og-panel':desk}"
    >
      <div
        v-if="desk"
        class="research-reference"
      >
        <b>US · {{ asin }}</b>
        <span v-if="data">参考价 <b>{{ usd(data.price) }}</b></span>
        <span v-if="data">FBA <b>{{ usd(data.fbaFee) }}</b></span>
        <span v-if="data">佣金 <b>{{ usd(data.commission) }}</b></span>
      </div>
      <div class="og-line research-actions">
        <button
          v-for="key in desk ? [] : tabs"
          :key="key"
          :class="{'og-on':tab===key}"
          :disabled="busy"
          @click="tab=key;if(key==='评论样本')loadReviews()"
        >
          {{ key }}
        </button>
        <strong v-if="desk">{{ tab==='试算'?'单件贡献试算':tab }}</strong>
        <button
          v-if="can"
          class="og-end research-save"
          :disabled="busy||!loaded"
          @click="save"
        >
          {{ desk?'保存试算与选样':'保存我的试算与选样' }}
        </button>
        <button
          v-if="!loaded&&!busy"
          @click="desk?selectTool(tab):init()"
        >
          重读试算
        </button>
      </div>
      <small
        v-if="data?.stale?.length"
        class="og-warn"
      >包含过期或上次未返回的字段，使用前请核对来源。</small>
      <div
        v-if="message||busy"
        role="status"
        class="og-band"
      >
        {{ busy?'正在读取…':message }}
      </div>
      <div
        v-if="module==='candidate'||module==='development'"
        class="og-line analysis-sources"
      >
        <b>AI 分析资料</b>
        <label v-if="data?.keywords?.length"><input
          v-model="includeWords"
          type="checkbox"
        > 反查词（前 {{ Math.min(12,data.keywords.length) }} 条）</label>
        <label v-if="selected.length"><input
          v-model="includeReviews"
          type="checkbox"
        > 已选评论 {{ selected.length }} 条</label>
        <label><input
          v-model="includeCost"
          type="checkbox"
        > 成本假设与试算</label>
        <small>{{ desk?'提交前可核对，人工结论不会被覆盖。':'提交前可核对，AI 不会自动改写人工结论' }}</small>
      </div>
      <template v-if="tab==='试算'">
        <template v-if="!desk||loaded">
          <MarketTrial
            v-model="cost"
            :grouped="desk"
          >
            <button
              v-if="data"
              :disabled="busy"
              @click="reference"
            >
              采用参考价与费用
            </button>
          </MarketTrial>
          <p v-if="atMarket&&baseline">
            按当前参考售价试算 {{ usd(atMarket.profit) }} / 件，较目标售价差 {{ usd(atMarket.profit-baseline.profit) }} / 件。
          </p>
          <label v-if="module!=='candidate'&&module!=='development'"><input
            v-model="includeCost"
            type="checkbox"
          > 将试算假设纳入本次分析资料</label>
        </template>
      </template>
      <template v-else-if="tab==='评论样本'">
        <div class="og-line">
          <select
            v-model="parent"
            aria-label="样本范围"
            :disabled="busy"
            @change="reviews=[];loadReviews()"
          >
            <option :value="false">
              当前 ASIN
            </option><option :value="true">
              含父体变体
            </option>
          </select>
          <select
            v-model="stars"
            aria-label="筛选评论星级"
          >
            <option :value="0">
              全部星级
            </option><option :value="3">
              ≤ 3 星
            </option><option :value="2">
              ≤ 2 星
            </option>
          </select>
          <input
            v-model="filter"
            aria-label="搜索评论样本"
            placeholder="查找样本中的问题"
          >
          <button
            v-if="can"
            :disabled="busy"
            @click="loadReviews(true)"
          >
            按需查询首页
          </button><button
            v-if="can"
            :disabled="busy||page>=100"
            @click="loadReviews(true,page+1)"
          >
            查询第 {{ page+1 }} 页
          </button>
        </div>
        <small>本地 {{ reviews.length }} 条，≤ 3 星 {{ low }} 条。样本不能代表全量评价。每次查一页，过期或缺失时可能计费。</small>
        <div class="og-samples">
          <label
            v-for="r in visible"
            :key="r.id"
          ><input
            type="checkbox"
            :checked="selected.some(x=>x.id===r.id)"
            :disabled="selected.length>=5&&!selected.some(x=>x.id===r.id)"
            @change="pick(r)"
          > <b>{{ r.star }} 星 · {{ r.title }}</b> <small>{{ r.asin }} · {{ r.helpful }} 人觉得有用</small><p>{{ r.content }}</p></label>
          <small v-if="!visible.length">暂无符合条件的本地样本</small>
        </div>
        <div class="og-line">
          已选 {{ selected.length }} / 5 条用于分析 <button
            v-for="r in selected"
            :key="r.id"
            @click="pick(r)"
          >
            {{ r.star }} 星 · {{ (r.title||r.content).slice(0,16) }} ×
          </button>
        </div>
      </template>
      <template v-else>
        <div
          v-if="can"
          class="og-line"
        >
          <button
            v-for="(label,k) in {MARKET:'详情',FEES:'费用',MONTHLY:'月销量',DAILY:'近 1 天',REVERSE:'反查词',ARCHIVE:'上月基础资料'}"
            :key="k"
            :disabled="busy"
            @click="supplement(k)"
          >
            查{{ label }}
          </button>
        </div>
        <small>有效期内复用，缺失或过期才请求。上月资料仅补空缺，销量不回填。{{ data?.historicMonth?'含历史资料 '+data.historicMonth:'' }}</small>
        <div class="og-line">
          <span
            v-for="(t,k) in data?.fieldTimes"
            :key="k"
            :class="data?.stale?.includes(String(k))?'og-warn':'og-pill'"
          >{{ display[k]||k }} · {{ time(t) }} {{ data?.stale?.includes(String(k))?'待更新':'' }}</span>
        </div>
      </template>
    </div>
  </div>
</template>
<style scoped>
.research-body { display:grid; grid-template-columns:minmax(0,1fr); gap:7px; min-width:0 }
.research-desk { display:grid; grid-template-columns:minmax(0,1fr); align-content:start; min-width:0; gap:10px; container:research / inline-size }
.research-desk .research-body { padding:16px 18px; background:white; border:1px solid var(--pick-line); border-radius:12px; gap:12px }
.research-nav {
  display:flex; align-items:center; flex-wrap:wrap; gap:4px; border:1px solid var(--pick-line); background:white;
  border-radius:12px; padding:6px; position:sticky; top:0; z-index:2; box-shadow:0 3px 0 #f2f5fa;
}
.research-desk .research-nav button {
  flex:0 1 auto; font:inherit; cursor:pointer; white-space:nowrap; color:#536782; background:transparent; min-height:34px; padding:5px 13px; border:0; border-radius:7px; font-weight:550;
}
.research-desk .research-nav button:hover { background:#f4f7fc }
.research-desk .research-nav button[aria-pressed=true] { color:var(--pick-accent); background:var(--pick-soft); font-weight:650 }
.research-nav a { margin-left:auto; padding:5px 9px; font-size:12px; color:#315db6; text-decoration:none }
.research-nav a:hover { text-decoration:underline }
.research-reference { display:flex; align-items:baseline; flex-wrap:wrap; gap:6px 18px; border-bottom:1px solid #e8edf5; color:#65788f; font-size:12px; padding-bottom:10px }
.research-reference b { font-weight:600; color:#304663 }
.research-reference>b { margin-right:auto }
.research-desk .research-actions strong { font-size:16px; font-weight:650; color:#162d4d }
.research-desk .research-save { border-radius:7px; color:white; background:#2856bf; border-color:#2856bf; padding-inline:13px; font-weight:550 }
.research-desk .research-save:hover { background:#1e459d; color:white }
.og-panel .analysis-sources { gap:6px 14px; padding:10px 12px; border-radius:8px; background:#f5f7fc }
.og-panel .analysis-sources>b { font-size:12px; color:#455578 }
.og-panel .analysis-sources label { display:inline-flex; align-items:center; gap:6px; min-height:25px; line-height:1.4; font-size:12px; font-weight:500; cursor:pointer }
.og-panel .analysis-sources small { color:#65768d }
.research-desk .analysis-sources { order:5; border:1px solid #e9ecf9; background:#f8f9fe }
.research-desk .analysis-sources small { flex-basis:100% }
.og-panel input[type="checkbox"] { box-sizing:border-box; width:16px; height:16px; min-width:16px; min-height:0; flex:none; margin:0; padding:0; accent-color:#2856bf; vertical-align:middle; cursor:pointer }
.og-panel .og-samples input[type="checkbox"] { margin-right:6px }
.research-desk .og-line :is(input:not([type="checkbox"]),select,button:not(.research-save)) { border-radius:7px; min-width:0; font-size:12px }
.research-desk .og-line input:not([type="checkbox"]) { flex:1 1 145px }
.research-desk :is(.research-body,.research-nav) :is(button,select,input,a):focus-visible { outline:2px solid #7993da; outline-offset:1px }
@container research (max-width:615px) {
 .research-desk .research-nav button { padding:5px 8px; font-size:12px }
 .research-desk .research-body { padding:12px }
 .research-nav a { padding-inline:5px }
}
@container research (max-width:425px) {
 .research-nav { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); position:static }
 .research-nav a { grid-column:1/-1; margin:0; text-align:center }
 .research-reference { gap:5px 10px }
 .research-reference>b { width:100% }
 .research-desk .research-actions strong { font-size:14px }
}
.og-samples{max-height:310px;overflow:auto;overflow-wrap:anywhere}.og-samples label{display:block;padding:8px 0;border-bottom:1px solid #e0e8f2}.og-samples p{padding-left:22px;color:#526581;white-space:pre-wrap}
</style>
