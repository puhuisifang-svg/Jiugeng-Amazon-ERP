<script setup lang="ts">
import {computed,ref} from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import {oalurApi,runMessage,syncError,type OalurStatus} from '@/api/oalur'
const props=defineProps<{status:OalurStatus}>()
const emit=defineEmits<{close:[];verified:[]}>()
const appId=ref(''),value=ref(''),busy=ref(false),error=ref('')
const saved=props.status.connection==='TOKEN_REQUIRED'||props.status.accessKind==='APP'
type Mode='saved'|'application'|'token'
const mode=ref<Mode>(saved?'saved':props.status.accessKind==='SHARED'?'token':'application')
const confirmed=ref(false)
const application=computed(()=>mode.value!=='token')
const disabled=computed(()=>busy.value||(mode.value!=='saved'&&!value.value.trim())||
 (application.value&&!confirmed.value)||(mode.value==='application'&&!appId.value.trim()))
const expired=computed(()=>props.status.connection==='EXPIRED')
const held=computed(()=>props.status.run?.state==='PAUSED'||props.status.run?.state==='ERROR')
const title=computed(()=>mode.value==='saved'?'使用已绑定的鸥鹭应用':application.value?'连接鸥鹭应用':'使用已有鸥鹭令牌')
function switchMode(next:Mode){
 value.value='';appId.value='';confirmed.value=false;error.value=''
 mode.value=next
}
async function verify(){
 if(disabled.value)return
 if(mode.value==='application'){
  if(!/^[A-Za-z0-9_-]{6,128}$/.test(appId.value.trim())){error.value='请核对 AppID，不能包含空格或特殊符号';return}
 }else if(mode.value==='token'&&!/^[A-Za-z0-9._~+/=-]{32,8192}$/.test(value.value.trim())){
  error.value='请粘贴完整的 access_token，不含 Bearer 前缀。不要填写 App Secret。'
  return
 }
 busy.value=true;error.value=''
 try{
  const rev=props.status.settings.revision
  const request=application.value?oalurApi.authorize(rev,confirmed.value,
   mode.value==='saved'?undefined:{appId:appId.value.trim(),secret:value.value.trim()})
   :oalurApi.useToken(value.value.trim(),rev)
  value.value='';confirmed.value=false
  await request
  emit('verified')
 }catch(e){error.value=syncError(e)}
 finally{value.value='';busy.value=false}
}
</script>
<template>
  <AccessDialog
    :title="title"
    :busy="busy"
    dialog-class="oalur-account"
    @close="emit('close')"
  >
    <div class="oalur-login">
      <div
        v-if="held&&status.run"
        class="hold"
      >
        <b>保留进度 · 已处理 {{ status.run.done }} / {{ status.run.total }} 个 ASIN</b>
        <span>{{ runMessage(status.run.detail) }}</span>
        <progress
          :value="status.run.done"
          :max="status.run.total||1"
        />
      </div>
      <template v-if="!application">
        <p>从共用系统的管理员处取得当前有效的 access_token。ERP 只查询额度，验证成功后加密保存，不会申请或续发令牌。</p>
        <label>已有访问令牌
          <input
            v-model="value"
            type="password"
            autocomplete="new-password"
            spellcheck="false"
            maxlength="8192"
            placeholder="粘贴 access_token，不含 Bearer"
            :disabled="busy"
            @keydown.enter.prevent="verify"
          >
        </label>
      </template>
      <template v-else>
        <p class="hold">
          获取新令牌会让同一 AppID 的旧令牌失效。其他系统可能需要重新获取令牌。AppID 和 Secret 不会改变。
        </p>
        <p v-if="mode==='saved'">
          已保存应用 {{ status.account }}。无需再次填写 AppID 和 Secret。
        </p>
        <label v-else>AppID
          <input
            v-model="appId"
            autocomplete="off"
            spellcheck="false"
            maxlength="128"
            placeholder="请输入 AppID"
            :disabled="busy"
          >
        </label>
        <label v-if="mode==='application'">App Secret
          <input
            v-model="value"
            type="password"
            autocomplete="new-password"
            maxlength="512"
            placeholder="请输入 App Secret"
            :disabled="busy"
          >
        </label>
        <label class="confirm">
          <input
            v-model="confirmed"
            type="checkbox"
            :disabled="busy"
          >
          同意获取令牌，并在过期或鉴权被拒时按需重新获取
        </label>
      </template>
      <small>验证失败会保留现有配置。验证成功后仍需手动确认本次商品查询。</small>
      <div class="modes">
        <button
          v-if="saved&&mode!=='saved'"
          class="switch"
          :disabled="busy"
          @click="switchMode('saved')"
        >
          使用原绑定
        </button>
        <button
          v-if="mode!=='application'"
          class="switch"
          :disabled="busy"
          @click="switchMode('application')"
        >
          {{ saved?'更换应用凭据':'使用 AppID 和 Secret' }}
        </button>
        <button
          v-if="application"
          class="switch"
          :disabled="busy"
          @click="switchMode('token')"
        >
          仅使用已有令牌
        </button>
      </div>
      <div
        v-if="busy"
        role="status"
      >
        {{ application?'正在申请令牌并查询额度…':'正在验证已有令牌并查询额度…' }}
      </div>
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
        @click="emit('close')"
      >
        {{ expired?'稍后处理':'取消' }}
      </button>
      <button
        class="ui-button-primary"
        :disabled="disabled"
        @click="verify"
      >
        {{ busy?'正在验证…':application?'获取令牌并验证':'验证并保存' }}
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.oalur-login,.oalur-login label,.hold{display:grid;gap:8px;min-width:0}
.oalur-login{gap:12px;padding:10px 4px;font-size:13px;line-height:1.6;overflow-wrap:anywhere}
.oalur-login input:not([type=checkbox]){width:100%;min-width:0;border:1px solid #ccd6e5;padding:8px 12px;border-radius:5px;box-sizing:border-box;font:inherit}
.oalur-login .confirm{display:flex;align-items:center}
.modes{display:flex;flex-wrap:wrap;gap:14px}.switch{justify-self:start;color:#255fca;background:none;border:0;padding:0;cursor:pointer;font:inherit;min-height:28px}
.hold{background:#fff5e4;color:#905313;border-radius:6px;padding:10px}
.hold progress{width:100%;height:8px;accent-color:#b97309}
small{font-size:12px;color:#52657d}p{margin:0}[role=alert]{color:#b42c27}[role=status]{color:#255fca}
</style>
