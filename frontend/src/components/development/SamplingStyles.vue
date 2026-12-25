<script setup lang="ts">
import { computed } from 'vue'
import type { Bundle, Style } from '@/api/visualDevelopment'
import { orderFor, sampleLabel, tone } from './sampling'

const props = defineProps<{bundle: Bundle; styles: Style[]; styleId: string; canIssue: boolean}>()
const emit = defineEmits<{select: [id: string]; issue: []}>()
const options = computed(() => props.styles.map(s => {
  const order = orderFor(props.bundle, s.id)
  const label = order ? sampleLabel(props.bundle, order) : '未下发'
  return { ...s, order, label }
}))
</script>
<template>
  <header class="sampling-row">
    <h3 class="sampling-grow">
      打样款式
    </h3>
    <button
      v-if="canIssue"
      type="button"
      class="sampling-link"
      @click="emit('issue')"
    >
      ＋ 选款打样
    </button>
  </header>
  <div class="sampling-list">
    <button
      v-for="s in options"
      :key="s.id"
      type="button"
      class="sampling-option"
      :aria-pressed="s.id === styleId"
      @click="emit('select', s.id)"
    >
      <span
        class="sampling-swatch"
        :style="{backgroundColor: tone(s.name)}"
      />
      <span class="sampling-grow"><strong>{{ s.name }}</strong>
        <small v-if="s.order">第 {{ s.order.document.round }} 轮 · 图纸 V{{ s.order.document.designVersion }}</small>
      </span>
      <span
        class="sampling-badge"
        :class="{info: !s.order || s.order.state === 'SENT', warn: s.label.includes('答复') || s.label === '待验收'}"
      >{{ s.label }}</span>
      <span aria-hidden="true">›</span>
    </button>
  </div>
</template>
