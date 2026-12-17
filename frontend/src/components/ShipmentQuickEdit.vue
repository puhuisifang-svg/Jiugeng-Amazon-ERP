<script setup lang="ts">
import { shipmentAmountError, shipmentNumberInput } from '@/ui/shipmentAmounts'
import { computed, reactive, ref } from 'vue'
import { dashboardApi, type PendingShipment, type TodayShipment } from '@/api/dashboard'
import { ApiError } from '@/api/client'
import { shipmentUnit } from '@/ui/shipmentUnits'
import { beijingDate, beijingDateTimeInput } from '@/utils/dateTime'
import AccessDialog from './AccessDialog.vue'
import ShipmentRemarkEditor from './ShipmentRemarkEditor.vue'

const props = defineProps<{ item: PendingShipment | TodayShipment }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const dialog = ref<InstanceType<typeof AccessDialog>>()
const row = props.item
const date = 'shipDate' in row ? row.shipDate : row.plannedShipDate
const historical = 'shipDate' in row && date < beijingDate()
const initial = { quantity: row.quantity, boxCount: row.boxCount, remark: row.remark ?? '', format: row.remarkFormat ?? '', reason: '' }
const fields = reactive({ ...initial })
const dirty = computed(() => JSON.stringify(fields) !== JSON.stringify(initial))
const amountError = computed(() => {
  const issue = shipmentAmountError(fields.quantity, fields.boxCount, row.fba?.unitsPerBox)
  return issue.includes('每箱装量') ? issue + '请在完整编辑中更正。' : issue
})
const error = ref('')
const busy = ref(false)
defineExpose({ dirty, busy })

async function save() {
  if (busy.value || !dirty.value) return
  const { quantity, boxCount, remark, format, reason } = fields
  if (amountError.value) return
  if (historical && !reason.trim()) { error.value = '请填写往日发货更正原因。'; return }
  if (!row.variantId || !row.customerProduct) { error.value = '请先在完整编辑中补选客户商品。'; return }
  busy.value = true
  error.value = ''
  try {
    // Omitted FBA details are retained by the server, including any per-line override.
    await dashboardApi.updateShipment('shipDate' in row ? 'today-shipments' : 'pending-shipments', row.id, {
      productId: row.productId, customerProductId: row.customerProduct.id, variantId: row.variantId,
      shipmentType: row.shipmentType ?? 'DOMESTIC', imageId: row.imageId,
      date, latestShipTime: beijingDateTimeInput(row.latestShipAt), quantity, boxCount, remark, remarkFormat: format,
    }, row.version, reason.trim() || undefined)
    emit('saved')
  } catch (e) {
    error.value = e instanceof ApiError ? e.message : '未能确认保存结果，请刷新核对后再修改。'
  } finally { busy.value = false }
}
</script>

<template>
  <AccessDialog
    ref="dialog"
    title="快速编辑"
    :dirty="dirty"
    :busy="busy"
    dialog-class="shipment-quick-dialog"
    @close="emit('close')"
  >
    <form
      id="shipment-quick-form"
      class="access-form quick-form"
      @submit.prevent="save"
    >
      <div class="quick-identity">
        <strong>{{ row.productName }}</strong>
        <small>{{ row.productCode }} · {{ row.fba ? (row.fba.details ?? row.fba.batch.details).merchant || '国外发货' : row.customerProduct?.customerName }} · {{ date }}</small>
        <small v-if="row.fba">{{ row.fba.unitsPerBox == null ? '每箱装量未填' : '每箱 ' + row.fba.unitsPerBox + ' ' + shipmentUnit(row.quantityUnit) }}，可在完整编辑中修改</small>
      </div>
      <label>发货数量（{{ shipmentUnit(row.quantityUnit) }}）<input
        v-model.number="fields.quantity"
        aria-label="发货数量"
        type="number"
        v-bind="shipmentNumberInput('数量')"
        required
        autofocus
        :disabled="busy"
      ></label>
      <label>箱数<input
        v-model.number="fields.boxCount"
        aria-label="箱数"
        type="number"
        v-bind="shipmentNumberInput('箱数')"
        required
        :disabled="busy"
      ></label>
      <ShipmentRemarkEditor
        v-model="fields.remark"
        v-model:format="fields.format"
        :foreign="!!row.fba"
        :disabled="busy"
      />
      <label
        v-if="historical"
        class="quick-reason"
      >往日发货更正原因<input
        v-model="fields.reason"
        required
        maxlength="500"
        :disabled="busy"
      ></label>
      <div
        v-if="amountError || error"
        class="data-state data-state--error"
        role="alert"
      >
        {{ amountError || error }}
      </div>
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
        class="primary-button"
        type="submit"
        form="shipment-quick-form"
        :disabled="busy || !dirty || !!amountError"
      >
        {{ busy ? '保存中…' : '保存修改' }}
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.quick-form { grid-template-columns: repeat(2,minmax(0,1fr)); gap: 16px; }
.quick-form > :not(label), .quick-reason { grid-column: 1/-1; }
.quick-identity { display: grid; gap: 5px; padding: 12px; border-radius: 6px; background: #f3f7fd; overflow-wrap: anywhere; font-size: 14px; }
.quick-identity small { color: var(--muted); font-size: 12px; }
.quick-form input { min-width: 0; font-variant-numeric: tabular-nums; }
</style>
