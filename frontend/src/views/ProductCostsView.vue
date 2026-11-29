<script setup lang="ts">
import { vCostDialog } from '@/directives/costDialog'
import { assignmentChanges, costExportName, costHistoryChanges, editorFingerprint, publishBlocker, type CostChange } from '@/utils/costReview'
import { confirmAction } from '@/state/uiConfirmation'
import UnsavedChangesDialog from '@/components/UnsavedChangesDialog.vue'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import { costMoney as money, costPrice, perSetCost, liveProductCost } from '@/utils/productCost'
import { beijingDateTime } from '@/utils/dateTime'


import { vSingleSelect } from '@/directives/singleSelect'
import { computed, onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { onBeforeRouteLeave } from 'vue-router'
import { costsApi, type CostGroup, type CostRow, type CostVersion, type CostInput, type CostSnapshot, type CostOperation } from '@/api/costs'
import { domainApi, type MaterialDetailDto } from '@/api/domain'
import { session } from '@/state/session'
import ListPagination from '@/components/ListPagination.vue'
import TableViewport from '@/components/TableViewport.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import CostPriceInput from '@/components/CostPriceInput.vue'
import CostVersionPanel from '@/components/CostVersionPanel.vue'
import '@/styles/productCosts.css'
import { downloadLabelBlob } from '@/api/cartonLabels'
const groups = ref<CostGroup[]>([]), total = ref(0), matchingSkuCount = ref(0), page = ref(1), size = ref(20), q = ref(''), state = ref('')
const expanded = ref<string[]>([])
const applied = ref({ q: '', state: '', productId: '' })
const allExpanded = computed(() => groups.value.length > 0 && groups.value.every(group => expanded.value.includes(group.product.id)))
function toggleParent(id: string) { expanded.value = expanded.value.includes(id) ? expanded.value.filter(value => value !== id) : [...expanded.value, id] }
function toggleAll() { expanded.value = allExpanded.value ? [] : groups.value.map(group => group.product.id) }
function displayedCost(row: CostRow) { return applied.value.state === 'DRAFT' ? row.draft : row.current ?? row.draft }
function costAmount(row: CostRow, field: 'materialTotal' | 'laborTotal' | 'total') {
  const version = displayedCost(row)
  if (!version) return '—'
  return version.snapshot.errors.length ? '—' : money(version.snapshot[field])
}
function statusText(row: CostRow) { return displayedCost(row)?.status === 'DRAFT' ? '草稿' : row.current ? '已生效' : '—' }
const productId = ref(''), parents = ref<{ id: string; name: string }[]>([]), parentsLoading = ref(false), parentsError = ref('')
async function loadParents() {
  parentsLoading.value = true; parentsError.value = ''
  try {
    parents.value = await costsApi.parents()
  } catch (e) { parentsError.value = message(e) }
  finally { parentsLoading.value = false }
}
const history = ref<Awaited<ReturnType<typeof costsApi.history>>>([])
const actions: Record<string, string> = { COST_DRAFT_CREATE: '创建成本草稿', COST_DRAFT_UPDATE: '更新成本草稿', COST_PUBLISH: '成本生效', COST_DRAFT_DELETE: '删除草稿', COST_EXPORT: '导出成本明细' }
const busy = ref(false), error = ref(''), success = ref(''), target = ref<CostRow>(), versions = ref<CostVersion[]>([]), viewed = ref<CostVersion>()
const form = ref<CostInput>(), preview = ref<CostSnapshot>(), draft = ref<CostVersion>(), reason = ref(''), previewInput = ref(''), original = ref('')
const materials = ref<MaterialDetailDto[]>([]), operations = ref<CostOperation[]>([])
const operationOpen = ref(false), operationName = ref(''), operationEdit = ref<CostOperation>()
const confirm = ref<'close' | 'publish' | 'delete'>(), copySku = ref(''), copyOptions = ref<{ name: string; version: CostVersion }[]>([])
const publishChanges = ref<CostChange[]>([]), refreshWarning = ref(''), noticeSequence = ref(0)
const detailOpener = ref<HTMLElement>(), confirmOpener = ref<HTMLElement>()
let pendingNavigation: ((leave: boolean) => void) | undefined
const editorTab = ref<'materials' | 'labor'>('materials'), detailTab = ref<'cost' | 'history'>('cost')
const materialPrices = ref<Awaited<ReturnType<typeof costsApi.prices>>>([])
const copyOpen = ref(false)
const availablePrices = computed(() => {
  const active = new Set(materials.value.filter(m => m.status === 'ACTIVE').map(m => m.id))
  return new Map(materialPrices.value.filter(p => active.has(p.materialId)).map(p => [p.materialId, p]))
})
const availableOperations = computed(() => new Set(operations.value.filter(o => o.enabled).map(o => o.id)))
const liveCosts = computed(() => form.value ? liveProductCost(form.value, availablePrices.value, availableOperations.value) : undefined)

const isDirty = computed(() => !!form.value && editorFingerprint(form.value, reason.value) !== original.value)
const canSave = computed(() => !!form.value && (!draft.value || isDirty.value || draft.value.stale))
function materialUnit(id: string) { return materials.value.find(m => m.id === id)?.unit ?? '' }
function materialPrice(id: string) { return materialPrices.value.find(p => p.materialId === id)?.netPrice }
function setMaterial(index: number) {
  const line = form.value?.materials[index], master = materials.value.find(m => m.id === line?.materialId)
  if (line && master) { line.usageUnit = master.unit; line.quantity = 1; line.remark = ''; line.conversion = 1; line.perProducts = 1; line.lossPercent = 0 }
}
function normalizeEditor(input: CostInput) {
  const result = perSetCost(input)
  result.materials.forEach(m => { m.usageUnit = materialUnit(m.materialId) || m.usageUnit })
  return result
}
function readyInput(): CostInput | undefined {
  if (!form.value) return
  if (form.value.materials.some(m => !m.materialId) || form.value.labor.some(l => !l.operationId)) { error.value = '请先选择明细行中的辅料或加工项目，不需要的空行可以移除。'; return }
  if (form.value.labor.some(l => !Number.isFinite(l.price) || l.price < 0)) { error.value = '请填写有效的人工单价。'; return }
  form.value.labor.forEach(l => { l.price = costPrice(l.price) })
  return clone(form.value)
}
const imagePreview = ref<{ id: string; name: string }>()
const writable = computed(() => session.canAccess(['costs.write']))
const publishable = computed(() => session.canAccess(['costs.publish', 'products.write', 'materials.write']))
const recalculated = computed(() => form.value && preview.value && JSON.stringify(form.value) === previewInput.value)
const orderedVersions = computed(() => [...versions.value].sort((a, b) => b.versionNumber - a.versionNumber))
const expandedVersions = ref<string[]>([])
function toggleVersion(id: string) { expandedVersions.value = expandedVersions.value.includes(id) ? expandedVersions.value.filter(value => value !== id) : [...expandedVersions.value, id] }
const clone = <T,>(value: T): T => JSON.parse(JSON.stringify(value))
const message = (e: unknown) => e instanceof Error ? e.message : '请求失败，请重试'
async function run(action: () => Promise<void>) { if (busy.value) return; busy.value = true; error.value = ''; success.value = ''; noticeSequence.value++; try { await action() } catch (e) { error.value = message(e) } finally { busy.value = false } }
async function load() {
  const result = await costsApi.groups(applied.value.q, applied.value.state, page.value - 1, size.value, applied.value.productId)
  groups.value = result.items; total.value = result.totalCount; matchingSkuCount.value = result.matchingSkuCount
  if (applied.value.q || applied.value.state || applied.value.productId) expanded.value = result.items.map(group => group.product.id)
}
function search() { applied.value = { q: q.value, state: state.value, productId: productId.value }; if (page.value !== 1) page.value = 1; else void run(load) }
async function open(row: CostRow) { if (busy.value) return; detailOpener.value = document.activeElement instanceof HTMLElement ? document.activeElement : undefined; await run(async () => { [versions.value, history.value] = await Promise.all([costsApi.versions(row.sku.id), costsApi.history(row.sku.id)]); target.value = row; viewed.value = versions.value.find(v => v.status === 'EFFECTIVE') ?? versions.value[0]; form.value = undefined; expandedVersions.value = versions.value.filter(v => v.status === 'EFFECTIVE').map(v => v.id); detailTab.value = 'cost' }) }
async function edit() { if (!target.value) return; await run(async () => {
  const id = target.value!.sku.id
  editorTab.value = 'materials'
  versions.value = await costsApi.versions(id); draft.value = versions.value.find(v => v.status === 'DRAFT')
  const current = versions.value.find(v => v.status === 'EFFECTIVE')
  const input = clone(draft.value?.input ?? current?.input ?? await costsApi.initial(id)); reason.value = draft.value?.reason ?? ''; preview.value = undefined
  const [m, o, siblings, prices] = await Promise.all([domainApi.materials(), costsApi.operations(), loadCopyOptions(target.value!.sku.productId, id), costsApi.prices()])
  materials.value = m.items; operations.value = o; copyOptions.value = siblings; copySku.value = ''; materialPrices.value = prices; copyOpen.value = false; form.value = normalizeEditor(input); if (!form.value.materials.length && !form.value.noMaterialReason) addMaterial(); if (!form.value.labor.length && !form.value.noLaborReason) addLabor(); original.value = editorFingerprint(form.value, reason.value)
}) }
async function loadCopyOptions(parentId: string, excludeId: string) {
  const result: { name: string; version: CostVersion }[] = []
  for (let page = 0; ; page++) {
    const response = await costsApi.list('', '', page, 100, parentId)
    for (const row of response.items) if (row.sku.id !== excludeId) {
      for (const version of [row.current, row.draft]) if (version) result.push({ name: row.sku.name, version })
    }
    if (!response.items.length || (page + 1) * 100 >= response.totalCount) break
  }
  return result
}
function updateLocalVersion(value: CostVersion, action: 'save' | 'publish' | 'delete') {
  if (action === 'delete') versions.value = versions.value.filter(v => v.id !== value.id)
  else {
    if (action === 'publish') versions.value = versions.value.map(v => v.status === 'EFFECTIVE' ? { ...v, status: 'HISTORICAL' } : v)
    versions.value = [...versions.value.filter(v => v.id !== value.id), value]
  }
  for (const row of groups.value.flatMap(group => group.children)) if (row.sku.id === target.value?.sku.id) {
    if (action === 'save') row.draft = value
    else if (action === 'publish') { row.current = value; row.draft = null; row.stale = false }
    else row.draft = null
  }
}
async function refreshAfterMutation(label: string) {
  const id = target.value?.sku.id
  const results = await Promise.allSettled([
    id ? costsApi.versions(id).then(value => { versions.value = value }) : Promise.resolve(),
    id ? costsApi.history(id).then(value => { history.value = value }) : Promise.resolve(),
    load(),
  ])
  refreshWarning.value = results.some(result => result.status === 'rejected') ? `${label}，但部分列表未刷新。请刷新查看，无需重复提交。` : ''
}
async function retryRefresh() { await run(() => refreshAfterMutation('操作已完成')) }
async function save() {
  if (busy.value || !target.value || !writable.value || !canSave.value) return
  const input = readyInput(); if (!input) return
  await run(async () => {
    preview.value = await costsApi.preview(target.value!.sku.id, input); previewInput.value = JSON.stringify(input)
    draft.value = await costsApi.save(target.value!.sku.id, input, preview.value.sourceHash, draft.value?.revision ?? null, reason.value.trim() || (draft.value ? '修改成本草稿' : '新增成本草稿'))
    original.value = editorFingerprint(form.value, reason.value); viewed.value = draft.value; form.value = undefined
    updateLocalVersion(draft.value, 'save'); success.value = '成本草稿已保存。'
    await refreshAfterMutation('草稿已保存')
  })
}
function keepEditing() { confirm.value = undefined; pendingNavigation?.(false); pendingNavigation = undefined }
function close() { if (busy.value) return; if (isDirty.value) { confirm.value = 'close'; return } target.value = undefined; form.value = undefined }
function closeOperations() { if (busy.value) return; operationOpen.value = false; operationEdit.value = undefined; operationName.value = '' }
async function requestPublish(version: CostVersion) {
  if (busy.value || !target.value || publishBlocker(version)) return
  confirmOpener.value = document.activeElement instanceof HTMLElement ? document.activeElement : undefined
  await run(async () => {
    const relations = await domainApi.productMaterialRelations({ variantId: target.value!.sku.id })
    const fresh = await costsApi.version(version.id)
    if (fresh.status !== 'DRAFT' || fresh.revision !== version.revision) throw new Error('草稿已变化，请关闭详情后重新打开。')
    if (publishBlocker(fresh)) { versions.value = versions.value.map(v => v.id === fresh.id ? fresh : v); throw new Error(publishBlocker(fresh)) }
    publishChanges.value = assignmentChanges(relations, fresh); viewed.value = fresh; confirm.value = 'publish'
  })
}
function requestDelete(version: CostVersion) { if (busy.value) return; confirmOpener.value = document.activeElement instanceof HTMLElement ? document.activeElement : undefined; viewed.value = version; confirm.value = 'delete' }
async function confirmed() {
  if (busy.value) return
  if (confirm.value === 'close') { target.value = undefined; form.value = undefined; confirm.value = undefined; pendingNavigation?.(true); pendingNavigation = undefined; return }
  const action = confirm.value, v = viewed.value
  if (!v || (action !== 'publish' && action !== 'delete') || v.status !== 'DRAFT') return
  await run(async () => {
    if (action === 'publish') {
      const published = await costsApi.publish(v, v.reason.trim() || '确认成本生效'); viewed.value = published
      updateLocalVersion(published, 'publish'); expandedVersions.value = [published.id]
    } else { await costsApi.remove(v); updateLocalVersion(v, 'delete'); viewed.value = undefined }
    confirm.value = undefined; success.value = action === 'publish' ? '成本已生效，关联辅料用量已同步。' : '草稿已删除。'
    await refreshAfterMutation(action === 'publish' ? '成本已生效' : '草稿已删除')
  })
}
function materialIssue(index: number) {
  const line = form.value?.materials[index]; if (!line?.materialId) return ''
  const master = materials.value.find(m => m.id === line.materialId), price = materialPrices.value.find(p => p.materialId === line.materialId)
  if (!master) return '辅料已不可用，请重新选择'
  if (master.status !== 'ACTIVE') return '辅料已停用，请更换或恢复启用'
  if (!price) return '未维护价格，请到辅料管理补充后重新打开草稿'
  if (price.unit !== line.usageUnit) return '价格单位不一致，请检查辅料档案'
  if (!Number.isFinite(Number(line.quantity)) || Number(line.quantity) <= 0) return '用量必须大于 0'
  return ''
}
function laborIssue(index: number) {
  const line = form.value?.labor[index]; if (!line?.operationId) return ''
  if (!availableOperations.value.has(line.operationId)) return '加工项目已停用，请更换或恢复启用'
  if (!Number.isFinite(line.price) || line.price < 0) return '请填写有效的人工单价'
  if (line.price === 0 && !line.remark.trim()) return '单价为 0 时，请在备注说明原因'
  return ''
}
function addMaterial() { form.value?.materials.push({ materialId: '', quantity: 1, usageUnit: '', conversion: 1, perProducts: 1, lossPercent: 0, remark: '' }) }
function addLabor() { form.value?.labor.push({ operationId: '', price: 0, basis: 'PIECE', times: 1, perProducts: 1, remark: '' }) }
async function copy() { const source = copyOptions.value.find(option => option.version.id === copySku.value); if (busy.value || !source || !await confirmAction(`将带入“${source.name}”V${source.version.versionNumber}（${source.version.status === 'DRAFT' ? '草稿' : '已生效'}）的用量和人工费，材料按当前档案价格计算。是否继续？`)) return; if (busy.value || !form.value) return; form.value = normalizeEditor(clone(source.version.input)); preview.value = undefined; copyOpen.value = false }
async function saveOperation() { await run(async () => { await costsApi.operation(operationName.value, operationEdit.value?.enabled ?? true, operationEdit.value?.version ?? -1, operationEdit.value?.id); operations.value = await costsApi.operations(); operationName.value = ''; operationEdit.value = undefined; success.value = '工序已保存。' }) }
async function toggleOperation(o: CostOperation) { await run(async () => { await costsApi.operation(o.name, !o.enabled, o.version, o.id); operations.value = await costsApi.operations() }) }
async function exportCost(v: CostVersion) { await run(async () => { downloadLabelBlob(await costsApi.export(v.id), costExportName(v)); success.value = '成本明细已导出。' }) }
watch([page, size], () => { void run(load) })
function beforeUnload(event: BeforeUnloadEvent) { if (isDirty.value) { event.preventDefault(); event.returnValue = '' } }
onBeforeRouteLeave(() => { if (busy.value) return false; if (!isDirty.value) return true; pendingNavigation?.(false); confirm.value = 'close'; return new Promise<boolean>(resolve => { pendingNavigation = resolve }) })
onMounted(() => { void run(load); void loadParents(); window.addEventListener('beforeunload', beforeUnload) })
onBeforeUnmount(() => { pendingNavigation?.(false); window.removeEventListener('beforeunload', beforeUnload) })
</script>
<template>
  <section class="costs-page cost-ui">
    <SuccessToast
      :key="`success-${noticeSequence}`"
      :message="success"
    /><SuccessToast
      :key="`error-${noticeSequence}`"
      :message="error"
      tone="error"
    />
    <div
      v-if="refreshWarning"
      class="cost-notice cost-notice--warning"
      role="status"
    >
      {{ refreshWarning }} <button
        class="cost-button cost-button--link"
        :disabled="busy"
        @click="retryRefresh"
      >
        刷新查看
      </button>
    </div>
    <form
      class="cost-filters filter-panel"
      @submit.prevent="search"
    >
      <label class="cost-search"><span>关键词</span><input
        v-model="q"
        placeholder="父体 / 子体名称"
        aria-label="搜索产品成本"
      ></label>
      <label><span>父体</span><select
        v-model="productId"
        v-single-select
        aria-label="筛选父体"
        :disabled="parentsLoading"
      ><option value="">{{ parentsLoading ? '正在加载父体…' : '全部父体' }}</option><option
        v-for="parent in parents"
        :key="parent.id"
        :value="parent.id"
      >{{ parent.name }}</option></select></label>
      <label><span>成本状态</span><select
        v-model="state"
        v-single-select
        aria-label="成本状态"
      ><option value="">全部状态</option><option value="DRAFT">草稿</option><option value="EFFECTIVE">已生效</option></select></label>
      <button
        class="cost-button cost-button--primary"
        :disabled="busy"
      >
        搜索
      </button>
      <button
        class="filter-reset-button"
        type="button"
        :disabled="busy"
        @click="q = ''; state = ''; productId = ''; search()"
      >
        重置
      </button>
    </form>
    <p
      v-if="parentsError"
      role="alert"
      class="cost-parent-error"
    >
      父体选项加载失败：{{ parentsError }} <button
        type="button"
        @click="loadParents"
      >
        重试
      </button>
    </p>
    <div class="cost-list-panel">
      <div class="cost-list-toolbar">
        <div><strong>产品成本</strong><span class="cost-meta">产品成本 = 材料费 + 人工费</span></div>
        <div class="cost-toolbar-actions">
          <button
            class="cost-button"
            type="button"
            :disabled="busy || !groups.length"
            @click="toggleAll"
          >
            {{ allExpanded ? '收起全部' : '展开全部' }}
          </button>
        </div>
      </div>
      <TableViewport>
        <table
          class="cost-list-table"
          :aria-busy="busy"
        >
          <colgroup><col style="width:132px"><col><col style="width:130px"><col style="width:130px"><col style="width:160px"><col style="width:130px"><col style="width:112px"></colgroup>
          <thead>
            <tr>
              <th>图片</th><th>品名</th><th class="cost-number">
                材料费
              </th><th class="cost-number">
                人工费
              </th><th class="cost-number">
                成本合计
              </th><th>成本状态</th><th>操作</th>
            </tr>
          </thead>
          <tbody>
            <template
              v-for="group in groups"
              :key="group.product.id"
            >
              <tr
                class="cost-parent-row"
                @click="toggleParent(group.product.id)"
              >
                <td
                  class="cost-image-cell"
                  @click.stop
                >
                  <button
                    class="cost-image-button"
                    :disabled="!group.product.imageId"
                    :aria-label="'查看'+group.product.name+'图片'"
                    @click="imagePreview = { id: group.product.imageId!, name: group.product.name }"
                  >
                    <AuthenticatedCatalogImage
                      :image-id="group.product.imageId"
                      :alt="group.product.name"
                    />
                  </button>
                </td>
                <td class="cost-name">
                  <button
                    class="cost-parent-toggle"
                    type="button"
                    :aria-expanded="expanded.includes(group.product.id)"
                    @click.stop="toggleParent(group.product.id)"
                  >
                    <span
                      class="cost-expand-icon"
                      aria-hidden="true"
                    >{{ expanded.includes(group.product.id) ? '▾' : '▸' }}</span>
                    <span><strong>{{ group.product.name }}</strong><small>父体 · {{ group.children.length === group.skuCount ? `${group.skuCount} 个子体` : `匹配 ${group.children.length} / 共 ${group.skuCount} 个子体` }}</small></span>
                  </button>
                </td>
                <td
                  colspan="3"
                  class="cost-parent-summary"
                >
                  <span>{{ group.children.filter(row => row.current).length }} / {{ group.children.length }} 个子体有生效成本</span>
                  <small>展开查看各子体成本</small>
                </td>
                <td />
                <td class="cost-actions" />
              </tr>
              <template v-if="expanded.includes(group.product.id)">
                <tr
                  v-for="(row, index) in group.children"
                  :key="row.sku.id"
                  class="cost-child-row"
                  :class="{ 'is-last-child': index === group.children.length - 1 }"
                >
                  <td class="cost-image-cell">
                    <button
                      class="cost-image-button"
                      :disabled="!row.sku.imageId"
                      :aria-label="'查看'+row.sku.name+'图片'"
                      @click="imagePreview = { id: row.sku.imageId!, name: row.sku.name }"
                    >
                      <AuthenticatedCatalogImage
                        :image-id="row.sku.imageId ?? undefined"
                        :alt="row.sku.name"
                      />
                    </button>
                  </td>
                  <td class="cost-name">
                    <strong>{{ row.sku.name }}</strong><small>子体</small>
                  </td>
                  <td class="cost-number">
                    {{ costAmount(row, 'materialTotal') }}
                  </td><td class="cost-number">
                    {{ costAmount(row, 'laborTotal') }}
                  </td>
                  <td class="cost-number cost-total-cell">
                    <strong>{{ costAmount(row, 'total') }}</strong><small v-if="displayedCost(row)">每套 · {{ displayedCost(row)?.status === 'DRAFT' ? '草稿金额' : '生效金额' }}</small>
                  </td>
                  <td>
                    <div class="cost-status-stack">
                      <span
                        class="cost-badge"
                        :class="displayedCost(row)?.status === 'DRAFT' ? 'cost-badge--draft' : row.current ? 'cost-badge--effective' : ''"
                      >{{ statusText(row) }}</span>
                      <small v-if="row.current && row.draft">{{ applied.state === 'DRAFT' ? '另有生效版本' : '另有草稿' }}</small>
                    </div>
                  </td>
                  <td class="cost-actions">
                    <button
                      class="cost-button cost-button--link"
                      :disabled="busy"
                      @click="open(row)"
                    >
                      详情 / 维护
                    </button>
                  </td>
                </tr>
              </template>
            </template><tr v-if="!groups.length">
              <td colspan="7">
                <div class="cost-empty">
                  <span
                    class="cost-empty__icon"
                    aria-hidden="true"
                  >≡</span><strong>{{ busy ? '正在加载成本数据…' : '暂无匹配的产品 SKU' }}</strong><p v-if="!busy">
                    可调整筛选条件，或先在产品管理中维护 SKU。
                  </p>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </TableViewport>
    </div>
    <ListPagination
      v-model:page="page"
      v-model:page-size="size"
      :total="total"
      :disabled="busy"
    >
      <template #summary>
        共 {{ total }} 个父体 · {{ matchingSkuCount }} 个子体
      </template>
    </ListPagination>
    <div
      v-if="target"
      v-cost-dialog="{ close, blocked: busy, returnFocus: detailOpener }"
      class="operation-dialog cost-modal"
      role="dialog"
      aria-modal="true"
      aria-label="产品成本详情"
    >
      <section
        class="operation-dialog__card cost-sheet"
        :class="{ 'cost-sheet--editing': form }"
      >
        <header class="cost-sheet__header">
          <div class="cost-identity">
            <AuthenticatedCatalogImage
              :image-id="target.sku.imageId ?? undefined"
              :alt="target.sku.name"
            /><div>
              <div class="cost-eyebrow">
                {{ form ? '成本草稿 · 编辑' : '产品成本 · 详情' }}
              </div><h2>{{ target.sku.name }}</h2><small>SKU：{{ target.sku.code }}</small>
            </div>
          </div><button
            class="cost-button"
            :disabled="busy"
            @click="close"
          >
            关闭
          </button>
        </header>
        <div class="cost-sheet__body">
          <div
            v-if="form"
            class="cost-editor cost-editor--simple"
          >
            <div class="cost-editor-context">
              <div><strong>产品成本 = 材料费 + 人工费</strong><span class="cost-meta">以下均为制作 1 套产品的用量和费用</span></div>
              <button
                class="cost-button"
                :disabled="busy"
                :aria-expanded="copyOpen"
                @click="copyOpen = !copyOpen"
              >
                复制其他子体成本
              </button>
            </div>
            <div
              v-if="copyOpen"
              class="cost-editor-copy"
            >
              <select
                v-model="copySku"
                v-single-select
                aria-label="复制同父体成本"
                :disabled="busy"
              >
                <option value="">
                  选择同父体下的子体
                </option><option
                  v-for="r in copyOptions"
                  :key="r.version.id"
                  :value="r.version.id"
                >
                  {{ r.name }} · V{{ r.version.versionNumber }} · {{ r.version.status === 'DRAFT' ? '草稿' : '已生效' }}
                </option>
              </select><button
                class="cost-button cost-button--soft"
                :disabled="!copySku || busy"
                @click="copy"
              >
                带入成本
              </button>
            </div>
            <main class="cost-editor__main">
              <div
                class="cost-tabs"
                role="tablist"
                aria-label="成本明细编辑"
              >
                <button
                  id="cost-material-tab"
                  role="tab"
                  :aria-selected="editorTab === 'materials'"
                  aria-controls="cost-material-panel"
                  @click="editorTab = 'materials'"
                >
                  材料费 <span>{{ form.materials.filter(m => m.materialId).length }}</span>
                </button><button
                  id="cost-labor-tab"
                  role="tab"
                  :aria-selected="editorTab === 'labor'"
                  aria-controls="cost-labor-panel"
                  @click="editorTab = 'labor'"
                >
                  人工费 <span>{{ form.labor.filter(l => l.operationId).length }}</span>
                </button>
              </div>
              <section
                v-show="editorTab === 'materials'"
                id="cost-material-panel"
                class="cost-edit-section"
                role="tabpanel"
                aria-labelledby="cost-material-tab"
              >
                <div class="cost-simple-table">
                  <table>
                    <colgroup><col><col style="width:145px"><col style="width:110px"><col style="width:110px"><col style="width:180px"><col style="width:70px"></colgroup><thead>
                      <tr>
                        <th>辅料</th><th>每套用量</th><th class="cost-number">
                          单价
                        </th><th class="cost-number">
                          材料费
                        </th><th>备注</th><th>操作</th>
                      </tr>
                    </thead><tbody>
                      <tr
                        v-for="(m,index) in form.materials"
                        :key="index"
                      >
                        <td class="cost-material-choice">
                          <select
                            v-model="m.materialId"
                            v-single-select
                            :aria-label="`第${index + 1}行辅料`"
                            :disabled="busy"
                            @change="setMaterial(index)"
                          >
                            <option value="">
                              请选择辅料
                            </option><option
                              v-if="m.materialId && !materials.some(item => item.id === m.materialId)"
                              :value="m.materialId"
                              disabled
                            >
                              辅料已不可用，请重新选择
                            </option><option
                              v-for="item in materials.filter(item => item.id === m.materialId || item.status === 'ACTIVE' && !form!.materials.some((other, i) => i !== index && other.materialId === item.id))"
                              :key="item.id"
                              :value="item.id"
                            >
                              {{ item.name }}
                            </option>
                          </select><small>{{ materials.find(item => item.id === m.materialId)?.specification }}</small><small
                            v-if="materialIssue(index)"
                            class="cost-line-issue"
                            role="status"
                          >{{ materialIssue(index) }}</small>
                        </td>
                        <td>
                          <div class="cost-value-unit">
                            <input
                              v-model.number="m.quantity"
                              type="number"
                              min="0.0000000001"
                              step="any"
                              aria-label="材料用量"
                              :disabled="busy || !m.materialId"
                            ><span>{{ m.usageUnit || '—' }}</span>
                          </div>
                        </td>
                        <td class="cost-number cost-price-cell">
                          {{ money(materialPrice(m.materialId)) }}
                        </td><td class="cost-number cost-amount-cell">
                          {{ money(liveCosts?.materials[index]) }}
                        </td>
                        <td>
                          <input
                            v-model="m.remark"
                            maxlength="500"
                            aria-label="材料备注"
                            placeholder="选填"
                            :disabled="busy"
                          >
                        </td>
                        <td>
                          <button
                            class="cost-button cost-button--danger-link"
                            :disabled="busy"
                            @click="form.materials.splice(index,1)"
                          >
                            移除
                          </button>
                        </td>
                      </tr><tr v-if="!form.materials.length">
                        <td
                          colspan="6"
                          class="cost-empty-inline"
                        >
                          暂无材料，可添加明细或填写无需材料的说明。
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
                <div class="cost-line-add">
                  <button
                    class="cost-button cost-button--soft"
                    :disabled="busy || form.materials.length >= 100"
                    @click="addMaterial"
                  >
                    ＋ 添加材料行
                  </button><span class="cost-meta">单价沿用辅料档案</span>
                </div>
                <label
                  v-if="!form.materials.length"
                  class="cost-optional-note"
                >说明<input
                  v-model="form.noMaterialReason"
                  maxlength="500"
                  placeholder="无需材料时填写，如客户供料"
                  :disabled="busy"
                ></label>
              </section>
              <section
                v-show="editorTab === 'labor'"
                id="cost-labor-panel"
                class="cost-edit-section"
                role="tabpanel"
                aria-labelledby="cost-labor-tab"
              >
                <div class="cost-simple-table">
                  <table>
                    <colgroup><col><col style="width:170px"><col style="width:130px"><col style="width:280px"><col style="width:70px"></colgroup><thead>
                      <tr>
                        <th>加工项目</th><th>每套单价</th><th class="cost-number">
                          人工费
                        </th><th>备注</th><th>操作</th>
                      </tr>
                    </thead><tbody>
                      <tr
                        v-for="(l,index) in form.labor"
                        :key="index"
                      >
                        <td>
                          <select
                            v-model="l.operationId"
                            v-single-select
                            :aria-label="`第${index + 1}行加工项目`"
                            :disabled="busy"
                          >
                            <option value="">
                              请选择加工项目
                            </option><option
                              v-if="l.operationId && !operations.some(o => o.id === l.operationId)"
                              :value="l.operationId"
                              disabled
                            >
                              项目已不可用，请重新选择
                            </option><option
                              v-for="o in operations.filter(o => o.enabled || o.id === l.operationId)"
                              :key="o.id"
                              :value="o.id"
                            >
                              {{ o.name }}
                            </option>
                          </select>
                        </td>
                        <td>
                          <CostPriceInput
                            v-model="l.price"
                            :disabled="busy || !l.operationId"
                          /><small
                            v-if="laborIssue(index)"
                            class="cost-line-issue"
                            role="status"
                          >{{ laborIssue(index) }}</small>
                        </td>
                        <td class="cost-number cost-amount-cell">
                          {{ money(liveCosts?.labor[index]) }}
                        </td><td>
                          <input
                            v-model="l.remark"
                            maxlength="500"
                            aria-label="人工备注"
                            :placeholder="l.price === 0 && l.operationId ? '单价为 0 时，请说明原因' : '选填'"
                            :disabled="busy"
                          >
                        </td><td>
                          <button
                            class="cost-button cost-button--danger-link"
                            :disabled="busy"
                            @click="form.labor.splice(index,1)"
                          >
                            移除
                          </button>
                        </td>
                      </tr>
                      <tr v-if="!form.labor.length">
                        <td
                          colspan="5"
                          class="cost-empty-inline"
                        >
                          暂无人工费，可添加明细或填写无需人工费的说明。
                        </td>
                      </tr>
                    </tbody>
                  </table>
                </div>
                <div class="cost-line-add">
                  <button
                    class="cost-button cost-button--soft"
                    :disabled="busy || form.labor.length >= 100"
                    @click="addLabor"
                  >
                    ＋ 添加人工行
                  </button><button
                    class="cost-button cost-manage-operation"
                    :disabled="busy"
                    @click="operationOpen = true"
                  >
                    管理加工项目
                  </button>
                </div>
                <label
                  v-if="!form.labor.length"
                  class="cost-optional-note"
                >说明<input
                  v-model="form.noLaborReason"
                  maxlength="500"
                  placeholder="无需人工费时填写，如外购成品"
                  :disabled="busy"
                ></label>
              </section>
            </main>
            <section class="cost-simple-summary">
              <div class="cost-summary-line">
                <span>材料费 <strong>{{ money(liveCosts?.materialTotal) }}</strong></span><span aria-hidden="true">＋</span><span>人工费 <strong>{{ money(liveCosts?.laborTotal) }}</strong></span><span aria-hidden="true">＝</span><span class="cost-summary-total">产品成本 <strong>{{ money(liveCosts?.total) }}</strong></span><small>{{ liveCosts?.total == null ? '请补全项目、用量或价格' : '每套产品 · 实时计算' }}</small>
              </div><p
                class="cost-meta"
              >
                金额随填写自动更新，保存时核验最新档案价格。
              </p><div
                v-if="recalculated && preview?.errors.length"
                class="cost-notice cost-notice--warning"
              >
                <strong>以下信息待完善，可先保存草稿</strong><ul>
                  <li
                    v-for="issue in preview.errors"
                    :key="issue"
                  >
                    {{ issue }}
                  </li>
                </ul>
              </div><label class="cost-optional-note">备注<input
                v-model="reason"
                maxlength="500"
                placeholder="选填，如本次调整的说明"
                :disabled="busy"
              ></label>
            </section>
            <p
              v-if="error"
              class="cost-editor-error"
              role="alert"
            >
              {{ error }}
            </p>
          </div>
          <div
            v-else
            class="cost-details"
          >
            <div class="cost-detail-controls">
              <div
                class="cost-tabs"
                role="tablist"
                aria-label="成本详情页签"
              >
                <button
                  role="tab"
                  :aria-selected="detailTab === 'cost'"
                  @click="detailTab = 'cost'"
                >
                  成本明细
                </button><button
                  role="tab"
                  :aria-selected="detailTab === 'history'"
                  @click="detailTab = 'history'"
                >
                  变更记录 <span>{{ history.length }}</span>
                </button>
              </div><button
                v-if="writable"
                class="cost-button cost-button--primary"
                :disabled="busy"
                @click="edit"
              >
                {{ versions.some(v => v.status === 'DRAFT') ? '编辑草稿' : '新建成本草稿' }}
              </button>
            </div>
            <template v-if="detailTab === 'cost'">
              <div
                v-if="versions.length"
                class="cost-version-list"
              >
                <table class="cost-version-table">
                  <colgroup><col style="width:165px"><col style="width:110px"><col style="width:110px"><col style="width:125px"><col style="width:180px"><col><col style="width:235px"></colgroup>
                  <thead>
                    <tr>
                      <th>版本 / 状态</th><th class="cost-number">
                        材料费
                      </th><th class="cost-number">
                        人工费
                      </th><th class="cost-number">
                        成本合计
                      </th><th>生效时间</th><th>备注</th><th>操作</th>
                    </tr>
                  </thead>
                  <tbody
                    v-for="v in orderedVersions"
                    :key="v.id"
                    class="cost-version-group"
                    :class="{ 'is-expanded': expandedVersions.includes(v.id) }"
                  >
                    <tr
                      class="cost-version-gap"
                      aria-hidden="true"
                    >
                      <td colspan="7" />
                    </tr>
                    <tr
                      class="cost-version-row"
                      :class="{ 'is-current': v.status === 'EFFECTIVE' }"
                      :data-version-id="v.id"
                    >
                      <td>
                        <div class="cost-version-label">
                          <strong>V{{ v.versionNumber }}</strong><span
                            class="cost-badge"
                            :class="v.status === 'DRAFT' ? 'cost-badge--draft' : v.status === 'EFFECTIVE' ? 'cost-badge--effective' : ''"
                          >{{ v.status === 'DRAFT' ? '草稿' : v.status === 'HISTORICAL' ? '已过期' : '已生效' }}</span>
                        </div><small v-if="v.status === 'HISTORICAL'">已被新版本替换</small><small v-else-if="v.status === 'EFFECTIVE'">当前使用</small>
                      </td>
                      <td class="cost-number">
                        {{ v.snapshot.errors.length ? '—' : money(v.snapshot.materialTotal) }}
                      </td>
                      <td class="cost-number">
                        {{ v.snapshot.errors.length ? '—' : money(v.snapshot.laborTotal) }}
                      </td>
                      <td class="cost-number cost-version-total">
                        <strong>{{ v.snapshot.errors.length ? '—' : money(v.snapshot.total) }}</strong><small v-if="v.snapshot.errors.length">明细待补全</small>
                      </td>
                      <td>{{ v.publishedAt ? beijingDateTime(v.publishedAt) : '—' }}</td>
                      <td class="cost-version-note">
                        {{ v.reason || '—' }}
                      </td>
                      <td>
                        <div class="cost-version-actions">
                          <button
                            class="cost-button cost-button--link"
                            :aria-expanded="expandedVersions.includes(v.id)"
                            :aria-controls="`cost-version-detail-${v.id}`"
                            @click="toggleVersion(v.id)"
                          >
                            {{ expandedVersions.includes(v.id) ? '收起' : '展开明细' }}
                          </button>
                          <button
                            v-if="session.canAccess(['costs.export'])"
                            class="cost-button cost-button--link"
                            :disabled="busy"
                            @click="exportCost(v)"
                          >
                            导出
                          </button>
                          <button
                            v-if="v.status === 'DRAFT' && publishable"
                            class="cost-button cost-version-publish"
                            :disabled="busy || v.stale || !!v.snapshot.errors.length"
                            @click="requestPublish(v)"
                          >
                            确认生效
                          </button>
                          <button
                            v-if="v.status === 'DRAFT' && session.canAccess(['costs.delete'])"
                            class="cost-button cost-button--danger-link"
                            :disabled="busy"
                            @click="requestDelete(v)"
                          >
                            删除草稿
                          </button>
                        </div>
                        <div
                          v-if="v.status === 'DRAFT' && publishBlocker(v)"
                          class="cost-version-blocker"
                        >
                          <small>{{ publishBlocker(v) }}</small><button
                            v-if="writable"
                            class="cost-button cost-button--link"
                            :disabled="busy"
                            @click="edit"
                          >
                            编辑草稿处理
                          </button>
                        </div>
                      </td>
                    </tr>
                    <tr
                      v-if="expandedVersions.includes(v.id)"
                      :id="`cost-version-detail-${v.id}`"
                      class="cost-version-expanded"
                    >
                      <td colspan="7">
                        <CostVersionPanel
                          :version="v"
                          compact
                        />
                      </td>
                    </tr>
                  </tbody>
                </table>
              </div>
              <div
                v-else
                class="cost-empty cost-empty--versions"
              >
                <strong>暂无成本记录</strong><p>{{ writable ? '点击“新建成本草稿”，填写材料和人工费用。' : '该产品尚未维护成本。' }}</p>
              </div>
            </template>
            <section
              v-else
              class="cost-history"
            >
              <h3>成本变更记录</h3><ol v-if="history.length">
                <li
                  v-for="event in history"
                  :key="event.id"
                >
                  <div><strong>{{ actions[event.action] ?? '其他操作' }}</strong><time>{{ beijingDateTime(event.occurredAt) }}</time></div><p>{{ event.detail || '—' }}</p>
                  <dl
                    v-if="costHistoryChanges(event).length"
                    class="cost-change-list"
                  >
                    <div
                      v-for="(change, i) in costHistoryChanges(event)"
                      :key="i"
                    >
                      <dt>{{ change.label }}</dt><dd>
                        <span
                          v-if="change.before !== '—'"
                          class="cost-change-before"
                        >{{ change.before }} → </span><strong>{{ change.after }}</strong>
                      </dd>
                    </div>
                  </dl><small>操作人：{{ event.actorDisplayName }}</small>
                </li>
              </ol><div
                v-else
                class="cost-empty"
              >
                <strong>暂无变更记录</strong><p>保存、发布和导出等操作会在此记录。</p>
              </div>
            </section>
          </div>
        </div>
        <footer class="ui-dialog-actions cost-sheet__footer">
          <template v-if="form">
            <p class="cost-footer-hint">
              保存为草稿，确认生效后才更新产品成本。
            </p><div>
              <button
                class="cost-button cost-button--primary cost-save-button"
                :disabled="busy || !canSave"
                @click="save"
              >
                {{ busy ? '处理中…' : '保存草稿' }}
              </button>
            </div>
          </template>
          <template v-else>
            <p class="cost-footer-hint">
              共 {{ versions.length }} 个版本
            </p>
            <button
              class="cost-button"
              :disabled="busy"
              @click="close"
            >
              关闭
            </button>
          </template>
        </footer>
      </section>
    </div>
    <div
      v-if="operationOpen"
      v-cost-dialog="{ close: closeOperations, blocked: busy }"
      class="operation-dialog cost-modal"
      role="dialog"
      aria-modal="true"
      aria-label="工序管理"
    >
      <section class="operation-dialog__card cost-sheet cost-sheet--compact">
        <header class="cost-sheet__header">
          <div>
            <h2>工序管理</h2><p class="cost-meta">
              维护通用工序名称，具体工价在每个 SKU 中设置。
            </p>
          </div><button
            class="cost-button"
            :disabled="busy"
            @click="closeOperations"
          >
            关闭
          </button>
        </header><div class="cost-sheet__body cost-compact-body">
          <form
            class="cost-operation-form"
            @submit.prevent="saveOperation"
          >
            <label>工序名称<input
              v-model="operationName"
              required
              maxlength="100"
              placeholder="例如：裁剪、包装"
              :disabled="busy"
            ></label><button
              class="cost-button cost-button--primary"
              :disabled="busy"
            >
              {{ operationEdit ? '更新名称' : '新增工序' }}
            </button>
          </form><div class="cost-detail-table">
            <table>
              <thead><tr><th>工序名称</th><th>状态</th><th>操作</th></tr></thead><tbody>
                <tr
                  v-for="o in operations"
                  :key="o.id"
                >
                  <td><strong>{{ o.name }}</strong></td><td>
                    <span
                      class="cost-badge"
                      :class="o.enabled ? 'cost-badge--effective' : 'cost-badge--neutral'"
                    >{{ o.enabled ? '启用' : '停用' }}</span>
                  </td><td>
                    <div class="cost-row-actions">
                      <button
                        class="cost-button cost-button--link"
                        :disabled="busy"
                        @click="operationEdit = o; operationName = o.name"
                      >
                        改名
                      </button><button
                        class="cost-button cost-button--link"
                        :disabled="busy"
                        @click="toggleOperation(o)"
                      >
                        {{ o.enabled ? '停用' : '启用' }}
                      </button>
                    </div>
                  </td>
                </tr><tr v-if="!operations.length">
                  <td
                    colspan="3"
                    class="cost-empty-inline"
                  >
                    暂无工序，请先新增。
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </section>
    </div>

    <UnsavedChangesDialog
      v-if="confirm === 'close'"
      message="尚未保存的输入将被放弃，已保存的成本版本不会受影响。"
      @keep="keepEditing"
      @discard="confirmed"
    />
    <div
      v-if="confirm && confirm !== 'close'"
      v-cost-dialog="{ close: () => { confirm = undefined }, blocked: busy, returnFocus: confirmOpener }"
      class="operation-dialog cost-modal"
      role="dialog"
      aria-modal="true"
      aria-label="确认成本操作"
    >
      <section class="operation-dialog__card cost-sheet cost-sheet--confirm">
        <header class="cost-sheet__header">
          <h2>{{ confirm === 'delete' ? '删除成本草稿？' : '确认成本生效？' }}</h2>
        </header><div class="cost-sheet__body cost-compact-body">
          <p class="cost-confirm-product">
            <span>产品名</span><strong>{{ target?.sku.name }}</strong>
          </p><div
            class="cost-notice"
            :class="confirm === 'publish' ? 'cost-notice--info' : 'cost-notice--warning'"
          >
            {{ confirm === 'publish' ? '确认后更新产品成本，并同步以下辅料关联变化。历史成本保持不变。' : '仅删除当前草稿，历史生效成本保持不变。' }}
          </div>
          <template v-if="confirm === 'publish'">
            <dl
              v-if="publishChanges.length"
              class="cost-change-list cost-publish-changes"
            >
              <div
                v-for="(change, i) in publishChanges"
                :key="i"
              >
                <dt>{{ change.label }}</dt><dd><span class="cost-change-before">{{ change.before }} → </span><strong>{{ change.after }}</strong></dd>
              </div>
            </dl><p
              v-else
              class="cost-meta"
            >
              辅料关联与用量没有变化，仅更新成本版本。
            </p>
          </template>
          <p
            v-if="error"
            role="alert"
            class="cost-line-issue"
          >
            {{ error }}
          </p>
        </div><footer class="ui-dialog-actions cost-sheet__footer">
          <button
            class="cost-button"
            :disabled="busy"
            @click="confirm = undefined"
          >
            取消
          </button><button
            class="cost-button"
            :class="confirm === 'publish' ? 'cost-button--primary' : 'cost-button--danger'"
            :disabled="busy"
            @click="confirmed"
          >
            确认
          </button>
        </footer>
      </section>
    </div>
    <ImagePreviewDialog
      v-if="imagePreview"
      title="产品图片预览"
      :description="imagePreview.name"
      @close="imagePreview = undefined"
    >
      <AuthenticatedCatalogImage
        :image-id="imagePreview.id"
        :alt="imagePreview.name"
        variant="original"
      />
    </ImagePreviewDialog>
  </section>
</template>
