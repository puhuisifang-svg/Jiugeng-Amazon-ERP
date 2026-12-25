<script setup lang="ts">
import DeskIcon from './DeskIcon.vue'
import {originLabels} from '../launch/candidateOrigins'
const labels:Readonly<Record<string,string>>=originLabels
defineProps<{origin?:string|undefined}>()
</script>

<template>
  <span
    v-if="origin&&labels[origin]"
    class="suggestion-badge"
    :class="{adjusted:origin!=='AI'}"
  >
    <DeskIcon
      name="codex"
      :size="14"
    />{{ labels[origin] }}
  </span>
</template>

<style scoped>
.suggestion-badge { display:inline-flex; align-items:center; gap:4px; background:#f0efff; color:#5940ac; border-radius:6px; padding:2px 7px; font-size:12px; font-weight:550; line-height:18px; white-space:nowrap }
.suggestion-badge.adjusted { color:#36547d; background:#eaf1f9 }
</style>
