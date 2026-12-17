<script setup lang="ts">
import { computed, ref } from 'vue'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { ApiError } from '@/api/client'
import { shipmentQuantitySummary, shipmentUnit } from '@/ui/shipmentUnits'
import { shipmentRejected } from '@/ui/shipmentRetry'
import { beijingDate } from '@/utils/dateTime'
import AccessDialog from './AccessDialog.vue'
import ShipmentRemark from './ShipmentRemark.vue'
import ShipmentTransferBoxes from './ShipmentTransferBoxes.vue'
import { storedAmountError } from '@/ui/shipmentAmounts'
import { boxPlan } from '@/ui/shipmentTransfer'

type Row = TodayShipment | PendingShipment
type Entry = { row: Row; boxes: string; state: 'ready' | 'busy' | 'saved' | 'failed' | 'unknown'; message?: string; target?: TodayShipment }
const props = defineProps<{ records: Row[]; pendingTransfer: (row: PendingShipment) => { boxCount: number } | undefined; execute: (row: Row, day: string, boxes: number) => Promise<TodayShipment | undefined> }>()
const emit = defineEmits<{ close: [refresh: boolean]; inspect: [target: TodayShipment] }>()
const entries = ref<Entry[]>(props.records.map(row => {
  const retry = 'plannedShipDate' in row ? props.pendingTransfer(row) : undefined
  return { row, boxes: String(retry?.boxCount ?? row.boxCount), state: retry ? 'unknown' : 'ready',
    ...(retry ? { message: '上次结果未确认，将按原箱数重试' } : {}) }
}))
const transfer = 'plannedShipDate' in props.records[0]!
const title = transfer ? '批量转到今日发货' : '批量确认发货'
const byBox = transfer && props.records[0]?.shipmentType === 'FBA'
const plans = computed(() => entries.value.map(({ row, boxes }) => 'plannedShipDate' in row
  ? { ...boxPlan(row, boxes), quantityUnit: row.quantityUnit } : { ...row, error: storedAmountError(row) }))
const invalid = computed(() => plans.value.some(p => !!p.error))
const totalBoxes = computed(() => plans.value.reduce((sum, row) => sum + row.boxCount, 0))
const busy = ref(false)
const started = ref(false)
const done = computed(() => entries.value.filter(line => line.state === 'saved').length)
const remaining = computed(() => entries.value.length - done.value)
const unknown = computed(() => entries.value.some(line => line.state === 'unknown'))
let date = ''
function close() { if (!busy.value) emit('close', started.value) }
defineExpose({ busy, unknown })

async function submit() {
  if (busy.value || !remaining.value || invalid.value) return
  busy.value = true
  if (!started.value) date = beijingDate()
  started.value = true
  try {
    for (const line of entries.value) {
      if (line.state === 'saved') continue
      line.state = 'busy'
      try {
        const target = await props.execute(line.row, date, Number(line.boxes))
        if (target) line.target = target
        line.state = 'saved'
      } catch (e) {
        line.state = shipmentRejected(e) ? 'failed' : 'unknown'
        line.message = line.state === 'failed' && e instanceof ApiError ? e.message : '结果未确认，将按原请求重试'
      }
    }
  } finally { busy.value = false }
}
</script>

<template>
  <AccessDialog
    :title="title"
    wide
    :busy="busy"
    dialog-class="shipment-batch-dialog"
    @close="close"
  >
    <div class="batch-summary">
      <strong>{{ records[0]?.shipmentType === 'FBA' ? '国外发货' : '国内发货' }} · {{ records.length }} 条</strong>
      <span v-if="invalid">请核对数量和箱数</span>
      <template v-else>
        <span>{{ shipmentQuantitySummary(plans) }}</span><span>{{ totalBoxes }} 箱</span>
      </template>
    </div>
    <p class="batch-help">
      {{ transfer ? '转入今日安排后仍需确认实际发货。' : '请逐条核对。确认后将按实际确认日期计入发货统计，已发货记录不能重复发货。' }}
    </p>
    <div
      v-for="(line, index) in entries"
      :key="line.row.id"
      class="batch-entry"
      :class="{ 'batch-entry--boxes': byBox }"
    >
      <div>
        <strong>{{ line.row.productName }}</strong>
        <small>{{ line.row.productCode }} · {{ line.row.fba ? [(line.row.fba.details ?? line.row.fba.batch.details).merchant, line.row.fba.labelCode].filter(Boolean).join(' · ') || '国外发货' : [line.row.customerProduct?.customerName, line.row.orderAllocation?.orderNumber].filter(Boolean).join(' · ') }}</small>
        <small>{{ 'shipDate' in line.row ? '原安排 ' + line.row.shipDate : '计划 ' + line.row.plannedShipDate }}</small>
      </div>
      <ShipmentTransferBoxes
        v-if="byBox && 'plannedShipDate' in line.row"
        v-model="line.boxes"
        :item="line.row"
        :disabled="busy || line.state === 'saved' || line.state === 'unknown'"
        compact
      />
      <div
        v-else
        class="batch-numbers"
      >
        {{ line.row.quantity }} {{ shipmentUnit(line.row.quantityUnit) }} · {{ line.row.boxCount }} 箱
      </div>
      <div class="batch-remark">
        <ShipmentRemark
          :text="line.row.remark"
          :format="line.row.remarkFormat"
        />
      </div>
      <div :class="line.state">
        <template v-if="line.state === 'saved'">
          {{ transfer ? '已转入' : '已发货' }}
          <button
            v-if="line.target"
            :disabled="busy"
            type="button"
            @click="emit('inspect', line.target)"
          >
            查看记录
          </button>
        </template>
        <template v-else-if="line.state === 'busy'">
          处理中…
        </template>
        <span
          v-else-if="!byBox && plans[index]?.error"
          role="alert"
        >{{ plans[index]?.error }}</span>
        <template v-else-if="line.state === 'ready'">
          待确认
        </template>
        <template v-else>
          {{ line.message }}
        </template>
      </div>
    </div>
    <template #footer>
      <span
        v-if="started"
        class="batch-progress"
        aria-live="polite"
      >已完成 {{ done }} / {{ entries.length }} 条{{ remaining && !busy ? '，仅重试未完成项' : '' }}</span>
      <button
        type="button"
        :disabled="busy"
        @click="close"
      >
        {{ !started ? '取消' : remaining ? '关闭并刷新' : '完成并刷新' }}
      </button>
      <button
        v-if="remaining"
        type="button"
        class="primary-button batch-submit"
        :disabled="busy || invalid"
        @click="submit"
      >
        {{ busy ? '处理中…' : started ? '重试未完成的 ' + remaining + ' 条' : (transfer ? '确认转入 ' : '确认发货 ') + remaining + ' 条' }}
      </button>
    </template>
  </AccessDialog>
</template>

<style scoped>
.batch-summary { display: flex; flex-wrap: wrap; gap: 8px 24px; background: #eff5ff; border-radius: 6px; color: #245ba3; padding: 12px; font-variant-numeric: tabular-nums; }
.batch-help, .batch-progress { color: var(--muted); font-size: 13px; }
.batch-progress { margin-right: auto; }
.batch-entry { display: grid; grid-template-columns: 1.35fr .8fr 1fr .8fr; align-items: center; border-top: 1px solid var(--line); padding: 12px 8px; gap: 12px; font-size: 13px; line-height: 1.5; overflow-wrap: anywhere; }
.batch-entry small { display: block; font-size: 12px; color: var(--muted); }
.batch-entry .saved { color: #167046; }
.batch-entry .saved button { color: var(--accent); background: transparent; border: 0; }
.batch-entry .failed, .batch-entry .unknown { color: #ad3429; }
.batch-entry .ready { color: var(--muted); }
.batch-numbers { font-weight: 600; font-variant-numeric: tabular-nums; }
.batch-remark { color: #356087; white-space: pre-wrap; }
@media(max-width:700px) { .batch-entry { grid-template-columns: 1fr 1fr; gap: 6px; } }
.batch-entry--boxes { grid-template-columns: 1fr minmax(282px, 1.6fr) 1fr .72fr; }
@media(max-width:780px) {
  .batch-entry--boxes { grid-template-columns: minmax(0,1fr) auto; }
  .batch-entry--boxes .box-transfer, .batch-entry--boxes .batch-remark { grid-column: 1 / -1; }
  .batch-entry--boxes > :last-child { grid-column: 2; grid-row: 1; }
}
</style>
