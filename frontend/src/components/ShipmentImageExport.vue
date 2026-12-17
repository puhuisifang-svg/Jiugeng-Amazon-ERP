<script setup lang="ts">
import { nextTick, onBeforeUnmount, onDeactivated, ref } from 'vue'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { createShipmentImage, type ShipmentImageTitle } from '@/ui/shipmentExport'
import SuccessToast from './SuccessToast.vue'

const busy = ref(false)
const exportUrl = ref(''), exportName = ref(''), exportWarning = ref(''), exportError = ref('')
const previewTitle = ref('')
const preview = ref<HTMLElement>()
let generation = 0
let trigger: HTMLElement | null = null

function close() {
  generation++
  busy.value = false
  exportError.value = ''
  if (exportUrl.value) {
    URL.revokeObjectURL(exportUrl.value)
    exportUrl.value = ''
    trigger?.focus({ preventScroll: true })
  }
  trigger = null
}

async function open(rows: (PendingShipment | TodayShipment)[], title: ShipmentImageTitle, businessDate?: string) {
  if (busy.value || !rows.length) return
  close()
  const current = generation
  trigger = document.activeElement instanceof HTMLElement ? document.activeElement : null
  busy.value = true
  const items = rows.map(row => ({ ...row }))
  const dates = businessDate ? [businessDate] : [...new Set(items.map(row => 'shipDate' in row ? row.shipDate : row.plannedShipDate))].sort()
  const date = dates.length === 1 ? dates[0]! : `${dates[0]} 至 ${dates.at(-1)}`
  try {
    const { blob, missingImages } = await createShipmentImage(items, date, title)
    if (current !== generation) return
    const name = (items[0]!.shipmentType === 'FBA' ? '国外' : '') + title + '清单'
    previewTitle.value = businessDate ? '发货清单图片' : name + '图片'
    exportName.value = name + '_' + date.replace(' 至 ', '_至_') + '.png'
    exportWarning.value = missingImages ? `${missingImages} 条产品图片不可用，已在图片中标注；请检查后再发送。` : ''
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
  <SuccessToast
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
        <h2>{{ previewTitle }}</h2><a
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
