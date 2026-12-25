<script setup lang="ts">
import '@/styles/productManagement.css'
import { productRow, useProductCustomerCounts, useProductSplit, type ProductPosition } from '@/composables/useProductSplit'
import ProductUiState from '@/components/ProductUiState.vue'
import ProductRestoreDialog from '@/components/ProductRestoreDialog.vue'
import ProductInventoryDialog from '@/components/ProductInventoryDialog.vue'
import { productManagementApi } from '@/api/productManagement'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import { beijingDateTime } from '@/utils/dateTime'


import { vSingleSelect } from '@/directives/singleSelect'
import { catalogApi } from '@/api/catalog'
import ProductName from '@/components/ProductName.vue'
import ListPagination from '@/components/ListPagination.vue'
import RowMoreActions from '@/components/RowMoreActions.vue'
import CatalogDeleteDialog from '@/components/CatalogDeleteDialog.vue'
import SuccessToast from "@/components/SuccessToast.vue"
import TableViewport from "@/components/TableViewport.vue"
import { computed, onMounted, onBeforeUnmount, nextTick, reactive, ref, toRaw, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'

import { ApiError } from '@/api/client'
import { domainApi, type BatchVariantPatchInput, type ProductDetailDto, type ProductInput, type ProductVariantDto, type SkuListItemDto, type VariantStatus } from '@/api/domain'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import ParentProductDetailDialog from '@/components/ParentProductDetailDialog.vue'
import SkuDetailDialog from '@/components/SkuDetailDialog.vue'
import ProductForm from '@/components/ProductForm.vue'
import ProductEditDialog from '@/components/ProductEditDialog.vue'
import ProductLibrary from '@/components/development/ProductLibrary.vue'
import AssetIcon from '@/components/development/AssetIcon.vue'
import ProductSiblingNav from '@/components/ProductSiblingNav.vue'
import SyntheticNotice from '@/components/SyntheticNotice.vue'
import { runtimeConfig } from '@/config/runtime'
import { session } from '@/state/session'

const parentDetailId = ref<string>()
const imageDownloading = ref(false)
const imageDownloadError = ref('')
async function downloadPreviewImage() {
  if (!imagePreview.value || imageDownloading.value) return
  imageDownloading.value = true; imageDownloadError.value = ''
  try { await catalogApi.downloadImage(imagePreview.value) }
  catch (exception) { imageDownloadError.value = exception instanceof Error ? exception.message : '图片下载失败，请重试。' }
  finally { imageDownloading.value = false }
}
const imagePreview = ref<{ imageAssetId?: string | undefined; imageUrl?: string | undefined; variantName: string } | null>(null)
watch(imagePreview, () => { imageDownloadError.value = '' })
type ColumnKey = 'customers' | 'image' | 'sku' | 'status' | 'dimensions' | 'weight' | 'supplier' | 'material' | 'updated' | 'stock'
const columns: Array<{ key: ColumnKey; label: string }> = [
  { key: 'image', label: '图片' }, { key: 'sku', label: '品名' },
  { key: 'status', label: '状态' }, { key: 'dimensions', label: '规格' },
  { key: 'customers', label: '关联客户' }, { key: 'weight', label: '包装重量' }, { key: 'supplier', label: '供应商' }, { key: 'material', label: '辅料' }, { key: 'updated', label: '更新时间' }, { key: 'stock', label: '库存数（件）' },
]
const formal = runtimeConfig.authMode === 'password'
const canViewCustomers = computed(() => formal && session.canAccess(['products.write', 'customers.read']))
function allowedColumn(key: ColumnKey) {
  if (key === 'customers') return canViewCustomers.value
  return key !== 'supplier' || session.canAccess(['suppliers.read'])
}
const defaultColumns = (['image', 'sku', 'status', 'stock', 'dimensions', 'weight', 'customers'] satisfies ColumnKey[]).filter(allowedColumn)
const storageKey = computed(() => `jiugeng.product-management.columns.v2.${session.user.value?.id ?? 'current'}`)
function orderedColumns(keys: ColumnKey[]): ColumnKey[] {
  return [...(keys.includes('image') ? ['image' as const] : []), 'sku', ...keys.filter(key => key !== 'image' && key !== 'sku')]
}
function restoredColumns(): ColumnKey[] {
  try {
    const values = JSON.parse(localStorage.getItem(storageKey.value) ?? '[]') as ColumnKey[]
    const valid = Array.isArray(values) ? [...new Set(values.filter(key => columns.some(column => column.key === key)))] : []
    return valid.length ? orderedColumns(valid) : defaultColumns
  } catch { return defaultColumns }
}

const compact = ref(false)
const searchInput = ref<HTMLInputElement>()
const childScrolled = ref(false)
function onChildScroll(event: Event) {
  childScrolled.value = (event.currentTarget as HTMLElement).scrollTop > 80
}
function childTop() {
  const list = childPanel.value?.querySelector<HTMLElement>('.table-viewport')
  if (list) { list.scrollTop = 0; list.focus({ preventScroll: true }) }
}
function focusSearch(event: KeyboardEvent) {
  if (event.key !== '/' || event.defaultPrevented || event.isComposing || event.metaKey || event.ctrlKey || event.altKey) return
  if (event.target instanceof HTMLElement && (event.target.isContentEditable || event.target.closest('input,textarea,select,[role="textbox"]'))) return
  if (libraryDirty.value || document.querySelector('dialog[open], [aria-modal="true"], .operation-dialog')) return
  if (toolsCollapsed.value && searchInput.value?.closest('.product-ui')?.getClientRects().length) {
    event.preventDefault()
    toolsCollapsed.value = false
    void nextTick(() => searchInput.value?.select())
    return
  }
  if (!searchInput.value?.getClientRects().length) return
  event.preventDefault()
  searchInput.value.select()
}
const showDeleted = ref(false)
const inventoryTarget = ref<{ id: string; name: string; parentName: string }>()
const stockBalances = ref<Record<string, number>>({})
const matchingVariantIds = ref<string[]>([]), serverSkuCount = ref(0)
const moreFilters = ref(false)
let restoringView = true
const focusAfterSave = ref<string>(), focusParentAfterSave = ref<string>()
const stateKey = `jiugeng.products.view.${session.user.value?.id ?? 'current'}`
function readViewState() { try { return JSON.parse(sessionStorage.getItem(stateKey) ?? 'null') } catch { return null } }
const savedView = readViewState()
function saveViewState() {
  try {
    sessionStorage.setItem(stateKey, JSON.stringify({
      filters: { ...filters }, page: page.value, size: size.value, position: snapshot(),
      compact: compact.value, moreFilters: moreFilters.value, beforeSearch,
    }))
  } catch { /* Preference storage is optional. */ }
}
function skuStock(id?: string) { return formal ? stockBalances.value[id ?? ''] ?? 0 : undefined }
function parentStock(product: ProductDetailDto) { return formal ? product.variants.reduce((sum,v)=>sum+BigInt(skuStock(v.id) ?? 0),0n).toString() : undefined }
function missingFields(variant: ProductVariantDto) {
  return [!variant.imageAssetId && !variant.imageUrl ? '图片' : '', [variant.itemLengthCm,variant.itemWidthCm,variant.itemHeightCm].some(v=>v==null) ? '规格' : '', variant.packageWeightGrams == null ? '重量' : '', !variant.suppliers.length ? '供应商' : '', !variant.materials.length ? '辅料' : ''].filter(Boolean)
}
const rows = ref<SkuListItemDto[]>([]); const products = ref<ProductDetailDto[]>([])
const total = ref(0); const page = ref(0); const size = ref(20); const loading = ref(true); const saving = ref(false)
const error = ref(''); const success = ref(''); const selected = ref<string[]>([])
const loadError = ref('')
const deleteTarget = ref<{ product: ProductDetailDto; variant?: ProductVariantDto }>()
const deleteError = ref(''), deleting = ref(false)
const deleteBlockedReason = computed(() => {
  const target = deleteTarget.value
  if (!target || target.variant) return ''
  const count = Math.max(target.product.skuCount ?? 0, target.product.variants.length)
  return count > 0 ? `该父体下还有 ${count} 个子体，请先删除全部子体后再删除父体（停用子体也需删除）。` : ''
})
function requestDelete(product: ProductDetailDto, variant?: ProductVariantDto) {
  deleteError.value = ''; deleteTarget.value = variant ? { product, variant } : { product }
}
async function confirmDelete() {
  if (deleting.value || !deleteTarget.value || deleteBlockedReason.value) return
  const { product, variant } = deleteTarget.value; deleting.value = true; deleteError.value = ''
  try {
    if (variant?.id) await domainApi.deleteSku(product.id, variant.id, product.version, variant.version ?? 0)
    else await domainApi.deleteProduct(product.id, product.version)
    deleteTarget.value = undefined; selected.value = []; page.value = 0
    success.value = variant ? 'SKU 及对应客户商品已逻辑删除，历史单据保留。' : '父体已删除。'
    await load()
  } catch (e) { deleteError.value = apiMessage(e, '删除失败，请重试。') }
  finally { deleting.value = false }
}
const appliedFilters = ref({ field: 'KEYWORD', q: '', exact: false, status: '', productStatus: '', productType: '', stock: '', missing: '', hasImage: '', hasSupplier: '', hasMaterial: '', sort: 'updatedAt', direction: 'desc' })
const createForm = ref<InstanceType<typeof ProductForm>>()
function closeCreate() { if (!saving.value) createForm.value?.requestClose() }
const showCreate = ref(false); const showColumns = ref(false); const showBatch = ref(false); const showDetail = ref(false); const showEdit = ref(false); const showExport = ref(false)
const showAddSku = ref(false); const addSkuProductId = ref('')
const showBatchSearch = ref(false); const batchSearchText = ref('')
const exportScope = ref<'FILTERED' | 'SELECTED'>('FILTERED')
const detailRow = ref<SkuListItemDto | null>(null); const editProduct = ref<ProductDetailDto | null>(null); const focusVariantId = ref<string>()
const visibleColumns = ref<ColumnKey[]>(restoredColumns())
const columnDraft = ref<ColumnKey[]>([...visibleColumns.value])
const columnSearch = ref(''); const filteredColumns = computed(() => columns.filter(column => column.label.includes(columnSearch.value.trim()) && allowedColumn(column.key)))
const filters = reactive({ field: 'KEYWORD', q: '', exact: false, status: '', productStatus: '', productType: '', stock: '', missing: '', hasImage: '', hasSupplier: '', hasMaterial: '', sort: 'updatedAt', direction: 'desc' })

const filterNames: Record<string, string> = { q: '关键词', productStatus: '产品状态', status: '子体状态', stock: '库存', missing: '资料缺项', hasImage: '图片', hasSupplier: '供应商', hasMaterial: '辅料', productType: '类型', field: '搜索范围', exact: '匹配方式' }
function filterValue(key: string, value: string | boolean) {
  if (key === 'q' || key === 'productType') return String(value)
  if (key === 'exact') return '精确匹配'
  if (key === 'hasImage') return value === 'true' ? '有图片' : '无图片'
  if (key === 'hasSupplier' || key === 'hasMaterial') return value === 'true' ? '已关联' : '未关联'
  return ({ ACTIVE: '启用', DRAFT: '待定', DISABLED: '停用', POSITIVE: '有库存', ZERO: '零库存', UNINITIALIZED: '未建账', image: '缺图片', dimensions: '缺规格', weight: '缺重量', supplier: '缺供应商', NAME: '子体名称', PRODUCT_NAME: '父体名称', SKU: '历史子体编码', PRODUCT_CODE: '历史父体编码' } as Record<string,string>)[String(value)] ?? String(value)
}
const activeFilterChips = computed(() => Object.entries(appliedFilters.value).filter(([key,value]) => filterNames[key] && value && !(key === 'field' && value === 'KEYWORD')).map(([key,value]) => ({ key, label: `${filterNames[key]}：${filterValue(key,value)}` })))
const advancedFilterCount = computed(() => activeFilterChips.value.filter(item => !['q','productStatus','stock'].includes(item.key)).length)
function removeFilter(key: string) {
  if (key === 'exact') filters.exact = false
  else if (key === 'field') filters.field = 'KEYWORD'
  else if (key in filters) Object.assign(filters, { [key]: '' })
}
const missingFieldKeys = { 图片: 'image', 规格: 'dimensions', 重量: 'weight', 供应商: 'supplier', 辅料: 'material' } as const
function fillMissing(row: SkuListItemDto, label: string) { void openEdit(row, missingFieldKeys[label as keyof typeof missingFieldKeys]) }
function openInventory(row: SkuListItemDto) {
  if (formal && row.variant.id && session.canAccess(['inventory.read'])) inventoryTarget.value = { id: row.variant.id, name: row.variant.variantName, parentName: row.productName }
}
function stockNumber(value: number | string | undefined) { return value == null ? '—' : BigInt(value).toLocaleString('zh-CN') }

const batch = reactive({ statusSelected: false, status: 'ACTIVE' as VariantStatus, itemDimensionsSelected: false, itemDimensionsMode: 'SET' as 'SET' | 'CLEAR', itemLengthCm: undefined as number | undefined, itemWidthCm: undefined as number | undefined, itemHeightCm: undefined as number | undefined, packageDimensionsSelected: false, packageDimensionsMode: 'SET' as 'SET' | 'CLEAR', packageLengthCm: undefined as number | undefined, packageWidthCm: undefined as number | undefined, packageHeightCm: undefined as number | undefined, packageWeightSelected: false, packageWeightMode: 'SET' as 'SET' | 'CLEAR', packageWeightGrams: undefined as number | undefined })
const writable = computed(() => session.canAccess(['products.write']))
const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))
const allSelected = computed(() => pageRows.value.length > 0 && pageRows.value.every(row => selected.value.includes(row.variant.id ?? '')))
const selectedRows = computed(() => rows.value.filter(row => selected.value.includes(row.variant.id ?? '')))
const selectedProducts = computed(() => products.value.filter(product => selectedRows.value.some(row => row.productId === product.id)))
function openAddSku() {
  if (!selectedProducts.value.length) return
  addSkuProductId.value = selectedProducts.value.length === 1 ? selectedProducts.value[0]!.id : ''
  error.value = ''; showAddSku.value = true
}
function hasColumn(key: ColumnKey) { return visibleColumns.value.includes(key) && allowedColumn(key) }
function labelStatus(status: string) { return status === 'ACTIVE' ? '启用' : status === 'DRAFT' ? '待定' : '停用' }
function dimensionLabel(variant: ProductVariantDto) {
  const item = [variant.itemLengthCm, variant.itemWidthCm, variant.itemHeightCm]
  const pack = [variant.packageLengthCm, variant.packageWidthCm, variant.packageHeightCm]
  if (item.every(value => value != null)) return `产品 ${item.join('×')} cm`
  if (pack.every(value => value != null)) return `包装 ${pack.join('×')} cm`
  return variant.itemDimensions || variant.packageDimensions || variant.specification || '—'
}
function toInput(product: ProductDetailDto): ProductInput {
  return { imageAssetId: product.imageAssetId, productCode: product.productCode, productName: product.productName, productType: product.productType, description: product.description, status: product.status, version: product.version, variants: product.variants.map(variant => ({ id: variant.id, customs: variant.customs, skuCode: variant.skuCode, variantName: variant.variantName, nameHighlighted: variant.nameHighlighted, nameStyles: variant.nameStyles, itemDimensions: variant.itemDimensions, packageDimensions: variant.packageDimensions, itemLengthCm: variant.itemLengthCm, itemWidthCm: variant.itemWidthCm, itemHeightCm: variant.itemHeightCm, packageLengthCm: variant.packageLengthCm, packageWidthCm: variant.packageWidthCm, packageHeightCm: variant.packageHeightCm, packageWeightGrams: variant.packageWeightGrams, status: variant.status, imageAssetId: variant.imageAssetId, imageUrl: variant.imageUrl, version: variant.version, suppliers: structuredClone(toRaw(variant.suppliers)), materials: structuredClone(toRaw(variant.materials)) })) }
}
function apiMessage(exception: unknown, fallback: string) { return exception instanceof ApiError || exception instanceof Error ? exception.message : fallback }
let loadSequence = 0
const displayedColumns = computed(() => orderedColumns(visibleColumns.value).filter(key => hasColumn(key)))
const groups = computed(() => {
  if (formal) {
    const ids = new Set(matchingVariantIds.value)
    return products.value.map(product => ({
      product, children: product.variants.filter(v => ids.has(v.id ?? '')).map(variant => productRow(product, variant)),
    }))
  }
  const f = appliedFilters.value
  const needles = f.q.trim().toLocaleUpperCase().split(/\r?\n/).filter(Boolean)
  const matches = (product: ProductDetailDto, variant?: ProductVariantDto) => {
    if (f.productType && product.productType !== f.productType) return false
    if (f.stock === 'POSITIVE' && (skuStock(variant?.id) ?? 0) <= 0) return false
    if (f.stock === 'ZERO' && (skuStock(variant?.id) ?? 0) !== 0) return false
    if (f.stock === 'UNINITIALIZED' && variant?.id && variant.id in stockBalances.value) return false
    if (f.productStatus && product.status !== f.productStatus) return false
    if (f.status && variant?.status !== f.status) return false
    if (f.hasImage && Boolean(variant?.imageAssetId || variant?.imageUrl) !== (f.hasImage === 'true')) return false
    if (f.hasSupplier && Boolean(variant?.suppliers.length) !== (f.hasSupplier === 'true')) return false
    if (f.missing && (!variant || !missingFields(variant).includes(({ image: '图片', supplier: '供应商', dimensions: '规格', weight: '重量' } as Record<string, string>)[f.missing] ?? ''))) return false
    if (f.hasMaterial && Boolean(variant?.materials.length) !== (f.hasMaterial === 'true')) return false
    const value = ({ KEYWORD: [product.productCode, product.productName, variant?.skuCode, variant?.variantName, variant?.specification, variant?.itemDimensions, variant?.packageDimensions, variant ? dimensionLabel(variant) : '', [variant?.packageLengthCm, variant?.packageWidthCm, variant?.packageHeightCm].filter(value => value != null).join('×')].filter(Boolean).join(' '), SKU: variant?.skuCode, NAME: variant?.variantName, PRODUCT_CODE: product.productCode, PRODUCT_NAME: product.productName } as Record<string, string | undefined>)[f.field]?.toLocaleUpperCase() ?? ''
    return !needles.length || needles.some(needle => f.exact ? value === needle : value.includes(needle))
  }
  return products.value.map(product => ({
    product,
    children: product.variants.filter(variant => matches(product, variant)).map(variant => productRow(product, variant)),
  })).filter(group => group.children.length || (!group.product.variants.length && matches(group.product)))
    .sort((a, b) => {
      const first = f.sort === 'sku' ? a.product.productName : a.product.updatedAt ?? ''
      const second = f.sort === 'sku' ? b.product.productName : b.product.updatedAt ?? ''
      return first.localeCompare(second) * (f.direction === 'asc' ? 1 : -1)
    })
})
const pageGroups = computed(() => formal ? groups.value : groups.value.slice(page.value * size.value, (page.value + 1) * size.value))
const pageRows = computed(() => pageGroups.value.flatMap(group => group.children))
const matchingSkuCount = computed(() => formal ? serverSkuCount.value : groups.value.reduce((sum, group) => sum + group.children.length, 0))
const {
  parentList, parentOffscreen, childPanel, activeGroup, currentRows, matchedIds, partial, showAll, snapshot,
  resetPosition, capture, restore, restoreChildren, chooseParent, locateParent, revealVariant, parentKey, toggleScope,
} = useProductSplit(pageGroups)
const activeProduct = computed(() => activeGroup.value?.product)
const toolsCollapsed=ref(false)
const libraryOpen=ref(false),librarySku=ref(''),libraryDirty=ref(false)
const libraryPanel=ref<InstanceType<typeof ProductLibrary>>()
const mountedLibrary=ref('')
function showLibrary(sku=librarySku.value){
  if(libraryDirty.value||libraryOpen.value||!activeProduct.value)return
  capture()
  librarySku.value=sku
  mountedLibrary.value=activeProduct.value.id
  libraryOpen.value=true
  void nextTick(()=>libraryPanel.value?.revealSku())
}
async function showChildren(){
  if(!libraryOpen.value)return
  if(libraryDirty.value){
    if(!await libraryPanel.value?.leave())return
    mountedLibrary.value=''
    libraryDirty.value=false
  }
  libraryOpen.value=false
  await nextTick()
  restoreChildren()
  childScrolled.value=(childPanel.value?.querySelector('.table-viewport')?.scrollTop??0)>80
}
function changeCover(sku:string,assetId:string){
 const variant=activeProduct.value?.variants.find(v=>v.id===sku)
 if(variant)variant.imageAssetId=assetId
}
watch(()=>activeProduct.value?.id,(id)=>{
  librarySku.value=''
  mountedLibrary.value=libraryOpen.value&&id?id:''
})
const { counts: customerCounts, failed: customersFailed, retry: retryCustomers } = useProductCustomerCounts(
  () => !loading.value && hasColumn('customers') ? activeProduct.value : undefined,
)
const selectedIds = computed(() => new Set(selected.value))
function groupSelected(children: SkuListItemDto[]) {
  return children.length > 0 && children.every(row => selectedIds.value.has(row.variant.id ?? ''))
}
function partSelected(children: SkuListItemDto[]) {
  return children.some(row => selectedIds.value.has(row.variant.id ?? '')) && !groupSelected(children)
}
const specSort = ref(0)
const displayRows = computed(() => {
  if (!specSort.value) return currentRows.value
  return [...currentRows.value].sort((a, b) => specSort.value *
    dimensionLabel(a.variant).localeCompare(dimensionLabel(b.variant), 'zh-CN', { numeric: true }))
})
async function sortSpecifications() {
  specSort.value = specSort.value === 1 ? -1 : specSort.value === -1 ? 0 : 1
  await nextTick()
  const list = childPanel.value?.querySelector('.table-viewport')
  if (list) list.scrollTop = 0
}
function toggleGroup(children: SkuListItemDto[]) {
  const ids = children.flatMap(row => row.variant.id ? [row.variant.id] : [])
  selected.value = ids.every(id => selected.value.includes(id)) ? selected.value.filter(id => !ids.includes(id)) : [...new Set([...selected.value, ...ids])]
}
async function editParent(product: ProductDetailDto) {
  editFocusField.value = undefined
  error.value = ''; saving.value = true
  try { editProduct.value = await domainApi.product(product.id); focusVariantId.value = undefined; showEdit.value = true }
  catch (exception) { error.value = apiMessage(exception, '产品加载失败。') }
  finally { saving.value = false }
}
function load() { return loadPage(true) }
async function loadPage(keepPosition: boolean) {
  const sequence = ++loadSequence
  const request = { ...filters }
  if (keepPosition) capture()
  childScrolled.value = false
  loading.value = true; loadError.value = ''; error.value = ''
  try {
    const result = formal ? await productManagementApi.page({ ...request, page: page.value, size: size.value, ...(focusParentAfterSave.value ? { focusProductId: focusParentAfterSave.value } : {}) }) : await domainApi.products()
    if (sequence !== loadSequence) return
    products.value = result.items
    appliedFilters.value = request
    if ('matchingVariantIds' in result) {
      matchingVariantIds.value = result.matchingVariantIds; serverSkuCount.value = result.matchingSkuCount
      stockBalances.value = Object.fromEntries(result.balances.map(b=>[b.variantId,b.quantity]))
      total.value = result.totalCount; page.value = result.page
    } else { total.value = groups.value.length; page.value = Math.min(page.value, totalPages.value - 1) }
    rows.value = groups.value.flatMap(group => group.children)
    selected.value = selected.value.filter(id => rows.value.some(row => row.variant.id === id))
  } catch (exception) { if (sequence === loadSequence) loadError.value = apiMessage(exception, '产品数据加载失败。') }
  finally {
    if (sequence === loadSequence) {
      const parent = focusParentAfterSave.value, variant = focusAfterSave.value
      focusAfterSave.value = undefined; focusParentAfterSave.value = undefined
      loading.value = false
      if (!loadError.value) {
        await restore(parent, variant)
        if (sequence === loadSequence && variant && !matchedIds.value.has(variant)) {
          success.value += ' 保存的子体不符合当前筛选条件，可重置筛选查看。'
        }
      }
    }
  }
}
let beforeSearch: { page: number; position: ProductPosition } | undefined = savedView?.beforeSearch
let searchTimer: ReturnType<typeof setTimeout> | undefined
function refreshListing(position?: ProductPosition) {
  resetPosition(position)
  selected.value = []
  if (formal) { void loadPage(false); return }
  appliedFilters.value = { ...filters }
  total.value = groups.value.length
  page.value = Math.min(page.value, totalPages.value - 1)
  rows.value = groups.value.flatMap(group => group.children)
  void restore()
}
function search() {
  clearTimeout(searchTimer)
  const query = filters.q.trim()
  if (query && !beforeSearch && !appliedFilters.value.q.trim()) beforeSearch = { page: page.value, position: snapshot() }
  const previous = query ? undefined : beforeSearch
  if (!query) beforeSearch = undefined
  page.value = previous?.page ?? 0
  refreshListing(previous?.position)
}
watch(() => ({ ...filters }), (next, previous) => {
  if (restoringView) return
  clearTimeout(searchTimer)
  if (Object.keys(next).some(key => !['field', 'exact', 'q'].includes(key) && next[key as keyof typeof next] !== previous[key as keyof typeof previous])) beforeSearch = undefined
  searchTimer = setTimeout(search, 250)
}, { flush: 'sync' })
function reset() {
  Object.assign(filters, { field: 'KEYWORD', q: '', exact: false, status: '', productStatus: '', productType: '', stock: '', missing: '', hasImage: '', hasSupplier: '', hasMaterial: '', sort: 'updatedAt', direction: 'desc' })
  clearTimeout(searchTimer)
  beforeSearch = undefined
  page.value = 0; selected.value = []; specSort.value = 0
  resetPosition()
  void loadPage(false)
}
function applyBatchSearch() { const unique = [...new Set(batchSearchText.value.split(/\r?\n/).map(value => value.trim()).filter(Boolean))]; if (unique.length > 100) { error.value = '批量搜索最多输入 100 个 SKU 编码。'; return } filters.field = 'SKU'; filters.exact = true; filters.q = unique.join('\n'); showBatchSearch.value = false; search() }
function toggleSort(field: 'sku' | 'updatedAt') { if (filters.sort === field) filters.direction = filters.direction === 'asc' ? 'desc' : 'asc'; else { filters.sort = field; filters.direction = field === 'sku' ? 'asc' : 'desc' } page.value = 0; }
function toggleAll() { selected.value = allSelected.value ? [] : pageRows.value.map(row => row.variant.id).filter((id): id is string => Boolean(id)) }
function toggle(id?: string) { if (!id) return; selected.value = selected.value.includes(id) ? selected.value.filter(value => value !== id) : [...selected.value, id] }
function openColumns() { error.value = ''; columnDraft.value = [...displayedColumns.value]; showColumns.value = true }
function closeColumns() { columnDraft.value = [...visibleColumns.value]; showColumns.value = false }
const fixedColumnCount = computed(() => columnDraft.value.includes('image') ? 2 : 1)
function persistColumns() { visibleColumns.value = orderedColumns(columnDraft.value); try { localStorage.setItem(storageKey.value, JSON.stringify(visibleColumns.value)) } catch { success.value = '列设置已应用，浏览器未允许持久保存。' } showColumns.value = false }
function moveColumn(index: number, direction: number) { const next = index + direction; if (index < fixedColumnCount.value || next < fixedColumnCount.value || next >= columnDraft.value.length) return; const copy = [...columnDraft.value]; [copy[index], copy[next]] = [copy[next]!, copy[index]!]; columnDraft.value = copy }
const editFocusField = ref<'image' | 'dimensions' | 'weight' | 'supplier' | 'material' | 'customers'>()
const detailInitialTab = ref<'basic' | 'purchase' | 'materials'>('basic')
function openDetail(row: SkuListItemDto, tab: 'basic' | 'purchase' | 'materials' = 'basic') { detailInitialTab.value = tab; detailRow.value = row; showDetail.value = true }
async function openEdit(row: SkuListItemDto, field?: 'image' | 'dimensions' | 'weight' | 'supplier' | 'material' | 'customers') {
  editFocusField.value = field
  saving.value = true; error.value = ''
  try {
    const product = await domainApi.product(row.productId)
    if (!product.variants.some(variant => variant.id === row.variant.id)) throw new Error('该子体已不存在，请刷新产品列表。')
    editProduct.value = product
    focusVariantId.value = row.variant.id
    showEdit.value = true
    revealVariant(row.variant.id)
  }
  catch (exception) { error.value = apiMessage(exception, 'SKU 加载失败。') } finally { saving.value = false }
}
async function copySku(row: SkuListItemDto) {
  editFocusField.value = undefined
  saving.value = true; error.value = ''
  try {
    const product = await domainApi.product(row.productId); const source = product.variants.find(item => item.id === row.variant.id) ?? row.variant
    const duplicate = structuredClone(toRaw(source))
    delete duplicate.id; delete duplicate.version; delete duplicate.customs
    Object.assign(duplicate, { skuCode: '', variantName: `${source.variantName} 副本`, status: 'ACTIVE' as const })
    editProduct.value = { ...product, variants: [...product.variants, duplicate] }; focusVariantId.value = '__NEW__'; showEdit.value = true
  } catch (exception) { error.value = apiMessage(exception, '复制 SKU 失败。') } finally { saving.value = false }
}
async function addSkuToProduct() {
  editFocusField.value = undefined
  if (!addSkuProductId.value) { error.value = '请选择所属产品。'; return }
  saving.value = true; error.value = ''
  try {
    const product = await domainApi.product(addSkuProductId.value)
    editProduct.value = { ...product, variants: [...product.variants, { skuCode: '', variantName: '', status: 'ACTIVE', attributes: [], suppliers: [], materials: [] }] }
    focusVariantId.value = '__NEW__'; showAddSku.value = false; showEdit.value = true
  } catch (exception) { error.value = apiMessage(exception, '产品加载失败。') } finally { saving.value = false }
}
async function create(input: ProductInput) {
  if (saving.value) return
  saving.value = true; error.value = ''
  try { const saved = await domainApi.createProduct(input); focusParentAfterSave.value = saved.item.id; focusAfterSave.value = saved.item.variants[0]?.id; showCreate.value = false; success.value = '产品及 SKU 已创建。'; await load() }
  catch (exception) { error.value = apiMessage(exception, '产品创建失败，请检查输入。') } finally { saving.value = false }
}
async function update(input: ProductInput) {
  if (saving.value) return
  if (!editProduct.value) return; saving.value = true; error.value = ''
  try {
    const target = focusVariantId.value && focusVariantId.value !== '__NEW__' ? input.variants.find(v=>v.id===focusVariantId.value) : undefined
    const saved = formal && target ? await productManagementApi.updateSku(editProduct.value.id,target) : await domainApi.updateProduct(editProduct.value.id, input)
    const savedVariant = target ?? (focusVariantId.value === '__NEW__' ? saved.variants.find(v => !editProduct.value?.variants.some(old => old.id === v.id)) : undefined)
    focusAfterSave.value = savedVariant?.id; focusParentAfterSave.value = editProduct.value.id;
    showEdit.value = false; success.value = 'SKU 资料已保存。'; await load() }
  catch (exception) { error.value = apiMessage(exception, 'SKU 保存失败。') } finally { saving.value = false }
}
function resetBatch() { Object.assign(batch, { statusSelected: false, status: 'ACTIVE', itemDimensionsSelected: false, itemDimensionsMode: 'SET', itemLengthCm: undefined, itemWidthCm: undefined, itemHeightCm: undefined, packageDimensionsSelected: false, packageDimensionsMode: 'SET', packageLengthCm: undefined, packageWidthCm: undefined, packageHeightCm: undefined, packageWeightSelected: false, packageWeightMode: 'SET', packageWeightGrams: undefined }) }
async function submitBatch() {
  if (saving.value) return
  if (selected.value.length > 100) { error.value = '一次最多批量修改 100 个 SKU，请减少勾选。'; return }
  if (!selectedRows.value.length || !Object.keys(batch).some(key => key.endsWith('Selected') && batch[key as keyof typeof batch] === true)) { error.value = '请选择 SKU，并至少勾选一个要批量修改的字段。'; return }
  if (batch.itemDimensionsSelected && batch.itemDimensionsMode === 'SET' && [batch.itemLengthCm, batch.itemWidthCm, batch.itemHeightCm].some(value => value == null)) { error.value = '产品规格选择填入值时，长、宽、高必须完整。'; return }
  if (batch.packageDimensionsSelected && batch.packageDimensionsMode === 'SET' && [batch.packageLengthCm, batch.packageWidthCm, batch.packageHeightCm].some(value => value == null)) { error.value = '包装规格选择填入值时，长、宽、高必须完整。'; return }
  if (batch.packageWeightSelected && batch.packageWeightMode === 'SET' && batch.packageWeightGrams == null) { error.value = '包装重量选择填入值时必须填写数值。'; return }
  const versions = new Map(products.value.map(product => [product.id, product.version])); const items: BatchVariantPatchInput[] = selectedRows.value.map(row => ({ productId: row.productId, variantId: row.variant.id!, productVersion: versions.get(row.productId) ?? 0, variantVersion: row.variant.version ?? 0, statusSelected: batch.statusSelected, status: batch.status, itemDimensionsSelected: batch.itemDimensionsSelected, itemLengthCm: batch.itemDimensionsMode === 'CLEAR' ? undefined : batch.itemLengthCm, itemWidthCm: batch.itemDimensionsMode === 'CLEAR' ? undefined : batch.itemWidthCm, itemHeightCm: batch.itemDimensionsMode === 'CLEAR' ? undefined : batch.itemHeightCm, packageDimensionsSelected: batch.packageDimensionsSelected, packageLengthCm: batch.packageDimensionsMode === 'CLEAR' ? undefined : batch.packageLengthCm, packageWidthCm: batch.packageDimensionsMode === 'CLEAR' ? undefined : batch.packageWidthCm, packageHeightCm: batch.packageDimensionsMode === 'CLEAR' ? undefined : batch.packageHeightCm, packageWeightSelected: batch.packageWeightSelected, packageWeightGrams: batch.packageWeightMode === 'CLEAR' ? undefined : batch.packageWeightGrams }))
  saving.value = true; error.value = ''
  try { await domainApi.batchUpdateSkus(items); showBatch.value = false; selected.value = []; resetBatch(); success.value = `已批量更新 ${items.length} 个 SKU。`; await load() }
  catch (exception) { error.value = apiMessage(exception, '批量修改失败，未提交任何变更。') } finally { saving.value = false }
}
async function exportRows() {
  if (saving.value) return
  const filters = appliedFilters.value
  saving.value = true; error.value = ''
  try {
    await domainApi.exportSkus({ sort: filters.sort, direction: filters.direction, stock: filters.stock, missing: filters.missing, productType: filters.productType || undefined, field: filters.field, q: filters.q.trim(), exact: filters.exact, status: filters.status as VariantStatus || undefined, productStatus: filters.productStatus as 'DRAFT' | 'ACTIVE' | 'DISABLED' || undefined, hasImage: filters.hasImage === '' ? undefined : filters.hasImage === 'true', hasSupplier: filters.hasSupplier === '' ? undefined : filters.hasSupplier === 'true', hasMaterial: filters.hasMaterial === '' ? undefined : filters.hasMaterial === 'true', variantIds: exportScope.value === 'SELECTED' ? selected.value : undefined })
    showExport.value = false; success.value = 'SKU 导出文件已生成。'
  } catch (exception) { error.value = apiMessage(exception, 'SKU 导出失败。') } finally { saving.value = false }
}
function changePage(next: number) {
  page.value = next
  refreshListing()
}
watch(size, () => { if (!restoringView) { beforeSearch = undefined; changePage(0) } })
onBeforeUnmount(() => {
  clearTimeout(searchTimer)
  saveViewState()
  window.removeEventListener('beforeunload', saveViewState)
  window.removeEventListener('keydown', focusSearch)
})
const route=useRoute()
async function openLinkedSupplier(){const id=route?.query.editProduct;if(typeof id!=='string'||!session.canAccess(['products.write','suppliers.write']))return;try{editProduct.value=await domainApi.product(id);focusVariantId.value=typeof route?.query.variantId==='string'?route?.query.variantId:undefined;showEdit.value=true}catch(e){error.value=apiMessage(e,'产品加载失败。')}}
watch(()=>route?.query.editProduct,openLinkedSupplier)
async function linkedLibrary(){
 const code=route?.query.library
 if(!formal||typeof code!=='string'||!code.trim()||libraryDirty.value)return false
 Object.assign(filters,{field:'SKU',q:code,exact:true,status:'',productStatus:'',productType:'',stock:'',missing:'',hasImage:'',hasSupplier:'',hasMaterial:''})
 clearTimeout(searchTimer);beforeSearch=undefined;page.value=0;selected.value=[];resetPosition()
 await loadPage(false)
 if(activeProduct.value?.variants.some(v=>v.skuCode===code)){
   if(libraryOpen.value)librarySku.value=code
   else showLibrary(code)
 }
 return true
}
watch(()=>route?.query.library,()=>void linkedLibrary())
onMounted(async()=>{
  if (savedView) {
    for (const key of Object.keys(filters)) {
      const target = filters as Record<string, string | boolean>
      if (typeof savedView.filters?.[key] === typeof target[key]) target[key] = savedView.filters[key]
    }
    page.value = Math.max(0, Number(savedView.page) || 0)
    size.value = [10,20,50,100].includes(savedView.size) ? savedView.size : 20
    compact.value = savedView.compact === true
    moreFilters.value = savedView.moreFilters === true
    resetPosition(savedView.position)
    await nextTick()
  }
  restoringView = false; window.addEventListener('beforeunload', saveViewState)
  window.addEventListener('keydown', focusSearch)
  if(!await linkedLibrary())await load()
  await openLinkedSupplier()
})
</script>

<template>
  <section
    class="page-stack product-sku-page product-ui"
    :class="{ 'is-compact': compact, 'catalog-focus':toolsCollapsed&&!!activeProduct }"
  >
    <SyntheticNotice v-if="runtimeConfig.authMode === 'mock'" />
    <form
      class="panel filter-panel material-filters product-management-filters"
      :inert="libraryDirty"
      @submit.prevent="search"
    >
      <label>关键词<input
        ref="searchInput"
        v-model="filters.q"
        type="search"
        aria-keyshortcuts="/"
        title="按 / 快速搜索"
        placeholder="搜索父体、子体、历史编码或规格"
        @input="filters.field = 'KEYWORD'; filters.exact = false"
      ></label>
      <label>产品状态<select
        v-model="filters.productStatus"
        v-single-select
      ><option value="">全部状态</option><option value="ACTIVE">启用</option><option value="DRAFT">待定</option><option value="DISABLED">停用</option></select></label>
      <label v-if="session.canAccess(['inventory.read'])">库存<select
        v-model="filters.stock"
        v-single-select
      ><option value="">全部库存</option><option value="POSITIVE">有库存</option><option value="ZERO">零库存</option><option value="UNINITIALIZED">未建账</option></select></label>
      <button
        type="button"
        class="filter-more-button"
        :aria-expanded="moreFilters"
        @click="moreFilters = !moreFilters"
      >
        更多筛选 <span
          v-if="advancedFilterCount"
          class="filter-count"
        >{{ advancedFilterCount }}</span> {{ moreFilters ? '▴' : '▾' }}
      </button>
      <template v-if="moreFilters">
        <label>类型<input
          v-model.trim="filters.productType"
          placeholder="完整类型名称"
        ></label>
        <label>子体状态<select
          v-model="filters.status"
          v-single-select
        ><option value="">全部</option><option value="ACTIVE">启用</option><option value="DRAFT">待定</option><option value="DISABLED">停用</option></select></label>
        <label>图片<select
          v-model="filters.hasImage"
          v-single-select
        ><option value="">全部</option><option value="true">有图片</option><option value="false">无图片</option></select></label>
        <label v-if="session.canAccess(['suppliers.read'])">供应商<select
          v-model="filters.hasSupplier"
          v-single-select
        ><option value="">全部</option><option value="true">已关联</option><option value="false">未关联</option></select></label>
        <label>辅料<select
          v-model="filters.hasMaterial"
          v-single-select
        ><option value="">全部</option><option value="true">已关联</option><option value="false">未关联</option></select></label>
        <label>资料缺项<select
          v-model="filters.missing"
          v-single-select
        ><option value="">不限</option><option value="image">缺图片</option><option value="dimensions">缺规格</option><option value="weight">缺重量</option><option value="supplier">缺供应商</option></select></label>
      </template>
      <button
        type="button"
        class="filter-reset-button"
        :disabled="loading"
        @click="reset"
      >
        重置
      </button>
      <div
        v-if="activeFilterChips.length"
        class="product-filter-chips"
        aria-label="已生效筛选"
      >
        <span>已筛选</span><button
          v-for="chip in activeFilterChips"
          :key="chip.key"
          type="button"
          :aria-label="`移除筛选：${chip.label}`"
          :title="chip.label"
          @click="removeFilter(chip.key)"
        >
          {{ chip.label }} <span aria-hidden="true">×</span>
        </button>
      </div>
    </form>

    <section
      class="panel material-toolbar sku-toolbar"
      :inert="libraryDirty"
      aria-label="产品 SKU 操作"
    >
      <div>
        <button
          v-if="writable"
          class="product-create-button"
          type="button"
          @click="error = ''; showCreate = true"
        >
          新增产品
        </button><button
          v-if="writable"
          class="secondary-button"
          type="button"
          :disabled="!selected.length || loading || saving"
          @click="openAddSku"
        >
          添加SKU
        </button><RouterLink
          class="toolbar-link product-import-link"
          to="/products/imports"
        >
          导入
        </RouterLink><button
          v-if="session.canAccess(['products.export'])"
          class="secondary-button"
          type="button"
          :disabled="!rows.length"
          @click="showExport = true"
        >
          导出
        </button>
      </div>
      <div>
        <span
          class="product-density"
          role="group"
          aria-label="列表密度"
        >
          <button
            v-for="mode in [false, true]"
            :key="String(mode)"
            type="button"
            :aria-pressed="compact === mode"
            @click="compact = mode"
          >
            <svg
              width="16"
              height="16"
              viewBox="0 0 20 20"
              fill="none"
              stroke="currentColor"
              stroke-width="1.6"
              stroke-linecap="round"
              aria-hidden="true"
            ><path :d="mode ? 'M3 4h14M3 8h14M3 12h14M3 16h14' : 'M3 4h2m3 0h9M3 10h2m3 0h9M3 16h2m3 0h9'" /></svg>
            {{ mode ? '紧凑' : '标准' }}
          </button>
        </span>
        <button
          v-if="formal && session.canAccess(['products.delete'])"
          type="button"
          class="secondary-button"
          @click="showDeleted = true"
        >
          回收站
        </button>
        <button
          class="secondary-button"
          type="button"
          @click="openColumns"
        >
          列设置
        </button><button
          class="secondary-button"
          type="button"
          aria-label="刷新"
          @click="load"
        >
          刷新
        </button>
      </div>
    </section>
    <ProductRestoreDialog
      v-if="showDeleted"
      @close="showDeleted=false"
      @changed="load"
    />
    <ProductInventoryDialog
      v-if="inventoryTarget"
      :variant-id="inventoryTarget.id"
      :name="inventoryTarget.name"
      :parent-name="inventoryTarget.parentName"
      @close="inventoryTarget = undefined"
      @changed="load"
    />
    <CatalogDeleteDialog
      v-if="deleteTarget"
      :title="deleteTarget.variant ? '删除 SKU' : '删除父体'"
      :name="deleteTarget.variant ? deleteTarget.variant.variantName : deleteTarget.product.productName"
      notice="采用逻辑删除，保留图片、资料和历史单据；已有采购及发货仍可继续处理，不再用于新建业务。误删可从“回收站”中恢复目录资料。"
      :description="deleteTarget.variant ? '将从列表隐藏此 SKU 及对应客户商品，不影响父体或其他 SKU。' : '仅删除已无子体的父体资料，保留历史单据。'"
      :busy="deleting"
      :error="deleteBlockedReason || deleteError"
      :blocked="!!deleteBlockedReason"
      @cancel="!deleting && (deleteTarget = undefined)"
      @confirm="confirmDelete"
    />
    <SuccessToast :message="success" />
    <div
      v-if="error && !(showCreate || showEdit || showDetail || showColumns || showExport || showAddSku || showBatch || showBatchSearch)"
      role="alert"
      class="product-operation-error"
    >
      {{ error }}
      <button
        type="button"
        aria-label="关闭错误提示"
        @click="error = ''"
      >
        ×
      </button>
    </div>
    <ProductUiState
      v-if="loading"
      loading
      title="正在加载产品…"
    />
    <ProductUiState
      v-else-if="loadError"
      error
      title="产品列表加载失败"
      :description="loadError"
      @retry="load"
    />
    <ProductUiState
      v-else-if="!groups.length"
      :title="activeFilterChips.length ? '没有符合条件的产品' : '暂无产品'"
      :description="activeFilterChips.length ? '调整或清除筛选条件后再试。' : '创建产品后，可继续添加子体、供应商和辅料。'"
    >
      <button
        v-if="activeFilterChips.length"
        type="button"
        class="product-text-button"
        @click="reset"
      >
        清除筛选
      </button>
      <button
        v-else-if="writable"
        type="button"
        class="product-text-button"
        @click="showCreate = true"
      >
        新增产品
      </button>
    </ProductUiState>
    <section
      v-else-if="activeGroup && activeProduct"
      class="product-split"
      aria-label="产品父体与子体"
    >
      <aside
        class="panel product-catalog"
        :inert="libraryDirty"
      >
        <header class="product-catalog-head">
          <input
            type="checkbox"
            aria-label="全选本页"
            title="全选本页所有父体的匹配子体"
            :checked="allSelected"
            :indeterminate="selected.length > 0 && !allSelected"
            :disabled="!pageRows.length"
            @change="toggleAll"
          >
          <h2><span>产品</span>父体</h2>
          <span class="product-page-count">{{ pageGroups.length }}</span>
          <button
            v-if="parentOffscreen"
            type="button"
            class="product-locate"
            aria-label="定位当前父体"
            @click="locateParent"
          >
            定位当前
          </button>
        </header>
        <div
          ref="parentList"
          class="product-parent-list"
          role="region"
          aria-label="产品父体列表"
          tabindex="0"
        >
          <div
            v-for="(group, index) in pageGroups"
            :key="group.product.id"
            class="product-parent-row"
            :class="{ 'is-current': activeProduct.id === group.product.id, 'is-selected': groupSelected(group.children) }"
            @click="chooseParent(group.product.id)"
          >
            <label
              class="product-group-check"
              @click.stop
            >
              <input
                type="checkbox"
                :aria-label="`选择父体 ${group.product.productName}`"
                :checked="groupSelected(group.children)"
                :indeterminate="partSelected(group.children)"
                :disabled="!group.children.length"
                @change="toggleGroup(group.children)"
              >
            </label>
            <template v-if="hasColumn('image')">
              <button
                v-if="group.product.imageAssetId"
                type="button"
                class="material-image-button"
                :aria-label="`查看父体 ${group.product.productName} 图片`"
                @click.stop="imagePreview = { imageAssetId: group.product.imageAssetId, variantName: group.product.productName }"
              >
                <AuthenticatedCatalogImage
                  :image-id="group.product.imageAssetId"
                  :alt="group.product.productName"
                />
              </button>
              <span
                v-else-if="group.product.variants.some(v=>v.imageAssetId)"
                class="material-image-button"
                title="使用子体识别图预览"
              >
                <AuthenticatedCatalogImage
                  :image-id="group.product.variants.find(v=>v.imageAssetId)?.imageAssetId"
                  :alt="group.product.productName+' · 子体预览'"
                />
              </span>
              <span
                v-else
                class="product-image-empty"
                role="img"
                :aria-label="`${group.product.productName}暂无图片`"
              >暂无图片</span>
            </template>
            <button
              type="button"
              class="parent-toggle"
              :aria-pressed="activeProduct.id === group.product.id"
              aria-controls="product-children"
              @keydown="parentKey($event,index)"
            >
              <span class="product-display-name">{{ group.product.productName }}</span>
              <span class="product-parent-meta">
                <span>{{ group.children.length === group.product.skuCount ? group.children.length + ' 个子体' : `匹配 ${group.children.length} / 共 ${group.product.skuCount} 个` }}</span>
                <span
                  v-if="hasColumn('status')"
                  :class="`parent-state parent-state--${group.product.status.toLowerCase()}`"
                >{{ labelStatus(group.product.status) }}</span>
              </span>
              <span
                v-if="hasColumn('stock') && session.canAccess(['inventory.read'])"
                class="product-parent-stock"
                title="全部未删除子体的库存之和，不受当前筛选影响"
              >库存合计 {{ stockNumber(parentStock(group.product)) }} 件</span>
              <span
                v-if="hasColumn('updated')"
                class="product-parent-updated"
              >{{ group.product.updatedAt ? beijingDateTime(group.product.updatedAt) : '—' }}</span>
            </button>
          </div>
        </div>
      </aside>
      <article
        id="product-children"
        ref="childPanel"
        class="panel sku-table-panel"
      >
        <header
          class="product-child-head"
        >
          <div
            class="product-context"
            :inert="libraryDirty"
            aria-live="polite"
          >
            <div class="product-context-name">
              <h2 :title="activeProduct.productName">
                {{ activeProduct.productName }}
              </h2>
              <span
                v-if="hasColumn('status')"
                :class="['status-badge', `status-badge--${activeProduct.status.toLowerCase()}`]"
              >{{ labelStatus(activeProduct.status) }}</span>
            </div>
            <div class="product-context-info">
              <span v-if="activeProduct.productType">{{ activeProduct.productType }}</span>
              <span v-if="partial">匹配 {{ activeGroup.children.length }} / 共 {{ activeProduct.variants.length }} 个子体</span>
              <span v-else>{{ activeGroup.children.length }} 个子体</span>
              <button
                :style="{ visibility: childScrolled && !libraryOpen ? 'visible' : 'hidden' }"
                type="button"
                class="product-top"
                aria-label="回到子体顶部"
                title="回到子体顶部"
                @click="childTop"
              >
                <svg
                  width="15"
                  height="15"
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  stroke-width="2"
                  aria-hidden="true"
                >
                  <path d="M4 4h16M5 14l7-7 7 7M12 7v14" />
                </svg>
              </button>
              <button
                v-if="partial"
                :style="{ visibility: libraryOpen ? 'hidden' : 'visible' }"
                type="button"
                class="product-text-button"
                @click="toggleScope"
              >
                {{ showAll ? '只看匹配' : '查看同组全部' }}
              </button>
            </div>
          </div>
          <nav
            v-if="formal"
            class="product-view-switch"
            aria-label="产品视图"
          >
            <button
              type="button"
              :aria-pressed="!libraryOpen"
              @click="showChildren"
            >
              <AssetIcon name="list" />子体列表
            </button>
            <button
              type="button"
              :aria-pressed="libraryOpen"
              @click="showLibrary()"
            >
              <AssetIcon name="folder" />产品资料
            </button>
          </nav>
          <div
            class="product-parent-actions"
            :inert="libraryDirty"
          >
            <button
              v-if="formal"
              type="button"
              class="product-toggle-tools"
              :aria-expanded="!toolsCollapsed"
              :aria-label="toolsCollapsed?'展开筛选与工具栏':'收起筛选与工具栏'"
              :title="toolsCollapsed?'展开筛选与工具栏':'收起筛选与工具栏'"
              @click="toolsCollapsed=!toolsCollapsed"
            >
              <svg
                width="16"
                height="16"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                stroke-width="1.8"
                stroke-linecap="round"
                stroke-linejoin="round"
                aria-hidden="true"
              >
                <path d="M4 4h16M4 20h16" /><path :d="toolsCollapsed?'M7 9l5 5 5-5':'M7 15l5-5 5 5'" />
              </svg>
            </button>
            <button
              type="button"
              class="row-detail-link"
              @click="parentDetailId = activeProduct.id"
            >
              父体详情
            </button>
            <button
              v-if="writable"
              type="button"
              class="secondary-button"
              :disabled="saving"
              @click="editParent(activeProduct)"
            >
              编辑父体
            </button>
            <button
              v-if="writable"
              type="button"
              class="primary-button add-child"
              :disabled="saving"
              @click="addSkuProductId = activeProduct.id; addSkuToProduct()"
            >
              添加子体
            </button>
            <RowMoreActions
              v-if="session.canAccess(['products.delete'])"
              :label="`父体 ${activeProduct.productName} 更多操作`"
            >
              <button
                type="button"
                class="secondary-button"
                :disabled="saving || deleting"
                @click="requestDelete(activeProduct)"
              >
                删除父体
              </button>
            </RowMoreActions>
          </div>
        </header>
        <ProductLibrary
          v-if="mountedLibrary===activeProduct.id"
          v-show="libraryOpen"
          ref="libraryPanel"
          :key="activeProduct.id"
          :product="activeProduct"
          :initial-sku="librarySku"
          @cover="changeCover"
          @picked="librarySku=$event"
          @dirty="libraryDirty=$event"
        />
        <TableViewport
          v-show="!libraryOpen"
          aria-label="当前父体的子体列表"
          @scroll.passive="onChildScroll"
        >
          <table class="data-table material-table sku-master-table">
            <thead>
              <tr>
                <th>
                  <input
                    type="checkbox"
                    aria-label="全选当前父体的匹配子体"
                    :checked="groupSelected(activeGroup.children)"
                    :indeterminate="partSelected(activeGroup.children)"
                    :disabled="!activeGroup.children.length"
                    @change="toggleGroup(activeGroup.children)"
                  >
                </th>
                <th
                  v-for="key in displayedColumns"
                  :key="key"
                  :class="`product-column--${key}`"
                  scope="col"
                >
                  <button
                    v-if="key === 'sku' || key === 'updated'"
                    class="sort-button"
                    type="button"
                    @click="toggleSort(key === 'sku' ? 'sku' : 'updatedAt')"
                  >
                    {{ key === 'sku' ? '品名' : '更新时间' }} {{ filters.sort === (key === 'sku' ? 'sku' : 'updatedAt') ? (filters.direction === 'asc' ? '↑' : '↓') : '' }}
                  </button>
                  <button
                    v-else-if="key === 'dimensions'"
                    class="sort-button"
                    type="button"
                    aria-label="按子体规格排序"
                    @click="sortSpecifications"
                  >
                    规格 {{ specSort === 1 ? '↑' : specSort === -1 ? '↓' : '⇅' }}
                  </button>
                  <template v-else>
                    {{ columns.find(column => column.key === key)?.label }}
                  </template>
                </th><th class="sticky-action">
                  操作
                </th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="row in displayRows"
                :key="row.variant.id ?? row.variant.skuCode"
                class="product-child-row"
                :data-variant-id="row.variant.id"
                :class="{
                  'is-selected': selectedIds.has(row.variant.id ?? ''),
                  'is-match': !!appliedFilters.q && matchedIds.has(row.variant.id),
                  'is-context': !matchedIds.has(row.variant.id),
                }"
              >
                <td>
                  <input
                    type="checkbox"
                    :aria-label="`选择 ${row.variant.variantName}`"
                    :checked="selectedIds.has(row.variant.id ?? '')"
                    :disabled="!matchedIds.has(row.variant.id)"
                    :title="matchedIds.has(row.variant.id) ? undefined : '此子体不符合当前筛选，仅供对照'"
                    @change="toggle(row.variant.id)"
                  >
                </td>
                <td
                  v-for="key in displayedColumns"
                  :key="key"
                  :data-label="columns.find(column => column.key === key)?.label"
                  :class="[`product-column--${key}`, { 'hierarchy-cell': key === 'sku' }]"
                >
                  <template v-if="key === 'image'">
                    <button
                      v-if="row.variant.imageAssetId || row.variant.imageUrl"
                      type="button"
                      class="material-image-button"
                      :aria-label="`查看${row.variant.variantName}大图`"
                      @click="imagePreview = row.variant"
                    >
                      <AuthenticatedCatalogImage
                        v-if="row.variant.imageAssetId"
                        :image-id="row.variant.imageAssetId"
                        :alt="`${row.variant.variantName}主图`"
                      />
                      <AuthenticatedCatalogImage
                        v-else-if="row.variant.imageUrl"
                        class="product-thumbnail"
                        :image-url="row.variant.imageUrl"
                        :alt="`${row.variant.variantName}主图`"
                      />
                    </button>
                    <span
                      v-else
                      class="product-thumbnail product-image-empty"
                      role="img"
                      :aria-label="`${row.variant.variantName}暂无图片`"
                    ><span aria-hidden="true">▧</span><small>暂无图片</small></span>
                  </template>
                  <div
                    v-else-if="key === 'sku'"
                    class="product-child-name"
                  >
                    <button
                      class="sku-code-button"
                      type="button"
                      @click="openDetail(row)"
                    >
                      <ProductName
                        :text="row.variant.variantName"
                        :styles="row.variant.nameStyles"
                        :highlighted="row.variant.nameHighlighted"
                      />
                      <small
                        v-if="!matchedIds.has(row.variant.id)"
                        class="product-child-label"
                      >未匹配</small>
                    </button>
                    <button
                      v-if="formal"
                      class="row-detail-link"
                      type="button"
                      :aria-label="row.variant.skuCode+' 产品资料'"
                      @click="showLibrary(row.variant.id)"
                    >
                      资料
                    </button>
                    <details
                      v-if="missingFields(row.variant).length"
                      class="product-missing"
                      @click.stop
                    >
                      <summary :aria-label="`${row.variant.variantName}待补 ${missingFields(row.variant).length} 项`">
                        待补 {{ missingFields(row.variant).length }} 项
                      </summary>
                      <div class="product-missing-items">
                        <template
                          v-for="field in missingFields(row.variant)"
                          :key="field"
                        >
                          <button
                            v-if="writable && (field !== '辅料' || session.canAccess(['materials.read']))"
                            type="button"
                            :disabled="saving"
                            @click="fillMissing(row,field)"
                          >
                            补充{{ field }} <span aria-hidden="true">›</span>
                          </button><span v-else>缺{{ field }}</span>
                        </template>
                      </div>
                    </details>
                  </div>
                  <template v-else-if="key === 'stock'">
                    <button
                      v-if="formal && session.canAccess(['inventory.read'])"
                      type="button"
                      class="product-stock-link"
                      :aria-label="`查看${row.variant.variantName}的库存与流水`"
                      @click.stop="openInventory(row)"
                    >
                      {{ stockNumber(skuStock(row.variant.id)) }}<small v-if="!(row.variant.id! in stockBalances)">未建账</small>
                    </button><span v-else>—</span>
                  </template>

                  <template v-else-if="key === 'status'">
                    <span :class="['status-badge', `status-badge--${row.variant.status.toLowerCase()}`]">{{ labelStatus(row.variant.status) }}</span><small v-if="!row.businessAvailable">业务不可用</small>
                  </template>
                  <template v-else-if="key === 'dimensions'">
                    {{ dimensionLabel(row.variant) }}
                  </template>
                  <template v-else-if="key === 'weight'">
                    {{ row.variant.packageWeightGrams != null ? `${row.variant.packageWeightGrams} g` : '—' }}
                  </template>
                  <template v-else-if="key === 'customers'">
                    <button
                      v-if="customersFailed"
                      type="button"
                      class="relation-count-link"
                      aria-label="关联客户加载失败，重试"
                      @click="retryCustomers++"
                    >
                      重试
                    </button>
                    <button
                      v-else-if="customerCounts && row.variant.id"
                      type="button"
                      class="relation-count-link"
                      :aria-label="`查看${row.variant.variantName}的关联客户`"
                      :disabled="saving"
                      @click="openEdit(row, 'customers')"
                    >
                      {{ customerCounts.get(row.variant.id) ? customerCounts.get(row.variant.id) + ' 家' : '未关联' }}
                    </button>
                    <span v-else>{{ row.variant.id ? '加载中…' : '—' }}</span>
                  </template>
                  <template v-else-if="key === 'supplier'">
                    <button
                      type="button"
                      class="relation-count-link"
                      :aria-label="`查看${row.variant.variantName}的供应商`"
                      @click.stop="openDetail(row, 'purchase')"
                    >
                      {{ row.variant.suppliers.length }} 家 <span aria-hidden="true">›</span>
                    </button>
                  </template>
                  <template v-else-if="key === 'material'">
                    <button
                      v-if="session.canAccess(['materials.read'])"
                      type="button"
                      class="relation-count-link"
                      :aria-label="`查看${row.variant.variantName}的关联辅料`"
                      @click.stop="openDetail(row, 'materials')"
                    >
                      {{ row.variant.materials.length }} 种 <span aria-hidden="true">›</span>
                    </button>
                    <span
                      v-else
                      title="暂无辅料资料查看权限"
                    >{{ row.variant.materials.length }} 种</span>
                  </template>
                  <template v-else-if="key === 'updated'">
                    {{ row.updatedAt ? beijingDateTime(row.updatedAt) : '—' }}
                  </template>
                </td>
                <td class="sticky-action">
                  <div class="table-actions">
                    <button
                      type="button"
                      class="secondary-button"
                      @click="openDetail(row)"
                    >
                      详情
                    </button>
                    <button
                      v-if="writable"
                      type="button"
                      :disabled="saving"
                      class="child-edit"
                      @click="openEdit(row)"
                    >
                      编辑
                    </button>
                    <RowMoreActions
                      v-if="writable || session.canAccess(['products.delete']) || (formal && session.canAccess(['inventory.read']))"
                      :label="`SKU ${row.variant.variantName} 更多操作`"
                    >
                      <button
                        v-if="formal && session.canAccess(['inventory.read'])"
                        type="button"
                        @click="openInventory(row)"
                      >
                        库存操作 / 流水
                      </button>
                      <button
                        v-if="writable"
                        type="button"
                        class="secondary-button"
                        :disabled="saving"
                        @click="copySku(row)"
                      >
                        复制
                      </button>
                      <button
                        v-if="session.canAccess(['products.delete'])"
                        type="button"
                        class="secondary-button"
                        :disabled="saving || deleting"
                        @click="requestDelete(activeGroup.product, row.variant)"
                      >
                        删除 SKU
                      </button>
                    </RowMoreActions>
                  </div>
                </td>
              </tr>
              <tr v-if="!displayRows.length">
                <td :colspan="displayedColumns.length + 2">
                  {{ writable ? '暂无子体，可点击“添加子体”创建。' : '暂无子体' }}
                </td>
              </tr>
            </tbody>
          </table>
        </TableViewport>
      </article>
    </section>
    <ListPagination
      v-model:page-size="size"
      :inert="libraryDirty"
      :page="page + 1"
      :total="total"
      :disabled="loading"
      @update:page="changePage($event - 1)"
    >
      <template #summary>
        按父体分页 · 已选 {{ selected.length }} 个 SKU，共 {{ total }} 个父体 / {{ matchingSkuCount }} 个匹配子体
      </template>
    </ListPagination>


    <div
      v-if="showAddSku"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @click.self="showAddSku = false"
      @keydown.esc="showAddSku = false"
    >
      <form
        class="panel operation-dialog__card operation-dialog__card--compact batch-dialog"
        @submit.prevent="addSkuToProduct"
      >
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          @click="showAddSku = false"
        >
          ×
        </button><h2>添加SKU</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p>
        <label>所属产品<select
          v-model="addSkuProductId"
          v-single-select
          required
        ><option value="">请选择产品</option><option
          v-for="product in selectedProducts"
          :key="product.id"
          :value="product.id"
        >{{ product.productName }}</option></select></label>
        <footer class="ui-dialog-actions dialog-footer">
          <button
            class="secondary-action"
            type="button"
            @click="showAddSku = false"
          >
            取消
          </button><button
            type="submit"
            :disabled="saving"
          >
            下一步
          </button>
        </footer>
      </form>
    </div>
    <div
      v-if="showBatchSearch"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @click.self="showBatchSearch = false"
      @keydown.esc="showBatchSearch = false"
    >
      <form
        class="panel operation-dialog__card operation-dialog__card--compact batch-dialog"
        @submit.prevent="applyBatchSearch"
      >
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          @click="showBatchSearch = false"
        >
          ×
        </button>
        <h2>批量搜索 SKU</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p><p>每行一个 SKU 编码，自动去除空行和重复项，最多 100 个。</p>
        <textarea
          v-model="batchSearchText"
          rows="10"
          placeholder="SKU-001&#10;SKU-002"
          autofocus
        />
        <footer class="ui-dialog-actions dialog-footer">
          <span>{{ [...new Set(batchSearchText.split(/\r?\n/).map(value => value.trim()).filter(Boolean))].length }} 个有效编码</span><button
            class="secondary-action"
            type="button"
            @click="showBatchSearch = false"
          >
            取消
          </button><button type="submit">
            应用并搜索
          </button>
        </footer>
      </form>
    </div>
    <div
      v-if="showCreate"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @keydown.esc.stop="closeCreate"
    >
      <section class="panel operation-dialog__card product-create-dialog product-ui">
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          :disabled="saving"
          @click="closeCreate"
        >
          ×
        </button><h2>新增产品</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p><p>创建产品主档，并维护一个或多个内部 SKU。</p><ProductForm
          ref="createForm"
          class="product-create-form"
          :busy="saving"
          submit-label="创建产品"
          show-cancel
          @cancel="showCreate = false; error = ''"
          @submit="create"
        />
      </section>
    </div>
    <ProductEditDialog
      v-if="showEdit && editProduct"
      :key="`${editProduct.id}-${focusVariantId ?? 'parent'}`"
      :initial="toInput(editProduct)"
      :focus-variant-id="focusVariantId"
      :focus-field="editFocusField"
      :busy="saving"
      :error="error"
      @close="showEdit = false; error = ''"
      @submit="update"
    >
      <template #siblings="{ request }">
        <ProductSiblingNav
          v-if="activeProduct?.id === editProduct.id"
          :rows="displayRows"
          :current="focusVariantId"
          :busy="saving"
          @change="row => request(() => openEdit(row, editFocusField))"
        />
      </template>
    </ProductEditDialog>
    <ParentProductDetailDialog
      v-if="parentDetailId"
      :product-id="parentDetailId"
      :writable="writable"
      @close="parentDetailId = undefined"
      @edit="parentDetailId = undefined; editParent($event)"
      @sku="parentDetailId = undefined; openDetail($event)"
    />
    <SkuDetailDialog
      v-if="showDetail && detailRow"
      :detail-row="detailRow"
      :initial-tab="detailInitialTab"
      :writable="writable"
      :error="error"
      @close="showDetail = false"
      @edit="showDetail = false; openEdit($event)"
    >
      <template #siblings>
        <ProductSiblingNav
          :rows="displayRows"
          :current="detailRow.variant.id"
          @change="row => { detailRow = row; revealVariant(row.variant.id) }"
        />
      </template>
    </SkuDetailDialog>
    <div
      v-if="showColumns"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @click.self="closeColumns"
      @keydown.esc="closeColumns"
    >
      <section class="panel operation-dialog__card operation-dialog__card--compact column-dialog">
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          @click="closeColumns"
        >
          ×
        </button><h2>列设置</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p>
        <p class="column-order-hint">
          图片显示时固定在首列，品名紧随其后；其余字段可调整顺序。
        </p>
        <div class="column-picker">
          <div>
            <h3>可选列</h3><label class="column-search">字段搜索<input
              v-model="columnSearch"
              type="search"
              placeholder="搜索字段"
            ></label><label
              v-for="column in filteredColumns"
              :key="column.key"
            ><input
              v-model="columnDraft"
              type="checkbox"
              :value="column.key"
              :disabled="column.key === 'sku'"
              @change="columnDraft = orderedColumns(columnDraft)"
            >{{ column.label }}</label>
          </div><ol>
            <li
              v-for="(key, index) in columnDraft"
              :key="key"
            >
              <span>{{ columns.find(column => column.key === key)?.label }}</span><button
                type="button"
                :disabled="index <= fixedColumnCount"
                :aria-label="`上移${columns.find(column => column.key === key)?.label}`"
                @click="moveColumn(index, -1)"
              >
                ↑
              </button><button
                type="button"
                :disabled="index < fixedColumnCount || index + 1 === columnDraft.length"
                :aria-label="`下移${columns.find(column => column.key === key)?.label}`"
                @click="moveColumn(index, 1)"
              >
                ↓
              </button>
            </li>
          </ol>
        </div><footer class="ui-dialog-actions dialog-footer">
          <button
            class="secondary-action"
            type="button"
            @click="columnDraft = [...defaultColumns]"
          >
            恢复默认
          </button><button
            class="ui-button-primary"
            type="button"
            @click="persistColumns"
          >
            保存
          </button>
        </footer>
      </section>
    </div>
    <div
      v-if="showExport"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @click.self="showExport = false"
      @keydown.esc="showExport = false"
    >
      <form
        class="panel operation-dialog__card operation-dialog__card--compact batch-dialog"
        @submit.prevent="exportRows"
      >
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          @click="showExport = false"
        >
          ×
        </button><h2>导出产品 SKU</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p><p>导出当前可见业务字段为 XLSX；不包含图片原始地址、采购链接或操作列，最多 10000 条。</p>
        <label class="batch-field"><input
          v-model="exportScope"
          type="radio"
          value="FILTERED"
        >筛选全部（预计 {{ matchingSkuCount }} 条）</label>
        <label class="batch-field"><input
          v-model="exportScope"
          type="radio"
          value="SELECTED"
          :disabled="!selected.length"
        >已选记录（{{ selected.length }} 条）</label>
        <footer class="ui-dialog-actions dialog-footer">
          <button
            class="secondary-action"
            type="button"
            @click="showExport = false"
          >
            取消
          </button><button
            type="submit"
            :disabled="saving || (exportScope === 'FILTERED' && matchingSkuCount > 10000) || (exportScope === 'SELECTED' && !selected.length)"
          >
            {{ saving ? '生成中…' : '确认导出' }}
          </button>
        </footer>
      </form>
    </div>
    <div
      v-if="showBatch"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      @click.self="showBatch = false"
      @keydown.esc="showBatch = false"
    >
      <form
        class="panel operation-dialog__card operation-dialog__card--compact batch-dialog"
        @submit.prevent="submitBatch"
      >
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭"
          @click="showBatch = false"
        >
          ×
        </button><h2>批量修改 {{ selected.length }} 个 SKU</h2><p
          v-if="error"
          class="data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p><p>只有已勾选的字段会被修改；选填字段须明确选择“填入值”或“清空”。整批校验通过后一次提交。</p><label class="batch-field"><input
          v-model="batch.statusSelected"
          type="checkbox"
        >SKU 状态<select
          v-model="batch.status"
          v-single-select
          :disabled="!batch.statusSelected"
        ><option value="ACTIVE">启用</option><option value="DRAFT">待定</option><option value="DISABLED">停用</option></select></label><fieldset>
          <legend>
            <label><input
              v-model="batch.itemDimensionsSelected"
              type="checkbox"
            >产品规格（cm）</label>
          </legend><select
            v-model="batch.itemDimensionsMode"
            v-single-select
            :disabled="!batch.itemDimensionsSelected"
            aria-label="产品规格修改方式"
          >
            <option value="SET">
              填入值
            </option><option value="CLEAR">
              清空
            </option>
          </select><div>
            <input
              v-model.number="batch.itemLengthCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="长"
              :disabled="!batch.itemDimensionsSelected || batch.itemDimensionsMode === 'CLEAR'"
            ><input
              v-model.number="batch.itemWidthCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="宽"
              :disabled="!batch.itemDimensionsSelected || batch.itemDimensionsMode === 'CLEAR'"
            ><input
              v-model.number="batch.itemHeightCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="高"
              :disabled="!batch.itemDimensionsSelected || batch.itemDimensionsMode === 'CLEAR'"
            >
          </div>
        </fieldset><fieldset>
          <legend>
            <label><input
              v-model="batch.packageDimensionsSelected"
              type="checkbox"
            >包装规格（cm）</label>
          </legend><select
            v-model="batch.packageDimensionsMode"
            v-single-select
            :disabled="!batch.packageDimensionsSelected"
            aria-label="包装规格修改方式"
          >
            <option value="SET">
              填入值
            </option><option value="CLEAR">
              清空
            </option>
          </select><div>
            <input
              v-model.number="batch.packageLengthCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="长"
              :disabled="!batch.packageDimensionsSelected || batch.packageDimensionsMode === 'CLEAR'"
            ><input
              v-model.number="batch.packageWidthCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="宽"
              :disabled="!batch.packageDimensionsSelected || batch.packageDimensionsMode === 'CLEAR'"
            ><input
              v-model.number="batch.packageHeightCm"
              type="number"
              min="0.001"
              step="0.001"
              placeholder="高"
              :disabled="!batch.packageDimensionsSelected || batch.packageDimensionsMode === 'CLEAR'"
            >
          </div>
        </fieldset><label class="batch-field"><input
          v-model="batch.packageWeightSelected"
          type="checkbox"
        >包装重量（克）<select
          v-model="batch.packageWeightMode"
          v-single-select
          :disabled="!batch.packageWeightSelected"
          aria-label="包装重量修改方式"
        ><option value="SET">填入值</option><option value="CLEAR">清空</option></select><input
          v-model.number="batch.packageWeightGrams"
          type="number"
          min="0.001"
          step="0.001"
          :disabled="!batch.packageWeightSelected || batch.packageWeightMode === 'CLEAR'"
        ></label><section class="batch-preview">
          <strong>变更预览</strong><p>目标：{{ selectedRows.map(row => row.variant.variantName).join('、') }}</p><ul>
            <li v-if="batch.statusSelected">
              SKU 状态 → {{ labelStatus(batch.status) }}
            </li><li v-if="batch.itemDimensionsSelected">
              产品规格 → {{ batch.itemDimensionsMode === 'CLEAR' ? '清空' : `${batch.itemLengthCm ?? '—'}×${batch.itemWidthCm ?? '—'}×${batch.itemHeightCm ?? '—'} cm` }}
            </li><li v-if="batch.packageDimensionsSelected">
              包装规格 → {{ batch.packageDimensionsMode === 'CLEAR' ? '清空' : `${batch.packageLengthCm ?? '—'}×${batch.packageWidthCm ?? '—'}×${batch.packageHeightCm ?? '—'} cm` }}
            </li><li v-if="batch.packageWeightSelected">
              包装重量 → {{ batch.packageWeightMode === 'CLEAR' ? '清空' : `${batch.packageWeightGrams ?? '—'} g` }}
            </li>
          </ul>
        </section><footer class="ui-dialog-actions dialog-footer">
          <button
            class="secondary-action"
            type="button"
            @click="showBatch = false"
          >
            取消
          </button><button
            type="submit"
            :disabled="saving"
          >
            {{ saving ? '保存中…' : '确认修改' }}
          </button>
        </footer>
      </form>
    </div>
    <ImagePreviewDialog
      v-if="imagePreview"
      :title="`${imagePreview.variantName}图片预览`"
      :description="imagePreview.variantName"
      @close="imagePreview = null"
    >
      <AuthenticatedCatalogImage
        v-if="imagePreview.imageAssetId"
        :image-id="imagePreview.imageAssetId"
        variant="original"
        :alt="imagePreview.variantName"
      />
      <AuthenticatedCatalogImage
        v-else
        variant="original"
        :image-url="imagePreview.imageUrl"
        :alt="imagePreview.variantName"
      />
      <template #actions>
        <button
          type="button"
          :disabled="imageDownloading"
          @click="downloadPreviewImage"
        >
          {{ imageDownloading ? '正在下载…' : '保存图片' }}
        </button>
      </template>
      <template
        v-if="imageDownloadError"
        #message
      >
        <p role="alert">
          {{ imageDownloadError }}
        </p>
      </template>
    </ImagePreviewDialog>
  </section>
</template>
