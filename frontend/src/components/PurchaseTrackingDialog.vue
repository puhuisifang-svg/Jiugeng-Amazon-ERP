<script setup lang="ts">
import {onMounted,onBeforeUnmount,ref} from 'vue'
import AccessDialog from './AccessDialog.vue'
import {purchaseManagementApi,type ShipmentSummary,type TrackingResult} from '@/api/purchaseManagement'
import {beijingDateTime} from '@/utils/dateTime'
const props=defineProps<{orderId:string;shipment:ShipmentSummary}>()
defineEmits<{close:[]}>()
const result=ref<TrackingResult>(),error=ref(''),busy=ref(false),phone=ref(''),carrierCode=ref(''),showOptions=ref(false)
const carriers=[['shunfeng','顺丰'],['zhongtong','中通'],['yuantong','圆通'],['shentong','申通'],['yunda','韵达'],['jtexpress','极兔'],['jd','京东'],['debangwuliu','德邦物流'],['debangkuaidi','德邦快递'],['youzhengguonei','邮政包裹'],['ems','EMS'],['huitongkuaidi','百世快递'],['baishiwuliu','百世快运'],['annengwuliu','安能物流'],['yimidida','壹米滴答'],['youshuwuliu','优速物流'],['zhongtongkuaiyun','中通快运'],['shunfengkuaiyun','顺丰快运'],['kuayue','跨越速运'],['ups','UPS'],['dhl','DHL'],['fedex','FedEx']]
let alive=true
async function load(){
  if(busy.value)return
  busy.value=true;error.value='';result.value=undefined
  try{const value=await purchaseManagementApi.tracking(props.orderId,props.shipment.id,carrierCode.value,phone.value);if(alive)result.value=value}
  catch(e){if(alive){error.value=e instanceof Error?e.message:'物流查询失败，请稍后重试';showOptions.value=true}}
  finally{if(alive)busy.value=false}
}
onMounted(load);onBeforeUnmount(()=>{alive=false;phone.value=''})
</script>
<template>
  <AccessDialog
    title="物流详情"
    dialog-class="purchase-tracking-dialog"
    @close="$emit('close')"
  >
    <div class="tracking-summary">
      <div><strong>{{ result?.carrier || shipment.carrier || '物流运单' }}</strong><p>{{ shipment.trackingNumber }}</p></div><span
        v-if="result"
        class="tracking-state"
      >{{ result.state }}</span>
    </div>
    <p
      v-if="busy"
      role="status"
      class="tracking-hint"
    >
      正在查询物流动态…
    </p>
    <p
      v-if="error"
      role="alert"
      class="tracking-error"
    >
      {{ error }}
    </p>
    <button
      v-if="!showOptions"
      type="button"
      class="button-secondary"
      @click="showOptions=true"
    >
      修改查询条件
    </button>
    <form
      v-if="showOptions"
      class="tracking-options"
      @submit.prevent="load"
    >
      <label>快递公司<select v-model="carrierCode"><option value="">按运单物流公司查询</option><option value="auto">仅按单号自动识别</option><option
        v-for="[code,name] in carriers"
        :key="code"
        :value="code"
      >{{ name }}</option></select></label>
      <label>手机号后4位<input
        v-model="phone"
        inputmode="numeric"
        maxlength="11"
        autocomplete="off"
        placeholder="顺丰、中通等按物流商要求填写"
      ></label>
      <button
        type="submit"
        class="button-secondary"
        :disabled="busy"
      >
        {{ busy?'查询中…':'查询物流' }}
      </button>
    </form>
    <template v-if="result">
      <p
        v-if="result.message"
        role="status"
        class="tracking-hint"
      >
        {{ result.message }}
      </p>
      <ol
        v-if="result.events.length"
        class="tracking-timeline"
      >
        <li
          v-for="(event,index) in result.events"
          :key="index"
        >
          <time>{{ event.time }}</time><p>{{ event.context }}</p>
        </li>
      </ol>
      <small class="tracking-hint">查询于 {{ beijingDateTime(result.queriedAt) }} · 快递100提供，轨迹缓存10分钟，暂无轨迹1分钟后可重查</small>
    </template>
    <template #footer>
      <button
        type="button"
        @click="$emit('close')"
      >
        关闭
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.tracking-summary{display:flex;align-items:center;justify-content:space-between;gap:16px;padding:16px;background:#f6f8fc;border:1px solid #e1e7f0;border-radius:10px;margin-bottom:16px}.tracking-summary strong{font-size:16px}.tracking-summary p{margin:6px 0 0;overflow-wrap:anywhere;color:#52637c}.tracking-state{background:#edf4ff;color:#246bd3;border-radius:6px;padding:6px 10px;white-space:nowrap;font-weight:600}.tracking-hint{color:#738198}.tracking-error{color:#b42318;background:#fff4f2;padding:12px;border-radius:8px}.tracking-options{display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-bottom:18px}.tracking-options label{display:grid;gap:6px;font-size:13px}.tracking-options input,.tracking-options select{width:100%;min-width:0;min-height:36px}.tracking-options button{justify-self:start}.tracking-timeline{list-style:none;margin:20px 0;padding:0 0 0 16px}.tracking-timeline li{position:relative;border-left:2px solid #e2e8f0;padding:0 0 22px 22px}.tracking-timeline li:before{content:'';position:absolute;left:-6px;top:4px;width:10px;height:10px;border-radius:50%;background:#b6c2d3}.tracking-timeline li:first-child:before{background:#2876df}.tracking-timeline li:first-child p{color:#2165c7;font-weight:600}.tracking-timeline time{font-size:12px;color:#738198}.tracking-timeline p{margin:6px 0 0;line-height:1.65;overflow-wrap:anywhere}.tracking-timeline li:last-child{border-color:transparent}@media(max-width:600px){.tracking-options{grid-template-columns:1fr}}
</style>
