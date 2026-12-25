<script setup lang="ts">
import {ref,computed,onMounted} from 'vue'
import {market,time,type Pool} from '@/api/market'
import {syncError} from '@/api/oalur'
import '@/styles/oalurResearch.css'
defineProps<{tab:string}>()
const names:Record<string,string>={PROFILE:'商品标题、品牌、图片与基础资料',REVERSE:'ASIN 反查关键词',MARKET:'价格、销量、排名与评分',SIZE:'尺寸与重量',FEES:'FBA 与佣金',MONTHLY:'月销量趋势',DAILY:'近 1 天销量',EMPTY:'暂无数据重查间隔',SEARCH:'搜产品与潜力新品',WEEK:'周度挖词',MONTH:'月度挖词',EXACT_WEEK:'周度精准查词',EXACT_MONTH:'月度精准查词',REVIEWS:'商品评论',CATEGORY:'类目',FREQUENCY:'词频',DISTRIBUTION:'流量分布',ARCHIVE:'历史基础资料'}
const modules:Record<string,string>={WATCH:'上新监控',SYNC:'定时与手动同步',search:'搜产品',new:'潜力新品',keywords:'关键词研究',opportunity:'机会分析',candidate:'候选池',development:'新品开发'}
const outcomes:Record<string,string>={HIT:'缓存命中',JOIN:'合并并发',SUCCESS:'查询成功',NEGATIVE:'暂无数据期内复用',NO_DATA:'外部无数据',ERROR:'外部失败'}
const page=ref(0),state=ref<Pool>(),policy=ref<Record<string,number>>({}),busy=ref(false),msg=ref('')
const total=(keys:string[])=>state.value?.usage.reduce((sum,row)=>sum+(keys.includes(row.outcome)?row.count:0),0)??0
const invalid=computed(()=>Object.values(policy.value).some(h=>!Number.isInteger(h)||h<1||h>8760))
async function read(n=0,save=false){
 if(busy.value)return
 busy.value=true;msg.value=''
 try{
  if(save){await market.policy(policy.value);msg.value='时效已保存。下次读取时按新规则判断，未发起外部查询。'}
  state.value=await market.pool(n);page.value=n;policy.value={...state.value.policy}
 }catch(e){msg.value=syncError(e)}finally{busy.value=false}
}
onMounted(()=>read())
</script>
<template>
  <section class="og-panel">
    <div class="og-line">
      <b>{{ tab }}</b><small>鸥鹭 · 美国站 · 北京时间</small><button
        class="og-end"
        :disabled="busy"
        @click="read(page)"
      >
        刷新本地统计
      </button>
    </div>
    <div
      v-if="msg"
      class="og-band"
      role="status"
    >
      {{ msg }}
    </div>
    <template v-if="state">
      <div class="og-kpis">
        <span>商品 ASIN<b>{{ state.products }}</b></span><span>当前缓存键<b>{{ state.total }}</b></span><span>历史数据点<b>{{ state.history }}</b></span><span>去重评论<b>{{ state.reviews }}</b></span><span>30 天复用 / 合并<b>{{ total(['HIT','NEGATIVE','JOIN']) }}</b></span><span>30 天外部查询<b>{{ total(['SUCCESS','NO_DATA','ERROR']) }}</b></span>
      </div>
      <template v-if="tab==='统一数据池'">
        <div class="og-scroll">
          <table>
            <thead><tr><th>数据项</th><th>查询对象</th><th>最近成功</th><th>到期 / 可重试</th><th>状态</th></tr></thead>
            <tbody>
              <tr
                v-for="(r,i) in state.rows"
                :key="i"
              >
                <td>{{ names[r.kind] }}</td><td>{{ r.subject }}</td><td>{{ time(r.at) }}</td><td>{{ time(r.until) }}</td><td
                  :title="r.note"
                  :class="Date.parse(r.until)<=Date.now()||r.negative?'og-warn':'og-up'"
                >
                  {{ Date.parse(r.until)<=Date.now()?'下次按需刷新':r.negative?(r.at?'暂缺 · 保留旧值':'暂无数据'):'可复用' }}
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="og-line">
          <small>同一条件保留最新有效数据。日、月趋势和已转入开发的快照独立保留。</small><button
            class="og-end"
            :disabled="busy||!page"
            @click="read(page-1)"
          >
            上一页
          </button>{{ page+1 }} / {{ Math.max(1,Math.ceil(state.total/30)) }}<button
            :disabled="busy||(page+1)*30>=state.total"
            @click="read(page+1)"
          >
            下一页
          </button>
        </div>
      </template>
      <template v-if="tab==='数据时效'">
        <p>有效期按小时填写。24 小时的商品行情与近 1 天销量在美国站换日时更新，月趋势跨月刷新。接口同时返回的字段随本次成功查询入库。</p>
        <div class="og-policy">
          <label
            v-for="(name,k) in names"
            :key="k"
          >{{ name }}<input
            v-model="policy[k]"
            type="number"
            min="1"
            max="8760"
          > 小时 <small v-if="policy[k]&&policy[k]!%24===0">({{ policy[k]!/24 }} 天)</small></label>
        </div>
        <div class="og-line">
          <small>可设置 1–8760 小时，缩短有效期可能增加额度消耗。</small><button
            class="og-primary og-end"
            :disabled="busy||invalid"
            @click="read(0,true)"
          >
            保存时效
          </button>
        </div>
      </template>
      <template v-else-if="tab==='额度分析'">
        <small>近 30 天按业务查询统计，不含纯本地浏览、令牌及额度查询。实际扣费以鸥鹭账单为准。</small>
        <div class="og-scroll">
          <table>
            <thead><tr><th>功能</th><th>数据项</th><th>结果</th><th>次数</th></tr></thead><tbody>
              <tr
                v-for="(r,i) in state.usage"
                :key="i"
              >
                <td>{{ modules[r.module]||r.module }}</td><td>{{ names[r.kind] }}</td><td>{{ outcomes[r.outcome] }}</td><td>{{ r.count }}</td>
              </tr>
            </tbody>
          </table><p v-if="!state.usage.length">
            尚无查询记录
          </p>
        </div>
      </template>
    </template>
  </section>
</template>
<style scoped>
.og-policy{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,330px),1fr));gap:6px}.og-policy label{display:flex;align-items:center;gap:6px;padding:8px;background:#f6f9fd;flex-wrap:wrap}.og-policy input{width:82px;margin-left:auto}
</style>
