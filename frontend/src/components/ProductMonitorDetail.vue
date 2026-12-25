<script setup lang="ts">
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import { monitorInsight, screeningText } from './oalur/monitorInsight'
import CandidateDemand from './launch/CandidateDemand.vue'
import MarketHistory from './oalur/MarketHistory.vue'
import { timeline } from './oalur/demand'
import { monitorMarket } from './oalur/monitorMarket'
import type { OalurData } from '@/api/oalur'
import { beijingDateTime } from '@/utils/dateTime'


import MonitorImageGallery from './MonitorImageGallery.vue'
import { monitorImages } from '@/utils/monitorImages'
import { session } from '@/state/session'
import { computed, ref, watch, onBeforeUnmount, onMounted } from 'vue'
import type { MonitorTarget, MonitorSnapshot } from '@/api/monitoring'
import ListPagination from './ListPagination.vue'
import MonitoringPencil from './MonitoringPencil.vue'
const props=defineProps<{reviewIndex?:number;reviewCount?:number;marketLoading?:boolean;market?:OalurData|undefined;target:MonitorTarget;history:MonitorSnapshot[];historyPage:number;historyTotal:number;loading:boolean;busy:boolean;pending:boolean;collectionEnabled:boolean;collectionLabel:string;collectionReason?:string|null}>()
const emit=defineEmits<{back:[];move:[delta:number];candidate:[];toggle:[];collect:[];manual:[];page:[number];edit:[field:'remark'|'sales30Days',event:Event]}>()
const tab=ref<'overview'|'history'|'demand'>()
watch(()=>props.target.id,()=>{tab.value=undefined})
const labels:Record<string,string>={title:'标题',brand:'品牌',imageUrl:'商品主图',imageUrls:'商品图片',bullets:'五点描述',price:'价格',currency:'币种',availability:'可售状态',rating:'星级评分',ratingCount:'评分数',smallCategoryRank:'小类目排名',largeCategoryRank:'大类目排名',listedAt:'亚马逊首次可用日期',dimensions:'产品尺寸',weight:'重量'}
const decisions:Record<string,string>={PENDING:'等待首次采集',BASELINE:'首次建档',SOURCE_BASELINE:'来源切换',CHANGED:'发现变化',UNCHANGED:'无变化',PARTIAL:'部分观测',FAILED:'更新失败',OUT_OF_ORDER:'旧观测未采纳'}
const groups=[{title:'商品资料',fields:['brand','listedAt','dimensions','weight']},{title:'类目排名',fields:['smallCategoryRank','largeCategoryRank']}]
const time=(value:string|null)=>value?beijingDateTime(value):'—'
const value=(item:unknown)=>item===undefined?'未观测':item===null?'未知':Array.isArray(item)?item.join('\n')||'明确为空':item==='AVAILABLE'?'可售':item==='UNAVAILABLE'?'不可售':String(item)
const source=(name:string|null)=>name==='EXTERNAL:apify-amazon-us'?'Apify · 亚马逊':name==='EXTERNAL:amazon-public-us'?'亚马逊前台':name==='MANUAL'?'人工观测':name==='SYNTHETIC'?'合成演示':name?.startsWith('EXTERNAL:')?'外部观测':'暂无数据'
const summary=computed(()=>monitorMarket(props.target,props.market))
const fields=computed(()=>summary.value.fields)
function fieldText(key:string){return value((fields.value as Record<string,unknown>)[key])}
const insight=computed(()=>monitorInsight(summary.value))
const researchTitle = computed(() => {
  const data = summary.value.data
  if (!data) return ''
  const trend = [true, false].some(monthly => timeline(data, monthly).some(point => point.value != null))
  if (data.keywords?.length) return trend ? '销量与关键词' : '搜索关键词'
  return trend ? '销量趋势' : ''
})
const hasResearch = computed(() => !!researchTitle.value)
const view=computed(()=>tab.value==='history'?'history':hasResearch.value&&tab.value!=='overview'?'demand':'overview')
const expandedTitle=ref(false), clippedTitle=ref(false), heading=ref<HTMLElement>()
let observer: ResizeObserver | undefined
function checkTitle(){
  if(!expandedTitle.value && heading.value)clippedTitle.value=heading.value.scrollHeight>heading.value.clientHeight+1
}
onMounted(()=>{
  if(heading.value&&typeof ResizeObserver!=='undefined'){
    observer=new ResizeObserver(checkTitle)
    observer.observe(heading.value)
  }
  checkTitle()
})
onBeforeUnmount(()=>observer?.disconnect())
watch([()=>fields.value.title,expandedTitle],checkTitle,{flush:'post'})
const dates=computed(()=>insight.value.dates())
const latestMonths=computed(()=>insight.value.series.filter(p=>p.value!=null))
const stale=computed(()=>!!props.target.observedAt&&Date.now()-Date.parse(props.target.observedAt)>48*3600000)
const image=(item:unknown)=>typeof item==='string'&&/^https?:\/\//.test(item)?item:undefined
function snapshotFields(snapshot:MonitorSnapshot){return Object.entries(snapshot.fields).map(([key,item])=>({key,label:labels[key]??key,value:item}))}
function changedFields(snapshot:MonitorSnapshot){return snapshot.changes.map(c=>labels[c.field]??c.field).join('、')}
</script>
<template>
  <div class="product-monitor-detail">
    <div class="pmd-tools">
      <button
        class="pmd-back"
        :disabled="busy"
        @click="emit('back')"
      >
        ← 返回列表
      </button>
      <div
        v-if="reviewIndex!=null&&reviewIndex>=0&&reviewCount&&reviewCount>1"
        class="pmd-navigate"
      >
        <button
          aria-label="上一款"
          title="本页上一款"
          :disabled="!reviewIndex||loading||busy"
          @click="emit('move',-1)"
        >
          ‹
        </button>
        <span>本页 {{ reviewIndex+1 }} / {{ reviewCount }}</span>
        <button
          aria-label="下一款"
          title="本页下一款"
          :disabled="reviewIndex+1===reviewCount||loading||busy"
          @click="emit('move',1)"
        >
          ›
        </button>
      </div>
      <div class="pmd-actions">
        <button
          v-if="session.canAccess(['monitoring.collect'])"
          class="pmd-update"
          :disabled="busy||loading||!target.enabled||pending||!collectionEnabled"
          @click="emit('collect')"
        >
          {{ pending?'正在更新…':'立即更新' }}
        </button><button
          v-if="session.canAccess(['monitoring.write'])"
          :disabled="busy||loading"
          @click="emit('toggle')"
        >
          {{ target.enabled?'暂停监控':'恢复监控' }}
        </button><button
          v-if="session.canAccess(['monitoring.write'])"
          :disabled="!target.enabled||busy||loading"
          @click="emit('manual')"
        >
          人工补录
        </button>
        <button
          v-if="session.canAccess(['selection.write'])"
          class="pmd-candidate"
          :disabled="busy||loading"
          @click="emit('candidate')"
        >
          ＋ 加入候选
        </button>
      </div>
    </div>
    <div class="pmd-layout">
      <div class="pmd-left">
        <article class="panel pmd-summary">
          <div class="pmd-hero">
            <MonitorImageGallery
              class="pmd-image"
              :images="monitorImages(fields)"
              :fallback-url="summary.data?.imageUrl"
              :alt="target.asin + ' 商品图片'"
            />
            <div class="pmd-identity">
              <div class="pmd-meta">
                <span
                  class="mw-status"
                  :class="{good:target.enabled}"
                >{{ target.enabled?'监控中':'已暂停' }}</span><span>美国站</span><span>{{ source(target.source) }}</span>
              </div><h2
                ref="heading"
                :class="{short:!expandedTitle}"
                :title="fields.title||undefined"
              >
                {{ fields.title||'等待首次采集商品信息' }}
              </h2><div class="pmd-links">
                <button
                  v-if="clippedTitle||expandedTitle"
                  class="mw-link"
                  :aria-expanded="expandedTitle"
                  @click="expandedTitle=!expandedTitle"
                >
                  {{ expandedTitle?'收起标题':'完整标题' }}
                </button>
                <span>ASIN：{{ target.asin }}</span><a
                  :href="`https://www.amazon.com/dp/${target.asin}`"
                  target="_blank"
                  rel="noopener noreferrer"
                >查看亚马逊商品 ↗</a>
              </div>
            </div>
          </div>
          <div
            class="pmd-status"
            role="status"
          >
            <span
              class="mw-status"
              :class="{good:!pending&&target.lastStatus==='UNCHANGED',warn:!!collectionReason}"
            ><span
              v-if="pending"
              class="mw-spinner"
              aria-hidden="true"
            />{{ collectionLabel==='无变化'?'商品资料无变化':collectionLabel }}</span><span>最近观测：{{ time(target.observedAt) }}</span><span
              v-if="collectionReason||target.lastReason"
              class="pmd-reason"
            >{{ collectionReason||target.lastReason }}</span><span
              v-if="stale"
              class="pmd-reason"
            >超过48小时未更新</span>
          </div>

          <div
            v-if="marketLoading"
            class="pmd-verdict"
            role="status"
          >
            正在核对市场数据…
          </div>
          <div
            v-else
            class="pmd-verdict"
            :data-tone="insight.tone"
          >
            <div><strong>{{ insight.label }}</strong><b>{{ insight.reason }}</b></div>
            <p>{{ insight.next }}</p>
            <details>
              <summary>初筛规则</summary>
              <p
                v-for="line in screeningText"
                :key="line"
              >
                {{ line }}
              </p>
              <p>超过 48 小时或来源已标记过期的指标仅供参考。手填销量没有独立更新时间，需人工确认。</p>
              <p>不可售、两种销量分处初筛线上下或连续两个月回落时，先核实或继续观察。</p>
            </details>
          </div>
          <div class="pmd-metrics">
            <article>
              <span>近30天销量<button
                v-if="session.canAccess(['monitoring.write'])"
                class="mw-link mw-remark-edit"
                aria-label="编辑近30天销量"
                :disabled="busy||loading"
                @click="emit('edit','sales30Days',$event)"
              ><MonitoringPencil /></button></span>
              <strong>{{ insight.sales?.toLocaleString()??'—' }}</strong>
              <small>{{ insight.manual?'手填 · 日期未记录':insight.salesSource }} {{ !insight.manual?insight.salesDate:'' }}</small>
            </article>
            <article>
              <span>参考售价</span>
              <strong>{{ insight.price }}</strong>
              <small>{{ summary.added.has('price')?'鸥鹭补充':source(target.source) }}{{ insight.stalePrice?' · 历史值':'' }}</small>
            </article>
            <article>
              <span>星级评分 / 评分数</span>
              <strong :title="fields.rating||undefined">{{ insight.ratingText }} <em>/ {{ insight.countText }}</em></strong>
              <small>{{ insight.staleRating?'历史值 · ':'' }}{{ summary.data?.reviewCount!=null?'鸥鹭评论数 '+summary.data.reviewCount:(summary.added.has('rating')||summary.added.has('ratingCount')?'含鸥鹭补充':source(target.source)) }}</small>
            </article>
            <article>
              <span>小类排名</span>
              <strong :title="fields.smallCategoryRank||undefined">{{ insight.rank }}</strong>
              <small>可售状态 · {{ fieldText('availability') }}</small>
            </article>
          </div>
          <div
            v-if="summary.data"
            class="pmd-evidence"
          >
            <div
              v-if="latestMonths.length===3"
              class="pmd-series"
            >
              <span>最近完整月{{ summary.data.channel==='API'?'':' · 父体预估' }}{{ insight.oldTrend?' · 历史值':'' }}</span>
              <span
                v-for="p in latestMonths"
                :key="p.key"
                :title="p.key"
              >{{ Number(p.key.slice(5)) }}月 <b>{{ p.value?.toLocaleString() }}</b></span>
            </div>
            <div v-if="summary.data.sales30!=null&&(insight.manual||summary.data.channel!=='API')">
              鸥鹭{{ summary.data.channel==='API'?'近 30 天销量':'父体近 30 天预估' }} {{ summary.data.sales30 }} · {{ time(summary.data.fieldTimes?.sales30||summary.data.observedAt).slice(0,10) }}{{ insight.oldSales?' · 历史值':'' }}
            </div>
            <div v-if="summary.data.purchases!=null">
              鸥鹭子体近月购买 {{ summary.data.purchases }} · {{ time(summary.data.fieldTimes?.purchases||summary.data.observedAt).slice(0,10) }}{{ insight.oldPurchases?' · 历史值':'' }}
            </div>
            <details>
              <summary>鸥鹭数据来源 · {{ time(summary.data.observedAt).slice(0,10) }}{{ summary.data.stale?.length?' · 含历史值':'' }}</summary>
              <p v-if="summary.note">
                {{ summary.note }}
              </p>
              <p>最近同步 {{ time(summary.data.observedAt) }} · {{ summary.data.channel==='API'?'API':'历史网页' }}</p>
              <p
                v-for="entry in dates"
                :key="entry.label"
              >
                {{ entry.label }} · {{ entry.date }}{{ entry.old?' · 历史值':'' }}
              </p>
              <p>近月购买标识可能为下限，与销量分开查看。</p>
            </details>
          </div>
        </article>
        <section class="panel pmd-card">
          <h3>
            备注<button
              v-if="session.canAccess(['monitoring.write'])"
              class="mw-link mw-remark-edit"
              aria-label="编辑产品备注"
              :disabled="busy||loading"
              @click="emit('edit','remark',$event)"
            >
              <MonitoringPencil />
            </button>
          </h3><p class="pmd-remark">
            {{ target.remark||(session.canAccess(['monitoring.write'])?'暂无备注，可点击铅笔填写':'暂无备注') }}
          </p>
        </section>
      </div>
      <div class="pmd-right">
        <nav
          class="pmd-tabs"
          aria-label="产品监控详情页签"
        >
          <button
            v-if="hasResearch"
            :aria-pressed="view==='demand'"
            @click="tab='demand'"
          >
            {{ researchTitle }}
          </button>
          <button
            :aria-pressed="view==='overview'"
            @click="tab='overview'"
          >
            商品资料
          </button>
          <button
            :aria-pressed="view==='history'"
            @click="tab='history'"
          >
            变化记录<span>（{{ historyTotal }}）</span>
          </button>
        </nav>
        <CandidateDemand
          v-if="hasResearch"
          v-show="view==='demand'"
          populated-only
          :data="summary.data"
        />
        <div
          v-if="view==='overview'"
          class="pmd-overview"
        >
          <section
            v-if="monitorImages(fields).length"
            class="panel pmd-card"
          >
            <h3>商品图片 <small>（{{ monitorImages(fields).length }} 张）</small></h3>
            <MonitorImageGallery
              expanded
              :images="monitorImages(fields)"
              :fallback-url="summary.data?.imageUrl"
              :alt="target.asin + ' 商品图片'"
            />
          </section>
          <div class="pmd-info-grid">
            <section
              v-for="group in groups"
              :key="group.title"
              class="panel pmd-card"
            >
              <h3>{{ group.title }}</h3><dl>
                <div
                  v-for="field in group.fields"
                  :key="field"
                >
                  <dt>{{ labels[field] }}</dt><dd>{{ fieldText(field) }}</dd>
                </div>
              </dl>
            </section>
            <section class="panel pmd-card">
              <h3>监控信息</h3><dl><div><dt>可售状态</dt><dd>{{ fieldText('availability') }}</dd></div><div><dt>监控人</dt><dd>{{ target.ownerName||'未分配' }}</dd></div><div><dt>开始监控</dt><dd>{{ time(target.createdAt) }}</dd></div><div><dt>最近结果</dt><dd>{{ decisions[target.lastStatus]||target.lastStatus }}</dd></div><div><dt>标签</dt><dd>{{ target.tags.length?target.tags.join('、'):'暂无标签' }}</dd></div></dl>
            </section>
          </div>
          <section class="panel pmd-card">
            <h3>五点描述</h3><ol
              v-if="fields.bullets?.length"
              class="pmd-bullets"
            >
              <li
                v-for="(bullet,i) in fields.bullets"
                :key="i"
              >
                {{ bullet }}
              </li>
            </ol><p
              v-else
              class="pmd-muted"
            >
              {{ value(fields.bullets) }}
            </p>
          </section>

          <p class="pmd-footnote">
            未观测表示尚未采集到有效值。页面日期不代表该卖家的实际开售时间。
          </p>
        </div>
        <div
          v-show="view==='history'"
          class="pmd-history-stack"
        >
          <MarketHistory
            v-if="summary.data"
            :key="target.asin"
            :asin="target.asin"
          />
          <section
            v-if="view==='history'"
            class="panel pmd-card pmd-history"
            aria-label="商品变化与历史快照"
          >
            <div class="pmd-section-heading">
              <h3>商品变化与历史快照</h3><span class="pmd-muted">按观测时间倒序</span>
            </div><p class="pmd-footnote">
              按观测时间记录商品变化，发现时间可能晚于实际修改时间。
            </p>
            <p
              v-if="loading"
              role="status"
            >
              正在加载记录…
            </p><div
              v-if="!history.length&&!loading"
              class="pmd-empty"
            >
              尚无快照，等待首次自动采集。
            </div>
            <details
              v-for="snapshot in history"
              :key="snapshot.id"
              class="pmd-snapshot"
            >
              <summary>
                <span
                  class="pmd-history-marker"
                  :class="{changed:snapshot.changes.length}"
                /><strong>{{ time(snapshot.observedAt) }}</strong><span
                  class="mw-status"
                  :class="{good:snapshot.changes.length>0}"
                >{{ decisions[snapshot.decision]||snapshot.decision }}</span><span>{{ snapshot.changes.length?`${snapshot.changes.length} 项变化 · ${changedFields(snapshot)}`:'本次未记录字段变化' }}</span><span class="pmd-source">{{ source(snapshot.source) }}</span>
              </summary>
              <div class="pmd-snapshot-body">
                <p class="pmd-footnote">
                  记录时间：{{ time(snapshot.recordedAt) }}<span v-if="snapshot.reason"> · {{ snapshot.reason }}</span>
                </p><div
                  v-for="change in snapshot.changes"
                  :key="change.field"
                  class="pmd-change"
                >
                  <h4>{{ labels[change.field]||change.field }}</h4><div class="pmd-comparison">
                    <div>
                      <span>变化前</span><MonitorImageGallery
                        v-if="change.field==='imageUrls' && Array.isArray(change.before)"
                        expanded
                        :images="change.before as string[]"
                        alt="变化前商品图片"
                      /><AuthenticatedCatalogImage
                        v-else-if="change.field==='imageUrl'&&image(change.before)"
                        :image-url="image(change.before)"
                        alt="变化前商品图片"
                      /><p v-else>
                        {{ value(change.before) }}
                      </p>
                    </div><div>
                      <span>变化后</span><MonitorImageGallery
                        v-if="change.field==='imageUrls' && Array.isArray(change.after)"
                        expanded
                        :images="change.after as string[]"
                        alt="变化后商品图片"
                      /><AuthenticatedCatalogImage
                        v-else-if="change.field==='imageUrl'&&image(change.after)"
                        :image-url="image(change.after)"
                        alt="变化后商品图片"
                      /><p v-else>
                        {{ value(change.after) }}
                      </p>
                    </div>
                  </div>
                </div>
                <details class="pmd-observed-fields">
                  <summary>查看本次观测字段</summary><dl>
                    <div
                      v-for="field in snapshotFields(snapshot)"
                      :key="field.key"
                    >
                      <dt>{{ field.label }}</dt><dd>
                        <MonitorImageGallery
                          v-if="field.key==='imageUrls' && Array.isArray(field.value)"
                          expanded
                          :images="field.value as string[]"
                          alt="本次观测商品图片"
                        />
                        <AuthenticatedCatalogImage
                          v-else-if="field.key==='imageUrl'&&image(field.value)"
                          :image-url="image(field.value)"
                          alt="本次观测商品图片"
                        /><span v-else>{{ value(field.value) }}</span>
                      </dd>
                    </div>
                  </dl>
                </details>
              </div>
            </details>
            <ListPagination
              :page="historyPage+1"
              :page-size="20"
              :sizes="[20]"
              :total="historyTotal"
              :disabled="loading||busy"
              @update:page="emit('page',$event)"
            />
          </section>
        </div>
      </div>
    </div>
  </div>
</template>
<style scoped>
.product-monitor-detail { display:grid; gap:10px; min-width:0; color:var(--pick-ink); font-size:13px }
.product-monitor-detail .panel { min-height:0; min-width:0 }
.pmd-tools,.pmd-actions,.pmd-meta,.pmd-links,.pmd-status,.pmd-tabs,.pmd-series,.pmd-verdict>div {
  display:flex; align-items:center; flex-wrap:wrap; gap:6px 10px
}
.pmd-tools .pmd-navigate { display:flex; align-items:center; gap:8px; color:#637995; font-size:12px; font-variant-numeric:tabular-nums }
.pmd-tools .pmd-navigate button { font-size:20px; padding:0; width:32px; line-height:1 }
.pmd-tools .pmd-actions { margin-left:auto }
.pmd-tools { justify-content:flex-start; background:white; padding:8px 12px; border:1px solid var(--pick-line); border-radius:8px }
.pmd-tools button { background:white; color:#385271; cursor:pointer; border:1px solid #d8e2ed; padding:5px 12px; min-height:var(--ui-control-height,32px); font-size:13px; border-radius:6px; white-space:nowrap }
.pmd-tools .pmd-actions button:hover:not(:disabled) { border-color:#82a2d1 }
.pmd-tools button:disabled { cursor:not-allowed; opacity:.5 }
.pmd-tools .pmd-back,.pmd-links button.mw-link { padding-inline:3px; background:none; border:0; color:#2a579a }
.pmd-tools .pmd-back:hover,.pmd-links button.mw-link:hover { color:#174bba; text-decoration:underline }
.pmd-layout { display:grid; grid-template-columns:minmax(385px,40fr) minmax(0,60fr); gap:12px; align-items:start }
.pmd-left,.pmd-right,.pmd-overview,.pmd-history-stack { display:grid; min-width:0; gap:10px; align-content:start; grid-template-columns:minmax(0,1fr) }
.pmd-summary { display:grid; gap:12px; padding:16px; overflow-wrap:anywhere; grid-template-columns:minmax(0,1fr) }
.pmd-hero { display:flex; align-items:center; gap:14px }
.pmd-image { flex:0 0 112px; height:112px; display:grid; place-items:center; border-radius:9px; background:#f8fafc }
.pmd-identity { flex:1; min-width:0 }
.pmd-meta,.pmd-links,.pmd-status { color:#637892; font-size:12px; line-height:1.6 }
.pmd-identity h2 { color:#1c3250; font-size:16px; font-weight:650; line-height:1.5; margin:5px 0 }
.pmd-identity .short { display:-webkit-box; -webkit-box-orient:vertical; -webkit-line-clamp:3; overflow:hidden }
.pmd-links a { text-decoration:none; color:#245bbb }
.pmd-links button.mw-link { min-height:22px; font-size:12px; padding:0 }
.pmd-status { padding-top:9px; border-top:1px solid #e9eff6; gap:4px 14px }
.pmd-reason { color:#995b10 }
.pmd-verdict { padding:13px 14px; background:var(--tint,#f5f8fc); border-radius:9px }
.pmd-verdict strong { font-size:17px; color:var(--flag); font-weight:670 }
.pmd-verdict b { color:var(--flag); font-size:13px; border-left:1px solid #253d6124; padding-left:10px }
.pmd-verdict p,.pmd-evidence p { margin:5px 0 0; line-height:1.6; color:#3f5671 }
.pmd-verdict details,.pmd-evidence details { font-size:12px; color:#536a87; margin-top:6px }
.pmd-verdict summary,.pmd-evidence summary { cursor:pointer; width:fit-content; padding:2px 0; color:#435e81 }
.pmd-verdict summary:hover,.pmd-evidence summary:hover { color:#2156b2 }
.pmd-metrics { display:grid; grid-template-columns:1fr 1fr; gap:12px 0; font-variant-numeric:tabular-nums }
.pmd-metrics article { min-width:0; display:grid; align-content:start; gap:3px; padding:0 12px 0 2px }
.pmd-metrics article:nth-child(even) { border-left:1px solid #e6edf5; padding:0 0 0 16px }
.pmd-metrics article>span { display:flex; align-items:center; min-height:24px; color:#60758e; font-size:12px }
.pmd-metrics strong { font-size:20px; font-weight:650; line-height:1.35; color:#203b60 }
.pmd-metrics article:first-child strong { color:#1d60ba }
.pmd-metrics article:last-child strong { white-space:nowrap; text-overflow:ellipsis; overflow:hidden }
.pmd-metrics em { font-style:normal; font-size:14px; color:#556e8d; font-weight:500 }
.pmd-metrics small { font-size:12px; color:#657b96; line-height:1.55 }
.pmd-evidence { border-top:1px solid #ecf0f6; padding-top:8px; font-size:12px; color:#546b84; line-height:1.8 }
.pmd-evidence details { margin:0 }
.pmd-series b { color:#204579 }
.pmd-tabs { padding:6px; gap:4px; background:white; border:1px solid var(--pick-line); border-radius:8px }
.pmd-tabs button { cursor:pointer; border:0; background:none; padding:4px 14px; font-size:13px; color:#566c87; border-radius:6px; min-height:32px }
.pmd-tabs button[aria-pressed=true] { background:var(--pick-soft); color:#1b55b5; font-weight:620 }
.pmd-tabs button:hover { background:#f2f6fc }
.pmd-info-grid { display:grid; gap:10px; grid-template-columns:repeat(2,minmax(0,1fr)) }
.pmd-info-grid>section:last-child { grid-column:1/-1 }
.pmd-info-grid>section:last-child dl { grid-template-columns:repeat(2,minmax(0,1fr)) }
.pmd-info-grid>section:last-child dl>div:last-child { grid-column:1/-1 }
.pmd-info-grid .pmd-card dl>div { grid-template-columns:minmax(76px,34%) minmax(0,1fr) }
.pmd-overview .pmd-card h3 small { font-weight:450; color:#627794 }
.pmd-history-stack :deep(.og-panel summary) { cursor:pointer; color:#244f8a; font-weight:600; padding:2px }
.pmd-history-stack :deep(.og-line) { margin-top:8px }
@container radar (max-width:1030px) {
 .pmd-info-grid { grid-template-columns:minmax(0,1fr) }
 .pmd-info-grid>section:last-child dl { grid-template-columns:minmax(0,1fr) }
}
@container radar (max-width:840px) {
 .pmd-layout { grid-template-columns:minmax(0,1fr) }
}
@container radar (max-width:560px) {
 .pmd-summary { padding:12px }
 .pmd-tools .pmd-actions { margin-left:0; gap:6px }
 .pmd-actions button,.pmd-tabs button { padding-inline:8px; font-size:12px }
 .pmd-hero { align-items:flex-start; gap:10px }
 .pmd-identity h2 { font-size:14px }
 .pmd-history .pmd-comparison { grid-template-columns:1fr }
 .pmd-history .pmd-source { margin-left:0 }
 .pmd-history .pmd-snapshot-body { padding-left:0 }
}
.pmd-card{padding:14px 16px;min-width:0}.pmd-card h3{font-size:14px;margin:0 0 12px;display:flex;align-items:center;gap:6px}.pmd-card dl{margin:0;display:grid;gap:12px}.pmd-card dl>div{display:grid;grid-template-columns:120px minmax(0,1fr);gap:8px}.pmd-card dt{font-size:12px;color:#7c8799;line-height:1.7}.pmd-card dd{margin:0;font-size:13px;line-height:1.7;white-space:pre-wrap;overflow-wrap:anywhere}.pmd-bullets{margin:0;padding-left:22px;font-size:13px;line-height:1.8}.pmd-bullets li{padding:4px 0 4px 6px;overflow-wrap:anywhere}.pmd-bullets li::marker{color:#7d8eab}.pmd-remark{font-size:13px;line-height:1.7;margin:0;white-space:pre-wrap;overflow-wrap:anywhere}.pmd-muted,.pmd-footnote{font-size:12px;color:#7b8798;line-height:1.6}.pmd-footnote{margin:4px 0;padding:0 4px}.pmd-section-heading{display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap}.pmd-empty{padding:36px 12px;text-align:center;color:#7b8798;font-size:13px}.pmd-snapshot{border-top:1px solid #e7ebf0;margin-top:10px}.pmd-snapshot>summary{display:flex;gap:10px;align-items:center;flex-wrap:wrap;cursor:pointer;list-style:none;padding:14px 2px;font-size:12px}.pmd-snapshot>summary::before{content:'›';font-size:18px;color:#7284a0}.pmd-snapshot[open]>summary::before{transform:rotate(90deg)}.pmd-snapshot>summary strong{font-size:13px}.pmd-history-marker{width:7px;height:7px;border-radius:50%;background:#c6cfdb}.pmd-history-marker.changed{background:#2e8b63}.pmd-source{margin-left:auto;color:#7b8798}.pmd-snapshot-body{padding:0 0 12px 18px}.pmd-change{margin-top:12px;border:1px solid #e5eaf1;border-radius:6px;overflow:hidden}.pmd-change h4{font-size:13px;margin:0;padding:9px 12px;background:#f5f7fa}.pmd-comparison{display:grid;grid-template-columns:1fr 1fr}.pmd-comparison>div{padding:12px;min-width:0}.pmd-comparison>div+div{border-left:1px solid #e5eaf1;background:#f5faf7}.pmd-comparison span{font-size:11px;color:#718096}.pmd-comparison p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.7;font-size:13px;margin:6px 0 0}.pmd-observed-fields{margin-top:12px}.pmd-observed-fields>summary{font-size:12px;color:#416caf;cursor:pointer;padding:8px 0}.pmd-observed-fields dl{padding:12px;background:#f8fafd;border-radius:6px}.pmd-observed-fields img,.pmd-comparison img{width:100px;height:100px;object-fit:contain;display:block;margin-top:6px}
</style>
