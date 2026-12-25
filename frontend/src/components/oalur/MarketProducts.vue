<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {useRoute,RouterLink} from 'vue-router'
import {session} from '@/state/session'
import {createRequestId} from '@/utils/requestId'
import {launchApi} from '@/api/launch'
import {market,receipt,num,usd,time,type Query,type Saved} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import AccessDialog from '@/components/AccessDialog.vue'
import CandidateDemand from '../launch/CandidateDemand.vue'
import MarketExtras from './MarketExtras.vue'
const props=defineProps<{fresh:boolean}>()
const module=props.fresh?'new':'search'
const route=useRoute()
const can=computed(()=>session.canAccess(['selection.write']))
const form=ref({field:route.query.asin?'asin':'term',value:String(route.query.asin||route.query.term||''),age:props.fresh?'RECENT_90_DAY':'',min:props.fresh?'30':'',max:props.fresh?'100':'',rank:'',category:'',sort:'saleNum'})
type Plan=typeof form.value
const plans=ref<Saved<Plan>[]>([]),name=ref(''),plan=ref(''),cats=ref<{id:string;name:string}[]>([])
const busy=ref(false),msg=ref(''),error=ref(''),notice=ref(''),rows=ref<OalurData[]>([]),page=ref(1),more=ref(false),mode=ref<'library'|'query'|'cached'>('library')
const selected=ref<OalurData>(),checked=ref<string[]>([]),compare=ref(false)
const low=ref<number|''>(''),high=ref<number|''>(''),minScore=ref<number|''>(''),hide=ref(false)
const candidates=ref<Record<string,string>>({}),monitors=ref<Record<string,string>>({}),ignored=ref<string[]>([])
const exact=computed(()=>form.value.field==='asin')
const combined=computed(()=>!exact.value&&/[,，\n\r\t]/.test(form.value.value))
const resultPlan=ref<Plan>(),visible=computed(()=>rows.value.filter(p=>{
 const f=resultPlan.value
 if(hide.value&&ignored.value.includes(p.asin))return false
 if(mode.value==='library'&&f&&f.field!=='asin'){
  if(f.age&&(!p.listedAt||Date.now()-Date.parse(p.listedAt)>Number(f.age.split('_')[1])*86400000))return false
  if(f.min!==''&&(p.sales30==null||p.sales30<+f.min)||f.max!==''&&(p.ratingCount==null||p.ratingCount>+f.max)||f.rank!==''&&(p.bsr==null||p.bsr>+f.rank))return false
 }
 return (low.value===''||p.price!=null&&p.price>=low.value)&&(high.value===''||p.price!=null&&p.price<=high.value)&&(minScore.value===''||p.rating!=null&&p.rating>=minScore.value)
}))
const chosen=computed(()=>rows.value.filter(p=>checked.value.includes(p.asin)))
async function run(f:()=>Promise<void>){
 if(busy.value)return
 busy.value=true;error.value='';notice.value=''
 try{await f()}catch(e){error.value=syncError(e)}finally{busy.value=false}
}
function search(which:typeof mode.value,n=1,existing?:Plan){
 const f={...existing??form.value}
 void run(async()=>{
  const s=f.value.trim()
  if(f.field==='asin'&&!/^[a-zA-Z0-9]{10}$/.test(s))throw new Error('请输入 10 位美国站 ASIN')
  if(f.field!=='asin'&&which==='library'&&/[,，\n\r\t]/.test(s))which='cached'
  if(which==='library'){
   const r=await market.library(s,n-1)
   rows.value=r.rows;more.value=r.more;msg.value='本地商品库 · 0 次外部查询 · 每页 40 条，按 ASIN / 资料文本检索，区间筛选仅限本页'
  }else{
   const q:Query=f.field==='asin'?{module,kind:'MARKET',asin:s.toUpperCase()}:{module,kind:'SEARCH',page:n,[f.field]:s,sort:f.sort,age:f.age,category_ids:f.category}
   if(q.kind==='SEARCH'){
    if(f.min!=='')q.sales_num_range=[+f.min,100000000]
    if(f.max!=='')q.ratings_range=[0,+f.max]
    if(f.rank!=='')q.rank_range=[1,+f.rank]
   }
   const r=await market.query<OalurData>(q,which==='cached')
   rows.value=r.product?[r.product]:(r.data?.rows??[]).map(row=>({...row,channel:'API' as const}))
   more.value=q.kind==='SEARCH'&&!!rows.value.length&&n<100&&(r.data?.total??0)>rows.value.length*n
   msg.value=receipt(r)+(r.data?.total?' · 匹配 '+num(r.data.total)+' 款':'')
  }
  mode.value=which;resultPlan.value=f;page.value=n;checked.value=[]
 })
}
function categories(){void run(async()=>{
 const r=await market.query<{id:string;name:string}>({module,kind:'CATEGORY'},!can.value)
 cats.value=r.data?.rows??[];notice.value=receipt(r)
})}
function save(remove=false){void run(async()=>{
 const key=remove?plan.value:name.value.trim()
 if(!key)return
 await market.save('PLAN',key,form.value,remove);plans.value=await market.mine<Plan>('PLAN');plan.value=remove?'':key;name.value='';notice.value=remove?'方案已删除':'已保存，可在搜产品和潜力新品复用'
})}
function restore(){const s=plans.value.find(x=>x.key===plan.value);if(s)form.value={...s.data}}
function add(p:OalurData,monitor=false){void run(async()=>{
 if(monitor){
  const [r]=await market.monitor(p.asin)
  if(!r?.id)throw new Error(r?.message||'加入监控失败')
  monitors.value[p.asin]=r.id;notice.value=r.status==='CREATED'?'已加入监控，未发起 Apify 采集':'该商品已在监控中'
 }else{
  const r=await launchApi(false).create({type:'AMAZON',asinOrUrl:p.asin,title:(p.title||p.asin).slice(0,300),owner:session.user.value?.displayName||'选品负责人',reason:'来自鸥鹭'+(props.fresh?'潜力新品':'搜产品'),channel:'AMAZON',requestId:createRequestId()})
  candidates.value[p.asin]=r.id;notice.value=r.reused?'已在候选池':'已加入候选池'
 }
})}
function ignore(p:OalurData){void run(async()=>{
 const next=ignored.value.includes(p.asin)?ignored.value.filter(a=>a!==p.asin):[p.asin,...ignored.value].slice(0,500)
 await market.save('PLAN','__hidden__',{asins:next});ignored.value=next;hide.value=true
})}
function openProduct(p:OalurData){
 void run(async()=>{
  const local=await market.query({module,kind:'MARKET',asin:p.asin},true)
  selected.value=local.product??p
 })
}
function updated(p:OalurData){
 selected.value=p;rows.value=rows.value.map(x=>x.asin===p.asin?p:x)
}
onMounted(()=>{
 search('library')
 void market.mine<Plan&{asins?:string[]}>('PLAN').then(list=>{
  ignored.value=list.find(x=>x.key==='__hidden__')?.data.asins??[];hide.value=!!ignored.value.length;plans.value=list.filter(x=>x.key!=='__hidden__')
 }).catch(e=>{error.value=syncError(e)})
})
</script>
<template>
  <section class="og-panel">
    <div class="og-line">
      <b>{{ fresh?'潜力新品':'搜产品' }}</b><span class="og-pill">美国站 · 近 30 天</span>
      <small>{{ fresh?'从上架时间、销量和评分数筛选，再核实价格与成本。':'本地搜索免费。按需查询先查数据池，未命中时每页最多发起 1 次商品查询。' }}</small>
      <RouterLink
        class="og-end"
        to="/selection/candidates"
      >
        候选池 →
      </RouterLink>
    </div>
    <div class="og-line">
      <select
        v-model="form.field"
        aria-label="搜索类型"
      >
        <option
          v-for="(label,k) in {term:'关键词',asin:'ASIN',brands:'品牌',shop_name:'店铺',seller_id:'卖家 ID',pasins:'父 ASIN'}"
          :key="k"
          :value="k"
        >
          {{ label }}
        </option>
      </select>
      <input
        v-if="exact"
        v-model="form.value"
        class="og-term"
        placeholder="输入单个美国站 ASIN"
        @keyup.enter="search('library')"
      >
      <textarea
        v-else
        v-model="form.value"
        aria-label="组合筛选值"
        rows="1"
        class="og-term"
        placeholder="多项用逗号或换行分隔"
        @keydown.enter.exact.prevent="search('library')"
      />
      <template v-if="!exact">
        <select
          v-model="form.age"
          aria-label="上架时间"
        >
          <option value="">
            上架不限
          </option><option value="RECENT_30_DAY">
            近 30 天上架
          </option><option value="RECENT_90_DAY">
            近 90 天上架
          </option>
        </select>
        <label>销量 ≥ <input
          v-model="form.min"
          type="number"
          min="0"
        ></label>
        <label>评分数 ≤ <input
          v-model="form.max"
          type="number"
          min="0"
        ></label>
        <label>大类排名 ≤ <input
          v-model="form.rank"
          type="number"
          min="1"
        ></label>
        <select
          v-model="form.sort"
          aria-label="接口排序"
        >
          <option
            v-for="(t,k) in {saleNum:'按销量',salesVolume:'按销售额',price:'按售价',generateDate:'按上架时间','topPathBsr.bsr':'按大类排名'}"
            :key="k"
            :value="k"
          >
            {{ t }}
          </option>
        </select>
      </template>
      <button
        v-if="!combined"
        :disabled="busy"
        @click="search('library')"
      >
        搜本地库
      </button><button
        :disabled="busy"
        @click="search('cached')"
      >
        查相同条件缓存
      </button>
      <button
        v-if="can"
        class="og-primary"
        :disabled="busy"
        @click="search('query')"
      >
        按需查询
      </button>
    </div>
    <small v-if="!exact">每个筛选条件最多 20 项，共用一份分页结果。按需查询每页最多 1 次，整组条件相同可复用。</small>
    <details>
      <summary>类目与筛选方案</summary><div class="og-line">
        <button
          :disabled="busy"
          @click="categories"
        >
          读取类目{{ can?'（按需）':'' }}
        </button>
        <input
          v-model="form.category"
          list="og-cats"
          placeholder="类目 ID，逗号分隔"
        ><datalist id="og-cats">
          <option
            v-for="c in cats"
            :key="c.id"
            :value="c.id"
          >
            {{ c.name }}
          </option>
        </datalist>
        <select
          v-model="plan"
          @change="restore"
        >
          <option value="">
            已保存方案
          </option><option
            v-for="s in plans.filter(x=>x.key!=='__hidden__')"
            :key="s.key"
            :value="s.key"
          >
            {{ s.key }}
          </option>
        </select>
        <template v-if="can">
          <button
            v-if="plan"
            :disabled="busy"
            @click="save(true)"
          >
            删除方案
          </button><input
            v-model="name"
            maxlength="50"
            placeholder="方案名，同名更新"
          ><button
            :disabled="busy||!name.trim()||name.trim()==='__hidden__'"
            @click="save()"
          >
            保存方案
          </button>
        </template>
      </div>
    </details>
  </section>
  <section class="og-panel">
    <div class="og-line">
      <b>本页 {{ visible.length }} 款</b><label>售价 $ <input
        v-model="low"
        type="number"
        min="0"
      > – <input
        v-model="high"
        type="number"
        min="0"
      ></label><label>评分 ≥ <input
        v-model="minScore"
        type="number"
        min="0"
        max="5"
        step="0.1"
      ></label>
      <label><input
        v-model="hide"
        type="checkbox"
      > 隐藏暂不做 ({{ ignored.length }})</label>
      <button
        :disabled="chosen.length<2"
        @click="compare=true"
      >
        对比已选 {{ chosen.length }} / 6
      </button>
      <small class="og-end">{{ busy?'处理中…':msg }}</small>
    </div>
    <div
      v-if="error||notice"
      role="status"
      class="og-band"
      :class="{'og-warn':error}"
    >
      {{ error||notice }}
    </div>
    <div class="og-scroll">
      <table>
        <thead><tr><th>商品 / ASIN</th><th>售价</th><th>近30天销量</th><th>购买标识</th><th>销售额</th><th>大类 BSR</th><th>评分 / 评分数</th><th>上架日</th><th>操作</th></tr></thead>
        <tbody>
          <tr
            v-for="p in visible"
            :key="p.asin"
          >
            <td>
              <div class="og-line">
                <input
                  v-model="checked"
                  type="checkbox"
                  :value="p.asin"
                  :aria-label="'选择 '+p.asin"
                  :disabled="checked.length>=6&&!checked.includes(p.asin)"
                >
                <AuthenticatedCatalogImage
                  class="og-thumb"
                  :image-url="p.imageUrl"
                  :alt="p.asin"
                />
                <div class="og-title">
                  <button
                    class="og-link"
                    :title="p.title"
                    @click="openProduct(p)"
                  >
                    {{ p.title||p.asin+' · 详情待补' }}
                  </button><small>{{ p.asin }} · {{ p.brand||(p.keywords?.length?p.keywords.length+' 个反查词':'品牌待补') }} <span
                    v-if="p.stale?.length"
                    class="og-warn"
                  >含历史值</span></small>
                </div>
              </div>
            </td>
            <td>{{ usd(p.price) }}</td><td :title="time(p.fieldTimes?.sales30||p.observedAt)">
              <b>{{ num(p.sales30) }}</b>
            </td><td>{{ p.purchases||'—' }}</td><td>{{ usd(p.revenue) }}</td><td>{{ num(p.bsr) }}</td><td>{{ num(p.rating) }} / {{ num(p.ratingCount) }}</td><td>{{ p.listedAt||'—' }}</td>
            <td>
              <div class="og-line">
                <RouterLink :to="{path:'/selection/keywords',query:{asin:p.asin}}">
                  反查词
                </RouterLink>
                <RouterLink
                  v-if="candidates[p.asin]"
                  :to="'/selection/candidates/'+candidates[p.asin]"
                >
                  查看候选
                </RouterLink><button
                  v-else-if="can"
                  :disabled="busy"
                  @click="add(p)"
                >
                  加入候选
                </button>
                <RouterLink
                  v-if="monitors[p.asin]"
                  :to="'/product-monitoring/'+monitors[p.asin]"
                >
                  查看监控
                </RouterLink><button
                  v-else-if="session.canAccess(['monitoring.write'])"
                  :disabled="busy"
                  @click="add(p,true)"
                >
                  监控
                </button>
                <button
                  v-if="can"
                  class="og-link"
                  :disabled="busy"
                  @click="ignore(p)"
                >
                  {{ ignored.includes(p.asin)?'恢复':'暂不做' }}
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <p
        v-if="!visible.length"
        class="og-empty"
      >
        {{ busy?'正在读取…':'本页没有匹配商品。可放宽区间、翻页或按需查询鸥鹭。' }}
      </p>
    </div>
    <div class="og-line">
      <small>销量与子体购买标识分列。价格、评分只筛本页。翻页沿用已提交条件。</small><button
        class="og-end"
        :disabled="busy||page===1"
        @click="search(mode,page-1,resultPlan)"
      >
        上一页
      </button>第 {{ page }} 页<button
        :disabled="busy||!more"
        @click="search(mode,page+1,resultPlan)"
      >
        下一页{{ mode==='query'?' · 按需':'' }}
      </button>
    </div>
  </section>
  <AccessDialog
    v-if="selected"
    wide
    :title="selected.asin+' · '+(selected.brand||'商品资料')"
    @close="selected=undefined"
  >
    <div class="og-work">
      <h3>{{ selected.title }}</h3><p>{{ selected.dimensions||'尺寸待补' }} · {{ selected.weight||'重量待补' }} · 变体 {{ num(selected.variants) }} · 卖家 {{ num(selected.sellerCount) }}</p>
      <CandidateDemand :data="selected" /><MarketExtras
        :asin="selected.asin"
        :product="selected"
        :module="module"
        initial
        @updated="updated"
      />
    </div>
  </AccessDialog>
  <AccessDialog
    v-if="compare"
    wide
    title="商品对比 · 当前数据池"
    @close="compare=false"
  >
    <div class="og-work">
      <div class="og-scroll">
        <table>
          <thead><tr><th>ASIN</th><th>售价</th><th>销量</th><th>评分数</th><th>大类 BSR</th><th>履约费</th><th>佣金</th><th>上架日</th></tr></thead>
          <tbody>
            <tr
              v-for="p in chosen"
              :key="p.asin"
            >
              <td>{{ p.asin }}</td><td>{{ usd(p.price) }}</td><td>{{ num(p.sales30) }}</td><td>{{ num(p.ratingCount) }}</td><td>{{ num(p.bsr) }}</td><td>{{ usd(p.fbaFee) }}</td><td>{{ usd(p.commission) }}</td><td>{{ p.listedAt||'—' }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <RouterLink :to="{path:'/selection/keywords',query:{asin:checked.join(',')}}">
        对比已选商品反查词 →
      </RouterLink>
    </div>
  </AccessDialog>
</template>
<style scoped>
textarea.og-term{resize:vertical}
.og-term{flex:1 1 220px;min-width:110px}.og-line input[type=number]{width:78px}.og-thumb{width:46px!important;height:46px!important;flex:none}.og-title{width:220px;display:grid}.og-title>*{white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.og-empty{padding:30px;text-align:center;color:#607590}.og-scroll td:first-child{min-width:326px}.og-scroll td:first-child :deep(img){width:46px;height:46px;object-fit:contain}
</style>
