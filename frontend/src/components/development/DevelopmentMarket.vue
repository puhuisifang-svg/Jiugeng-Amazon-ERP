<script setup lang="ts">
import {computed,ref} from 'vue'
import type {OalurData} from '@/api/oalur'
import {usd} from '@/api/market'
import {beijingDateTime} from '@/utils/dateTime'
import CandidateDemand from '../launch/CandidateDemand.vue'
import MarketExtras from '../oalur/MarketExtras.vue'
import DeskIcon from './DeskIcon.vue'

const props=defineProps<{
  asin:string
  frozen?:OalurData|undefined
  data?:OalurData|undefined
  latest:boolean
  note:string
}>()
const emit=defineEmits<{latest:[];snapshot:[];evidence:[value:string];updated:[product:OalurData]}>()
const panel=ref<HTMLDetailsElement>()
const summary=ref<HTMLElement>()
const values=computed(()=>{
  const m=props.data
  return [
    {name:m&&m.channel!=='API'?'近 30 天父体预估':'近 30 天销量',value:m?.sales30?.toLocaleString('zh-CN')??'—',key:'sales30'},
    {name:'参考售价',value:usd(m?.price),key:'price'},
    {name:'FBA 履约费',value:usd(m?.fbaFee),key:'fbaFee'},
    {name:'佣金',value:usd(m?.commission),key:'commission'},
  ]
})
const compare=computed(()=>{
  const a=props.frozen,b=props.data
  if(!props.latest||!a||!b)return []
  const sales=(d:OalurData)=>d.sales30==null?'—':d.sales30.toLocaleString('zh-CN')+(d.channel==='API'?' 件':' 件（父体预估）')
  return [
    ['参考售价',usd(a.price),usd(b.price)],
    ['近 30 天销量',sales(a),sales(b)],
    ['大类 BSR',a.bsr??'—',b.bsr??'—'],
  ]
})
function onToggle(){
  if(!panel.value?.open)return
  if(!props.frozen&&!props.latest)emit('latest')
  // Keep the heading and the controls together below the sticky analysis toolbar.
  summary.value?.scrollIntoView?.({block:'start'})
}
function collapse(){
  if(panel.value)panel.value.open=false
  summary.value?.focus({preventScroll:true})
  summary.value?.scrollIntoView?.({block:'nearest'})
}
</script>

<template>
  <details
    ref="panel"
    class="oalur-frozen"
    @toggle="onToggle"
  >
    <summary ref="summary">
      <span class="market-title">
        <b>鸥鹭市场参考</b>
        <span>美国站 · {{ asin }}</span>
        <span class="market-toggle">
          <span class="closed-only">展开分析</span><span class="open-only">收起</span>
          <DeskIcon
            name="next"
            :size="14"
          />
        </span>
      </span>
      <span class="market-metrics">
        <span
          v-for="item in values"
          :key="item.key"
        >
          <span>{{ item.name }}</span>
          <strong>{{ item.value }}</strong>
          <small v-if="data?.stale?.includes(item.key)">历史值</small>
        </span>
      </span>
      <span class="market-time">
        {{ latest?'最新同步':'转入时' }}{{ data?' · '+beijingDateTime(data.observedAt):'' }}
        <span
          v-if="!data&&note"
          class="closed-only"
        > · {{ note }}</span>
      </span>
    </summary>

    <div class="market-content">
      <div class="source-switch">
        <div
          class="oalur-choices"
          role="group"
          aria-label="市场数据版本"
        >
          <button
            v-if="frozen"
            type="button"
            :aria-pressed="!latest"
            @click="emit('snapshot')"
          >
            转入时
          </button>
          <button
            type="button"
            :aria-pressed="latest"
            :disabled="latest&&note==='正在读取…'"
            @click="emit('latest')"
          >
            {{ frozen?'最新同步':'重新读取' }}
          </button>
        </div>
        <small>仅供核对，不改写项目资料</small>
      </div>
      <div
        v-if="latest&&note"
        class="market-message"
        role="status"
      >
        {{ note }}
        <button
          v-if="frozen&&note!=='正在读取…'"
          type="button"
          @click="emit('latest')"
        >
          重新读取
        </button>
      </div>
      <MarketExtras
        :asin="asin"
        :product="data"
        :origin="latest?'本地数据池':'转入快照'"
        module="development"
        @evidence="emit('evidence',$event)"
        @updated="emit('updated',$event)"
      >
        <template #overview>
          <div
            v-if="data"
            class="overview"
          >
            <dl class="market-facts">
              <div
                v-for="(label,k) in {purchases:'子体近月购买',bsr:'大类 BSR',rating:'评分',ratingCount:'评分数',reviewCount:'评论数'}"
                :key="k"
              >
                <dt>{{ label }}</dt>
                <dd>{{ data[k]??'—' }}<small v-if="data.stale?.includes(k)">历史值</small></dd>
              </div>
            </dl>
            <table
              v-if="compare.length"
              class="market-compare"
              aria-label="转入与最新数据对照"
            >
              <thead><tr><th>指标</th><th>转入时</th><th>最新同步</th></tr></thead>
              <tbody>
                <tr
                  v-for="row in compare"
                  :key="row[0]"
                >
                  <th scope="row">
                    {{ row[0] }}
                  </th><td>{{ row[1] }}</td><td>{{ row[2] }}</td>
                </tr>
              </tbody>
            </table>
            <CandidateDemand :data="data" />
          </div>
        </template>
      </MarketExtras>
      <button
        class="collapse-market"
        type="button"
        @click="collapse"
      >
        收起市场分析 <DeskIcon
          name="next"
          :size="14"
        />
      </button>
    </div>
  </details>
</template>

<style scoped>
.oalur-frozen{
  --pick-ink:#172b49;--pick-muted:#5b6b80;--pick-line:#dfe7f2;--pick-accent:#255fca;--pick-soft:#edf4ff;
  border:1px solid #dce6f5;border-radius:10px;min-width:0;container:market / inline-size;
  font-variant-numeric:tabular-nums;color:var(--pick-ink)
}
.oalur-frozen>summary{list-style:none;padding:12px 14px;background:#f4f8ff;border-radius:10px;cursor:pointer;scroll-margin-top:80px}
.oalur-frozen>summary::-webkit-details-marker{display:none}
.oalur-frozen>summary:hover{background:#eef4fe}
.oalur-frozen>summary:focus-visible{outline:2px solid #5280db;outline-offset:2px}
.oalur-frozen[open]>summary{border-radius:10px 10px 0 0}
.market-title,.market-toggle,.source-switch,.oalur-choices,.market-message{display:flex;align-items:center;gap:6px;flex-wrap:wrap}
.market-title{font-size:12px;color:#576e8a;gap:3px 9px}
.market-title b{color:#1c3b63;font-size:14px}
.market-toggle{margin-left:auto;color:#2359bd;font-weight:550}
.market-toggle svg{transform:rotate(90deg)}
.oalur-frozen[open] .market-toggle svg,.collapse-market svg{transform:rotate(-90deg)}
.oalur-frozen:not([open]) .open-only,.oalur-frozen[open] .closed-only{display:none}
.market-metrics,.market-facts{display:grid;grid-template-columns:1.35fr repeat(3,1fr);gap:8px 10px;font-size:12px;color:#56708c}
.market-metrics{margin:12px 0 5px}
.market-metrics strong,.market-facts dd{display:block;color:#192f50;font-size:16px;margin-top:3px;font-weight:600}
.market-metrics>span:first-child strong{color:#1f59b7}
.market-metrics small,.market-facts small{font-size:11px;color:#975819;font-weight:400;display:block}
.market-time{font-size:12px;color:#586d88}
.market-content,.overview{display:grid;gap:10px;grid-template-columns:minmax(0,1fr)}
.market-content{padding:12px}
.source-switch{justify-content:space-between}
.oalur-choices{padding:3px;background:#eff3f9;gap:3px;border-radius:7px}
.oalur-choices button,.market-message button,.market-content .collapse-market{font:inherit;color:#475e7b;padding:4px 12px;border-radius:5px;min-height:28px;font-size:12px;cursor:pointer}
.oalur-choices [aria-pressed=true]{color:#2158b6;background:white;box-shadow:0 1px 3px #1c3d671f;font-weight:600}
.market-message{padding:8px 10px;background:#f5f8fc;color:#475f7e;border-radius:6px}
.market-message button,.market-content .collapse-market{color:#2359bd;min-height:var(--ui-control-height,32px)}
.market-content .collapse-market{justify-self:center}
.market-content .collapse-market:hover{background:var(--pick-soft)}
.market-facts{grid-template-columns:1.4fr 1.1fr .8fr 1fr 1fr;padding:6px 3px}
.market-facts dd{font-size:14px}
.market-compare{width:100%;border-spacing:0;font-size:12px;table-layout:fixed}
.market-compare :is(td,th){padding:6px 9px;text-align:right;border-bottom:1px solid #e8edf4;white-space:normal}
.market-compare th{font-weight:500;color:#566985}
.market-compare th:first-child{text-align:left}
.market-compare thead{background:#f6f8fc}
.market-compare td:last-child{color:#1953ab;font-weight:600}
.market-content :deep(.research-nav){position:static;box-shadow:none;padding:3px;gap:3px;border-radius:8px}
.market-content :deep(.research-body),.market-content :deep(.demand-panel){padding:12px;box-shadow:none;border-radius:8px}
.market-content :deep(.research-reference){display:none}
.market-content :deep(.segments button){padding:4px 9px;font-size:12px;min-height:30px}
.market-content :deep(.research-save){margin-left:auto}
.market-content :deep(.research-actions button){white-space:normal}
.market-content :deep(.research-nav a){min-height:26px}
.market-content :deep(.demand-metrics dd){font-size:20px}
.market-content :deep(.research-desk .og-samples label){cursor:pointer}
.oalur-frozen{scroll-margin-top:80px}
@container market (max-width:470px){
 .market-metrics{grid-template-columns:repeat(2,minmax(0,1fr))}
 .market-facts{grid-template-columns:1.25fr 1fr 1fr}
 .market-content{padding:9px}
}
@container market (max-width:355px){
 .market-title>span:first-of-type{order:3;width:100%}
 .market-facts{grid-template-columns:1fr 1fr}
 .market-compare :is(td,th){padding:5px}
}
</style>
