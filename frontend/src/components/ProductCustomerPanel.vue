<script setup lang="ts">
import { computed, ref } from 'vue'
import type { ProductCustomerLink, ProductCustomerOption } from '@/api/customers'
const props = defineProps<{ options: ProductCustomerOption[]; links: ProductCustomerLink[]; modelValue: string[]; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: string[]] }>()
const search = ref('')
const visible = computed(() => props.options.filter(c => c.name.toLocaleLowerCase().includes(search.value.trim().toLocaleLowerCase())))
function linked(id: string) { return props.links.find(link => link.customerId === id) }
function toggle(id: string, event: Event) {
  const customer = props.options.find(c => c.id === id)
  if (props.disabled || linked(id) || !customer?.selectable) return
  const checked = (event.target as HTMLInputElement).checked
  emit('update:modelValue', checked ? [...new Set([...props.modelValue, id])] : props.modelValue.filter(value => value !== id))
}
</script>
<template>
  <section class="product-customer-panel">
    <div class="product-customer-toolbar">
      <label><span>搜索客户</span><input
        v-model="search"
        type="search"
        placeholder="输入客户名称"
        :disabled="disabled"
      ></label>
      <span class="muted">已选 {{ modelValue.length }} 位客户</span>
    </div>
    <p class="product-customer-hint">
      勾选后随产品保存创建客户商品，价格可在客户商品中补充。
    </p>
    <div
      v-if="visible.length"
      class="product-customer-options"
    >
      <label
        v-for="customer in visible"
        :key="customer.id"
        class="product-customer-option"
        :class="{ selected: modelValue.includes(customer.id) }"
      >
        <input
          type="checkbox"
          :aria-label="`关联客户：${customer.name}`"
          :checked="modelValue.includes(customer.id)"
          :disabled="disabled || !!linked(customer.id) || !customer.selectable || (!modelValue.includes(customer.id) && modelValue.length >= 100)"
          @change="toggle(customer.id, $event)"
        >
        <span class="product-customer-name">{{ customer.name }}<small v-if="customer.defaultCustomer">默认客户</small></span>
        <span class="product-customer-status">{{ linked(customer.id) ? (linked(customer.id)?.status === 'DISABLED' ? '已关联 · 商品停用' : '已关联') : customer.status === 'DISABLED' ? '客户已停用' : !customer.selectable ? '无编辑权限' : modelValue.includes(customer.id) ? '保存后创建' : '未关联' }}</span>
      </label>
    </div>
    <p
      v-else
      class="muted"
    >
      {{ options.length ? '没有匹配的客户' : '暂无可选客户，请先在客户信息中新增。' }}
    </p>
    <p
      v-if="links.length"
      class="product-customer-hint"
    >
      已有客户商品已勾选，价格和资料保持不变；需要移除请到客户商品管理。
    </p>
    <p
      v-if="modelValue.length >= 100"
      class="product-customer-hint"
    >
      每个 SKU 最多选择 100 位客户。
    </p>
  </section>
</template>
<style scoped>
.product-customer-panel{min-width:0;padding:14px 0}.product-customer-toolbar{display:flex;align-items:center;justify-content:space-between;gap:12px;flex-wrap:wrap}.product-customer-toolbar label{display:flex;align-items:center;gap:8px;min-width:0}.product-customer-toolbar label>span{flex:none;white-space:nowrap}.product-customer-toolbar input{width:220px;max-width:100%;min-width:0;min-height:32px}.product-customer-hint{font-size:12px;color:var(--muted);line-height:1.6;margin:10px 0}.product-customer-options{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,280px),1fr));gap:8px;max-height:360px;overflow:auto;padding:2px}.product-customer-option{display:flex;align-items:center;gap:10px;padding:12px;border:1px solid var(--line);border-radius:6px;background:white;min-width:0;cursor:pointer}.product-customer-option.selected{border-color:#c5d9f4;background:var(--accent-soft,#edf4ff)}.product-customer-option input[type=checkbox]{flex:none;width:18px;height:18px;min-height:18px;margin:0;accent-color:var(--accent)}.product-customer-name{flex:1;min-width:0;overflow-wrap:anywhere;line-height:1.6}.product-customer-name small{display:block;color:var(--accent);font-size:12px}.product-customer-status{flex:none;font-size:12px;color:var(--muted)}@media(max-width:640px){.product-customer-toolbar label{width:100%}.product-customer-toolbar input{flex:1;width:0}.product-customer-status{max-width:90px}}
</style>
