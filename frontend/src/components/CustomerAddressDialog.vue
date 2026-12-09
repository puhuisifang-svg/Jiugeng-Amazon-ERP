<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import AccessDialog from './AccessDialog.vue'
import AddressRecognition from './AddressRecognition.vue'
import { customersApi, customerAddresses, type Customer } from '@/api/customers'
import { vPhone } from '@/directives/phone'
const props = defineProps<{ customer: Customer }>()
const emit = defineEmits<{ close: []; saved: [customer: Customer, index: number] }>()
const dialog = ref<InstanceType<typeof AccessDialog>>(), busy = ref(false), error = ref('')
const form = reactive({ contactPerson: '', phone: '', address: '', defaultAddress: !customerAddresses(props.customer).length })
const initial = JSON.stringify(form), dirty = computed(() => JSON.stringify(form) !== initial)
async function save() {
  if (busy.value || !form.address.trim()) return
  busy.value = true; error.value = ''
  const input = { ...form, contactPerson: form.contactPerson.trim(), phone: form.phone.trim(), address: form.address.trim() }
  try {
    const customer = await customersApi.addAddress(props.customer.id, input)
    const index = customerAddresses(customer).findIndex(a => a.contactPerson === input.contactPerson && a.phone === input.phone && a.address === input.address)
    if (index < 0) throw new Error('地址已保存，但未能自动选用。请关闭后重新选择收货地址。')
    emit('saved', customer, index)
  } catch (e) { error.value = e instanceof Error ? e.message : '保存失败，填写内容已保留，请重试。' }
  finally { busy.value = false }
}
</script>
<template>
  <AccessDialog
    ref="dialog"
    title="新增收货地址"
    :busy="busy"
    :dirty="dirty"
    @close="emit('close')"
  >
    <p class="access-muted">
      {{ customer.name }} · 保存到客户地址簿并用于本单
    </p>
    <form
      id="order-customer-address"
      class="access-form"
      @submit.prevent="save"
    >
      <AddressRecognition
        :disabled="busy"
        @recognize="Object.assign(form, $event)"
      />
      <label>收货人<input
        v-model="form.contactPerson"
        maxlength="64"
        :disabled="busy"
      ></label>
      <label>联系电话<input
        v-model="form.phone"
        v-phone
        maxlength="32"
        :disabled="busy"
      ></label>
      <label>详细地址 *<textarea
        v-model="form.address"
        rows="3"
        maxlength="500"
        required
        :disabled="busy"
        placeholder="省市区、街道及门牌号"
      /></label>
      <label class="role-choice"><input
        v-model="form.defaultAddress"
        type="checkbox"
        :disabled="busy"
      >设为客户默认收货地址</label>
      <p
        v-if="error"
        role="alert"
        class="access-danger"
      >
        {{ error }}
      </p>
    </form>
    <template #footer>
      <button
        type="button"
        :disabled="busy"
        @click="dialog?.requestClose()"
      >
        取消
      </button>
      <button
        type="submit"
        form="order-customer-address"
        class="primary-button"
        :disabled="busy || !form.address.trim()"
      >
        {{ busy ? '保存中…' : '保存并选用' }}
      </button>
    </template>
  </AccessDialog>
</template>
