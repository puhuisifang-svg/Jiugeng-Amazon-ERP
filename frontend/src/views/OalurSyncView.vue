<script setup lang="ts">
import {RouterLink} from 'vue-router'
import PoolAdmin from '@/components/oalur/PoolAdmin.vue'
import {marketTitle} from '@/components/oalur/marketFacts'
import {announceOalurResults} from '@/components/oalur/refresh'
import {computed,onMounted,onBeforeUnmount,ref} from 'vue'
import {oalurApi,runMessage,syncError,type OalurSettings,type OalurItem,type OalurStatus,type OalurRun} from '@/api/oalur'
import {beijingDateTime} from '@/utils/dateTime'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import AccessDialog from '@/components/AccessDialog.vue'
import OalurAccount from '@/components/oalur/OalurAccount.vue'
import CandidateDemand from '@/components/launch/CandidateDemand.vue'
import {vSingleSelect} from '@/directives/singleSelect'
import ListPagination from '@/components/ListPagination.vue'
const state=ref<OalurStatus>(),items=ref<OalurItem[]>([]),total=ref(0),page=ref(1),error=ref(''),busy=ref(false)
const edit=ref<OalurSettings>(),account=ref(false),logs=ref<OalurRun[]>(),selected=ref(''),confirmRun=ref(false)
const row=computed(()=>items.value.find(item=>item.asin===selected.value))
const run=computed(()=>state.value?.run)
const ready=computed(()=>state.value?.installed && state.value.connection==='READY')
const running=computed(()=>['QUEUED','RUNNING'].includes(state.value?.run?.state||''))
const tokenRequired=computed(()=>state.value?.connection==='TOKEN_REQUIRED')
const retrying=computed(()=>run.value?.state==='ERROR')
const paused=computed(()=>state.value?.connection==='EXPIRED')
const candidateCount=ref(0),readError=ref(''),notice=ref('')
const pad=(n:number)=>String(n).padStart(2,'0')
const estimated=computed(()=>{
 const s=state.value?.settings
 return total.value+(s?candidateCount.value*(Number(s.monthly)+Number(s.keywords)+Number(s.dailyPoint)):0)
})
const erp=computed(()=>state.value?.erpQuota)
const warning=computed(()=>state.value?.remaining!=null&&state.value.remaining<estimated.value)
const locked=computed(()=>running.value||paused.value||run.value?.state==='ERROR')
const statuses:Record<string,string>={NONE:'待首次查询',PENDING:'待查询',DONE:'已返回 30 天销量',SKIPPED:'已跳过',FAILED:'返回异常',EMPTY:'无数据',PARTIAL:'缺少销量'}
function label(item:OalurItem){
 if(item.state==='PENDING'&&(paused.value||run.value?.state==='ERROR'))return '等待续传'
 return statuses[item.state]||'待查询'
}
const modes=[
 {key:'SMART',title:'智能更新',hint:'只查缺失和到期项'},
 {key:'MISSING',title:'仅补缺失',hint:'跳过已有记录'},
 {key:'FORCE',title:'强制刷新',hint:'重新查询全部选中项'},
]
function noteSummary(note:string){
 // Keep diagnostics verbatim in the row dialog. A missing extension does not invalidate sales.
 return note.replace(/ · HTTP \d+(?: · 业务码 [^ ·]+)? · /g,' · ')
  .replace('商品详情 · 近 30 天暂无详情','近 30 天暂无商品详情')
  .replace(/ · 本次查询暂无数据/g,'暂无数据')
}
function dataTime(item:OalurItem){
 return beijingDateTime(item.data?.fieldTimes?.sales30||item.data?.observedAt)
}
let timer:number|undefined,seq=0,polls=0
async function reload(){
 if(document.hidden)return
 const id=++seq
 const [status,result]=await Promise.allSettled([oalurApi.status(),oalurApi.items(page.value-1)])
 if(seq!==id)return
 readError.value=''
 if(status.status==='fulfilled'){
  if(typeof status.value.settings.monthly!=='boolean'){readError.value='正在更新 API 服务，请稍后刷新';return}
  const old=state.value?.run,latest=status.value.run
  if(latest&&latest.done>0&&(!old||old.id!==latest.id||old.done!==latest.done||old.state!==latest.state)&&latest.state!=='RUNNING')announceOalurResults()
  state.value=status.value
 }else readError.value=syncError(status.reason)
 if(result.status==='fulfilled'){
  items.value=result.value.items;total.value=result.value.total;candidateCount.value=result.value.candidateCount
  if(page.value>1&&!items.value.length){page.value=1;void reload()}
 }else readError.value='明细读取失败，已保留上次结果。'+syncError(result.reason)
}
async function change(fn:()=>Promise<void>){
 if(busy.value)return
 error.value='';notice.value='';busy.value=true
 try{await fn();edit.value=undefined;await reload()}catch(e){error.value=syncError(e);await reload()}
 finally{busy.value=false}
}
function next(n:number){page.value=n;void reload()}
function verified(){
 notice.value='令牌已验证，额度已更新。商品查询需另行确认。'
 account.value=false;error.value='';window.dispatchEvent(new Event('oalur:verified'))
}
const tab=ref('同步任务'),mode=ref('SMART'),expected=ref<number>(),forceOk=ref(false)
let countSerial=0
async function estimate(){
 const id=++countSerial;forceOk.value=false;expected.value=undefined
 try{const n=await oalurApi.estimate(mode.value);if(id===countSerial&&Number.isInteger(n))expected.value=n}catch{ /* Fallback to the full upper bound. */ }
}
function begin(){
 if(!ready.value){account.value=true;return}
 confirmRun.value=true;mode.value='SMART';void estimate()
}
function start(){
 if(!ready.value||!confirmRun.value||running.value||busy.value||!total.value||(mode.value==='FORCE'&&!forceOk.value))return
 confirmRun.value=false;void change(()=>oalurApi.start(mode.value))
}
function refresh(){void reload()}
onMounted(()=>{
 refresh()
 timer=window.setInterval(()=>{if(!account.value&&!edit.value&&!logs.value&&!confirmRun.value&&(running.value||paused.value||++polls%8===0))refresh()},4000)
 window.addEventListener('oalur:verified',refresh);document.addEventListener('visibilitychange',refresh)
})
onBeforeUnmount(()=>{seq++;clearInterval(timer);window.removeEventListener('oalur:verified',refresh);document.removeEventListener('visibilitychange',refresh)})
</script>
<template>
  <div class="oalur-sync">
    <div class="og-line og-tabs">
      <button
        v-for="key in ['同步任务','统一数据池','数据时效','额度分析']"
        :key="key"
        :class="{'og-on':key===tab}"
        :aria-pressed="tab===key"
        @click="tab=key"
      >
        {{ key }}
      </button>
    </div>
    <PoolAdmin
      v-if="tab!=='同步任务'"
      :tab="tab"
    />
    <template v-else>
      <div
        v-if="(error||readError)&&!edit"
        role="alert"
        class="line request-error"
      >
        <strong>{{ error||readError }}</strong>
        <button @click="error='';refresh()">
          刷新页面状态
        </button>
      </div>
      <template v-if="state">
        <section class="slab">
          <div class="line account">
            <svg
              class="bird"
              viewBox="0 0 48 48"
              aria-hidden="true"
            >
              <rect
                width="48"
                height="48"
                rx="12"
                fill="#edf4ff"
              />
              <path
                d="M5 14Q16 12 24 23Q30 12 44 10Q31 17 25 33Q20 22 5 14M6 24Q13 23 19 28L23 36Q16 28 6 24"
                fill="#2c66d9"
              />
              <circle
                cx="33"
                cy="30"
                r="4"
                fill="#ffb448"
              />
            </svg>
            <div>
              <div class="line">
                <h1>鸥鹭 API 同步</h1><span
                  class="badge"
                  :class="{warning:!ready}"
                >{{ !state.installed?(state.keyState==='RESTORE'?'密钥异常':'待初始化'):paused?'令牌失效':tokenRequired?'待获取令牌':ready?'已连接':'待绑定' }}</span>
              </div>
              <div class="line">
                <small>{{ state.account?'AppID '+state.account:state.accessKind==='SHARED'?'已有令牌':'鸥鹭开放平台' }} · {{ state.accessKind==='APP'?'按需续期':ready?'不自动换发':'等待验证' }}</small>
                <button
                  v-if="ready"
                  class="link"
                  :disabled="running||busy"
                  @click="account=true"
                >
                  密钥与账号
                </button>
              </div>
            </div>
            <div class="stat">
              <small>自动同步 · 北京时间</small>{{ state.settings.automatic?'每天 '+pad(state.settings.hour)+':00':'已关闭' }}
            </div>
            <div class="stat">
              <small>最近取得销量</small>{{ state.completedAt?beijingDateTime(state.completedAt):'暂无 API 记录' }}
            </div>
            <div class="line right">
              <button
                :disabled="busy||running"
                @click="edit={...state.settings};error=''"
              >
                同步设置
              </button>
              <button
                class="start"
                :disabled="busy||(ready&&(running||(!total&&run?.state!=='ERROR')))"
                @click="begin"
              >
                {{ !state.installed?(state.keyState==='RESTORE'?'查看恢复方式':'连接 API'):!ready?(tokenRequired?'使用原绑定':paused?'重新验证':'连接 API'):running?'同步中…':retrying?'重试剩余商品':'立即同步' }}
              </button>
            </div>
          </div>
          <div class="numbers">
            <div><small>同步范围 · 美国站</small><strong>{{ total }}</strong> 个 ASIN <small>产品监控与候选池已去重</small></div>
            <div><small>全量查询（不含补采）</small><strong>{{ estimated }}</strong> 次 <small>{{ estimated-total }} 次候选扩展查询</small></div>
            <div>
              <div class="line">
                <small>API 剩余额度</small><button
                  v-if="ready"
                  class="link"
                  :disabled="busy||running"
                  @click="change(oalurApi.quota)"
                >
                  刷新额度
                </button>
              </div>
              <strong :class="{short:warning}">{{ state.remaining?.toLocaleString()??'—' }}</strong>
              <small>{{ state.quotaAt?'上次查询 '+beijingDateTime(state.quotaAt):'连接后可查看' }}</small>
              <small v-if="state.invokes!=null">累计调用 {{ state.invokes.toLocaleString() }}</small>
            </div>
            <div
              v-if="erp"
              class="erp-quota"
            >
              <div class="line">
                <small>九更ERP额度</small>
                <RouterLink
                  class="quota-link"
                  to="/system/oalur-quota"
                >
                  设置
                </RouterLink>
              </div>
              <strong :class="{short:erp.remaining===0}">{{ erp.remaining.toLocaleString('zh-CN') }}</strong> 可用
              <small>总额度 {{ erp.total.toLocaleString('zh-CN') }}<template v-if="erp.reserved"> · 预留 {{ erp.reserved }}</template></small>
              <small>累计消耗 {{ erp.consumed.toLocaleString('zh-CN') }}（估算）</small>
            </div>
            <div>
              <small>本批取得 30 天销量</small><strong :class="{short:run&&!running&&run.sales===0}">{{ run?run.sales+' / '+run.total:'—' }}</strong>
              <small>{{ run?'仅资料 '+run.partial+' · 无数据 '+run.empty+' · 跳过 '+run.skipped:'尚未执行 API 查询' }}</small>
            </div>
          </div>
          <div
            v-if="!state.installed"
            class="hint warning"
          >
            {{ state.keyState==='RESTORE'?'未能加载原密钥，已暂停连接。请恢复当前环境的原密钥。':'首次连接需先生成本环境的独立密钥，再绑定鸥鹭账号。点击「连接 API」开始。' }}
          </div>
          <div
            v-else-if="!ready"
            class="hint"
          >
            {{ tokenRequired?'原应用凭据已加密保留，可直接获取令牌，无需再次填写。':paused?'授权失效，已停止查询。请重新验证。':'使用 AppID 和 App Secret 连接，或仅提供已有令牌。' }}验证只查询额度，商品同步需另行确认。
          </div>
          <div
            v-else-if="notice"
            class="hint"
            role="status"
          >
            {{ notice }}
          </div>
          <div
            v-if="erp?.remaining===0"
            class="line hint warning"
            role="status"
          >
            九更ERP暂无可用额度，仍可复用缓存。<RouterLink to="/system/oalur-quota">
              查看额度设置
            </RouterLink>
          </div>
          <div
            v-if="run"
            class="line hint"
            :class="{warning:!running&&run.state!=='DONE'}"
            role="status"
          >
            <b>{{ runMessage(run.detail) }}</b>
            <span>已处理 {{ run.done }} / {{ run.total }}</span>
            <span v-if="run.failed">{{ run.failed }} 个失败</span>
            <span v-if="run.warnings">{{ run.warnings }} 个商品扩展查询不完整</span>
            <progress
              v-if="running||run.state==='PAUSED'"
              :value="run.done"
              :max="run.total||1"
            />
            <small class="right">{{ beijingDateTime(run.started) }}</small>
          </div>
          <div
            v-if="warning"
            class="hint warning"
          >
            剩余额度低于预计查询次数。可在同步设置中关闭扩展查询或补充额度。
          </div>
        </section>
        <section class="slab detail-list">
          <div class="line sub">
            <h2>同步明细</h2><small>{{ total }} 个商品</small><button
              class="link right"
              @click="change(async()=>{logs=await oalurApi.runs()})"
            >
              同步记录
            </button>
          </div>
          <div class="overflow">
            <table>
              <thead>
                <tr>
                  <th>产品 / ASIN</th><th>所在模块</th><th>售价 USD</th><th>近 30 天销量</th><th>子体公开月销量</th><th>大类 BSR</th><th class="result-column">
                    同步状态
                  </th><th class="time-column">
                    数据时间
                  </th>
                </tr>
              </thead>
              <tbody>
                <tr
                  v-for="item in items"
                  :key="item.asin"
                >
                  <td>
                    <div class="line product">
                      <AuthenticatedCatalogImage
                        v-if="item.image||item.data?.imageUrl"
                        :image-url="item.image||item.data?.imageUrl||''"
                        :fallback-url="item.data?.imageUrl"
                        :alt="item.asin"
                        variant="thumbnail"
                      />
                      <div>
                        <button
                          :title="marketTitle(item.asin,item.title,item.data?.title)"
                          class="link name"
                          @click="selected=item.asin"
                        >
                          {{ marketTitle(item.asin,item.title,item.data?.title) }}
                        </button><small v-if="marketTitle(item.asin,item.title,item.data?.title)!==item.asin">{{ item.asin }}</small>
                      </div>
                    </div>
                  </td>
                  <td><span v-if="item.scope&1">产品监控</span><span v-if="item.scope&2">候选池</span></td>
                  <td>{{ item.data?.price?.toFixed(2)??'—' }}</td>
                  <td class="sales">
                    {{ item.data?.sales30?.toLocaleString()??'—' }}
                  </td>
                  <td>{{ item.data?.purchases??'—' }}</td>
                  <td>{{ item.data?.bsr??'—' }}</td>
                  <td class="result-column">
                    <div class="result-line">
                      <span
                        class="result-label"
                        :class="{
                          success:item.state==='DONE', failed:item.state==='FAILED',
                          partial:item.state==='PARTIAL', pending:item.state==='PENDING',
                        }"
                      >{{ label(item) }}</span>
                      <button
                        v-if="item.note"
                        class="link diagnostic"
                        type="button"
                        :aria-label="item.asin+' 同步详情'"
                        @click="selected=item.asin"
                      >
                        详情
                      </button>
                    </div>
                    <small
                      v-if="item.note"
                      class="item-note"
                    >{{ noteSummary(item.note) }}</small>
                    <small v-if="item.data&&['DONE','PARTIAL'].includes(item.state)&&(item.data.keywords?.length||item.data.monthly)">
                      {{ [item.data.keywords?.length?'关键词 '+item.data.keywords.length+' 项':'',item.data.monthly?'月销量 '+Object.keys(item.data.monthly).length+' 个月':''].filter(Boolean).join(' · ') }}
                    </small>
                    <small v-if="item.data&&!['DONE','PARTIAL'].includes(item.state)">{{ item.data.channel==='API'?'历史 API 数据':'历史网页资料' }}</small>
                  </td>
                  <td class="time-column">
                    <time v-if="item.data">{{ dataTime(item) }}</time>
                    <template v-else>
                      —
                    </template>
                    <small
                      v-if="item.data?.stale?.length"
                      class="short"
                    >含历史值</small>
                  </td>
                </tr>
              </tbody>
            </table>
            <p
              v-if="!items.length"
              class="empty"
            >
              当前范围暂无可同步的美国站 ASIN
            </p>
          </div>
          <div class="sub line">
            <small>Apify 缺项时自动显示同一 ASIN 的鸥鹭补充，保留手填和原采集记录。30 天销量与子体公开月销量分别展示。</small>
          </div>
          <ListPagination
            v-if="total>20"
            :page="page"
            :page-size="20"
            :sizes="[20]"
            :total="total"
            @update:page="next"
          />
        </section>
        <AccessDialog
          v-if="confirmRun"
          :title="retrying?'确认重试未完成商品':'确认本次 API 查询'"
          @close="confirmRun=false"
        >
          <div class="sync-confirm">
            <div
              v-if="retrying&&run"
              class="sync-estimate"
            >
              <div><small>已处理</small><strong>{{ run.done }} / {{ run.total }}</strong> 个</div>
              <b>仅重试未完成和失败的商品</b>
            </div>
            <template v-else>
              <div class="sync-estimate">
                <div>
                  <small>美国站 · 去重后</small>
                  <strong>{{ total }}</strong> 个 ASIN
                </div>
                <div aria-live="polite">
                  <small>{{ expected==null?'全量参考 · 不含补采':'商品及扩展查询 · 含补采上限' }}</small>
                  预计 <strong>{{ expected??estimated }}</strong> 次
                </div>
              </div>
              <fieldset class="sync-mode">
                <legend>同步模式</legend>
                <div class="mode-options">
                  <label
                    v-for="option in modes"
                    :key="option.key"
                    :class="{chosen:mode===option.key}"
                  >
                    <input
                      v-model="mode"
                      type="radio"
                      name="sync-mode"
                      :value="option.key"
                      @change="estimate"
                    >
                    <span>{{ option.title }}<small>{{ option.hint }}</small></span>
                  </label>
                </div>
              </fieldset>
              <label
                v-if="mode==='FORCE'"
                class="force-ack"
              >
                <input
                  v-model="forceOk"
                  type="checkbox"
                >
                我确认重新请求全部已选数据，可能重复计费
              </label>
            </template>
            <div class="sync-rules">
              <div><b>补采规则</b><span>详情无数据且缺少标题或主图时，最多再查一次上月数据，仅补基础资料。</span></div>
              <div><b>同步计划</b><span>本次计入今天的计划。续传时，智能模式会复用已完成项。</span></div>
              <div><b>访问令牌</b><span>{{ state.accessKind==='APP'?'优先复用，本批最多按需换发一次。换发后其他系统的旧令牌会失效。':'令牌失效即停止，不自动换发。' }}</span></div>
            </div>
            <small>实际扣费以鸥鹭为准。</small>
            <p
              v-if="warning"
              role="alert"
            >
              鸥鹭账号额度可能不足，未完成的商品将保留进度。
            </p>
            <p
              v-if="erp&&erp.remaining<(expected??estimated)"
              role="alert"
            >
              九更ERP可用额度 {{ erp.remaining.toLocaleString('zh-CN') }}，用完将停止外部查询，保留未完成进度。
            </p>
          </div>
          <template #footer>
            <button @click="confirmRun=false">
              取消
            </button>
            <button
              class="ui-button-primary"
              :disabled="busy||running||!total||(mode==='FORCE'&&!forceOk)"
              @click="start"
            >
              开始同步
            </button>
          </template>
        </AccessDialog>
        <OalurAccount
          v-if="account"
          :status="state"
          @initialized="state=$event"
          @close="account=false"
          @verified="verified"
        />
        <AccessDialog
          v-if="edit"
          title="鸥鹭同步设置"
          :busy="busy"
          @close="edit=undefined;error=''"
        >
          <div class="settings">
            <div class="line">
              <b>{{ state.account?'AppID '+state.account:ready?'已有令牌':'等待提供令牌' }}</b><small v-if="state.verifiedAt">上次验证 {{ beijingDateTime(state.verifiedAt) }}</small>
            </div>
            <label><input
              v-model="edit.automatic"
              type="checkbox"
            >每天自动同步</label>
            <label>执行时间（北京时间）
              <select
                v-model="edit.hour"
                v-single-select
                :disabled="!edit.automatic"
              >
                <option
                  v-for="i in 24"
                  :key="i"
                  :value="i-1"
                >{{ pad(i-1) }}:00</option>
              </select>
            </label>
            <b>同步范围 · 美国站</b>
            <div class="line">
              <label><input
                v-model="edit.monitoring"
                type="checkbox"
                :disabled="locked"
              >产品监控</label>
              <label><input
                v-model="edit.candidates"
                type="checkbox"
                :disabled="locked"
              >候选池</label>
            </div>
            <b>候选池扩展查询</b>
            <small>基础查询自动包含近 30 天销量、子体公开月销量和商品资料。每勾选一项，每个候选 ASIN 增加一次请求。</small>
            <label><input
              v-model="edit.monthly"
              type="checkbox"
              :disabled="running||paused||!edit.candidates"
            >最近一年月销量趋势</label>
            <label><input
              v-model="edit.dailyPoint"
              type="checkbox"
              :disabled="running||paused||!edit.candidates"
            >近 1 天销量，按采集日期积累</label>
            <label><input
              v-model="edit.keywords"
              type="checkbox"
              :disabled="running||paused||!edit.candidates"
            >ASIN 反查关键词，需流量分析权限</label>
            <small>{{ state.accessKind==='APP'?'按需续期，每批最多一次。再次鉴权失败时暂停。':'已有令牌模式不会自动换发，失效时暂停。' }}</small>
            <p
              v-if="error"
              role="alert"
            >
              {{ error }}
            </p>
          </div>
          <template #footer>
            <button
              :disabled="busy"
              @click="edit=undefined;error=''"
            >
              取消
            </button>
            <button
              class="ui-button-primary"
              :disabled="busy||!edit.monitoring&&!edit.candidates"
              @click="change(()=>oalurApi.configure(edit!))"
            >
              保存设置
            </button>
          </template>
        </AccessDialog>
        <AccessDialog
          v-if="logs"
          title="同步记录 · 北京时间"
          @close="logs=undefined"
        >
          <p v-if="!logs.length">
            暂无同步记录
          </p>
          <div
            v-for="r in logs"
            :key="r.id"
            class="history"
          >
            <strong>{{ r.channel==='API'?'API':'网页历史' }} · {{ r.kind==='DAILY'?'定时':'手动' }} · {{ r.channel==='WEB'?'历史记录':runMessage(r.detail) }}</strong> {{ beijingDateTime(r.started) }}
            <small>已处理 {{ r.done }} / {{ r.total }} · 有销量 {{ r.sales }} · 仅资料 {{ r.partial }} · 无数据 {{ r.empty }} · 跳过 {{ r.skipped }} · 失败 {{ r.failed }}</small>
          </div>
          <template #footer>
            <button @click="logs=undefined">
              关闭
            </button>
          </template>
        </AccessDialog>
        <AccessDialog
          v-if="row"
          :title="'鸥鹭 · '+row.asin"
          wide
          @close="selected=''"
        >
          <div
            v-if="row.note"
            class="sync-diagnostic"
          >
            <strong>{{ label(row) }}</strong>
            <span>{{ row.note }}</span>
          </div>
          <div
            v-if="row.data"
            class="snapshot"
          >
            <div class="line">
              <span>父 ASIN {{ row.data.parent||'—' }}</span><span>评分 {{ row.data.rating??'—' }}</span><span>评分数 {{ row.data.ratingCount??'—' }}</span><span>评论数 {{ row.data.reviewCount??'—' }}</span><span>小类 BSR {{ row.data.subBsr??'—' }}</span>
            </div>
            <CandidateDemand :data="row.data" />
          </div>
          <p v-else>
            暂无鸥鹭数据
          </p>
          <template #footer>
            <button @click="selected=''">
              关闭
            </button>
          </template>
        </AccessDialog>
      </template>
      <p v-else-if="!error&&!readError">
        正在读取鸥鹭同步状态…
      </p>
    </template>
  </div>
</template>
<style scoped>
.og-tabs button{font:inherit;border-radius:4px;background:white;border:1px solid #cfd9ea;color:#344b6d;min-height:32px;padding:4px 11px;cursor:pointer}.og-tabs .og-on{background:#eef5ff;color:#185abd;border-color:#81adeb}
.oalur-sync{display:grid;gap:6px;grid-template-columns:minmax(0,1fr);color:#1b2b44;font-size:13px;font-variant-numeric:tabular-nums}
.slab{border:1px solid #e3e8ef;border-radius:6px;background:white;min-width:0}
.line,.settings label{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.account{padding:13px 16px;gap:12px}.bird{width:42px;height:42px}
h1,h2{margin:0;font-weight:650;font-size:17px}h2{font-size:15px}
small,.muted{font-size:12px;color:#61718b}small,td span{display:block}
.stat,.settings,.snapshot{display:grid;gap:5px}
.stat{padding-left:18px;border-left:1px solid #e3e8ef;margin-left:6px}
.right{margin-left:auto}.sub,.hint{padding:8px 14px}.hint{background:#eef5ff;overflow-wrap:anywhere}
.hint progress{height:9px;flex:1;min-width:80px;accent-color:#2c66d9}
.badge{padding:3px 6px;background:#e8f7ef;color:#167748;border-radius:4px;font-size:12px}
.warning{background:#fff5e4;color:#905313}
.slab button{border:1px solid #cdd7e6;padding:5px 12px;font:inherit;min-height:32px;border-radius:4px;background:white;cursor:pointer}
.slab button:disabled{opacity:.55;cursor:default}.slab .start{background:#3069df;color:white;border-color:#3069df}
.slab .link{color:#255fca;background:none;padding:0;border:0;min-height:24px}
.link:hover{text-decoration:underline}
.overflow{overflow:auto;max-height:calc(100dvh - 326px);min-height:130px}
table{width:100%;border-spacing:0;white-space:nowrap}
td,th{padding:9px 13px;border-bottom:1px solid #e3e8ef;text-align:right}
th{position:sticky;top:0;background:#f6f8fc;color:#586b85;font-size:12px;font-weight:500}
:is(td,th):nth-child(-n+2){text-align:left}
.product{flex-wrap:nowrap}
.product :deep(.catalog-image),.product :deep(img){width:54px;height:54px;object-fit:contain;flex:none}
.name{display:block;max-width:270px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;text-align:left}
.sales{font-weight:650;color:#255fca}.ok{color:#167748}
.empty{text-align:center;color:#64748b;padding:20px}
.settings,.snapshot{padding:10px;gap:15px}
.settings select{min-width:100px;height:34px}.history{border-bottom:1px solid #e3e8ef;padding:10px 4px}
.detail-list :is(th,td){padding:8px 10px}
.detail-list th{z-index:1}
.detail-list tbody tr:hover{background:#f9fbfe}
.detail-list .result-column{text-align:left;white-space:normal;width:212px;min-width:190px;line-height:1.55}
.result-line{display:flex;align-items:center;gap:10px}
.result-line .result-label{display:inline-flex;align-items:center;gap:5px;color:#51637c;font-weight:600}
.result-label::before{content:"";width:6px;height:6px;background:currentColor;border-radius:50%}
.result-line .success{color:#087455}.result-line .failed{color:#b53425}.result-line .partial{color:#99550d}.result-line .pending{color:#235ac1}
.slab .diagnostic{font-size:12px;padding:0 4px;font-weight:500}
.item-note{overflow-wrap:anywhere;display:-webkit-box;-webkit-box-orient:vertical;-webkit-line-clamp:2;overflow:hidden;color:#495c76}
.detail-list .time-column{width:112px;min-width:106px}
.time-column time{display:inline-block;white-space:normal;width:86px;line-height:1.55;font-size:12px}
.sync-diagnostic{display:grid;gap:4px;padding:10px 12px;color:#435875;background:#f3f6fb;border-radius:7px;overflow-wrap:anywhere;line-height:1.6}
.sync-confirm{display:grid;gap:14px;font-size:13px;color:#223754;line-height:1.55;grid-template-columns:minmax(0,1fr)}
.sync-estimate{display:grid;grid-template-columns:2fr 3fr;padding:12px 0;background:#f2f6ff;border-radius:8px;align-items:center;font-variant-numeric:tabular-nums}
.sync-estimate>*{padding:0 16px}
.sync-estimate>*+*{border-left:1px solid #d5e0f5}
.sync-estimate strong{font-size:22px;line-height:1.4;color:#2155b4;font-weight:650}
.sync-mode{margin:0;padding:0;min-width:0;border:none}
.sync-mode legend{padding:0;margin-bottom:7px;font-weight:600}
.mode-options{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:8px}
.mode-options label,.force-ack{display:flex;align-items:flex-start;gap:7px;cursor:pointer}
.mode-options label{border:1px solid #dbe2ed;border-radius:7px;padding:10px;font-weight:600}
.mode-options label:hover{border-color:#9bb8ed}
.mode-options label.chosen{color:#1e53bb;border-color:#6692ec;background:#f5f8ff}
.sync-confirm input:is([type=radio],[type=checkbox]){width:15px;height:15px;min-height:0;flex:none;margin:3px 0 0;accent-color:#245ec9}
.mode-options small{margin-top:3px;font-weight:400}
.sync-rules{display:grid;gap:8px;border-top:1px solid #e7ecf4;padding-top:12px}
.sync-rules>div{display:grid;gap:12px;grid-template-columns:max-content 1fr;color:#50627b}
.sync-rules b{color:#2e435e;font-weight:550}
.sync-confirm p,.force-ack{margin:0;padding:9px 12px;background:#fff5e7;border-radius:7px;color:#904516}
@media(max-width:540px){
 .mode-options{grid-template-columns:1fr;gap:5px}.mode-options label{padding:8px 10px}
 .mode-options span{display:flex;flex:1;flex-wrap:wrap;gap:4px 12px;align-items:center}
 .mode-options small{margin-top:0}.sync-estimate>*{padding:0 10px}.sync-confirm{gap:11px}
}
.history,[role=alert]{overflow-wrap:anywhere}
.request-error{border:1px solid #f1d0c6;background:#fff5ef;padding:6px 12px;border-radius:6px;line-height:1.6}
.request-error button{margin-left:auto;color:inherit;cursor:pointer;background:transparent;border:0;font:inherit;padding:2px 4px;text-decoration:underline}
.request-error strong{font-weight:600}
[role=alert]{color:#a83824}
.snapshot{--pick-ink:#172b49;--pick-muted:#5b6b80;--pick-line:#e3e8ef;--pick-accent:#255fca;--pick-soft:#edf4ff}
@media(max-width:760px){.right{margin-left:0}.stat{padding:0;border:0;margin:0}.overflow{max-height:none}}
.numbers{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,165px),1fr));border-top:1px solid #e6ecf5}
.numbers>div{padding:10px 16px;border-right:1px solid #e6ecf5;line-height:1.55}
.numbers>div:last-child{border:none}.numbers strong{font-size:21px;line-height:32px;font-weight:600}
.numbers .link,.quota-link{display:inline-flex;align-items:center;font-size:12px;min-height:24px}
.quota-link{color:#255fca;text-decoration:none}.quota-link:hover{text-decoration:underline}
.numbers>div{min-width:0;overflow-wrap:anywhere}.numbers .erp-quota strong{color:#225ebc}.numbers .erp-quota .short{color:#99550d}.short{color:#99550d}
@media(max-width:950px){.numbers{grid-template-columns:repeat(3,minmax(0,1fr))}.numbers>div{padding:8px 10px}}
@media(max-width:630px){.numbers{grid-template-columns:repeat(2,minmax(0,1fr))}.numbers>div:last-child{grid-column:1/-1}}
</style>
