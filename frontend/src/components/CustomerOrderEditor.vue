<script setup lang="ts">
import CustomerAddressDialog from './CustomerAddressDialog.vue'
import { session } from '@/state/session'
import { vPhone } from '@/directives/phone'
import { beijingDate } from '@/utils/dateTime'

import CustomerProductImage from './CustomerProductImage.vue'
import { vSingleSelect } from '@/directives/singleSelect'
import CustomerOrderProductPicker from './CustomerOrderProductPicker.vue'
import DatePicker from '@/components/DatePicker.vue'
import { computed, onMounted, onBeforeUnmount, reactive, ref, watch } from 'vue'
import UnsavedChangesDialog from './UnsavedChangesDialog.vue'
import { onBeforeRouteLeave } from 'vue-router'
import { customersApi, customerAddresses, type Customer, type CustomerProduct } from '@/api/customers'
import type { CustomerOrder, OrderInput } from '@/api/orders'
import { invoiceAmounts } from '@/ui/invoiceAmounts'
const props = defineProps<{ initial?: CustomerOrder | undefined; seed?: { customerId: string; products: CustomerProduct[] } | undefined; busy: boolean; error: string }>()
const emit = defineEmits<{ save: [input: OrderInput]; close: [] }>()
const modal=ref<HTMLDialogElement>();let returnFocus:HTMLElement|null=null
onBeforeUnmount(()=>{modal.value?.close();returnFocus?.focus()})
// Keep decimal text while typing (including the trailing dot); normalize only on blur/save.
function unitPriceText(value: string | number): string | null {
  const text = String(value).trim()
  if (!/^(?:\d{1,8}(?:\.\d{0,2})?|\.\d{1,2})$/.test(text)) return null
  const [whole = '0', fraction = ''] = text.split('.')
  return `${(whole || '0').replace(/^0+(?=\d)/, '')}.${fraction.padEnd(2, '0')}`
}
function formatUnitPrice(line: OrderInput['lines'][number]) {
  const formatted = unitPriceText(line.netUnitPrice)
  if (formatted !== null) line.netUnitPrice = formatted
}
function storedUnitPrice(value: string | number): string | number {
  // Database decimals may include padding (12.500000). Do not round meaningful historical digits.
  return unitPriceText(String(value).replace(/(\.\d*?)0+$/, '$1')) ?? value
}
function unchangedHistoricalPrice(line: OrderInput['lines'][number]) {
  return props.initial?.lines.some(original => original.id === line.id && String(original.details.netUnitPrice) === String(line.netUnitPrice)) ?? false
}
const today = beijingDate()
const form = reactive<OrderInput>(props.initial ? { ...JSON.parse(JSON.stringify(props.initial.details)), lines: props.initial.lines.map(l => ({ ...l.details, id: l.id })), version: props.initial.version } : { customerId: '', source: 'OFFLINE', externalNumber: '', contractNumber: '', orderDate: today, deliveryDate: today, invoiceRequired: false, invoiceTitle: '', taxNumber: '', recipient: '', phone: '', address: '', remark: '', lines: [] })
form.lines.forEach(line => { line.netUnitPrice = storedUnitPrice(line.netUnitPrice) })
const initialSnapshot = ref(JSON.stringify(form)), discard = ref(false), localError = ref(''), selecting = ref(false)
const customers = ref<Customer[]>([]), chosen = ref<Customer>(), pickerOpen=ref(false)
const productReferences = ref<Record<string, { customerProductCode: string; skuCode: string; productId: string; variantId: string }>>(Object.fromEntries((props.initial?.lines ?? []).map(l => [l.details.customerProductId, { customerProductCode: l.product?.customerProductCode ?? '', skuCode: l.skuCode ?? '', productId:l.product?.productId??'', variantId:l.product?.variantId??'' }])))
const addressIndex = ref(''), addressOpen = ref(false)
function addressSaved(customer: Customer, index: number) {
  chosen.value = customer
  customers.value = customers.value.map(c => c.id === customer.id ? customer : c)
  addressIndex.value = String(index); chooseAddress(); addressOpen.value = false
}
const addresses = computed(() => customerAddresses(chosen.value))
function chooseAddress() {
  if(addressIndex.value==='') return
  const address=addresses.value[Number(addressIndex.value)]
  if(address) {form.recipient=address.contactPerson;form.phone=address.phone;form.address=address.address}
}
const titleIndex = ref('')
const orderReference=computed({get:()=>form.externalNumber||form.contractNumber||'',set:(value:string)=>{form.externalNumber=value;form.contractNumber=''}})
const titles = computed(() => chosen.value?.invoiceTitles ?? [])
async function searchCustomers() {
  selecting.value = true
  try {const all:Customer[]=[];let page=0;while(true){const result=await customersApi.list({status:'ACTIVE',size:100,page});all.push(...result.items);if(all.length>=result.totalCount||!result.items.length)break;page++}customers.value=all}
  catch (e) { localError.value = String(e) } finally { selecting.value = false }
}
async function changeCustomer() {
  chosen.value = customers.value.find(c => c.id === form.customerId)
  form.lines = []; productReferences.value = {}; pickerOpen.value=false; titleIndex.value = ''; form.invoiceTitle = ''; form.taxNumber = ''
  form.recipient = chosen.value?.contactPerson ?? ''; form.phone = chosen.value?.phone ?? ''; form.address = ''
  const index=addresses.value.findIndex(a=>a.defaultAddress);addressIndex.value=addresses.value.length?String(index<0?0:index):'';chooseAddress()
  if (titles.value.length === 1) { titleIndex.value = '0'; chooseTitle() }
}
function chooseTitle() { const t = titleIndex.value === 'snapshot' ? props.initial?.invoiceTitle : titleIndex.value === '' ? undefined : titles.value[Number(titleIndex.value)]; form.invoiceTitle = t?.invoiceTitle ?? ''; form.taxNumber = t?.taxNumber ?? '' }
function addProducts(products:CustomerProduct[]) {
 for(const p of products){if(form.lines.some(line=>line.customerProductId===p.id))continue
  productReferences.value[p.id] = { customerProductCode: p.customerProductCode ?? '', skuCode: p.skuCode ?? '', productId:p.productId??'', variantId:p.variantId??'' }
  form.lines.push({ customerProductId: p.id, name: p.productName, specification: p.specification ?? '', unit: p.priceUnit || '套', quantity: 1, netUnitPrice: p.supplyPrice == null ? '' : storedUnitPrice(p.supplyPrice), taxRate: 1, deliveryDate: form.deliveryDate, remark: p.requirements || '' })
 }
 pickerOpen.value=false
}
watch(() => form.deliveryDate, date => { form.lines.forEach(line => { line.deliveryDate = date }) })
function close() { if (props.busy || addressOpen.value) return; if (initialSnapshot.value !== JSON.stringify(form)) discard.value = true; else emit('close') }
function submit() {
  if (props.busy || selecting.value || addressOpen.value) return
  if (form.lines.some(l => !unchangedHistoricalPrice(l) && unitPriceText(l.netUnitPrice) === null)) { localError.value = '不含税单价请填写非负金额，最多8位整数、2位小数。'; return }
  form.lines.forEach(formatUnitPrice)
  if (!form.lines.length || form.lines.some(l => !invoiceAmounts(l.quantity, l.netUnitPrice, l.taxRate))) { localError.value = '请添加商品并检查数量、单价和税率。'; return }
  if (form.invoiceRequired && !form.invoiceTitle?.trim()) { localError.value = '请选择发票抬头；无需开票可将“是否需要开票”改为“否”。'; return }
  localError.value = ''
  emit('save', structuredClone({ ...form, lines: form.lines.map(l => ({ ...l })) }))
}
onBeforeRouteLeave(() => { if (props.busy || addressOpen.value) return false; if (initialSnapshot.value !== JSON.stringify(form)) { discard.value = true; return false } return true })
onMounted(async () => {
  returnFocus=document.activeElement as HTMLElement;modal.value?.showModal()
  await searchCustomers()
  if (!props.initial && props.seed) {
    const seed=props.seed
    if (!customers.value.some(c=>c.id===seed.customerId) || seed.products.some(p=>p.customerId!==seed.customerId || p.status!=='ACTIVE' || p.customerStatus!=='ACTIVE')) {
      localError.value='所选客户或商品已不可用，请关闭后重新勾选。'; return
    }
    form.customerId=seed.customerId;await changeCustomer()
    initialSnapshot.value=JSON.stringify(form)
    addProducts(seed.products)
  } else if (!props.initial) {
    try { const customer = await customersApi.defaultCustomer(); if (customer?.status === 'ACTIVE') { if (!customers.value.some(c => c.id === customer.id)) customers.value.push(customer); form.customerId = customer.id; await changeCustomer(); initialSnapshot.value = JSON.stringify(form) } } catch (e) { localError.value = String(e) }
  } else {
    chosen.value = customers.value.find(c => c.id === form.customerId)
    if (!chosen.value) { const matches = await customersApi.list({ q: props.initial.customerName, size: 100 }); chosen.value = matches.items.find(c => c.id === form.customerId); if (chosen.value) customers.value.push(chosen.value) }
    const index = titles.value.findIndex(t => t.invoiceTitle === form.invoiceTitle && t.taxNumber === form.taxNumber)
    titleIndex.value = index < 0 && form.invoiceTitle ? 'snapshot' : index < 0 ? '' : String(index)
  }
})
</script>
<template>
  <dialog
    ref="modal"
    class="business-dialog business-order-shell"
    aria-label="客户订单表单"
    @cancel.prevent.stop="close"
  >
    <form
      class="panel operation-dialog__card order-editor"
      @submit.prevent="submit"
    >
      <header class="order-editor-heading">
        <div><h2>{{ props.initial ? '编辑客户订单' : '新增客户订单' }}</h2><p>订单信息、收货信息与商品明细集中维护</p></div>
        <button
          type="button"
          class="order-editor-close"
          aria-label="关闭订单编辑"
          :disabled="props.busy"
          @click="close"
        >
          ×
        </button>
      </header>
      <UnsavedChangesDialog
        v-if="discard"
        @keep="discard = false"
        @discard="emit('close')"
      />
      <div class="order-editor-body">
        <fieldset
          class="operation-form"
          :disabled="selecting || props.busy"
        >
          <h3 class="order-section-title">
            订单信息
          </h3>
          <label>客户 *<select
            v-model="form.customerId"
            v-single-select
            :disabled="!!props.seed"
            required
            @change="changeCustomer"
          ><option value="">请选择客户</option><option
            v-for="c in customers"
            :key="c.id"
            :value="c.id"
          >{{ c.name }}</option></select></label>
          <label>来源<select
            v-model="form.source"
            v-single-select
          ><option value="OFFLINE">线下</option><option value="1688">1688</option></select></label>
          <label>客户订单号 / 合同号<input
            v-model="orderReference"
            maxlength="100"
            :required="form.source === '1688'"
          ></label>
          <label>下单日期<DatePicker
            v-model="form.orderDate"
            type="date"
            required
          /></label><label>交期<DatePicker
            v-model="form.deliveryDate"
            type="date"
            required
          /></label>
          <label>是否需要开票<select
            v-model="form.invoiceRequired"
            v-single-select
          ><option :value="false">否</option><option :value="true">是</option></select></label>
          <label v-if="form.invoiceRequired">发票抬头<select
            v-model="titleIndex"
            v-single-select
            required
            @change="chooseTitle"
          ><option value="">请选择发票抬头</option><option
            v-if="props.initial?.invoiceTitle.invoiceTitle"
            value="snapshot"
          >原订单抬头：{{ props.initial.invoiceTitle.invoiceTitle }}</option><option
            v-for="(t,i) in titles"
            :key="i"
            :value="String(i)"
          >{{ t.invoiceTitle }} · {{ t.taxNumber }}</option></select></label>
          <h3 class="order-section-title">
            收货信息（选填）
            <button
              v-if="session.canAccess(['customers.write'])"
              type="button"
              class="order-add-address"
              :disabled="!chosen || chosen.status !== 'ACTIVE'"
              @click="addressOpen=true"
            >
              ＋ 新增收货地址
            </button>
          </h3>
          <label class="form-wide">选择收货地址<select
            v-model="addressIndex"
            v-single-select
            :disabled="!form.customerId"
            @change="chooseAddress"
          >
            <option value="">{{ props.initial ? '保留本单收货信息 / 手动填写' : '手动填写收货信息' }}</option>
            <option
              v-for="(a,i) in addresses"
              :key="i"
              :value="String(i)"
            >{{ a.defaultAddress ? '默认 · ' : '' }}{{ a.contactPerson || '未填联系人' }} · {{ a.phone || '未填电话' }} · {{ a.address }}</option>
          </select></label>
          <label>收货人<input
            v-model="form.recipient"
            maxlength="100"
          ></label><label>联系电话<input
            v-model="form.phone"
            v-phone
            maxlength="32"
          ></label><label class="shipping-address">收货地址<input
            v-model="form.address"
            maxlength="500"
            placeholder="选填，可在安排发货时补充"
          ></label>
          <div class="order-line-toolbar">
            <h3>订单商品 <small>共 {{ form.lines.length }} 项</small></h3><button
              type="button"
              :disabled="!form.customerId"
              @click="pickerOpen=true"
            >
              选择客户商品
            </button>
          </div>
          <p class="order-line-hint">
            不含税单价保留2位小数；宽表可左右滚动查看全部字段。
          </p>
          <div
            class="form-wide order-lines-scroll"
            tabindex="0"
            aria-label="订单商品明细，可左右滚动"
          >
            <table class="data-table">
              <colgroup><col style="width:300px"><col style="width:160px"><col style="width:160px"><col style="width:80px"><col style="width:110px"><col style="width:130px"><col style="width:90px"><col style="width:120px"><col style="width:220px"><col style="width:76px"></colgroup>
              <thead><tr><th>品名 / SKU</th><th>客户编码</th><th>规格型号</th><th>单位</th><th>数量</th><th>不含税单价</th><th>税率%</th><th>含税金额</th><th>特殊需求/备注</th><th>操作</th></tr></thead><tbody>
                <tr
                  v-for="(l,i) in form.lines"
                  :key="i"
                >
                  <td>
                    <div class="order-line-product">
                      <CustomerProductImage
                        v-if="productReferences[l.customerProductId]?.productId && productReferences[l.customerProductId]?.variantId"
                        :product-id="productReferences[l.customerProductId]!.productId"
                        :variant-id="productReferences[l.customerProductId]!.variantId"
                        :alt="l.name"
                      />
                      <span
                        v-else
                        class="order-image-empty"
                      >暂无图片</span>
                      <div><span class="order-line-name">{{ l.name }}</span><small class="order-line-sku">SKU：{{ productReferences[l.customerProductId]?.skuCode || '—' }}</small></div>
                    </div>
                  </td><td class="order-customer-code">
                    {{ productReferences[l.customerProductId]?.customerProductCode || '未填写' }}
                  </td><td>
                    <input
                      v-model="l.specification"
                      aria-label="规格型号"
                      maxlength="200"
                    >
                  </td><td>
                    <input
                      v-model="l.unit"
                      aria-label="单位"
                      required
                      maxlength="16"
                    >
                  </td><td>
                    <input
                      v-model="l.quantity"
                      aria-label="数量"
                      required
                      type="number"
                      min="0.001"
                      max="999999999.999"
                      step="0.001"
                    >
                  </td><td>
                    <input
                      v-model="l.netUnitPrice"
                      aria-label="不含税单价"
                      required
                      type="text"
                      inputmode="decimal"
                      :pattern="unchangedHistoricalPrice(l) ? undefined : '(?:[0-9]{1,8}(?:\\.[0-9]{0,2})?|\\.[0-9]{1,2})'"
                      maxlength="15"
                      placeholder="0.00"
                      title="非负金额，最多8位整数、2位小数"
                      @blur="formatUnitPrice(l)"
                    >
                  </td><td>
                    <input
                      v-model="l.taxRate"
                      aria-label="税率"
                      required
                      type="number"
                      min="0"
                      max="100"
                      step="0.01"
                    >
                  </td><td>{{ invoiceAmounts(l.quantity,l.netUnitPrice,l.taxRate)?.total ?? '—' }}</td><td>
                    <input
                      v-model="l.remark"
                      aria-label="明细备注"
                      maxlength="500"
                    >
                  </td><td>
                    <button
                      type="button"
                      class="order-line-remove"
                      @click="form.lines.splice(i,1)"
                    >
                      移除
                    </button>
                  </td>
                </tr>
                <tr v-if="!form.lines.length">
                  <td
                    colspan="10"
                    class="order-lines-empty"
                  >
                    请点击“选择客户商品”添加订单明细
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <label class="form-wide">订单备注<textarea
            v-model="form.remark"
            maxlength="1000"
            rows="2"
          /></label>
        </fieldset>
      </div>
      <p
        v-if="localError || props.error"
        role="alert"
        class="data-state data-state--error"
      >
        {{ props.error || localError }}
      </p>
      <footer class="ui-dialog-actions form-footer">
        <span class="order-footer-note">已添加 {{ form.lines.length }} 项商品</span>
        <button
          type="button"
          class="secondary-action"
          :disabled="props.busy"
          @click="close"
        >
          取消
        </button><button
          type="submit"
          class="ui-button-primary"
          :disabled="props.busy || selecting"
        >
          {{ props.busy ? '保存中…' : props.initial ? '保存修改' : '创建并确认订单' }}
        </button>
      </footer>
    </form>
    <CustomerAddressDialog
      v-if="addressOpen && chosen"
      :customer="chosen"
      @close="addressOpen=false"
      @saved="addressSaved"
    />
    <CustomerOrderProductPicker
      v-if="pickerOpen"
      :customer-id="form.customerId"
      :existing="form.lines.map(line=>line.customerProductId)"
      @close="pickerOpen=false"
      @confirm="addProducts"
    />
  </dialog>
</template>
<style scoped>
.order-line-product{display:flex;align-items:center;gap:10px;min-width:250px;white-space:normal}.order-line-product>div{min-width:0}.order-line-name{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.5}.order-image-empty{flex:none;width:64px;text-align:center;color:var(--muted);font-size:12px}
.order-editor{box-sizing:border-box;width:min(1400px,100%);max-width:100%;min-width:0;min-height:0;margin:0;max-height:calc(100dvh - 64px);display:flex;flex-direction:column;overflow:hidden}.order-editor-body{flex:1;min-height:0;min-width:0;overflow:auto}.order-editor fieldset{min-width:0;border:0;padding:8px;margin:0}.order-editor label{align-self:start;min-width:0}.order-lines-scroll{overflow:auto;min-width:0}.order-lines-scroll table{min-width:1300px}.order-lines-scroll input{min-width:0;width:100%;box-sizing:border-box}.order-lines-scroll textarea{min-width:0;width:100%;box-sizing:border-box;padding:8px!important;min-height:64px!important;height:64px}.form-footer{flex-shrink:0;background:white;padding-top:12px}.order-editor h2{margin:8px 0;flex-shrink:0}
.order-customer-code{overflow-wrap:anywhere}.order-line-sku{display:block;color:var(--muted);font-size:12px;overflow-wrap:anywhere}
.order-editor .form-wide,.order-section-title,.order-line-toolbar,.order-line-hint{grid-column:1 / -1}.order-section-title{border-bottom:1px solid var(--line);padding:6px 0 8px;margin:0;font-size:14px}.order-line-toolbar{display:flex;align-items:center;justify-content:space-between;gap:12px}.order-line-toolbar h3{margin:0}.order-line-toolbar small{font-weight:400;color:var(--muted);margin-left:8px}.order-line-hint{margin:0;color:var(--muted);font-size:12px}.order-lines-scroll{max-height:380px}.order-lines-scroll table{table-layout:fixed;width:1626px}.order-lines-scroll th{position:sticky;top:0;background:#f5f7fa;z-index:2}.order-lines-scroll td:first-child,.order-lines-scroll th:first-child{position:sticky;left:0;background:white;z-index:1}.order-lines-scroll td:last-child,.order-lines-scroll th:last-child{position:sticky;right:0;background:white;z-index:1}.order-lines-scroll th:first-child,.order-lines-scroll th:last-child{background:#f5f7fa;z-index:3}.order-editor .order-line-remove{background:transparent;color:#b42318;padding:0 4px;min-height:28px}.order-lines-empty{text-align:center;color:var(--muted);height:80px}.order-editor .shipping-address{grid-column:3}.order-editor .operation-form{grid-template-columns:repeat(3,minmax(0,1fr))}
@media(max-width:800px){.order-editor .operation-form{grid-template-columns:repeat(2,minmax(0,1fr))}.order-editor .shipping-address{grid-column:1 / -1}.order-lines-scroll td:first-child,.order-lines-scroll th:first-child,.order-lines-scroll td:last-child,.order-lines-scroll th:last-child{position:static}}
@media(max-width:640px){.order-editor{max-height:calc(100dvh - 24px);padding:12px}}
</style>

<style scoped>
.order-section-title{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap}#app .order-editor .order-add-address{background:white;color:#2563b5;border:1px solid #b7cff0;min-height:32px;padding:4px 10px;font-size:13px;border-radius:4px}
</style>
