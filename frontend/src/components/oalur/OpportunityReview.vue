<script setup lang="ts">
import {computed, nextTick, ref, watch} from 'vue'
import {num,receipt,time,type Term} from '@/api/market'
import {vSingleSelect} from '@/directives/singleSelect'
import DatePicker from '../DatePicker.vue'
import Icon from '../WatchScanIcon.vue'
import OpportunityDetail from './OpportunityDetail.vue'
import type {MarketWordsSource} from './useMarketWords'
import '@/styles/opportunityReview.css'
const {source}=defineProps<{source:MarketWordsSource}>()
const {can,term,period,kind,types,exact,batch,saved,selected,report,error,busy,page,recent,sort,note,list,max,choose,last,restore,query,keep,library,rows,snapshot,preview}=source
const detail=ref<InstanceType<typeof OpportunityDetail>>()
type Pane='review'|'edit'|'history'|'trial'
const pane=ref<Pane>('review')
const mobileOpen=ref(false),rail=ref<HTMLElement>(),body=ref<HTMLElement>()
const editing=computed(()=>pane.value==='edit'||(pane.value==='review'&&!snapshot.value&&!rows.value.length&&!last.value?.asin&&(!paging.value||page.value===1)))
const savedKeys=computed(()=>new Set(saved.value.map(row=>row.key)))
const volume=(t:Term)=>t.searches??t.searchVolume??t.count
const weekly=computed(()=>kind.value.endsWith('WEEK'))
const single=computed(()=>!!selected.value&&(snapshot.value||last.value?.kind==='REVERSE'))
const title=computed(()=>single.value?selected.value!.term:exact.value&&batch.value.length>1?batch.value[0]+' 等 '+batch.value.length+' 个词':term.value||'输入关键词')
const paging=computed(()=>!snapshot.value&&last.value&&['WEEK','MONTH'].includes(last.value.kind))
const modeLabel=computed(()=>single.value||exact.value?'精准查词':'发现相关词')
const cycle=computed(()=>single.value?selected.value?.period||'上一完整月':period.value||(last.value?.kind===kind.value&&rows.value[0]?.period)||(weekly.value?'上一完整周':'上一完整月'))
const estimate=computed(()=>{
 const p=preview.value
 if(!p)return ''
 const {state,note}=p.answer
 const batches=note?.match(/预计\s*(\d+)\s*次/)
 if(batches)return batches[1]+' 次'
 if(state==='HIT'||state==='EMPTY')return '0 次'
 return p.search.kind.startsWith('EXACT')?'最多 '+Math.ceil(p.search.term.split(',').length/100)+' 次':'最多 1 次'
})
let beforeEdit:{kind:string;term:string;period:string}|undefined
let exactInput='',seedInput=''
function setMode(toExact:boolean){
 if(exact.value===toExact)return
 if(toExact){
  seedInput=term.value
  term.value=exactInput||seedInput
  kind.value=weekly.value?'EXACT_WEEK':'EXACT_MONTH'
 }else{
  exactInput=term.value
  term.value=seedInput||batch.value[0]||''
  kind.value=weekly.value?'WEEK':'MONTH'
 }
}
let returnPane:Pane='review'
function open(next:Pane){
 if(next==='edit'&&pane.value!=='edit'){
  beforeEdit={kind:kind.value,term:term.value,period:period.value}
  if(single.value){
   term.value=selected.value!.term
   period.value=selected.value?.period||''
   kind.value=period.value.length===10?'EXACT_WEEK':'EXACT_MONTH'
  }
 }
 if(next==='history'||next==='trial')returnPane=pane.value
 pane.value=next
 error.value='';note.value=''
}
function back(){
 if(pane.value==='history'||pane.value==='trial'){pane.value=returnPane;return}
 if(beforeEdit&&pane.value==='edit'){
  kind.value=beforeEdit.kind;term.value=beforeEdit.term;period.value=beforeEdit.period
 }
 beforeEdit=undefined
 open('review')
}
function search(local:boolean){
 if(single.value){
  const current=selected.value!
  query(local,1,{term:current.term,kind:current.period?.length===10?'EXACT_WEEK':'EXACT_MONTH',period:current.period||'',asin:'',local})
  return
 }
 if(!term.value.trim()){open('edit');return}
 query(local)
}
function confirm(){
 const p=preview.value
 if(p)query(false,p.page,p.search,true)
}
function tab(show:boolean){
 library(show)
 open('review')
 mobileOpen.value=true
}
function top(){
 if(!body.value)return
 body.value.scrollTop=0
 const main=body.value.closest('.erp-content')
 if(main)main.scrollTop=0
}
function pick(t:Term){choose(t);mobileOpen.value=false;top()}
watch([last,snapshot],()=>{
 if(last.value||snapshot.value){pane.value='review';beforeEdit=undefined;exactInput='';seedInput=''}
 if(rail.value)rail.value.scrollTop=0
})
watch([selected,last,pane,preview],async()=>{
 await nextTick()
 top()
})
watch(sort,()=>{if(rail.value)rail.value.scrollTop=0})
</script>
<template>
  <section
    class="op-desk"
    aria-label="机会分析 · 美国站"
    @pointerdown.capture.once="source.stopAutoOpen"
    @keydown.capture.once="source.stopAutoOpen"
  >
    <div
      v-if="error||note||busy"
      class="op-message op-row"
      :class="{warn:error}"
      role="status"
    >
      <span>{{ busy?'正在读取…':error||note }}</span>
      <button
        v-if="!busy"
        class="op-plain end"
        aria-label="关闭提示"
        @click="error='';note=''"
      >
        <Icon name="close" />
      </button>
    </div>
    <section
      v-if="preview"
      class="op-box op-page op-confirm"
    >
      <div class="op-row spread">
        <h3>确认按需查询</h3>
        <button
          :disabled="busy"
          @click="preview=undefined"
        >
          <Icon name="back" /> 返回
        </button>
      </div>
      <div class="op-surface op-stack">
        <div class="op-row spread">
          <small>查询方式</small><b>{{ types[preview.search.kind] }} · 美国站</b>
        </div>
        <div class="op-row spread">
          <small>统计周期</small><b>{{ preview.search.period||'上一完整周期' }}{{ preview.search.kind.startsWith('EXACT')?'':' · 第 '+preview.page+' 页' }}</b>
        </div>
        <div class="op-row spread">
          <small>预计新增请求</small><b class="blue">{{ estimate }}</b>
        </div>
      </div>
      <details><summary>查看本次关键词</summary>{{ preview.search.term }}</details>
      <div>{{ receipt(preview.answer) }}</div>
      <small>优先复用有效数据，只补查缺项。实际调用以确认时的数据有效期和鸥鹭计费为准。</small>
      <div class="op-row spread">
        <button
          :disabled="busy"
          @click="preview=undefined;open('edit')"
        >
          重新编辑
        </button>
        <button
          v-if="can"
          class="op-primary"
          :disabled="busy"
          @click="confirm"
        >
          {{ estimate==='0 次'?'确认复用并保存查询组':'确认按需查询' }}
        </button>
      </div>
    </section>
    <section
      v-else-if="pane==='trial'"
      class="op-box op-row op-toolbar"
    >
      <b>单件试算 · 美国站</b><button
        class="end"
        :disabled="busy"
        @click="back"
      >
        <Icon name="back" />返回查词
      </button>
    </section>
    <section
      v-else-if="pane==='history'"
      class="op-box op-page"
    >
      <div class="op-row spread">
        <h3>最近查询</h3><small>只读本地</small><button
          class="end"
          :disabled="busy"
          @click="back"
        >
          <Icon name="back" /> 返回
        </button>
      </div>
      <p v-if="!recent.length">
        暂无已入库查询
      </p>
      <button
        v-for="(row,i) in recent"
        :key="i"
        class="op-history-item"
        :disabled="busy"
        @click="restore(row)"
      >
        <span><b>{{ row.label }}</b><small>{{ types[row.kind] }} · {{ row.period }} {{ row.page>1?'第 '+row.page+' 页':'' }} · {{ time(row.at) }}</small></span><Icon name="next" />
      </button>
    </section>
    <section
      v-else-if="editing"
      class="op-box op-page"
    >
      <div class="op-row spread">
        <h3>查询关键词</h3><small>美国站</small>
        <button
          v-if="rows.length||snapshot"
          class="end"
          :disabled="busy"
          @click="back"
        >
          <Icon name="back" /> 返回
        </button>
        <button
          v-if="saved.length&&!rows.length"
          class="end"
          :disabled="busy"
          @click="tab(true)"
        >
          我的词库 · {{ saved.length }}
        </button>
      </div>
      <div class="op-row spread">
        <div class="op-tabs">
          <button
            :aria-pressed="exact"
            :disabled="busy"
            @click="setMode(true)"
          >
            精准查词
          </button>
          <button
            :aria-pressed="!exact"
            :disabled="busy"
            @click="setMode(false)"
          >
            发现相关词
          </button>
        </div>
        <div class="op-row">
          <select
            v-model="kind"
            v-single-select
            :disabled="busy"
            aria-label="研究方式"
            @change="period=''"
          >
            <option :value="exact?'EXACT_MONTH':'MONTH'">
              按月
            </option>
            <option :value="exact?'EXACT_WEEK':'WEEK'">
              按周
            </option>
          </select>
          <label
            v-if="weekly"
            class="op-row"
          >周六 <DatePicker
            v-model="period"
            :disabled="busy"
            aria-label="统计周六"
          /></label>
          <label
            v-else
            class="op-row"
          >月份 <input
            v-model="period"
            :disabled="busy"
            type="month"
          ></label>
        </div>
      </div>
      <label
        v-if="exact"
        class="op-stack"
      >批量查词
        <textarea
          v-model="term"
          rows="4"
          :disabled="busy"
          aria-label="批量精准查词"
          placeholder="粘贴关键词，用逗号、换行或制表符分隔"
          @keydown.ctrl.enter.prevent="query(true)"
          @keydown.meta.enter.prevent="query(true)"
        />
      </label>
      <label
        v-else
        class="op-stack"
      >输入一个种子词
        <input
          v-model="term"
          :disabled="busy"
          maxlength="140"
          placeholder="输入一个关键词"
          @keyup.enter="query(true)"
        >
      </label>
      <small>周期留空取上一完整{{ weekly?'周':'月' }}。{{ exact?'英文空格保留，每批最多 100 词。':'月度或周度挖词，按需查询每页最多请求一次。' }}</small>
      <div
        v-if="exact"
        class="op-surface"
        aria-live="polite"
      >
        去重后 {{ batch.length }} / 500 词{{ batch.length>500?'，请拆分查询':batch.length?'，最多查询 '+Math.ceil(batch.length/100)+' 批':'' }}。点“仅查本地”可预估待补查次数。
      </div>
      <div
        v-if="last&&!rows.length"
        class="op-surface"
      >
        暂无匹配资料。{{ report }}
      </div>
      <div class="op-row">
        <button
          :disabled="busy"
          class="op-link"
          @click="open('history')"
        >
          <Icon name="clock" />最近查询
        </button>
        <button
          v-if="!selected"
          class="op-link"
          :disabled="busy"
          @click="open('trial')"
        >
          单件试算
        </button>
        <button
          class="end"
          :disabled="busy"
          @click="query(true)"
        >
          仅查本地
        </button>
        <button
          v-if="can"
          :disabled="busy"
          class="op-primary"
          @click="query(false)"
        >
          按需查询
        </button>
      </div>
      <template v-if="recent.length">
        <small>最近入池 · 只读本地</small>
        <div class="op-row">
          <button
            v-for="(row,i) in recent.slice(0,3)"
            :key="i"
            class="og-recent"
            :disabled="busy"
            :title="row.label"
            @click="restore(row)"
          >
            {{ types[row.kind] }} · {{ row.label }}
          </button>
        </div>
      </template>
    </section>
    <div
      v-show="!preview&&((pane==='review'&&!editing)||pane==='trial')"
      class="op-workspace"
      :class="{solo:pane==='trial'}"
    >
      <div
        class="op-box op-row op-toolbar"
        :inert="detail?.blocking"
      >
        <button
          class="op-search"
          :disabled="busy"
          aria-label="编辑关键词"
          :title="title"
          @click="open('edit')"
        >
          <Icon name="search" /><b>{{ modeLabel }}</b><span>{{ title }}</span>
          <svg
            width="14"
            height="14"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.7"
            aria-hidden="true"
          ><path d="m14 5 5 5m-16 11 5-1L21 7a2 2 0 0 0 0-3l-1-1a2 2 0 0 0-3 0L4 16Z" /></svg>
        </button>
        <button
          :disabled="busy"
          @click="open('edit')"
        >
          <svg
            width="15"
            height="15"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="1.8"
            aria-hidden="true"
          ><path d="M4 5H20V21H4ZM4 10h16M8 2v6m8-6v6" /></svg>{{ cycle }}<Icon name="down" />
        </button>
        <button
          :disabled="busy"
          @click="search(true)"
        >
          仅查本地
        </button>
        <button
          v-if="can"
          class="op-primary"
          :disabled="busy"
          @click="search(false)"
        >
          按需查询
        </button>
        <button
          class="op-plain"
          :disabled="busy"
          @click="open('history')"
        >
          <Icon name="clock" />最近查询
        </button>
      </div>
      <div class="op-split">
        <aside
          :inert="detail?.blocking"
          class="op-box op-rail"
          :class="{expanded:mobileOpen}"
        >
          <button
            class="op-mobile op-link"
            :aria-expanded="mobileOpen"
            @click="mobileOpen=!mobileOpen"
          >
            {{ mobileOpen?'收起词表':'切换关键词' }} · {{ list.length }}<Icon :name="mobileOpen?'up':'down'" />
          </button>
          <div class="op-list">
            <div class="op-tabs">
              <button
                :aria-pressed="!snapshot"
                :disabled="busy"
                @click="tab(false)"
              >
                本次结果 {{ rows.length }}
              </button>
              <button
                :aria-pressed="snapshot"
                :disabled="busy"
                @click="tab(true)"
              >
                我的词库 {{ saved.length }}
              </button>
            </div>
            <div class="op-row op-sort spread">
              <span>搜索量 / 环比</span>
              <select
                v-model="sort"
                v-single-select
                aria-label="排序"
              >
                <option value="searches">
                  搜索量高优先
                </option><option value="growth">
                  环比增幅优先
                </option><option value="cpc">
                  点击成本低优先
                </option><option value="opp">
                  机会指数高优先
                </option>
              </select>
            </div>
            <div
              ref="rail"
              class="op-terms"
            >
              <div
                v-for="t in list"
                :key="t.term"
                class="op-line"
                :class="{chosen:selected===t}"
              >
                <button
                  class="op-word"
                  :aria-pressed="selected===t"
                  :disabled="busy"
                  @click="pick(t)"
                >
                  <b>{{ t.term }}</b>
                  <span class="op-word-data"><span>{{ num(volume(t)) }}</span><span class="op-meter"><i :style="{width:100*(volume(t)??0)/max+'%'}" /></span>
                    <span :class="{'good':(t.searchesRatio??0)>0,'warn':(t.searchesRatio??0)<0}">{{ (t.searchesRatio??0)>0?'↑ ':(t.searchesRatio??0)<0?'↓ ':'' }}{{ num(t.searchesRatio==null?null:Math.abs(t.searchesRatio),'%') }}</span>
                  </span>
                </button>
                <button
                  class="op-star"
                  :aria-label="(savedKeys.has(t.term)?'取消收藏 ':'收藏 ')+t.term"
                  :aria-pressed="savedKeys.has(t.term)"
                  :disabled="busy||!can"
                  @click="keep(t)"
                >
                  <Icon name="star" />
                </button>
              </div>
              <p
                v-if="!list.length"
                class="op-surface"
              >
                {{ snapshot?'还没有收藏的关键词':'暂无匹配资料' }}
              </p>
            </div>
            <div
              v-if="paging&&last"
              class="op-row op-pages spread"
            >
              <button
                :disabled="busy||page===1"
                @click="query(last.local,page-1,true)"
              >
                上一页
              </button>第 {{ page }} 页
              <button
                :disabled="busy||!rows.length||page===100"
                @click="query(last.local,page+1,true)"
              >
                下一页 · {{ last.local?'本地':'按需' }}
              </button>
            </div>
            <div class="op-foot">
              <Icon name="stack" /> {{ snapshot?'我的词库 · 收藏时快照':(types[last?.kind||'']||'查询结果')+' · '+(source.result.value?.requests??0)+' 次外部查询' }}
            </div>
          </div>
        </aside>
        <div
          ref="body"
          class="op-body"
        >
          <div v-show="selected||pane==='trial'">
            <OpportunityDetail
              ref="detail"
              :source="source"
              @top="top"
            />
          </div>
          <section
            v-if="!selected&&pane!=='trial'"
            class="op-box op-page"
          >
            <h3>{{ snapshot?'我的词库':'暂无匹配资料' }}</h3><p>{{ report }}</p><div>
              <button
                class="op-soft"
                @click="open('edit')"
              >
                编辑关键词
              </button>
            </div>
          </section>
        </div>
      </div>
    </div>
  </section>
</template>
