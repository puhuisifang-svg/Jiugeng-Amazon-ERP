<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AccessDialog from './AccessDialog.vue'
import ListPagination from './ListPagination.vue'
import ReplenishmentProductImage from './ReplenishmentProductImage.vue'
import { replenishmentApi, type PlanProduct } from '@/api/replenishment'
const props = defineProps<{ customerId: string; existing: string[] }>()
const emit = defineEmits<{ close: []; confirm: [PlanProduct[]] }>()
const q = ref(''), page = ref(1), total = ref(0), rows = ref<PlanProduct[]>([]), chosen = ref<PlanProduct[]>([]), loading = ref(false), error = ref('')
let sequence = 0
const groups = computed(() => Array.from(new Set(rows.value.map(p => p.productId))).map(id => ({ id, name: rows.value.find(p => p.productId === id)?.parentName, items: rows.value.filter(p => p.productId === id) })))
function selected(id: string) { return props.existing.includes(id) || chosen.value.some(p => p.id === id) }
function toggle(p: PlanProduct) { if (selected(p.id)) chosen.value = chosen.value.filter(i => i.id !== p.id); else if (chosen.value.length + props.existing.length < 200) chosen.value.push(p) }
function selectPage() { for (const p of rows.value) if (p.available && !selected(p.id)) toggle(p) }
async function load() { const current = ++sequence; loading.value = true; error.value = ''; try { const result = await replenishmentApi.products(props.customerId, q.value, page.value - 1); if (current === sequence) { rows.value = result.items; total.value = result.totalCount } } catch (e) { if (current === sequence) error.value = e instanceof Error ? e.message : '商品加载失败' } finally { if (current === sequence) loading.value = false } }
function search() { page.value = 1; void load() }
onMounted(load)
</script>
<template>
  <AccessDialog
    title="选择客户商品"
    wide
    dialog-class="plan-picker"
    @close="emit('close')"
  >
    <form
      class="plan-picker-search"
      @submit.prevent="search"
    >
      <input
        v-model="q"
        placeholder="搜索商品名称 / 客户 SKU"
        aria-label="搜索客户商品"
      ><button
        type="submit"
        :disabled="loading"
      >
        搜索
      </button><button
        type="button"
        :disabled="loading"
        @click="selectPage"
      >
        选择本页可用商品
      </button>
    </form>
    <p
      v-if="error"
      role="alert"
    >
      {{ error }} <button @click="load">
        重试
      </button>
    </p>
    <div
      class="plan-picker-list"
      :aria-busy="loading"
    >
      <p v-if="loading">
        正在加载商品…
      </p>
      <template v-else>
        <p v-if="!rows.length">
          没有找到可选择的客户商品
        </p>
        <section
          v-for="group in groups"
          :key="group.id"
        >
          <h3>{{ group.name }}</h3>
          <label
            v-for="p in group.items"
            :key="p.id"
            class="plan-choice"
            :class="{ 'is-selected': selected(p.id) }"
          >
            <input
              type="checkbox"
              :checked="selected(p.id)"
              :disabled="existing.includes(p.id) || !p.available || (!selected(p.id) && chosen.length + existing.length >= 200)"
              :aria-label="`选择${p.name}`"
              @change="toggle(p)"
            >
            <ReplenishmentProductImage :product="p" /><span><strong>{{ p.name }}</strong><small>{{ p.sku }} · {{ p.unit }}</small></span><small>{{ existing.includes(p.id) ? '已加入' : !p.available ? '商品已停用' : '' }}</small>
          </label>
        </section>
      </template>
    </div>
    <ListPagination
      :total="total"
      :page="page"
      :page-size="20"
      :sizes="[20]"
      :disabled="loading"
      @update:page="page = $event; load()"
    />
    <template #footer>
      <span class="plan-picker-count">已选 {{ chosen.length }} 项 · 最多 200 项</span><button @click="emit('close')">
        取消
      </button><button
        class="ui-button-primary"
        :disabled="!chosen.length"
        @click="emit('confirm', chosen)"
      >
        加入计划
      </button>
    </template>
  </AccessDialog>
</template>
<style>
.plan-picker{height:min(760px,calc(100dvh - 32px))}.plan-picker .access-dialog-body{display:flex;flex-direction:column;gap:12px}.plan-picker-search{display:flex;gap:8px}.plan-picker-search input{min-width:0;flex:1;height:32px}.plan-picker-list{min-height:0;flex:1;overflow:auto}.plan-picker-list h3{font-size:13px;background:#f2f5fa;padding:10px 12px;margin:0;position:sticky;top:0;z-index:1}.plan-choice{display:flex;align-items:center;gap:12px;padding:10px 16px;border-bottom:1px solid var(--line);cursor:pointer}.plan-choice>span{flex:1;min-width:0}.plan-choice strong,.plan-choice small{display:block;overflow-wrap:anywhere}.plan-choice small{color:#708096;margin-top:4px}.plan-choice.is-selected{background:#f0f6ff}.plan-picker-count{margin-right:auto;color:#64748b}
</style>
