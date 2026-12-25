<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { oalurApi, syncError, type ErpQuota, type OalurStatus } from '@/api/oalur'
import OalurAccount from '@/components/oalur/OalurAccount.vue'
import { beijingDateTime } from '@/utils/dateTime'
import '@/styles/oalurResearch.css'

const balance = ref<ErpQuota>()
const input = ref('')
const busy = ref(false)
const error = ref('')
const saved = ref(false)
const account = ref<OalurStatus>()
const connected = ref(false)
async function openAccount() {
  if (busy.value) return
  busy.value = true
  error.value = ''
  connected.value = false
  try {
    const status = await oalurApi.status()
    if (status.installed && ['QUEUED', 'RUNNING'].includes(status.run?.state ?? '')) {
      error.value = '鸥鹭正在同步，请在本批结束后更换账号。'
      return
    }
    account.value = status
  } catch (e) {
    error.value = syncError(e)
  } finally {
    busy.value = false
  }
}
function verified() {
  account.value = undefined
  connected.value = true
  window.dispatchEvent(new Event('oalur:verified'))
}
const format = (amount: number) => amount.toLocaleString('zh-CN')
const occupied = computed(() => (balance.value?.consumed ?? 0) + (balance.value?.reserved ?? 0))
const changed = computed(() => !!balance.value && input.value !== String(balance.value.total))
const invalid = computed(() => {
  if (!/^[0-9]{1,9}$/.test(input.value)) return '请输入 0 至 999,999,999 的整数。'
  if (Number(input.value) < occupied.value) return '总额度不能低于已消耗与预留之和 ' + format(occupied.value) + '。'
  return ''
})
async function refresh() {
  if (busy.value) return
  const preserve = changed.value
  busy.value = true
  error.value = ''
  saved.value = false
  try {
    balance.value = await oalurApi.erpQuota()
    if (!preserve) input.value = String(balance.value.total)
  } catch (e) {
    error.value = syncError(e)
  } finally {
    busy.value = false
  }
}
async function save() {
  if (busy.value || !balance.value || invalid.value || !changed.value) return
  busy.value = true
  saved.value = false
  error.value = ''
  try {
    balance.value = await oalurApi.setErpQuota(Number(input.value), balance.value.revision)
    input.value = String(balance.value.total)
    saved.value = true
  } catch (e) {
    error.value = syncError(e)
  } finally {
    busy.value = false
  }
}
onMounted(refresh)
</script>

<template>
  <div class="og-work quota-page">
    <section
      class="og-panel"
      aria-labelledby="quota-heading"
    >
      <div class="og-line">
        <h1 id="quota-heading">
          九更ERP额度
        </h1>
        <span class="scope">当前环境</span>
        <RouterLink
          class="og-end og-btn"
          to="/selection/oalur"
        >
          鸥鹭同步
        </RouterLink>
        <button
          :disabled="busy"
          @click="openAccount"
        >
          密钥与账号
        </button>
        <button
          :disabled="busy"
          @click="refresh"
        >
          刷新用量
        </button>
      </div>
      <p
        v-if="error"
        class="og-band"
        role="alert"
      >
        {{ error }}
      </p>
      <OalurAccount
        v-if="account"
        :status="account"
        @initialized="account=$event"
        @close="account=undefined"
        @verified="verified"
      />
      <p
        v-if="connected"
        class="available"
        role="status"
      >
        鸥鹭账号已验证。可到「鸥鹭同步」查看连接状态。
      </p>
      <p v-if="!balance&&busy">
        正在读取额度…
      </p>
      <template v-if="balance">
        <div class="og-kpis">
          <span>可用额度<b :class="balance.remaining?'available':'og-warn'">{{ format(balance.remaining) }}</b></span>
          <span>累计消耗（估算）<b>{{ format(balance.consumed) }}</b></span>
          <span>总额度<b>{{ format(balance.total) }}</b></span>
          <span>业务请求次数<b>{{ format(balance.requests) }}</b></span>
        </div>
        <p class="period">
          自 {{ beijingDateTime(balance.startedAt) }}（北京时间）起累计，之前的调用不计入。<template v-if="balance.reserved">
            查询中已预留 {{ format(balance.reserved) }}。
          </template>
        </p>
        <form
          novalidate
          @submit.prevent="save"
        >
          <label for="quota-total">九更ERP总额度</label>
          <div class="og-line">
            <input
              id="quota-total"
              v-model.trim="input"
              type="text"
              inputmode="numeric"
              autocomplete="off"
              :disabled="busy"
              aria-describedby="quota-note"
              :aria-invalid="!!invalid"
              @input="saved=false;error=''"
            >
            <button
              class="og-primary"
              type="submit"
              :disabled="busy||!!invalid||!changed"
            >
              保存设置
            </button>
            <span
              v-if="saved"
              class="og-up"
              role="status"
            >额度已更新</span>
          </div>
          <p
            id="quota-note"
            :class="{'og-warn':invalid||Number(input)===occupied}"
            aria-live="polite"
          >
            <template v-if="invalid">
              {{ invalid }}
            </template>
            <template v-else-if="Number(input)===occupied">
              {{ changed?'保存后将暂停新的业务查询。':'暂无可用额度，请提高总额度后重试。' }}缓存仍可使用。
            </template>
            <template v-else-if="changed">
              保存后可用 {{ format(Number(input)-occupied) }}，已用额度保留。
            </template>
            <template v-else>
              默认 10,000。调整总额度保留已用量，额度不会按月自动重置。
            </template>
          </p>
        </form>
        <div class="rules">
          <h2>如何计数</h2>
          <p>本地和线上分别设置、独立累计。修改这里的额度不会改变鸥鹭账号余额。</p>
          <p>每次成功的业务请求计 1，搜索按页计。业务请求次数包含失败和重试，失败不扣额度。</p>
          <p>读取缓存、获取令牌和刷新账号额度不计入业务请求。实际扣费以鸥鹭账单为准。</p>
        </div>
      </template>
    </section>
  </div>
</template>

<style scoped>
.quota-page{max-width:940px}
.quota-page .og-panel{padding:16px;gap:12px}
h1,h2{font-size:16px;font-weight:650;margin:0}
h2{font-size:14px;margin-bottom:4px}
.scope{color:#285bad;background:#edf4ff;border-radius:4px;font-size:12px;padding:2px 7px}
.og-kpis{grid-template-columns:repeat(4,minmax(0,1fr))}
.og-kpis>span{padding:10px 12px;gap:4px;overflow-wrap:anywhere}
.og-kpis b{font-size:21px}
.og-kpis .available{color:#205ebd}
form,.rules{border-top:1px solid var(--line,#dce4ee);padding-top:14px}
form{display:grid;gap:7px}
form label{font-weight:600}
.quota-page form input{width:215px;min-height:40px;font-size:16px;font-variant-numeric:tabular-nums}
.quota-page form button{min-height:40px;padding-inline:16px}
p,.rules{color:#546983;line-height:1.75}
.period{font-size:12px}
[role=alert]{color:#a83824}
@media(max-width:680px){.og-kpis{grid-template-columns:repeat(2,minmax(0,1fr))}.quota-page .og-panel{padding:10px}}
</style>
