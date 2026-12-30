<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {market,time,type Recent,type Term} from '@/api/market'
import {syncError} from '@/api/oalur'
import {vSingleSelect} from '@/directives/singleSelect'
import DatePicker from '../DatePicker.vue'
import Icon from '../WatchScanIcon.vue'
import AuthenticatedCatalogImage from '../AuthenticatedCatalogImage.vue'
import KeywordPicker from './KeywordPicker.vue'
import KeywordResults from './KeywordResults.vue'
import KeywordConfirm from './KeywordConfirm.vue'
import {splitAsins,type MarketWordsSource,type Search} from './useMarketWords'
import '@/styles/keywordResearch.css'
const {source}=defineProps<{source:MarketWordsSource}>()
const {can,asin,term,period,kind,types,exact,batch,byAsin,saved,error,busy,parts,recent,recentReady,note,clear,last,query,library,snapshot,preview}=source
const modes=[
 {name:'竞品反查',kind:'REVERSE',icon:'m12 2 9 5v10l-9 5-9-5V7ZM3 7l9 5 9-5m-9 5v10M7 5l9 5v4'},
 {name:'拓展相关词',kind:'MONTH',icon:'M5 4v12q0 2 2 2h12M5 8h13m-3-3 3 3-3 3m1 4 3 3-3 3'},
 {name:'精准查词',kind:'EXACT_MONTH',icon:'M22 12a10 10 0 1 1-20 0 10 10 0 0 1 20 0ZM17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0ZM12 12h.1'},
 {name:'词频与流量',kind:'FREQUENCY',icon:'M3 19v-7M9 19V4M15 19V8M21 19v-9'},
]
const tab=computed(()=>kind.value==='REVERSE'?0:byAsin.value?3:exact.value?2:1)
const weekly=computed(()=>kind.value.endsWith('WEEK'))
const customPeriod=ref(false)
// Match MarketQuery's US calendar. Saturday itself is excluded from the default.
const cycles=computed(()=>{
 const today=new Intl.DateTimeFormat('sv-SE',{timeZone:'America/Los_Angeles'}).format(new Date())
 const cursor=new Date(today+'T00:00:00Z')
 if(weekly.value)cursor.setUTCDate(cursor.getUTCDate()-cursor.getUTCDay()-1)
 else cursor.setUTCMonth(cursor.getUTCMonth()-1,1)
 return Array.from({length:12},()=>{
  const key=cursor.toISOString().slice(0,weekly.value?10:7)
  if(weekly.value)cursor.setUTCDate(cursor.getUTCDate()-7)
  else cursor.setUTCMonth(cursor.getUTCMonth()-1)
  return key
 })
})
const choicesByPeriod=computed(()=>period.value&&!cycles.value.includes(period.value)?[period.value,...cycles.value]:cycles.value)
function setPeriod(value?:string){
 customPeriod.value=false
 period.value=byAsin.value?'':value||cycles.value[0]!
}
setPeriod()
const panel=ref<'desk'|'edit'|'history'>('desk')
const initial=ref(true),buffer=ref('')
const picking=computed(()=>panel.value==='edit'||(!snapshot.value&&byAsin.value&&!last.value&&!asin.value))
const products=computed(()=>splitAsins(asin.value))
const comparisonNames=ref(new Map<string,string>())
const choices=computed(()=>Array.from(new Set([...comparisonNames.value.keys(),...products.value,...recent.value.map(r=>r.asin).filter(Boolean)])))
function choiceLabel(id:string){
 const title=comparisonNames.value.get(id)||parts.value.find(p=>p.asin===id)?.answer.product?.title
 return title?title.slice(0,20)+' · '+id:id
}
const lookupMode=computed(()=>tab.value===3)
const showTerms=computed(()=>!snapshot.value&&!byAsin.value)
const changed=computed(()=>last.value&&showTerms.value&&(last.value.kind!==kind.value||last.value.period!==period.value||last.value.term!==(exact.value?batch.value.join(','):term.value.trim())))
const drafts=new Map<number,Search>()
const comparisons=ref<Recent[]>([])
const history=computed(()=>[...comparisons.value,...recent.value])
const isCurrent=(n:number)=>!snapshot.value&&tab.value===n
function resetPanel(){
 panel.value='desk';error.value='';note.value='';preview.value=undefined
}
function back(){
 if(busy.value)return
 if(preview.value)preview.value=undefined
 else if(panel.value!=='desk')resetPanel()
 else if(snapshot.value)toggleLibrary()
}
function remember(){
 drafts.set(tab.value,{kind:kind.value,term:term.value,asin:asin.value,period:period.value,local:true})
}
function toggleLibrary(){
 if(busy.value)return
 resetPanel();library(!snapshot.value)
}
function toggleHistory(){
 const show=panel.value!=='history'
 resetPanel()
 if(show)panel.value='history'
}
function switchTo(index:number,entry?:Search,page=1){
 if(busy.value)return
 resetPanel()
 remember()
 if(snapshot.value)library(false)
 if(index===tab.value&&!entry)return
 const q=entry??drafts.get(index)
 const first=products.value[0]||choices.value[0]||''
 buffer.value=''
 clear()
 kind.value=q?.kind??modes[index]!.kind
 term.value=q?.term??'';asin.value=q?.asin??(index===3?first:'')
 setPeriod(q?.period)
 if(byAsin.value?asin.value:term.value)query(true,page)
}
function restore(row:Recent){
 const index=row.kind==='REVERSE'?0:row.kind.startsWith('EXACT')?2:['MONTH','WEEK'].includes(row.kind)?1:3
 switchTo(index,{kind:row.kind,term:row.term,asin:row.asin,period:row.period,local:true},row.page)
 note.value='已从最近查询恢复 · 仅查本地'
}
function carry(list:Term[],expand=false){
 if(!list.length||busy.value)return
 const tooLong=list.find(t=>t.term.length>140||/[,，\r\n\t]/.test(t.term))
 if(tooLong){error.value='请先编辑后再查词，每个词组限 140 字且不能包含分隔符。';return}
 const date=list[0]?.period??''
 const same=list.every(t=>t.period===date)
 const cycle=same?date:''
 switchTo(expand?1:2,{kind:(expand?'':'EXACT_')+(cycle.length===10?'WEEK':'MONTH'),term:list.map(t=>t.term).join(', '),period:cycle,asin:'',local:true})
 if(!error.value)note.value=(expand?'已带入词根 '+list[0]!.term:'已带入 '+list.length+' 词')+' · 预览本地数据'
}
function cycle(week:boolean){
 if(weekly.value===week)return
 kind.value=(exact.value?'EXACT_':'')+(week?'WEEK':'MONTH')
 setPeriod()
}
function single(id:string,mode=kind.value){
 switchTo(3,{kind:mode,term:'',asin:id,period:'',local:true})
}
function openPicker(){
 buffer.value=asin.value
 panel.value='edit'
}
function search(local:boolean){
 if(busy.value)return
 if(!byAsin.value&&!period.value)setPeriod()
 if(weekly.value&&new Date(period.value+'T00:00:00Z').getUTCDay()!==6){
  error.value='周查询请选择周六，或从最近周期中选择。'
  return
 }
 const previous=picking.value?{kind:kind.value,term:'',asin:buffer.value,period:'',local}:false
 query(local,1,previous)
 if(local&&!error.value)note.value='已读取本地数据，外部查询 0 次。'
}
function confirm(){
 const p=preview.value
 if(p)query(false,p.page,p.search,true)
}
watch(last,q=>{
 if(!q)return
 panel.value='desk'
 if(q.asin)asin.value=q.asin
 if(q.kind==='REVERSE')comparisonNames.value=new Map(parts.value.map(({asin,answer})=>[asin,answer.product?.title??'']))
 if(q.kind==='REVERSE'&&q.asin.includes(',')){
  const row={...q,page:1,label:splitAsins(q.asin).length+' 款对比 · '+q.asin,at:new Date().toISOString()}
  comparisons.value=[row,...comparisons.value.filter(r=>r.asin!==q.asin)].slice(0,5)
 }
})
watch(recent,items=>{
 if(!initial.value||asin.value||term.value||busy.value||last.value||snapshot.value||panel.value!=='desk'||tab.value!==0)return
 initial.value=false
 // Use only ASINs with existing reverse records to seed the first local comparison.
 const ids=Array.from(new Set(items.filter(r=>r.kind==='REVERSE').flatMap(r=>splitAsins(r.asin)))).slice(0,3)
 if(ids.length){asin.value=ids.join(',');query(true)}
})
const batchProgress=ref('')
async function collect(rows:Term[]){
 if(!can.value||busy.value||!rows.length)return
 const existing=new Set(saved.value.map(x=>x.key))
 const todo=rows.filter(r=>!existing.has(r.term))
 if(!todo.length){note.value='已全部收藏';return}
 await source.run(async()=>{
  let done=0
  try{
   for(const t of todo){
    batchProgress.value='正在收藏 '+(done+1)+' / '+todo.length
    await market.save('TERM',t.term,t)
    done++
   }
  }catch(e){error.value='已新增 '+done+' 词，剩余 '+(todo.length-done)+' 词未确认，可重试。'+syncError(e)}
  finally{
   batchProgress.value=''
   try{saved.value=await market.mine<Term>('TERM')}
   catch{error.value+=' 词库刷新失败，请重新打开页面核对。'}
  }
  if(!error.value)note.value='已新增 '+done+' 词'+(todo.length<rows.length?'，跳过已收藏 '+(rows.length-todo.length)+' 词':'')
 })
}
</script>
<template>
  <section
    class="kw-desk"
    aria-label="关键词研究 · 美国站"
    @pointerdown.capture.once="initial=false"
    @keydown.capture.once="initial=false"
    @keydown.esc="back"
  >
    <section class="sheet kw-query">
      <div class="modes line">
        <div class="lane">
          <button
            v-for="(mode,i) in modes"
            :key="mode.kind"
            :aria-pressed="isCurrent(i)"
            :disabled="busy"
            @click="switchTo(i)"
          >
            <svg
              width="16"
              height="16"
              viewBox="0 0 24 24"
              stroke="currentColor"
              stroke-width="1.8"
              fill="none"
              stroke-linecap="round"
              stroke-linejoin="round"
              aria-hidden="true"
            ><path :d="mode.icon" /></svg>{{ mode.name }}
          </button>
        </div>
        <div class="end line compact">
          <button
            class="quiet"
            :class="{alt:panel==='history'}"
            :disabled="busy"
            @click="toggleHistory"
          >
            <Icon name="clock" />最近查询
          </button><span class="vert" />
          <button
            :class="{alt:snapshot}"
            :disabled="busy"
            @click="toggleLibrary"
          >
            <Icon name="star" />我的词库 <span class="count">{{ saved.length }}</span>
          </button>
          <small class="site">美国站</small>
        </div>
      </div>
      <KeywordConfirm
        v-if="preview"
        :request="preview"
        :busy="busy"
        :can="can"
        @cancel="back"
        @confirm="confirm"
      />
      <div
        v-else-if="panel==='history'"
        class="pad"
      >
        <div class="line">
          <h3>最近查询</h3><small>只读本地记录</small><button
            class="out end"
            :disabled="busy"
            @click="back"
          >
            <Icon name="back" />返回
          </button>
        </div>
        <p
          v-if="!history.length"
          class="empty"
        >
          暂无已入库查询
        </p>
        <button
          v-for="(r,i) in history"
          :key="i"
          class="rec og-recent"
          :disabled="busy"
          @click="restore(r)"
        >
          <small>{{ types[r.kind] }}</small><b class="grow">{{ r.label }}</b><small>{{ r.period }} {{ r.page>1?'第 '+r.page+' 页 · ':'' }}{{ time(r.at) }}</small><Icon name="next" />
        </button>
      </div>
      <div
        v-else-if="picking&&initial&&!recentReady"
        class="pad"
        role="status"
      >
        正在读取最近查询…
      </div>
      <KeywordPicker
        v-else-if="picking"
        v-model="buffer"
        :single="lookupMode"
        :busy="busy"
        :back="!!last||!!asin"
        @close="back"
        @local="search(true)"
      >
        <button
          class="out"
          :disabled="busy"
          @click="search(true)"
        >
          仅查本地
        </button>
        <button
          v-if="can"
          class="main"
          :disabled="busy"
          @click="search(false)"
        >
          按需查询
        </button>
      </KeywordPicker>
      <div
        v-else-if="snapshot"
        class="sources line"
      >
        <b>我的词库 · {{ saved.length }} 词</b><small>收藏时的快照</small>
        <button
          class="out end"
          :disabled="busy"
          @click="toggleLibrary"
        >
          <Icon name="back" />返回研究
        </button>
      </div>
      <div
        v-else
        class="sources line"
      >
        <template v-if="tab===0">
          <div
            class="products"
            :style="{'--columns':Math.min(3,products.length)}"
          >
            <div
              v-for="(id,k) in products"
              :key="id"
              class="product"
            >
              <AuthenticatedCatalogImage
                :image-url="parts[k]?.answer.product?.imageUrl"
                :alt="id"
              />
              <div class="grow">
                <div class="line compact">
                  <span
                    class="tag"
                    :class="'a'+k"
                  >{{ 'ABCDEF'[k] }}</span>
                  <b
                    class="cut"
                    :title="parts[k]?.answer.product?.title"
                  >{{ parts[k]?.answer.product?.title||parts[k]?.answer.product?.brand||'暂无标题' }}</b>
                </div>
                <small>{{ id }} <span
                  v-if="parts[k]?.failure"
                  class="neg"
                >失败</span><span
                  v-else-if="parts[k]?.answer.state==='MISS'"
                  class="neg"
                >待查</span><span
                  v-else-if="parts[k]&&['EMPTY','STALE'].includes(parts[k]!.answer.state)"
                  class="neg"
                >{{ parts[k]?.answer.data?'历史':'无数据' }}</span></small>
              </div>
            </div>
          </div>
          <button
            class="out end"
            :disabled="busy"
            @click="openPicker"
          >
            <svg
              width="14"
              height="14"
              viewBox="0 0 24 24"
              stroke="currentColor"
              stroke-width="1.8"
              fill="none"
              aria-hidden="true"
            ><path d="m14 5 5 5m-16 11 5-1L21 7a2 2 0 0 0 0-3l-1-1a2 2 0 0 0-3 0L4 16Z" /></svg>编辑竞品
          </button>
        </template>
        <template v-else-if="lookupMode">
          <AuthenticatedCatalogImage
            :image-url="parts[0]?.answer.product?.imageUrl"
            :alt="asin"
          />
          <label class="line"><b>单款 ASIN</b>
            <select
              v-single-select
              aria-label="选择单款商品"
              :disabled="busy"
              :value="asin"
              @change="single(($event.target as HTMLSelectElement).value)"
            >
              <option
                v-for="id in choices"
                :key="id"
                :value="id"
              >{{ choiceLabel(id) }}</option>
            </select>
          </label>
          <button
            class="link"
            :disabled="busy"
            @click="openPicker"
          >
            输入 ASIN
          </button>
          <span class="end" />
        </template>
        <template v-else>
          <div class="modeform">
            <template v-if="exact">
              <textarea
                v-model="term"
                class="word-input"
                :disabled="busy"
                rows="2"
                aria-label="批量精准查词"
                placeholder="粘贴关键词，使用逗号、换行或制表符分隔"
                @keydown.ctrl.enter.prevent="search(true)"
                @keydown.meta.enter.prevent="search(true)"
              />
              <small :class="{neg:batch.length>500}">去重后 {{ batch.length }} / 500 词 · {{ batch.length>500?'请拆分查询':'最多 '+Math.ceil(batch.length/100)+' 批' }}</small>
            </template>
            <input
              v-else
              v-model="term"
              :disabled="busy"
              aria-label="种子词"
              placeholder="输入一个种子词"
              maxlength="140"
              @keyup.enter="search(true)"
            >
          </div>
          <div class="seg">
            <button
              :disabled="busy"
              :aria-pressed="!weekly"
              @click="cycle(false)"
            >
              按月
            </button>
            <button
              :disabled="busy"
              :aria-pressed="weekly"
              @click="cycle(true)"
            >
              按周
            </button>
          </div>
          <select
            v-if="!customPeriod"
            v-single-select
            :value="period"
            aria-label="统计周期"
            :disabled="busy"
            @change="($event.target as HTMLSelectElement).value==='custom'?customPeriod=true:setPeriod(($event.target as HTMLSelectElement).value)"
          >
            <option
              v-for="p in choicesByPeriod"
              :key="p"
              :value="p"
            >
              {{ weekly?p+' 周六':p.slice(0,4)+' 年 '+Number(p.slice(5))+' 月' }}
            </option>
            <option value="custom">
              自选周期…
            </option>
          </select>
          <div
            v-else
            class="line compact custom-period"
          >
            <label v-if="weekly">周六<DatePicker
              v-model="period"
              :disabled="busy"
              placeholder="上一个周六"
            /></label>
            <input
              v-else
              v-model="period"
              :disabled="busy"
              type="month"
              aria-label="统计月份"
            >
            <button
              class="link"
              :disabled="busy"
              @click="setPeriod()"
            >
              最近周期
            </button>
          </div>
        </template>
        <div class="line compact">
          <button
            class="out"
            :disabled="busy"
            @click="search(true)"
          >
            仅查本地
          </button>
          <button
            v-if="can"
            class="main"
            :disabled="busy"
            @click="search(false)"
          >
            按需查询
          </button>
        </div>
      </div>
    </section>
    <div
      v-if="error||busy||note||changed"
      class="line msg"
      :class="{neg:error}"
      role="status"
    >
      <span class="grow">{{ busy?batchProgress||'正在读取…':error||(changed?'输入已修改，下方仍是上次查询结果。':note) }}</span>
      <button
        v-if="!busy&&((note&&!changed)||error)"
        aria-label="关闭提示"
        @click="note='';error=''"
      >
        <Icon name="close" />
      </button>
    </div>
    <KeywordResults
      v-show="panel==='desk'&&!preview&&!picking"
      :source="source"
      :collect="collect"
      @carry="carry"
      @traffic="single(asin,$event)"
    />
  </section>
</template>
