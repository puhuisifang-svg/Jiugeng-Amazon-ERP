<script setup lang="ts">
import { computed, shallowReactive, shallowRef, watch, type ShallowRef } from 'vue'
import { domainApi, type ProductDetailDto } from '@/api/domain'
import { foreignShipmentFamilies } from '@/utils/homeShipmentGroups'
import type { PendingShipment, TodayShipment, ShipmentType } from '@/api/dashboard'
import HomeShipmentCard from './HomeShipmentCard.vue'
type Shipment = PendingShipment | TodayShipment
const props = defineProps<{ items: Shipment[]; scope: 'today-shipments' | 'pending-shipments'; selectedIds: string[]; disabled: boolean; canTransfer?: boolean }>()
const emit = defineEmits<{ select: [id: string]; selectAll: [type: ShipmentType]; transfer: [item: PendingShipment] }>()
const domestic = computed(() => props.items.filter(item => item.shipmentType !== 'FBA'))
const families = computed(() => foreignShipmentFamilies(props.items))
const foreign = computed(() => families.value.flatMap(family => family.items))

// One product lookup supplies the parent name and every variant image in the group.
const products = shallowReactive(new Map<string, ShallowRef<ProductDetailDto | null | undefined>>())
watch(() => props.items.map(item => item.productId), ids => {
  const visible = new Set(ids.filter(Boolean))
  for (const id of products.keys()) if (!visible.has(id)) products.delete(id)
  for (const id of visible) {
    if (products.has(id)) continue
    const entry = shallowRef<ProductDetailDto | null>()
    products.set(id, entry)
    void domainApi.product(id).then(value => { entry.value = value }, () => { entry.value = null })
  }
}, { immediate: true })
function familyName(id: string) {
  const product = products.get(id)?.value
  return product?.productName || product?.nameZh || '同一父体'
}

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
          :product="products.get(item.productId)?.value"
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
        <section
          v-for="family in families"
          :key="family.key"
          class="shipment-family"
          :aria-label="family.items.length > 1 ? familyName(family.productId) : undefined"
        >
          <h3
            v-if="family.items.length > 1"
            class="shipment-family-heading"
          >
            <svg
              viewBox="0 0 20 20"
              aria-hidden="true"
            >
              <path d="M10 2 2 6l8 4 8-4-8-4ZM2 10l8 4 8-4M2 14l8 4 8-4" />
            </svg>
            <span>{{ familyName(family.productId) }}</span>
            <small><template v-if="family.variantCount > 1">{{ family.variantCount }} 个变体 · </template>{{ family.items.length }} 条</small>
          </h3>
          <HomeShipmentCard
            v-for="item in family.items"
            :key="item.id"
            :item="item"
            :product="products.get(item.productId)?.value"
            :scope="scope"
            :selected="selectedIds.includes(item.id)"
            :disabled="disabled"
            :can-transfer="canTransfer"
            @select="emit('select',$event)"
            @transfer="emit('transfer',$event)"
          />
        </section>
      </div>
    </section>
  </div>
</template>
<style scoped>
.home-shipment-board{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;padding:10px;align-items:stretch;min-width:0;--shipment-row-height:108px}.shipment-lane{min-width:0;border:1px solid var(--line);border-radius:6px;overflow:clip;background:#fff}.shipment-lane-heading{position:sticky;top:0;z-index:2;display:flex;align-items:center;gap:8px;height:36px;box-sizing:border-box;padding:0 10px;border-bottom:1px solid var(--line);background:#f2f6fc}.shipment-lane-heading h2{margin:0;font-size:14px}.shipment-lane-heading small{font-size:12px;color:var(--muted)}.shipment-lane--foreign .shipment-lane-heading{background:#edf6f3}.shipment-lane-empty{font-size:13px;color:var(--muted);text-align:center;padding:30px 10px}@media(max-width:600px){.home-shipment-board{grid-template-columns:1fr;padding:8px;gap:10px}}
.shipment-lane-select-all{display:inline-flex;align-items:center;gap:5px;margin-left:8px;min-height:32px;font-size:12px;color:var(--muted);cursor:pointer}.shipment-lane-select-all input{width:14px;height:14px;min-height:0;margin:0;accent-color:var(--accent)}
.home-shipment-board{min-height:100%}.shipment-lane{background:#f3f5f8}
.fba-product-grid { display: grid; grid-template-columns: minmax(0, 1fr); gap: 8px; padding: 8px; }
.shipment-family { container: shipment-family / inline-size; min-width: 0; border: 1px solid #dfe6ee; border-radius: 7px; background: #fff; }
.shipment-family-heading {
  display: flex; align-items: center; gap: 7px; margin: 0; padding: 7px 12px;
  border-radius: 6px 6px 0 0; border-bottom: 1px solid #e3eaf0; background: #f6f9fb;
  color: #253a50; font-size: 13px; font-weight: 600; line-height: 18px; overflow-wrap: anywhere;
}
.shipment-family-heading svg { width: 15px; height: 15px; flex: none; fill: none; stroke: #367c73; stroke-width: 1.6; stroke-linejoin: round; stroke-linecap: round; }
.shipment-family-heading small { margin-left: auto; flex: none; font-size: 12px; font-weight: 400; color: #62738a; }
@media (max-width: 700px) { .fba-product-grid { padding: 5px; gap: 6px; } }
</style>
