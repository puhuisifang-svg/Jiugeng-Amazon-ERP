<script setup lang="ts">
import { computed } from 'vue'
import type { ProductDetailDto } from '@/api/domain'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { beijingDate } from '@/utils/dateTime'
import { shipmentUnit } from '@/ui/shipmentUnits'
import { separateRequirements } from '@/ui/shipmentRemark'
import ShipmentRemark from './ShipmentRemark.vue'
import ProductName from './ProductName.vue'
import ShipmentProductImage from './ShipmentProductImage.vue'
import ShipmentDocuments from './ShipmentDocuments.vue'
const props = defineProps<{ product?: ProductDetailDto | null | undefined; item: TodayShipment | PendingShipment; scope: 'today-shipments' | 'pending-shipments'; selected: boolean; disabled: boolean; canTransfer?: boolean }>()
const emit = defineEmits<{ select: [id: string]; transfer: [item: PendingShipment] }>()
const error = computed(() => props.product === null)
function requestTransfer() {
  if (props.scope === 'pending-shipments' && props.canTransfer && !props.disabled && 'plannedShipDate' in props.item && props.item.status === 'PENDING' && props.item.variantId && props.item.customerProduct) emit('transfer', props.item)
}
const foreign = computed(() => props.item.shipmentType === 'FBA')
const requirements = computed(() => separateRequirements(props.item))
const plannedDate = computed(() => 'shipDate' in props.item ? props.item.shipDate : props.item.plannedShipDate)
const logistics = computed(() => props.item.fba?.details ?? props.item.fba?.batch.details)
</script>
<template>
  <article
    class="home-shipment-card"
    :class="{ 'home-shipment-card--fba': foreign, 'home-shipment-card--pending': scope === 'pending-shipments', 'is-selected': selected }"
  >
    <input
      v-if="scope === 'today-shipments'"
      class="shipment-card-select"
      type="checkbox"
      name="today-dispatch"
      :aria-label="`选择发货：${item.productName}`"
      :checked="selected"
      :disabled="disabled || !item.variantId || !item.customerProduct"
      @change="emit('select',item.id)"
    >
    <div class="shipment-card-image">
      <ShipmentProductImage
        v-if="product"
        :product-id="item.productId"
        :variant-id="item.variantId"
        :product="product"
        :alt="item.productName"
      /><span v-else>{{ error ? '图片不可用' : '加载中…' }}</span>
    </div>
    <div class="shipment-card-name">
      <ProductName
        :text="item.productName"
        :styles="item.namePresentation?.styles"
        :highlighted="item.namePresentation?.highlighted"
      />
      <div
        v-if="foreign"
        class="shipment-card-meta"
      >
        <span
          class="shipment-card-label"
          :class="{ 'is-missing': !item.fba?.labelCode }"
        ><span>标签编码</span><strong>{{ item.fba?.labelCode || '待填写' }}</strong></span>
        <span
          v-if="logistics?.merchant"
          class="shipment-card-logistics"
        ><span>店铺</span><span>{{ logistics.merchant }}</span></span>
      </div>
      <div
        v-else
        class="shipment-card-customer"
      >
        <span>客户：{{ item.customerProduct?.customerName || '未绑定' }}</span>
        <span>客户编码：{{ item.customerProduct?.customerProductCode || '—' }}</span>
      </div>
    </div>
    <div class="shipment-card-counts">
      <div class="shipment-card-metric shipment-card-metric--quantity">
        <span class="shipment-card-metric-label">数量</span>
        <div class="shipment-card-metric-value">
          <strong>{{ item.quantity.toLocaleString('zh-CN') }}</strong> <span>{{ shipmentUnit(item.quantityUnit) }}</span>
        </div>
      </div>
      <div class="shipment-card-metric">
        <span class="shipment-card-metric-label">箱数</span>
        <div class="shipment-card-metric-value">
          <span class="shipment-card-box-total"><strong>{{ item.boxCount }}</strong> <span>箱</span></span>
          <small
            v-if="foreign"
            class="shipment-card-pack-size"
          >{{ item.fba?.unitsPerBox == null ? '（每箱装量待填写）' : `（每箱 ${item.fba.unitsPerBox} ${shipmentUnit(item.quantityUnit)}）` }}</small>
        </div>
      </div>
    </div>
    <p class="shipment-card-remark">
      <span>备注：<ShipmentRemark
        :text="item.remark"
        :format="item.remarkFormat"
      /></span><span v-if="requirements">特殊需求：{{ requirements }}</span>
    </p>
    <div class="shipment-card-bottom">
      <div class="shipment-card-deadline">
        <div class="shipment-card-dates">
          <span class="shipment-card-planned">{{ scope === 'pending-shipments' ? '计划' : '发货' }} {{ plannedDate }}</span><strong class="shipment-card-latest">最晚 {{ beijingDate(item.latestShipAt) }}</strong><span
            v-if="Date.now() > new Date(item.latestShipAt).getTime()"
            class="is-late"
          >已超时</span>
        </div>
        <button
          v-if="scope === 'pending-shipments' && canTransfer"
          type="button"
          class="home-transfer-button"
          :disabled="disabled || item.status !== 'PENDING' || !item.variantId || !item.customerProduct"
          :title="!item.variantId || !item.customerProduct ? '请先在待发货管理中补选客户商品' : '转入今天的发货安排'"
          @click="requestTransfer"
        >
          <svg
            viewBox="0 0 24 24"
            aria-hidden="true"
            focusable="false"
          >
            <path d="M3 6h11v11H3zM14 10h4l3 4v3h-7" />
            <circle
              cx="7"
              cy="18"
              r="2"
            />
            <circle
              cx="18"
              cy="18"
              r="2"
            />
          </svg>
          <span>今日发货</span>
        </button>
      </div>
      <ShipmentDocuments
        :key="`${item.id}:${item.variantId}:${item.customerProduct?.id}`"
        compact
        class="shipment-card-documents"
        :shipment-id="item.id"
        :scope="scope"
        :product="product ?? undefined"
        :variant-id="item.variantId"
        :product-error="error ? '无法读取说明书' : ''"
      />
    </div>
  </article>
</template>
<style scoped>
.home-shipment-card {
  --photo: 60px;
  --counts: 184px;
  display: grid;
  grid-template-columns: 16px var(--photo) minmax(0, 1fr) var(--counts);
  grid-template-areas: 'select image name counts' 'select image remark counts' 'select bottom bottom bottom';
  grid-template-rows: auto 1fr auto;
  align-items: start;
  gap: 4px 11px;
  min-width: 0;
  padding: 11px 14px;
  border-bottom: 1px solid #e8ebf3;
  background: white;
  color: var(--ink);
  scroll-margin-block: 48px 8px;
}
.home-shipment-card--pending {
  grid-template-columns: var(--photo) minmax(0, 1fr) var(--counts);
  grid-template-areas: 'image name counts' 'image remark counts' 'bottom bottom bottom';
}
.home-shipment-card:hover { background: #fafbff; }
.home-shipment-card.is-selected {
  background: color-mix(in srgb, var(--lane-tone) 5%, white);
  box-shadow: inset 3px 0 var(--lane-tone);
}
.home-shipment-card.is-located { outline: 2px solid #e3a046; outline-offset: -2px; }
.shipment-card-select {
  grid-area: select;
  width: 16px;
  height: 16px;
  min-height: 0;
  margin: calc(var(--photo) / 2 - 8px) 0 0;
  accent-color: var(--lane-tone);
  cursor: pointer;
}
.shipment-card-select:disabled { cursor: not-allowed; }
.shipment-card-image {
  grid-area: image;
  display: flex;
  align-items: center;
  justify-content: center;
  width: var(--photo);
  height: var(--photo);
  box-sizing: border-box;
  overflow: hidden;
  border-radius: 10px;
  background: #f6f7fb;
  border: 1px solid #e7ebf1;
  font-size: 11px;
  color: var(--muted);
  text-align: center;
}
.shipment-card-image :deep(.image-button), .shipment-card-image :deep(.catalog-image), .shipment-card-image :deep(img) {
  width: 100%; height: 100%; max-width: none; object-fit: contain;
}
.shipment-card-name {
  grid-area: name;
  min-width: 0;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  overflow-wrap: anywhere;
}
.shipment-card-customer, .shipment-card-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 2px 12px;
  margin-top: 3px;
  color: #616e87;
  font-size: 12px;
  font-weight: 400;
  line-height: 17px;
}
.shipment-card-meta > span { display: flex; align-items: baseline; gap: 5px; min-width: 0; }
.shipment-card-meta > span > :first-child { flex: none; }
.shipment-card-label strong, .shipment-card-logistics span + span { min-width: 0; color: #36506d; overflow-wrap: anywhere; }
.shipment-card-label strong { font-weight: 600; font-variant-numeric: tabular-nums; }
.shipment-card-label.is-missing strong { color: #a76513; }
.shipment-card-counts {
  grid-area: counts;
  display: grid;
  grid-template-columns: 48% 52%;
  min-width: 0;
  font-variant-numeric: tabular-nums;
}
.shipment-card-metric { min-width: 0; }
.shipment-card-metric + .shipment-card-metric { padding-left: 12px; border-left: 1px solid #e3e6f1; }
.shipment-card-metric--quantity { padding-right: 6px; }
.shipment-card-metric-label { display: block; font-size: 11px; color: #68748c; line-height: 16px; }
.shipment-card-metric-value, .shipment-card-box-total {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 0 4px;
  min-width: 0;
  color: #64748b;
  font-size: 12px;
  line-height: 24px;
}
.shipment-card-metric-value strong {
  color: #1c2947;
  font-size: 20px;
  line-height: 24px;
  font-weight: 700;
  letter-spacing: -.3px;
  overflow-wrap: anywhere;
}
.shipment-card-metric--quantity strong { color: var(--home-accent, #5d48cb); }
.shipment-card-pack-size { flex-basis: 100%; margin-left: -6px; font-size: 11px; line-height: 16px; overflow-wrap: anywhere; }
.shipment-card-remark {
  grid-area: remark;
  min-width: 0;
  margin: 0;
  color: #375779;
  font-size: 12px;
  line-height: 18px;
  overflow-wrap: anywhere;
}
.shipment-card-remark > span { display: block; white-space: pre-wrap; }
.shipment-card-bottom {
  grid-area: bottom;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  grid-template-areas: 'dates action' 'files action';
  align-items: center;
  gap: 2px 10px;
  min-width: 0;
  margin-top: 2px;
}
.shipment-card-deadline { display: contents; }
.shipment-card-dates {
  grid-area: dates;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 2px 10px;
  color: #62718a;
  font-size: 12px;
  line-height: 18px;
  font-variant-numeric: tabular-nums;
}
.shipment-card-dates > * { white-space: nowrap; }
.shipment-card-latest { color: #b42318; font-weight: 700; }
.shipment-card-dates .is-late { padding: 0 5px; border-radius: 4px; background: #fff1df; color: #975109; }
.shipment-card-documents { grid-area: files; min-width: 0; }
.shipment-card-documents :deep(.shipment-document-group) {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 5px;
  align-items: baseline;
}
.shipment-card-documents :deep(.shipment-document-kind) { color: #596c82; }
.shipment-card-documents :deep(.shipment-files) { overflow-wrap: anywhere; }
.home-transfer-button {
  grid-area: action;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  justify-self: end;
  gap: 5px;
  min-height: var(--ui-control-height, 32px);
  padding: 4px 10px;
  border: 1px solid #dedafc;
  border-radius: 7px;
  background: #efedff;
  color: var(--home-accent, #5d48cb);
  font-size: 12px;
  line-height: 18px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
}
.home-transfer-button svg { width: 16px; height: 16px; flex: none; fill: none; stroke: currentColor; stroke-width: 1.7; stroke-linecap: round; stroke-linejoin: round; }
.home-transfer-button:hover:not(:disabled) { color: #fff; background: var(--home-accent, #5d48cb); }
.home-transfer-button:focus-visible { outline: 2px solid var(--home-accent, #5d48cb); outline-offset: 2px; }
.home-transfer-button:disabled { opacity: .55; cursor: not-allowed; }
@container shipment-lane (max-width: 550px) {
  .home-shipment-card {
    --photo: 56px;
    --counts: 158px;
    column-gap: 8px;
    padding: 10px;
    grid-template-areas: 'select image name counts' 'select remark remark remark' 'select bottom bottom bottom';
  }
  .home-shipment-card--pending { grid-template-areas: 'image name counts' 'remark remark remark' 'bottom bottom bottom'; }
  .shipment-card-metric + .shipment-card-metric { padding-left: 8px; }
  .shipment-card-metric-value strong { font-size: 18px; }
  .shipment-card-bottom { grid-template-areas: 'dates action' 'files files'; }
  .shipment-card-customer, .shipment-card-meta { font-size: 11px; gap: 1px 8px; }
}
@container shipment-lane (max-width: 420px) {
  .home-shipment-card {
    grid-template-columns: 16px var(--photo) minmax(0, 1fr);
    grid-template-areas: 'select image name' 'select image counts' 'select remark remark' 'select bottom bottom';
    grid-template-rows: auto;
  }
  .home-shipment-card--pending {
    grid-template-columns: var(--photo) minmax(0, 1fr);
    grid-template-areas: 'image name' 'image counts' 'remark remark' 'bottom bottom';
  }
  .shipment-card-counts { grid-template-columns: minmax(0, 42%) minmax(0, 58%); }
  .shipment-card-documents.shipment-documents--has-manual { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .shipment-card-documents :deep(.shipment-manual-group) { grid-column: 1 / -1; }
  .shipment-card-dates { font-size: 11px; gap: 2px 7px; }
  .shipment-card-bottom { column-gap: 5px; }
}
@container shipment-lane (max-width: 300px) {
  .shipment-card-bottom { grid-template-columns: minmax(0, 1fr); grid-template-areas: 'dates' 'action' 'files'; }
  .shipment-card-documents, .shipment-card-documents.shipment-documents--has-manual { grid-template-columns: minmax(0, 1fr); }
}
</style>
