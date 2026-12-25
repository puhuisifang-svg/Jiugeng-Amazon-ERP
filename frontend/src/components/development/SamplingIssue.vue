<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import { visualDevelopment, type Bundle, type Entry } from '@/api/visualDevelopment'
import { createRequestId } from '@/utils/requestId'
import { failureMessage, instructions, orderFor, sampleLabel, tone } from './sampling'

const props = defineProps<{bundle: Bundle; design: Entry; styleId: string; writable: boolean}>()
const emit = defineEmits<{ close: []; issued: [styleId: string] }>()
const selected = ref<string[]>([]), note = ref(''), error = ref(''), busy = ref(false), reconfirm = ref(false)
const rows = computed(() => (props.design.document.styles ?? []).map(style => {
  const order = orderFor(props.bundle, style.id)
  const running = order && ['SENT', 'RECEIVED'].includes(order.state)
  const locked = !!props.bundle.project.document.finalSamples?.[style.id]
  const active = !!running && order?.document.designId === props.design.id
  const label = locked ? '已定样' : order ? sampleLabel(props.bundle, order) : '尚未下发'
  const hint = locked ? '已定样，不重复下发' : active ? '本版图纸已下发' : order ?
    '保留原记录，开启第 ' + (Number(order.document.round) + 1) + ' 轮' : '首次打样'
  return { ...style, label, hint, disabled: locked || active, replacing: !!running && !active, repeat: !!order }
}))
const eligible = computed(() => rows.value.filter(s => !s.disabled))
const choice = computed(() => eligible.value.filter(s => selected.value.includes(s.id)))
const replacing = computed(() => choice.value.some(s => s.replacing))
const repeat = computed(() => choice.value.some(s => s.repeat))
watch(() => [props.design.id, props.styleId], () => {
  selected.value = eligible.value.filter(s => s.id === props.styleId).map(s => s.id)
}, { immediate: true })
watch([selected, note], () => { reconfirm.value = false })
async function issue() {
  if (!props.writable || !choice.value.length || busy.value) return
  if (repeat.value && !reconfirm.value) { reconfirm.value = true; return }
  busy.value = true
  error.value = ''
  try {
    const styleIds = choice.value.map(row => row.id)
    await visualDevelopment.command(props.bundle.project.id, {
      requestId: createRequestId(), revision: props.bundle.project.revision, action: 'ISSUE_SAMPLES',
      data: {designId: props.design.id, styleIds, workNote: note.value.trim(), replaceEarlier: replacing.value},
    })
    emit('issued', styleIds.includes(props.styleId) ? props.styleId : styleIds[0]!)
  } catch (ex) {
    error.value = failureMessage(ex)
  } finally { busy.value = false }
}
</script>
<template>
  <AccessDialog
    title="选款打样"
    :busy="busy"
    :dirty="!!note.trim()"
    @close="emit('close')"
  >
    <div class="sampling-ui">
      <header class="sampling-row">
        <h3 class="sampling-grow">
          发给工厂的款式
        </h3>
        <span class="sampling-badge info">共用图纸 V{{ design.sequence }}</span>
      </header>
      <div class="sampling-list">
        <label
          v-for="style in rows"
          :key="style.id"
          class="sampling-option"
          :class="{'is-selected': selected.includes(style.id), 'is-disabled': style.disabled}"
        >
          <input
            v-model="selected"
            type="checkbox"
            :value="style.id"
            :disabled="style.disabled || busy"
          >
          <span
            class="sampling-swatch"
            :style="{backgroundColor: tone(style.name)}"
          />
          <span class="sampling-grow"><strong>{{ style.name }}</strong><small>{{ style.hint }}</small></span>
          <span class="sampling-badge info">{{ style.label }}</span>
        </label>
      </div>
      <button
        v-if="eligible.length > 1"
        type="button"
        class="sampling-link"
        :disabled="busy"
        @click="selected = selected.length === eligible.length ? [] : eligible.map(s => s.id)"
      >
        {{ selected.length === eligible.length ? '清空选择' : '全选可下发款式' }}
      </button>
      <div
        v-if="instructions(design.document).length"
        class="sampling-message"
      >
        <p
          v-for="line in instructions(design.document)"
          :key="line"
        >
          {{ line }}
        </p>
      </div>
      <label>本轮制作要求
        <textarea
          v-model="note"
          :disabled="busy"
          maxlength="2000"
          rows="2"
          placeholder="选填，补充本轮要核对的尺寸或工艺"
        />
      </label>
      <small>下发后同步到工厂首页，可以同时准备上架素材。未勾选的款式保持原样。</small>
      <p
        v-if="reconfirm"
        class="sampling-message sampling-attention"
        role="status"
      >
        {{ replacing ? '将替换所选款式未完成的打样单和关联工单，保留原记录。' : '所选款式已有打样记录，将开启新一轮。' }}
      </p>
      <p
        v-if="error"
        role="alert"
        class="sampling-error"
      >
        {{ error }}
      </p>
    </div>
    <template #footer>
      <button
        type="button"
        class="secondary-action"
        :disabled="busy"
        @click="emit('close')"
      >
        取消
      </button>
      <button
        type="button"
        class="primary-action"
        :disabled="busy || !writable || !choice.length"
        @click="issue"
      >
        {{ busy ? '下发中…' : reconfirm ? '确认开启新一轮' : '确认下发 · ' + choice.length + ' 款' }}
      </button>
    </template>
  </AccessDialog>
</template>
