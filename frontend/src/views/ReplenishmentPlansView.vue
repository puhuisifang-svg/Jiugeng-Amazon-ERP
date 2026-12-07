<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import '@/styles/businessWorkbench.css'
import { session } from '@/state/session'
import { replenishmentApi, type ReplenishmentPlan, type PlanListRow } from '@/api/replenishment'
import { beijingDateTime } from '@/utils/dateTime'
import AccessDialog from '@/components/AccessDialog.vue'
import CustomerSearchSelect from '@/components/CustomerSearchSelect.vue'
import DatePicker from '@/components/DatePicker.vue'
import ListPagination from '@/components/ListPagination.vue'
import TableViewport from '@/components/TableViewport.vue'
import RowMoreActions from '@/components/RowMoreActions.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import ReplenishmentImageExport from '@/components/ReplenishmentImageExport.vue'
import ReplenishmentEditor from '@/components/ReplenishmentEditor.vue'
import ReplenishmentDetail from '@/components/ReplenishmentDetail.vue'
import ReplenishmentProductImage from '@/components/ReplenishmentProductImage.vue'
import '@/styles/replenishment.css'
const rows = ref<PlanListRow[]>([]), total = ref(0), page = ref(1), size = ref(20), q = ref(''), from = ref(''), to = ref(''), customer = ref<{ id: string; name: string }>()
const loading = ref(false), error = ref(''), success = ref(''), editorOpen = ref(false), editing = ref<ReplenishmentPlan>(), copying = ref(false), detailId = ref(''), relatedId = ref(''), deleteTarget = ref<PlanListRow>(), deleting = ref(false), deleteError = ref(''), opening = ref(false)
const imageExportId = ref('')
const writable = computed(() => session.canAccess(['replenishment.write']))
const editorRef = ref<InstanceType<typeof ReplenishmentEditor>>()
onBeforeRouteLeave(() => editorRef.value?.canLeave() ?? true)
onBeforeRouteUpdate(() => editorRef.value?.canLeave() ?? true)
let sequence = 0
async function load() { const current = ++sequence; loading.value = true; error.value = ''; try { const result = await replenishmentApi.list({ q: q.value, customerId: customer.value?.id ?? '', from: from.value, to: to.value, page: page.value - 1, size: size.value }); if (current === sequence) { rows.value = result.items; total.value = result.totalCount; if (!rows.value.length && page.value > 1) { page.value = Math.max(1, Math.ceil(total.value / size.value)); void load() } } } catch (e) { if (current === sequence) error.value = e instanceof Error ? e.message : '计划加载失败' } finally { if (current === sequence) loading.value = false } }
function search() { page.value = 1; void load() }
function reset() { q.value = ''; customer.value = undefined; from.value = ''; to.value = ''; search() }
function create() { editing.value = undefined; copying.value = false; editorOpen.value = true }
function edit(plan: ReplenishmentPlan, copy = false) { detailId.value = ''; editing.value = plan; copying.value = copy; editorOpen.value = true }
async function editRow(plan: PlanListRow, copy = false) { if (opening.value) return; opening.value = true; error.value = ''; try { edit(await replenishmentApi.get(plan.id), copy) } catch (e) { error.value = e instanceof Error ? e.message : '计划加载失败' } finally { opening.value = false } }
async function saved() { editorOpen.value = false; success.value = ''; success.value = '备货计划已保存'; page.value = 1; await load(); if (error.value) error.value = `计划已保存，但列表刷新失败：${error.value}` }
async function remove() { if (!deleteTarget.value || deleting.value) return; deleting.value = true; deleteError.value = ''; try { await replenishmentApi.remove(deleteTarget.value); deleteTarget.value = undefined; success.value = '备货计划已删除'; await load() } catch (e) { deleteError.value = e instanceof Error ? e.message : '删除失败' } finally { deleting.value = false } }
onMounted(load)
</script>
<template>
  <section class="business-workbench replenishment-workbench">
    <form
      class="filter-panel plan-filters"
      @submit.prevent="search"
    >
      <label>搜索 <input
        v-model="q"
        placeholder="批次 / 商品 / 客户 SKU"
        maxlength="200"
      ></label><label>客户 <CustomerSearchSelect
        :selected="customer"
        label="筛选客户"
        @select="customer = $event"
      /></label><label>计划日期 <DatePicker
        v-model="from"
        v-model:end="to"
        range
      /></label><button
        type="submit"
        class="plan-query"
        :disabled="loading"
      >
        搜索
      </button><button
        type="button"
        class="filter-reset-button"
        :disabled="loading"
        @click="reset"
      >
        重置
      </button>
    </form>
    <div class="business-toolbar page-actions plan-toolbar">
      <button
        v-if="writable"
        class="ui-button-primary"
        @click="create"
      >
        ＋ 新建备货计划
      </button><span>按批次安排备货，月销和库存填写后自动计算</span>
    </div>
    <p
      v-if="error"
      class="plan-error"
      role="alert"
    >
      {{ error }} <button @click="load">
        重试
      </button>
    </p>
    <TableViewport>
      <table
        class="plan-list"
        :aria-busy="loading"
      >
        <thead><tr><th>批次 / 客户</th><th>商品</th><th>计划日期</th><th>备货月数</th><th>需备货 / 总项数</th><th>备货合计</th><th>备注</th><th>更新时间</th><th>操作</th></tr></thead><tbody>
          <tr v-if="!rows.length">
            <td
              colspan="9"
              class="plan-empty"
            >
              {{ loading ? '正在加载…' : '暂无备货计划' }}<p v-if="!loading">
                创建一个批次，把客户商品的月销和库存放在一起核对。
              </p>
            </td>
          </tr>
          <tr
            v-for="plan in rows"
            :key="plan.id"
          >
            <td>
              <button
                class="plan-link plan-name"
                @click="detailId = plan.id"
              >
                {{ plan.name }}
              </button><small>{{ plan.customerName }}<span v-if="plan.market"> · {{ plan.market }}</span></small>
            </td><td>
              <div
                v-if="plan.firstProduct"
                class="plan-product"
              >
                <ReplenishmentProductImage :product="plan.firstProduct" /><span>{{ plan.firstProduct.name }}<small>共 {{ plan.itemCount }} 项商品</small></span>
              </div>
            </td><td>{{ plan.planDate }}</td><td>{{ plan.months }} 个月</td><td><strong>{{ plan.neededItems }}</strong> / {{ plan.itemCount }}</td><td class="plan-quantity">
              {{ Object.entries(plan.totals).map(([unit, quantity]) => `${quantity.toLocaleString('zh-CN')} ${unit}`).join(' / ') }}
            </td><td class="plan-note">
              {{ plan.remark || '—' }}
            </td><td>{{ beijingDateTime(plan.updatedAt) }}</td><td>
              <div class="plan-actions">
                <button
                  class="plan-link"
                  @click="detailId = plan.id"
                >
                  详情
                </button><RowMoreActions
                  v-if="writable || session.canAccess(['replenishment.delete']) || session.canAccess(['replenishment.export'])"
                  :label="`${plan.name}更多操作`"
                >
                  <button
                    v-if="writable"
                    :disabled="opening"
                    @click="editRow(plan)"
                  >
                    编辑
                  </button><button
                    v-if="writable"
                    :disabled="opening"
                    @click="editRow(plan, true)"
                  >
                    复制
                  </button><button
                    v-if="session.canAccess(['replenishment.export'])"
                    @click="imageExportId = plan.id"
                  >
                    导出图片
                  </button><button
                    v-if="session.canAccess(['replenishment.delete'])"
                    class="plan-danger"
                    @click="deleteTarget = plan; deleteError = ''"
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
    <ListPagination
      :total="total"
      :page="page"
      :page-size="size"
      :disabled="loading"
      @update:page="page = $event; load()"
      @update:page-size="size = $event; page = 1; load()"
    />
    <ReplenishmentEditor
      v-if="editorOpen"
      ref="editorRef"
      :plan="editing"
      :copy="copying"
      @close="editorOpen = false"
      @saved="saved"
      @inspect="relatedId = $event"
    />
    <ReplenishmentDetail
      v-if="detailId"
      :id="detailId"
      :key="detailId"
      @close="detailId = ''"
      @edit="edit($event)"
      @copy="edit($event, true)"
    />
    <ReplenishmentDetail
      v-if="relatedId"
      :id="relatedId"
      :key="relatedId"
      read-only
      @close="relatedId = ''"
    />
    <AccessDialog
      v-if="deleteTarget"
      title="删除备货计划？"
      :busy="deleting"
      @close="deleteTarget = undefined"
    >
      <p>将删除「{{ deleteTarget.name }}」。实际库存不受影响。</p><p
        v-if="deleteError"
        class="plan-error"
        role="alert"
      >
        {{ deleteError }}
      </p><template #footer>
        <button
          :disabled="deleting"
          @click="deleteTarget = undefined"
        >
          取消
        </button><button
          class="plan-danger"
          :disabled="deleting"
          @click="remove"
        >
          {{ deleting ? '删除中…' : '确认删除' }}
        </button>
      </template>
    </AccessDialog>
    <ReplenishmentImageExport
      v-if="imageExportId"
      :id="imageExportId"
      @close="imageExportId = ''"
    />
    <SuccessToast :message="success" />
  </section>
</template>
