<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import type {OalurData} from '@/api/oalur'
import {beijingDateTime} from '@/utils/dateTime'
import {timeline,seasonality} from '../oalur/demand'
import DeskIcon from '@/components/development/DeskIcon.vue'

const props=defineProps<{data?:OalurData|undefined;error?:string;populatedOnly?:boolean}>()
const months = computed(() => timeline(props.data, true))
const days = computed(() => timeline(props.data, false))
const hasMonths = computed(() => months.value.some(point => point.value != null))
const hasDays = computed(() => days.value.some(point => point.value != null))
const period = ref<'month' | 'year'>(props.populatedOnly&&!hasMonths.value&&hasDays.value?'month':'year')
watch([hasMonths,hasDays],([months,days])=>{
  if(props.populatedOnly&&months!==days)period.value=months?'year':'month'
})
const suggestions = ref(false)
const methodOpen = ref(false)
const metrics = ['近 30 天销量', '月均销量', '峰值月销量']
const seasons = ['旺季', '淡季', '销售高峰月', '旺季销量']
const covered=computed(()=>months.value.filter(p=>p.value!=null).length)
const points=computed(()=>period.value==='year'?months.value:days.value)
const present=computed(()=>points.value.filter(p=>p.value!=null))
const max=computed(()=>Math.max(1,...present.value.map(p=>p.value??0)))
const stats=computed(()=>seasonality(props.data))
const numbers=computed(()=>[props.data?.sales30,stats.value?.mean,stats.value?.peak])
const seasonValues=computed(()=>[stats.value?.high,stats.value?.low,stats.value?.peakMonth,stats.value?.peakTotal])
const inspected=ref('')
const selected=computed(()=>points.value.find(p=>p.key===inspected.value)??present.value.at(-1))
</script>

<template>
  <div class="candidate-demand">
    <section
      v-if="!populatedOnly||hasMonths||hasDays"
      class="demand-panel"
      aria-label="销量与季节性"
    >
      <header>
        <h3>{{ populatedOnly&&data?.channel!=='API'?'父体销量趋势':'销量趋势' }}</h3>
        <span class="source">{{ error||(data?'鸥鹭 · '+beijingDateTime((populatedOnly?data.fieldTimes?.[period==='year'?'monthly':'daily']:data.fieldTimes?.sales30)||data.observedAt):'鸥鹭 · 暂无同步数据') }}</span>
        <button
          class="method"
          type="button"
          :aria-expanded="methodOpen"
          @click="methodOpen = !methodOpen"
        >
          数据口径
          <svg
            viewBox="0 0 16 16"
            width="15"
            height="15"
            fill="none"
            stroke="currentColor"
            stroke-width="1.4"
            aria-hidden="true"
          >
            <circle
              cx="8"
              cy="8"
              r="6.25"
            />
            <path d="M8 7v4.5M8 4.4v1.4" />
          </svg>
        </button>
      </header>
      <small
        v-if="data?.stale?.length"
        class="stale-note"
      >含历史值，更新前请核对采集时间。</small>
      <p
        v-if="methodOpen"
        class="method-note"
      >
        {{ data?.channel==='API'?'近 30 天销量取自商品详情。近 1 天销量按美国站采集日记录，不代表自然日销量。':'网页历史数据使用父体预估销量。' }}以最近 12 个完整自然月为准，缺月不计算月均、峰值和季节性。高于月均的月份计入旺季，低于月均计入淡季，旺季销量按这些月份求和。市场参考中的“近月购买”可能只提供下限，不参与这些计算。横线表示缺少数据。
      </p>
      <dl
        v-if="!populatedOnly||stats"
        class="demand-metrics"
      >
        <div
          v-for="(metric,i) in metrics"
          :key="metric"
        >
          <dt>{{ populatedOnly && i===0 ? (data?.channel==='API'?'鸥鹭近 30 天销量':'父体近 30 天预估') : metric }}</dt>
          <dd :aria-label="numbers[i]==null?'暂无数据':undefined">
            {{ numbers[i]?.toLocaleString()??'—' }}
          </dd>
        </div>
      </dl>
      <div class="trend-options">
        <b>{{ period === 'year' ? '每月销量' : data?.channel==='API'?'近 1 天销量 · 按采集日':'每日销量' }} · 件</b>
        <div
          v-if="!populatedOnly||(hasMonths&&hasDays)"
          class="segments"
          role="group"
          aria-label="销量时间范围"
        >
          <button
            v-if="!populatedOnly||hasDays"
            type="button"
            :aria-pressed="period === 'month'"
            @click="period = 'month'"
          >
            近 30 天
          </button>
          <button
            v-if="!populatedOnly||hasMonths"
            type="button"
            :aria-pressed="period === 'year'"
            @click="period = 'year'"
          >
            近 12 个月
          </button>
        </div>
      </div>
      <div
        v-if="present.length"
        class="trend-slot chart"
      >
        <div class="chart-line">
          <strong>{{ selected?.key }} · {{ selected?.value==null?'暂无数据':selected.value.toLocaleString()+' 件' }}</strong>
          <span v-if="period==='month'">已有 {{ present.length }} / 30 天</span>
          <span v-else>近 12 个完整自然月</span>
        </div>
        <div
          class="columns"
          :aria-label="period==='year'?'每月预估销量':'每日预估销量'"
        >
          <button
            v-for="p in points"
            :key="p.key"
            type="button"
            :aria-label="p.key+' 销量 '+(p.value??'缺失')"
            :aria-pressed="selected?.key===p.key"
            @click="inspected=p.key"
            @focus="inspected=p.key"
            @mouseenter="inspected=p.key"
          >
            <span v-if="p.value==null">–</span>
            <b
              v-else
              :style="{height:(p.value/max*100)+'%'}"
            />
          </button>
        </div>
        <div class="chart-line">
          <span>{{ points[0]?.key }}</span><span>{{ points.at(-1)?.key }}</span>
        </div>
      </div>
      <div
        v-else
        class="empty-slot trend-slot"
        role="status"
      >
        <svg
          width="32"
          height="32"
          viewBox="0 0 32 32"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
          stroke-linecap="round"
          stroke-linejoin="round"
          aria-hidden="true"
        >
          <rect
            x="4"
            y="6"
            width="24"
            height="22"
            rx="4"
          />
          <path d="M10 3v6m12-6v6M4 13h24M10 19h2m4 0h2m4 0h.25M10 23h2m4 0h2" />
        </svg>
        <strong>暂无{{ period === 'year' ? '月' : '日' }}销量记录</strong>
        <span>{{ data?.channel==='API'?(period==='year'?'可在同步设置中开启月销量趋势，需接口返回有效月份':'开启近 1 天销量后逐次积累，未采集的日期留空'):'暂无该 ASIN 的可用趋势明细' }}</span>
      </div>
      <div
        v-if="!stats&&(!populatedOnly||hasMonths)"
        class="season-coverage"
        role="status"
      >
        <b>季节性</b>
        <span v-if="covered">已获取 {{ covered }} / 12 个月</span>
        <span v-else>暂无月销量</span>
        <small>满 12 个完整月后显示淡旺季和销售高峰。</small>
      </div>
      <dl
        v-else-if="stats"
        class="season-list"
      >
        <div
          v-for="(name,i) in seasons"
          :key="name"
        >
          <dt>{{ name }}</dt>
          <dd :aria-label="seasonValues[i]==null?'暂无数据':undefined">
            <span
              v-for="(part,index) in String(seasonValues[i]??'—').split(/(?<=、)/)"
              :key="index"
            >{{ part }}</span>
          </dd>
        </div>
      </dl>
    </section>

    <section
      v-if="!populatedOnly||data?.keywords?.length"
      class="demand-panel"
      aria-label="亚马逊搜索关键词"
    >
      <header>
        <div>
          <h3>亚马逊搜索关键词</h3>
          <small v-if="data&&(data.fieldTimes?.keywords||populatedOnly)&&!suggestions">反查词 · {{ beijingDateTime(data.fieldTimes?.keywords||data.observedAt) }} {{ data.stale?.includes('keywords')?' · 已过期':'' }}</small>
        </div>
        <div
          v-if="!populatedOnly"
          class="segments"
          role="group"
          aria-label="关键词来源"
        >
          <button
            type="button"
            :aria-pressed="!suggestions"
            @click="suggestions = false"
          >
            搜索词
          </button>
          <button
            type="button"
            class="ai"
            :aria-pressed="suggestions"
            @click="suggestions = true"
          >
            <DeskIcon
              name="codex"
              :size="14"
            /> AI 建议词
          </button>
        </div>
      </header>
      <div
        v-if="!suggestions"
        class="keyword-head"
      >
        <span>关键词{{ data?.keywords?.length?'（'+data.keywords.length+'）':'' }}</span><span>{{ data?.channel==='API'?'搜索量':'30 天搜索量' }}</span><span>{{ data?.channel==='API'?'日均搜索':'环比' }}</span><span>自然位</span>
      </div>
      <div
        v-if="!suggestions&&data?.keywords?.length"
        class="keyword-list"
        tabindex="0"
        aria-label="反查关键词列表"
      >
        <div
          v-for="(word,i) in data.keywords"
          :key="i"
          class="keyword-head word"
        >
          <span>{{ word.term }}
            <small v-if="word.sponsored!=null||word.cpc!=null">{{ [word.sponsored!=null?'SP 广告位 '+word.sponsored:'',word.cpc!=null?'建议 CPC $'+word.cpc.toFixed(2):''].filter(Boolean).join(' · ') }}</small>
          </span><span>{{ (data.channel==='API'?word.searchVolume:word.searches30)?.toLocaleString()??'—' }}</span>
          <span>{{ data.channel==='API'?word.avgDaily?.toLocaleString()??'—':word.change==null?'—':word.change+'%' }}</span><span>{{ word.organic??'—' }}</span>
        </div>
      </div>
      <div
        v-else
        class="empty-slot word-slot"
        role="status"
      >
        <DeskIcon
          :name="suggestions ? 'codex' : 'analysis'"
          :size="26"
        />
        <strong>{{ suggestions ? '暂无 AI 建议词' : '暂无搜索词数据' }}</strong>
        <span>{{ suggestions ? 'AI 建议词单独展示，供拓展搜索思路时参考' : data?.channel==='API'?'可在鸥鹭同步中查看反查设置和本次查询结果':'暂无该 ASIN 的关键词明细' }}</span>
      </div>
    </section>
  </div>
</template>

<style scoped>
.chart{padding:12px 16px;display:grid;gap:8px;font-size:12px}
.chart-line { color:#677b94 }
.chart-line strong { color:#254a82; font-size:13px }
.stale-note { display:block; color:#90501a; margin-block:6px }
.columns { background:linear-gradient(#e6edf7 1px,transparent 1px) 0 0 / 100% 33.33%; border-bottom:1px solid #d2dfed }
.columns button[aria-pressed=true] { background:#e9f0fc }
.columns button span { color:#8499b4 }
.columns button b { transition:background-color .15s }
.chart-line{display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap}
.columns{height:104px;display:flex;gap:2px;align-items:end}
.columns button{flex:1;min-width:0;padding:0;height:100%;align-items:end;border:0;background:transparent}
.columns button:hover{background:#e9f0fc}
.columns button[aria-pressed=true] span { color:#46648d }
.columns b{width:80%;max-width:32px;border-radius:3px 3px 0 0;background:#9ebfe9;min-height:1px}
.columns [aria-pressed=true] b{background:#206acb}
.keyword-list small{display:block;line-height:1.5;color:var(--pick-muted);font-size:12px}
.keyword-list{max-height:340px;overflow-y:auto;overscroll-behavior:contain}
.keyword-head.word{margin:0;background:white;color:#1c3454;border-bottom:1px solid #e3ebf5;overflow-wrap:anywhere}
.candidate-demand {
  display:grid; min-width:0; gap:14px; container:demand / inline-size;
  color:var(--pick-ink); line-height:1.5; align-content:start;
}
.demand-panel { border:1px solid var(--pick-line); background:#fff; border-radius:13px; padding:16px 20px; min-width:0 }
header,.trend-options { display:flex; align-items:center; flex-wrap:wrap; gap:10px; min-height:32px }
h3 { font-size:16px; font-weight:680; margin:0 }
.source { background:#eaf6f3; border-radius:6px; color:#226b66; font-size:12px; padding:3px 8px }
button {
  display:inline-flex; align-items:center; justify-content:center; gap:5px; border:1px solid transparent;
  border-radius:6px; background:transparent; cursor:pointer; color:var(--pick-muted);
  font:inherit; font-size:12px; font-weight:550; min-height:30px; padding:4px 10px; white-space:nowrap;
}
button:hover { color:var(--pick-accent); background:var(--pick-soft) }
button:focus-visible { outline:2px solid var(--pick-accent); outline-offset:2px }
.method { margin-left:auto; padding-inline:4px; color:var(--pick-accent) }
.method-note { display:block; padding:10px 12px; margin:8px 0; color:#445b78; background:#f4f7fc; font-size:12px; line-height:1.7; border-radius:8px }
dl,dd { margin:0 }
dl { display:grid; font-variant-numeric:tabular-nums }
.demand-metrics { margin-block:18px; grid-template-columns:repeat(3,minmax(0,1fr)) }
.demand-metrics>div+div { border-left:1px solid #e3eaf3; padding-left:clamp(12px,4cqw,36px) }
dt,.keyword-head { color:var(--pick-muted); font-size:12px }
dd { color:#8595ad; font-size:15px; font-weight:550 }
.demand-metrics dd { font-size:23px; line-height:1.15; margin-top:6px; color:#667b98 }
.trend-options { border-top:1px solid #edf1f6; padding-top:14px }
.segments { display:inline-flex; padding:3px; border-radius:8px; background:#f1f4f9; margin-left:auto }
.segments [aria-pressed=true] { color:var(--pick-accent); background:#fff; box-shadow:0 1px 4px #1b345815 }
.segments .ai[aria-pressed=true] { color:#6440b0 }
.empty-slot { display:grid; justify-items:center; align-content:center; text-align:center; gap:4px; color:var(--pick-muted); font-size:12px; padding:14px 8px }
.empty-slot svg { color:#819cc3; margin-bottom:4px }
.empty-slot strong { font-size:14px; font-weight:600; color:#405570 }
.trend-slot { margin-block:14px; background:#f7f9fc; border-radius:10px; min-height:clamp(106px,calc(36dvh - 186px),206px) }
.season-coverage { display:flex; align-items:center; flex-wrap:wrap; gap:5px 10px; padding-top:11px; border-top:1px solid #eaf0f5; font-size:12px; color:#546781 }
.season-coverage b { color:#354b69; font-size:13px }
.season-coverage span { padding:3px 8px; background:#edf3fe; color:#335da6; border-radius:5px; font-variant-numeric:tabular-nums }
.season-coverage small { font-size:12px; line-height:18px }
.season-list { grid-template-columns:1.3fr 1.3fr .8fr .6fr; gap:10px 14px; border-top:1px solid #eaf0f5; padding-top:12px }
.season-list>div { display:grid; align-content:start; gap:4px; min-width:0 }
.season-list dd { font-size:13px; line-height:20px; color:#274361; overflow-wrap:anywhere }
.season-list dd span { display:inline-block; white-space:nowrap }
.season-list>div:first-child dd { color:#137869 }
.demand-metrics dd:not([aria-label]) { color:#1c3558 }
.demand-metrics>div:first-child dd:not([aria-label]) { color:#175f9e }
.demand-metrics dd[aria-label] { color:#98a8bc }
.keyword-head.word span { min-width:0; overflow-wrap:anywhere }
.keyword-head { display:grid; grid-template-columns:1.7fr 1fr .7fr .7fr; gap:6px; padding:9px 12px; background:#f5f8fc; border-radius:7px; text-align:right; margin-top:14px }
.keyword-head span:first-child { text-align:left }
.word-slot { min-height:clamp(110px,15vh,162px) }
header+.word-slot { margin-top:14px; border-top:1px solid #eaf0f6; padding-top:28px; min-height:calc(clamp(110px,15vh,162px) + 36px) }
@container demand (max-width:510px) {
  .demand-panel { padding:13px }
  header,.trend-options { gap:6px }
  .season-list { grid-template-columns:1fr 1fr }
  .keyword-head { padding-inline:6px; grid-template-columns:1.25fr 1fr .65fr .75fr }
  .segments button { padding-inline:7px }
  .demand-metrics>div+div { padding-left:8px }
}
@container demand (max-width:360px) {
  .segments { margin-left:0 }
  h3 { font-size:15px }
  .keyword-head { grid-template-columns:1fr 72px 42px 47px }
}
@media (max-height:820px) {
  .demand-panel { padding-block:12px }
  .demand-metrics { margin-block:12px }
  .trend-slot,.keyword-head { margin-top:9px }
  .trend-slot { margin-bottom:10px }
  .empty-slot { padding-block:10px }
  .word-slot { min-height:98px }
  header+.word-slot { margin-top:9px; min-height:134px }
}
@media (pointer:coarse) {
  button { min-height:44px }
}
</style>
