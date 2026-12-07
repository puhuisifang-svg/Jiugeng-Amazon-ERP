<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import AccessDialog from './AccessDialog.vue'
import CustomerSearchSelect from './CustomerSearchSelect.vue'
import DatePicker from './DatePicker.vue'
import ReplenishmentProductPicker from './ReplenishmentProductPicker.vue'
import ReplenishmentProductImage from './ReplenishmentProductImage.vue'
import PurchaseLineRemarkEditor from './PurchaseLineRemarkEditor.vue'
import { customersApi, type Customer } from '@/api/customers'
import { replenishmentApi, type PlanDetails, type PlanItem, type PlanProduct, type RelatedPlan, type ReplenishmentPlan } from '@/api/replenishment'
import { ApiError } from '@/api/client'
import { beijingDate } from '@/utils/dateTime'
import { createRequestId } from '@/utils/requestId'
import { copyPlan, planQuantity, planSummary, validPlanQuantity, MAX_PLAN_QUANTITY } from '@/utils/replenishment'
const props = defineProps<{ plan?: ReplenishmentPlan | undefined; copy?: boolean }>()
const emit = defineEmits<{ close: []; saved: [ReplenishmentPlan]; inspect: [string] }>()
const today = beijingDate()
const blank = (): PlanDetails => ({ name: `${today.slice(0, 4)}年${Number(today.slice(5, 7))}月备货计划`, customerId: '', market: '', planDate: today, months: 6, remark: '', items: [] })
const form = ref<PlanDetails>(props.plan ? (props.copy ? copyPlan(props.plan) : JSON.parse(JSON.stringify(props.plan.details))) : blank())
form.value.items.forEach(item => { item.cartons ??= '' })
const touchedQuantities = new WeakSet<PlanItem>()
watch(() => form.value.items.map(item => [item, planQuantity(item, form.value.months)] as const), values => {
  for (const [item, suggested] of values) if (suggested !== null && item.quantity === '' && !touchedQuantities.has(item)) item.quantity = suggested
}, { flush: 'sync' })
const customer = ref<{ id: string; name: string } | undefined>(props.plan ? { id: props.plan.details.customerId, name: props.plan.customerName } : undefined)
const initial = ref(JSON.stringify(form.value)), saving = ref(false), uncertain = ref(false), error = ref(''), tried = ref(false), picker = ref(false)
const dialog = ref<InstanceType<typeof AccessDialog>>(), pendingCustomer = ref<Customer>(), remarkItem = ref<PlanItem>(), remarkAnchor = ref<HTMLElement>(), related = ref<RelatedPlan[]>([]), relatedError = ref('')
let requestKey = createRequestId(), relatedTimer: ReturnType<typeof setTimeout> | undefined, sequence = 0
const editingId = props.copy ? undefined : props.plan?.id
const dirty = computed(() => JSON.stringify(form.value) !== initial.value)
const locked = computed(() => saving.value || uncertain.value)
const summary = computed(() => planSummary(form.value))
const valid = computed(() => Boolean(form.value.name.trim() && form.value.customerId && form.value.planDate && form.value.items.length && summary.value.filled === form.value.items.length && form.value.items.every(i => !badCartons(i.cartons))))
defineExpose({ canLeave() { if (saving.value) return false; if (dirty.value || uncertain.value) { dialog.value?.requestClose(); return false } return true } })
function beforeUnload(event: BeforeUnloadEvent) { if (dirty.value || saving.value || uncertain.value) { event.preventDefault(); event.returnValue = '' } }
onMounted(() => window.addEventListener('beforeunload', beforeUnload))
onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload))
const numericFields = [{ key: 'monthlySales', label: '月销数量' }, { key: 'fbaStock', label: 'FBA 库存' }, { key: 'awdStock', label: 'AWD 库存' }] as const
function bad(value: number | '') { return value === '' || !Number.isInteger(value) || value < 0 || value > 999999999 }
function badCartons(value: PlanItem['cartons']) { return value !== '' && value != null && bad(value) }
function changeCustomer(value: Customer) { if (value.id === form.value.customerId) return; if (form.value.items.length) pendingCustomer.value = value; else applyCustomer(value) }
function applyCustomer(value: Customer) { customer.value = value; form.value.customerId = value.id; form.value.items = []; pendingCustomer.value = undefined }
function add(items: PlanProduct[]) {
  const existing = new Set(form.value.items.map(i => i.product.id))
  for (const product of items) if (!existing.has(product.id) && form.value.items.length < 200) { form.value.items.push({ product, monthlySales: '', fbaStock: '', awdStock: '', quantity: '', cartons: '', remark: '' }); existing.add(product.id) }
  picker.value = false
}
function editRemark(item: PlanItem, event: MouseEvent) { remarkItem.value = item; remarkAnchor.value = event.currentTarget as HTMLElement }
async function save() {
  if (saving.value || (editingId && !dirty.value && !uncertain.value)) return
  tried.value = true
  if (!Number.isInteger(form.value.months) || form.value.months < 1 || form.value.months > 120) { error.value = '备货月数请输入 1–120 的整数。'; return }
  if (!valid.value) { error.value = '请填写批次名称、客户、日期，并补齐月销、库存和备货数量，箱数为选填的非负整数（没有库存请填 0）。'; await nextTick(); document.querySelector<HTMLElement>('.plan-editor [aria-invalid="true"]')?.focus(); return }
  saving.value = true; error.value = ''
  try { const result = await replenishmentApi.save(form.value, editingId, props.plan?.version, requestKey); emit('saved', result) }
  catch (e) {
    const known = e instanceof ApiError && e.status >= 400 && e.status < 500
    uncertain.value = !known
    error.value = known ? e.message : '暂未收到保存结果，输入已保留。请点击重试保存，系统会核对原请求，避免重复创建。'
    if (known) requestKey = createRequestId()
  } finally { saving.value = false }
}
async function loadRelated() {
  const current = ++sequence
  if (!form.value.customerId || !form.value.items.length) { related.value = []; relatedError.value = ''; return }
  try { const result = await replenishmentApi.related(form.value.customerId, form.value.items.map(i => i.product.id), editingId); if (current === sequence) { related.value = result; relatedError.value = '' } }
  catch { if (current === sequence) relatedError.value = '其他批次暂未核对成功，可稍后查看计划列表。' }
}
watch(() => `${form.value.customerId}:${form.value.items.map(i => i.product.id).join(',')}`, () => { sequence++; related.value = []; clearTimeout(relatedTimer); relatedTimer = setTimeout(() => void loadRelated(), 250) }, { immediate: true })
onMounted(async () => {
  if (!props.plan) try { const value = await customersApi.defaultCustomer(); if (value && !form.value.customerId) { customer.value = value; form.value.customerId = value.id; initial.value = JSON.stringify({ ...blank(), customerId: value.id }) } } catch { /* Customer remains explicitly selectable. */ }
})
onBeforeUnmount(() => { clearTimeout(relatedTimer); sequence++ })
</script>
<template>
  <AccessDialog
    ref="dialog"
    :title="copy ? '复制备货计划' : editingId ? '编辑备货计划' : '新建备货计划'"
    wide
    dialog-class="plan-editor"
    :dirty="dirty || uncertain"
    :busy="saving"
    @close="emit('close')"
  >
    <p
      v-if="copy"
      class="plan-notice"
    >
      已保留商品和月销，库存、备货数量和箱数已清空，请核对本批数据。
    </p>
    <p
      v-if="error"
      class="plan-error"
      role="alert"
    >
      {{ error }}
    </p>
    <fieldset
      :disabled="locked"
      class="plan-fields"
    >
      <div class="plan-form-grid">
        <label>批次名称 <input
          v-model="form.name"
          maxlength="100"
          required
          :aria-invalid="tried && !form.name.trim()"
        ></label>
        <label>客户 <CustomerSearchSelect
          :selected="customer"
          label="备货客户"
          :disabled="locked"
          @select="changeCustomer"
        /></label>
        <label>店铺 / 站点 <input
          v-model="form.market"
          maxlength="100"
          placeholder="选填，如美国站 · 店铺 A"
        ></label>
        <label>计划日期 <DatePicker
          v-model="form.planDate"
          required
          :disabled="locked"
        /></label>
        <div class="plan-months">
          <label for="plan-month-input">备货月数</label><span><input
            id="plan-month-input"
            v-model.number="form.months"
            type="number"
            min="1"
            max="120"
            step="1"
            aria-label="备货月数"
          ><button
            v-for="months in [3, 6]"
            :key="months"
            type="button"
            :class="{ selected: form.months === months }"
            :aria-pressed="form.months === months"
            @click="form.months = months"
          >{{ months }}个月</button></span>
        </div>
        <label>批次备注 <input
          v-model="form.remark"
          maxlength="1000"
          placeholder="选填"
        ></label>
      </div>
      <div class="plan-section-head">
        <div><strong>备货商品</strong><small>月销 × {{ form.months || '备货' }} 个月 − FBA 库存 − AWD 库存；建议仅首次带入备货数量</small></div><button
          type="button"
          class="plan-outline"
          :disabled="!form.customerId || locked || form.items.length >= 200"
          @click="picker = true"
        >
          ＋ 选择客户商品
        </button>
      </div>
      <div class="plan-edit-table">
        <table>
          <colgroup>
            <col style="width:25%"><col
              v-for="f in numericFields"
              :key="f.key"
              style="width:9%"
            ><col style="width:9%"><col style="width:10%"><col style="width:8%"><col style="width:15%"><col style="width:6%">
          </colgroup><thead>
            <tr>
              <th>商品</th><th
                v-for="f in numericFields"
                :key="f.key"
              >
                {{ f.label }}
              </th><th class="plan-number">
                建议数量
              </th><th>备货数量</th><th>箱数</th><th>备注</th><th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="!form.items.length">
              <td
                colspan="9"
                class="plan-empty"
              >
                {{ form.customerId ? '选择客户商品，开始计算本批备货数量' : '先选择客户，再添加需要备货的商品' }}<p>没有库存填 0；还没核对的库存先留空。</p>
              </td>
            </tr>
            <tr
              v-for="item in form.items"
              :key="item.product.id"
            >
              <td>
                <div class="plan-product">
                  <ReplenishmentProductImage :product="item.product" /><span><strong>{{ item.product.name }}</strong><small>{{ item.product.sku }} · {{ item.product.unit }}</small></span>
                </div>
              </td>
              <td
                v-for="f in numericFields"
                :key="f.key"
              >
                <input
                  v-model.number="item[f.key]"
                  type="number"
                  min="0"
                  max="999999999"
                  step="1"
                  placeholder="待填写"
                  :aria-label="`${item.product.name} ${f.label}`"
                  :aria-invalid="tried && bad(item[f.key])"
                ><small
                  v-if="tried && bad(item[f.key])"
                  class="plan-invalid"
                >请输入 0–999999999 的整数</small>
              </td>
              <td class="plan-number">
                <strong :class="{ 'plan-muted': planQuantity(item, form.months) === 0 }">{{ planQuantity(item, form.months)?.toLocaleString('zh-CN') ?? '—' }}</strong><small>{{ planQuantity(item, form.months) === null ? '待填写' : item.product.unit }}</small>
              </td>
              <td>
                <input
                  v-model.number="item.quantity"
                  type="number"
                  min="0"
                  :max="MAX_PLAN_QUANTITY"
                  step="1"
                  placeholder="待填写"
                  :aria-label="`${item.product.name} 备货数量`"
                  :aria-invalid="tried && !validPlanQuantity(item.quantity)"
                  @input="touchedQuantities.add(item)"
                >
                <small
                  v-if="tried && !validPlanQuantity(item.quantity)"
                  class="plan-invalid"
                >请填写有效的非负整数</small>
              </td>
              <td>
                <input
                  v-model.number="item.cartons"
                  type="number"
                  min="0"
                  max="999999999"
                  step="1"
                  placeholder="选填"
                  :aria-label="`${item.product.name} 箱数`"
                  :aria-invalid="tried && badCartons(item.cartons)"
                >
                <small
                  v-if="tried && badCartons(item.cartons)"
                  class="plan-invalid"
                >请填写非负整数</small>
              </td>
              <td>
                <button
                  type="button"
                  class="plan-remark"
                  @click="editRemark(item, $event)"
                >
                  {{ item.remark || '填写备注' }} <span aria-hidden="true">✎</span>
                </button>
              </td>
              <td>
                <button
                  type="button"
                  class="plan-link plan-danger"
                  :aria-label="`移除${item.product.name}`"
                  @click="form.items = form.items.filter(i => i.product.id !== item.product.id)"
                >
                  移除
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </fieldset>
    <div
      v-if="related.length"
      class="plan-related"
    >
      <strong>其他批次也包含这些商品，请核对是否重复备货</strong><button
        v-for="r in related"
        :key="r.id"
        class="plan-link"
        @click="emit('inspect', r.id)"
      >
        {{ r.name }} · {{ r.matchingItems }} 项 ↗
      </button><small>仅作提醒，不自动扣减其他计划的数量。</small>
    </div>
    <p
      v-else-if="relatedError"
      class="plan-muted"
    >
      {{ relatedError }}
    </p>
    <template #footer>
      <div class="plan-summary">
        共 {{ form.items.length }} 项 · 需备货 {{ summary.needed }} 项 <strong>{{ summary.totals }}</strong><small v-if="summary.filled < form.items.length">仅汇总已填完整的 {{ summary.filled }} 项</small>
      </div><button
        :disabled="saving"
        @click="dialog?.requestClose()"
      >
        取消
      </button><button
        class="ui-button-primary"
        :disabled="saving || (!!editingId && !dirty && !uncertain)"
        @click="save"
      >
        {{ saving ? '保存中…' : uncertain ? '重试保存' : '保存计划' }}
      </button>
    </template>
  </AccessDialog>
  <ReplenishmentProductPicker
    v-if="picker"
    :customer-id="form.customerId"
    :existing="form.items.map(i => i.product.id)"
    @close="picker = false"
    @confirm="add"
  />
  <AccessDialog
    v-if="pendingCustomer"
    title="切换客户？"
    @close="pendingCustomer = undefined"
  >
    <p>切换客户将移除当前 {{ form.items.length }} 项商品及填写的数据。</p><template #footer>
      <button @click="pendingCustomer = undefined">
        继续填写
      </button><button
        class="plan-danger"
        @click="applyCustomer(pendingCustomer!)"
      >
        切换并清空商品
      </button>
    </template>
  </AccessDialog>
  <PurchaseLineRemarkEditor
    v-if="remarkItem"
    placeholder="填写此商品的备货要求或注意事项"
    :value="remarkItem.remark"
    :anchor="remarkAnchor"
    @close="remarkItem = undefined"
    @save="remarkItem!.remark = $event; remarkItem = undefined"
  />
</template>
