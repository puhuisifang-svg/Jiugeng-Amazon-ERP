<script lang="ts">
// Padding is for display only. Historical values with extra precision must remain exact.
export function displayDeclarationPrice(value: string) {
  if (!/^\d+(\.\d{0,2})?$/.test(value)) return value
  const [whole, fraction = ''] = value.split('.')
  return whole + '.' + fraction.padEnd(2, '0')
}
</script>

<script setup lang="ts">
import { computed, ref } from 'vue'

const props = defineProps<{ value: string | undefined; price: boolean }>()
const emit = defineEmits<{ changeValue: [value: string] }>()
const editing = ref(false)
const hint = computed(() => props.price ? '申报单价最多输入两位小数' : '请输入整数')
const display = computed(() => {
  const value = props.value ?? ''
  return editing.value || !props.price ? value : displayDeclarationPrice(value)
})

// After a rejected separator, do not turn a typed "2.5" into "25".
let rejectedSeparator = false
function resume() { rejectedSeparator = false }
function beforeInput(event: Event) {
  const field = event.target as HTMLInputElement
  if (field.selectionStart !== field.selectionEnd) resume()
}

function input(event: Event) {
  const field = event.target as HTMLInputElement
  const next = field.value
  const format = props.price ? /^\d+(\.\d{0,2})?$/ : /^\d+$/
  const inputEvent = event as InputEvent
  const typed = inputEvent.inputType === 'insertText' && inputEvent.data?.length === 1
  if (!typed || !next.startsWith(props.value ?? '')) resume()
  if (next && (!format.test(next) || rejectedSeparator)) {
    if (typed && /[.,。，eE+-]/.test(inputEvent.data ?? '')) rejectedSeparator = true
    field.value = props.value ?? ''
    field.setCustomValidity(rejectedSeparator ? hint.value + '，请点击或按退格键重新输入' : hint.value)
    field.reportValidity()
    return
  }
  field.setCustomValidity('')
  emit('changeValue', next)
}

function finish(event: FocusEvent) {
  const field = event.target as HTMLInputElement
  field.setCustomValidity('')
  if (props.price && editing.value && /^\d+\.$/.test(field.value)) {
    emit('changeValue', field.value.slice(0, -1))
  }
  resume()
  editing.value = false
}
</script>

<template>
  <input
    type="text"
    :value="display"
    :inputmode="price ? 'decimal' : 'numeric'"
    :title="hint"
    autocomplete="off"
    @focus="editing=true"
    @beforeinput="beforeInput"
    @pointerdown="resume"
    @keydown.backspace="resume"
    @keydown.delete="resume"
    @input="input"
    @blur="finish"
  >
</template>
