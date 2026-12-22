<script setup lang="ts">
import { storedAmountError } from '@/ui/shipmentAmounts'
import ShipmentTransferBoxes from '@/components/ShipmentTransferBoxes.vue'
import { boxPlan, useShipmentTransfer } from '@/ui/shipmentTransfer'
import { shipmentRejected } from '@/ui/shipmentRetry'
import ShipmentRemark from "@/components/ShipmentRemark.vue"
import AccessDialog from '@/components/AccessDialog.vue'
import { ApiError } from '@/api/client'
import { createRequestId } from '@/utils/requestId'
import { shipmentUnit } from '@/ui/shipmentUnits'
import DevelopmentImage from '@/components/development/DevelopmentImage.vue'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import { beijingDateTime, beijingDate } from '@/utils/dateTime'


import DashboardPurchaseReceipts from '@/components/DashboardPurchaseReceipts.vue'

import { stateNames } from '@/api/launch'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'

import { dashboardApi, loadDashboardSummary, type DashboardHomeItem as DashboardItem, type DashboardKind, type DashboardSummaryItem, type HomeSlice, type HomePendingProduct, type PendingShipment, type TodayShipment } from '@/api/dashboard'
import AuthenticatedDashboardImage from '@/components/AuthenticatedDashboardImage.vue'
import ShipmentProductImage from '@/components/ShipmentProductImage.vue'
import HomeShipmentBoard from '@/components/HomeShipmentBoard.vue'
import { foreignShipmentFamilies } from '@/utils/homeShipmentGroups'
import TableViewport from '@/components/TableViewport.vue'
import ContinuousWorklist from '@/components/ContinuousWorklist.vue'
import { runtimeConfig } from '@/config/runtime'
import { session } from '@/state/session'
import CartonLabelExport from '@/components/CartonLabelExport.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import ShipmentImageExport from '@/components/ShipmentImageExport.vue'

const purchaseActive = ref(false), purchaseCount = ref<number>(), purchaseBusy = ref(false)
const purchaseList = ref<InstanceType<typeof DashboardPurchaseReceipts>>()
const formal = runtimeConfig.authMode === 'password'
const summaries = ref<DashboardSummaryItem[]>([]); const loading = ref(true); const errorMessage = ref('')
const active = ref<DashboardKind>('today-shipments'); const previewId = ref('')
const slices = ref<Record<DashboardKind, HomeSlice<DashboardItem> | null>>({
  'today-shipments': null, 'pending-shipments': null, 'pending-products': null,
})
const tabs: Array<{ kind: DashboardKind; label: string; route: string; empty: string }> = [
  { kind: 'today-shipments', label: '今日发货', route: '/dashboard-maintenance/today-shipments', empty: '今日暂无发货安排' },
  { kind: 'pending-shipments', label: '待发货', route: '/dashboard-maintenance/pending-shipments', empty: '暂无待发货记录' },
  { kind: 'pending-products', label: '新品待开发', route: '/product-development', empty: '暂无待开发项目' },
]
const currentTab = computed(() => tabs.find(tab => tab.kind === active.value) ?? tabs[0]!)
const currentSlice = computed(() => slices.value[active.value])
const shipmentItems = computed(() => (currentSlice.value?.items ?? []) as (TodayShipment | PendingShipment)[])
const shipmentBoard = ref<InstanceType<typeof HomeShipmentBoard>>()
// Reminders only navigate the loaded list. Selection and export still use the entire tab.
const reminders = computed(() => {
  const today = slices.value['today-shipments']
  const pending = slices.value['pending-shipments']
  const now = Date.now()
  return {
    'today-shipments': {
      label: '今天截止',
      ids: new Set(today?.items.filter(item => 'latestShipAt' in item && beijingDate(item.latestShipAt) === today.businessDate).map(item => item.id)),
    },
    'pending-shipments': {
      label: '已超时',
      ids: new Set(pending?.items.filter(item => 'latestShipAt' in item && now > new Date(item.latestShipAt).getTime()).map(item => item.id)),
    },
    'pending-products': null,
  }
})
async function locateDeadline(kind: DashboardKind) {
  const reminder = reminders.value[kind]
  if (!reminder?.ids.size || purchaseBusy.value || loading.value) return
  purchaseActive.value = false
  active.value = kind
  await nextTick()
  shipmentBoard.value?.locate(reminder.ids)
}
let loadSequence = 0
const canDispatch = computed(() => session.canAccess(['dashboard.shipments.manage']))
const selectedIds = ref<string[]>([])
const dispatchTarget = ref<TodayShipment[]>(); const dispatchKeys = new Map<string, string>()
const dispatching = ref(false), dispatchError = ref(''), dispatchSuccess = ref('')
const transferTarget = ref<PendingShipment>()
const transferring = ref(false), transferError = ref(''), transferSuccess = ref('')
const transfer = useShipmentTransfer()
const transferBoxes = ref('')
const transferPlan = computed(() => transferTarget.value && boxPlan(transferTarget.value, transferBoxes.value))
function openTransfer(item: PendingShipment) {
  if (!canDispatch.value || transferring.value || item.status !== 'PENDING' || !item.variantId || !item.customerProduct) return
  transferTarget.value = { ...item }
  const retry = transfer.pending(item)
  transferBoxes.value = String(retry?.boxCount ?? item.boxCount)
  transferError.value = retry ? '转入结果未确认，请按原箱数重试。' : item.shipmentType === 'FBA' ? '' : storedAmountError(item)
  transferSuccess.value = ''
}
async function confirmTransfer() {
  const item = transferTarget.value
  const plan = transferPlan.value
  if (!item || !plan || plan.error || transferring.value || !canDispatch.value) return
  transferring.value = true; transferError.value = ''
  try {
    const result = await transfer.submit(item, beijingDate(), plan.boxCount)
    ++loadSequence
    const pending = slices.value['pending-shipments']
    if (pending && plan.remainingBoxes > 0) {
      pending.items = pending.items.map(row => row.id === item.id
        ? { ...item, quantity: plan.remainingQuantity, boxCount: plan.remainingBoxes, version: item.version + 1 }
        : row)
    } else if (pending) {
      pending.items = pending.items.filter(row => row.id !== item.id)
      pending.totalCount = Math.max(0, pending.totalCount - 1)
    }
    const today = slices.value['today-shipments']
    if (today && today.businessDate === result.shipDate && !today.items.some(row => row.id === result.id)) {
      today.items.unshift(result); today.totalCount += 1
    }
    transferTarget.value = undefined; transferSuccess.value = plan.remainingBoxes
      ? `已转入 ${plan.boxCount} 箱，剩余待发 ${plan.remainingBoxes} 箱。` : '已转入今日发货，请在今日发货中查看。'
    await load(true)
  } catch (e) { transferError.value = e instanceof ApiError && shipmentRejected(e) ? e.message : '转入结果暂未确认，请重试确认本次操作。' }
  finally { transferring.value = false }
}
const todayItems = computed(() => (slices.value['today-shipments']?.items ?? []) as TodayShipment[])
const selectableShipments = computed(() => {
  const rows = todayItems.value.filter(item => item.variantId && item.customerProduct)
  return [...rows.filter(row => row.shipmentType !== 'FBA'), ...foreignShipmentFamilies(rows).flatMap(group => group.items)]
})
const selectedShipments = computed(() => selectableShipments.value.filter(item => selectedIds.value.includes(item.id)))
const selectedShipmentType = computed(() => selectedShipments.value.length ? (selectedShipments.value[0]!.shipmentType === 'FBA' ? '国外' : '国内') : '')
const labelIds = ref<string[]>()
const imageExport = ref<InstanceType<typeof ShipmentImageExport>>()
const exporting = computed(() => !!imageExport.value?.busy)
function toggleSelection(id: string) {
  if (exporting.value || dispatching.value || loading.value) return
  const item = selectableShipments.value.find(item => item.id === id)
  if (!item) return
  if (selectedIds.value.includes(id)) { selectedIds.value = selectedIds.value.filter(value => value !== id); return }
  const sameType = selectedShipments.value.filter(row => (row.shipmentType === 'FBA') === (item.shipmentType === 'FBA'))
  selectedIds.value = [...sameType.map(row => row.id), id]
}
function selectAll(type: 'DOMESTIC' | 'FBA') {
  if (exporting.value || dispatching.value || loading.value) return
  const items = selectableShipments.value.filter(item => (item.shipmentType === 'FBA') === (type === 'FBA'))
  if (!items.length) return
  selectedIds.value = items.every(item => selectedIds.value.includes(item.id)) ? [] : items.map(item => item.id)
}
function exportImage() {
  if (active.value !== 'today-shipments' || loading.value || dispatching.value) return
  void imageExport.value?.open(selectedShipments.value, '今日发货', slices.value['today-shipments']?.businessDate)
}
watch(active, () => {
  imageExport.value?.close()
  selectedIds.value = []
  if (!dispatching.value) dispatchTarget.value = undefined
})
function openDispatch() {
  if (active.value !== 'today-shipments' || !selectedShipments.value.length || dispatching.value || loading.value || exporting.value || !canDispatch.value) return
  dispatchTarget.value = selectedShipments.value.map(item => ({ ...item })); dispatchKeys.clear()
  dispatchTarget.value.forEach(item => dispatchKeys.set(item.id, createRequestId())); dispatchError.value = ''
}
async function confirmDispatch() {
  if (!dispatchTarget.value?.length || dispatching.value || !canDispatch.value) return
  for (const item of dispatchTarget.value) {
    const issue = storedAmountError(item)
    if (issue) { dispatchError.value = item.productName + '：' + issue; return }
  }
  dispatching.value = true; dispatchError.value = ''; dispatchSuccess.value = ''
  try {
    for (const item of [...dispatchTarget.value]) {
      await dashboardApi.dispatch(item.id, item.version, dispatchKeys.get(item.id)!)
      ++loadSequence
      const today = slices.value['today-shipments']
      if (today) { today.items = today.items.filter(row => row.id !== item.id); today.totalCount = Math.max(0, today.totalCount - 1) }
      selectedIds.value = selectedIds.value.filter(id => id !== item.id)
      dispatchTarget.value = dispatchTarget.value.filter(row => row.id !== item.id)
    }
    dispatchTarget.value = undefined; selectedIds.value = []; dispatchSuccess.value = '发货已确认，已计入发货统计。'; await load(true)
  } catch (e) { dispatchError.value = `${e instanceof ApiError ? e.message : '发货结果暂未确认，请重试本次确认。'} 已成功的记录已移除，下面仅保留未完成记录。` }
  finally { dispatching.value = false }
}

function number(value: number) { return new Intl.NumberFormat('zh-CN').format(value) }
function shanghaiDateTime(value: string) {
  return beijingDateTime(value)
}
function dateOf(item: DashboardItem) {
  if ('shipDate' in item) return item.shipDate
  if ('plannedShipDate' in item) return item.plannedShipDate
  return item.expectedCompletionDate
}
function quantityOf(item: DashboardItem) { return 'expectedQuantity' in item ? item.expectedQuantity : item.quantity }
function isLate(item: DashboardItem, businessDate?: string) {
  if ('latestShipAt' in item && 'shipDate' in item) return Date.now() > new Date(item.latestShipAt).getTime()
  return !!dateOf(item) && dateOf(item)! < (businessDate ?? beijingDate())
}
async function load(silent = false) {
  const sequence = ++loadSequence
  if (!silent) loading.value = true
  try {
    if (!formal) { summaries.value = (await loadDashboardSummary()).items; return }
    const [today, pending, products] = await Promise.all([
      dashboardApi.home<TodayShipment>('today-shipments'),
      dashboardApi.home<PendingShipment>('pending-shipments'),
      dashboardApi.home<HomePendingProduct>('pending-products'),
    ])
    if (sequence !== loadSequence) return
    slices.value = { 'today-shipments': today, 'pending-shipments': pending, 'pending-products': products }
    selectedIds.value = selectedIds.value.filter(id => today.items.some(item => item.id === id))
    errorMessage.value = ''
  }
  catch {
    if (sequence !== loadSequence) return
    errorMessage.value = formal ? '工作台数据加载失败。已保留上次成功结果，请稍后重试。' : '模拟数据服务暂不可用，请确认后端已使用 mock profile 启动。'
  }
  finally { if (!silent && sequence === loadSequence) loading.value = false }
}
function onFocus() { if (formal && !dispatching.value && !dispatchTarget.value && !transferTarget.value && !transferring.value && !purchaseBusy.value) { void load(true); void purchaseList.value?.reload() } }
onMounted(() => {
  void load(); window.addEventListener('focus', onFocus)
})
onBeforeUnmount(() => { window.removeEventListener('focus', onFocus) })
</script>

<template>
  <section
    class="page-stack"
    :class="{ 'shipment-home-page': formal && !purchaseActive && active !== 'pending-products' }"
  >
    <SuccessToast :message="dispatchSuccess" />
    <SuccessToast :message="transferSuccess" />
    <template v-if="!formal">
      <div class="notice">
        <strong>本地模拟数据模式</strong><span>所有数字均为 SYNTHETIC 模拟数据，仅用于功能联调，不代表真实业务验收。</span>
      </div>
      <p
        v-if="loading"
        class="data-state"
      >
        正在加载模拟数据…
      </p>
      <p
        v-else-if="errorMessage"
        class="data-state data-state--error"
        role="alert"
      >
        {{ errorMessage }}
      </p>
      <div
        v-else
        class="summary-grid"
        aria-label="模拟业务摘要"
      >
        <article
          v-for="item in summaries"
          :key="item.label"
          class="summary-card"
        >
          <span>{{ item.label }}</span><strong>{{ item.value }}</strong><small>{{ item.note }}</small>
        </article>
      </div>
    </template>

    <template v-else>
      <p
        v-if="errorMessage"
        class="data-state data-state--error"
        role="alert"
      >
        {{ errorMessage }}
      </p>
      <article class="panel dashboard-worklist-panel">
        <header class="dashboard-worklist-header">
          <div
            class="dashboard-toolbar-tabs"
            role="tablist"
            aria-label="首页工作清单"
          >
            <div
              v-for="tab in tabs"
              :key="tab.kind"
              class="dashboard-task"
              role="presentation"
            >
              <button
                :id="`tab-${tab.kind}`"
                type="button"
                role="tab"
                :aria-selected="!purchaseActive && active === tab.kind"
                :disabled="purchaseBusy"
                :class="{ 'is-active': !purchaseActive && active === tab.kind }"
                @click="purchaseActive = false; active = tab.kind"
              >
                <svg
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                  focusable="false"
                >
                  <template v-if="tab.kind === 'today-shipments'">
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
                  </template>
                  <template v-else-if="tab.kind === 'pending-shipments'">
                    <circle
                      cx="12"
                      cy="12"
                      r="9"
                    />
                    <path d="M12 7v5l3 2" />
                  </template>
                  <path
                    v-else
                    d="M9 3h6M10 3v7l-6 9a1.3 1.3 0 0 0 1 2h14a1.3 1.3 0 0 0 1-2l-6-9V3M8 15h8"
                  />
                </svg>
                {{ tab.label }} <span
                  class="dashboard-tab-count"
                  :class="{ 'is-empty': !slices[tab.kind]?.totalCount }"
                >{{ slices[tab.kind]?.totalCount ?? 0 }}</span>
              </button>
              <button
                v-if="reminders[tab.kind]?.ids.size"
                type="button"
                class="dashboard-deadline"
                :class="{ 'is-late': tab.kind === 'pending-shipments' }"
                :disabled="purchaseBusy || loading"
                :title="`逐条定位首页清单中${reminders[tab.kind]?.label}的商品，不改变清单范围`"
                @click="locateDeadline(tab.kind)"
              >
                {{ slices[tab.kind]?.truncated ? '本页' : '' }}{{ reminders[tab.kind]?.label }} {{ reminders[tab.kind]?.ids.size }}
              </button>
            </div>
            <button
              id="tab-pending-purchases"
              type="button"
              role="tab"
              :aria-selected="purchaseActive"
              :class="{ 'is-active': purchaseActive }"
              @click="purchaseActive = true"
            >
              <svg
                viewBox="0 0 24 24"
                aria-hidden="true"
                focusable="false"
              >
                <path d="m12 3 9 5v9l-9 5-9-5V8l9-5Zm0 10 9-5M12 13 3 8m9 5v9M7.5 5.5l9 5v4" />
              </svg>
              采购待接收 <span
                class="dashboard-tab-count"
                :class="{ 'is-empty': purchaseCount === 0 }"
              >{{ purchaseCount ?? '—' }}</span>
            </button>
          </div>
          <p
            v-if="purchaseActive || active === 'pending-products'"
            class="dashboard-context-note"
          >
            <svg
              viewBox="0 0 24 24"
              aria-hidden="true"
              focusable="false"
            >
              <circle
                cx="12"
                cy="12"
                r="9"
              />
              <path d="M12 11v6M12 7v.01" />
            </svg>
            {{ purchaseActive ? '核对实物后确认收货' : '查看待开发项目与当前进度' }}
          </p>
        </header>
        <DashboardPurchaseReceipts
          ref="purchaseList"
          :visible="purchaseActive"
          @count="purchaseCount = $event"
          @busy="purchaseBusy = $event"
        />
        <template v-if="!purchaseActive">
          <p
            v-if="loading"
            class="data-state"
          >
            正在加载工作清单…
          </p>
          <div
            v-else-if="active === 'pending-products' && !currentSlice?.items.length"
            class="empty-state dashboard-empty"
          >
            <h2>{{ currentTab.empty }}</h2>
          </div>
          <template v-else>
            <TableViewport
              v-if="active !== 'pending-products'"
              class="shipment-home-viewport"
            >
              <HomeShipmentBoard
                ref="shipmentBoard"
                :items="shipmentItems"
                :scope="active"
                :selected-ids="selectedIds"
                :disabled="exporting || transferring || dispatching || loading"
                :can-transfer="canDispatch"
                @select="toggleSelection"
                @select-all="selectAll"
                @transfer="openTransfer"
              />
            </TableViewport>
            <ContinuousWorklist
              v-else
              :key="active"
              :items="currentSlice?.items ?? []"
              :label="currentTab.label"
            >
              <template #default="{ item }">
                <DevelopmentImage
                  v-if="'developmentId' in item && item.developmentId"
                  :project="item.developmentId"
                  :file="item.imageId||undefined"
                  :alt="item.productName"
                  class="dev-home-cover"
                />
                <ShipmentProductImage
                  v-else-if="'productId' in item"
                  :product-id="item.productId"
                  :alt="item.productName"
                />
                <button
                  v-else-if="item.imageId"
                  class="image-button"
                  type="button"
                  aria-label="预览产品图案"
                  @click="previewId = item.imageId"
                >
                  <AuthenticatedDashboardImage
                    :image-id="item.imageId"
                    :alt="item.productName"
                  />
                </button>
                <AuthenticatedDashboardImage
                  v-else
                  :image-id="undefined"
                  :alt="item.productName"
                />
                <div class="worklist-row__main">
                  <RouterLink
                    v-if="'developmentId' in item && item.developmentId && session.canAccess(['development.read'])"
                    :to="`/product-development/${item.developmentId}`"
                  >
                    {{ item.productName }}
                  </RouterLink><strong v-else>{{ item.productName }}</strong>
                  <small v-if="'developmentId' in item && item.developmentId">{{ stateNames[item.developmentState ?? ''] ?? item.developmentState }} · {{ item.stage == null ? '阶段待确认' : ['设计方案','打样验收','定型交接'][item.stage] }}</small>
                  <small v-else-if="active === 'pending-products'">手工待办</small><small v-if="'productCode' in item">{{ item.productCode }}</small><small>{{ item.remark || '无备注' }}</small>
                </div>
                <div v-if="'developmentId' in item && item.developmentId">
                  <span class="worklist-label">负责人</span><strong>{{ item.owner || '待分配' }}</strong>
                </div>
                <div v-else>
                  <span class="worklist-label">{{ 'expectedQuantity' in item ? '预计数量' : '发货数量' }}</span><strong>{{ number(quantityOf(item) ?? 0) }} 套</strong>
                </div>
                <div v-if="'boxCount' in item">
                  <span class="worklist-label">箱数</span><strong>{{ item.boxCount }}</strong>
                </div>
                <div><span class="worklist-label">{{ 'expectedCompletionDate' in item ? '预计完成' : 'latestShipAt' in item ? '最晚时间' : '日期' }}</span><strong>{{ 'latestShipAt' in item ? shanghaiDateTime(item.latestShipAt) : dateOf(item) || '待安排' }}</strong></div>
                <span
                  v-if="isLate(item, currentSlice?.businessDate)"
                  class="overdue-badge"
                >{{ 'shipDate' in item ? '已超时' : '已逾期' }}</span>
              </template>
            </ContinuousWorklist>
          </template>
          <footer class="dashboard-worklist-footer shipment-home-footer">
            <div class="shipment-footer-leading">
              <div
                v-if="active === 'today-shipments'"
                class="shipment-selection-summary"
              >
                <span class="shipment-selected-count">已选{{ selectedShipmentType }} <strong>{{ selectedShipments.length }}</strong> 条</span>
              </div>
              <RouterLink
                :to="currentTab.route"
                class="shipment-management-link"
              >
                {{ currentTab.label }}管理
                <svg
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                  focusable="false"
                >
                  <path d="M5 12h14m-5-5 5 5-5 5" />
                </svg>
              </RouterLink>
            </div>
            <div
              v-if="active === 'today-shipments'"
              class="shipment-home-actions shipment-footer-tools"
            >
              <button
                type="button"
                class="secondary-action shipment-export-button"
                :class="{ 'is-selected': selectedShipments.length > 0 }"
                :disabled="!selectedShipments.length || exporting || dispatching || loading"
                @click="exportImage"
              >
                <svg
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                  focusable="false"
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
                v-if="canDispatch"
                type="button"
                class="secondary-action shipment-export-button shipment-label-export-button"
                :class="{ 'is-selected': selectedShipments.length > 0 }"
                :disabled="!selectedShipments.length || dispatching || loading"
                @click="labelIds = selectedShipments.map(item => item.id)"
              >
                <svg
                  viewBox="0 0 24 24"
                  aria-hidden="true"
                  focusable="false"
                >
                  <path d="M14 3H5v18h14V8l-5-5Zm0 0v5h5M8 12h8M8 16h5" />
                </svg>
                导出外箱标 PDF
              </button>
              <button
                v-if="canDispatch"
                type="button"
                class="primary-link shipment-dispatch-button"
                :disabled="!selectedShipments.length || dispatching || loading || exporting"
                @click="openDispatch"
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
                一键发货
              </button>
            </div>
            <small
              v-if="currentSlice?.truncated"
              class="shipment-footer-note"
            >更多记录请前往管理页查看</small>
          </footer>
          <CartonLabelExport
            v-if="labelIds"
            :shipment-ids="labelIds"
            @close="labelIds = undefined"
          />
        </template>
      </article>
    </template>

    <ShipmentImageExport ref="imageExport" />

    <ImagePreviewDialog
      v-if="previewId"
      title="产品图案预览"
      @close="previewId = ''"
    >
      <AuthenticatedDashboardImage
        :image-id="previewId"
        variant="original"
        alt="产品图案原图"
      />
    </ImagePreviewDialog>
    <AccessDialog
      v-if="dispatchTarget"
      title="确认发货"
      :busy="dispatching"
      @close="dispatchTarget = undefined"
    >
      <form
        id="home-dispatch-form"
        class="home-dispatch-form"
        @submit.prevent="confirmDispatch"
      >
        <p
          v-for="item in dispatchTarget"
          :key="item.id"
          class="shipment-transfer-summary"
        >
          <strong>{{ item.productName }}</strong><br>SKU：{{ item.productCode }}<br>发货数量：{{ item.quantity }} {{ shipmentUnit(item.quantityUnit) }} · 发货箱数：{{ item.boxCount }} 箱<br>备注：<ShipmentRemark
            :text="item.remark"
            :format="item.remarkFormat"
          />
        </p>
        <p>
          请确认所列 {{ dispatchTarget.length }} 条记录实际已发货。确认后移出今日发货并计入统计；不会自动扣减库存或下单物流。
        </p>
        <p
          v-if="dispatchError"
          class="data-state data-state--error"
          role="alert"
        >
          {{ dispatchError }}
        </p>
      </form>
      <template #footer>
        <button
          type="button"
          :disabled="dispatching"
          @click="dispatchTarget = undefined"
        >
          取消
        </button>
        <button
          type="submit"
          form="home-dispatch-form"
          class="ui-button-primary"
          :disabled="dispatching || !canDispatch"
        >
          {{ dispatching ? '确认中…' : '确认已发货' }}
        </button>
      </template>
    </AccessDialog>
    <AccessDialog
      v-if="transferTarget"
      title="转到今日发货"
      :busy="transferring"
      @close="transferTarget = undefined"
    >
      <form
        id="home-transfer-form"
        class="home-transfer-form"
        @submit.prevent="confirmTransfer"
      >
        <strong>{{ transferTarget.productName }}</strong>
        <p class="muted">
          SKU：{{ transferTarget.productCode }}
        </p>
        <ShipmentTransferBoxes
          v-if="transferTarget.shipmentType === 'FBA'"
          v-model="transferBoxes"
          :item="transferTarget"
          :disabled="transferring || !!transfer.pending(transferTarget)"
        />
        <dl>
          <div v-if="transferTarget.shipmentType !== 'FBA'">
            <dt>发货数量</dt><dd>{{ number(transferTarget.quantity) }} {{ shipmentUnit(transferTarget.quantityUnit) }}</dd>
          </div>
          <div v-if="transferTarget.shipmentType !== 'FBA'">
            <dt>发货箱数</dt><dd>{{ transferTarget.boxCount }} 箱</dd>
          </div>
          <div>
            <dt>备注</dt><dd>
              <ShipmentRemark
                :text="transferTarget.remark"
                :format="transferTarget.remarkFormat"
              />
            </dd>
          </div>
        </dl>
        <p class="muted">
          {{ transferTarget.shipmentType === 'FBA' ? '转入后将从待发货中扣减本次数量。实际发出时，请在今日发货中确认。' : '加入今天的发货安排，保留原数量、箱数和备注。确认后仍需在今日发货中完成发货操作。' }}
        </p>
        <p
          v-if="transferError"
          class="data-state data-state--error"
          role="alert"
        >
          {{ transferError }}
        </p>
      </form>
      <template #footer>
        <button
          type="button"
          :disabled="transferring"
          @click="transferTarget = undefined"
        >
          取消
        </button>
        <button
          type="submit"
          form="home-transfer-form"
          class="ui-button-primary"
          :disabled="transferring || !!transferPlan?.error"
        >
          {{ transferring ? '正在转入…' : '确认转入今日发货' }}
        </button>
      </template>
    </AccessDialog>
  </section>
</template>

<style scoped>
.dev-home-cover{width:84px;height:84px;flex-shrink:0}.shipment-home-actions{flex-wrap:wrap}
.home-transfer-form{font-size:14px;overflow-wrap:anywhere}
.home-transfer-form>strong{font-size:16px}
.home-transfer-form p{margin:8px 0;line-height:1.6}
.home-transfer-form dl{margin:14px 0;padding:12px;border:1px solid var(--line);border-radius:6px;background:#f7f9fc;display:grid;gap:10px}
.home-transfer-form dl>div{display:grid;grid-template-columns:72px minmax(0,1fr);gap:12px}
.home-transfer-form dt{color:var(--muted)}
.home-transfer-form dd{margin:0;white-space:pre-wrap}
.home-dispatch-form{font-size:13px;line-height:1.6;overflow-wrap:anywhere}.home-dispatch-form .shipment-transfer-summary{margin:0 0 10px;white-space:pre-wrap}.home-dispatch-form .shipment-transfer-summary strong{color:var(--ink)}
.dashboard-worklist-panel {
  --home-accent: #5d48cb;
  --home-radius: 12px;
  --home-canvas: #f3f4fa;
}
.shipment-home-page .dashboard-worklist-panel {
  background: var(--home-canvas);
  border: none;
}
.dashboard-worklist-header {
  display: flex;
  flex-direction: column;
  gap: var(--ui-section-gap, 6px);
  padding: 0 0 10px;
  background: var(--home-canvas);
  min-width: 0;
  flex-shrink: 0;
}
.dashboard-toolbar-tabs {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  min-width: 0;
}
.dashboard-task, .dashboard-toolbar-tabs > [role="tab"] {
  min-width: 0;
  border: 1px solid #e9eaf3;
  border-radius: var(--home-radius);
  background: white;
  box-shadow: 0 2px 6px #29285d04;
}
.dashboard-task {
  position: relative;
  display: flex;
  flex-wrap: wrap;
  align-content: center;
}
.dashboard-toolbar-tabs [role="tab"] {
  --icon-start: #aaa1ff;
  --icon-end: #6249e6;
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  grid-template-rows: auto auto;
  align-items: center;
  align-content: center;
  gap: 2px 11px;
  min-height: 68px;
  text-align: left;
  box-sizing: border-box;
  padding: 9px 15px;
  color: #525c79;
  font-size: 13px;
  line-height: 18px;
  font-weight: 550;
  cursor: pointer;
}
.dashboard-task [role="tab"] {
  flex: 1 0 max-content;
  border: 0;
  border-radius: inherit;
  background: transparent;
}
.dashboard-task:has(.dashboard-deadline) [role="tab"] { padding-right: 4px; }
/* Keep blank space clickable while the reminder can wrap below long counts. */
.dashboard-task [role="tab"]::after { content: ""; position: absolute; inset: 0; }
#tab-pending-shipments { --icon-start: #ffc57e; --icon-end: #f08230; }
#tab-pending-products { --icon-start: #74dfce; --icon-end: #089a94; }
#tab-pending-purchases { --icon-start: #91bffc; --icon-end: #3976ed; }
.dashboard-task:has(.is-active), .dashboard-toolbar-tabs > [role="tab"].is-active {
  background: linear-gradient(115deg, white, #f6f4ff);
  border-color: #aa9df4;
  box-shadow: 0 2px 8px #6147d410;
}
.dashboard-task:has([role="tab"]:hover:enabled), .dashboard-toolbar-tabs > [role="tab"]:hover:enabled { border-color: #b5abea; }
.dashboard-toolbar-tabs [role="tab"]:is(.is-active, :hover:enabled) { color: var(--home-accent); }
.dashboard-toolbar-tabs svg, .dashboard-context-note svg {
  width: 16px;
  height: 16px;
  flex: none;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.75;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.dashboard-toolbar-tabs svg {
  grid-column: 1;
  grid-row: 1 / 3;
  width: 34px;
  height: 34px;
  box-sizing: border-box;
  padding: 7px;
  background: linear-gradient(145deg, var(--icon-start), var(--icon-end) 82%);
  border-radius: 10px;
  box-shadow: inset 0 1px 2px #fff9, 0 4px 7px #27305f16;
  color: white;
  transform: rotate(-8deg);
}
.dashboard-tab-count {
  grid-column: 2;
  font-size: 22px;
  font-weight: 650;
  line-height: 24px;
  color: var(--ink);
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}
.is-active .dashboard-tab-count { color: var(--home-accent); }
.dashboard-tab-count.is-empty { color: #838da2; font-weight: 500; }
.dashboard-deadline {
  position: relative;
  margin: auto 10px 10px auto;
  min-height: 24px;
  padding: 3px 7px;
  border: 1px solid transparent;
  border-radius: 6px;
  background: #fff1df;
  color: #99500e;
  font-size: 11px;
  font-weight: 500;
  line-height: 16px;
  cursor: pointer;
}
.dashboard-deadline.is-late { color: #b23a32; background: #ffefed; }
.dashboard-deadline:not(:disabled):hover { border-color: currentColor; }
.dashboard-context-note {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  padding-inline: 6px;
  color: var(--muted);
  font-size: 12px;
  line-height: 18px;
}
.dashboard-toolbar-tabs button:focus-visible { outline: 2px solid var(--home-accent); outline-offset: -2px; }
.dashboard-toolbar-tabs button:disabled { opacity: .55; cursor: not-allowed; }
@media (max-width: 1040px) {
  .dashboard-toolbar-tabs { gap: var(--ui-section-gap, 6px); }
  .dashboard-toolbar-tabs [role="tab"] { padding: 8px 10px; column-gap: 9px; min-height: 62px; }
  .dashboard-toolbar-tabs svg { width: 30px; height: 30px; padding: 6px; }
  .dashboard-tab-count { font-size: 19px; line-height: 22px; }
  .dashboard-deadline { margin: auto 6px 8px auto; padding-inline: 4px; }
}
@media (max-width: 850px) {
  .dashboard-toolbar-tabs { grid-template-columns: repeat(4, minmax(182px, 1fr)); overflow-x: auto; scrollbar-width: thin; }
}
@media (max-width: 600px) {
  .dashboard-worklist-header { gap: 5px; padding-bottom: var(--ui-section-gap, 6px); }
  .dashboard-toolbar-tabs { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .dashboard-toolbar-tabs [role="tab"] { min-height: 54px; padding: 6px; gap: 0 5px; font-size: 12px; }
  .dashboard-toolbar-tabs svg { width: 24px; height: 24px; padding: 4px; border-radius: 7px; }
  .dashboard-tab-count { font-size: 17px; line-height: 20px; }
  .dashboard-deadline { margin: auto 4px 5px auto; padding-inline: 3px; }
}
@media (max-width: 420px) and (min-height: 511px) {
  .dashboard-task:has(.dashboard-deadline) [role="tab"] {
    flex-basis: 100%;
    grid-template-columns: auto minmax(0, 1fr) auto;
    grid-template-rows: auto;
    min-height: 34px;
    padding: 5px 8px;
  }
  .dashboard-task:has(.dashboard-deadline) svg { grid-row: 1; }
  .dashboard-task:has(.dashboard-deadline) .dashboard-tab-count { grid-column: 3; }
  .dashboard-deadline { margin: 0 6px 5px auto; padding-inline: 6px; }
}
@media (max-height: 510px) {
  .dashboard-toolbar-tabs { grid-template-columns: repeat(4, minmax(max-content, 1fr)); overflow-x: auto; scrollbar-width: thin; }
  .dashboard-toolbar-tabs [role="tab"] { grid-template-columns: auto auto auto; grid-template-rows: auto; justify-content: start; min-height: 40px; padding-block: 4px; }
  .dashboard-toolbar-tabs svg { grid-row: 1; width: 24px; height: 24px; padding: 4px; border-radius: 7px; }
  .dashboard-tab-count { grid-column: 3; font-size: 15px; }
  .dashboard-deadline { margin: auto 6px; }
}
.shipment-home-page{display:flex;flex-direction:column;height:100%;min-height:0}
.shipment-home-page>.dashboard-worklist-panel{display:flex;flex-direction:column;flex:1;min-height:0}
.shipment-home-page .shipment-home-viewport{flex:1;min-height:0;max-height:none!important}
.shipment-home-footer{border-radius:var(--home-radius);border:1px solid var(--line);flex:none;min-height:0;gap:8px 16px;padding:8px 10px;background:#fff;box-sizing:border-box}
.shipment-footer-leading{display:flex;align-items:center;gap:16px;min-width:0;flex-wrap:wrap}
.shipment-selection-summary{display:flex;align-items:center;gap:12px;font-size:12px}

.shipment-selected-count{display:inline-flex;align-items:baseline;gap:4px;white-space:nowrap;color:#7a879b}
.shipment-selected-count strong{font-size:13px;color:var(--accent);font-variant-numeric:tabular-nums;font-weight:600}
.shipment-home-footer .shipment-management-link{display:inline-flex;align-items:center;gap:5px;min-height:32px;font-size:12px;font-weight:500;color:#64748b;text-decoration:none;white-space:nowrap}
.shipment-selection-summary+.shipment-management-link{position:relative;padding-left:16px}
.shipment-selection-summary+.shipment-management-link:before{content:'';position:absolute;left:0;top:8px;bottom:8px;border-left:1px solid var(--line)}
.shipment-home-footer .shipment-management-link:hover{color:var(--accent)}
.shipment-footer-tools{gap:8px;margin-left:auto}
.shipment-home-footer .shipment-footer-tools button{display:inline-flex;align-items:center;justify-content:center;gap:6px;min-height:var(--ui-control-height,32px);padding:4px 10px;border:1px solid #d8e1ed;border-radius:var(--ui-field-radius,4px);font-size:13px;line-height:22px;font-weight:500;white-space:nowrap;box-sizing:border-box}
.shipment-home-footer .shipment-export-button{background:#fff;color:#52647d}
.shipment-home-footer .shipment-export-button.is-selected{background:#f1f8f4;border-color:#badcc8;color:#21834a}
.shipment-home-footer .shipment-export-button.is-selected:hover:not(:disabled){background:#e6f3eb;border-color:#90c6a7;color:#196c3b}
.shipment-home-footer .shipment-dispatch-button{background:var(--home-accent);border-color:var(--home-accent);color:#fff}
.shipment-home-footer .shipment-dispatch-button:hover:not(:disabled){filter:brightness(.95)}
.shipment-home-footer .shipment-footer-tools button:disabled{background:#f5f7fa;color:#9aa5b5;border-color:#e6ebf2;opacity:1;cursor:not-allowed}
.shipment-home-footer svg{width:16px;height:16px;flex:none;fill:none;stroke:currentColor;stroke-width:1.7;stroke-linecap:round;stroke-linejoin:round}
.shipment-management-link svg{width:14px;height:14px}
.shipment-home-footer :is(button,a,input):focus-visible{outline:2px solid var(--accent);outline-offset:2px}
.shipment-footer-note{flex-basis:100%;color:var(--muted);font-size:12px}
@media(max-width:700px){.shipment-home-footer{gap:6px;padding:6px 8px}.shipment-footer-leading{width:100%;justify-content:space-between;gap:8px}.shipment-footer-tools{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));width:100%;margin-left:0;gap:6px}.shipment-footer-tools .shipment-dispatch-button{grid-column:1 / -1}.shipment-home-footer .shipment-management-link{font-size:12px}.shipment-selection-summary+.shipment-management-link{padding-left:0}.shipment-selection-summary+.shipment-management-link:before{display:none}.shipment-home-footer .shipment-footer-tools button{font-size:12px;min-width:0;padding:4px 8px}}
</style>
