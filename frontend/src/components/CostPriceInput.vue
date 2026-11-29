<script setup lang="ts">
import { ref, watch } from 'vue'
import { costPrice } from '@/utils/productCost'
const props = defineProps<{ modelValue: number; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: number] }>()
const editing = ref(false), text = ref('')
function format(value: number) { return Number.isFinite(Number(value)) ? costPrice(Number(value)).toFixed(3) : '' }
watch(() => props.modelValue, value => { if (!editing.value) text.value = format(value) }, { immediate: true })
function input(event: Event) { text.value = (event.target as HTMLInputElement).value; emit('update:modelValue', text.value === '' ? Number.NaN : Number(text.value)) }
function blur() { editing.value = false; if (Number.isFinite(props.modelValue)) { const value = costPrice(props.modelValue); text.value = format(value); emit('update:modelValue', value) } }
</script>
<template>
  <input
    :value="text"
    type="number"
    min="0"
    step="0.001"
    aria-label="人工单价"
    :disabled="disabled"
    @focus="editing = true"
    @input="input"
    @blur="blur"
  >
</template>
