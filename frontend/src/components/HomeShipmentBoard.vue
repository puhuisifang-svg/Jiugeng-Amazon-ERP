<script setup lang="ts">
import { computed } from 'vue'
import type { PendingShipment, TodayShipment, ShipmentType } from '@/api/dashboard'
import HomeShipmentCard from './HomeShipmentCard.vue'
type Shipment = PendingShipment | TodayShipment
const props = defineProps<{ items: Shipment[]; scope: 'today-shipments' | 'pending-shipments'; selectedIds: string[]; disabled: boolean; canTransfer?: boolean }>()
const emit = defineEmits<{ select: [id: string]; selectAll: [type: ShipmentType]; transfer: [item: PendingShipment] }>()
const domestic = computed(() => props.items.filter(item => item.shipmentType !== 'FBA'))
const foreign = computed(() => props.items.filter(item => item.shipmentType === 'FBA'))
function selection(items: Shipment[]) {
  const eligible = items.filter(item => item.variantId && item.customerProduct)
  const count = eligible.filter(item => props.selectedIds.includes(item.id)).length
  return { all: eligible.length > 0 && count === eligible.length, partial: count > 0 && count < eligible.length, empty: !eligible.length }
}
const domesticSelection = computed(() => selection(domestic.value))
const foreignSelection = computed(() => selection(foreign.value))
</script>
<template>
  <div class="home-shipment-board">
    <section
      class="shipment-lane shipment-lane--domestic"
      aria-label="国内"
    >
      <header class="shipment-lane-heading">
        <h2>国内</h2><small>{{ domestic.length }} 项</small>
        <label
          v-if="scope === 'today-shipments'"
          class="shipment-lane-select-all"
        ><input
          type="checkbox"
          aria-label="全选国内今日发货"
          :checked="domesticSelection.all"
          :indeterminate="domesticSelection.partial"
          :disabled="disabled || domesticSelection.empty"
          @change="emit('selectAll', 'DOMESTIC')"
        >全选</label>
      </header>
      <p
        v-if="!domestic.length"
        class="shipment-lane-empty"
      >
        暂无国内发货安排
      </p>
      <div
        v-else
        class="domestic-shipment-rows"
      >
        <HomeShipmentCard
          v-for="item in domestic"
          :key="item.id"
          :item="item"
          :scope="scope"
          :selected="selectedIds.includes(item.id)"
          :disabled="disabled"
          :can-transfer="canTransfer"
          @select="emit('select',$event)"
          @transfer="emit('transfer',$event)"
        />
      </div>
    </section>
    <section
      class="shipment-lane shipment-lane--foreign"
      aria-label="国外"
    >
      <header class="shipment-lane-heading">
        <h2>国外</h2><small>{{ foreign.length }} 项</small>
        <label
          v-if="scope === 'today-shipments'"
          class="shipment-lane-select-all"
        ><input
          type="checkbox"
          aria-label="全选国外今日发货"
          :checked="foreignSelection.all"
          :indeterminate="foreignSelection.partial"
          :disabled="disabled || foreignSelection.empty"
          @change="emit('selectAll', 'FBA')"
        >全选</label>
      </header>
      <p
        v-if="!foreign.length"
        class="shipment-lane-empty"
      >
        暂无国外发货安排
      </p>
      <div
        v-else
        class="fba-product-grid"
      >
        <HomeShipmentCard
          v-for="item in foreign"
          :key="item.id"
          :item="item"
          :scope="scope"
          :selected="selectedIds.includes(item.id)"
          :disabled="disabled"
          :can-transfer="canTransfer"
          @select="emit('select',$event)"
          @transfer="emit('transfer',$event)"
        />
      </div>
    </section>
  </div>
</template>
<style scoped>
.home-shipment-board{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;padding:10px;align-items:stretch;min-width:0;--shipment-row-height:108px}.shipment-lane{min-width:0;border:1px solid var(--line);border-radius:6px;overflow:clip;background:#fff}.shipment-lane-heading{position:sticky;top:0;z-index:2;display:flex;align-items:center;gap:8px;height:36px;box-sizing:border-box;padding:0 10px;border-bottom:1px solid var(--line);background:#f2f6fc}.shipment-lane-heading h2{margin:0;font-size:14px}.shipment-lane-heading small{font-size:12px;color:var(--muted)}.shipment-lane--foreign .shipment-lane-heading{background:#edf6f3}.fba-product-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px;padding:0 8px 8px;background:#fafbfd}.shipment-lane-empty{font-size:13px;color:var(--muted);text-align:center;padding:30px 10px}@media(max-width:600px){.home-shipment-board{grid-template-columns:1fr;padding:8px;gap:10px}}@media(max-width:360px){.fba-product-grid{grid-template-columns:1fr}}
.shipment-lane-select-all{display:inline-flex;align-items:center;gap:5px;margin-left:8px;min-height:32px;font-size:12px;color:var(--muted);cursor:pointer}.shipment-lane-select-all input{width:14px;height:14px;min-height:0;margin:0;accent-color:var(--accent)}
.home-shipment-board{min-height:100%}.shipment-lane{background:#f3f5f8}.fba-product-grid{background:transparent}
</style>
