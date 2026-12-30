<script setup lang="ts">
import {computed,nextTick,onActivated,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import {RouterLink} from 'vue-router'
import {num,receipt,time,usd,type Term} from '@/api/market'
import {vSingleSelect} from '@/directives/singleSelect'
import Icon from '../WatchScanIcon.vue'
import {keywordId,type MarketWordsSource} from './useMarketWords'
import {useKeywordTable,volume,clickCost,sortOptions} from './useKeywordTable'
const {source,collect}=defineProps<{source:MarketWordsSource;collect:(rows:Term[])=>Promise<void>}>()
defineEmits<{carry:[terms:Term[],expand?:boolean];traffic:[kind:string]}>()
const {can,saved,words,parts,busy,error,last,snapshot,query,keep,result,resultKind,traffic,distribution,report,page:remotePage}=source
const {reverse,columns,incomplete,filters,scope,rank,count,picked,keys,visible,ordered,expanded,sort,ascending,sortBy,maxVolume,page,pages,pageNumbers,checked,toggle,selectPage,destination}=useKeywordTable(source)
const info=ref(false)
const dense=computed(()=>columns.value.length>3)
const savedKeys=computed(()=>new Set(saved.value.map(t=>t.key)))
const discovery=computed(()=>['MONTH','WEEK'].includes(resultKind.value))
const hasMore=computed(()=>words.value.length>0&&remotePage.value<100)
const pending=computed(()=>parts.value.some(p=>p.failure))
const calls=computed(()=>parts.value.reduce((n,p)=>n+p.answer.requests,0))
const old=computed(()=>parts.value.some(p=>p.answer.state==='STALE'||p.answer.state==='EMPTY'&&!!p.answer.data))
const stamp=computed(()=>{
 const times=parts.value.flatMap(p=>p.answer.observedAt?[p.answer.observedAt]:[]).sort()
 return times.length?time(times[0])+(times[0]!==times.at(-1)?' 起':''):''
})
const heading=computed(()=>snapshot.value?'收藏快照':(last.value?discovery.value:!source.exact.value)?'相关词':'精准词')
const shownPeriod=computed(()=>words.value[0]?.period||last.value?.period)
const details=computed(()=>parts.value.map(p=>p.failure?'读取失败 · '+p.failure:receipt(p.answer)))
const indicators=[['growth','环比'],['purchase','购买率'],['share','前三点击 / 转化'],['cost','CPC'],['opportunity','机会指数']] as const
const blank=(v:number|undefined)=>v==null?'—':num(v)
const trend=(n?:number)=>n==null?'—':(n>0?'↑ ':n<0?'↓ ':'')+num(Math.abs(n),'%')
const arrow=(key:string)=>sort.value===key?ascending.value?' ↑':' ↓':''
const rowFor=(i:number,t:Term)=>columns.value[i]?.index.get(keywordId(t.term))
function rankText(i:number,t:Term,kind:'organic'|'sponsored'){
 const row=rowFor(i,t)
 if(!row)return columns.value[i]?.unavailable?'待查':'—'
 return row[kind]??'未标'
}
function topTen(i:number,t:Term){
 const position=rowFor(i,t)?.[rank.value]
 return position!=null&&position>=1&&position<=10
}
function expand(t:Term){expanded.value=expanded.value===t.term?'':t.term}
async function saveSelected(){
 await collect(picked.value)
 picked.value=error.value?picked.value.filter(t=>!savedKeys.value.has(t.term)):[]
}
const viewport=ref<HTMLElement>(),colspan=ref(1)
let observer:ResizeObserver|undefined,offset=0
function measure(){
 const columns=viewport.value?.querySelectorAll('thead th')
 if(columns)colspan.value=Array.from(columns).filter(cell=>cell.getClientRects().length).length||columns.length
}
onMounted(()=>{
 if(typeof ResizeObserver!=='undefined'&&viewport.value){
  observer=new ResizeObserver(measure)
  observer.observe(viewport.value)
 }
})
onBeforeUnmount(()=>observer?.disconnect())
onActivated(()=>{if(viewport.value)viewport.value.scrollTop=offset})
watch([expanded,visible],measure,{flush:'post'})
watch([page,scope,sort,ascending,last,snapshot],()=>{
 info.value=false
 if(viewport.value)viewport.value.scrollTop=0
 offset=0
})
watch(expanded,async word=>{
 if(!word)return
 await nextTick()
 const box=viewport.value,row=box?.querySelector('.expanded')
 if(!box||!row)return
 const top=row.getBoundingClientRect().top
 const bottom=row.nextElementSibling?.getBoundingClientRect().bottom??top
 if(getComputedStyle(box).overflowY==='visible'){
  if(bottom>window.innerHeight)row.scrollIntoView?.({block:'start'})
  return
 }
 const available=box.getBoundingClientRect()
 const delta=Math.min(top-available.top-38,bottom-available.bottom)
 if(delta>0)box.scrollTop+=delta
})
</script>
<template>
  <section
    class="sheet kw-results"
    @keydown.esc="info=false"
  >
    <div
      v-show="info"
      class="pad stack"
    >
      <div class="line">
        <h3>数据说明</h3><button
          class="out end"
          @click="info=false"
        >
          <Icon name="back" />返回词表
        </button>
      </div>
      <div class="well stack">
        <div class="line">
          <b>鸥鹭 · 美国站</b><small>{{ snapshot?'收藏时的快照':shownPeriod }}</small><b class="end pos">{{ snapshot||last?.local?'本地读取':'按需查询' }} · 外查 {{ pending?'次数待核对':(snapshot?0:calls)+' 次' }}</b>
        </div>
        <template v-if="!snapshot">
          <div
            v-for="(p,i) in parts"
            :key="p.asin"
            class="line"
          >
            <template v-if="p.asin">
              <span
                class="tag"
                :class="'a'+i"
              >{{ 'ABCDEF'[i] }}</span><b>{{ p.answer.product?.title }}</b>{{ p.asin }}
            </template>
            <b
              v-if="reverse"
              class="end"
            >{{ columns[i]?.index.size }} 个词</b>
            <small class="receipt">{{ details[i] }}</small>
          </div>
        </template>
      </div>
      <template v-if="reverse">
        <b>排名怎么读</b>
        <p>每款只比较反查结果的前 100 词。蓝底表示排名前 10，「—」代表本次未返回该词，「未标」代表有该词但缺少对应排名。「待查」代表这款商品缺少可对比的资料。</p>
        <p>共同词出现在所有商品中。单款词只在一款中出现。部分共有指至少两款出现，但未覆盖所有款。</p>
        <p>搜索量、日均和 CPC 取首个命中商品的词级数据，不跨商品相加。流量词不能证明商品成交。</p>
      </template>
      <p v-else-if="traffic">
        占比按接口返回值展示。流量分组缺少名称时保留原类型代码。
      </p>
      <p v-else>
        购买率和前三商品份额反映该词在统计周期内的整体表现，机会指数沿用鸥鹭口径。缺少数据时显示「—」，零值按 0 展示。
      </p>
    </div>
    <div
      v-if="!info&&picked.length"
      class="bar line multi"
    >
      <strong>已选 {{ picked.length }} 词</strong>
      <button
        class="quiet"
        :disabled="busy"
        @click="picked=[]"
      >
        取消选择
      </button>
      <div class="line end">
        <button
          v-if="can"
          class="out"
          :disabled="busy"
          @click="saveSelected"
        >
          <Icon name="star" />批量收藏
        </button>
        <button
          class="main"
          :disabled="busy"
          @click="$emit('carry',picked)"
        >
          带去精准查词 →
        </button>
      </div>
    </div>
    <div
      v-else-if="!info"
      class="bar line"
    >
      <template v-if="reverse">
        <div class="line filters compact">
          <button
            v-for="f in filters"
            :key="f.key"
            :aria-pressed="scope===f.key"
            @click="scope=f.key"
          >
            {{ f.name }} <span>{{ f.rows.length }}</span>
          </button>
        </div>
        <div class="seg end">
          <button
            :aria-pressed="rank==='organic'"
            @click="rank='organic'"
          >
            自然位
          </button>
          <button
            :aria-pressed="rank==='sponsored'"
            @click="rank='sponsored'"
          >
            广告位
          </button>
        </div>
      </template>
      <template v-else-if="traffic">
        <div class="seg">
          <button
            :aria-pressed="!distribution"
            :disabled="busy"
            @click="$emit('traffic','FREQUENCY')"
          >
            词频
          </button><button
            :aria-pressed="distribution"
            :disabled="busy"
            @click="$emit('traffic','DISTRIBUTION')"
          >
            流量分布
          </button>
        </div>
        <small class="end">{{ last?.asin }} · 单款统计</small>
      </template>
      <template v-else>
        <h3>{{ heading }} · {{ words.length }}</h3><small>{{ snapshot?'各词按收藏时记录展示':shownPeriod }}</small>
        <span class="end" />
        <select
          v-single-select
          :value="sort"
          aria-label="关键词排序"
          @change="sortBy(($event.target as HTMLSelectElement).value,false)"
        >
          <option
            v-for="(name,key) in sortOptions"
            :key="key"
            :value="key"
          >
            {{ sort===key&&(key==='cost'?!ascending:ascending)?(key==='cost'?'高 CPC 优先':name.replace('优先','升序')):name }}
          </option>
        </select>
      </template>
      <button
        class="quiet"
        @click="info=true"
      >
        <svg
          width="15"
          height="15"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
        ><path d="M22 12a10 10 0 1 0-20 0 10 10 0 0 0 20 0ZM12 11v5m0-9v1" /></svg>数据说明
      </button>
    </div>
    <div
      v-if="!info&&!snapshot&&words.length"
      class="kw-status"
    >
      <p
        v-if="incomplete"
        class="fail"
      >
        部分竞品{{ pending?'读取失败':'暂无数据' }}，暂不区分共同词和单款词。请在数据说明中核对。
      </p>
      <p
        v-if="old"
        class="fail"
      >
        含历史数据，请核对采集时间。
      </p>
      <p
        v-if="result?.note&&!reverse"
        class="minor"
      >
        {{ result.note }}
      </p>
    </div>
    <div
      v-if="!info&&!visible.length"
      class="empty"
    >
      <template v-if="busy">
        正在读取…
      </template>
      <template v-else-if="snapshot">
        还没有收藏，点关键词旁的星标即可保存。
      </template>
      <template v-else-if="scope!=='all'">
        当前条件没有匹配词 <button
          class="link"
          @click="scope='all'"
        >
          查看全部
        </button>
      </template>
      <template v-else>
        {{ report||'输入关键词后可先查本地，或从最近查询和我的词库中选词。' }}
      </template>
    </div>
    <div
      v-show="!info&&visible.length"
      ref="viewport"
      class="kw-scroll"
      @scroll="offset=($event.target as HTMLElement).scrollTop"
    >
      <table
        v-if="traffic"
        class="tbl traffic-table"
        :aria-label="distribution?'流量分布':'词频'"
      >
        <thead>
          <tr>
            <th class="left">
              {{ distribution?'流量类型':'词根' }}
            </th><th>数量</th><th>占比</th><th
              v-if="!distribution"
              class="actions"
            >
              操作
            </th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="(t,i) in visible"
            :key="i"
          >
            <td class="left">
              <b v-if="distribution">{{ t.term }}</b><button
                v-else
                class="link"
                :disabled="busy"
                @click="$emit('carry',[t],true)"
              >
                {{ t.term }} ↗
              </button>
            </td>
            <td>{{ num(t.count) }}</td>
            <td>
              <div class="volume">
                <span
                  v-if="t.per!=null"
                  class="gauge"
                ><i :style="{width:Math.min(100,Math.max(0,t.per))+'%'}" /></span><strong>{{ num(t.per,'%') }}</strong>
              </div>
            </td>
            <td
              v-if="!distribution"
              class="actions"
            >
              <button
                class="fav"
                :class="{on:savedKeys.has(t.term)}"
                :disabled="!can||busy"
                :aria-label="(savedKeys.has(t.term)?'取消收藏 ':'收藏 ')+t.term"
                @click="keep(t)"
              >
                <Icon name="star" />
              </button>
              <RouterLink
                class="act"
                :to="destination(t)"
              >
                分析 ↗
              </RouterLink>
              <RouterLink
                class="act"
                :to="{path:'/selection/search',query:{term:t.term}}"
              >
                搜相关产品
              </RouterLink>
            </td>
          </tr>
        </tbody>
      </table>
      <table
        v-else
        class="tbl"
        :class="{dense}"
        :aria-label="reverse?'反查流量词':heading"
      >
        <thead>
          <tr>
            <th class="ck">
              <label><input
                type="checkbox"
                :checked="!!checked&&checked===visible.length"
                :indeterminate="checked>0&&checked<visible.length"
                :disabled="busy"
                aria-label="全选当前页"
                @change="selectPage"
              ></label>
            </th>
            <th class="left name">
              关键词
            </th>
            <th class="vol">
              <button
                class="sorting"
                :class="{current:sort==='volume'}"
                @click="sortBy('volume')"
              >
                搜索量{{ arrow('volume') }}
              </button>
            </th>
            <template v-if="reverse">
              <th
                v-if="!dense"
                class="day desktop"
              >
                日均
              </th>
              <th class="cpc desktop">
                <button
                  class="sorting"
                  :class="{current:sort==='cost'}"
                  @click="sortBy('cost')"
                >
                  CPC{{ arrow('cost') }}
                </button>
              </th>
              <th
                v-for="(c,i) in columns"
                :key="c.asin"
                class="ordinal desktop"
              >
                <button
                  class="sorting"
                  :class="{current:sort===c.asin}"
                  :title="(c.title||'')+' · '+c.asin"
                  :aria-label="c.asin+' 排名排序'"
                  @click="sortBy(c.asin)"
                >
                  <span class="ordtag"><span
                    class="tag"
                    :class="'a'+i"
                  >{{ c.letter }}</span><span
                    v-if="!dense"
                    class="shortName"
                  >{{ c.short }}</span></span>{{ arrow(c.asin) }}
                </button>
              </th>
            </template>
            <template v-else>
              <th
                v-for="[field,title] in indicators"
                :key="field"
                class="desktop"
                :class="field==='share'?'share':field==='cost'?'cpc':'short'"
              >
                <template v-if="field==='share'">
                  {{ title }}
                </template>
                <button
                  v-else
                  class="sorting"
                  :class="{current:sort===field}"
                  @click="sortBy(field)"
                >
                  {{ title }}{{ arrow(field) }}
                </button>
              </th>
            </template>
            <th class="actions">
              操作
            </th>
          </tr>
        </thead>
        <tbody>
          <template
            v-for="t in visible"
            :key="t.term"
          >
            <tr
              class="word"
              :class="{expanded:expanded===t.term}"
              @click="expand(t)"
            >
              <td
                class="ck"
                @click.stop
              >
                <label><input
                  type="checkbox"
                  :checked="keys.has(t.term)"
                  :disabled="busy"
                  :aria-label="'选择 '+t.term"
                  @change="toggle(t)"
                ></label>
              </td>
              <td class="name left">
                <button
                  class="wordbtn"
                  :aria-expanded="expanded===t.term"
                >
                  <Icon :name="expanded===t.term?'down':'next'" />{{ t.term }}
                </button>
                <div class="mobile">
                  <template v-if="reverse">
                    <span
                      v-for="(c,i) in columns"
                      :key="c.asin"
                      class="ordtag"
                    ><span
                      class="tag"
                      :class="'a'+i"
                    >{{ c.letter }}</span><span
                      class="rank"
                      :class="{topten:topTen(i,t)}"
                    >{{ rankText(i,t,rank) }}</span></span>
                  </template>
                  <template v-else>
                    {{ trend(t.searchesRatio) }} · {{ usd(clickCost(t)) }}
                  </template>
                </div>
              </td>
              <td>
                <div class="volume">
                  <span
                    v-if="volume(t)!=null"
                    class="gauge"
                  ><i :style="{width:(volume(t)??0)/maxVolume*100+'%'}" /></span><strong>{{ blank(volume(t)) }}</strong>
                </div>
              </td>
              <template v-if="reverse">
                <td
                  v-if="!dense"
                  class="day desktop"
                >
                  {{ num(t.avgDaily) }}
                </td>
                <td class="desktop">
                  {{ usd(clickCost(t)) }}
                </td>
                <td
                  v-for="(c,i) in columns"
                  :key="c.asin"
                  class="ordinal desktop"
                >
                  <span
                    class="rank"
                    :class="{topten:topTen(i,t),no:!rowFor(i,t)}"
                  >{{ rankText(i,t,rank) }}</span>
                </td>
              </template>
              <template v-else>
                <td
                  class="desktop"
                  :class="{pos:(t.searchesRatio??0)>0,neg:(t.searchesRatio??0)<0}"
                >
                  {{ trend(t.searchesRatio) }}
                </td>
                <td class="desktop">
                  {{ num(t.purchaseRatio,'%') }}
                </td><td class="desktop share">
                  {{ num(t.topClickRatio,'%') }} / {{ num(t.topConvertRatio,'%') }}
                </td>
                <td class="desktop">
                  {{ usd(clickCost(t)) }}
                </td><td class="desktop">
                  <b>{{ num(t.oppIndex) }}</b>
                </td>
              </template>
              <td
                class="actions"
                @click.stop
              >
                <div class="line">
                  <button
                    class="fav"
                    :class="{on:savedKeys.has(t.term)}"
                    :aria-pressed="savedKeys.has(t.term)"
                    :disabled="busy||!can"
                    :aria-label="(savedKeys.has(t.term)?'取消收藏 ':'收藏 ')+t.term"
                    @click="keep(t)"
                  >
                    <Icon name="star" />
                  </button>
                  <RouterLink
                    class="act"
                    :to="destination(t)"
                    :aria-label="'机会分析 '+t.term"
                  >
                    分析 <span class="desktop">↗</span>
                  </RouterLink>
                </div>
              </td>
            </tr>
            <tr
              v-if="expanded===t.term"
              class="inline"
            >
              <td :colspan="colspan">
                <div class="stack inset">
                  <div class="line">
                    <b>{{ reverse?(incomplete?'已命中 '+count(t)+' 款 · 对照不完整':'覆盖 '+count(t)+' / '+columns.length+' 款'):'关键词详情' }}</b>
                    <small v-if="reverse">日均搜索 {{ num(t.avgDaily) }} · CPC {{ usd(clickCost(t)) }}</small>
                    <small v-else>{{ t.period||'接口周期未标明' }} {{ t.reported&&t.reported!==t.period?' · 接口标注时间 '+t.reported:'' }}</small>
                    <div class="line compact end">
                      <RouterLink
                        class="out"
                        :to="{path:'/selection/search',query:{term:t.term}}"
                      >
                        <Icon name="search" />搜相关产品
                      </RouterLink>
                      <button
                        v-if="reverse||snapshot"
                        class="alt"
                        :disabled="busy"
                        @click="$emit('carry',[t])"
                      >
                        精准查词
                      </button>
                      <RouterLink
                        class="main"
                        :to="destination(t)"
                      >
                        机会分析 ↗
                      </RouterLink>
                    </div>
                  </div>
                  <template v-if="reverse">
                    <div
                      v-for="(c,i) in columns"
                      :key="c.asin"
                      class="line compact"
                    >
                      <span
                        class="tag"
                        :class="'a'+i"
                      >{{ c.letter }}</span><b class="grow">{{ c.title||'暂无标题' }}</b><small>{{ c.asin }}</small><small
                        v-if="c.stale"
                        class="neg"
                      >历史</small>
                      <div class="line compact end">
                        <template v-if="rowFor(i,t)">
                          <small>自然位</small><span class="rank">{{ rankText(i,t,'organic') }}</span><small>广告位</small><span class="rank">{{ rankText(i,t,'sponsored') }}</span>
                        </template>
                        <small v-else>{{ c.unavailable?'暂无可对比资料':'前 100 词未返回' }}</small>
                      </div>
                    </div>
                    <small>来源为各款前 100 个流量词。搜索量和 CPC 取首个命中商品，不能据此判断单款成交。</small>
                  </template>
                  <template v-else>
                    <div class="line">
                      <span>搜索排名 <b>{{ t.searchesRank==null?'—':'#'+num(t.searchesRank) }}</b></span><span>购买率 <b>{{ num(t.purchaseRatio,'%') }}</b></span><span>前三点击 <b>{{ num(t.topClickRatio,'%') }}</b></span><span>前三转化 <b>{{ num(t.topConvertRatio,'%') }}</b></span><span>CPC <b>{{ usd(clickCost(t)) }}</b></span><span>机会指数 <b>{{ num(t.oppIndex) }}</b></span>
                    </div>
                    <small v-if="snapshot">收藏时间 {{ time(saved.find(row=>row.key===t.term)?.at) }} · 日均 {{ num(t.avgDaily) }} · 自然 / 广告位 {{ num(t.organic) }} / {{ num(t.sponsored) }} · 词频 {{ num(t.count) }} · 占比 {{ num(t.per,'%') }}</small>
                    <small v-else-if="volume(t)!=null">本词搜索量占当前批次最高值的 {{ num(100*(volume(t)??0)/maxVolume,'%') }}</small>
                  </template>
                </div>
              </td>
            </tr>
          </template>
        </tbody>
      </table>
    </div>
    <div
      v-if="!info&&(last||snapshot)"
      class="foot line"
    >
      <span class="line compact"><Icon name="stack" />{{ snapshot?'我的词库 · 收藏时快照':'鸥鹭 · '+(last?.local?'本地快照':pending?'请求次数待核对':'外查 '+calls+' 次') }}<template v-if="!snapshot&&stamp"><span class="vert" />{{ stamp }}</template></span>
      <span
        v-if="reverse"
        class="end desktop"
      >蓝底为前 10 位 · — 未命中 · 未标为缺少排名</span>
      <div
        v-if="discovery&&last"
        class="line compact"
      >
        <button
          :disabled="busy||remotePage===1"
          @click="query(last.local,remotePage-1,true)"
        >
          上一批
        </button>
        <span>第 {{ remotePage }} 批</span>
        <button
          :disabled="busy||!hasMore"
          @click="query(last.local,remotePage+1,true)"
        >
          下一批 · {{ last.local?'本地':'按需' }}
        </button>
      </div>
      <div class="line pages compact end">
        <span>共 {{ ordered.length }} {{ traffic?'项':'词' }}</span>
        <template v-if="pages>1">
          <button
            class="out"
            aria-label="上一页"
            :disabled="page===1"
            @click="page--"
          >
            <Icon name="prev" />
          </button>
          <button
            v-for="i in pageNumbers"
            :key="i"
            class="num"
            :aria-pressed="page===i"
            @click="page=i"
          >
            {{ i }}
          </button>
          <button
            class="out"
            aria-label="下一页"
            :disabled="page===pages"
            @click="page++"
          >
            <Icon name="next" />
          </button>
        </template>
      </div>
    </div>
  </section>
</template>
