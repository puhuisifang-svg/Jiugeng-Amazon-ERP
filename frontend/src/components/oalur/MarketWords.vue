<script setup lang="ts">
import {computed,onMounted,ref,watch} from 'vue'
import {useRoute,RouterLink} from 'vue-router'
import {session} from '@/state/session'
import {market,receipt,num,time,usd,type Term,type Answer,type Saved,type Recent} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import CodexTasks from '../development/CodexTasks.vue'
import AccessDialog from '../AccessDialog.vue'
import MarketTrial from './MarketTrial.vue'
import {calculate,checkReference,evidence,preset,type Cost} from './research'
const props=defineProps<{opportunity:boolean}>()
const route=useRoute(),can=computed(()=>session.canAccess(['selection.write']))
const asin=ref(String(route.query.asin||'')),term=ref(String(route.query.term||'')),period=ref(props.opportunity?String(route.query.period||''):''),kind=ref(props.opportunity?(route.query.kind==='EXACT_WEEK'?'EXACT_WEEK':'EXACT_MONTH'):asin.value?'REVERSE':term.value?'MONTH':'REVERSE')
const types:Record<string,string>={REVERSE:'ASIN 反查词',FREQUENCY:'词频',DISTRIBUTION:'流量分布',MONTH:'月度挖词',WEEK:'周度挖词',EXACT_MONTH:'精准查词 · 月',EXACT_WEEK:'精准查词 · 周'}
const exact=computed(()=>kind.value.startsWith('EXACT'))
const normalizedWords=(value:string)=>[...new Set(value.split(/[,，\r\n\t]/).map(x=>x.trim().replace(/ +/g,' ').toLowerCase()).filter(Boolean))]
const batch=computed(()=>exact.value?normalizedWords(term.value):[])
const byAsin=computed(()=>['REVERSE','FREQUENCY','DISTRIBUTION'].includes(kind.value))
const words=ref<Term[]>([]),saved=ref<Saved<Term>[]>([]),selected=ref<Term>(),result=ref<Answer>(),resultKind=ref(''),product=ref<OalurData>(),cost=ref<Cost>(preset())
const report=ref(''),error=ref(''),busy=ref(false),page=ref(1),compared=ref<string[]>([]),matches=ref<Record<string,string[]>>({}),common=ref(false)
const recent=ref<Recent[]>([])
const ask=ref(''),ai=ref(false),sort=ref('searches'),note=ref(''),linked=ref(String(route.query.product||''))
const opinions=ref<Saved<{text:Record<string,string>;signature:string}>[]>([]),pending=ref<{key:string;signature:string;fields:Record<string,string>}>()
const goal=ref('综合判断'),promptOptions=['综合判断','为什么不追高增速','广告能花多少','还缺什么证据']
const labels:Record<string,string>={opportunity:'机会判断',direction:'改款方向',risk:'风险',verify:'验证计划'}
const traffic=computed(()=>['DISTRIBUTION','FREQUENCY'].includes(resultKind.value))
const distribution=computed(()=>resultKind.value==='DISTRIBUTION')
const trial=computed(()=>calculate(cost.value))
const list=computed(()=>{
 const metric=(r:Term)=>traffic.value?r.count??-Infinity:sort.value==='cpc'?-(r.cpcPrice??r.cpc??Infinity):sort.value==='growth'?r.searchesRatio??-Infinity:sort.value==='opp'?r.oppIndex??-Infinity:r.searches??r.searchVolume??r.count??-Infinity
 return words.value.filter(x=>!common.value||compared.value.length<2||matches.value[x.term]?.length===compared.value.length).sort((a,b)=>metric(b)-metric(a))
})
const max=computed(()=>Math.max(1,...list.value.map(x=>x.searches??x.searchVolume??x.count??0)))
const referenceChanged=computed(()=>linked.value.trim().toUpperCase()!==(product.value?.asin||''))
const confirmReference=ref(false)
const weakMatch=computed(()=>!!product.value&&!!selected.value&&resultKind.value!=='REVERSE'&&checkReference(selected.value.term,product.value.title))
watch([product,selected,linked],()=>{confirmReference.value=false},{flush:'sync'})
const destination=computed(()=>{
 const t=selected.value
 const period=t?.period
 const product=t?matches.value[t.term]?.[0]:undefined
 return {term:t?.term,product,period,kind:period?.length===10?'EXACT_WEEK':'EXACT_MONTH'}
})
const proof=computed(()=>evidence(product.value,cost.value,[],selected.value))
const comparison=computed(()=>words.value.filter(t=>t.term!==selected.value?.term).slice(0,5))
const focus=computed(()=>selected.value?.searches??selected.value?.searchVolume)
const scale=computed(()=>resultKind.value!=='SAVED'&&focus.value!=null&&max.value>0?100*focus.value/max.value:undefined)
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
async function run(f:()=>Promise<void>){
 if(busy.value)return
 busy.value=true;error.value='';note.value=''
 try{await f()}catch(e){error.value=syncError(e)}finally{busy.value=false}
}
function choose(t?:Term){selected.value=t;pending.value=undefined;goal.value='综合判断';ask.value=''}
function clear(){
 words.value=[];compared.value=[];matches.value={};common.value=false;page.value=1;result.value=undefined;report.value='';choose()
}
const last=ref<{kind:string;term:string;asin:string;period:string;local:boolean}>()
function changeRecent(event:Event){
 const select=event.target as HTMLSelectElement
 const row=recent.value[Number(select.value)]
 if(row)restore(row)
 select.value='-1'
}
function restore(row:Recent){
 if(row.kind==='REVERSE'&&props.opportunity){
  last.value={kind:row.kind,term:'',asin:row.asin,period:'',local:true}
  query(true,1,true)
 }else{
  kind.value=row.kind;asin.value=row.asin;term.value=row.term;period.value=row.period;query(true,row.page)
 }
}
function query(local:boolean,n=1,previous=false){
 const f=previous&&last.value?last.value:{kind:kind.value,term:byAsin.value?'':term.value.trim(),asin:byAsin.value?asin.value.trim().toUpperCase():'',period:period.value,local}
 void run(async()=>{
  if(f.kind.startsWith('EXACT')){
   const items=normalizedWords(f.term)
   if(!items.length||items.length>500)throw new Error('一次可提交 1–500 个不同的词')
   if(items.some(x=>x.length>140))throw new Error('每个词最多 140 个字符，请检查输入')
   f.term=items.join(',')
   if(f.term.length>16000)throw new Error('输入过长，请拆分后查询')
  }else if(f.term.length>140)throw new Error('挖词仅支持一个关键词，最多 140 个字符')
  const multi=f.kind==='REVERSE'
  const ids=['REVERSE','FREQUENCY','DISTRIBUTION'].includes(f.kind)?[...new Set(f.asin.split(/[,，\s]+/))]:['']
  if(ids.length>(multi?6:1)||(['REVERSE','FREQUENCY','DISTRIBUTION'].includes(f.kind)?ids.some(a=>!a.match(/^[A-Z0-9]{10}$/)):!f.term))throw new Error('请核对关键词或 ASIN，反查最多 6 款')
  const found=new Map<string,Term>(),map:Record<string,string[]>=Object.create(null),notes:string[]=[]
  const answers:Answer[]=[]
  for(const a of ids){
   const answer=await market.query({module:props.opportunity?'opportunity':'keywords',kind:f.kind,asin:a,term:f.term,period:f.period,page:n},local)
   answers.push(answer);notes.push((a?a+' · ':'')+receipt(answer))
   for(const x of answer.data?.rows??answer.data?.keywords??[]){
    const id=f.kind==='DISTRIBUTION'?String(found.size):x.term
    if(!found.has(id))found.set(id,x)
    if(a){const group=map[x.term]??=[];if(!group.includes(a))group.push(a)}
   }
  }
  clear();result.value=answers[0];resultKind.value=f.kind;page.value=n;last.value=f
  compared.value=ids.filter(Boolean);matches.value=map;words.value=[...found.values()];report.value=notes.join('\n')
  if(ids[0]){
   product.value=answers[0]?.product
   if(props.opportunity){
    linked.value=ids[0];cost.value=preset(product.value)
    const plans=await market.mine<{cost:Cost}>('CALC').catch(()=>[])
    cost.value=plans.find(row=>row.key===ids[0])?.data.cost??cost.value
   }
  }
  choose(list.value[0])
 })
}
function keep(t:Term){
 void run(async()=>{
  const remove=saved.value.some(x=>x.key===t.term)
  await market.save('TERM',t.term,t,remove);saved.value=await market.mine<Term>('TERM')
  note.value=remove?'已从我的词库移除':'已保存到我的词库'
 })
}
function library(){
 clear();resultKind.value='SAVED';words.value=saved.value.map(s=>s.data);choose(list.value[0]);report.value='我的词库 · 收藏时快照，精准查询可复核最新周期'
}
function linkProduct(){
 const a=linked.value.trim().toUpperCase()
 void run(async()=>{
  if(!a){product.value=undefined;cost.value=preset();return}
  if(!/^[A-Z0-9]{10}$/.test(a))throw new Error('请填写正确的参考 ASIN')
  const [r,plans]=await Promise.all([market.query({module:'opportunity',kind:'MARKET',asin:a},true),market.mine<{cost:Cost}>('CALC')])
  product.value=r.product;cost.value=plans.find(x=>x.key===a)?.data.cost??preset(r.product)
  note.value=r.product?'已关联本地商品 · '+receipt(r):'本地没有商品资料，可到搜产品按 ASIN 查询'
 })
}
function restoreEvidence(raw:string){
 const snapshot=JSON.parse(raw)
 const evidence=snapshot.资料
 const original=words.value.find(t=>t.term===evidence?.term?.term&&t.period===evidence.term.period)
 if(!original||!evidence){error.value='本次查词结果已变化，请重新选择。';ai.value=false;return}
 choose(original)
 product.value=evidence.product
 linked.value=product.value?.asin??''
 cost.value=evidence.assumptions??preset(product.value)
 goal.value=snapshot.目标??'综合判断';ask.value=snapshot.补充问题??''
}
function saveCost(){void run(async()=>{
 if(!product.value)return
 const a=product.value.asin,old=(await market.mine<Record<string,unknown>>('CALC')).find(s=>s.key===a)
 await market.save('CALC',a,{...old?.data,cost:cost.value,include:true});note.value='已按 ASIN 保存我的试算'
})}
function adopt(fields:Record<string,string>){
 pending.value={key:key.value,signature:signature.value,fields};ai.value=false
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
 void Promise.all([market.mine<Term>('TERM'),market.mine<{text:Record<string,string>;signature:string}>('OPINION')]).then(([s,o])=>{saved.value=s;opinions.value=o;if(!term.value&&!asin.value&&!words.value.length&&s.length&&!busy.value)library()}).catch(e=>{error.value=syncError(e)})
 if(term.value||asin.value)query(true)
 if(props.opportunity&&linked.value&&/^[A-Z0-9]{10}$/.test(linked.value)){
  const requested=linked.value
  void Promise.all([market.query({module:'opportunity',kind:'MARKET',asin:requested},true),market.mine<{cost:Cost}>('CALC')]).then(([r,plans])=>{
   if(requested!==linked.value||product.value||Object.keys(cost.value).some(k=>k!=='target'&&cost.value[k as keyof Cost]!==''))return
   product.value=r.product;cost.value=plans.find(row=>row.key===requested)?.data.cost??preset(r.product)
  }).catch(()=>{note.value='参考商品未能自动关联，仍可手动选择'})
 }
 void market.recent().then(r=>{recent.value=props.opportunity?r.filter(x=>!['DISTRIBUTION','FREQUENCY'].includes(x.kind)):r}).catch(()=>{note.value='近期查询读取失败，仍可手动输入条件'})
})
</script>
<template>
  <div class="og-panel">
    <div class="og-line">
      <b>{{ opportunity?'机会分析':'关键词研究' }}</b><span class="og-pill">美国站</span><small v-if="exact">先复用同周期的词，只补查缺词，每批最多 100 词。</small><small v-else>命中数据池不调用外部接口。按需查询每个 ASIN 或每页最多请求一次。</small>
      <button
        class="og-end"
        :disabled="busy"
        @click="library"
      >
        我的词库 · {{ saved.length }}
      </button>
    </div>
    <div class="og-line">
      <select
        v-model="kind"
        :disabled="busy"
        aria-label="研究方式"
        @change="period='';clear()"
      >
        <option
          v-for="(text,k) in types"
          v-show="!opportunity||!['REVERSE','FREQUENCY','DISTRIBUTION'].includes(k)"
          :key="k"
          :value="k"
        >
          {{ text }}
        </option>
      </select>
      <input
        v-if="byAsin"
        v-model="asin"
        class="word-input"
        :placeholder="kind==='REVERSE'?'1–6 个 ASIN，逗号分隔':'单个 ASIN'"
        @keyup.enter="query(true)"
      >
      <template v-else>
        <textarea
          v-if="exact"
          v-model="term"
          class="word-input"
          aria-label="批量精准查词"
          rows="2"
          placeholder="粘贴关键词，用逗号、换行或制表符分隔"
          @keydown.ctrl.enter.prevent="query(true)"
          @keydown.meta.enter.prevent="query(true)"
        />
        <input
          v-else
          v-model="term"
          class="word-input"
          maxlength="140"
          placeholder="输入一个关键词"
          @keyup.enter="query(true)"
        >
        <label>{{ kind.endsWith('WEEK')?'周六':'月份' }} <input
          v-model="period"
          :type="kind.endsWith('WEEK')?'date':'month'"
        ></label><small>空白取上一完整周期</small>
      </template>
      <button
        :disabled="busy"
        @click="query(true)"
      >
        仅查本地
      </button><button
        v-if="can"
        :disabled="busy"
        class="og-primary"
        @click="query(false)"
      >
        按需查询{{ kind==='REVERSE'&&asin?' · '+new Set(asin.trim().split(/[,，\s]+/)).size+' 款':'' }}
      </button>
    </div>
    <small
      v-if="exact"
      aria-live="polite"
    >去重后 {{ batch.length }} / 500 词{{ batch.length>500?'，请拆分查询':batch.length?'，最多查询 '+Math.ceil(batch.length/100)+' 批':'' }}。点“仅查本地”可预估待补查次数。</small>
    <div
      v-if="recent.length"
      class="og-line"
    >
      <small>最近入池 · 只读本地</small>
      <select
        aria-label="复用已入库查询"
        :disabled="busy"
        style="max-width:min(390px,100%)"
        @change="changeRecent"
      >
        <option value="-1">
          选择已入库查询
        </option>
        <option
          v-for="(row,i) in recent"
          :key="i"
          :value="i"
        >
          {{ types[row.kind] }} · {{ row.label }} · {{ time(row.at) }}
        </option>
      </select>
      <button
        v-for="(row,i) in recent.slice(0,3)"
        :key="i"
        class="og-recent"
        :disabled="busy"
        :title="types[row.kind]+' · '+row.label"
        @click="restore(row)"
      >
        {{ types[row.kind] }} · {{ row.label }}
      </button>
    </div>
    <small v-if="!opportunity">反查出单词 · 当前接口仅提供流量词、排名和词级指标，缺少单款成交归因。反查显示第一页，最多 100 词。</small>
    <small
      v-if="report"
      class="og-txt"
    >{{ report }}</small>
    <div
      v-if="error||note||busy"
      class="og-band"
      role="status"
      :class="{'og-warn':error}"
    >
      {{ busy?'读取中…':error||note }}
    </div>
  </div>
  <div :class="opportunity?'og-split':'og-work'">
    <div class="og-work">
      <section class="og-panel">
        <div class="og-line">
          <b>{{ resultKind==='SAVED'?'我的词库':types[resultKind]||'研究结果' }} · {{ list.length }} 条</b>
          <label v-if="compared.length>1"><input
            v-model="common"
            type="checkbox"
          > 仅共同词</label>
          <select
            v-if="!traffic"
            v-model="sort"
            class="og-end"
            aria-label="排序"
          >
            <option value="searches">
              规模优先
            </option><option value="growth">
              增速优先
            </option><option value="cpc">
              低 CPC 优先
            </option><option value="opp">
              机会指数
            </option>
          </select>
        </div>
        <div class="og-scroll">
          <table>
            <thead>
              <tr>
                <th>{{ distribution?'流量类型':'关键词' }}</th><th>{{ traffic?'数量':'搜索量' }}</th>
                <template v-if="resultKind==='REVERSE'">
                  <th>日均</th><th>自然 / 广告位</th><th>覆盖商品</th>
                </template>
                <th v-else-if="traffic">
                  占比
                </th>
                <template v-else>
                  <th>环比</th><th>前三点击 / 转化</th><th>机会指数</th>
                </template>
                <th v-if="!traffic">
                  CPC
                </th><th v-if="!distribution">
                  操作
                </th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="(t,i) in list"
                :key="distribution?i:t.term"
                :class="{'og-focus':selected===t}"
                @click="choose(t)"
              >
                <td>
                  <button
                    class="og-link word-name"
                    :title="t.term"
                  >
                    {{ t.term }}
                  </button><div class="og-gap">
                    <i :style="{width:100*(t.searches??t.searchVolume??t.count??0)/max+'%'}" />
                  </div>
                </td><td>{{ num(t.searches??t.searchVolume??t.count) }}</td>
                <template v-if="resultKind==='REVERSE'">
                  <td>{{ num(t.avgDaily) }}</td><td>{{ num(t.organic) }} / {{ num(t.sponsored) }}</td><td :title="matches[t.term]?.join(' · ')">
                    {{ matches[t.term]?.length }} / {{ compared.length }}
                  </td>
                </template>
                <td v-else-if="traffic">
                  {{ num(t.per,'%') }}
                </td>
                <template v-else>
                  <td :class="(t.searchesRatio??0)>0?'og-up':''">
                    {{ num(t.searchesRatio,'%') }}
                  </td><td>{{ num(t.topClickRatio,'%') }} / {{ num(t.topConvertRatio,'%') }}</td><td>{{ num(t.oppIndex) }}</td>
                </template>
                <td v-if="!traffic">
                  {{ usd(t.cpcPrice??t.cpc) }}
                </td><td v-if="!distribution">
                  <button
                    class="og-link"
                    :disabled="!can||busy"
                    @click.stop="keep(t)"
                  >
                    {{ saved.some(s=>s.key===t.term)?'取消收藏':'收藏' }}
                  </button>
                </td>
              </tr>
            </tbody>
          </table><p
            v-if="!list.length"
            class="word-empty"
          >
            暂无匹配资料。输入查询条件后可先查本地，或从我的词库选词。
          </p>
        </div>
        <div
          v-if="last&&['WEEK','MONTH'].includes(resultKind)"
          class="og-line"
        >
          <button
            :disabled="busy||page===1"
            @click="query(last.local,page-1,true)"
          >
            上一页
          </button>第 {{ page }} 页<button
            :disabled="busy||!words.length||page===100"
            @click="query(last.local,page+1,true)"
          >
            下一页{{ last.local?' · 本地':' · 按需' }}
          </button>
        </div>
      </section>
      <section
        v-if="selected"
        class="og-panel"
      >
        <div class="og-line">
          <b>{{ selected.term }}</b><span
            v-if="!traffic"
            class="og-pill"
          >{{ selected.period||selected.reported||'接口周期未标明' }}</span>
          <small v-if="selected.period&&selected.reported&&selected.reported!==selected.period">接口标注时间 {{ selected.reported }}</small>
          <RouterLink
            v-if="!distribution&&(!opportunity||['REVERSE','SAVED'].includes(resultKind))"
            :to="{path:'/selection/opportunity',query:destination}"
          >
            精准查词与机会分析 →
          </RouterLink>
          <RouterLink
            v-if="!distribution"
            :to="{path:'/selection/search',query:{term:selected.term}}"
          >
            搜相关产品 →
          </RouterLink>
        </div>
        <small v-if="scale!=null&&list.length>1">本词搜索量为当前列表最大值的 {{ num(scale,'%') }}，仅比较本批同口径数据。</small>
        <small v-if="traffic">{{ compared[0] }} · 数量 {{ num(selected.count) }} · 占比 {{ num(selected.per,'%') }}{{ distribution?'。缺少名称时显示鸥鹭类型代码。':'' }}</small>
        <small v-else-if="compared.length">覆盖 {{ matches[selected.term]?.join('、') }}。同词指标取首个命中商品，排名不能跨商品相加。</small>
        <small v-else>搜索排名 {{ num(selected.searchesRank) }}<span v-if="selected.purchaseRatio!=null"> · 购买率 {{ num(selected.purchaseRatio,'%') }}</span> · {{ time(result?.observedAt) }}</small>
      </section>
      <section
        v-if="opportunity"
        class="og-panel"
      >
        <div class="og-line">
          <input
            v-model="linked"
            placeholder="参考商品 ASIN"
            maxlength="10"
          ><button
            :disabled="busy"
            @click="linkProduct"
          >
            {{ !linked.trim()&&product?'解除关联':'关联本地商品' }}
          </button>
          <RouterLink
            v-if="linked"
            :to="{path:'/selection/search',query:{asin:linked}}"
          >
            查商品
          </RouterLink>
        </div>
        <strong v-if="product">{{ product.title||'缺少商品标题，请先核对用途' }}</strong>
        <label
          v-if="weakMatch"
          class="og-band og-warn"
        >
          <input
            v-model="confirmReference"
            type="checkbox"
          >
          标题与关键词匹配较弱。已核对为同类商品，可纳入分析。若用途不同，请清空 ASIN 后解除关联。
        </label>
        <small v-if="product">{{ product.asin }} · 参考价 {{ usd(product.price) }} · FBA {{ usd(product.fbaFee) }} · 佣金 {{ usd(product.commission) }} {{ product.stale?.length?' · 含过期字段':'' }}</small>
        <MarketTrial v-model="cost">
          <button
            v-if="product&&can"
            :disabled="busy"
            @click="saveCost"
          >
            保存试算
          </button>
        </MarketTrial>
      </section>
    </div>
    <section
      v-if="opportunity"
      class="og-panel"
    >
      <div class="og-line">
        <b>机会研判</b><span class="og-pill">指标与试算</span><span
          v-if="selected"
          class="og-end"
        >{{ !trial?'待补成本':trial.met?'可验证':'需降本' }}</span>
      </div>
      <p v-if="!selected">
        选择一个机会词，核对需求、竞争和成本，再提交 AI 分析。
      </p>
      <div
        v-for="[label,body] in advice"
        :key="label"
        class="og-band"
      >
        <b>{{ label }}</b> {{ body }}
      </div>
      <template v-if="selected">
        <div class="og-line">
          <b>AI 机会分析</b><small>由配对的 Codex 领取，人工核对后采纳</small>
        </div>
        <div class="og-line">
          <button
            v-for="g in promptOptions"
            :key="g"
            :class="{'og-on':g===goal}"
            @click="goal=g"
          >
            {{ g }}
          </button>
        </div>
        <input
          v-model="ask"
          maxlength="400"
          placeholder="还想核实什么？"
        >
        <small v-if="selected">鸥鹭 · {{ selected.term }} · {{ selected.period||'反查词' }} · {{ comparison.length }} 个对照词 · {{ product?.asin||'未关联商品' }} · {{ trial?'含成本试算':'成本未齐，不能判断利润' }}</small>
        <details>
          <summary>核对本次分析资料</summary><div class="og-txt">
            {{ inputs.evidence }}
          </div>
        </details>
        <button
          v-if="can&&result?.subjectId&&['HIT','UPDATED'].includes(result.state)"
          class="og-primary"
          :disabled="busy||referenceChanged||(weakMatch&&!confirmReference)"
          @click="ai=true"
        >
          打开 Codex 分析
        </button><small v-else>需要有效的查词结果和选品写入权限才能提交。</small>
        <small v-if="referenceChanged">请先关联输入的 ASIN，或清空后解除关联，避免带入其他商品资料。</small>
        <template v-if="opinion||pending">
          <b>已采纳建议 <small v-if="opinion&&opinion.signature!==signature">历史资料或假设已变化，建议重新分析</small></b>
          <p
            v-for="(value,k) in pending?.fields||opinion?.text"
            :key="k"
            class="og-txt"
          >
            {{ labels[k] }} · {{ value }}
          </p><button
            v-if="pending"
            @click="retryOpinion"
          >
            重试保存
          </button>
        </template>
      </template>
    </section>
  </div>
  <AccessDialog
    v-if="ai&&result?.subjectId"
    wide
    title="AI 机会分析 · 提交与核对"
    @close="ai=false"
  >
    <CodexTasks
      embedded
      :project-id="'opportunity:'+result.subjectId"
      style-id=""
      kind="analysis"
      :revision="result.revision"
      :values="inputs"
      :labels="labels"
      :file-ids="[]"
      :readonly="!can"
      @restore-evidence="restoreEvidence"
      @apply="adopt"
    />
  </AccessDialog>
</template>
<style scoped>
textarea.word-input{resize:vertical}
.og-recent{max-width:180px!important;overflow:hidden;text-overflow:ellipsis}.word-input{flex:1 1 260px;min-width:120px}.word-name{max-width:240px;overflow:hidden;text-overflow:ellipsis}.word-empty{text-align:center;color:#637795;padding:35px 10px}.og-scroll tbody tr{cursor:pointer}
</style>
