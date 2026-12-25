<script setup lang="ts">
import { ref, watch } from 'vue'
import { devBlob } from '@/api/visualDevelopment'

const props = defineProps<{
  project: string
  file: string
  alt: string
  marking: boolean
  point?: {x: number; y: number} | undefined
}>()
const emit = defineEmits<{pin: [point: {x: number; y: number}]; zoom: []}>()
const url = ref(''), error = ref(false), retry = ref(0)
watch([() => props.project, () => props.file, retry], async ([project, file], _, clean) => {
  const controller = new AbortController()
  let local = ''
  clean(() => { controller.abort(); if (local) URL.revokeObjectURL(local) })
  url.value = ''
  error.value = false
  if (!file) return
  try {
    const source = await devBlob(`${project}/files/${file}/preview`, controller.signal)
    if (!controller.signal.aborted) {
      local = URL.createObjectURL(source)
      url.value = local
    }
  } catch {
    if (!controller.signal.aborted) error.value = true
  }
}, {immediate: true})
function mark(event: MouseEvent) {
  if (!props.marking) { emit('zoom'); return }
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  if (!rect.width || !rect.height) return
  const clip = (n: number) => Math.max(0, Math.min(1, n))
  if (event.detail === 0) emit('pin', {x: 0.5, y: 0.5})
  else emit('pin', { x: clip((event.clientX - rect.left) / rect.width), y: clip((event.clientY - rect.top) / rect.height) })
}
</script>
<template>
  <div class="sampling-drawing">
    <button
      v-if="error"
      type="button"
      class="secondary-action"
      @click="retry++"
    >
      图纸加载失败，重新读取
    </button>
    <div
      v-else-if="url"
      class="drawing-canvas"
    >
      <img
        :src="url"
        :alt="alt"
        @error="error = true"
      >
      <button
        type="button"
        class="mark-surface"
        :class="{ 'mark-surface--pin': marking }"
        :aria-label="marking ? '点击图纸标记问题位置，键盘确认标记中心' : '放大查看图纸'"
        @click="mark"
      />
      <span
        v-if="point"
        class="hotspot"
        :style="{left: point.x * 100 + '%', top: point.y * 100 + '%'}"
        aria-label="问题标记"
      >1</span>
    </div>
    <span
      v-else
      role="status"
    >正在加载图纸…</span>
  </div>
</template>
<style scoped>
.sampling-drawing{min-height:clamp(230px, 38vh, 450px);display:grid;place-items:center;min-width:0;overflow:hidden;color:#58647b;background-color:#f4f7fb;background-image:linear-gradient(#5275a30d 1px,transparent 1px),linear-gradient(90deg,#5275a30d 1px,transparent 1px);background-size:19px 19px;border:1px solid #e4e8f1;border-radius:8px;padding:10px}
.drawing-canvas{display:inline-block;position:relative;line-height:0;max-width:100%}
.drawing-canvas img{display:block;max-width:100%;max-height:clamp(225px,44vh,620px);width:auto;height:auto}
.sampling-drawing .mark-surface{min-height:0;border-radius:0;position:absolute;inset:0;background:transparent;padding:0;border:0;cursor:zoom-in;display:block;width:100%;height:100%}
.sampling-drawing .mark-surface--pin{cursor:crosshair}.mark-surface:focus-visible{outline:2px solid #6254c1}
.hotspot{pointer-events:none;box-sizing:border-box;position:absolute;transform:translate(-50%,-50%);width:32px;height:32px;border:3px solid #d63728;border-radius:50%;box-shadow:0 0 0 2px #fff,0 2px 9px #19191b40;background:#c63926;display:grid;place-items:center;color:#fff;font-size:14px;font-weight:700}
</style>
