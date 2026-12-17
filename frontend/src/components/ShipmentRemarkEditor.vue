<script setup lang="ts">
import { computed, nextTick, ref, useId } from 'vue'
import { editName, formatName, type NameStyleSpan } from '@/utils/productName'
import { remarkFlags, remarkRuns } from '@/ui/shipmentRemark'
import ShipmentRemark from './ShipmentRemark.vue'

const props = defineProps<{ modelValue?: string | undefined; format?: string | null | undefined; disabled?: boolean; label?: string; foreign?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [text: string]; 'update:format': [flags: string] }>()
const id = useId()
const field = ref<HTMLTextAreaElement>()
const hint = ref('')
const text = computed(() => props.modelValue ?? '')
const runs = computed(() => remarkRuns(text.value, props.format))
let selection: { start: number; end: number } | undefined

function beforeInput() {
  const el = field.value!
  selection = { start: el.selectionStart, end: el.selectionEnd }
}
function input() {
  const value = field.value!.value
  const replacingAll = selection?.start === 0 && selection.end === text.value.length
  const flags = props.format && !replacingAll ? remarkFlags(editName(text.value, value, runs.value, false, selection)) : ''
  emit('update:modelValue', value)
  emit('update:format', flags)
  selection = undefined
  hint.value = ''
}
async function apply(patch: Partial<Pick<NameStyleSpan, 'bold' | 'color'>>) {
  const el = field.value!
  const { selectionStart: start, selectionEnd: end } = el
  if (start === end) {
    hint.value = '请先选中要设置格式的文字'
    el.focus()
    return
  }
  emit('update:format', remarkFlags(formatName(text.value, runs.value, false, start, end, patch)))
  hint.value = ''
  await nextTick()
  el.focus()
  el.setSelectionRange(start, end)
}
</script>

<template>
  <div class="shipment-note-editor">
    <div class="note-tools">
      <label :for="id">{{ label || '备注' }}</label>
      <button
        type="button"
        :disabled="disabled"
        @mousedown.prevent
        @click="apply({ bold: true })"
      >
        <b>加粗</b>
      </button>
      <button
        type="button"
        class="note-red"
        :disabled="disabled"
        @mousedown.prevent
        @click="apply({ color: 'RED' })"
      >
        标红
      </button>
      <button
        type="button"
        :disabled="disabled"
        @mousedown.prevent
        @click="apply({ color: 'BLACK', bold: false })"
      >
        清除格式
      </button>
      <small>{{ text.length }}/500</small>
    </div>
    <textarea
      :id="id"
      ref="field"
      :value="text"
      :disabled="disabled"
      maxlength="500"
      rows="2"
      :placeholder="foreign ? '选填，如包装要求、发货注意事项。每箱装量请在专用栏填写，无需重复备注' : '选填，如包装要求、发货注意事项。选中文字可加粗或标红'"
      @beforeinput="beforeInput"
      @input="input"
      @select="hint = ''"
    />
    <span
      v-if="hint"
      role="status"
    >{{ hint }}</span>
    <div
      v-if="format && text"
      class="note-preview"
    >
      <small>首页预览</small>
      <ShipmentRemark
        :text="text"
        :format="format"
      />
    </div>
  </div>
</template>

<style scoped>
.shipment-note-editor { min-width: 0; display: grid; gap: 6px; font-size: 13px; }
.note-tools { display: flex; align-items: center; gap: 5px; flex-wrap: wrap; }
.note-tools label { margin-right: 6px; }
.note-tools small { margin-left: auto; font-variant-numeric: tabular-nums; color: var(--muted); }
.shipment-note-editor .note-tools button { padding: 3px 9px; min-height: 28px; font-size: 12px; border: 1px solid var(--line); border-radius: 4px; color: #334766; background: white; }
.shipment-note-editor .note-tools .note-red { color: #c62828; }
.shipment-note-editor .note-tools button:hover:not(:disabled) { background: var(--accent-soft); border-color: #aac9ee; }
.shipment-note-editor textarea { display: block; width: 100%; box-sizing: border-box; min-height: 64px; padding: 8px 10px; border-radius: 4px; border: 1px solid var(--line); resize: vertical; font: inherit; line-height: 1.55; }
.note-preview { background: #f5f8fc; border-radius: 4px; padding: 7px 10px; line-height: 1.6; color: #356087; overflow-wrap: anywhere; }
.note-preview small { margin-right: 10px; color: var(--muted); }
[role=status] { color: #975100; font-size: 12px; }
</style>
