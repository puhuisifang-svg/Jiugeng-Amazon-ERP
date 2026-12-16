<script setup lang="ts">
import { computed } from 'vue'
import { remarkRuns } from '@/ui/shipmentRemark'

const props = defineProps<{ text?: string | null | undefined; format?: string | null | undefined }>()
const content = computed(() => props.text?.trim() ? props.text : '—')
const runs = computed(() => remarkRuns(content.value, props.format))
</script>

<template>
  <span class="shipment-note"><span
    v-for="run in runs"
    :key="run.start"
    :class="{ 'is-bold': run.bold, 'is-red': run.color === 'RED' }"
  >{{ content.slice(run.start,run.end) }}</span></span>
</template>

<style scoped>
.shipment-note { white-space: pre-wrap; overflow-wrap: anywhere; }
.is-bold { font-weight: 700; }
.is-red { color: #c62828; }
</style>
