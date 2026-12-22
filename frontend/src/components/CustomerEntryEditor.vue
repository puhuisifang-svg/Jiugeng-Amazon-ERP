<script setup lang="ts">
import {computed,ref} from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import AddressRecognition from '@/components/AddressRecognition.vue'
import {vPhone} from '@/directives/phone'
import {validChinaPhone,PHONE_MESSAGE} from '@/utils/chinaPhone'
import type {InvoiceTitle,CustomerAddress} from '@/api/customers'
import '@/styles/businessWorkbench.css'

const props=defineProps<{kind:'invoice'|'address';value:InvoiceTitle|CustomerAddress;isNew:boolean;busy?:boolean}>()
const emit=defineEmits<{apply:[InvoiceTitle|CustomerAddress];close:[]}>()
const modal=ref<InstanceType<typeof AccessDialog>>()
const invoice=ref<InvoiceTitle>({invoiceTitle:'',taxNumber:'',registeredAddress:'',registeredPhone:'',bankName:'',bankAccount:'',...(props.kind==='invoice'?props.value as InvoiceTitle:{})})
const address=ref<CustomerAddress>({contactPerson:'',phone:'',address:'',defaultAddress:false,...(props.kind==='address'?props.value as CustomerAddress:{})})
const fields=[['invoiceTitle','开票抬头',200],['taxNumber','纳税人识别号',64],['registeredPhone','注册电话',32],['registeredAddress','注册地址',500],['bankName','开户银行',200],['bankAccount','银行账号',64]] as const
const snapshot=()=>JSON.stringify(props.kind==='invoice'?invoice.value:address.value)
const initiallyDefault=props.kind==='address'&&(props.value as CustomerAddress).defaultAddress
const initial=snapshot(),dirty=computed(()=>initial!==snapshot()),error=ref('')
const title=computed(()=>`${props.isNew?'添加':'编辑'}${props.kind==='invoice'?'发票抬头':'收货地址'}`)
function apply(){
  if(props.busy)return
  if(props.kind==='invoice'){
    if(!invoice.value.invoiceTitle.trim()){error.value='请填写开票抬头';return}
    if(!validChinaPhone(invoice.value.registeredPhone)){error.value=PHONE_MESSAGE;return}
    emit('apply',{...invoice.value})
  }else{
    if(!address.value.address.trim()){error.value='请填写详细地址';return}
    if(!validChinaPhone(address.value.phone)){error.value=PHONE_MESSAGE;return}
    emit('apply',{...address.value})
  }
}
function requestClose(){modal.value?.requestClose()}
defineExpose({requestClose})
</script>
<template>
  <AccessDialog
    ref="modal"
    :title="title"
    :dirty="dirty"
    :busy="busy"
    dialog-class="business-dialog customer-entry-dialog"
    @close="emit('close')"
  >
    <form
      id="customer-entry-form"
      class="customer-entry-form"
      @submit.prevent="apply"
    >
      <p class="customer-entry-hint">
        确认后更新表单，随客户信息一起保存。
      </p>
      <p
        v-if="error"
        class="data-state--error customer-entry-wide"
        role="alert"
      >
        {{ error }}
      </p>
      <template v-if="kind==='invoice'">
        <label
          v-for="[key,label,max] in fields"
          :key="key"
          :class="{'customer-entry-wide':['invoiceTitle','registeredAddress'].includes(key)}"
        >{{ label }}{{ key==='invoiceTitle'?' *':'' }}<input
          v-model="invoice[key]"
          v-phone="key==='registeredPhone'?'contact':false"
          :placeholder="key==='invoiceTitle'?'请输入发票上的完整抬头':undefined"
          :maxlength="max"
          :required="key==='invoiceTitle'"
          :disabled="busy"
        ></label>
      </template>
      <template v-else>
        <AddressRecognition
          class="customer-entry-wide"
          :disabled="busy"
          @recognize="Object.assign(address,$event)"
        />
        <label>联系人<input
          v-model="address.contactPerson"
          maxlength="64"
          :disabled="busy"
        ></label>
        <label>联系电话<input
          v-model="address.phone"
          v-phone
          type="tel"
          maxlength="32"
          :disabled="busy"
        ></label>
        <label class="customer-entry-wide">详细地址 *<textarea
          v-model="address.address"
          rows="3"
          required
          maxlength="500"
          :disabled="busy"
        /></label>
        <label class="customer-entry-wide customer-entry-default"><input
          v-model="address.defaultAddress"
          type="checkbox"
          :disabled="busy||initiallyDefault"
        >设为默认收货地址</label>
        <small
          v-if="initiallyDefault"
          class="customer-entry-wide customer-entry-hint"
        >需要更换时，请将其他收货地址设为默认。</small>
      </template>
    </form>
    <template #footer>
      <button
        type="button"
        :disabled="busy"
        @click="requestClose"
      >
        取消
      </button><button
        type="submit"
        class="ui-button-primary"
        form="customer-entry-form"
        :disabled="busy||(!isNew&&!dirty)"
      >
        确认
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.customer-entry-form{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:14px;min-width:0}
.customer-entry-wide,.customer-entry-hint{grid-column:1/-1}
.customer-entry-hint{color:var(--muted);font-size:12px;line-height:1.6;margin:0}
.customer-entry-form>label{display:grid;gap:6px;min-width:0;font-size:13px;line-height:20px;font-weight:400}
.customer-entry-form input:not([type=checkbox]),.customer-entry-form textarea{width:100%;min-width:0;box-sizing:border-box;border:1px solid var(--line);border-radius:4px;padding:8px 10px;font:inherit;color:var(--ink);background:#fff}
.customer-entry-form :deep(.address-recognition textarea){min-height:64px;border:1px solid var(--line);border-radius:4px;padding:8px 10px;background:#fff;color:var(--ink);font:inherit;line-height:1.6}
.customer-entry-form input:not([type=checkbox]){height:40px;min-height:40px}.customer-entry-form textarea{resize:vertical;line-height:1.6}
.customer-entry-form>label.customer-entry-default{display:flex;align-items:center;gap:8px}.customer-entry-default input{width:16px;height:16px;min-height:0;margin:0}
.customer-entry-form .customer-entry-default{min-height:26px;cursor:pointer}
.customer-entry-default+small{margin-top:-10px}
.customer-entry-default input{accent-color:#2864c5}
.customer-entry-form :deep(.address-recognition label){font-size:13px}
.customer-entry-form :deep(.address-recognition button){background:#fff;border:1px solid #c9daf5;color:#2864c5;font-size:13px}
@media(max-width:520px){.customer-entry-form{grid-template-columns:minmax(0,1fr)}}
</style>
