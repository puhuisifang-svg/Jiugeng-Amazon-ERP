<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import AccessDialog from './AccessDialog.vue'
import ListPagination from './ListPagination.vue'
import { customersApi, type CustomsOption } from '@/api/customers'

defineProps<{ currentCode: string }>()
const emit = defineEmits<{ close: []; use: [pair: CustomsOption] }>()
const loading = ref(false), error = ref(''), query = ref('')
const options = ref<CustomsOption[]>([]), selected = ref<CustomsOption>()
const page = ref(1), pageSize = 10
const search = ref<HTMLInputElement>()
const matches = computed(() => {
  const terms = query.value.trim().toLowerCase().split(/\s+/)
  return options.value.filter(item => terms.every(term => item.chinaCode.includes(term) || item.nameZh.toLowerCase().includes(term)))
})
const visible = computed(() => matches.value.slice((page.value - 1) * pageSize, page.value * pageSize))
watch(query, () => { page.value = 1 })
watch(visible, () => {
  selected.value = undefined
  const body = search.value?.closest('.access-dialog-body')
  if (body) body.scrollTop = 0
})
async function load() {
  loading.value = true
  error.value = ''
  try { options.value = await customersApi.customsOptions() }
  catch (e) { error.value = e instanceof Error ? e.message : '加载失败，请重试。' }
  finally { loading.value = false }
}
onMounted(load)
</script>

<template>
  <AccessDialog
    title="选择已有 HS 和品名"
    dialog-class="customs-option-dialog"
    @close="emit('close')"
  >
    <div class="option-search">
      <input
        ref="search"
        v-model="query"
        type="search"
        autofocus
        placeholder="搜索 HS 编码或申报品名"
        aria-label="搜索 HS 编码或申报品名"
      >
      <span v-if="!loading && !error">{{ matches.length }} 组</span>
    </div>
    <p
      v-if="loading"
      role="status"
      class="option-empty"
    >
      正在加载已有资料…
    </p>
    <p
      v-else-if="error"
      role="alert"
      class="option-empty"
    >
      {{ error }}
      <button
        type="button"
        @click="load"
      >
        重试
      </button>
    </p>
    <p
      v-else-if="!matches.length"
      class="option-empty"
      role="status"
    >
      {{ options.length ? '没有匹配的编码或品名，请更换关键词。' : '暂无已保存的 HS 和品名，可返回手动填写。' }}
    </p>
    <div
      v-else
      class="option-list"
      role="radiogroup"
      aria-label="已有 HS 和品名"
    >
      <div class="option-heading">
        <span>HS 编码</span><span>申报品名</span>
      </div>
      <label
        v-for="pair in visible"
        :key="pair.chinaCode + pair.nameZh"
        class="option-row"
        :class="{ 'is-selected': selected === pair }"
      >
        <input
          v-model="selected"
          type="radio"
          name="customs-option"
          :value="pair"
        >
        <span class="option-code">{{ pair.chinaCode }}</span>
        <span>{{ pair.nameZh }}</span>
      </label>
    </div>
    <ListPagination
      v-if="matches.length > pageSize"
      v-model:page="page"
      :total="matches.length"
      :page-size="pageSize"
      :sizes="[pageSize]"
    />
    <template #footer>
      <span
        class="option-help"
        role="status"
      >
        {{ selected && currentCode && selected.chinaCode !== currentCode
          ? '更换 HS 会更新单位，仅保留相同字段。历史明细需另行确认。'
          : '选择后可核对历史申报明细，确认后再带入。' }}
      </span>
      <button
        type="button"
        @click="emit('close')"
      >
        取消
      </button>
      <button
        type="button"
        class="ui-button-primary"
        :disabled="!selected"
        @click="selected && emit('use', selected)"
      >
        确认使用
      </button>
    </template>
  </AccessDialog>
</template>

<style scoped>
.option-search { display:flex; gap:12px; align-items:center; margin-bottom:10px; }
#app .option-search input { min-width:0; flex:1; height:36px; padding:6px 10px; border:1px solid #ccd7e5; border-radius:5px; font-size:13px; }
.option-search span, .option-help, .option-empty { font-size:12px; line-height:1.55; color:var(--muted); }
.option-empty { text-align:center; padding:30px 0; }
.option-empty[role=alert] { color:#ad3429; }
.option-list { border:1px solid var(--line); border-radius:6px; overflow:hidden; }
.option-heading, .option-row { display:grid; grid-template-columns:18px 126px minmax(0,1fr); gap:10px; align-items:center; padding:9px 12px; }
.option-heading { background:#f3f6fb; font-weight:600; color:#58708f; font-size:12px; }
.option-heading span:first-child { grid-column:2; }
.option-row { min-height:42px; cursor:pointer; font-size:13px; border-top:1px solid #e8edf4; overflow-wrap:anywhere; }
.option-row:hover { background:#f7faff; }
.option-row.is-selected { background:#edf4ff; }
.option-row input { width:15px; height:15px; margin:0; accent-color:#2564c5; }
.option-code { font-weight:600; font-variant-numeric:tabular-nums; color:#2d527f; }
.option-help { flex:1 1 240px; margin-right:auto; }
@media(max-width:520px){
  .option-heading, .option-row { grid-template-columns:16px 94px minmax(0,1fr); gap:6px; padding-inline:8px; }
  .option-help { flex-basis:100%; }
}
</style>
<style>
#app .access-dialog.customs-option-dialog { width:min(620px,calc(100vw - 24px)); overflow:hidden; }
#app .customs-option-dialog .access-dialog-body { padding:0 14px 12px; }
#app .customs-option-dialog .option-search { position:sticky; top:0; z-index:2; padding:12px 0 10px; margin-bottom:0; background:white; }
#app .customs-option-dialog .list-pagination__summary,
#app .customs-option-dialog .list-pagination__controls :is(.single-select-trigger, .list-pagination__jump) { display:none; }
#app .customs-option-dialog .list-pagination { justify-content:center; padding-inline:0; }
</style>
