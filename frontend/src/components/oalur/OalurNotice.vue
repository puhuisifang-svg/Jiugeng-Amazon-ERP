<script setup lang="ts">
import {onMounted,onBeforeUnmount,ref} from 'vue'
import {oalurApi,type OalurStatus} from '@/api/oalur'
import OalurAccount from './OalurAccount.vue'
const prompt=ref<OalurStatus>(),deferred=ref<OalurStatus>()
let dismissed='',timer:number|undefined,alive=true
async function refresh(){
 if(document.hidden||prompt.value||document.querySelector('dialog[open]'))return
 try{
  const status=await oalurApi.status()
  if(!alive||prompt.value||document.querySelector('dialog[open]'))return
  if(!status.installed||status.connection!=='EXPIRED'){deferred.value=undefined;dismissed='';return}
  if(dismissed!==String(status.settings.revision))prompt.value=status
  else deferred.value=status
 }catch{ /* A background check must never interrupt other ERP work. */ }
}
function close(){dismissed=String(prompt.value?.settings.revision);deferred.value=prompt.value;prompt.value=undefined}
function clear(){prompt.value=undefined;deferred.value=undefined;dismissed=''}
function verified(){clear();window.dispatchEvent(new Event('oalur:verified'))}
onMounted(()=>{window.addEventListener('oalur:verified',clear);void refresh();timer=window.setInterval(refresh,25000);document.addEventListener('visibilitychange',refresh)})
onBeforeUnmount(()=>{window.removeEventListener('oalur:verified',clear);alive=false;clearInterval(timer);document.removeEventListener('visibilitychange',refresh)})
</script>
<template>
  <OalurAccount
    v-if="prompt"
    :status="prompt"
    @close="close"
    @verified="verified"
  />
  <button
    v-else-if="deferred"
    class="oalur-warn"
    @click="prompt=deferred"
  >
    鸥鹭授权失效 · 重新验证
  </button>
</template>
<style scoped>
.oalur-warn{position:fixed;bottom:46px;right:16px;background:#fff4dc;color:#874901;border:1px solid #e9b463;border-radius:5px;padding:8px 12px;cursor:pointer;z-index:50}
</style>
