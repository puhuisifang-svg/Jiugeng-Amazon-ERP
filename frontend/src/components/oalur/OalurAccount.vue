<script setup lang="ts">
import {computed,ref} from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import {oalurApi,runMessage,syncError,type OalurStatus} from '@/api/oalur'
const props=defineProps<{status:OalurStatus}>()
const emit=defineEmits<{close:[];verified:[];initialized:[state:OalurStatus]}>()
const secure=location.protocol==='https:'||['localhost','127.0.0.1','[::1]'].includes(location.hostname)
const setup=computed(()=>!props.status.installed)
const canInitialize=computed(()=>secure && setup.value && props.status.keyState==='NEW')
const generated=ref(false)
async function initialize(){
 if(!canInitialize.value||busy.value)return
 error.value='';busy.value=true
 try{
  const next=await oalurApi.initializeKey(props.status.settings.revision)
  if(!next.installed)throw new Error('密钥尚未就绪，请刷新后重试')
  generated.value=true
  emit('initialized',next)
 }catch(e){error.value=syncError(e)}
 finally{busy.value=false}
}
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
 if(!secure||setup.value||disabled.value)return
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
    :title="!secure?'请使用安全连接':setup?'鸥鹭 API · 密钥与账号':title"
    :busy="busy"
    dialog-class="oalur-account"
    @close="emit('close')"
  >
    <div
      v-if="!secure"
      class="oalur-login"
    >
      <p>当前页面使用 HTTP。请从 ERP 的 HTTPS 入口登录，再到「鸥鹭同步」配置密钥和绑定账号。</p>
    </div>
    <div
      v-else-if="setup"
      class="oalur-login"
    >
      <template v-if="canInitialize">
        <div class="key-step">
          <strong>1. 生成独立密钥</strong>
          <p>由当前 ERP 服务器生成并保管，用于加密鸥鹭凭据。无需手填，也不会显示密钥内容。</p>
        </div>
        <div class="key-step next">
          <strong>2. 绑定鸥鹭账号</strong>
          <p>准备 AppID 和 App Secret，或使用已有访问令牌。生成密钥不会调用鸥鹭或消耗查询额度。</p>
        </div>
        <small>本地与生产环境分别配置。初始化后请由运维单独备份密钥，迁移服务器时需要原密钥。</small>
      </template>
      <div
        v-else
        class="hold"
      >
        <strong>原密钥未就绪</strong>
        <p>为保护已有授权，已禁止重新生成。请运维恢复本环境的原始 32 字节密钥，检查文件仅所有者可读及服务器密钥配置，重启服务后再试。</p>
      </div>
      <p
        v-if="error"
        role="alert"
      >
        {{ error }}
      </p>
    </div>
    <div
      v-else
      class="oalur-login"
    >
      <div class="key-step">
        <strong>{{ generated?'1. 密钥已生成 · 2. 绑定鸥鹭账号':status.keyState==='MANAGED'?'独立密钥已保存在当前服务器':'服务器加密密钥已就绪' }}</strong>
        <p v-if="status.keyState==='MANAGED'">
          请由运维独立备份密钥。更换应用或令牌无需更换密钥。
        </p>
      </div>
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
        {{ !secure||setup&&!canInitialize?'关闭':expired?'稍后处理':'取消' }}
      </button>
      <button
        v-if="canInitialize"
        class="ui-button-primary"
        :disabled="busy"
        @click="initialize"
      >
        {{ busy?'正在生成…':'生成密钥并继续' }}
      </button>
      <button
        v-else-if="secure&&!setup"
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
.key-step{padding:12px 14px;border-radius:8px;background:#eef5ff;color:#214f90}
.key-step.next{background:#f5f7fa;color:#465872}
.key-step p{margin:4px 0 0;color:#485d76}
.oalur-login,.oalur-login label,.hold{display:grid;gap:8px;min-width:0}
.oalur-login{gap:12px;padding:10px 4px;font-size:13px;line-height:1.6;overflow-wrap:anywhere}
.oalur-login input:not([type=checkbox]){width:100%;min-width:0;border:1px solid #ccd6e5;padding:8px 12px;border-radius:5px;box-sizing:border-box;font:inherit}
.oalur-login .confirm{display:flex;align-items:center}
.modes{display:flex;flex-wrap:wrap;gap:14px}.switch{justify-self:start;color:#255fca;background:none;border:0;padding:0;cursor:pointer;font:inherit;min-height:28px}
.hold{background:#fff5e4;color:#905313;border-radius:6px;padding:10px}
.hold progress{width:100%;height:8px;accent-color:#b97309}
small{font-size:12px;color:#52657d}p{margin:0}[role=alert]{color:#b42c27}[role=status]{color:#255fca}
</style>
