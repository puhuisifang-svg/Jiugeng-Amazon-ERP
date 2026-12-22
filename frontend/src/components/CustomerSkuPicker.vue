<script setup lang="ts">
import ProductParentFilter from './ProductParentFilter.vue'
import { computed, onMounted, ref } from 'vue'
import { domainApi, type SkuListItemDto } from '@/api/domain'
import AccessDialog from './AccessDialog.vue'
import ListPagination from './ListPagination.vue'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
const props = withDefaults(defineProps<{ selectedId?: string; activeOnly?: boolean; showCodes?: boolean; multiple?:boolean; existingIds?:string[] }>(), { activeOnly: true, selectedId: '', showCodes: false, multiple:false, existingIds:()=>[] })
const emit = defineEmits<{ close: []; select: [sku: SkuListItemDto]; confirm:[skus:SkuListItemDto[]] }>()
const query = ref(''), applied = ref(''), page = ref(1), size = ref(20), total = ref(0)
const rows = ref<SkuListItemDto[]>([]), chosen = ref<SkuListItemDto>(), loading = ref(false), error = ref('')
const parent=ref(''), selected=ref<SkuListItemDto[]>([])
const selectedIds=computed(()=>new Set(selected.value.map(row=>row.variant.id)))
const existingIdsSet=computed(()=>new Set(props.existingIds))
function alreadyAdded(row:SkuListItemDto){return !!row.variant.id && existingIdsSet.value.has(row.variant.id)}
const availableRows=computed(()=>rows.value.filter(row=>row.variant.id && !alreadyAdded(row)))
const pageSelected=computed(()=>availableRows.value.length>0 && availableRows.value.every(row=>selectedIds.value.has(row.variant.id)))
function togglePage(){
  if(pageSelected.value){
    const ids=new Set(availableRows.value.map(row=>row.variant.id))
    selected.value=selected.value.filter(row=>!ids.has(row.variant.id))
  }else{
    selected.value.push(...availableRows.value.filter(row=>!selectedIds.value.has(row.variant.id)))
  }
}
function clickRow(event:MouseEvent,row:SkuListItemDto){
  if(!props.multiple || alreadyAdded(row) || !row.variant.id || (event.target as Element).closest('button,input,a'))return
  toggle(row,!selectedIds.value.has(row.variant.id))
}
function toggle(row:SkuListItemDto, checked:boolean){if(!props.multiple){chosen.value=row;return}selected.value=selected.value.filter(v=>v.variant.id!==row.variant.id);if(checked)selected.value.push(row)}
function confirm(){if(props.multiple)emit('confirm',selected.value);else if(chosen.value)emit('select',chosen.value)}
let sequence = 0
async function load() {
  const request = ++sequence; loading.value = true; error.value = ''; rows.value = []
  try {
    const result = await domainApi.skus({ q: applied.value, productId:parent.value, exact: false, ...(props.activeOnly ? { status: 'ACTIVE' as const, productStatus: 'ACTIVE' as const } : {}), page: page.value - 1, size: size.value })
    if (request !== sequence) return
    rows.value = result.items; total.value = result.totalCount
    if (!chosen.value) chosen.value = rows.value.find(item => item.variant.id === props.selectedId)
  } catch (e) { if (request === sequence) { error.value = e instanceof Error ? e.message : 'SKU 加载失败'; total.value = 0 } }
  finally { if (request === sequence) loading.value = false }
}
function search() { applied.value = query.value.trim(); page.value = 1; void load() }
function resetFilters(){query.value='';parent.value='';search()}
onMounted(load)
</script>
<template>
  <AccessDialog
    title="选择产品 SKU"
    wide
    :dialog-class="multiple?'customer-sku-picker business-dialog business-picker product-multi-picker':'customer-sku-picker business-dialog business-picker'"
    @close="emit('close')"
  >
    <form
      class="sku-picker-filter"
      @submit.prevent="search"
    >
      <ProductParentFilter
        v-model="parent"
        @update:model-value="page=1;load()"
      />
      <label>关键词<input
        v-model="query"
        type="search"
        maxlength="128"
        :placeholder="showCodes ? 'SKU 编码、产品名称' : '产品名称'"
        aria-label="筛选 SKU"
      ></label><button
        type="submit"
        class="primary-button"
        :disabled="loading"
      >
        搜索
      </button>
      <button
        v-if="multiple"
        type="button"
        class="filter-reset-button"
        :disabled="loading"
        @click="resetFilters"
      >
        重置
      </button>
    </form>
    <div
      v-if="multiple"
      class="picker-batch-controls"
    >
      <button
        type="button"
        :disabled="loading || !availableRows.length"
        @click="togglePage"
      >
        {{ pageSelected?'取消本页选择':'全选本页' }}
      </button>
      <button
        type="button"
        :disabled="!selected.length"
        @click="selected=[]"
      >
        清空已选
      </button>
      <span>{{ activeOnly?'仅显示启用商品，':'' }}可跨页勾选</span>
    </div>
    <p
      v-else
      class="access-muted"
    >
      {{ activeOnly ? '仅展示启用的产品及 SKU，' : '' }}一次选择一个 SKU。
    </p>
    <p
      v-if="error"
      role="alert"
    >
      {{ error }} <button
        type="button"
        @click="load"
      >
        重试
      </button>
    </p>
    <p
      v-else-if="loading"
      role="status"
    >
      正在加载 SKU…
    </p>
    <div
      v-else
      class="sku-picker-table"
    >
      <table class="data-table">
        <thead><tr><th>选择</th><th>图片</th><th>{{ showCodes ? 'SKU 名称 / 编码' : 'SKU 名称' }}</th><th>所属父体</th></tr></thead><tbody>
          <tr
            v-for="row in rows"
            :key="row.variant.id"
            :class="{ selected: multiple ? selectedIds.has(row.variant.id) : chosen?.variant.id === row.variant.id, existing: multiple && alreadyAdded(row) }"
            @click="clickRow($event,row)"
          >
            <td>
              <input
                :type="multiple ? 'checkbox' : 'radio'"
                name="customer-sku"
                :checked="multiple ? selectedIds.has(row.variant.id)||alreadyAdded(row) : chosen?.variant.id === row.variant.id"
                :disabled="multiple && (alreadyAdded(row) || !row.variant.id)"
                :aria-label="`选择 ${showCodes ? row.variant.skuCode : row.variant.variantName}`"
                @change="toggle(row,($event.target as HTMLInputElement).checked)"
              >
            </td><td>
              <AuthenticatedCatalogImage
                v-if="row.variant.imageAssetId || !row.variant.imageUrl"
                :image-id="row.variant.imageAssetId"
                :alt="row.variant.variantName"
              /><AuthenticatedCatalogImage
                v-else
                class="catalog-image"
                :image-url="row.variant.imageUrl"
                :alt="row.variant.variantName"
              />
            </td><td>
              {{ row.variant.variantName }}<span
                v-if="multiple && alreadyAdded(row)"
                class="existing-badge"
              >已添加</span><small v-if="showCodes">{{ row.variant.skuCode }}</small>
            </td><td>{{ row.productName }}<small v-if="showCodes">{{ row.productCode }}</small></td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="4">
              没有符合条件的 SKU
            </td>
          </tr>
        </tbody>
      </table>
    </div>
    <template #pagination>
      <ListPagination
        :page="page"
        :page-size="size"
        :total="total"
        :disabled="loading"
        @update:page="page = $event; load()"
        @update:page-size="size = $event"
      /><div class="sku-picker-footer ui-dialog-actions">
        <span>{{ multiple ? `已选 ${selected.length} 项` : chosen ? `已选：${showCodes ? chosen.variant.skuCode : chosen.variant.variantName}` : '尚未选择 SKU' }}</span><button
          type="button"
          @click="emit('close')"
        >
          取消
        </button><button
          class="primary-button"
          type="button"
          :disabled="(multiple ? !selected.length : !chosen) || loading || !!error"
          @click="confirm"
        >
          确认选择
        </button>
      </div>
    </template>
  </AccessDialog>
</template>
<style scoped>
.sku-picker-filter{display:flex;align-items:center;gap:10px;flex-wrap:wrap}.sku-picker-filter label{display:flex;align-items:center;gap:8px;font-size:13px;min-width:0}.sku-picker-filter input{width:280px;max-width:100%;min-width:0;height:32px;border:1px solid var(--line);border-radius:4px;padding:0 10px;font-size:13px}.sku-picker-table{overflow:auto}.sku-picker-table table{width:100%;min-width:600px}.sku-picker-table small{display:block;color:var(--muted);font-size:12px;margin-top:5px}.sku-picker-table .selected{background:#edf5ff}.sku-picker-table input{width:16px;height:16px;accent-color:var(--accent)}.sku-picker-table .catalog-image{object-fit:contain}.sku-picker-footer{display:flex;align-items:center;gap:10px;padding:10px 14px;width:100%}.sku-picker-footer span{margin-right:auto;font-size:13px;overflow-wrap:anywhere}
</style>

<style scoped>
:global(#app .product-multi-picker > .access-dialog-body) {
  display:flex; flex-direction:column; gap:10px; padding:12px 16px 0; overflow:hidden;
}
.product-multi-picker .sku-picker-filter { flex:none; gap:8px 12px; }
.product-multi-picker .sku-picker-filter label { flex:1 1 200px; white-space:nowrap; }
.product-multi-picker .sku-picker-filter :deep(.product-parent-filter) { flex:1 1 240px; }
#app .product-multi-picker .sku-picker-filter :deep(.single-select-trigger), .product-multi-picker .sku-picker-filter input { flex:1; min-width:0; width:0; max-width:none; }
#app .product-multi-picker .sku-picker-filter .primary-button { min-height:32px; padding:4px 16px; border:1px solid #2864c5; background:#2864c5; color:white; }
#app .product-multi-picker .filter-reset-button { background:none; border:0; color:#53667d; }
.picker-batch-controls { display:flex; align-items:center; gap:10px; font-size:12px; color:#64748b; flex:none; }
.picker-batch-controls span { margin-left:auto; }
#app .picker-batch-controls button { font-size:13px; background:none; padding:2px 4px; border:0; color:#2864c5; min-height:28px; }
.product-multi-picker .sku-picker-table { flex:1; min-height:0; overflow:auto; overscroll-behavior:contain; }
#app .product-multi-picker .sku-picker-table table { width:100%; min-width:0; table-layout:fixed; border-spacing:0; border-collapse:separate; }
#app .product-multi-picker .sku-picker-table th { position:sticky; top:0; background:#f3f6fb; z-index:1; }
#app .product-multi-picker .sku-picker-table :is(th,td) { padding:7px 10px; vertical-align:middle; overflow-wrap:anywhere; }
#app .product-multi-picker .sku-picker-table td:nth-child(n+3) { white-space:normal; }
#app .product-multi-picker .sku-picker-table :is(th,td):first-child { width:60px; text-align:center; }
#app .product-multi-picker .sku-picker-table :is(th,td):nth-child(2) { width:88px; text-align:center; }
.product-multi-picker tbody tr:not(.existing) { cursor:pointer; }
.product-multi-picker tbody tr:not(.existing):hover td { background:#f6f9ff; }
#app .product-multi-picker tbody .selected td { background:#edf5ff; }
.product-multi-picker .sku-picker-table input { margin:0; vertical-align:middle; }
.product-multi-picker .existing-badge { display:inline-block; color:#5f708a; background:#edf1f6; padding:1px 6px; font-size:12px; border-radius:4px; margin-left:8px; }
.product-multi-picker .sku-picker-table td:nth-child(2) :deep(:is(img,.catalog-image,.catalog-image-placeholder)) { width:56px; height:56px; object-fit:contain; }
#app .product-multi-picker .sku-picker-footer { box-sizing:border-box; flex-wrap:wrap; }
@media(max-width:720px) {
  :global(#app .product-multi-picker > .access-dialog-body) { padding:10px 10px 0; gap:6px; }
  .product-multi-picker .sku-picker-filter { gap:6px; }
  .product-multi-picker .sku-picker-filter :deep(.product-parent-filter) { flex-basis:100%; }
  .product-multi-picker .sku-picker-filter label { flex-basis:140px; }
  .picker-batch-controls { gap:4px; flex-wrap:wrap; }
  .product-multi-picker .sku-picker-table :is(table,tbody) { display:block; }
  .product-multi-picker .sku-picker-table thead { position:absolute; width:1px; height:1px; clip-path:inset(50%); overflow:hidden; }
  #app .product-multi-picker .sku-picker-table tbody tr { display:grid; grid-template-columns:28px 62px minmax(0,1fr); align-items:center; padding:7px 2px; gap:2px 4px; border-bottom:1px solid var(--line); }
  #app .product-multi-picker .sku-picker-table tbody tr td { min-width:0; width:auto; padding:0; border:0; background:transparent; }
  .product-multi-picker .sku-picker-table td:nth-child(-n+2) { grid-row:1/3; }
  #app .product-multi-picker .sku-picker-table tbody tr td:first-child { width:28px; }
  #app .product-multi-picker .sku-picker-table tbody tr td:nth-child(2) { width:62px; }
  .product-multi-picker .sku-picker-table td:nth-child(3) { align-self:end; }
  .product-multi-picker .sku-picker-table td:nth-child(4) { align-self:start; color:#64748b; font-size:12px; }
  .product-multi-picker .sku-picker-table td[colspan] { grid-column:1/-1; }
}
@media(max-height:480px){
  :global(#app .product-multi-picker > .access-dialog-body) { display:block; overflow:auto; }
  .product-multi-picker .sku-picker-table { overflow:visible; }
}
</style>
