<script setup lang="ts">
import { computed } from 'vue'
import type { PendingShipment } from '@/api/dashboard'
import { boxPlan } from '@/ui/shipmentTransfer'
import { shipmentUnit } from '@/ui/shipmentUnits'

const props = defineProps<{ item: PendingShipment; disabled: boolean; compact?: boolean }>()
const boxes = defineModel<string>({ required: true })
const plan = computed(() => boxPlan(props.item, boxes.value))
const unit = computed(() => shipmentUnit(props.item.quantityUnit))
const format = new Intl.NumberFormat('zh-CN', { maximumFractionDigits: 3 })
</script>

<template>
  <section
    class="box-transfer"
    :class="{ 'box-transfer--compact': compact }"
  >
    <div class="box-transfer__line">
      <label>发货箱数
        <span class="box-transfer__field">
          <input
            :value="boxes"
            type="number"
            inputmode="numeric"
            min="1"
            :max="item.boxCount"
            step="1"
            :aria-label="compact ? item.productName + ' 发货箱数' : '发货箱数'"
            :aria-invalid="!!plan.error"
            :disabled="disabled"
            required
            @input="boxes = ($event.target as HTMLInputElement).value"
            @focus="($event.target as HTMLInputElement).select()"
          >箱
        </span>
      </label>
      <button
        class="box-transfer__all"
        type="button"
        :disabled="disabled || Number(boxes) === item.boxCount"
        @click="boxes = String(item.boxCount)"
      >
        全部 {{ format.format(item.boxCount) }} 箱
      </button>
    </div>
    <div class="box-transfer__pack">
      待发 {{ format.format(item.quantity) }} {{ unit }}<template v-if="plan.perBox">
        · {{ plan.inferred ? '均分每箱' : '每箱' }} {{ format.format(plan.perBox) }} {{ unit }}
      </template>
    </div>
    <p
      v-if="plan.error"
      class="box-transfer__error"
      role="alert"
    >
      {{ plan.error }}
    </p>
    <div
      v-else
      class="box-transfer__totals"
      aria-live="polite"
    >
      <span>发货数量 <strong>{{ format.format(plan.quantity) }} {{ unit }}</strong></span>
      <span>剩余待发 <b>{{ format.format(plan.remainingBoxes) }} 箱 · {{ format.format(plan.remainingQuantity) }} {{ unit }}</b></span>
    </div>
  </section>
</template>

<style scoped>
.box-transfer { display: grid; gap: 9px; padding: 14px; border: 1px solid #d8e3f1; border-radius: 8px; background: #f7faff; color: #30425e; font-size: 14px; }
.box-transfer__line, .box-transfer__line label, .box-transfer__field, .box-transfer__totals { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; }
.box-transfer .box-transfer__line label { margin: 0; flex-direction: row; width: auto; font-weight: 600; color: #263850; }
.box-transfer .box-transfer__line .box-transfer__field input { width: 92px; height: 36px; min-width: 0; box-sizing: border-box; padding: 0 8px; border: 1px solid #bacce2; border-radius: 5px; background: white; color: #18365d; font: inherit; font-variant-numeric: tabular-nums; }
.box-transfer .box-transfer__line input[aria-invalid=true] { border-color: #c23b31; }
.box-transfer .box-transfer__line .box-transfer__all { height: 32px; min-width: 0; padding: 0 3px; border: 0; background: transparent; color: #175fc2; font: inherit; cursor: pointer; margin-left: auto; }
.box-transfer .box-transfer__line .box-transfer__all:disabled { color: #62758e; opacity: 1; cursor: default; }
.box-transfer__pack { color: #5b6f89; font-size: 13px; }
.box-transfer__totals { border-top: 1px solid #dce6f2; padding-top: 10px; justify-content: space-between; font-size: 13px; }
.box-transfer__totals strong { font-size: 18px; color: #165bb6; margin-left: 4px; }
.box-transfer__error { margin: 0; color: #b42318; }
.box-transfer--compact { gap: 4px; padding: 8px; font-size: 13px; }
.box-transfer--compact .box-transfer__totals { gap: 4px; padding-top: 5px; }
.box-transfer--compact .box-transfer__totals strong { font-size: 14px; }
</style>
