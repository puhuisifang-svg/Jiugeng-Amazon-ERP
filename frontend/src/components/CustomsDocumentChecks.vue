<script setup lang="ts">
import { computed, ref } from 'vue'

const props = defineProps<{
  issues: string[]
  items: Record<string, string>[]
  documentNo?: string
  editable?: boolean
  busy?: boolean
}>()
defineEmits<{ edit: [index: number] }>()

const expanded = ref(false)
const fieldLabels: Record<string, string> = {
  品名: '中文申报品名',
  商品编号: '商品编号（HS）',
  单价: '申报单价',
  数量: '成交数量',
  单位: '成交单位',
}
const groups = computed(() => {
  const document: string[] = []
  const products = new Map<number, string[]>()
  for (const issue of props.issues) {
    const match = /^商品\s*([1-9]\d*)\s*[：:]\s*(.+)$/.exec(issue)
    if (!match) {
      document.push(issue)
      continue
    }
    const number = Number(match[1])
    const field = match[2]!
    if (!products.has(number)) products.set(number, [])
    products.get(number)!.push(fieldLabels[field] ?? field)
  }
  const rows = Array.from(products, ([number, fields]) => {
    const item = props.items[number - 1]
    return { number, fields, sku: item?.sku?.trim(), name: item?.name?.trim() }
  })
  return { document, rows }
})
const visibleRows = computed(() => props.documentNo && !expanded.value ? groups.value.rows.slice(0, 3) : groups.value.rows)
</script>

<template>
  <section
    class="customs-checks"
    role="alert"
  >
    <div class="check-summary">
      <svg
        aria-hidden="true"
        width="17"
        height="17"
        viewBox="0 0 20 20"
        fill="none"
        stroke="currentColor"
        stroke-width="1.7"
        stroke-linecap="round"
      >
        <circle
          cx="10"
          cy="10"
          r="8"
        />
        <path d="M10 5.8v5.1M10 14h.01" />
      </svg>
      <strong>{{ documentNo ? '请完善以下资料后再导出' : '请完善以下资料后再导出或标记为已核对' }}</strong>
      <span v-if="documentNo">单据 {{ documentNo }}</span>
      <span v-if="groups.rows.length">涉及 {{ groups.rows.length }} 项商品</span>
    </div>
    <div
      v-if="groups.document.length"
      class="check-row check-document"
    >
      <strong>单据资料</strong>
      <span>{{ groups.document.join('、') }}</span>
    </div>
    <ul v-if="groups.rows.length">
      <li
        v-for="row in visibleRows"
        :key="row.number"
        class="check-row check-product"
      >
        <div class="check-identity">
          <strong>第 {{ row.number }} 项</strong>
          <span v-if="row.sku"><small>SKU</small> {{ row.sku }}</span>
          <span v-else-if="row.name">{{ row.name }}</span>
        </div>
        <span class="check-fields">{{ row.fields.join('、') }}</span>
        <button
          v-if="editable && items[row.number - 1]"
          type="button"
          class="check-action"
          :disabled="busy"
          :aria-label="`完善第 ${row.number} 项商品资料`"
          @click="$emit('edit', row.number - 1)"
        >
          去完善
        </button>
      </li>
    </ul>
    <button
      v-if="documentNo && groups.rows.length > 3"
      type="button"
      class="check-action check-expand"
      :aria-expanded="expanded"
      @click="expanded = !expanded"
    >
      {{ expanded ? '收起' : `查看全部 ${groups.rows.length} 项商品` }}
    </button>
  </section>
</template>

<style scoped>
.customs-checks {
  min-width:0; border:1px solid #efd2a1; border-radius:6px; background:#fff;
  color:var(--ink); font-size:13px; line-height:1.6; text-align:left; overflow-wrap:anywhere;
}
.check-summary {
  display:flex; align-items:center; flex-wrap:wrap; gap:4px 10px; padding:8px 12px;
  background:#fff7e8; color:#89460c; border-radius:5px 5px 0 0;
}
.check-summary svg { flex:none; }
.check-summary strong { flex:0 1 auto; min-width:0; max-width:calc(100% - 27px); }
.check-summary span { color:#815a32; font-size:12px; }
.customs-checks ul { list-style:none; margin:0; padding:0; }
.check-row {
  display:grid; grid-template-columns:minmax(180px, 30%) minmax(0, 1fr) auto;
  align-items:center; gap:4px 14px; padding:7px 12px; border-top:1px solid #eee8de;
}
.check-identity { display:flex; gap:8px; align-items:baseline; color:#234877; font-variant-numeric:tabular-nums; }
.check-identity strong { flex:none; color:var(--ink); }
.check-identity small { font-size:12px; color:#64748b; }
.check-document span { grid-column:2/-1; }
.customs-checks .check-action {
  background:none; border:0; min-height:32px; padding:3px 6px; white-space:nowrap;
  font-size:13px; font-weight:500; color:#2059ae; cursor:pointer;
}
.check-action:hover { text-decoration:underline; }
.check-expand { margin-left:6px; }
@media (max-width:760px) {
  .check-row { grid-template-columns:minmax(0,1fr) auto; gap:2px 6px; padding:8px 10px; }
  .check-document span, .check-fields { grid-column:1/-1; grid-row:2; }
  .check-product .check-action { grid-column:2; grid-row:1; }
  .check-summary { padding:8px 10px; align-items:flex-start; }
  .check-summary span { margin-left:27px; }
  .check-summary svg { margin-top:2px; }
}
</style>
