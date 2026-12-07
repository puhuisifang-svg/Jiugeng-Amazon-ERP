<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { replenishmentApi, type PlanHistory, type ReplenishmentPlan } from '@/api/replenishment'
import { planChanges, planSummary } from '@/utils/replenishment'
import { beijingDateTime } from '@/utils/dateTime'
import { session } from '@/state/session'
import ReplenishmentImageExport from './ReplenishmentImageExport.vue'
import AccessDialog from './AccessDialog.vue'
import ListPagination from './ListPagination.vue'
import ReplenishmentProductImage from './ReplenishmentProductImage.vue'
const props = defineProps<{ id: string; readOnly?: boolean }>()
const emit = defineEmits<{ close: []; edit: [ReplenishmentPlan]; copy: [ReplenishmentPlan] }>()
const plan = ref<ReplenishmentPlan>(), loading = ref(false), error = ref(''), onlyNeeded = ref(false), tab = ref('items'), history = ref<PlanHistory[]>([]), exporting = ref(false), historyLoaded = ref(false)
const imageExport = ref(false)
const historyPage = ref(1), historyTotal = ref(0)
const rows = computed(() => plan.value?.details.items.filter(i => !onlyNeeded.value || Number(i.quantity) > 0) ?? [])
const summary = computed(() => plan.value ? planSummary(plan.value.details) : undefined)
async function load() { loading.value = true; error.value = ''; try { plan.value = await replenishmentApi.get(props.id) } catch (e) { error.value = e instanceof Error ? e.message : '加载失败' } finally { loading.value = false } }
async function loadHistory() { tab.value = 'history'; if (historyLoaded.value) return; error.value = ''; loading.value = true; try { const result = await replenishmentApi.history(props.id, historyPage.value); history.value = result.items; historyTotal.value = result.total; historyLoaded.value = true } catch (e) { error.value = e instanceof Error ? e.message : '历史加载失败' } finally { loading.value = false } }
async function download() { if (!plan.value || exporting.value) return; exporting.value = true; error.value = ''; try { await replenishmentApi.export(plan.value.id, onlyNeeded.value, plan.value.details.name) } catch (e) { error.value = e instanceof Error ? e.message : '导出失败' } finally { exporting.value = false } }
onMounted(load)
</script>
<template>
  <AccessDialog
    title="备货计划详情"
    wide
    dialog-class="plan-detail"
    :busy="exporting"
    @close="emit('close')"
  >
    <p
      v-if="error"
      class="plan-error"
      role="alert"
    >
      {{ error }} <button @click="tab === 'history' ? loadHistory() : load()">
        重试
      </button>
    </p>
    <p v-if="loading">
      正在加载…
    </p>
    <template v-if="plan">
      <div class="plan-detail-heading">
        <div><h3>{{ plan.details.name }}</h3><p>{{ plan.customerName }}<span v-if="plan.details.market"> · {{ plan.details.market }}</span></p><small>{{ plan.number }}</small></div><div class="plan-total">
          <small>备货合计</small><strong>{{ summary?.totals }}</strong><small>{{ summary?.needed }} 项需备货 / 共 {{ plan.details.items.length }} 项</small>
        </div>
      </div>
      <div class="plan-detail-meta">
        <span>计划日期 <strong>{{ plan.details.planDate }}</strong></span><span>备货月数 <strong>{{ plan.details.months }} 个月</strong></span><span>更新时间 <strong>{{ beijingDateTime(plan.updatedAt) }}</strong></span>
      </div>
      <p
        v-if="plan.details.remark"
        class="plan-note"
      >
        备注：{{ plan.details.remark }}
      </p>
      <div class="plan-tabs">
        <button
          :class="{ active: tab === 'items' }"
          @click="tab = 'items'"
        >
          商品明细
        </button><button
          :class="{ active: tab === 'history' }"
          @click="loadHistory"
        >
          变更记录
        </button><label v-if="tab === 'items'"><input
          v-model="onlyNeeded"
          type="checkbox"
        >只看需备货</label>
      </div>
      <div
        v-if="tab === 'items'"
        class="plan-edit-table"
      >
        <table>
          <thead>
            <tr>
              <th>商品</th><th class="plan-number">
                月销
              </th><th class="plan-number">
                FBA 库存
              </th><th class="plan-number">
                AWD 库存
              </th><th class="plan-number">
                建议数量
              </th><th class="plan-number">
                备货数量
              </th><th class="plan-number">
                箱数
              </th><th>备注</th>
            </tr>
          </thead><tbody>
            <tr v-if="!rows.length">
              <td
                colspan="8"
                class="plan-empty"
              >
                本批次暂无需要备货的商品
              </td>
            </tr>
            <tr
              v-for="item in rows"
              :key="item.product.id"
            >
              <td>
                <div class="plan-product">
                  <ReplenishmentProductImage :product="item.product" /><span><strong>{{ item.product.name }}</strong><small>{{ item.product.sku }} · {{ item.product.unit }}</small></span>
                </div>
              </td><td class="plan-number">
                {{ item.monthlySales }}
              </td><td class="plan-number">
                {{ item.fbaStock }}
              </td><td class="plan-number">
                {{ item.awdStock }}
              </td><td class="plan-number">
                <strong :class="{ 'plan-muted': item.suggestedQuantity === 0 }">{{ (item.suggestedQuantity ?? Number(item.quantity)).toLocaleString('zh-CN') }}</strong><small>{{ item.product.unit }}</small><details class="plan-formula">
                  <summary>查看计算</summary>{{ item.monthlySales }} × {{ plan.details.months }} − {{ item.fbaStock }} − {{ item.awdStock }}<span v-if="item.suggestedQuantity === 0">，无需备货</span>
                </details>
              </td><td class="plan-number">
                <strong>{{ Number(item.quantity).toLocaleString('zh-CN') }}</strong><small>{{ item.product.unit }}</small>
              </td><td class="plan-number">
                {{ item.cartons ?? '—' }}
              </td><td class="plan-note">
                {{ item.remark || '—' }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>
      <div
        v-else
        class="plan-history"
      >
        <p v-if="historyLoaded && !history.length">
          暂无变更记录
        </p><article
          v-for="event in history"
          :key="event.id"
        >
          <header><strong>{{ event.detail }}</strong><span>{{ event.actorDisplayName }} · {{ beijingDateTime(event.occurredAt) }}</span></header><dl>
            <template
              v-for="change in planChanges(event.beforeValue, event.afterValue)"
              :key="change.label"
            >
              <dt>{{ change.label }}</dt><dd>
                <template v-if="Object.keys(event.beforeValue ?? {}).length">
                  <span class="plan-muted">{{ change.before }}</span> →
                </template>{{ change.after }}
              </dd>
            </template>
          </dl>
        </article>
      </div>
    </template>
    <ListPagination
      v-if="tab === 'history' && historyLoaded"
      :total="historyTotal"
      :page="historyPage"
      :page-size="20"
      :sizes="[20]"
      :disabled="loading"
      @update:page="historyPage = $event; historyLoaded = false; loadHistory()"
    />
    <template #footer>
      <span class="plan-footnote">保存时的数量快照，不影响实际库存</span><button
        v-if="plan && session.canAccess(['replenishment.export'])"
        class="plan-outline"
        :disabled="exporting"
        @click="download"
      >
        {{ exporting ? '导出中…' : onlyNeeded ? '导出需备货商品' : '导出 Excel' }}
      </button><button
        v-if="plan && session.canAccess(['replenishment.export'])"
        class="plan-outline"
        :disabled="exporting"
        @click="imageExport = true"
      >
        导出图片
      </button><button
        v-if="plan && !readOnly && session.canAccess(['replenishment.write'])"
        class="plan-outline"
        :disabled="exporting"
        @click="emit('copy', plan)"
      >
        复制计划
      </button><button
        v-if="plan && !readOnly && session.canAccess(['replenishment.write'])"
        class="ui-button-primary"
        :disabled="exporting"
        @click="emit('edit', plan)"
      >
        编辑计划
      </button><button
        :disabled="exporting"
        @click="emit('close')"
      >
        关闭
      </button>
    </template>
  </AccessDialog>
  <ReplenishmentImageExport
    v-if="imageExport"
    :id="id"
    :needed="onlyNeeded"
    @close="imageExport = false"
  />
</template>
