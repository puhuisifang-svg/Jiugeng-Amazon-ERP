<script setup lang="ts">
import { computed, ref, shallowReactive, shallowRef, watch, type ShallowRef } from 'vue'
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
const board = ref<HTMLElement>()
const locatedId = ref('')
watch(() => props.scope, () => { locatedId.value = '' })

function locate(ids: Set<string>) {
  // Use the displayed order, including the original foreign parent grouping.
  const cards = Array.from(board.value?.querySelectorAll<HTMLElement>('[data-shipment-id]') ?? [])
    .filter(card => ids.has(card.dataset.shipmentId!))
  if (!cards.length) return
  const previous = cards.findIndex(card => card.dataset.shipmentId === locatedId.value)
  const card = cards[(previous + 1) % cards.length]!
  locatedId.value = card.dataset.shipmentId!
  card.scrollIntoView?.({ block: 'center', inline: 'nearest' })
}
defineExpose({ locate })

function boxSummary(items: Shipment[]) {
  if (!items.length || items.some(item => !Number.isFinite(item.boxCount))) return ''
  return items.reduce((sum, item) => sum + item.boxCount, 0).toLocaleString('zh-CN') + ' 箱'
}
const domesticBoxes = computed(() => boxSummary(domestic.value))
const foreignBoxes = computed(() => boxSummary(foreign.value))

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
  <div
    ref="board"
    class="home-shipment-board"
  >
    <section
      class="shipment-lane shipment-lane--domestic"
      aria-label="国内"
    >
      <header class="shipment-lane-heading">
        <svg
          viewBox="0 0 24 24"
          aria-hidden="true"
        >
          <path d="M2 5h12v12H8m-4 0H2V5m12 4h4l4 5v3h-2m-4 0h-2" />
          <circle
            cx="6"
            cy="17"
            r="2"
          />
          <circle
            cx="18"
            cy="17"
            r="2"
          />
        </svg>
        <h2>国内</h2><small>{{ domestic.length }} 项<span v-if="domesticBoxes"> · {{ domesticBoxes }}</span></small>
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
          :data-shipment-id="item.id"
          :class="{ 'is-located': locatedId === item.id }"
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
        <svg
          viewBox="0 0 24 24"
          aria-hidden="true"
        >
          <circle
            cx="12"
            cy="12"
            r="9"
          />
          <path d="M3 12h18M12 3c-6 5-6 13 0 18 6-5 6-13 0-18" />
        </svg>
        <h2>国外</h2><small>{{ foreign.length }} 项<span v-if="foreignBoxes"> · {{ foreignBoxes }}</span></small>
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
            :data-shipment-id="item.id"
            :class="{ 'is-located': locatedId === item.id }"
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
.home-shipment-board {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-items: stretch;
  gap: 12px;
  min-width: 0;
  min-height: 100%;
  box-sizing: border-box;
  padding: 0 0 var(--ui-section-gap, 6px);
}
.shipment-lane {
  --lane-tone: var(--home-accent, #604aca);
  --lane-heading: #f5f4ff;
  container: shipment-lane / inline-size;
  min-width: 0;
  border: 1px solid var(--line);
  border-radius: var(--home-radius, 12px);
  overflow: clip;
  background: #f3f5f8;
}
.shipment-lane--foreign { --lane-tone: #117d74; --lane-heading: #edf8f6; }
.shipment-lane-heading {
  position: sticky;
  top: 0;
  z-index: 2;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 2px 8px;
  min-height: 44px;
  padding: 4px 14px;
  box-sizing: border-box;
  border-bottom: 1px solid var(--line);
  background: var(--lane-heading);
}
.shipment-lane-heading h2 { margin: 0; color: var(--ink); font-size: 15px; }
.shipment-lane-heading small { color: #5f6884; font-size: 12px; font-variant-numeric: tabular-nums; }
.shipment-lane-heading span { white-space: nowrap; }
.shipment-lane-heading svg, .shipment-family-heading svg {
  flex: none;
  width: 18px;
  height: 18px;
  fill: none;
  stroke: var(--lane-tone);
  stroke-linecap: round;
  stroke-linejoin: round;
  stroke-width: 1.8;
}
.shipment-lane-select-all {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-left: auto;
  min-height: var(--ui-control-height, 32px);
  color: #535f79;
  font-size: 12px;
  cursor: pointer;
}
.shipment-lane-select-all:has(:disabled) { opacity: .62; cursor: not-allowed; }
.shipment-lane-select-all input { width: 16px; height: 16px; min-height: 0; margin: 0; accent-color: var(--lane-tone); }
.shipment-lane-empty { margin: 0; padding: 34px 10px; color: var(--muted); font-size: 13px; text-align: center; }
.shipment-family { min-width: 0; }
.shipment-family-heading {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0;
  padding: 6px 14px;
  border-bottom: 1px solid #e6eeef;
  background: #f7fbfb;
  font-size: 12px;
  font-weight: 600;
  line-height: 18px;
  color: #294353;
  overflow-wrap: anywhere;
}
.shipment-family-heading svg { width: 14px; height: 14px; }
.shipment-family-heading small { flex: none; font-size: 11px; color: #62738a; font-weight: 400; }
@container shipment-lane (max-width: 420px) {
  .shipment-lane-heading, .shipment-family-heading { padding-inline: 10px; }
}
@media (max-width: 600px) {
  .home-shipment-board { grid-template-columns: minmax(0, 1fr); gap: 10px; }
}
</style>
