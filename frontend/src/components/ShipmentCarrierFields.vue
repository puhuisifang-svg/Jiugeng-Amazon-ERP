<script setup lang="ts">
import {onBeforeUnmount,ref,watch} from 'vue'
import {purchaseManagementApi,type CarrierIdentification} from '@/api/purchaseManagement'
const props=defineProps<{orderId:string;carrier:string;trackingNumber:string;disabled?:boolean}>()
const emit=defineEmits<{'update:carrier':[value:string];'update:trackingNumber':[value:string]}>()
const busy=ref(false),message=ref(''),candidates=ref<CarrierIdentification['candidates']>([])
let sequence=0,alive=true,lastNumber='',autoCarrier=''
watch(()=>props.trackingNumber,()=>{sequence++;busy.value=false;message.value='';candidates.value=[]})
watch(()=>props.disabled,()=>{sequence++;busy.value=false})
onBeforeUnmount(()=>{alive=false;sequence++})
function manualCarrier(event:Event){autoCarrier='';emit('update:carrier',(event.target as HTMLInputElement).value)}
function choose(name:string){if(props.disabled)return;autoCarrier=name;emit('update:carrier',name);candidates.value=[]}
async function identify(force=false){
 const number=props.trackingNumber.trim()
 if(props.disabled||busy.value||!number||(!force&&number===lastNumber))return
 if(!/^[A-Za-z0-9-]{6,64}$/.test(number)){message.value='请核对运单号，物流公司也可手动填写';return}
 const token=++sequence,carrier=props.carrier
 busy.value=true;message.value='正在识别物流公司…';candidates.value=[]
 try{
  const result=await purchaseManagementApi.identifyCarrier(props.orderId,number)
  if(!alive||token!==sequence||props.disabled)return
  lastNumber=number;message.value=result.message;candidates.value=result.candidates
  if(result.autoFill&&result.candidates.length===1&&props.carrier===carrier&&(!carrier||carrier===autoCarrier))choose(result.candidates[0]!.name)
 }catch(e){if(alive&&token===sequence)message.value=(e instanceof Error?e.message:'识别失败')+'；可手动填写，不影响保存'}
 finally{if(alive&&token===sequence)busy.value=false}
}
</script>
<template>
  <label>运单号
    <input
      :value="trackingNumber"
      :disabled="disabled"
      maxlength="64"
      pattern="[A-Za-z0-9-]{1,64}"
      placeholder="输入单号后自动识别物流公司，也可上传运单图片"
      @input="emit('update:trackingNumber',($event.target as HTMLInputElement).value)"
      @blur="identify()"
    >
  </label>
  <label>物流公司
    <span class="carrier-input"><input
      :value="carrier"
      :disabled="disabled"
      maxlength="100"
      placeholder="自动识别，也可手动填写"
      @input="manualCarrier"
    ><button
      type="button"
      class="button-secondary"
      :disabled="disabled||busy||!trackingNumber.trim()"
      @click="identify(true)"
    >{{ busy?'识别中…':'识别' }}</button></span>
    <span
      v-if="message"
      class="carrier-hint"
      role="status"
    >{{ message }}</span>
    <span
      v-if="candidates.length"
      class="carrier-candidates"
    ><button
      v-for="candidate in candidates"
      :key="candidate.code"
      type="button"
      class="button-secondary"
      :disabled="disabled"
      @click="choose(candidate.name)"
    >使用{{ candidate.name }}</button></span>
  </label>
</template>
<style scoped>
.carrier-input{display:flex;gap:var(--ui-gap,8px);align-items:center;min-width:0}.carrier-input input{flex:1;min-width:0}.carrier-input button{background:white;color:#2864c5;border:1px solid #b9cff1;border-radius:4px;flex:none;white-space:nowrap;min-height:var(--ui-field-height,40px)}.carrier-hint{display:block;font-size:12px;color:#738198;font-weight:400;line-height:1.5}.carrier-candidates{display:flex;flex-wrap:wrap;gap:6px}.carrier-candidates button{font-size:12px;min-height:var(--ui-control-height,32px)}
</style>
