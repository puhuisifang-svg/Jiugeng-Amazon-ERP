<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { ProductDetailDto } from '@/api/domain'
import ShipmentFiles from './ShipmentFiles.vue'
import ShipmentManuals from './ShipmentManuals.vue'
const props = defineProps<{
  shipmentId: string
  scope: 'today-shipments' | 'pending-shipments'
  product: ProductDetailDto | undefined
  variantId?: string | null | undefined
  editable?: boolean
  compact?: boolean
  productError?: string
}>()
const manualState = ref<'loading' | 'available' | 'empty' | 'error'>('loading')
const showManual = computed(() => !props.compact || manualState.value === 'available')
watch(() => [props.product, props.variantId], () => { manualState.value = 'loading' }, { flush: 'sync' })
</script>
<template>
  <div
    class="shipment-documents"
    :class="{ 'shipment-documents--compact': compact, 'shipment-documents--has-manual': showManual }"
  >
    <div class="shipment-document-group">
      <span class="shipment-document-kind">{{ compact ? '商品标' : '商品标签' }}</span>
      <ShipmentFiles
        :shipment-id="shipmentId"
        :scope="scope"
        kind="LABEL"
        :editable="editable"
      />
    </div>
    <div class="shipment-document-group">
      <span class="shipment-document-kind">{{ compact ? '外箱标' : '外箱标签' }}</span>
      <ShipmentFiles
        :shipment-id="shipmentId"
        :scope="scope"
        kind="CARTON_LABEL"
        :editable="editable"
      />
    </div>
    <div
      v-show="showManual"
      class="shipment-document-group shipment-manual-group"
    >
      <span
        v-if="showManual"
        class="shipment-document-kind"
      >说明书</span>
      <ShipmentManuals
        v-if="product"
        :product="product"
        :variant-id="variantId"
        @state="manualState = $event"
      />
      <span
        v-else
        class="shipment-document-unavailable"
      >{{ productError || '加载中…' }}</span>
    </div>
    <p
      v-if="compact && (manualState === 'error' || productError)"
      class="shipment-manual-error"
      role="alert"
    >
      商品文件读取失败，请刷新重试。
    </p>
  </div>
</template>
<style scoped>
.shipment-documents{width:280px;max-width:100%;min-width:230px;display:grid;gap:6px;font-size:12px}
.shipment-document-group{display:grid;grid-template-columns:56px minmax(0,1fr);align-items:start;gap:8px}
.shipment-document-kind{color:var(--muted);line-height:28px;white-space:nowrap}
.shipment-documents :deep(.shipment-files){min-width:0;max-width:none;gap:4px}
.shipment-documents :deep(.shipment-file-link){display:block;width:100%;max-width:100%;min-height:28px;padding:3px 5px;border:0;border-radius:4px;background:transparent;color:#21834a;font-weight:700;font-size:13px;text-align:left;white-space:normal;overflow-wrap:anywhere;line-height:20px;cursor:pointer}
.shipment-documents :deep(.shipment-file-link:hover){background:#eef8f1;text-decoration:underline}
.shipment-documents :deep(.muted),.shipment-document-unavailable{line-height:28px;color:var(--muted);font-size:12px}
</style>

<style scoped>
.shipment-documents--compact{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:4px 8px;min-width:0;width:100%;font-size:11px}.shipment-documents--compact.shipment-documents--has-manual{grid-template-columns:repeat(3,minmax(0,1fr))}.shipment-manual-error{grid-column:1 / -1;margin:0;color:#b42318;font-size:11px;line-height:16px}.shipment-documents--compact .shipment-document-group{display:flex;gap:4px;min-width:0;flex-wrap:wrap;align-items:baseline}.shipment-documents--compact .shipment-document-kind{line-height:20px;font-size:11px}.shipment-documents--compact :deep(.shipment-files){flex:1 1 40px;min-width:0;font-size:11px;display:block}.shipment-documents--compact :deep(.muted),.shipment-documents--compact .shipment-document-unavailable{font-size:11px;line-height:20px}.shipment-documents--compact :deep(.shipment-file-link){font-size:11px;line-height:16px;min-height:28px;padding:3px 0;overflow-wrap:anywhere;white-space:normal}.shipment-documents--compact :deep(.muted){white-space:nowrap}.shipment-documents--compact :deep(.shipment-file-error){font-size:11px;margin:0}
</style>
