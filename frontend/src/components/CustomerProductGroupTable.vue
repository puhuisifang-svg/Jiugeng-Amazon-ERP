<script setup lang="ts">
import { computed, ref } from 'vue'
import type { CustomerProduct, CustomerProductGroup, CustomerProductGroupItem } from '@/api/customers'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'
import ProductName from './ProductName.vue'
import RowMoreActions from './RowMoreActions.vue'

const props=defineProps<{ groups: CustomerProductGroup[]; selected: string[]; expanded: string[]; selectable: boolean; writable: boolean; deletable: boolean; busy: boolean }>()
const emit=defineEmits<{
  select: [ids: string[], checked: boolean]; expand: [id: string]; edit: [product: CustomerProduct]
  customs: [product: CustomerProduct]; labels: [product: CustomerProduct]; delete: [product: CustomerProduct]
}>()
const preview=ref<{ name: string; imageId?: string | null | undefined; imageUrl?: string | null | undefined }>()
const available=(item:CustomerProductGroupItem)=>item.sourceStatus==='ACTIVE'&&item.product.status==='ACTIVE'&&item.product.customerStatus==='ACTIVE'
const eligible=(group:CustomerProductGroup)=>group.items.filter(available).map(i=>i.product.id)
const groupIds=computed(()=>new Map(props.groups.map(g=>[g.productId,eligible(g)])))
const selectableIds=(group:CustomerProductGroup)=>groupIds.value.get(group.productId)??[]
const pageIds=computed(()=>props.groups.flatMap(selectableIds))
const checked=(ids:string[])=>ids.length>0&&ids.every(id=>props.selected.includes(id))
const partial=(ids:string[])=>!checked(ids)&&ids.some(id=>props.selected.includes(id))
const selectedCount=(group:CustomerProductGroup)=>group.items.filter(row=>props.selected.includes(row.product.id)).length
function select(ids:string[],event:Event){
  const input=event.target as HTMLInputElement, requested=input.checked
  // Keep the controlled state when the parent rejects a selection exceeding the order limit.
  input.checked=checked(ids);input.indeterminate=partial(ids)
  emit('select',ids,requested)
}
</script>

<template>
  <table class="data-table customer-product-tree">
    <colgroup><col class="tree-check-col"><col class="tree-image-col"><col class="tree-name-col"><col class="tree-price-col"><col class="tree-code-col"><col class="tree-note-col"><col class="tree-status-col"><col class="tree-actions-col"></colgroup>
    <thead>
      <tr>
        <th class="tree-check">
          <input
            v-if="selectable"
            type="checkbox"
            aria-label="全选本页可下单商品"
            :checked="checked(pageIds)"
            :indeterminate="partial(pageIds)"
            :disabled="busy || !pageIds.length"
            @change="select(pageIds,$event)"
          >
          <span class="tree-mobile-heading">{{ selectable?'全选本页可下单商品':'客户商品' }}</span>
        </th>
        <th>产品图片</th><th>品名 / 客户 SKU</th><th class="tree-price">
          供货价
        </th><th>客户产品编码</th><th>产品特殊需求</th><th>状态</th><th class="customer-actions">
          操作
        </th>
      </tr>
    </thead>
    <tbody
      v-for="group in groups"
      :key="group.productId"
    >
      <tr
        class="tree-parent"
        :class="{'is-selected': checked(selectableIds(group)), 'is-partial': partial(selectableIds(group))}"
      >
        <td class="tree-check">
          <input
            v-if="selectable"
            type="checkbox"
            :aria-label="`勾选${group.parentName}的可下单子体`"
            :checked="checked(selectableIds(group))"
            :indeterminate="partial(selectableIds(group))"
            :disabled="busy || !selectableIds(group).length"
            @change="select(selectableIds(group),$event)"
          >
        </td>
        <td
          colspan="7"
          class="tree-parent-heading"
        >
          <div class="tree-parent-bar">
            <button
              type="button"
              class="tree-toggle"
              :aria-expanded="expanded.includes(group.productId)"
              :aria-label="`${expanded.includes(group.productId)?'收起':'展开'}${group.parentName}`"
              @click="emit('expand',group.productId)"
            >
              <span
                class="tree-chevron"
                aria-hidden="true"
              >
                <svg
                  viewBox="0 0 16 16"
                  width="16"
                  height="16"
                  fill="none"
                ><path
                  d="m6 3 5 5-5 5"
                  stroke="currentColor"
                  stroke-width="1.6"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                /></svg>
              </span>
              <span class="tree-parent-tag">父体</span>
              <strong :title="group.parentName">{{ group.parentName }}</strong>
              <span class="tree-parent-count">{{ group.items.length === group.totalChildCount ? `${group.totalChildCount} 个子体` : `匹配 ${group.items.length} / ${group.totalChildCount} 个子体` }}</span>
              <span
                v-if="selectedCount(group)"
                class="tree-selected-count"
              >已选 {{ selectedCount(group) }}</span>
            </button>
            <button
              v-if="group.imageId"
              type="button"
              class="tree-parent-preview"
              :aria-label="`预览${group.parentName}`"
              title="预览父体图片"
              @click="preview={name:group.parentName,imageId:group.imageId}"
            >
              <svg
                viewBox="0 0 20 20"
                width="16"
                height="16"
                fill="none"
                stroke="currentColor"
                stroke-width="1.5"
                aria-hidden="true"
              >
                <rect
                  x="2.5"
                  y="3"
                  width="15"
                  height="14"
                  rx="2"
                />
                <circle
                  cx="7"
                  cy="7.5"
                  r="1.4"
                />
                <path d="m3 15 4-4 3 3 4-5 3 4" />
              </svg>
            </button>
          </div>
        </td>
      </tr>
      <template v-if="expanded.includes(group.productId)">
        <tr
          v-for="(row,index) in group.items"
          :key="row.product.id"
          class="tree-child"
          :class="{'is-selected':selected.includes(row.product.id),'is-last-child':index===group.items.length-1}"
        >
          <td class="tree-check">
            <input
              v-if="selectable"
              type="checkbox"
              :aria-label="`勾选${row.product.productName}`"
              :checked="selected.includes(row.product.id)"
              :disabled="busy || !available(row)"
              @change="select([row.product.id],$event)"
            >
          </td>
          <td class="tree-image">
            <button
              v-if="row.imageId || row.imageUrl"
              type="button"
              class="tree-thumbnail"
              :aria-label="`预览${row.product.productName}`"
              @click="preview={name:row.product.productName,imageId:row.imageId,imageUrl:row.imageUrl}"
            >
              <AuthenticatedCatalogImage
                :image-id="row.imageId || undefined"
                :image-url="row.imageUrl || undefined"
                :alt="row.product.productName"
              />
            </button><span
              v-else
              class="tree-thumbnail tree-empty-image"
            >暂无图片</span>
          </td>
          <td class="tree-name">
            <ProductName
              :text="row.product.productName"
              :styles="row.namePresentation?.styles"
              :highlighted="row.namePresentation?.highlighted"
            /><small class="tree-sku"><span>客户 SKU</span> {{ row.product.skuCode || '未维护' }}</small><small v-if="row.product.specification">{{ row.product.specification }}</small>
          </td>
          <td class="tree-price">
            <span
              class="tree-price-value"
              :class="{'is-unpriced': row.product.supplyPrice == null}"
              :title="row.product.supplyPrice == null ? '下单时填写单价' : undefined"
            >{{ row.product.supplyPrice == null ? '未定价' : Number(row.product.supplyPrice).toFixed(2) }}</span><small>/ {{ row.product.priceUnit }}</small>
          </td>
          <td
            class="tree-code"
            data-label="客户产品编码"
            :class="{'tree-muted':!row.product.customerProductCode}"
          >
            {{ row.product.customerProductCode || '—' }}
          </td><td
            class="business-note"
            data-label="特殊需求"
            :class="{'tree-muted':!row.product.requirements}"
          >
            {{ row.product.requirements || '—' }}
          </td>
          <td class="tree-status">
            <span
              class="business-status"
              :data-state="row.product.status"
            >{{ row.product.status==='ACTIVE'?'启用':'停用' }}</span><small
              v-if="row.sourceStatus!=='ACTIVE'"
              class="tree-unavailable"
            >{{ row.sourceStatus==='DELETED'?'源商品已删除':'源商品未启用' }}</small>
            <small
              v-if="row.product.customerStatus==='DISABLED'"
              class="tree-unavailable"
            >客户已停用</small>
          </td>
          <td class="customer-actions">
            <button
              v-if="writable"
              type="button"
              :disabled="busy"
              @click="emit('edit',row.product)"
            >
              编辑
            </button>
            <button
              type="button"
              :disabled="busy"
              @click="emit('labels',row.product)"
            >
              商品标签
            </button>
            <button
              type="button"
              :disabled="busy"
              @click="emit('customs',row.product)"
            >
              报关资料
            </button>
            <RowMoreActions
              v-if="deletable"
              :label="`${row.product.productName}更多操作`"
            >
              <button
                type="button"
                class="business-danger"
                :disabled="busy"
                @click="emit('delete',row.product)"
              >
                删除
              </button>
            </RowMoreActions>
          </td>
        </tr>
      </template>
    </tbody>
  </table>
  <ImagePreviewDialog
    v-if="preview"
    title="产品图片预览"
    :description="preview.name"
    @close="preview=undefined"
  >
    <AuthenticatedCatalogImage
      :image-id="preview.imageId || undefined"
      :image-url="preview.imageUrl || undefined"
      variant="original"
      :alt="preview.name"
    />
  </ImagePreviewDialog>
</template>

<style scoped>
.customer-product-tree { width:100%; min-width:0; table-layout:fixed; }
.tree-check-col { width:44px; }
.tree-image-col { width:126px; }
.tree-price-col { width:94px; }
.tree-code-col { width:12%; }
.tree-note-col { width:21%; }
.tree-status-col { width:86px; }
.tree-actions-col { width:212px; }
.customer-product-tree :is(th,td) { padding:10px 12px; overflow-wrap:anywhere; vertical-align:middle; }
#app .customer-product-tree .tree-check { text-align:center; padding:10px 8px; }
.tree-check input { margin:0; vertical-align:middle; cursor:pointer; accent-color:#2864c5; }
.tree-check input:disabled { cursor:not-allowed; }
#app .customer-product-tree .tree-price { text-align:right; font-variant-numeric:tabular-nums; white-space:nowrap; }
.tree-price-value { font-weight:600; color:#26374d; }
.tree-price-value.is-unpriced { font-size:12px; font-weight:400; color:#986000; }
.customer-product-tree small { display:block; margin-top:5px; color:var(--muted); font-size:12px; white-space:normal; }
.customer-product-tree .tree-parent>td { background:#f3f6fa; border-top:1px solid #d7e1ed; border-bottom-color:#e2e8f0; }
.customer-product-tree tbody+tbody .tree-parent>td { border-top:2px solid #d9e2ee; }
.customer-product-tree .tree-child>td { background:white; border-bottom-color:#edf0f5; }
.customer-product-tree .tree-child:hover>td { background:#f8faff; }
.customer-product-tree .is-selected>td,
.customer-product-tree .is-selected:hover>td { background:#edf4ff; }
.customer-product-tree .is-partial>.tree-check,
.customer-product-tree .is-selected>.tree-check { box-shadow:inset 3px 0 #7da6e5; }
.customer-product-tree .tree-parent-heading { position:static; box-shadow:none; text-align:left; }
.tree-parent-bar { display:flex; align-items:center; gap:6px; min-width:0; }
#app .customer-product-tree .tree-parent > td { padding-block:2px; background:#edf3fa; }
#app .customer-product-tree .tree-parent-heading { padding-inline:4px 10px; }
#app .customer-product-tree .tree-toggle, #app .tree-parent-preview {
  display:flex; align-items:center; justify-content:flex-start; gap:10px; min-width:0; min-height:30px;
  background:transparent; color:#365577; border:0; padding:0; cursor:pointer; white-space:nowrap;
}
.tree-toggle { flex:1; text-align:left; }
.tree-toggle strong { min-width:0; color:#284766; font-size:13px; overflow:hidden; text-overflow:ellipsis; }
#app .customer-product-tree .tree-toggle:hover strong { color:#205fb6; }
.tree-chevron { display:grid; place-items:center; flex:none; color:#567395; }
.tree-toggle[aria-expanded=true] .tree-chevron svg { transform:rotate(90deg); }
.tree-parent-count, .tree-parent-tag, .tree-selected-count { flex:none; font-size:12px; font-weight:400; color:#607995; }
.tree-selected-count { padding:1px 7px; border-radius:10px; background:#dceaff; color:#2258aa; }
#app .tree-parent-preview { padding-inline:6px; color:#597697; }
#app .tree-parent-preview:hover { color:#205fb6; background:#dfeaf9; }
.tree-image { position:relative; }
#app .customer-product-tree .tree-child>.tree-image { padding-left:36px; }
.tree-child>.tree-image::before { content:''; position:absolute; left:16px; top:0; bottom:0; border-left:1px solid #d3deeb; }
.tree-child.is-last-child>.tree-image::before { bottom:50%; }
.tree-child>.tree-image::after { content:''; position:absolute; left:16px; top:50%; width:16px; border-top:1px solid #d3deeb; }
.customer-product-tree .tree-thumbnail { display:flex; width:80px; height:80px; min-height:80px; padding:0; align-items:center; justify-content:center; border:1px solid #e1e7ef; border-radius:7px; background:white; overflow:hidden; cursor:zoom-in; }
.tree-thumbnail :deep(img) { width:100%; height:100%; object-fit:contain; }
.customer-product-tree .tree-empty-image { font-size:12px; color:#8997aa; background:#f8fafc; border-style:dashed; cursor:default; }
#app .customer-product-tree .tree-name { padding-left:12px; padding-right:10px; }
.tree-name :deep(.product-display-name) { line-height:1.6; }
.tree-code { color:#526178; }
.customer-product-tree .business-note { white-space:pre-wrap; }
#app .customer-product-tree .tree-muted { color:#96a1af; }
#app .customer-product-tree .tree-unavailable { color:#8b7351; }
#app .customer-product-tree .customer-actions { width:auto; min-width:0; white-space:nowrap; text-align:right; padding-right:12px; }
.tree-mobile-heading { display:none; }
#app .tree-name .tree-sku { color:#375881; font-variant-numeric:tabular-nums; }
.tree-sku span { color:#748198; margin-right:4px; }
#app .customer-product-tree :is(th,td).customer-actions { min-width:0; width:auto; padding-inline:6px 10px; }
#app .customer-product-tree .customer-actions > button:hover { background:#e6effe; }
#app .customer-product-tree .tree-price-value { font-size:15px; }
#app .customer-product-tree .tree-price-value.is-unpriced { font-size:12px; }
#app .customer-product-tree .tree-child > td { padding-block:8px; }
#app .customer-product-tree .tree-check input { width:16px; height:16px; }
@media(min-width:1051px) {
  .customer-product-tree :is(th,td).customer-actions { position:sticky; right:0; z-index:1; border-left:1px solid #e8edf4; }
  .customer-product-tree th.customer-actions { z-index:3; background:#f6f8fb; }
}
@media(max-width:1050px) {
  #app .customer-product-tree { display:block; min-width:0; width:100%; }
  .customer-product-tree colgroup, .customer-product-tree thead th:not(.tree-check) { display:none; }
  .customer-product-tree :is(thead,tbody), .tree-mobile-heading { display:block; }
  #app .customer-product-tree thead { position:sticky; top:0; z-index:4; background:#f7f9fc; }
  #app .customer-product-tree thead tr { display:block; }
  #app .customer-product-tree thead .tree-check { display:flex; align-items:center; gap:10px; padding:4px 10px; height:34px; }
  #app .customer-product-tree tbody tr { display:grid; grid-template-columns:32px 118px minmax(0,1fr) auto; padding:8px; align-items:center; border-bottom:1px solid var(--line); }
  #app .customer-product-tree tbody tr > td { display:block; min-width:0; padding:3px 4px; border:0; box-shadow:none; background:transparent; text-align:left; }
  #app .customer-product-tree tbody tr > .tree-check { padding:0; grid-area:1/1; text-align:center; }
  .customer-product-tree .tree-parent { background:#f3f6fa; }
  .customer-product-tree tbody tr:is(.is-selected,.is-partial) { box-shadow:inset 3px 0 #80a7e1; background:#edf4ff; }
  #app .customer-product-tree tbody tr.tree-parent { padding-block:1px; background:#edf3fa; }
  #app .customer-product-tree .tree-parent-heading { grid-column:2/-1; padding-block:0; }
  #app .customer-product-tree .tree-parent > td { background:transparent; }
  #app .customer-product-tree .tree-image { grid-area:1/2; }
  #app .customer-product-tree .tree-child > .tree-image { padding-left:28px; }
  .tree-child>.tree-image::before, .tree-child>.tree-image::after { left:8px; }
  #app .customer-product-tree .tree-name { grid-column:3/-1; padding:4px; }
  #app .customer-product-tree .tree-price { grid-area:2/2; text-align:left; }
  #app .customer-product-tree .tree-price small { display:inline; padding-left:4px; }
  .tree-code { grid-area:2/3/3/-1; }
  .business-note { grid-area:3/2/4/-1; }
  .tree-status { grid-area:4/2/5/4; }
  #app .customer-product-tree tbody .customer-actions { grid-area:4/4; position:static; padding:0; width:auto; min-width:0; }
  .tree-child [data-label]::before { content:attr(data-label); font-size:12px; color:#76849b; margin-right:7px; }
}
@media(max-width:580px) {
  #app .customer-product-tree tbody tr { grid-template-columns:25px 110px minmax(0,1fr); padding:7px 5px; }
  #app .customer-product-tree .tree-toggle { gap:5px; }
  #app .customer-product-tree .tree-parent-heading { padding-inline:2px; }
  .tree-parent-bar { gap:0; }
  #app .tree-parent-preview { padding-inline:3px; }
  .tree-selected-count { padding-inline:3px; }
  #app .customer-product-tree .tree-child>.tree-image { padding-left:27px; }
  #app .customer-product-tree tbody .customer-actions { grid-area:4/3/5/-1; justify-self:end; }
  .tree-status { grid-area:4/2; }
  #app .customer-product-tree tbody .customer-actions > button { padding-inline:4px; font-size:12px; }
}
</style>
