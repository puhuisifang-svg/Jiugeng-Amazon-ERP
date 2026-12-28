<script setup lang="ts">
import {tone,type Task} from '@/composables/watchScan'
import Icon from './WatchScanIcon.vue'
defineProps<{task:Task;compact?:boolean}>()
</script>
<template>
  <div
    v-if="task.answer"
    class="aibrief"
  >
    <div
      v-if="!compact"
      class="line tight"
    >
      <span
        class="aiLabel"
        :class="tone(task.answer)"
      ><Icon name="ai" />{{ task.answer.decision }}</span>
      <b class="ailead">{{ task.answer.summary }}</b>
    </div>
    <div class="rows-ai">
      <div><b>产品特点</b><span>{{ task.answer.feature }}</span></div>
      <div><b>开发机会</b><span>{{ task.answer.idea }}</span></div>
      <div><b>需要注意</b><span>{{ task.answer.risk }}</span></div>
      <div class="nextStep">
        <b>下一步</b><span>{{ task.answer.next }}</span>
      </div>
    </div>
    <span class="source-ai">AI 建议 · 参考 {{ task.asin }} {{ task.hasImage?'档案及已附主图':'文字资料' }} · 同款共用</span>
  </div>
</template>
