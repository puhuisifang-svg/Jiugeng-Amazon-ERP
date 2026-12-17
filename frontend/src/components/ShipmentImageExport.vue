<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onDeactivated, ref, shallowRef } from 'vue'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { createShipmentImage, type ShipmentImageTitle } from '@/ui/shipmentExport'
import { shipmentImageNotes, type PackReview } from '@/ui/shipmentImageNotes'
import AccessDialog from './AccessDialog.vue'
import SuccessToast from './SuccessToast.vue'

type Shipment = PendingShipment | TodayShipment
type ReviewRow = PackReview & { item: Shipment; position: number }
const request = shallowRef<{ items: Shipment[]; date: string; title: ShipmentImageTitle }>()
const reviews = shallowRef<ReviewRow[]>([])
const choices = ref<Record<string, 'fold' | 'keep'>>({})
const remaining = computed(() => reviews.value.filter(row => !choices.value[row.item.id]).length)
const busy = ref(false)
const exportUrl = ref(''), exportName = ref(''), exportWarning = ref(''), exportError = ref('')
const previewTitle = ref('')
const preview = ref<HTMLElement>()
let generation = 0
let trigger: HTMLElement | null = null

function clearImage() {
  if (exportUrl.value) URL.revokeObjectURL(exportUrl.value)
  exportUrl.value = ''
  exportWarning.value = ''
}

function close() {
  generation++
  busy.value = false
  exportError.value = ''
  request.value = undefined
  reviews.value = []
  choices.value = {}
  clearImage()
  trigger?.focus({ preventScroll: true })
  trigger = null
}

async function open(rows: Shipment[], title: ShipmentImageTitle, businessDate?: string) {
  if (busy.value || !rows.length) return
  close()
  trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null
  const items = rows.map(row => {
    const item = { ...row }
    if (row.fba) item.fba = { ...row.fba }
    if (row.customerProduct) item.customerProduct = { ...row.customerProduct }
    return item
  })
  const dates = businessDate ? [businessDate] : [...new Set(items.map(row => 'shipDate' in row ? row.shipDate : row.plannedShipDate))].sort()
  const date = dates.length === 1 ? dates[0]! : `${dates[0]} 至 ${dates.at(-1)}`
  const name = (items[0]!.shipmentType === 'FBA' ? '国外' : '') + title + '清单'
  previewTitle.value = businessDate ? '发货清单图片' : name + '图片'
  exportName.value = name + '_' + date.replace(' 至 ', '_至_') + '.png'
  request.value = { items, date, title }
  reviews.value = items.flatMap((item, index) => {
    if (item.shipmentType !== 'FBA') return []
    const { review } = shipmentImageNotes(item)
    return review ? [{ ...review, item, position: index + 1 }] : []
  })
  if (!reviews.value.length) await generate()
}

async function generate() {
  if (busy.value || !request.value || remaining.value) return
  const { items, date, title } = request.value
  const current = generation
  busy.value = true
  exportError.value = ''
  const confirmed = new Set(reviews.value.filter(row => row.canFold && choices.value[row.item.id] === 'fold').map(row => row.item.id))
  try {
    const { blob, missingImages } = await createShipmentImage(items, date, title, confirmed)
    if (current !== generation) return
    exportWarning.value = missingImages ? `${missingImages} 条产品图片不可用，已在图片中标注，请检查后再发送。` : ''
    exportUrl.value = URL.createObjectURL(blob)
    await nextTick()
    preview.value?.focus({ preventScroll: true })
  } catch (e) {
    if (current === generation) exportError.value = e instanceof Error ? e.message : '图片导出失败，请重试。'
  } finally {
    if (current === generation) busy.value = false
  }
}

onBeforeUnmount(close)
onDeactivated(close)
defineExpose({ open, close, busy })
</script>

<template>
  <AccessDialog
    v-if="reviews.length && !exportUrl"
    title="导出前核对每箱装量"
    dialog-class="shipment-pack-review"
    @close="close"
  >
    <p class="pack-intro">
      有 {{ reviews.length }} 项装量需要核对。选择只影响本次图片，原单保持不变。
    </p>
    <fieldset
      v-for="row in reviews"
      :key="row.item.id"
      class="pack-row"
      :disabled="busy"
    >
      <legend>第 {{ row.position }} 项 · {{ row.item.productName }}</legend>
      <div class="pack-meta">
        {{ row.item.productCode }} · {{ 'shipDate' in row.item ? row.item.shipDate : row.item.plannedShipDate }}
      </div>
      <div class="pack-comparison">
        <strong :class="{ 'amount-conflict': row.differentAmount }">{{ row.differentAmount ? '装量数值不同' : '装量单位不同' }}</strong>
        <span>箱数栏将显示 <b>{{ row.pack }}</b></span>
      </div>
      <p v-if="row.item.remark">
        备注：{{ row.item.remark }}
      </p>
      <p v-if="row.requirements">
        特殊需求：{{ row.requirements }}
      </p>
      <div class="pack-options">
        <template v-if="row.canFold">
          <label><input
            v-model="choices[row.item.id]"
            type="radio"
            :name="'pack-' + row.item.id"
            value="fold"
          >确认单位含义相同，仅在箱数栏显示装量</label>
          <label><input
            v-model="choices[row.item.id]"
            type="radio"
            :name="'pack-' + row.item.id"
            value="keep"
          >保留原文</label>
        </template>
        <label v-else><input
          v-model="choices[row.item.id]"
          type="checkbox"
          true-value="keep"
          false-value=""
        >已核对，保留原文和箱数栏装量</label>
      </div>
    </fieldset>
    <p
      v-if="exportError"
      role="alert"
      class="access-danger"
    >
      {{ exportError }}
    </p>
    <template #footer>
      <span
        v-if="remaining"
        role="status"
        class="pack-remaining"
      >还有 {{ remaining }} 项待核对</span>
      <button
        type="button"
        @click="close"
      >
        取消
      </button>
      <button
        type="button"
        class="primary-button"
        :disabled="busy || remaining > 0"
        @click="generate"
      >
        {{ busy ? '生成中…' : '生成预览' }}
      </button>
    </template>
  </AccessDialog>
  <SuccessToast
    v-else
    :message="exportError"
    tone="error"
  />
  <div
    v-if="exportUrl"
    ref="preview"
    tabindex="-1"
    class="operation-dialog"
    role="dialog"
    aria-modal="true"
    aria-label="发货图片导出预览"
    @click.self="close"
    @keydown.esc="close"
  >
    <article class="panel shipment-export-preview">
      <div class="shipment-home-actions">
        <h2>{{ previewTitle }}</h2>
        <button
          v-if="reviews.length"
          type="button"
          class="secondary-action"
          @click="clearImage"
        >
          重新核对
        </button>
        <a
          class="primary-link"
          :href="exportUrl"
          :download="exportName"
        >下载图片</a><button
          type="button"
          class="secondary-action"
          @click="close"
        >
          关闭
        </button>
      </div>
      <p
        v-if="exportWarning"
        role="alert"
      >
        {{ exportWarning }}
      </p>
      <div class="shipment-export-preview-image">
        <img
          :src="exportUrl"
          alt="发货清单导出图片，包含日期、产品图片、产品名称、发货数量、发货箱数和备注"
        >
      </div>
    </article>
  </div>
</template>

<style scoped>
.pack-intro, .pack-meta, .pack-remaining { margin:0; color:var(--muted); font-size:13px; line-height:1.5; }
.pack-row { min-width:0; margin:14px 0 0; padding:8px 12px; border:1px solid var(--line); border-radius:6px; font-size:13px; overflow-wrap:anywhere; }
.pack-row legend { max-width:100%; padding:0 4px; font-weight:700; }
.pack-comparison, .pack-options { display:flex; align-items:center; flex-wrap:wrap; gap:4px 14px; }
.pack-comparison { margin:8px 0; }
.pack-comparison strong { color:#914700; background:#fff4dc; padding:3px 6px; border-radius:4px; }
.pack-comparison .amount-conflict { color:#b42318; background:#fef0ef; }
.pack-row p { margin:4px 0; white-space:pre-wrap; line-height:1.55; }
.pack-options { margin-top:8px; border-top:1px solid var(--line); padding-top:4px; }
.pack-options label { display:flex; align-items:center; gap:6px; min-height:var(--ui-control-height); cursor:pointer; }
.pack-options input { flex:none; margin:0; width:16px; height:16px; accent-color:var(--accent); }
.pack-remaining { margin-right:auto; }
</style>
