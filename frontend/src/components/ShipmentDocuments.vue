<script setup lang="ts">
import type { ProductDetailDto } from '@/api/domain'
import ShipmentFiles from './ShipmentFiles.vue'
import ShipmentManuals from './ShipmentManuals.vue'
defineProps<{
  shipmentId: string
  scope: 'today-shipments' | 'pending-shipments'
  product: ProductDetailDto | undefined
  variantId?: string | null | undefined
  editable?: boolean
  productError?: string
}>()
</script>
<template>
  <div class="shipment-documents">
    <div class="shipment-document-group">
      <span class="shipment-document-kind">商品标签</span>
      <ShipmentFiles
        :shipment-id="shipmentId"
        :scope="scope"
        kind="LABEL"
        :editable="editable"
      />
    </div>
    <div class="shipment-document-group">
      <span class="shipment-document-kind">外箱标签</span>
      <ShipmentFiles
        :shipment-id="shipmentId"
        :scope="scope"
        kind="CARTON_LABEL"
        :editable="editable"
      />
    </div>
    <div class="shipment-document-group">
      <span class="shipment-document-kind">说明书</span>
      <ShipmentManuals
        v-if="product"
        :product="product"
        :variant-id="variantId"
      />
      <span
        v-else
        class="shipment-document-unavailable"
      >{{ productError || '加载中…' }}</span>
    </div>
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
