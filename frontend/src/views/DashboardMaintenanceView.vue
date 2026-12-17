<script setup lang="ts">
import { shipmentAmountError, shipmentNumberInput, storedAmountError } from '@/ui/shipmentAmounts'
import ShipmentTransferBoxes from '@/components/ShipmentTransferBoxes.vue'
import { boxPlan, useShipmentTransfer } from '@/ui/shipmentTransfer'
import ShipmentQuickEdit from '@/components/ShipmentQuickEdit.vue'
import ShipmentRecordDialog from '@/components/ShipmentRecordDialog.vue'
import ShipmentBatchDialog from '@/components/ShipmentBatchDialog.vue'
import RowMoreActions from '@/components/RowMoreActions.vue'
import { shipmentRejected } from '@/ui/shipmentRetry'
import type { ShipmentType, ShipmentWorkload } from '@/api/dashboard'
import ShipmentRemark from '@/components/ShipmentRemark.vue'
import { separateRequirements } from '@/ui/shipmentRemark'
import ShipmentRemarkEditor from '@/components/ShipmentRemarkEditor.vue'
import FbaShipmentBatchEditor from '@/components/FbaShipmentBatchEditor.vue'
import UnsavedChangesDialog from '@/components/UnsavedChangesDialog.vue'
import { beijingDateTime, beijingDate, beijingDateTimeInput } from '@/utils/dateTime'
import { createRequestId } from '@/utils/requestId'

import OrderShipmentDialog from '@/components/OrderShipmentDialog.vue'
import SingleFileUpload from '@/components/SingleFileUpload.vue'
import { vSingleSelect } from '@/directives/singleSelect'
import DatePicker from '@/components/DatePicker.vue'
import { confirmAction, promptReason } from '@/state/uiConfirmation'
import { shipmentUnit, shipmentQuantitySummary } from '@/ui/shipmentUnits'
import ProductName from '@/components/ProductName.vue'
import ListPagination from '@/components/ListPagination.vue'
import CartonLabelExport from '@/components/CartonLabelExport.vue'
import ShipmentImageExport from '@/components/ShipmentImageExport.vue'
import SuccessToast from "@/components/SuccessToast.vue"
import TableViewport from "@/components/TableViewport.vue"
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'

import { ApiError } from '@/api/client'
import { dashboardApi, type DashboardItem, type DashboardKind, type PendingProduct, type PendingProductInput, type PendingShipment, type ShipmentInput, type TodayShipment } from '@/api/dashboard'
import { domainApi, type ProductDetailDto } from '@/api/domain'
import AuthenticatedDashboardImage from '@/components/AuthenticatedDashboardImage.vue'
import ShipmentProductImage from '@/components/ShipmentProductImage.vue'
import ShipmentDocuments from '@/components/ShipmentDocuments.vue'
import CustomerProductImage from '@/components/CustomerProductImage.vue'
import ShipmentCustomerPicker from '@/components/ShipmentCustomerPicker.vue'
import type { CustomerProduct } from '@/api/customers'
import SyntheticNotice from '@/components/SyntheticNotice.vue'
import { runtimeConfig } from '@/config/runtime'

const listSize = ref(20)
const props = defineProps<{ kind: DashboardKind }>()
const route = useRoute(), router=useRouter()
type Shipment = PendingShipment | TodayShipment
const listPanel = ref<HTMLElement>()
const quickTarget = ref<Shipment>()
const labelEditor = ref<InstanceType<typeof CartonLabelExport>>()
const imageExport = ref<InstanceType<typeof ShipmentImageExport>>()
const exporting = computed(() => !!imageExport.value?.busy)
const quickEditor = ref<InstanceType<typeof ShipmentQuickEdit>>()
const foreignEditor = ref<InstanceType<typeof FbaShipmentBatchEditor>>()
const orderEditor = ref<InstanceType<typeof OrderShipmentDialog>>()
const batchDialog = ref<InstanceType<typeof ShipmentBatchDialog>>()
const batch = ref<Shipment[]>()
const inspection = ref<{ item: DashboardItem; historyFirst: boolean }>()
const lastTransfer = ref<Shipment>()
function inspect(item: DashboardItem, historyFirst = false) { inspection.value = { item, historyFirst } }
function showHistory(item: DashboardItem) { inspect(item, true) }
async function quickSaved() {
  quickTarget.value = undefined
  success.value = '数量、箱数和备注已保存。'
  await load()
}
async function finishBatch(refresh: boolean) {
  batch.value = undefined
  if (refresh) await load()
}
const orderArrangeOpen=ref(false)
const foreignEditorOpen = ref(false)
async function foreignSaved() { foreignEditorOpen.value = false; success.value = '国外发货已添加。'; await load() }
watch(()=>[props.kind,route?.query.orderId,route?.query.arrange],()=>{orderArrangeOpen.value=props.kind==='pending-shipments'&&!!route?.query.orderId&&route?.query.arrange==='1'},{immediate:true})
async function closeOrderArrange(){orderArrangeOpen.value=false;if(route?.query.arrange){const query={...route.query};delete query.arrange;await router.replace({query})}}
async function orderArrangementSaved(){await closeOrderArrange();await load();success.value='已按客户订单新增待发货，发货进度将同步到订单。'}
const formal = runtimeConfig.authMode === 'password'
const items = ref<DashboardItem[]>([]); const products = ref<ProductDetailDto[]>([])
const documentProducts = ref<ProductDetailDto[]>([])
const loading = ref(true); const saving = ref(false); const error = ref(''); const success = ref('')
const page = ref(0); const total = ref(0); const editing = ref<DashboardItem | null>(null)
function defaultFilters() {
  const status: string = props.kind === 'today-shipments' ? 'TODAY' : props.kind === 'pending-shipments' ? 'PENDING' : ''
  return { keyword: '', status, from: '', to: '' }
}
function preferredLane(): ShipmentType {
  try { if (!route?.query.orderId && sessionStorage.getItem('shipment-lane:' + props.kind) === 'FBA') return 'FBA' }
  catch { /* Storage is optional. */ }
  return 'DOMESTIC'
}
const lane = ref<ShipmentType>(preferredLane())
const foreign = computed(() => lane.value === 'FBA')
const filters = reactive(defaultFilters())
const applied = ref(defaultFilters())
const filtersChanged = computed(() => JSON.stringify(filters) !== JSON.stringify(applied.value))
type Filters = ReturnType<typeof defaultFilters>
const lanes = new Map<ShipmentType, { draft: Filters; applied: Filters; page: number; size: number }>()
const workload = ref<ShipmentWorkload>()
const overdue = computed(() => (foreign.value ? workload.value?.fbaOverdue : workload.value?.domesticOverdue) ?? 0)
const listError = ref('')
const productsFailed = ref(false)
const productsLoading = ref(false)
const editingUnit = ref('')
function switchLane(next: ShipmentType) {
  if (lane.value === next || route?.query.orderId || saving.value) return
  lanes.set(lane.value, { draft: { ...filters }, applied: applied.value, page: page.value, size: listSize.value })
  lastTransfer.value = undefined
  lane.value = next
  try { sessionStorage.setItem('shipment-lane:' + props.kind, next) } catch { /* Keep in-memory selection. */ }
  const state = lanes.get(next)
  Object.assign(filters, state?.draft ?? defaultFilters())
  applied.value = state?.applied ?? defaultFilters()
  page.value = state?.page ?? 0
  listSize.value = state?.size ?? 20
  success.value = ''
  void load(false)
}
function submitFilters() {
  if (filters.from && filters.to && filters.from > filters.to) {
    validationToastKey.value++
    validationToast.value = '开始日期不能晚于结束日期'
    return
  }
  applied.value = { ...filters }
  page.value = 0
  void load(false)
}
function showOverdue() {
  Object.assign(filters, defaultFilters(), { status: 'OVERDUE' })
  submitFilters()
}
const shipment = reactive<ShipmentInput>({ date: '', productId: '', quantity: 1, boxCount: 1, remark: '', remarkFormat: '', latestShipTime: '' })
const shipmentLines = ref<{product:CustomerProduct;quantity:number;boxCount:number;key:string;done:boolean;attempted:boolean;input?:ShipmentInput;error?:string}[]>([])
const batchStarted=computed(()=>shipmentLines.value.some(line=>line.attempted))
const batchFrozen = computed(() => batchStarted.value && shipmentLines.value.every(line => line.attempted))
const saveProgress=ref('')
function addShipmentProducts(values:CustomerProduct[]){
  for(const product of values)if(!shipmentLines.value.some(line=>line.product.id===product.id))shipmentLines.value.push({product,quantity:1,boxCount:1,key:createRequestId(),done:false,attempted:false})
}
function selectCustomerProduct(value: CustomerProduct | undefined) {
  if (editing.value && !('expectedQuantity' in editing.value)) {
    editingUnit.value = value?.id === editing.value.customerProduct?.id ? editing.value.quantityUnit : value?.priceUnit ?? ''
  }
  shipment.customerProductId = value?.id ?? ''; shipment.variantId = value?.variantId ?? ''; shipment.productId = value?.productId ?? ''
  if(!editing.value){shipmentLines.value=[];if(value)addShipmentProducts([value])}
}
const pendingProduct = reactive<PendingProductInput>({ productName: '', expectedQuantity: 1, remark: '', expectedCompletionDate: '' })
const correctionReason = ref(''); const imageId = ref(''); const imageFile = ref<File>(); const previewUrl = ref('')

const formOpen = ref(false)
const discardOpen = ref(false)
const initialForm = ref('')
const shipmentForm = ref<HTMLFormElement>()
function formSnapshot() { return JSON.stringify([shipment, latestShipDate.value, correctionReason.value, shipmentLines.value]) }
function openNew() {
  if (route?.query.orderId) {
    if (props.kind === 'pending-shipments') orderArrangeOpen.value = true
    else void router.push({ path: '/dashboard-maintenance/pending-shipments', query: { orderId: route.query.orderId, arrange: '1' } })
    return
  }
  if (foreign.value) { foreignEditorOpen.value = true; return }
  reset(); error.value = ''; initialForm.value = formSnapshot(); formOpen.value = true
}
async function requestClose() {
  if (saving.value) return
  if (isProduct.value || formSnapshot() === initialForm.value) { reset(); return }
  discardOpen.value = true
}
function continueEditing() { discardOpen.value = false }
function escapeForm() {
  if (isProduct.value || saving.value) return
  if (discardOpen.value) void continueEditing()
  else void requestClose()
}
const latestShipDate = ref('')
const pendingTransferTarget = ref<TodayShipment>()
const transferReason = ref('')
const deleteTarget = ref<DashboardItem>()
const todayTransferTarget = ref<PendingShipment>()
const validationToast = ref('')
const validationToastKey = ref(0)
const labelIds = ref<string[]>()
const selectedIds = ref<string[]>([])
const showLabels = computed(() => props.kind === 'today-shipments' && applied.value.status !== 'ARCHIVED')
const canBatch = computed(() => props.kind === 'pending-shipments' ? applied.value.status === 'PENDING'
  : props.kind === 'today-shipments' && ['TODAY','OVERDUE'].includes(applied.value.status))
const showSelection = computed(() => showLabels.value || canBatch.value)
function selectable(row: DashboardItem): row is Shipment {
  if ('expectedQuantity' in row || !row.customerProduct) return false
  if (row.status === 'SHIPPED') return showLabels.value && applied.value.status === 'SHIPPED'
  return canBatch.value && row.status === activeStatus.value && !!row.variantId
}
const eligible = computed(() => items.value.filter(selectable))
const selected = computed(() => eligible.value.filter(row => selectedIds.value.includes(row.id)))
const allSelected = computed(() => eligible.value.length > 0 && selected.value.length === eligible.value.length)
const selectedBoxes = computed(() => selected.value.reduce((sum, row) => sum + row.boxCount, 0))
function exportImage() {
  if (!showSelection.value || loading.value || saving.value || exporting.value || !selected.value.length) return
  const title = props.kind === 'pending-shipments' ? '待发货' : applied.value.status === 'SHIPPED' ? '已发货'
    : applied.value.status === 'OVERDUE' ? '往日未发' : '今日发货'
  void imageExport.value?.open(selected.value, title)
}
function toggleSelection() { selectedIds.value = allSelected.value ? [] : eligible.value.map(row => row.id) }
function beginBatch() {
  if (loading.value || saving.value || !canBatch.value || !selected.value.length) return
  batch.value = [...selected.value]
}
const dispatchTarget = ref<TodayShipment>()
const dispatchError = ref('')
const dispatchKeys = new Map<string, string>()
function openDispatch(item: TodayShipment) {
  if (saving.value) return
  if (!item.variantId || !item.customerProduct) { validationToastKey.value++; validationToast.value = '请先编辑补选客户商品后再发货。'; return }
  dispatchTarget.value = { ...item }; dispatchError.value = ''
}
function closeDispatch() { if (!saving.value) dispatchTarget.value = undefined }
async function confirmDispatch() {
  const target = dispatchTarget.value
  if (!target || saving.value) return
  dispatchError.value = storedAmountError(target)
  if (dispatchError.value) return
  saving.value = true; success.value = ''
  try {
    await executeShipment(target, beijingDate())
    dispatchTarget.value = undefined; success.value = '发货已确认，已按实际确认日期计入发货统计。'; await load()
  } catch (exception) { dispatchError.value = exception instanceof ApiError ? exception.message : '发货确认失败，请重试。' }
  finally { saving.value = false }
}
let loadSequence = 0

const isProduct = computed(() => props.kind === 'pending-products')
const title = computed(() => props.kind === 'today-shipments' ? '今日发货管理' : props.kind === 'pending-shipments' ? '待发货管理' : '样品待开发管理')
const activeStatus = computed(() => props.kind === 'today-shipments' ? 'ACTIVE' : 'PENDING')
const dateLabel = computed(() => props.kind === 'today-shipments' ? '发货日期' : '计划发货日期')
function resetFilters() {
  Object.assign(filters, defaultFilters())
  submitFilters()
}
function localDateTime(value: string) { return value ? beijingDateTime(value) : '—' }
function localDate(value: string) { return value ? beijingDate(value) : '—' }
function logistics(fba: NonNullable<TodayShipment['fba']>) {
  return fba.details ?? fba.batch.details
}
function itemDate(item: DashboardItem) { return 'shipDate' in item ? item.shipDate : 'plannedShipDate' in item ? item.plannedShipDate : item.expectedCompletionDate }
function dateRowspan(index: number) {
  const date = itemDate(items.value[index]!)
  if (index > 0 && itemDate(items.value[index - 1]!) === date) return 0
  let count = 1
  while (index + count < items.value.length && itemDate(items.value[index + count]!) === date) count++
  return count
}
function reset() {
  discardOpen.value = false
  shipmentLines.value=[];saveProgress.value=''
  formOpen.value = false; latestShipDate.value = ''
  editing.value = null; imageId.value = ''; imageFile.value = undefined; previewUrl.value = ''; correctionReason.value = ''
  Object.assign(shipment, { shipmentType: 'DOMESTIC', fba: null, date: '', productId: '', variantId: '', customerProductId: '', quantity: 1, boxCount: 1, remark: '', remarkFormat: '', latestShipTime: '' })
  Object.assign(pendingProduct, { productName: '', expectedQuantity: 1, remark: '', expectedCompletionDate: '' })
}
function edit(item: DashboardItem) {
  formOpen.value = true
  if ('latestShipAt' in item) latestShipDate.value = beijingDate(item.latestShipAt)
  editingUnit.value = item.quantityUnit
  editing.value = item; imageId.value = item.imageId ?? ''; imageFile.value = undefined; previewUrl.value = ''; error.value = ''; success.value = ''
  if ('expectedQuantity' in item) Object.assign(pendingProduct, { productName: item.productName, expectedQuantity: item.expectedQuantity, remark: item.remark ?? '', expectedCompletionDate: item.expectedCompletionDate })
  else Object.assign(shipment, { shipmentType: item.shipmentType ?? 'DOMESTIC', fba: item.fba ? { batchId: item.fba.batch.id, labelCode: item.fba.labelCode, unitsPerBox: item.fba.unitsPerBox, details: { ...(item.fba.details ?? item.fba.batch.details) } } : null, date: 'shipDate' in item ? item.shipDate : item.plannedShipDate, productId: item.productId, variantId: item.variantId ?? '', customerProductId: item.customerProduct?.id ?? '', quantity: item.quantity, boxCount: item.boxCount, remark: item.remark ?? '', remarkFormat: item.remarkFormat ?? '', latestShipTime: beijingDateTimeInput(item.latestShipAt).slice(0, 16) })
  initialForm.value = formSnapshot()
}
async function load(keepPosition = true) {
  const viewport = keepPosition ? listPanel.value?.querySelector('.table-viewport') : null
  const offset = viewport ? { top: viewport.scrollTop, left: viewport.scrollLeft } : null
  if (!formal) { loading.value = false; return }
  const sequence = ++loadSequence
  imageExport.value?.close()
  validationToast.value = ''; error.value = ''; listError.value = ''
  loading.value = true
  selectedIds.value = []; labelIds.value = undefined
  items.value = []; total.value = 0
  const period = ['TODAY', 'OVERDUE'].includes(applied.value.status) ? applied.value.status : undefined
  const query = {
    ...applied.value, status: period ? 'ACTIVE' : applied.value.status, period,
    shipmentType: isProduct.value ? undefined : lane.value,
    orderId: route?.query.orderId ? String(route.query.orderId) : undefined,
    size: listSize.value,
  }
  try {
    while (sequence === loadSequence) {
      const result = await dashboardApi.page<DashboardItem>(props.kind, { ...query, page: page.value })
      if (sequence !== loadSequence) return
      const last = Math.max(0, result.totalPages - 1)
      if (page.value > last) { page.value = last; continue }
      if (!isProduct.value && result.items.some(row => 'expectedQuantity' in row || (row.shipmentType ?? 'DOMESTIC') !== lane.value)) {
        throw new Error('Unexpected shipment type')
      }
      workload.value = result.workload
      items.value = result.items; total.value = result.totalElements
      break
    }
  } catch (exception) {
    if (sequence !== loadSequence) return
    workload.value = undefined
    listError.value = exception instanceof ApiError ? exception.message : '工作清单加载失败。'
  } finally {
    if (sequence === loadSequence) {
      loading.value = false
      if (offset) {
        await nextTick()
        const next = listPanel.value?.querySelector('.table-viewport')
        if (next && sequence === loadSequence) { next.scrollTop = offset.top; next.scrollLeft = offset.left }
      }
    }
  }
}
async function loadProducts() {
  productsFailed.value = false
  productsLoading.value = true
  try {
    documentProducts.value = (await domainApi.products()).items ?? []
    products.value = documentProducts.value.filter(item => item.status !== 'DISABLED')
  } catch { productsFailed.value = true }
  finally { productsLoading.value = false }
}
async function chooseImage(file: File) {
  if (file.size > 5 * 1024 * 1024) { error.value = '图片不能超过 5 MB。'; return false }
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value); imageFile.value = file; previewUrl.value = URL.createObjectURL(file)
}
async function uploadIfNeeded() {
  if (!imageFile.value) return imageId.value || undefined
  const receipt = await dashboardApi.uploadImage(isProduct.value ? 'PENDING_PRODUCT' : 'SHIPMENT', imageFile.value)
  return receipt.id
}
const amountError = computed(() => {
  if (isProduct.value) return ''
  if (editing.value) return shipmentAmountError(shipment.quantity, shipment.boxCount, shipment.fba?.unitsPerBox)
  for (const [index, line] of shipmentLines.value.entries()) {
    const issue = shipmentAmountError(line.quantity, line.boxCount)
    if (issue) return `第 ${index + 1} 项：${issue}`
  }
  return ''
})
async function save() {
  if (saving.value || discardOpen.value) return
  saving.value = true; error.value = ''; success.value = ''
  try {
    const uploadedId = isProduct.value ? await uploadIfNeeded() : editing.value?.imageId
    if (isProduct.value) {
      const input = { ...pendingProduct, imageId: uploadedId, productName: pendingProduct.productName.trim(), remark: pendingProduct.remark?.trim() || undefined }
      if (editing.value) await dashboardApi.updatePendingProduct(editing.value.id, input, editing.value.version)
      else await dashboardApi.createPendingProduct(input)
    } else {
      if (editing.value ? !shipment.variantId || !shipment.customerProductId : !shipmentLines.value.length) { error.value = '请选择客户商品；历史记录需补选后保存。'; return }
      if (amountError.value) return
      const today = beijingDate()
      const shipDate = editing.value && 'shipDate' in editing.value ? editing.value.shipDate : today
      const input = { ...shipment, fba: shipment.fba ? { ...shipment.fba, unitsPerBox: shipment.fba.unitsPerBox || null } : null, ...(props.kind === 'today-shipments' ? { date: shipDate, latestShipTime: `${shipDate}T23:59` } : { latestShipTime: `${latestShipDate.value}T23:59` }), imageId: uploadedId, remark: shipment.remark || undefined, remarkFormat: shipment.remarkFormat || (editing.value ? '' : undefined) }
      if (editing.value) await dashboardApi.updateShipment(props.kind as Exclude<DashboardKind, 'pending-products'>, editing.value.id, input, editing.value.version, correctionReason.value.trim() || undefined)
      else {
        let failures=0
        for(const [index,line] of shipmentLines.value.entries()){
          if(line.done)continue
          saveProgress.value=`正在保存 ${index+1} / ${shipmentLines.value.length}`
          line.attempted=true
          line.input ??= {...input,productId:line.product.productId,variantId:line.product.variantId,customerProductId:line.product.id,quantity:line.quantity,boxCount:line.boxCount}
          try{
            await dashboardApi.createShipment(props.kind as Exclude<DashboardKind, 'pending-products'>,line.input,line.key)
            line.done=true
            line.error = ''
          } catch (e) {
            failures++
            if (shipmentRejected(e)) {
              line.attempted = false
              delete line.input
              line.key = createRequestId()
              line.error = e instanceof ApiError ? e.message : '请修改后重试'
            } else line.error = '结果未确认，将按原内容重试'
          }
        }
        if(failures){error.value=`已添加 ${shipmentLines.value.filter(line=>line.done).length} 项，${failures} 项保存失败或结果未确认。请点击保存重试，已成功项不会重复添加。`;return}
      }
    }
    success.value = editing.value ? '记录已更新。' : '记录已创建。'; reset(); await load()
  } catch (exception) { error.value = exception instanceof ApiError ? exception.message : '保存失败，请检查字段和图片。' }
  finally { saving.value = false;saveProgress.value='' }
}
async function archive(item: DashboardItem, confirmed = false) {
  if (saving.value) return
  const deleting = !isProduct.value
  if (deleting && !confirmed) { deleteTarget.value = item; error.value = ''; return }
  const reason = deleting ? '用户删除' : (await promptReason('请输入归档原因'))?.trim()
  if (!reason) return
  saving.value = true
  success.value = ''; error.value = ''
  try { await dashboardApi.archive(props.kind, item.id, item.version, reason); deleteTarget.value = undefined; success.value = deleting ? '记录已删除。' : '记录已归档。'; await load() }
  catch (exception) { error.value = exception instanceof ApiError ? exception.message : deleting ? '删除失败。' : '归档失败。' }
  finally { saving.value = false }
}
async function complete(item: PendingProduct) {
  if (!await confirmAction('确认将该新品标记为已完成？')) return
  saving.value = true; success.value = ''; error.value = ''
  try { await dashboardApi.completePendingProduct(item.id, item.version); success.value = '新品已标记完成。'; await load() }
  catch (exception) { error.value = exception instanceof ApiError ? exception.message : '操作失败。' }
  finally { saving.value = false }
}
const toToday = useShipmentTransfer()
const transferBoxes = ref('')
const transferPlan = computed(() => todayTransferTarget.value && boxPlan(todayTransferTarget.value, transferBoxes.value))
const toPending = reactive(new Map<string, { key: string; reason: string }>())
const pendingRetry = computed(() => {
  const item = pendingTransferTarget.value
  return item && toPending.get(item.id + ':' + item.version)
})
async function transfer(item: PendingShipment, confirmed = false) {
  if (saving.value) return
  if (!item.variantId || !item.customerProduct) { validationToastKey.value++; validationToast.value = '该历史记录尚未绑定客户商品，请先编辑补选。'; return }
  if (!confirmed) {
    todayTransferTarget.value = item
    transferBoxes.value = String(toToday.pending(item)?.boxCount ?? item.boxCount)
    error.value = toToday.pending(item) ? '转入结果未确认，请按原请求重试。' : item.shipmentType === 'FBA' ? '' : storedAmountError(item)
    return
  }
  const plan = transferPlan.value
  if (!plan || plan.error) return
  saving.value = true; success.value = ''; error.value = ''
  try {
    lastTransfer.value = await executeShipment(item, beijingDate(), plan.boxCount)
    todayTransferTarget.value = undefined
    success.value = plan.remainingBoxes ? `已转入 ${plan.boxCount} 箱，剩余待发 ${plan.remainingBoxes} 箱。` : '已转入今日发货。'
    await load()
  } catch (exception) {
    error.value = exception instanceof ApiError && shipmentRejected(exception) ? exception.message : '转入结果未确认，请按原请求重试。'
  } finally { saving.value = false }
}
async function executeShipment(item: Shipment, day: string, boxes = item.boxCount): Promise<TodayShipment | undefined> {
  const identity = item.id + ':' + item.version
  if ('shipDate' in item) {
    const key = dispatchKeys.get(identity) ?? createRequestId()
    dispatchKeys.set(identity, key)
    await dashboardApi.dispatch(item.id, item.version, key)
    dispatchKeys.delete(identity)
    return
  }
  return toToday.submit(item, day, boxes)
}
function openTransferToPending(item: TodayShipment) {
  pendingTransferTarget.value = item
  transferReason.value = pendingRetry.value?.reason ?? ''
  error.value = pendingRetry.value ? '转单结果未确认，请按原请求重试。' : ''
}
function closeTransferToPending() {
  if (!saving.value) { pendingTransferTarget.value = undefined; transferReason.value = '' }
}
async function transferToPending() {
  const item = pendingTransferTarget.value
  if (saving.value) return
  if (!item || !transferReason.value.trim()) { error.value = '请输入转为待发货的原因。'; return }
  error.value = storedAmountError(item)
  if (error.value) return
  saving.value = true; error.value = ''; success.value = ''
  const identity = item.id + ':' + item.version
  const attempt = pendingRetry.value ?? { key: createRequestId(), reason: transferReason.value.trim() }
  toPending.set(identity, attempt)
  try {
    lastTransfer.value = await dashboardApi.transferToPending(item.id, item.version, attempt.reason, attempt.key)
    toPending.delete(identity); success.value = '已转为待发货。'; pendingTransferTarget.value = undefined; transferReason.value = ''; await load()
  } catch (exception) {
    if (shipmentRejected(exception)) toPending.delete(identity)
    error.value = exception instanceof ApiError && !toPending.has(identity) ? exception.message : '转单结果未确认，请按原请求重试。'
  }
  finally { saving.value = false }
}
function editingBusy() {
  return saving.value || labelEditor.value?.busy || quickEditor.value?.busy || batchDialog.value?.busy || foreignEditor.value?.busy || (orderArrangeOpen.value && orderEditor.value?.busy)
}
function unsaved() {
  return labelEditor.value?.dirty || (formOpen.value && formSnapshot() !== initialForm.value) || quickEditor.value?.dirty ||
    foreignEditor.value?.dirty || (orderArrangeOpen.value && orderEditor.value?.dirty) || batchDialog.value?.unknown ||
    (pendingTransferTarget.value && transferReason.value.trim())
}
async function guard() {
  if (editingBusy() || labelEditor.value?.pending) return false
  if (!unsaved()) return true
  return confirmAction('有未保存的修改或结果未确认的操作，确定离开吗？', { unsaved: true, discardLabel: '放弃并离开' })
}
function beforeUnload(e: BeforeUnloadEvent) {
  if (editingBusy() || labelEditor.value?.pending || unsaved()) { e.preventDefault(); e.returnValue = '' }
}
if (route?.matched) { onBeforeRouteLeave(guard); onBeforeRouteUpdate(guard) }
onBeforeUnmount(() => { loadSequence++; window.removeEventListener('beforeunload', beforeUnload) })
function statusLabel(value: string) { return ({ ACTIVE: '待发货', SHIPPED: '已发货', PENDING: '待处理', TRANSFERRED_TO_TODAY: '已转入', COMPLETED: '已完成', ARCHIVED: '已归档' } as Record<string, string>)[value] ?? value }
watch(() => [props.kind, route?.query.orderId], () => {
  lanes.clear(); lane.value = preferredLane(); workload.value = undefined
  page.value = 0; listSize.value = 20
  applied.value = defaultFilters()
  Object.assign(filters, applied.value)
  error.value = ''; success.value = ''; validationToast.value = ''
  pendingTransferTarget.value = undefined; transferReason.value = ''
  inspection.value = undefined; lastTransfer.value = undefined; quickTarget.value = undefined; batch.value = undefined
  deleteTarget.value = undefined
  todayTransferTarget.value = undefined
  dispatchTarget.value = undefined
  foreignEditorOpen.value = false; reset(); void load(false)
})
onMounted(() => {
  if (!formal) { loading.value = false; return }
  window.addEventListener('beforeunload', beforeUnload)
  if (!isProduct.value) void loadProducts()
  void load(false)
})
</script>

<template>
  <section
    class="page-stack"
    :class="{ 'shipping-maintenance': !isProduct }"
  >
    <template v-if="!formal">
      <SyntheticNotice />
      <article class="panel empty-state">
        <h2>正式工作台维护仅在密码登录模式启用</h2>
        <p>mock 模式继续提供明确标识的合成摘要，不会将模拟记录写入正式工作台。</p>
      </article>
    </template>
    <template v-else>
      <ShipmentQuickEdit
        v-if="quickTarget"
        ref="quickEditor"
        :item="quickTarget"
        @close="quickTarget = undefined"
        @saved="quickSaved"
      />
      <ShipmentBatchDialog
        v-if="batch"
        ref="batchDialog"
        :records="batch"
        :execute="executeShipment"
        :pending-transfer="toToday.pending"
        @inspect="inspect"
        @close="finishBatch"
      />
      <ShipmentRecordDialog
        v-if="inspection"
        :item="inspection.item"
        :history-first="inspection.historyFirst"
        @close="inspection = undefined"
      />
      <OrderShipmentDialog
        v-if="orderArrangeOpen && route?.query.orderId"
        ref="orderEditor"
        :key="String(route.query.orderId)"
        :order-id="String(route.query.orderId)"
        @close="closeOrderArrange"
        @saved="orderArrangementSaved"
      />
      <FbaShipmentBatchEditor
        v-if="foreignEditorOpen && kind !== 'pending-products'"
        ref="foreignEditor"
        :scope="kind"
        @close="foreignEditorOpen = false"
        @saved="foreignSaved"
      />
      <div
        v-if="isProduct"
        class="page-actions"
      >
        <RouterLink
          v-if="route?.query.orderId"
          :to="`/orders/customers/${route.query.orderId}`"
        >
          当前按来源订单筛选 · 返回订单
        </RouterLink>
        <p>{{ title }} · 共 {{ total }} 条</p><RouterLink
          class="secondary-action"
          to="/home"
        >
          返回首页
        </RouterLink>
      </div>
      <div
        v-if="!isProduct"
        class="panel material-toolbar shipment-toolbar"
      >
        <h2>{{ title }}</h2>
        <div
          v-if="!route?.query.orderId"
          class="shipment-tabs"
          role="group"
          aria-label="发货类型"
          :title="kind === 'today-shipments' ? '数字为今日待发条数，不含往日未发' : '数字为待处理条数，不受筛选条件影响'"
        >
          <button
            type="button"
            class="shipment-tab"
            :aria-pressed="!foreign"
            :disabled="saving"
            @click="switchLane('DOMESTIC')"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
            ><path d="M3 17V5h12v12H9m6-9h3l4 5v4h-2m-5 0h1" /><circle
              cx="7"
              cy="17"
              r="2"
            /><circle
              cx="18"
              cy="17"
              r="2"
            /></svg>
            国内发货<span v-if="workload">{{ workload.domestic }}</span>
            <small
              v-if="foreign && workload?.domesticOverdue"
              class="tab-overdue"
            >往日 {{ workload.domesticOverdue }}</small>
          </button>
          <button
            type="button"
            class="shipment-tab is-foreign"
            :aria-pressed="foreign"
            :disabled="saving"
            @click="switchLane('FBA')"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
            ><circle
              cx="12"
              cy="12"
              r="9"
            /><ellipse
              cx="12"
              cy="12"
              rx="4"
              ry="9"
            /><path d="M3 12h18" /></svg>
            国外发货<span v-if="workload">{{ workload.fba }}</span>
            <small
              v-if="!foreign && workload?.fbaOverdue"
              class="tab-overdue"
            >往日 {{ workload.fbaOverdue }}</small>
          </button>
        </div>
        <RouterLink
          v-if="route?.query.orderId"
          :to="`/orders/customers/${route.query.orderId}`"
        >
          当前按来源订单筛选 · 返回订单
        </RouterLink>
        <button
          v-if="overdue && applied.status !== 'OVERDUE'"
          type="button"
          class="past-alert"
          :disabled="saving"
          @click="showOverdue"
        >
          往日未发 {{ overdue }} 条
        </button>
        <button
          v-else-if="applied.status === 'OVERDUE'"
          type="button"
          class="secondary-button"
          @click="resetFilters"
        >
          返回今日待发
        </button>
        <div class="shipment-tools">
          <button
            v-if="lastTransfer"
            type="button"
            class="transfer-link"
            @click="inspect(lastTransfer)"
          >
            查看刚转入的{{ 'shipDate' in lastTransfer ? '今日发货' : '待发货' }}
          </button>
          <button
            v-if="showSelection"
            type="button"
            class="secondary-button shipment-export-button"
            :class="{ 'is-selected': selected.length > 0 }"
            :disabled="loading || saving || exporting || !selected.length"
            :aria-busy="exporting"
            @click="exportImage"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
            >
              <rect
                x="3"
                y="3"
                width="18"
                height="18"
                rx="2"
              />
              <circle
                cx="8"
                cy="8"
                r="1.5"
              />
              <path d="m3 17 5-5 4 4 4-6 5 7" />
            </svg>
            {{ exporting ? '生成图片中…' : '导出图片' }}
          </button>
          <button
            v-if="showLabels"
            type="button"
            class="secondary-button label-export"
            :disabled="loading || saving || exporting || !selected.length || selected.length > 50"
            @click="labelIds = [...selectedIds]"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
            ><path d="M12 3v12m-5-5 5 5 5-5M4 16v4h16v-4" /></svg>外箱标 PDF
          </button>
          <button
            v-if="canBatch"
            type="button"
            class="secondary-button shipment-batch-action"
            :disabled="loading || saving || exporting || !selected.length"
            @click="beginBatch"
          >
            {{ kind === 'today-shipments' ? '批量确认发货' : '批量转到今日' }}
          </button>
          <button
            type="button"
            class="new-shipment"
            :disabled="saving"
            @click="openNew"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
            ><path d="M5 12h14M12 5v14" /></svg>
            {{ route?.query.orderId ? '按订单新增待发货' : foreign ? '新增国外发货' : '新增国内发货' }}
          </button>
          <RouterLink
            class="toolbar-link return-home"
            to="/home"
          >
            返回首页
          </RouterLink>
        </div>
      </div>
      <div
        v-if="isProduct || formOpen"
        :class="isProduct ? '' : 'operation-dialog'"
        :role="isProduct ? undefined : 'dialog'"
        :aria-modal="isProduct ? undefined : true"
        aria-label="发货记录"
        @keydown.esc.stop.prevent="escapeForm"
      >
        <form
          ref="shipmentForm"
          class="panel operation-form"
          :class="{ 'operation-dialog__card shipping-editor': !isProduct }"
          @submit.prevent="save"
        >
          <button
            v-if="!isProduct"
            class="operation-dialog__close"
            type="button"
            aria-label="关闭发货弹窗"
            :disabled="saving"
            @click="requestClose"
          >
            ×
          </button>
          <h2 class="shipping-editor-title">
            {{ editing ? '编辑' : '新增' }}{{ isProduct ? '待开发产品' : kind === 'today-shipments' ? '今日发货' : '待发货' }}
          </h2>
          <div :class="isProduct ? 'shipping-editor-pass-through' : 'shipping-editor-body'">
            <template v-if="isProduct">
              <label>产品名称<input
                v-model="pendingProduct.productName"
                required
                maxlength="128"
              ></label>
              <label>预计数量（套）<input
                v-model.number="pendingProduct.expectedQuantity"
                required
                type="number"
                min="1"
              ></label>
              <label>预计完成日期<DatePicker
                v-model="pendingProduct.expectedCompletionDate"
                required
                type="date"
              /></label>
            </template>
            <template v-else>
              <ShipmentCustomerPicker
                :key="editing?.id ?? 'new'"
                compact
                :multiple="!editing"
                :existing="shipmentLines.map(line=>line.product.id)"
                :initial="editing && 'customerProduct' in editing ? editing.customerProduct : undefined"
                :product-name="editing?.productName ?? ''"
                :editing="!!editing"
                :disabled="shipment.shipmentType === 'FBA' || saving || batchStarted || Boolean(editing && 'orderAllocation' in editing && editing.orderAllocation)"
                @add="addShipmentProducts"
                @select="selectCustomerProduct"
              />
              <div
                v-if="!editing && shipmentLines.length"
                class="shipping-lines"
              >
                <table class="data-table">
                  <thead><tr><th>图片</th><th>商品 / 客户编码</th><th>发货数量<em>*</em></th><th>箱数<em>*</em></th><th>操作</th></tr></thead><tbody>
                    <tr
                      v-for="(line,index) in shipmentLines"
                      :key="line.product.id"
                    >
                      <td>
                        <CustomerProductImage
                          :product-id="line.product.productId"
                          :variant-id="line.product.variantId"
                          :alt="line.product.productName"
                        />
                      </td>
                      <td>{{ line.product.productName }}<small>{{ line.product.customerProductCode || '未填写客户编码' }}</small></td>
                      <td>
                        <input
                          v-model.number="line.quantity"
                          :aria-label="`商品${index+1}发货数量`"
                          type="number"
                          v-bind="shipmentNumberInput('数量')"
                          required
                          :disabled="saving || line.attempted"
                        > {{ shipmentUnit(line.product.priceUnit) }}
                      </td>
                      <td>
                        <input
                          v-model.number="line.boxCount"
                          :aria-label="`商品${index+1}箱数`"
                          type="number"
                          v-bind="shipmentNumberInput('箱数')"
                          required
                          :disabled="saving || line.attempted"
                        >
                      </td>
                      <td>
                        <span
                          v-if="line.done"
                          class="shipping-line-done"
                        >已添加</span><button
                          v-else-if="!line.attempted"
                          type="button"
                          class="shipping-line-remove"
                          :disabled="saving"
                          @click="shipmentLines.splice(index,1)"
                        >
                          移除
                        </button><span
                          v-else
                          :title="line.error"
                        >待重试</span>
                        <small
                          v-if="line.error"
                          class="line-error"
                        >{{ line.error }}</small>
                      </td>
                    </tr>
                  </tbody>
                </table>
                <small>共 {{ shipmentLines.length }} 项 · {{ batchStarted ? '已添加及结果未确认的商品已锁定，修改仅用于可编辑行' : '日期和备注统一应用于本次商品' }}</small>
              </div>
              <small v-if="editing && !shipment.variantId">历史记录未绑定客户商品，请明确选择；原标签不会自动归属到新客户商品。</small>
              <section
                v-if="shipment.fba"
                class="shipping-plan"
              >
                <h3>国外发货信息</h3>
                <div class="shipping-plan-fields">
                  <label>标签编码<input
                    v-model="shipment.fba.labelCode"
                    maxlength="128"
                    placeholder="如 FNSKU，选填"
                  ></label>
                  <label>每箱装量<input
                    v-model.number="shipment.fba.unitsPerBox"
                    type="number"
                    v-bind="shipmentNumberInput('每箱装量')"
                    placeholder="选填"
                  ></label>
                  <template v-if="shipment.fba.details">
                    <label>店铺<input
                      v-model="shipment.fba.details.merchant"
                      maxlength="128"
                    ></label>
                  </template>
                </div>
              </section>
              <section class="shipping-plan">
                <h3>发货安排</h3><div class="shipping-plan-fields">
                  <label
                    v-if="kind === 'today-shipments'"
                    class="shipping-date-readonly"
                  >发货日期<span>{{ shipment.date || beijingDate() }} · {{ editing ? '原安排日期' : '按今日安排' }}</span></label>
                  <label v-if="kind !== 'today-shipments'">{{ dateLabel }}<DatePicker
                    v-model="shipment.date"
                    :disabled="saving || batchFrozen"
                    required
                    type="date"
                  /></label>
                  <label v-if="kind !== 'today-shipments'">最晚发货日期<DatePicker
                    v-model="latestShipDate"
                    :disabled="saving || batchFrozen"
                    required
                    type="date"
                    :min="shipment.date"
                  /></label>
                  <label v-if="editing">发货数量（{{ shipmentUnit(editingUnit) }}）<input
                    v-model.number="shipment.quantity"
                    required
                    type="number"
                    v-bind="shipmentNumberInput('数量')"
                  ></label>
                  <label v-if="editing">箱数<input
                    v-model.number="shipment.boxCount"
                    required
                    type="number"
                    v-bind="shipmentNumberInput('箱数')"
                  ></label>
                  <label v-if="editing && kind === 'today-shipments'">更正原因<input
                    v-model="correctionReason"
                    maxlength="500"
                  ></label>
                </div>
              </section>
            </template>
            <SingleFileUpload
              v-if="isProduct"
              deferred
              title="产品图案"
              accept=".png,.jpg,.jpeg,.webp"
              :max-mb="5"
              :disabled="saving"
              :upload="chooseImage"
            />
            <div
              v-if="isProduct"
              class="dashboard-image-preview"
            >
              <img
                v-if="previewUrl"
                :src="previewUrl"
                alt="待上传产品图案"
              ><AuthenticatedDashboardImage
                v-else
                :image-id="imageId || undefined"
                alt="当前产品图案"
              />
            </div>
            <ShipmentRemarkEditor
              v-if="!isProduct"
              v-model="shipment.remark"
              v-model:format="shipment.remarkFormat"
              :foreign="!!shipment.fba"
              :disabled="saving || batchFrozen"
            />
            <label
              v-else
              class="form-wide shipping-remark"
            >备注<textarea
              v-model="pendingProduct.remark"
              :disabled="saving || batchFrozen"
              maxlength="500"
              rows="2"
              placeholder="选填，如包装要求、发货注意事项"
            /></label>
            <p
              v-if="(amountError || error) && !isProduct"
              class="data-state data-state--error form-wide"
              role="alert"
            >
              {{ amountError || error }}
            </p>
          </div>
          <div class="operation-form__actions ui-dialog-actions">
            <button
              class="shipping-save"
              :disabled="saving || !!amountError"
              type="submit"
            >
              {{ saving ? saveProgress || '保存中…' : '保存' }}
            </button>
            <button
              v-if="editing || !isProduct"
              class="secondary-button"
              type="button"
              :disabled="saving"
              @click="requestClose"
            >
              取消
            </button>
          </div>
        </form>
      </div>
      <form
        class="panel dashboard-filters"
        :class="{ 'filter-panel shipment-filters': !isProduct }"
        @submit.prevent="submitFilters"
      >
        <label class="keyword-filter">关键字<input
          v-model="filters.keyword"
          maxlength="128"
          :placeholder="isProduct ? '搜索产品名称' : foreign ? '商品、SKU、店铺、标签或备注' : '客户、订单号、商品、SKU 或备注'"
        ></label>
        <label>状态<select
          v-model="filters.status"
          v-single-select
        >
          <template v-if="isProduct">
            <option value="">全部</option><option value="PENDING">待处理</option><option value="COMPLETED">已完成</option>
          </template>
          <template v-else-if="kind === 'pending-shipments'">
            <option value="PENDING">待处理</option><option value="TRANSFERRED_TO_TODAY">已转入</option>
          </template>
          <template v-else>
            <option value="TODAY">今日待发</option><option value="OVERDUE">往日未发</option><option value="SHIPPED">已发货</option>
          </template>
          <option value="ARCHIVED">已归档</option>
        </select></label>
        <label class="date-range-filter">日期范围<DatePicker
          v-model="filters.from"
          v-model:end="filters.to"
          range
          type="date"
        /></label>
        <button
          type="submit"
          :disabled="loading"
        >
          筛选
        </button>
        <button
          v-if="!isProduct"
          type="button"
          class="filter-reset-button"
          :disabled="loading"
          @click="resetFilters"
        >
          重置
        </button>
        <small
          v-if="!isProduct && !loading && !listError"
          class="result-count"
        >{{ filtersChanged ? '条件未应用 · ' : '' }}共 {{ total }} 条</small>
      </form>
      <div
        v-if="selected.length"
        class="selection-summary"
        role="status"
      >
        <strong>已选 {{ selected.length }} 条</strong>
        <span>{{ shipmentQuantitySummary(selected) }}</span><span>{{ selectedBoxes }} 箱</span>
        <span
          v-if="showLabels && selected.length > 50"
          class="selection-warning"
        >每次最多导出 50 条外箱标</span>
        <button
          type="button"
          :disabled="exporting"
          @click="selectedIds = []"
        >
          取消选择
        </button>
      </div>
      <div
        v-if="!isProduct && productsFailed"
        class="shipment-notice"
        role="status"
      >
        商品资料加载失败，部分图片和说明书暂不可用。<button
          type="button"
          @click="loadProducts"
        >
          重试加载资料
        </button>
      </div>
      <SuccessToast :message="success" />
      <SuccessToast
        :key="validationToastKey"
        :message="validationToast"
        tone="error"
      />
      <p
        v-if="error && !formOpen"
        class="data-state data-state--error"
        role="alert"
      >
        {{ error }}
      </p>
      <p
        v-if="loading"
        class="data-state"
      >
        正在加载…
      </p>
      <div
        v-else-if="listError"
        class="panel data-state data-state--error"
        role="alert"
      >
        {{ listError }} <button
          type="button"
          @click="load(false)"
        >
          重新加载
        </button>
      </div>
      <article
        v-else-if="!items.length"
        class="panel empty-state"
      >
        <h2>{{ isProduct ? '暂无记录' : foreign ? '暂无国外发货记录' : '暂无国内发货记录' }}</h2>
        <p v-if="!isProduct && (applied.keyword || applied.from || applied.to || applied.status !== defaultFilters().status)">
          当前条件下没有记录。<button
            type="button"
            class="clear-search"
            @click="resetFilters"
          >
            清除筛选
          </button>
        </p>
      </article>
      <article
        v-else
        ref="listPanel"
        class="panel table-panel"
      >
        <div class="table-scroll">
          <TableViewport>
            <table
              class="data-table"
              :class="{ 'shipment-worklist-table': !isProduct, 'shipment-worklist-table--foreign': foreign }"
            >
              <thead>
                <tr>
                  <th
                    v-if="showSelection"
                    class="check-col"
                  >
                    <input
                      type="checkbox"
                      :aria-label="canBatch ? '全选本页可处理记录' : '全选本页可导出记录'"
                      :checked="allSelected"
                      :indeterminate="!!selectedIds.length && !allSelected"
                      :disabled="exporting || !eligible.length"
                      @change="toggleSelection"
                    >
                  </th>
                  <template v-if="isProduct">
                    <th>预计完成日期</th><th>产品图片</th><th>产品</th><th>数量</th><th>箱数</th><th>备注</th><th>状态</th><th>更新时间</th><th>操作</th>
                  </template>
                  <template v-else>
                    <th class="date-col">
                      {{ dateLabel }}
                    </th>
                    <th class="product-col">
                      {{ foreign ? '商品 / 标签编码' : '商品 / SKU' }}
                    </th>
                    <th class="logistics-col">
                      {{ foreign ? '店铺' : '客户 / 来源订单' }}
                    </th>
                    <th class="number-col">
                      数量
                    </th><th class="number-col box-col">
                      箱数
                    </th>
                    <th>备注 / 特殊需求</th><th class="files-col">
                      标签 / 说明书
                    </th>
                    <th class="time-col">
                      状态 / 最晚发货
                    </th><th class="shipping-actions-cell">
                      操作
                    </th>
                  </template>
                </tr>
              </thead><tbody>
                <tr
                  v-for="(item, index) in items"
                  :key="item.id"
                  :class="{ 'shipment-row--selected': selectedIds.includes(item.id) }"
                >
                  <td
                    v-if="showSelection"
                    class="check-col"
                  >
                    <input
                      v-model="selectedIds"
                      type="checkbox"
                      :value="item.id"
                      :disabled="exporting || !selectable(item)"
                      :aria-label="'选择 ' + item.productName"
                      :title="selectable(item) ? '选择本条记录' : '请先编辑补选客户商品'"
                    >
                  </td>
                  <td
                    v-if="dateRowspan(index)"
                    class="shipment-date-cell"
                    :rowspan="dateRowspan(index)"
                  >
                    {{ itemDate(item) }}
                  </td>
                  <template v-if="'expectedQuantity' in item">
                    <td>
                      <AuthenticatedDashboardImage
                        :image-id="item.imageId"
                        :alt="item.productName"
                      />
                    </td>
                    <td class="shipment-product-cell">
                      <ProductName :text="item.productName" />
                    </td>
                    <td>{{ item.expectedQuantity.toLocaleString() }} {{ shipmentUnit(item.quantityUnit) }}</td>
                    <td>—</td><td class="worklist-remark">
                      {{ item.remark || '—' }}
                    </td>
                    <td>{{ statusLabel(item.status) }}</td><td>{{ localDateTime(item.updatedAt) }}</td>
                  </template>
                  <template v-else>
                    <td>
                      <div class="shipment-identity">
                        <div class="shipment-thumbnail">
                          <span v-if="productsLoading">加载图片…</span>
                          <ShipmentProductImage
                            v-else
                            :product-id="item.productId"
                            :variant-id="item.variantId"
                            :product="products.find(product => product.id === item.productId)"
                            :alt="item.productName"
                          />
                        </div>
                        <div>
                          <ProductName
                            :text="item.productName"
                            :styles="item.namePresentation?.styles"
                            :highlighted="item.namePresentation?.highlighted"
                          />
                          <small
                            v-if="foreign"
                            class="label-code"
                            :class="{ 'shipment-missing-label': !item.fba?.labelCode }"
                          >标签编码：{{ item.fba?.labelCode || '待填写' }}</small>

                          <small>{{ item.variantId ? `SKU：${item.productCode}` : '历史父体记录 · 待补选 SKU' }}</small>
                        </div>
                      </div>
                    </td>
                    <td
                      v-if="!foreign"
                      class="shipment-customer"
                    >
                      <strong>{{ item.customerProduct?.customerName || '未绑定客户' }}</strong>
                      <small v-if="item.customerProduct?.customerProductCode">编码 {{ item.customerProduct.customerProductCode }}</small>
                      <small v-if="item.orderAllocation"><RouterLink :to="`/orders/customers/${item.orderAllocation.orderId}`">{{ item.orderAllocation.orderNumber }}</RouterLink></small>
                    </td>
                    <td
                      v-else
                      class="shipment-logistics"
                    >
                      <template v-if="item.fba">
                        <strong>{{ logistics(item.fba).merchant || '未填店铺' }}</strong>
                      </template>
                      <span v-else>物流信息待补充</span>
                    </td>
                    <td
                      class="shipment-stats"
                      colspan="2"
                    >
                      <div class="shipment-figures">
                        <span class="number-col"><strong>{{ item.quantity.toLocaleString('zh-CN') }}</strong> {{ shipmentUnit(item.quantityUnit) }}</span>
                        <span class="number-col box-col"><strong>{{ item.boxCount }}</strong> 箱</span>
                      </div>
                      <small v-if="item.fba">{{ item.fba.unitsPerBox == null ? '每箱装量未填' : '每箱 ' + item.fba.unitsPerBox + ' ' + shipmentUnit(item.quantityUnit) }}</small>
                    </td>
                    <td class="worklist-remark">
                      <ShipmentRemark
                        :text="item.remark"
                        :format="item.remarkFormat"
                      />
                      <small v-if="separateRequirements(item)">特殊需求：{{ item.customerProduct?.requirements }}</small>
                    </td>
                    <td v-if="kind !== 'pending-products'">
                      <ShipmentDocuments
                        :key="`${item.id}:${'variantId' in item ? item.variantId : ''}:${'customerProduct' in item ? item.customerProduct?.id : ''}`"
                        :shipment-id="item.id"
                        :scope="kind"
                        :product="documentProducts.find(product => 'productId' in item && product.id === item.productId)"
                        :variant-id="'variantId' in item ? item.variantId : undefined"
                        :editable="kind === 'today-shipments' && item.status === 'ACTIVE' && 'variantId' in item && !!item.variantId && 'customerProduct' in item && !!item.customerProduct"
                        product-error="无法读取说明书"
                      />
                    </td>
                    <td class="shipment-timing">
                      <span
                        class="shipment-state"
                        :class="{ 'is-current': item.status === activeStatus, 'is-done': item.status === 'SHIPPED' || item.status === 'TRANSFERRED_TO_TODAY' }"
                      >{{ item.status === 'ACTIVE' ? applied.status === 'OVERDUE' ? '往日未发' : '今日待发' : statusLabel(item.status) }}</span>
                      <small
                        class="deadline"
                        :class="{ 'is-late': item.status === activeStatus && localDate(item.latestShipAt) < beijingDate() }"
                      >
                        <span v-if="item.status === activeStatus && localDate(item.latestShipAt) < beijingDate()">已逾期</span>
                        <time :datetime="localDate(item.latestShipAt)">{{ localDate(item.latestShipAt) }}</time>
                      </small>
                    </td>
                  </template>
                  <td
                    class="table-actions"
                    :class="{ 'shipping-actions-cell': !isProduct }"
                  >
                    <div v-if="isProduct">
                      <button
                        v-if="item.status === activeStatus"
                        type="button"
                        :disabled="saving"
                        @click="edit(item)"
                      >
                        编辑
                      </button>
                      <button
                        type="button"
                        @click="showHistory(item)"
                      >
                        历史
                      </button>
                      <button
                        v-if="item.status === 'PENDING'"
                        type="button"
                        @click="complete(item as PendingProduct)"
                      >
                        完成
                      </button>
                      <button
                        v-if="item.status === activeStatus"
                        type="button"
                        class="danger-button"
                        :disabled="saving"
                        @click="archive(item)"
                      >
                        归档
                      </button>
                    </div>
                    <div
                      v-else
                      class="shipping-action-buttons"
                    >
                      <button
                        v-if="item.status === 'ACTIVE'"
                        type="button"
                        :disabled="saving"
                        class="shipment-primary"
                        @click="openDispatch(item as TodayShipment)"
                      >
                        确认发货
                      </button>
                      <button
                        v-if="item.status === 'PENDING'"
                        type="button"
                        :disabled="saving"
                        class="shipment-primary"
                        @click="transfer(item as PendingShipment)"
                      >
                        转到今日发货
                      </button>
                      <button
                        v-if="item.status === activeStatus && 'variantId' in item && item.variantId && item.customerProduct"
                        type="button"
                        class="quick-edit"
                        :disabled="saving"
                        title="快速编辑数量、箱数和备注"
                        @click="quickTarget = item"
                      >
                        快速编辑
                      </button>
                      <button
                        v-else-if="item.status === activeStatus"
                        type="button"
                        :disabled="saving"
                        @click="edit(item)"
                      >
                        编辑
                      </button>
                      <button
                        v-else
                        type="button"
                        :disabled="saving"
                        @click="inspect(item)"
                      >
                        详情
                      </button>
                      <RowMoreActions :label="item.productName + ' 更多操作'">
                        <button
                          v-if="item.status === activeStatus && 'variantId' in item && item.variantId && item.customerProduct"
                          type="button"
                          :disabled="saving"
                          @click="edit(item)"
                        >
                          编辑
                        </button>
                        <button
                          v-if="item.status === activeStatus"
                          type="button"
                          :disabled="saving"
                          @click="inspect(item)"
                        >
                          查看详情
                        </button>
                        <button
                          v-if="showLabels && 'customerProduct' in item && item.customerProduct && item.status !== 'ARCHIVED'"
                          type="button"
                          :disabled="saving"
                          @click="labelIds = [item.id]"
                        >
                          外箱标 PDF
                        </button>
                        <button
                          v-if="item.status === 'ACTIVE'"
                          type="button"
                          :disabled="saving"
                          @click="openTransferToPending(item)"
                        >
                          转为待发货
                        </button>
                        <button
                          type="button"
                          class="shipment-history-button"
                          :disabled="saving"
                          @click="showHistory(item)"
                        >
                          历史
                        </button>
                        <button
                          v-if="item.status === activeStatus || item.status === 'TRANSFERRED_TO_TODAY'"
                          type="button"
                          class="shipping-delete-button"
                          :disabled="saving"
                          @click="archive(item)"
                        >
                          删除
                        </button>
                      </RowMoreActions>
                    </div>
                  </td>
                </tr>
              </tbody>
            </table>
          </TableViewport>
        </div>
      </article>
      <ListPagination
        v-if="!listError"
        v-model:page-size="listSize"
        :page="page + 1"
        :total="total"
        :disabled="loading"
        @update:page="page = $event - 1; load(false)"
      />
      <ShipmentImageExport
        v-if="!isProduct"
        ref="imageExport"
      />
      <CartonLabelExport
        v-if="labelIds"
        ref="labelEditor"
        :shipment-ids="labelIds"
        @close="labelIds = undefined"
      />
      <div
        v-if="pendingTransferTarget"
        class="operation-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="transfer-pending-title"
        @click.self="closeTransferToPending"
        @keydown.esc="closeTransferToPending"
      >
        <form
          class="panel operation-form operation-dialog__card operation-dialog__card--compact shipment-transfer-dialog"
          @submit.prevent="transferToPending"
        >
          <button
            type="button"
            class="operation-dialog__close"
            aria-label="关闭转为待发货弹窗"
            :disabled="saving"
            @click="closeTransferToPending"
          >
            ×
          </button>
          <h2
            id="transfer-pending-title"
            class="form-wide"
          >
            转为待发货
          </h2>
          <p class="form-wide shipment-transfer-summary">
            产品名：{{ pendingTransferTarget.productName }}
          </p>
          <label class="form-wide">转为待发货原因<input
            v-model="transferReason"
            :disabled="saving || !!pendingRetry"
            maxlength="500"
            placeholder="请输入转为待发货的原因"
            autofocus
          ></label>
          <div class="form-footer form-wide">
            <button
              type="button"
              class="secondary-button"
              :disabled="saving"
              @click="closeTransferToPending"
            >
              取消
            </button>
            <button
              type="submit"
              :disabled="saving || !transferReason.trim()"
            >
              {{ saving ? '处理中…' : '确认转为待发货' }}
            </button>
          </div>
          <p
            v-if="error"
            class="data-state data-state--error form-wide"
            role="alert"
          >
            {{ error }}
          </p>
        </form>
      </div>
    </template>
    <div
      v-if="todayTransferTarget"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      aria-labelledby="transfer-today-title"
      @click.self="!saving && (todayTransferTarget = undefined)"
      @keydown.esc="!saving && (todayTransferTarget = undefined)"
    >
      <form
        class="panel operation-form operation-dialog__card operation-dialog__card--compact shipment-transfer-dialog"
        @submit.prevent="transfer(todayTransferTarget, true)"
      >
        <button
          type="button"
          class="operation-dialog__close"
          aria-label="关闭转到今日发货弹窗"
          :disabled="saving"
          @click="todayTransferTarget = undefined"
        >
          ×
        </button>
        <h2
          id="transfer-today-title"
          class="form-wide"
        >
          转到今日发货
        </h2>
        <p class="form-wide shipment-transfer-summary">
          <template v-if="todayTransferTarget.shipmentType === 'FBA'">
            <strong>{{ todayTransferTarget.productName }}</strong><br>SKU：{{ todayTransferTarget.productCode }}
            <br>客户：{{ todayTransferTarget.customerProduct?.customerName || '未绑定' }}
            <br>备注：<ShipmentRemark
              :text="todayTransferTarget.remark"
              :format="todayTransferTarget.remarkFormat"
            />
          </template>
          <template v-else>
            客户：{{ todayTransferTarget.customerProduct?.customerName || '未绑定' }}<br>产品名：{{ todayTransferTarget.productName }}<br>发货数量：{{ todayTransferTarget.quantity }} {{ shipmentUnit(todayTransferTarget.quantityUnit) }} · 发货箱数：{{ todayTransferTarget.boxCount }}
          </template>
        </p>
        <ShipmentTransferBoxes
          v-if="todayTransferTarget.shipmentType === 'FBA'"
          v-model="transferBoxes"
          class="form-wide"
          :item="todayTransferTarget"
          :disabled="saving || !!toToday.pending(todayTransferTarget)"
        />
        <p class="form-wide">
          {{ todayTransferTarget.shipmentType === 'FBA' ? '转入后将从待发货中扣减本次数量。实际发出时，请在今日发货中确认。' : '确认后将加入今天的发货安排，待发货记录保留转移历史，不代表已实际发运。' }}
        </p>
        <p
          v-if="error"
          class="form-wide data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p>
        <div class="form-footer form-wide">
          <button
            type="button"
            class="secondary-button"
            :disabled="saving"
            @click="todayTransferTarget = undefined"
          >
            取消
          </button>
          <button
            type="submit"
            :disabled="saving || !!transferPlan?.error"
          >
            {{ saving ? '处理中…' : '确认转到今日发货' }}
          </button>
        </div>
      </form>
    </div>
    <div
      v-if="deleteTarget"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      aria-labelledby="delete-shipment-title"
      @click.self="!saving && (deleteTarget = undefined)"
      @keydown.esc="!saving && (deleteTarget = undefined)"
    >
      <form
        class="panel operation-form operation-dialog__card operation-dialog__card--compact shipment-transfer-dialog"
        @submit.prevent="archive(deleteTarget, true)"
      >
        <button
          type="button"
          class="operation-dialog__close"
          aria-label="关闭删除弹窗"
          :disabled="saving"
          @click="deleteTarget = undefined"
        >
          ×
        </button>
        <h2 id="delete-shipment-title">
          确认删除发货记录？
        </h2>
        <p class="form-wide shipment-transfer-summary">
          产品名：{{ deleteTarget.productName }}<br>日期：{{ itemDate(deleteTarget) }}
        </p>
        <p class="form-wide">
          删除后，该记录将从列表移除。{{ kind === 'pending-shipments' && deleteTarget.status === 'TRANSFERRED_TO_TODAY' ? '已转入的今日发货记录不受影响。' : '' }}
        </p>
        <p
          v-if="error"
          class="form-wide data-state data-state--error"
          role="alert"
        >
          {{ error }}
        </p>
        <div class="form-footer form-wide">
          <button
            type="button"
            class="secondary-button"
            :disabled="saving"
            @click="deleteTarget = undefined"
          >
            取消
          </button><button
            type="submit"
            class="danger-button"
            :disabled="saving"
          >
            {{ saving ? '删除中…' : '确认删除' }}
          </button>
        </div>
      </form>
    </div>
    <div
      v-if="dispatchTarget"
      class="operation-dialog"
      role="dialog"
      aria-modal="true"
      aria-label="确认发货"
      @keydown.esc="closeDispatch"
    >
      <form
        class="panel operation-form operation-dialog__card operation-dialog__card--compact"
        @submit.prevent="confirmDispatch"
      >
        <button
          class="operation-dialog__close"
          type="button"
          aria-label="关闭发货确认"
          :disabled="saving"
          @click="closeDispatch"
        >
          ×
        </button>
        <h2 class="form-wide">
          确认已发货？
        </h2>
        <p class="form-wide shipment-transfer-summary">
          客户：{{ dispatchTarget.customerProduct?.customerName || '未绑定' }}<br>产品名：{{ dispatchTarget.productName }}<br>SKU：{{ dispatchTarget.productCode }}<br>原计划发货日期：{{ dispatchTarget.shipDate }}<br>发货数量：{{ dispatchTarget.quantity }} {{ shipmentUnit(dispatchTarget.quantityUnit) }} · 发货箱数：{{ dispatchTarget.boxCount }} 箱<br>备注：<ShipmentRemark
            :text="dispatchTarget.remark"
            :format="dispatchTarget.remarkFormat"
          />
        </p>
        <p class="form-wide">
          确认后将按实际确认日期（北京时间）计入发货统计，保留原计划日期。不扣减库存、不触发物流下单，确认后不可编辑或删除。请确认货物确已发出。
        </p>
        <p
          v-if="dispatchError"
          class="data-state data-state--error form-wide"
          role="alert"
        >
          {{ dispatchError }}
        </p>
        <button
          type="button"
          class="secondary-button"
          :disabled="saving"
          @click="closeDispatch"
        >
          取消
        </button>
        <button
          type="submit"
          :disabled="saving"
        >
          {{ saving ? '确认中…' : '确认已发货' }}
        </button>
      </form>
    </div>
    <UnsavedChangesDialog
      v-if="discardOpen"
      @keep="discardOpen = false"
      @discard="reset"
    />
  </section>
</template>

<style scoped>
.shipping-editor-pass-through{display:contents}
.shipping-delete-button { color: #b42318 !important; }
.shipping-editor.operation-form{display:flex;flex-direction:column;gap:0;padding:0;width:min(860px,calc(100vw - 24px));max-width:calc(100vw - 24px);max-height:calc(100dvh - 32px);overflow:hidden;border-radius:8px}.shipping-editor .shipping-editor-title{flex:none;margin:0;padding:14px 48px 14px 18px;border-bottom:1px solid var(--line);font-size:16px}.shipping-editor-body{overflow:auto;min-height:0;padding:16px 18px;display:grid;gap:16px;overscroll-behavior:contain}.shipping-plan{border:1px solid var(--line);padding:12px;border-radius:5px}.shipping-plan h3{margin:0 0 12px;font-size:14px}.shipping-plan-fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px 16px}.shipping-editor label{display:flex;flex-direction:column;gap:6px;min-width:0;font-size:13px}.shipping-editor input,.shipping-editor textarea{width:100%;box-sizing:border-box;border:1px solid var(--line);border-radius:4px;padding:8px 10px;font:inherit}.shipping-editor input{height:40px}.shipping-editor textarea{min-height:64px;resize:vertical}.shipping-date-readonly span{height:40px;display:flex;align-items:center;border-radius:4px;background:#f7f9fc;padding:0 10px;color:#64748b;font-size:13px}.shipping-editor .operation-form__actions{flex:none;border-top:1px solid var(--line);padding:12px 18px;margin:0;display:flex;justify-content:flex-end;gap:8px}.shipping-editor .shipping-save{order:2;background:#21834a!important;color:white!important;min-width:88px}.shipping-editor .data-state--error{margin:0}.shipping-editor :deep(.shipment-customer-picker){grid-column:auto}.shipping-editor .shipping-remark{grid-column:auto}@media(max-width:600px){.shipping-editor-body{padding:12px}.shipping-plan-fields{grid-template-columns:1fr}.shipping-editor .shipping-editor-title{padding:12px 44px 12px 12px}}
</style>

<style scoped>
.shipping-lines{min-width:0;overflow:auto}.shipping-lines table{min-width:620px;width:100%}.shipping-lines th{font-size:12px;white-space:nowrap}.shipping-lines td{font-size:13px;vertical-align:middle}.shipping-lines td:nth-child(3){width:140px}.shipping-lines td:nth-child(4){width:110px}.shipping-lines td:last-child{width:70px}.shipping-lines small{display:block;color:var(--muted);font-size:12px;margin-top:6px}.shipping-lines em{color:#c24141;font-style:normal;margin-left:3px}.shipping-line-done{color:#21834a}.shipping-lines .shipping-line-remove{background:#fff1f2;color:#b42335;border:1px solid #f1ccd1;border-radius:4px;padding:5px 10px;font-size:12px;min-height:28px}
</style>

<style scoped>
.shipping-maintenance .shipping-editor.operation-form{width:min(1120px,calc(100vw - 24px))}
.shipping-editor .shipping-editor-body{display:flex;flex-direction:column;gap:14px}
.shipping-editor .shipping-editor-body>*{flex:none}
.shipping-editor .shipping-lines{min-height:180px;max-height:none;overflow-x:auto;overflow-y:visible}
.shipping-maintenance .shipping-editor .shipping-lines .data-table{min-width:760px;width:100%}
.shipping-editor .shipping-lines td:nth-child(2){min-width:240px;white-space:normal}
.shipping-editor .shipping-lines input{min-width:90px}
</style>

<style scoped src="../styles/shipmentMaintenance.css"></style>
