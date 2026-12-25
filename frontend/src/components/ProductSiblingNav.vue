<script setup lang="ts">
import { computed } from 'vue'
import type { SkuListItemDto } from '@/api/domain'

const props = defineProps<{ rows: SkuListItemDto[]; current?: string | undefined; busy?: boolean }>()
const emit = defineEmits<{ change: [row: SkuListItemDto] }>()
const index = computed(() => props.current ? props.rows.findIndex(row => row.variant.id === props.current) : -1)
function move(offset: number) {
  const row = props.rows[index.value + offset]
  if (row?.variant.id && !props.busy) emit('change', row)
}
</script>

<template>
  <span
    v-if="index >= 0 && rows.length > 1"
    role="group"
    aria-label="切换子体"
    class="product-siblings"
  >
    <button
      type="button"
      aria-label="上一个子体"
      title="上一个子体"
      :disabled="busy || index === 0"
      @click="move(-1)"
    >‹</button>
    <span aria-live="polite">第 {{ index + 1 }} / {{ rows.length }} 个子体</span>
    <button
      type="button"
      aria-label="下一个子体"
      title="下一个子体"
      :disabled="busy || index === rows.length - 1"
      @click="move(1)"
    >›</button>
  </span>
</template>
