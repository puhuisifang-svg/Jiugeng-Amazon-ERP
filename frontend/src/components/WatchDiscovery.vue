<script setup lang="ts">
import {computed,nextTick,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import {session} from '@/state/session'
import {beijingDate,beijingDateTime} from '@/utils/dateTime'
import type {WatchStoreDto} from '@/api/resources'
import {useWatchScan,type ScanProps} from '@/composables/useWatchScan'
import {useWatchScanAi} from '@/composables/useWatchScanAi'
import {actionName,chosen,colorOnly,found,handled,has,price,shopFor,stateName,taskLabel,variantName,type Choice,type Family,type Product,type Variant} from '@/composables/watchScan'
import Photo from './WatchScanImage.vue'
import Icon from './WatchScanIcon.vue'
import Claim from './WatchScanClaim.vue'
import Advice from './WatchScanAdvice.vue'
import Sheet from './WatchScanSheet.vue'
import Actions from './WatchScanActions.vue'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'

const props=defineProps<ScanProps>()
const emit=defineEmits<{toggle:[shop:WatchStoreDto];manage:[];add:[];detail:[shop:WatchStoreDto];collect:[id:string]}>()
const tabs=[['UNREAD','待看'],['PROCESSED','已处理'],['ALL','全部']] as const
const {view,shop,q,days,sort,filter,muted,categories,store,issues,items,total,page,maxPage,count,busy,loading,
  failure,notice,confirm,scroll,detail,asin,inline,current,row,position,unread,unreadGroup,undo,filtered,load,back,
  open,step,changePage,mute,clear,search,decide}=useWatchScan(props)
const ai=useWatchScanAi(items,()=>props.writable,()=>props.active)
const hasMonitor=computed(()=>props.writable&&session.canAccess(['monitoring.write']))
const hasCandidate=computed(()=>session.canAccess(['selection.write']))
const working=computed(()=>busy.value||loading.value||ai.busy)
const zoom=ref<Product>(),popover=ref<HTMLDialogElement>(),focus=ref<Family>(),panel=ref<HTMLElement>()
const task=computed(()=>ai.tasks[detail.value])
const photo=computed(()=>focus.value?chosen(focus.value,ai.selection[focus.value.key]):undefined)
const quickTask=computed(()=>focus.value?ai.tasks[focus.value.key]:undefined)
const offset=computed(()=>(page.value-1)*10+position.value+1)
const queueText=computed(()=>ai.pending?Object.values(ai.tasks).some(t=>t.state==='QUEUED')?'待领取':'AI 进行中':'AI 记录')
let trigger:HTMLElement|undefined,observer:ResizeObserver|undefined
function storeState(s:WatchStoreDto){
  if(s.status!=='ACTIVE')return '已暂停'
  if(props.pending(s.id))return '巡店中'
  if(issues.value.includes(s))return '未查全'
  return s.lastRunAt?beijingDateTime(s.lastRunAt).slice(5,16):'待建档'
}
const lastRun=computed(()=>props.stores.map(s=>s.lastRunAt).filter((x):x is string=>!!x).sort().at(-1))
const statusText=computed(()=>!props.connected?'鸥鹭待连接':!props.automatic?'鸥鹭 · 手动巡店':lastRun.value?beijingDateTime(lastRun.value).slice(5,16)+' 巡店':'等待巡店')
function positionFly(){
  const dialog=popover.value
  if(!dialog?.open||!trigger)return
  const {width,height}=dialog.getBoundingClientRect()
  const a=trigger.closest('article')?.getBoundingClientRect()??trigger.getBoundingClientRect()
  const x=a.right+width+12<=innerWidth?a.right+8:a.left-width-8
  dialog.style.left=Math.max(8,Math.min(innerWidth-width-8,x))+'px'
  dialog.style.top=Math.max(8,Math.min(innerHeight-height-8,a.top))+'px'
}
function closeQuick(){
  popover.value?.close();observer?.disconnect();focus.value=undefined
}
async function quick(f:Family,el:EventTarget|null){
  if(working.value)return
  trigger=el as HTMLElement;focus.value=f
  ai.selection[f.key]=chosen(f).product.asin
  await nextTick()
  popover.value?.showModal();positionFly()
  if(typeof ResizeObserver!=='undefined'&&popover.value){
    observer=new ResizeObserver(positionFly);observer.observe(popover.value)
  }
  await ai.submit([f],false)
}
function inlineAi(){
  inline.value=!inline.value
  if(inline.value&&current.value&&row.value){
    ai.selection[current.value.key]=row.value.product.asin
    void ai.submit([current.value],false)
  }
}
function openDetail(f:Family){
  open(f)
  void nextTick(()=>panel.value?.focus({preventScroll:true}))
}
function navKey(e:KeyboardEvent){
  if(!props.active||zoom.value||focus.value||document.querySelector('dialog[open]')||e.altKey||e.metaKey||e.ctrlKey)return
  if(e.key==='Escape'){
    if(storesOpen.value)storesOpen.value=false
    else if(confirm.value)confirm.value=''
    else if(ai.sheet)ai.back()
    else if(ai.selecting)ai.resetSelection()
    else if(inline.value)inline.value=false
    else if(current.value)back()
    else filter.value=false
    return
  }
  if(current.value&&!confirm.value&&!(e.target as HTMLElement)?.matches?.('input,select,textarea')&&['ArrowLeft','ArrowRight'].includes(e.key)){
    e.preventDefault();void step(e.key==='ArrowRight'?1:-1)
  }
}
async function act(v:Variant,action:Choice){
  if(working.value)return
  closeQuick()
  await decide([v],action)
  if(!failure.value){
    for(const f of ai.rows){
      const item=f.variants.find(x=>x.product.asin===v.product.asin)
      if(item&&item.mark.version===v.mark.version){
        item.mark={choice:action!=='SEEN'&&['CANDIDATE','MONITOR'].includes(v.mark.choice)?'BOTH':action,version:v.mark.version+1}
      }
    }
  }
}
function goBack(){
  if(ai.sheet)ai.back()
  else back()
  void nextTick(()=>{if(scroll.value)scroll.value.scrollTop=sheetTop})
}
let sheetTop=0
function startBatch(){sheetTop=scroll.value?.scrollTop??0;void ai.submit(ai.picked,true)}
function history(){sheetTop=scroll.value?.scrollTop??0;void ai.history()}
const storesOpen=ref(false)
function manage(){ai.resetSelection();storesOpen.value=true}
function visit(id:string){clear();shop.value=id;view.value='ALL';storesOpen.value=false}
watch([detail,asin],()=>{if(panel.value)panel.value.scrollTop=0})
watch(()=>props.active,value=>{if(!value)closeQuick()})
onMounted(()=>{document.addEventListener('keydown',navKey);window.addEventListener('resize',positionFly)})
onBeforeUnmount(()=>{observer?.disconnect();document.removeEventListener('keydown',navKey);window.removeEventListener('resize',positionFly)})
</script>
<template>
  <div id="jg-scan-ai">
    <header class="navy stuck">
      <span class="logo"><Icon name="stack" />九更 ERP</span><span class="slash" /><h1>上新监控</h1>
      <span class="market">美国站 · {{ stores.length }} 家店铺</span>
    </header>
    <div
      v-if="notice||failure||ai.error"
      class="banner between stuck"
      aria-live="polite"
    >
      <span
        v-if="failure||ai.error"
        class="amber"
      >{{ failure||ai.error }}</span><span v-else>{{ notice }}</span>
      <div class="line">
        <button
          v-if="failure"
          class="link"
          @click="load(false,true)"
        >
          刷新列表
        </button>
        <button
          v-if="ai.error"
          class="link"
          @click="ai.refresh()"
        >
          刷新分析
        </button>
        <button
          v-if="undo.length&&!failure&&!ai.sheet"
          class="link"
          :disabled="working"
          @click="decide(undo,'UNREAD',true)"
        >
          撤销
        </button>
        <button
          class="ghost square"
          aria-label="关闭提示"
          @click="notice='';failure='';ai.error='';undo=[]"
        >
          <Icon name="close" />
        </button>
      </div>
    </div>
    <section
      v-if="storesOpen"
      class="config"
    >
      <div class="heading between">
        <div class="line">
          <button
            class="square"
            aria-label="返回上新监控"
            @click="storesOpen=false"
          >
            <Icon name="back" />
          </button><h2>店铺管理</h2><span class="muted sm">{{ stores.length }} 家 · 鸥鹭增量巡店</span>
        </div>
        <div class="line">
          <button @click="emit('manage')">
            批量操作与计划
          </button><button
            v-if="writable"
            class="cta"
            @click="emit('add')"
          >
            <Icon name="plus" />关注店铺
          </button>
        </div>
      </div>
      <div
        v-if="storeError"
        class="issue"
      >
        {{ storeError }}
      </div>
      <div class="list box">
        <div
          v-for="s in stores"
          :key="s.id"
          class="seller"
        >
          <div class="line tight">
            <span class="avatar">{{ s.storeName[0] }}</span><b>{{ s.storeName }}</b>
          </div>
          <div class="summary line">
            <span
              class="tag"
              :class="{warn:issues.includes(s),ok:s.status==='ACTIVE'&&!issues.includes(s)&&s.lastRunAt}"
            >{{ s.status!=='ACTIVE'?'已暂停':pending(s.id)?'巡店中':issues.includes(s)?'未查全':s.lastRunAt?'正常':'待建档' }}</span>
            <span class="muted sm">{{ s.lastRunAt?'上次巡店 '+beijingDateTime(s.lastRunAt).slice(0,16):'首次巡店只建立档案' }}</span>
          </div>
          <div class="line tight">
            <button
              class="link"
              @click="visit(s.id)"
            >
              看商品
            </button>
            <button
              v-if="writable"
              :disabled="!!changing||pending(s.id)"
              @click="emit('toggle',s)"
            >
              {{ s.status==='ACTIVE'?'暂停':'恢复' }}
            </button>
          </div>
        </div>
      </div>
      <div class="bottom sm muted">
        未查全的店铺不计为零上新。恢复后按计划巡店。
      </div>
    </section>
    <Sheet
      v-else-if="ai.sheet"
      :ai="ai"
      :busy="working"
      :writable="writable"
      @choose="act"
      @back="goBack"
    />
    <div
      v-else-if="current&&row"
      ref="panel"
      class="detail"
      tabindex="-1"
    >
      <div class="between navrow">
        <button
          class="ghost"
          :disabled="working"
          @click="back"
        >
          <Icon name="back" />返回列表
        </button>
        <div class="line cluster">
          <button
            :disabled="offset<=1||working"
            @click="step(-1)"
          >
            <Icon name="prev" />上一款
          </button>
          <b class="sm sub">{{ offset }} / {{ total }}</b>
          <button
            :disabled="offset>=total||working"
            @click="step(1)"
          >
            下一款<Icon name="next" />
          </button>
        </div>
      </div>
      <section class="box preview">
        <div class="photo">
          <Photo
            :item="row.product"
            full
          />
          <button
            v-if="row.product.imageUrl"
            class="expand square"
            :aria-label="'放大 '+row.product.asin"
            @click="zoom=row.product"
          >
            <Icon name="expand" />
          </button>
        </div>
        <div class="facts">
          <div class="line">
            <span
              v-for="s in row.product.shops"
              :key="s.id"
              class="line tight"
            ><span class="avatar">{{ s.name[0] }}</span>{{ s.name }}</span>
            <span
              class="tag push"
              :class="{ok:handled(row)}"
            >{{ stateName(row) }}</span>
          </div>
          <div>
            <h2 class="details-title">
              {{ row.product.title }}
            </h2>
            <div class="compact-id">
              <a
                :href="'https://www.amazon.com/dp/'+row.product.asin"
                target="_blank"
                rel="noopener noreferrer"
              >{{ row.product.asin }} ↗</a>
              <span v-if="current.key!==row.product.asin"> · 父体 {{ current.key }}</span>
              <span v-if="inline"> · 近 30 天销量 {{ row.product.sales30??'暂无数据' }}</span>
            </div>
          </div>
          <div class="between">
            <b class="price">{{ price(row.product) }}</b>
            <span class="star"><template v-if="row.product.rating"><Icon name="star" />{{ row.product.rating }} · {{ row.product.ratingCount??'—' }} 个评分</template><template v-else>暂无评分</template></span>
          </div>
          <div v-if="current.variants.length>1">
            <div class="between">
              <b>{{ colorOnly(current)?'颜色':'变体' }} · {{ variantName(current,row) }}</b>
              <span class="sm muted">共 {{ current.variants.length }} 个，{{ unreadGroup.length }} 个待看</span>
            </div>
            <div class="swatches">
              <button
                v-for="v in current.variants"
                :key="v.product.asin"
                class="swatch"
                :title="v.product.title"
                :disabled="working"
                :aria-pressed="v.product.asin===row.product.asin"
                @click="asin=v.product.asin;confirm=''"
              >
                <Photo :item="v.product" />{{ variantName(current,v) }}<Icon
                  v-if="handled(v)"
                  name="check"
                />
              </button>
            </div>
          </div>
          <div
            v-if="!inline"
            class="spec"
          >
            <div><span>数据来源</span><b>{{ row.product.provider==='oalur-us'?'鸥鹭':'历史档案' }}</b></div>
            <div><span>近 30 天销量</span><b>{{ row.product.sales30?.toLocaleString()??'暂无数据' }}</b></div>
            <div><span>参考上架日</span><b>{{ row.product.listedAt||'待核实' }}</b></div>
            <div><span>首次发现</span><b>{{ beijingDate(row.product.firstAt) }}</b></div>
          </div>
          <button
            v-if="writable&&!inline"
            class="ai-detail-closed"
            :disabled="working"
            @click="inlineAi"
          >
            <span class="ai-heading"><Icon name="ai" />{{ task?.answer?'AI 初筛建议':'AI 快速分析' }}</span>
            <span class="muted">{{ task?taskLabel(task):'看特点、机会和注意事项' }}</span><Icon
              class="push"
              name="down"
            />
          </button>
          <section
            v-if="writable&&inline"
            class="inline-analysis"
          >
            <div class="between">
              <b class="ai-heading"><Icon name="ai" />AI 快速分析</b><button
                class="link"
                @click="inlineAi"
              >
                收起 <Icon name="up" />
              </button>
            </div>
            <Advice
              v-if="task?.answer"
              :task="task"
            />
            <Claim
              v-else-if="task"
              :tasks="[task]"
              @refresh="ai.refresh()"
            />
            <span v-else>{{ ai.busy?'正在提交…':'未能提交，请收起后重试' }}</span>
          </section>
          <div
            v-if="confirm==='group'"
            class="banner between"
          >
            <b>将该组剩余 {{ unreadGroup.length }} 个变体标为看过？</b>
            <button @click="confirm=''">
              取消
            </button><button
              class="cta"
              :disabled="working"
              @click="decide(unreadGroup,'SEEN')"
            >
              确认看过
            </button>
          </div>
          <div
            v-else
            class="rules"
          >
            <div
              v-if="current.variants.length>1"
              class="between sm"
            >
              <span>本次处理 <b>{{ variantName(current,row) }}</b></span>
              <button
                v-if="unreadGroup.length>1&&!q"
                class="link"
                @click="confirm='group'"
              >
                整组看过 ({{ unreadGroup.length }})
              </button>
            </div>
            <Actions
              :row="row"
              :task="inline?task:undefined"
              :busy="working"
              :writable="writable"
              detail
              @choose="act(row!,$event)"
            />
          </div>
        </div>
      </section>
      <div class="bottom between sm muted">
        <span>← → 切换商品，不会标为已看</span>
        <button
          class="ghost sm"
          @click="mute(row.product.category)"
        >
          <Icon name="hide" />不看「{{ row.product.category }}」
        </button>
      </div>
    </div>
    <div
      v-else
      class="surface"
    >
      <div class="bar between stuck">
        <div
          class="tabs"
          aria-label="浏览状态"
        >
          <button
            v-for="[key,name] in tabs"
            :key="key"
            :aria-pressed="view===key"
            :disabled="working"
            @click="view=key"
          >
            {{ name }} <span class="num">{{ count(shop,key) }}</span>
          </button>
          <template v-if="writable">
            <span class="pipe" />
            <button
              class="ai-history"
              :disabled="working"
              aria-label="AI 分析记录"
              @click="history"
            >
              <Icon name="ai" />{{ queueText }} <span
                v-if="ai.total"
                class="num"
              >{{ ai.pending||ai.total }}</span>
            </button>
          </template>
        </div>
        <select
          v-model="shop"
          class="mobileShop"
          aria-label="选择店铺"
        >
          <option value="">
            全部店铺
          </option>
          <option
            v-for="s in stores"
            :key="s.id"
            :value="s.id"
          >
            {{ s.storeName }} · {{ count(s.id) }}
          </option>
        </select>
        <div class="tools">
          <label class="find"><Icon name="search" /><input
            v-model="q"
            type="search"
            placeholder="搜索品名、ASIN"
            maxlength="100"
            aria-label="搜索品名、ASIN"
            @keydown.enter="search"
          ></label>
          <select
            v-model.number="days"
            aria-label="首次发现时间"
          >
            <option :value="0">
              全部时间
            </option><option :value="1">
              今天发现
            </option><option :value="7">
              近 7 天发现
            </option><option :value="30">
              近 30 天发现
            </option>
          </select>
          <button
            :class="{soft:filter||muted.length}"
            :aria-pressed="filter"
            @click="filter=!filter"
          >
            <Icon name="filter" />筛选{{ muted.length?' ('+muted.length+')':'' }}
          </button>
          <button
            class="gear"
            @click="manage"
          >
            店铺管理
          </button>
        </div>
      </div>
      <div class="workspace">
        <aside
          class="rail box"
          aria-label="按关注店铺筛选"
        >
          <div class="railhead between">
            <b>关注店铺</b><span class="sm muted">{{ stores.length }} 家</span>
          </div>
          <div class="shops">
            <button
              :aria-pressed="!shop"
              :disabled="busy"
              @click="shop=''"
            >
              <Icon name="stack" />全部店铺<span class="num">{{ count('') }}</span>
            </button>
            <button
              v-for="s in stores"
              :key="s.id"
              :aria-pressed="shop===s.id"
              :title="s.storeName+' · '+storeState(s)"
              :disabled="busy"
              @click="shop=s.id"
            >
              <span class="avatar">{{ s.storeName[0] }}</span>
              <span class="shop-name">{{ s.storeName }}</span>
              <span
                v-if="issues.includes(s)&&count(s.id)"
                class="dot"
              />
              <span
                v-if="!count(s.id)&&(issues.includes(s)||!s.lastRunAt||s.status!=='ACTIVE')"
                class="dimzero"
              >{{ storeState(s) }}</span>
              <span
                v-else
                class="num"
              >{{ count(s.id) }}</span>
            </button>
          </div>
          <div class="railfoot">
            <span class="line tight"><Icon name="clock" />{{ statusText }}</span>
            <button
              v-if="issues.length"
              class="ghost check"
              @click="manage"
            >
              {{ issues.length }} 家未查全 <Icon name="next" />
            </button>
            <button @click="manage">
              <Icon name="shop" />店铺管理
            </button>
          </div>
        </aside>
        <section class="catalog">
          <div
            v-if="filter"
            class="box filter"
          >
            <div class="between">
              <b>不想看的类别</b><button
                class="link sm"
                @click="muted=[]"
              >
                全部恢复
              </button>
            </div>
            <div class="filterWithin">
              <button
                v-for="cat in categories"
                :key="cat"
                :aria-pressed="muted.includes(cat)"
                :class="{soft:muted.includes(cat)}"
                @click="mute(cat)"
              >
                <Icon
                  v-if="muted.includes(cat)"
                  name="hide"
                />{{ cat }}
              </button>
            </div>
            <div class="between sm muted">
              <span>类别按标题识别，隐藏后可恢复。</span><button
                class="soft"
                @click="filter=false"
              >
                完成
              </button>
            </div>
          </div>
          <div
            v-if="muted.length||view==='ARCHIVE'||(store&&(issues.includes(store)||store.status!=='ACTIVE'||!store.lastRunAt))"
            class="between banner sm"
          >
            <span v-if="store">{{ storeState(store) }}</span>
            <template v-if="muted.length">
              <span>已隐藏 {{ muted.join('、') }}</span><button
                class="link"
                @click="muted=[]"
              >
                恢复类别
              </button>
            </template>
            <template v-if="view==='ARCHIVE'">
              历史档案 <button
                class="link"
                @click="view='UNREAD'"
              >
                回到待看
              </button>
            </template>
          </div>
          <div class="heading between">
            <div class="line tight">
              <h2>{{ store?.storeName||'全部店铺' }}</h2><span class="muted sm">{{ loading?'读取中…':total+' 款' }}</span>
              <select
                v-model="sort"
                class="sort"
                aria-label="排序"
              >
                <option value="first">
                  最近发现
                </option><option value="listed">
                  最近上架
                </option><option value="price">
                  价格从低到高
                </option>
              </select>
            </div>
            <div
              v-if="!ai.selecting"
              class="line"
            >
              <button
                v-if="unread.length"
                class="ghost"
                :disabled="working"
                @click="confirm='page'"
              >
                <Icon name="check" />本页看过
              </button>
              <button
                v-if="writable"
                class="aibtn"
                :disabled="working||!items.length"
                @click="ai.selecting=true;filter=false;confirm=''"
              >
                <Icon name="ai" />AI 批量分析
              </button>
              <button
                class="cta"
                :disabled="working||!items.length"
                @click="openDetail(items[0]!)"
              >
                <Icon name="scan" />逐款快看
              </button>
            </div>
          </div>
          <section
            v-if="ai.selecting"
            class="pickbar"
            aria-label="批量选择"
          >
            <div class="between">
              <div class="line">
                <h3><Icon name="ai" />AI 批量分析</h3>
                <button
                  class="link sm"
                  :disabled="working||!items.length"
                  @click="ai.chooseAll()"
                >
                  {{ ai.all?'取消全选':'全选本页' }}
                </button>
                <button
                  v-if="ai.picked.length"
                  class="ghost sm"
                  :disabled="working"
                  @click="ai.picked=[]"
                >
                  清空
                </button>
              </div>
              <div class="line">
                <button
                  class="ghost"
                  :disabled="working"
                  @click="ai.resetSelection()"
                >
                  取消
                </button>
                <button
                  class="aicto"
                  :disabled="working||!ai.picked.length"
                  @click="startBatch"
                >
                  {{ ai.busy?'提交中…':!ai.picked.length?'开始分析':ai.newCount?'提交分析 '+ai.newCount+' 款':'查看已有任务' }}
                </button>
              </div>
            </div>
            <div
              v-if="ai.picked.length"
              class="breakdown"
              aria-live="polite"
            >
              <span>已选 <b>{{ ai.picked.length }}</b> / 10 款</span>
              <span>新分析 <b>{{ ai.newCount }}</b></span><span>复用 <b>{{ ai.readyCount }}</b></span>
              <span v-if="ai.picked.length>ai.newCount+ai.readyCount">已有任务 {{ ai.picked.length-ai.readyCount-ai.newCount }}</span>
            </div>
            <div
              v-else
              class="sm muted"
            >
              点击商品勾选，每批最多 10 款。同款多色共用建议，跨店同 ASIN 只算一次。
            </div>
            <div
              v-if="ai.picked.length"
              class="pickedlist"
            >
              <button
                v-for="g in ai.picked"
                :key="g.key"
                class="removepick"
                :disabled="working"
                :aria-label="'移除 '+chosen(g).product.title"
                @click="ai.choose(g)"
              >
                <Photo :item="chosen(g).product" /><span class="choice-label">{{ chosen(g).product.title }}</span><Icon name="close" />
              </button>
            </div>
          </section>
          <div
            v-else-if="confirm==='page'"
            class="box filter between"
          >
            <b>将本页剩余 {{ unread.length }} 个 ASIN 标为看过？</b>
            <div class="line">
              <button @click="confirm=''">
                取消
              </button><button
                class="cta"
                :disabled="working"
                @click="decide(unread,'SEEN')"
              >
                确认看过
              </button>
            </div>
          </div>
          <div
            ref="scroll"
            class="cards-scroll"
          >
            <section
              v-if="!items.length"
              class="box empty"
            >
              <Icon name="search" />
              <h2>{{ loading?'正在读取店铺档案…':failure?'暂时无法读取商品':filtered?'当前范围没有匹配的商品':view==='UNREAD'?'暂无待看商品':'当前没有商品' }}</h2>
              <template v-if="!loading">
                <div
                  v-if="(store?issues.includes(store):issues.length)"
                  class="amber"
                >
                  有店铺未查全，暂时无法确认是否有新品。
                </div>
                <div
                  v-if="!failure&&view==='UNREAD'&&count(shop,'ARCHIVE')"
                  class="muted"
                >
                  已有 {{ count(shop,'ARCHIVE').toLocaleString('zh-CN') }} 款历史商品可浏览{{ writable?'，支持 AI 分析':'' }}。新发现的商品会进入待看。
                </div>
                <div
                  v-else-if="!failure&&!(store?issues.includes(store):issues.length)"
                  class="muted"
                >
                  {{ filtered?'可以切换店铺或调整筛选条件。':view==='UNREAD'?'首次巡店建立档案，后续发现的新品会出现在待看列表。':'可切换到其他列表查看。' }}
                </div>
                <div class="line center">
                  <button
                    v-if="filtered"
                    @click="clear"
                  >
                    清除筛选
                  </button>
                  <button
                    v-if="!stores.length&&writable"
                    class="cta"
                    @click="emit('add')"
                  >
                    关注店铺
                  </button>
                  <button
                    v-else-if="view==='UNREAD'&&count(shop,'PROCESSED')"
                    class="soft"
                    @click="view='PROCESSED'"
                  >
                    查看已处理
                  </button>
                  <button
                    v-if="view!=='ALL'&&count(shop,'ALL')"
                    class="soft"
                    @click="view='ALL'"
                  >
                    浏览全部商品
                  </button>
                  <button
                    v-if="view!=='UNREAD'&&stores.length"
                    @click="view='UNREAD'"
                  >
                    返回待看
                  </button>
                  <button @click="manage">
                    店铺管理
                  </button>
                </div>
              </template>
            </section>
            <div
              v-else
              class="grid"
              :class="{pickgrid:ai.selecting}"
            >
              <article
                v-for="f in items"
                :key="f.key"
                class="box tile"
                :class="{selected:ai.selecting&&ai.includes(f),highlight:focus?.key===f.key,handled:f.variants.every(handled)}"
              >
                <template
                  v-for="v in [chosen(f)]"
                  :key="v.product.asin"
                >
                  <button
                    class="face"
                    :disabled="working"
                    :aria-pressed="ai.selecting?ai.includes(f):undefined"
                    :aria-label="(ai.selecting?'选择':'查看')+v.product.asin+' '+v.product.title"
                    @click="ai.selecting?ai.choose(f):openDetail(f)"
                  >
                    <span class="imagearea">
                      <Photo :item="v.product" />
                      <span class="caps">
                        <span
                          v-if="f.variants.length>1"
                          class="badge"
                        ><Icon name="stack" />{{ f.variants.length }} {{ colorOnly(f)?'色':'个变体' }}</span>
                        <span
                          v-if="v.product.shops.length>1"
                          class="badge"
                        ><Icon name="shop" />{{ v.product.shops.length }} 店同款</span>
                        <span
                          v-if="v.product.discovery==='BACKFILL'"
                          class="badge"
                        >历史补录</span>
                      </span>
                      <span
                        v-if="ai.selecting"
                        class="selectbox"
                      ><Icon
                        v-if="ai.includes(f)"
                        name="check"
                      /></span>
                      <template v-else>
                        <span
                          v-if="handled(v)"
                          class="shade"
                        ><Icon name="check" />{{ stateName(v) }}</span>
                        <span
                          v-if="ai.tasks[f.key]"
                          class="aiStamp"
                          :class="{waiting:!ai.tasks[f.key]?.answer}"
                        ><Icon name="ai" />{{ taskLabel(ai.tasks[f.key]) }}</span>
                      </template>
                    </span>
                    <span class="content">
                      <span
                        class="itemName"
                        :title="v.product.title"
                      >{{ v.product.title }}</span>
                      <span class="metrics">
                        <span class="price">{{ price(v.product) }}</span>
                        <span class="star"><template v-if="v.product.rating"><Icon name="star" />{{ v.product.rating }} ({{ v.product.ratingCount??'—' }})</template><template v-else>暂无评分</template></span>
                      </span>
                      <span class="shopmeta"><span :title="shopFor(v.product,shop).name">{{ shopFor(v.product,shop).name }}</span><span>{{ found(v.product) }}</span></span>
                    </span>
                    <span
                      v-if="ai.selecting"
                      class="pickfoot"
                      :class="{cached:ai.tasks[f.key]}"
                    >
                      <Icon name="ai" />{{ ai.tasks[f.key]?(ai.tasks[f.key]?.answer?'复用 · ':'')+taskLabel(ai.tasks[f.key]):'新分析' }}
                    </span>
                  </button>
                  <div
                    v-if="!ai.selecting"
                    class="quick"
                  >
                    <button
                      v-if="f.variants.length>1"
                      class="colorbtn"
                      :disabled="working"
                      @click="openDetail(f)"
                    >
                      <Icon name="stack" />选择{{ colorOnly(f)?'颜色':'变体' }}<Icon name="next" />
                    </button>
                    <template v-else>
                      <button
                        class="tick"
                        :disabled="working||handled(v)"
                        :aria-label="v.product.asin+' · 标为看过'"
                        @click="act(v,'SEEN')"
                      >
                        <Icon name="check" />看过
                      </button>
                      <template v-if="hasMonitor">
                        <span class="quickdiv" />
                        <button
                          class="qmonitor"
                          :disabled="working||has(v,'MONITOR')"
                          :aria-label="v.product.asin+' · '+actionName('MONITOR')"
                          @click="act(v,'MONITOR')"
                        >
                          <Icon name="watch" />监控
                        </button>
                      </template>
                      <template v-if="hasCandidate">
                        <span class="quickdiv" />
                        <button
                          class="qpool"
                          :disabled="working||has(v,'CANDIDATE')"
                          :aria-label="v.product.asin+' · '+actionName('CANDIDATE')"
                          @click="act(v,'CANDIDATE')"
                        >
                          <Icon name="plus" />候选
                        </button>
                      </template>
                    </template>
                    <template v-if="writable">
                      <span class="quickdiv" />
                      <button
                        class="aiclick"
                        :aria-label="v.product.asin+' · '+(ai.tasks[f.key]?'查看 AI 任务':'AI 快速分析')"
                        :title="ai.tasks[f.key]?'查看 AI 任务':'AI 快速分析'"
                        :aria-expanded="focus?.key===f.key"
                        :disabled="working"
                        @click="quick(f,$event.currentTarget)"
                      >
                        <Icon name="ai" />AI
                      </button>
                    </template>
                  </div>
                </template>
              </article>
            </div>
          </div>
          <footer class="bottom between sm muted">
            <div class="line">
              <span>按款合并 · 跨店同 ASIN 只显示一次</span>
              <button
                v-if="count(shop,'ARCHIVE')&&view!=='ARCHIVE'"
                class="link sm"
                @click="view='ARCHIVE'"
              >
                历史档案 {{ count(shop,'ARCHIVE') }}
              </button>
            </div>
            <div
              v-if="maxPage>1"
              class="line"
            >
              <button
                :disabled="working||page===1"
                @click="changePage(page-1)"
              >
                上一页
              </button>
              {{ page }} / {{ maxPage }}
              <button
                :disabled="working||page===maxPage"
                @click="changePage(page+1)"
              >
                下一页
              </button>
            </div>
          </footer>
        </section>
      </div>
    </div>
    <dialog
      ref="popover"
      class="fly-ai"
      aria-label="AI 快速分析"
      @cancel.prevent="closeQuick"
      @click.self="closeQuick"
    >
      <div
        v-if="focus&&photo"
        class="panel-ai"
      >
        <div class="between fly-head">
          <b class="ai-heading"><Icon name="ai" />AI 快速分析</b><button
            class="ghost square"
            aria-label="关闭 AI 快速分析"
            @click="closeQuick"
          >
            <Icon name="close" />
          </button>
        </div>
        <div class="fly-body">
          <div class="aiProduct">
            <Photo :item="photo.product" />
            <div><b :title="photo.product.title">{{ photo.product.title }}</b><span class="sm muted">{{ photo.product.asin }} · {{ focus.variants.length>1?'同款共用建议':price(photo.product) }}</span></div>
          </div>
          <div
            v-if="ai.error"
            class="issue"
            role="alert"
          >
            {{ ai.error }}
          </div>
          <template v-if="quickTask?.answer">
            <Advice :task="quickTask" />
            <label
              v-if="focus.variants.length>1"
              class="between pickcolor"
            >
              仅处理
              <select
                v-model="ai.selection[focus.key]"
                aria-label="选择处理变体"
              >
                <option
                  v-for="v in focus.variants"
                  :key="v.product.asin"
                  :value="v.product.asin"
                >{{ variantName(focus,v) }}{{ handled(v)?' · '+stateName(v):'' }}</option>
              </select>
            </label>
            <Actions
              :row="photo"
              :task="quickTask"
              :busy="working"
              :writable="writable"
              @choose="act(photo!,$event)"
            />
          </template>
          <Claim
            v-else-if="quickTask"
            :tasks="[quickTask]"
            @refresh="ai.refresh()"
          />
          <span v-else-if="ai.busy">正在提交…</span>
          <button
            v-else
            @click="ai.submit([focus],false)"
          >
            重新提交
          </button>
        </div>
      </div>
    </dialog>
    <ImagePreviewDialog
      v-if="zoom"
      title="商品图片预览"
      :description="zoom.asin"
      @close="zoom=undefined"
    >
      <AuthenticatedCatalogImage
        v-if="zoom.imageUrl"
        :image-url="zoom.imageUrl"
        variant="original"
        :alt="zoom.asin"
      />
    </ImagePreviewDialog>
  </div>
</template>
<style src="../styles/watchInbox.css"></style>
