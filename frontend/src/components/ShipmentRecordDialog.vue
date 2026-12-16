<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { dashboardApi, type DashboardItem, type DashboardHistoryEvent, type DashboardKind } from '@/api/dashboard'
import { beijingDateTime } from '@/utils/dateTime'
import { shipmentUnit } from '@/ui/shipmentUnits'
import AccessDialog from './AccessDialog.vue'
import ShipmentRemark from './ShipmentRemark.vue'

const props = defineProps<{ item: DashboardItem; historyFirst: boolean }>()
defineEmits<{ close: [] }>()
const row = props.item
const kind: DashboardKind = 'shipDate' in row ? 'today-shipments' : 'plannedShipDate' in row ? 'pending-shipments' : 'pending-products'
const logistics = 'fba' in row && row.fba ? row.fba.details ?? row.fba.batch.details : undefined
const historyOpen = ref(props.historyFirst)
const events = ref<DashboardHistoryEvent[]>()
const busy = ref(false)
const failed = ref(false)
const query = ref('')
const actions: Record<string,string> = {
  DASHBOARD_TODAY_CREATE: '新增今日发货', DASHBOARD_TODAY_UPDATE: '修改今日发货', DASHBOARD_TODAY_ARCHIVE: '删除今日发货',
  DASHBOARD_PENDING_SHIPMENT_CREATE: '新增待发货', DASHBOARD_PENDING_SHIPMENT_UPDATE: '修改待发货',
  DASHBOARD_PENDING_SHIPMENT_ARCHIVE: '删除待发货', DASHBOARD_PENDING_SHIPMENT_TRANSFER: '转到今日发货',
  DASHBOARD_TODAY_TRANSFER_PENDING: '转回待发货', DASHBOARD_PENDING_SHIPMENT_RETURN: '恢复待发货',
  DASHBOARD_TODAY_RECEIVE: '从待发货转入', SHIPMENT_DISPATCH: '确认发货',
}
const states: Record<string,string> = { PENDING: '待处理', ACTIVE: '待发货', ARCHIVED: '已归档', SHIPPED: '已发货', TRANSFERRED_TO_TODAY: '已转入', COMPLETED: '已完成' }
const fields: Record<string,string> = {
  productName: '商品', productCode: 'SKU', customerName: '客户', customerProductCode: '客户编码', customerRequirements: '特殊需求',
  quantity: '发货数量', quantityUnit: '数量单位', boxCount: '箱数', remark: '备注', plannedShipDate: '计划日期', shipDate: '发货日期', latestShipAt: '最晚发货', status: '状态',
  merchant: '店铺', warehouse: '目的仓', transport: '运输方式', destination: '收货地址 / 货代', reference: '货件号', labelCode: '标签编码', unitsPerBox: '每箱装量',
}
function snapshot(value: unknown): Record<string, unknown> {
  if (typeof value === 'string') { try { value = JSON.parse(value) } catch { return {} } }
  return value && typeof value === 'object' ? value as Record<string, unknown> : {}
}
function flatten(value: unknown) {
  const data = snapshot(value), cp = snapshot(data.customerProduct), fba = snapshot(data.fba)
  const details = snapshot(fba.details ?? snapshot(fba.batch).details)
  const result: Record<string, unknown> = { ...data, ...details, customerName: cp.customerName, customerProductCode: cp.customerProductCode, customerRequirements: cp.requirements, labelCode: fba.labelCode, unitsPerBox: fba.unitsPerBox }
  return result
}
function display(key: string, value: unknown) {
  if (value == null || value === '') return '未填写'
  if (key === 'status') return states[String(value)] ?? '其他状态'
  if (key === 'quantityUnit') return shipmentUnit(String(value))
  if (key === 'latestShipAt') return beijingDateTime(String(value))
  return String(value)
}
function changes(event: DashboardHistoryEvent) {
  const before = flatten(event.beforeValue), after = flatten(event.afterValue)
  if (event.action === 'DASHBOARD_PENDING_SHIPMENT_TRANSFER') after.status = 'TRANSFERRED_TO_TODAY'
  const lines: string[] = []
  for (const [key, label] of Object.entries(fields)) {
    if (event.action === 'DASHBOARD_PENDING_SHIPMENT_TRANSFER' && key !== 'status') continue
    if (event.action === 'DASHBOARD_TODAY_TRANSFER_PENDING' && key === 'status') continue
    const a = display(key, before[key]), b = display(key, after[key])
    if (a === b) continue
    if (!event.beforeValue || event.action === 'SHIPMENT_DISPATCH' && key !== 'status') {
      if (b !== '未填写') lines.push(label + '：' + b)
    } else if (key in after || key in before && ['remark','customerProductCode','labelCode','unitsPerBox','destination','reference','transport','merchant','warehouse'].includes(key)) {
      lines.push(label + '：' + a + ' → ' + b)
    }
  }
  if (before.remark === after.remark && (before.remarkFormat || '') !== (after.remarkFormat || '')) lines.push('备注格式已调整')
  if (before.variantId && after.variantId && before.variantId !== after.variantId) lines.push('已更换 SKU 绑定')
  return lines
}
const timeline = computed(() => (events.value ?? []).map(event => ({
  id: event.id, title: actions[event.action] ?? '操作记录', detail: event.detail?.replace(/；目标记录：[a-f0-9-]{36}$/i, '') ?? '',
  actor: event.actorDisplayName || event.actorLoginName || '系统', time: beijingDateTime(event.occurredAt), lines: changes(event),
})))
const visible = computed(() => timeline.value.filter(e => [e.title, e.actor, e.detail, e.time, ...e.lines].join(' ').toLowerCase().includes(query.value.trim().toLowerCase())))
async function loadHistory() {
  historyOpen.value = true
  if (busy.value || events.value) return
  busy.value = true; failed.value = false
  try { events.value = await dashboardApi.history(kind, row.id) }
  catch { failed.value = true }
  finally { busy.value = false }
}
onMounted(() => { if (historyOpen.value) void loadHistory() })
</script>

<template>
  <AccessDialog
    :title="historyOpen ? '操作历史' : '记录详情'"
    dialog-class="shipment-record-dialog"
    @close="$emit('close')"
  >
    <div class="record-heading">
      <strong>{{ row.productName }}</strong>
      <small>{{ 'shipDate' in row ? '今日发货' : 'plannedShipDate' in row ? '待发货' : '样品' }} · {{ states[row.status] }}</small>
    </div>
    <div
      v-if="historyOpen"
      aria-label="资源历史记录"
    >
      <input
        v-model="query"
        class="history-search"
        type="search"
        aria-label="搜索操作历史"
        placeholder="搜索操作人、日期、原因或变更内容"
      >
      <p v-if="busy">
        正在读取操作历史…
      </p>
      <p
        v-else-if="failed"
        role="alert"
      >
        历史记录加载失败。<button
          type="button"
          @click="loadHistory"
        >
          重试
        </button>
      </p>
      <p v-else-if="!visible.length">
        {{ query ? '没有匹配的变更' : '暂无历史记录。' }}
      </p>
      <ol
        v-else
        class="shipment-timeline"
      >
        <li
          v-for="event in visible"
          :key="event.id"
        >
          <strong>{{ event.title }}</strong><small>{{ event.actor }} · {{ event.time }}</small>
          <p v-if="event.detail && event.detail !== event.title">
            {{ event.detail }}
          </p>
          <div
            v-for="change in event.lines"
            :key="change"
          >
            {{ change }}
          </div>
        </li>
      </ol>
    </div>
    <dl
      v-else-if="!('expectedQuantity' in row)"
      class="record-detail"
    >
      <dt>SKU</dt><dd>{{ row.productCode }}</dd>
      <dt>{{ row.fba ? '备货主体' : '客户' }}</dt><dd>{{ row.customerProduct?.customerName || '未绑定' }} {{ row.customerProduct?.customerProductCode }}</dd>
      <template v-if="row.orderAllocation">
        <dt>订单号</dt><dd>{{ row.orderAllocation.orderNumber }}</dd>
      </template>
      <dt>安排日期</dt><dd>{{ 'shipDate' in row ? row.shipDate : row.plannedShipDate }}</dd>
      <dt>最晚发货</dt><dd>{{ beijingDateTime(row.latestShipAt) }}</dd>
      <dt>数量 / 箱数</dt><dd>{{ row.quantity }} {{ shipmentUnit(row.quantityUnit) }} · {{ row.boxCount }} 箱</dd>
      <template v-if="logistics">
        <dt>店铺 / 目的仓</dt><dd>{{ logistics.merchant || '—' }} · {{ logistics.warehouse || '—' }}</dd>
        <dt>货件号</dt><dd>{{ logistics.reference || '—' }}</dd>
        <dt>运输 / 货代</dt><dd>{{ logistics.transport || '—' }} · {{ logistics.destination || '—' }}</dd>
        <dt>标签 / 装量</dt><dd>{{ row.fba?.labelCode || '未填写' }} · {{ row.fba?.unitsPerBox ? row.fba.unitsPerBox + shipmentUnit(row.quantityUnit) + '/箱' : '未填写' }}</dd>
      </template>
      <dt>备注</dt><dd>
        <ShipmentRemark
          :text="row.remark"
          :format="row.remarkFormat"
        />
      </dd>
      <dt>特殊需求</dt><dd>{{ row.customerProduct?.requirements || '—' }}</dd>
      <dt>更新时间</dt><dd>{{ beijingDateTime(row.updatedAt) }}</dd>
    </dl>
    <template #footer>
      <button
        v-if="!historyOpen"
        type="button"
        @click="loadHistory"
      >
        操作历史
      </button>
      <button
        v-else-if="!('expectedQuantity' in row)"
        type="button"
        @click="historyOpen = false"
      >
        记录详情
      </button>
      <button
        class="primary-button"
        type="button"
        @click="$emit('close')"
      >
        关闭
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.record-heading, .shipment-timeline li { font-size: 14px; line-height: 1.6; overflow-wrap: anywhere; }
.record-heading { padding: 10px 12px; background: #f2f6fc; border-radius: 6px; }
.record-heading small, .shipment-timeline small { display: block; font-size: 12px; color: var(--muted); }
.record-detail { display:grid; grid-template-columns: 90px minmax(0,1fr); gap: 12px; margin: 16px 6px 4px; font-size: 13px; }
.record-detail dt { color: var(--muted); }
.record-detail dd { margin: 0; white-space: pre-wrap; overflow-wrap: anywhere; }
.history-search { box-sizing: border-box; width:100%; margin-top: 12px; padding: 8px; border: 1px solid var(--line); border-radius: 5px; }
.shipment-timeline { list-style: none; margin: 18px 0 0 5px; padding: 0; }
.shipment-timeline li { border-left: 2px solid #d8e5f6; padding: 0 0 18px 16px; position: relative; }
.shipment-timeline li::before { content: ''; width: 8px; height: 8px; position: absolute; top: 6px; left: -5px; border-radius: 50%; background: var(--accent); }
.shipment-timeline li:last-child { padding-bottom: 0; }
.shipment-timeline li div, .shipment-timeline li p { font-size: 13px; white-space: pre-wrap; margin: 4px 0; }
.shipment-timeline li p { color: #566983; }
</style>
