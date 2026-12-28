<script setup lang="ts">
import {session} from '@/state/session'
import {has,type Variant,type Choice,type Task} from '@/composables/watchScan'
import Icon from './WatchScanIcon.vue'
defineProps<{row:Variant;busy:boolean;task?:Task|undefined;detail?:boolean;writable:boolean}>()
defineEmits<{choose:[choice:Choice]}>()
</script>
<template>
  <div :class="detail?'actionrow':'act-ai'">
    <button
      :disabled="busy||has(row,'SEEN')"
      :class="detail?'':'ghost'"
      @click="$emit('choose','SEEN')"
    >
      <Icon
        v-if="detail"
        name="check"
      />{{ has(row,'SEEN')?'已看过':detail?'看过':'暂不考虑' }}
    </button>
    <button
      v-if="writable&&session.canAccess(['monitoring.write'])"
      :class="task?.answer?.decision==='建议关注'?'cta':detail?'soft':''"
      :disabled="busy||has(row,'MONITOR')"
      @click="$emit('choose','MONITOR')"
    >
      <Icon
        v-if="detail"
        name="watch"
      />{{ has(row,'MONITOR')?'已加监控':'加产品监控' }}
    </button>
    <button
      v-if="session.canAccess(['selection.write'])"
      :class="!task?.answer||task.answer.decision==='可入候选'?'cta':''"
      :disabled="busy||has(row,'CANDIDATE')"
      @click="$emit('choose','CANDIDATE')"
    >
      <Icon
        v-if="detail"
        name="plus"
      />{{ has(row,'CANDIDATE')?'已入候选':'加入候选池' }}
    </button>
  </div>
</template>
