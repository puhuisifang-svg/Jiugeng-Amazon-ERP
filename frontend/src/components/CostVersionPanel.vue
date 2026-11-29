<script setup lang="ts">
import { costMoney } from '@/utils/productCost'
import { beijingDateTime } from '@/utils/dateTime'


import type { CostVersion } from '@/api/costs'
defineProps<{ version: CostVersion; compact?: boolean }>()
const labels: Record<string, string> = { DRAFT: '草稿', EFFECTIVE: '已生效', HISTORICAL: '已过期' }
const basis = { PIECE: '每套', BOX: '每箱', BATCH: '每批' }
</script>
<template>
  <article
    class="cost-version"
    :class="{ 'cost-version--compact': compact }"
  >
    <header
      v-if="!compact"
      class="cost-version__header"
    >
      <div>
        <strong>V{{ version.versionNumber }}</strong><span
          class="cost-badge"
          :class="`cost-badge--${version.status.toLowerCase()}`"
        >{{ labels[version.status] }}</span>
      </div><small>{{ beijingDateTime(version.publishedAt ?? version.createdAt) }}</small>
    </header>
    <div
      v-if="!compact"
      class="cost-metrics"
      aria-label="版本成本汇总"
    >
      <div><span>材料费</span><strong><small>¥</small>{{ costMoney(version.snapshot.materialTotal) }}</strong></div>
      <div><span>人工费</span><strong><small>¥</small>{{ costMoney(version.snapshot.laborTotal) }}</strong></div>
      <div class="cost-metrics__total">
        <span>{{ version.snapshot.errors.length ? '当前小计 · 待完善' : '产品成本' }}</span><strong><small>¥</small>{{ costMoney(version.snapshot.total) }}</strong><small>/ {{ version.input.unit }}</small>
      </div>
    </div>
    <p
      v-if="!compact"
      class="cost-meta"
    >
      产品成本 = 材料费 + 人工费
    </p>
    <div
      v-if="version.stale"
      class="cost-notice cost-notice--warning"
    >
      来源已变化。此版本金额保持不变，请在草稿中重新核算。
    </div>
    <section class="cost-detail-section">
      <header><h3><span class="cost-section-mark">01</span>材料明细</h3><span>{{ version.snapshot.materials.length }} 项</span></header>
      <div class="cost-detail-table">
        <table>
          <thead>
            <tr>
              <th>辅料 / 用量依据</th><th class="cost-number">
                成本 / {{ version.input.unit }}
              </th>
            </tr>
          </thead><tbody>
            <tr
              v-for="m in version.snapshot.materials"
              :key="m.input.materialId"
            >
              <td><strong>{{ m.name }}</strong><small>用量 {{ m.input.quantity }} {{ m.input.usageUnit }} · 单价 {{ m.price == null ? '缺价格' : costMoney(m.price) }} 元 / {{ m.unit }}</small><small v-if="m.input.remark">{{ m.input.remark }}</small></td><td class="cost-number">
                <span
                  v-if="m.price === null"
                  class="cost-badge cost-badge--warning"
                >待完善</span><strong v-else>{{ costMoney(m.amount) }}</strong>
              </td>
            </tr><tr v-if="!version.snapshot.materials.length">
              <td
                colspan="2"
                class="cost-empty-inline"
              >
                无物料 · {{ version.input.noMaterialReason || '尚未说明原因' }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
    <section class="cost-detail-section">
      <header><h3><span class="cost-section-mark">02</span>人工明细</h3><span>{{ version.snapshot.labor.length }} 道工序</span></header>
      <div class="cost-detail-table">
        <table>
          <thead>
            <tr>
              <th>工序 / 计价依据</th><th class="cost-number">
                成本 / {{ version.input.unit }}
              </th>
            </tr>
          </thead><tbody>
            <tr
              v-for="(l,index) in version.snapshot.labor"
              :key="index"
            >
              <td><strong>{{ l.name }}</strong><small>单价 {{ costMoney(l.input.price) }} · {{ basis[l.input.basis] }}</small><small v-if="l.input.remark">{{ l.input.remark }}</small></td><td class="cost-number">
                <strong>{{ costMoney(l.amount) }}</strong>
              </td>
            </tr><tr v-if="!version.snapshot.labor.length">
              <td
                colspan="2"
                class="cost-empty-inline"
              >
                无人工 · {{ version.input.noLaborReason || '尚未说明原因' }}
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
    <div
      v-if="version.snapshot.errors.length"
      class="cost-notice cost-notice--warning"
    >
      <strong>生效前需要完善</strong><ul>
        <li
          v-for="issue in version.snapshot.errors"
          :key="issue"
        >
          {{ issue }}
        </li>
      </ul>
    </div>
    <div
      v-if="!compact"
      class="cost-version__reason"
    >
      <span>变更原因</span><p>{{ version.reason }}</p>
    </div>
  </article>
</template>
