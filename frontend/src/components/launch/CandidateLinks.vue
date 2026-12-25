<script setup lang="ts">
import {session} from '@/state/session'
defineProps<{links:{id:string;asin:string}[]}>()
defineEmits<{close:[]}>()
</script>
<template>
  <div class="just-added">
    <b>已关联候选</b>
    <div>
      <template
        v-for="x in links"
        :key="x.id"
      >
        <RouterLink
          v-if="session.canAccess(['selection.read'])"
          :to="'/selection/candidates/'+x.id"
        >
          {{ x.asin }} ↗
        </RouterLink><span v-else>{{ x.asin }}</span>
      </template>
    </div>
    <button
      type="button"
      aria-label="关闭入池结果"
      @click="$emit('close')"
    >
      ×
    </button>
  </div>
</template>
<style scoped>
.just-added{background:#edf7f6;padding:6px 12px;display:flex;align-items:center;gap:12px;flex-shrink:0;font-size:13px;color:#10695b}
.just-added>div{flex:1;min-width:0;overflow-x:auto;display:flex;gap:14px;white-space:nowrap}.just-added a{text-decoration:none;color:#2855bb}.just-added button{padding:4px;background:none;border:0;font-size:18px}
</style>
