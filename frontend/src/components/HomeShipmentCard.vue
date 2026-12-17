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
  </article>
</template>
<style scoped>
.home-shipment-card{position:relative;box-sizing:border-box;min-width:0;min-height:var(--shipment-row-height,108px);display:grid;grid-template-columns:18px 52px minmax(0,1fr) minmax(0,1fr) auto;grid-template-areas:'select image name remark counts' 'select image date date date' 'select files files files files';column-gap:8px;row-gap:4px;padding:9px 10px;background:#fff;border-bottom:1px solid var(--line);align-content:center}
.home-shipment-card.is-selected{background:#f4f8ff}
.shipment-card-select{grid-area:select;align-self:center;justify-self:start;margin:0;width:14px;height:14px}
.shipment-card-image{grid-area:image;width:52px;height:52px;align-self:center;display:flex;align-items:center;justify-content:center;background:#f7f9fc;border:1px solid #edf0f5;border-radius:5px;overflow:hidden;font-size:11px;color:var(--muted);text-align:center}
.shipment-card-image :deep(.image-button),.shipment-card-image :deep(.catalog-image){width:100%;height:100%;max-width:none;max-height:none;object-fit:contain}.shipment-card-image :deep(img){width:100%;height:100%;object-fit:contain}
.shipment-card-name{grid-area:name;min-width:0;overflow-wrap:anywhere;font-size:13px;font-weight:600;line-height:18px}
.shipment-card-customer{display:flex;flex-wrap:wrap;gap:2px 12px;margin-top:3px;font-size:11px;font-weight:400;color:#64748b;line-height:16px}
.shipment-card-counts{grid-area:counts;display:grid;grid-template-columns:repeat(2,minmax(0,max-content));gap:14px;align-self:center;min-width:0}
.home-shipment-card:not(.home-shipment-card--fba) .shipment-card-counts {
  grid-template-columns: 80px 78px;
  gap: 0;
  align-self: start;
}
.home-shipment-card:not(.home-shipment-card--fba) .shipment-card-metric--quantity { padding-right: 8px; }
.shipment-card-box-total { max-width: 100%; }
.shipment-card-box-total strong { min-width: 0; }
.shipment-card-metric{min-width:0;display:flex;flex-direction:column;gap:2px}.shipment-card-metric+.shipment-card-metric{padding-left:12px;border-left:1px solid #e5ebf2}
.shipment-card-metric-label{color:#7a879b;font-size:11px;font-weight:400;line-height:15px}
.shipment-card-metric-value{display:flex;align-items:baseline;gap:4px;flex-wrap:wrap;line-height:25px;min-width:0}
.shipment-card-metric-value strong{font-size:22px;font-weight:750;color:#182b49;font-variant-numeric:tabular-nums;letter-spacing:-.3px;overflow-wrap:anywhere}
.shipment-card-metric--quantity strong{color:#245fb1}.shipment-card-metric-value>span{font-size:11px;color:#64748b}
.shipment-card-box-total{display:inline-flex;align-items:baseline;gap:4px}.shipment-card-pack-size{max-width:100%;margin-left:2px;font-size:11px;color:#64748b;line-height:16px;overflow-wrap:anywhere}
.shipment-card-remark{grid-area:remark;min-width:0;margin:0;color:#356087;font-size:12px;line-height:18px;overflow-wrap:anywhere}
.shipment-card-remark > span { display:block; white-space:pre-wrap; }
.home-shipment-card:not(.home-shipment-card--fba) .shipment-card-remark{align-self:center}
.shipment-card-dates{display:contents}
.shipment-card-deadline{grid-area:date;display:flex;gap:4px 10px;flex-wrap:wrap;align-items:center;font-size:11px;line-height:16px;color:var(--muted)}
.home-shipment-card:not(.home-shipment-card--fba) .shipment-card-deadline{min-height:var(--ui-control-height,32px)}
.shipment-card-latest{color:#b42318;font-weight:700}.shipment-card-deadline .is-late{color:#a76513}.shipment-card-documents{grid-area:files}
/* Foreign shipments share one full-width frame per parent. The lane may be
   half the desktop viewport or the entire mobile viewport. */
.home-shipment-card--fba {
  grid-template-columns: 16px 56px minmax(0,1fr) 204px;
  grid-template-areas: 'select image name counts' 'select image date counts' 'select remark remark remark' 'select files files files';
  align-content: start; column-gap: 12px; row-gap: 0; padding: 11px 14px 9px; min-height: 0;
  border-bottom: 1px solid #e5ebf1;
}
.home-shipment-card--fba.home-shipment-card--pending {
  grid-template-columns: 56px minmax(0,1fr) 96px 96px;
  grid-template-areas: 'image name counts counts' 'image date counts counts' 'remark remark remark remark' 'files files files action';
}
.home-shipment-card--fba:first-child { border-radius: 6px 6px 0 0; }
.home-shipment-card--fba:last-child { border-bottom: 0; border-radius: 0 0 6px 6px; }
.home-shipment-card--fba:only-child { border-radius: 6px; }
.home-shipment-card--fba .shipment-card-select { align-self: start; margin-top: 21px; width: 16px; height: 16px; accent-color: var(--accent); }
.home-shipment-card--fba .shipment-card-image { box-sizing: border-box; width: 56px; height: 56px; align-self: start; border-color: #e5ebf1; background: #fafbfd; }
.home-shipment-card--fba .shipment-card-name { align-self: start; min-width: 0; font-size: 14px; line-height: 21px; }
.shipment-card-meta { display: flex; flex-wrap: wrap; gap: 2px 14px; margin-top: 3px; font-size: 12px; font-weight: 400; line-height: 18px; color: #6a7b92; }
.shipment-card-meta > span { display: flex; align-items: baseline; gap: 5px; min-width: 0; }
.shipment-card-meta > span > :first-child { flex: none; }
.shipment-card-label strong, .shipment-card-logistics span + span { min-width: 0; color: #36506d; overflow-wrap: anywhere; }
.shipment-card-label strong { font-weight: 600; font-variant-numeric: tabular-nums; }
.shipment-card-label.is-missing strong { color: #a76513; }
.home-shipment-card--fba .shipment-card-counts { grid-template-columns: 90px minmax(0,1fr); align-self: start; gap: 0; }
.home-shipment-card--fba .shipment-card-metric--quantity { padding-right: 8px; }
.home-shipment-card--fba .shipment-card-metric-label { color: #667892; font-size: 12px; line-height: 16px; }
.home-shipment-card--fba .shipment-card-metric-value { gap: 1px 4px; }
.home-shipment-card--fba .shipment-card-metric-value strong { font-size: 21px; line-height: 25px; font-weight: 700; }
.home-shipment-card--fba .shipment-card-pack-size { margin: 0; line-height: 16px; }
.home-shipment-card--fba .shipment-card-remark { margin-top: 6px; padding-left: 9px; border-left: 2px solid #bfd3ed; color: #355578; }
.home-shipment-card--fba .shipment-card-deadline {
  display: contents; color: #64748b; line-height: 18px; font-size: 12px; font-variant-numeric: tabular-nums;
}
.home-shipment-card--fba .shipment-card-dates { grid-area: date; display: flex; align-items: center; flex-wrap: wrap; gap: 2px 12px; margin-top: 3px; }
.home-shipment-card--fba .home-transfer-button { grid-area: action; align-self: center; margin-top: 6px; }
.home-shipment-card--fba .shipment-card-dates > span, .home-shipment-card--fba .shipment-card-latest { white-space: nowrap; }
.home-shipment-card--fba .shipment-card-latest { font-weight: 600; }
.home-shipment-card--fba .shipment-card-documents { margin-top: 6px; align-self: center; grid-template-columns: repeat(2, minmax(0,1fr)); gap: 3px 12px; }
.home-shipment-card--fba .shipment-card-documents.shipment-documents--has-manual { grid-template-columns: repeat(3, minmax(0,1fr)); }
.home-shipment-card--fba .shipment-card-documents :deep(.shipment-document-group) { display: grid; grid-template-columns: 40px minmax(0,1fr); gap: 4px; align-items: baseline; }
.home-shipment-card--fba .shipment-card-documents :deep(.shipment-document-kind) { color: #60748c; }
.home-shipment-card--fba .shipment-card-documents :deep(.muted) { color: #7a879a; }
@container shipment-family (max-width: 530px) {
  .home-shipment-card--fba {
    grid-template-columns: 16px 48px minmax(0,1fr);
    grid-template-areas: 'select image name' 'select counts counts' 'select remark remark' 'select date date' 'select files files';
    column-gap: 9px; padding: 10px;
  }
  .home-shipment-card--fba.home-shipment-card--pending {
    grid-template-columns: 48px minmax(0,1fr);
    grid-template-areas: 'image name' 'counts counts' 'remark remark' 'date date' 'files files';
  }
  .home-shipment-card--fba .shipment-card-select { margin-top: 16px; }
  .home-shipment-card--fba .shipment-card-image { width: 48px; height: 48px; }
  .home-shipment-card--fba .shipment-card-counts { margin-top: 8px; grid-template-columns: minmax(0, 2fr) minmax(0, 3fr); }
  .home-shipment-card--fba .shipment-card-metric-value strong { font-size: 20px; }
  .home-shipment-card--fba .shipment-card-deadline { display: flex; gap: 2px 8px; margin-top: 6px; }
  .home-shipment-card--fba .shipment-card-dates { display: contents; }
  .home-shipment-card--fba .home-transfer-button { margin-top: 0; }
  .home-shipment-card--fba.home-shipment-card--pending .shipment-card-deadline { display: grid; grid-template-columns: minmax(0,1fr) auto; }
  .home-shipment-card--fba .shipment-card-dates > :is(span,strong) { grid-column: 1; }
  .home-shipment-card--fba .home-transfer-button { grid-area: 1 / 2 / span 3 / 3; }
  .home-shipment-card--fba .shipment-card-documents.shipment-documents--has-manual { grid-template-columns: repeat(2,minmax(0,1fr)); }
  .home-shipment-card--fba .shipment-card-documents :deep(.shipment-manual-group) { grid-column: 1 / -1; }
}
@container shipment-family (max-width: 265px) {
  .home-shipment-card--fba.home-shipment-card--pending .shipment-card-deadline { display: flex; }
  .home-shipment-card--fba .home-transfer-button { margin-left: 0; }
  .home-shipment-card--fba .shipment-card-documents,
  .home-shipment-card--fba .shipment-card-documents.shipment-documents--has-manual { grid-template-columns: minmax(0, 1fr); }
}
.home-transfer-button{display:inline-flex;align-items:center;justify-content:center;gap:5px;box-sizing:border-box;margin-left:auto;min-height:var(--ui-control-height,32px);padding:3px 8px;border:1px solid #21834a;border-radius:4px;background:#21834a;color:#fff;font-size:12px;line-height:18px;white-space:nowrap;cursor:pointer}
.home-transfer-button svg{width:16px;height:16px;flex:none;fill:none;stroke:currentColor;stroke-width:1.7;stroke-linecap:round;stroke-linejoin:round}.home-transfer-button:hover:not(:disabled){background:#196c3b}.home-transfer-button:focus-visible{outline:2px solid #21834a;outline-offset:2px}.home-transfer-button:disabled{opacity:.55;cursor:not-allowed}
@media(max-width:1100px){.home-shipment-card:not(.home-shipment-card--fba){grid-template-columns:18px 52px minmax(0,1fr) auto;grid-template-areas:'select image name counts' 'select image remark counts' 'select image date date' 'select files files files'}}
@media(max-width:900px) and (min-width:601px),(max-width:420px){.home-shipment-card:not(.home-shipment-card--fba){grid-template-columns:16px 52px minmax(0,1fr);grid-template-areas:'select image name' 'select image counts' 'select remark remark' 'select date date' 'select files files'}.home-shipment-card:not(.home-shipment-card--fba) .shipment-card-counts{justify-content:start}}
</style>
