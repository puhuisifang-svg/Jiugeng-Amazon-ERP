<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { shipmentRejected } from '@/ui/shipmentRetry'
import { ApiError } from '@/api/client'
import { dashboardApi, type BatchDetails, type ShipmentInput } from '@/api/dashboard'
import { customersApi, type Customer, type CustomerProduct } from '@/api/customers'
import { beijingDate } from '@/utils/dateTime'
import { createRequestId } from '@/utils/requestId'
import { shipmentUnit } from '@/ui/shipmentUnits'
import ShipmentRemarkEditor from './ShipmentRemarkEditor.vue'
import AccessDialog from './AccessDialog.vue'
import CustomerSearchSelect from './CustomerSearchSelect.vue'
import CustomerOrderProductPicker from './CustomerOrderProductPicker.vue'
import CustomerProductImage from './CustomerProductImage.vue'
import DatePicker from './DatePicker.vue'

const props = defineProps<{ scope: 'today-shipments' | 'pending-shipments' }>()
const emit = defineEmits<{ close: []; saved: [] }>()
const dialog = ref<InstanceType<typeof AccessDialog>>()
const details = reactive<BatchDetails>({ name: '', customerId: '', merchant: '', market: '', warehouse: '', destination: '', transport: '', reference: '' })
const initial = ref(JSON.stringify(details))
const customer = ref<{ id: string; name: string }>()
const date = ref(beijingDate()), latest = ref(beijingDate()), choosing = ref(false), busy = ref(false), error = ref('')
const rows = ref<{ product: CustomerProduct; quantity: number; boxes: number; label: string; perBox: number | ''; remark: string; remarkFormat: string }[]>([])
const frozen = ref<{ details: BatchDetails; items: ShipmentInput[]; key: string }>()
const dirty = computed(() => JSON.stringify(details) !== initial.value || rows.value.length > 0 || date.value !== beijingDate() || latest.value !== beijingDate())
defineExpose({ dirty, busy })
const title = '新增国外发货'
function chooseCustomer(value: Customer) {
  if (details.customerId === value.id) return
  customer.value = value; details.customerId = value.id; rows.value = []
}
function add(products: CustomerProduct[]) {
  for (const product of products) if (!rows.value.some(row => row.product.id === product.id)) rows.value.push({ product, quantity: 1, boxes: 1, label: '', perBox: '', remark: '', remarkFormat: '' })
  choosing.value = false
}
async function save() {
  if (busy.value) return
  error.value = ''
  if (!frozen.value && (!rows.value.length || latest.value < date.value)) { error.value = !rows.value.length ? '请先添加备货商品。' : '最晚发货日期不能早于计划日期。'; return }
  busy.value = true
  try {
      frozen.value ??= {
        details: { ...details }, key: createRequestId(),
        items: rows.value.map(row => ({ shipmentType: 'FBA', customerProductId: row.product.id, productId: row.product.productId, variantId: row.product.variantId, date: date.value, latestShipTime: `${props.scope === 'today-shipments' ? date.value : latest.value}T23:59`, quantity: row.quantity, boxCount: row.boxes, remark: row.remark, remarkFormat: row.remarkFormat || undefined, fba: { batchId: '', labelCode: row.label.trim(), unitsPerBox: row.perBox === '' ? null : row.perBox } })),
      }
      await dashboardApi.createFbaBatch(frozen.value.details, props.scope, frozen.value.items, frozen.value.key)
    emit('saved')
  } catch (e) {
    const definite = shipmentRejected(e)
    if (definite) frozen.value = undefined
    error.value = definite && e instanceof ApiError ? e.message : '保存结果暂未确认，请重试确认本次保存。'
  } finally { busy.value = false }
}
onMounted(async () => {
  try { const value = await customersApi.defaultCustomer(); if (value?.status === 'ACTIVE' && !customer.value) { customer.value = value; details.customerId = value.id; initial.value = JSON.stringify({ ...JSON.parse(initial.value), customerId: value.id }) } }
  catch { error.value = '默认备货主体加载失败，请手动选择。' }
})
</script>

<template>
  <AccessDialog
    ref="dialog"
    :title="title"
    :busy="busy"
    :dirty="dirty || !!frozen"
    wide
    dialog-class="fba-batch-editor"
    @close="emit('close')"
  >
    <form
      id="fba-batch-form"
      class="fba-batch-form"
      @submit.prevent="save"
    >
      <fieldset :disabled="busy || !!frozen">
        <div class="fba-header-fields">
          <label>备货主体 <em>*</em><CustomerSearchSelect
            :selected="customer"
            label="备货主体"
            :disabled="busy || !!frozen"
            @select="chooseCustomer"
          /><small>选择自营主体及其已关联的商品</small></label>
          <label>店铺<input
            v-model="details.merchant"
            maxlength="128"
            placeholder="选填"
          ></label>
          <label>目的仓<input
            v-model="details.warehouse"
            maxlength="128"
            placeholder="选填，如 FBA 仓库代码"
          ></label>
          <label>运输方式<input
            v-model="details.transport"
            maxlength="64"
            placeholder="选填，如海运 / 空运"
          ></label>
          <label>货件 / 参考编号<input
            v-model="details.reference"
            maxlength="200"
            placeholder="选填"
          ></label>
          <label>收货地址 / 货代<input
            v-model="details.destination"
            maxlength="500"
            placeholder="选填"
          ></label>
        </div>
        <div class="fba-products-section">
          <div class="fba-dates">
            <label>计划发货日期<DatePicker
              v-model="date"
              type="date"
              required
              :disabled="scope === 'today-shipments' || busy || !!frozen"
            /></label>
            <label v-if="scope === 'pending-shipments'">最晚发货日期<DatePicker
              v-model="latest"
              type="date"
              required
              :min="date"
              :disabled="busy || !!frozen"
            /></label>
          </div>
          <div class="fba-items-heading">
            <strong>备货商品 · {{ rows.length }} 项</strong><button
              type="button"
              class="secondary-button"
              :disabled="!details.customerId || busy || !!frozen"
              @click="choosing = true"
            >
              添加商品
            </button>
          </div>
          <p
            v-if="!rows.length"
            class="fba-no-items"
          >
            选择商品，分别填写数量、箱数和标签编码。
          </p>
          <article
            v-for="(row,index) in rows"
            :key="row.product.id"
            class="fba-item-editor"
          >
            <header>
              <CustomerProductImage
                :product-id="row.product.productId"
                :variant-id="row.product.variantId"
                :alt="row.product.productName"
              /><div><strong>{{ row.product.productName }}</strong><small>SKU：{{ row.product.skuCode }}</small></div><button
                type="button"
                class="danger-button"
                :aria-label="`移除 ${row.product.productName}`"
                @click="rows.splice(index,1)"
              >
                移除
              </button>
            </header>
            <div class="fba-line-fields">
              <label>数量（{{ shipmentUnit(row.product.priceUnit) }}）<input
                v-model.number="row.quantity"
                type="number"
                min="0.001"
                step="0.001"
                required
              ></label>
              <label>箱数<input
                v-model.number="row.boxes"
                type="number"
                min="1"
                step="1"
                required
              ></label>
              <label>每箱装量<input
                v-model.number="row.perBox"
                type="number"
                min="0.001"
                step="0.001"
                placeholder="选填"
              ></label>
              <label>标签编码<input
                v-model="row.label"
                maxlength="128"
                placeholder="如 FNSKU，选填"
              ></label>
            </div>
            <ShipmentRemarkEditor
              v-model="row.remark"
              v-model:format="row.remarkFormat"
              label="包装 / 发货备注"
              :disabled="busy || !!frozen"
            />
          </article>
        </div>
      </fieldset>
      <p
        v-if="frozen && !busy"
        class="fba-save-note"
      >
        本次保存结果待确认，已保留原内容。重试不会重复创建商品。
      </p>
      <p
        v-if="error"
        role="alert"
        class="data-state--error"
      >
        {{ error }}
      </p>
    </form>
    <template #footer>
      <button
        type="button"
        class="secondary-button"
        :disabled="busy"
        @click="dialog?.requestClose()"
      >
        取消
      </button><button
        form="fba-batch-form"
        type="submit"
        :disabled="busy || !details.customerId"
      >
        {{ busy ? '保存中…' : frozen ? '重试确认保存' : '保存' }}
      </button>
    </template>
    <Teleport to="body">
      <CustomerOrderProductPicker
        v-if="choosing"
        :customer-id="details.customerId"
        :existing="rows.map(row=>row.product.id)"
        @close="choosing=false"
        @confirm="add"
      />
    </Teleport>
  </AccessDialog>
</template>

<style scoped>
.fba-batch-form fieldset{border:0;padding:0;margin:0;min-width:0}.fba-header-fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px}.fba-batch-form label{display:flex;flex-wrap:wrap;align-content:start;gap:5px;font-size:13px;color:var(--muted)}.fba-batch-form label>input,.fba-batch-form label>div{width:100%;min-width:0;box-sizing:border-box}.fba-batch-form em{color:#c24141;font-style:normal}.fba-batch-form input{height:40px;min-height:40px;padding:7px 10px;font-size:13px;border:1px solid var(--line);border-radius:var(--ui-field-radius,4px);background:#fff;color:var(--ink)}.fba-batch-form input:focus-visible{outline:2px solid #c8d8f1;outline-offset:1px;border-color:#7198d2}.fba-batch-form button{min-height:32px;border-radius:4px;padding:5px 10px;font-size:13px}.fba-items-heading .secondary-button{border:1px solid #c8d8f1;background:#eff6ff;color:#2864c5}.fba-item-editor .danger-button{border:1px solid #efc4c4;background:#fff!important;color:#b42318}.fba-batch-form :deep(.customer-combobox){width:100%}.fba-batch-form :deep(.customer-combobox input){height:40px;min-height:40px;width:100%;box-sizing:border-box;padding:7px 32px 7px 10px;font-size:13px;border:1px solid var(--line);border-radius:4px;background:#fff;color:var(--ink)}.fba-batch-form small{font-size:12px;color:var(--muted)}.fba-dates{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;padding-top:14px;margin-top:14px;border-top:1px solid var(--line)}.fba-items-heading{display:flex;align-items:center;justify-content:space-between;margin:18px 0 10px;font-size:14px}.fba-no-items{padding:24px 12px;text-align:center;background:#f8fafc;border:1px dashed var(--line);font-size:13px;color:var(--muted)}.fba-item-editor{padding:12px;border:1px solid var(--line);border-radius:6px;margin-bottom:10px;background:#fbfcfe}.fba-item-editor header{display:flex;align-items:center;gap:10px;margin-bottom:12px}.fba-item-editor header>div{flex:1;min-width:0}.fba-item-editor strong{font-size:13px;overflow-wrap:anywhere}.fba-item-editor small{display:block;margin-top:4px}.fba-line-fields{display:grid;grid-template-columns:repeat(4,minmax(0,1fr));gap:10px;margin-bottom:10px}.fba-save-note{font-size:13px;color:#9a5b0b}@media(max-width:600px){.fba-line-fields{grid-template-columns:repeat(2,minmax(0,1fr))}}
</style>
