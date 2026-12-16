<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { IMAGE_SESSION_CHANGED } from '@/utils/catalogImageCache'
import { SESSION_EXPIRED_EVENT, SESSION_TOKEN_KEY } from '@/api/client'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'

defineProps<{ imageId: string; alt: string; localUrl?: string | undefined }>()
const emit = defineEmits<{ close: [] }>()
const viewport = ref<HTMLElement>()
const width = ref(0), height = ref(0), availableWidth = ref(0), availableHeight = ref(0)
const angle = ref(0), manualScale = ref<number>(), x = ref(0), y = ref(0)
const localFailed = ref(false)
const drag = ref<{ pointerId: number; left: number; top: number }>()
const rotated = computed(() => angle.value % 180 !== 0)
const extentX = computed(() => rotated.value ? height.value : width.value)
const extentY = computed(() => rotated.value ? width.value : height.value)
const ready = computed(() => width.value > 0 && height.value > 0)
const fitted = computed(() => ready.value ? Math.min(1, Math.max(1, availableWidth.value - 32) / extentX.value,
  Math.max(1, availableHeight.value - 32) / extentY.value) : 1)
const scale = computed(() => manualScale.value ?? fitted.value)
const minScale = computed(() => Math.min(fitted.value, .1))
const maxScale = 6
const pannable = computed(() => extentX.value * scale.value > availableWidth.value || extentY.value * scale.value > availableHeight.value)
const photoStyle = computed(() => ready.value ? {
  width: width.value * scale.value + 'px', height: height.value * scale.value + 'px',
  transform: `translate(-50%, -50%) translate(${x.value}px, ${y.value}px) rotate(${angle.value}deg)`,
} : undefined)
function clamp(offset: number, size: number, available: number) {
  const limit = Math.max(0, (size * scale.value - available) / 2)
  return Math.max(-limit, Math.min(limit, offset))
}
function pan(left: number, top: number) {
  x.value = clamp(left, extentX.value, availableWidth.value)
  y.value = clamp(top, extentY.value, availableHeight.value)
}
function measure() {
  availableWidth.value = viewport.value?.clientWidth ?? 0
  availableHeight.value = viewport.value?.clientHeight ?? 0
  pan(x.value, y.value)
}
function loaded(event: Event) {
  const image = event.target as HTMLImageElement
  width.value = image.naturalWidth
  height.value = image.naturalHeight
  measure()
}
function fit() {
  manualScale.value = undefined
  pan(0, 0)
}
function zoom(target: number, event?: MouseEvent) {
  if (!ready.value || !viewport.value) return
  const before = scale.value, rect = viewport.value.getBoundingClientRect()
  const anchorX = event ? event.clientX - rect.left - rect.width / 2 : 0
  const anchorY = event ? event.clientY - rect.top - rect.height / 2 : 0
  manualScale.value = Math.max(minScale.value, Math.min(maxScale, target))
  const ratio = scale.value / before
  pan(anchorX + (x.value - anchorX) * ratio, anchorY + (y.value - anchorY) * ratio)
}
function wheel(event: WheelEvent) {
  if (!ready.value || !event.deltaY) return
  zoom(scale.value * (event.deltaY < 0 ? 1.2 : 1 / 1.2), event)
}
function rotate() {
  angle.value = (angle.value + 90) % 360
  pan(-y.value, x.value)
}
function startDrag(event: PointerEvent) {
  if (!pannable.value || event.button !== 0 || !event.isPrimary) return
  viewport.value?.setPointerCapture(event.pointerId)
  drag.value = { pointerId: event.pointerId, left: event.clientX - x.value, top: event.clientY - y.value }
}
function move(event: PointerEvent) {
  if (drag.value?.pointerId === event.pointerId) pan(event.clientX - drag.value.left, event.clientY - drag.value.top)
}
function keys(event: KeyboardEvent) {
  if (!ready.value || event.metaKey || event.ctrlKey || event.altKey) return
  switch (event.key) {
    case '+': case '=': zoom(scale.value * 1.25); break
    case '-': zoom(scale.value / 1.25); break
    case '0': fit(); break
    case 'ArrowRight': pan(x.value - 60, y.value); break
    case 'ArrowLeft': pan(x.value + 60, y.value); break
    case 'ArrowDown': pan(x.value, y.value - 60); break
    case 'ArrowUp': pan(x.value, y.value + 60); break
    default: return
  }
  event.preventDefault()
}
function close() { emit('close') }
function storage(event: StorageEvent) { if (!event.key || event.key === SESSION_TOKEN_KEY) close() }
let observer: ResizeObserver | undefined
onMounted(() => {
  measure()
  if (viewport.value && typeof ResizeObserver !== 'undefined') {
    observer = new ResizeObserver(measure)
    observer.observe(viewport.value)
  }
  window.addEventListener(IMAGE_SESSION_CHANGED, close)
  window.addEventListener(SESSION_EXPIRED_EVENT, close)
  window.addEventListener('storage', storage)
})
onBeforeUnmount(() => {
  observer?.disconnect()
  window.removeEventListener(IMAGE_SESSION_CHANGED, close)
  window.removeEventListener(SESSION_EXPIRED_EVENT, close)
  window.removeEventListener('storage', storage)
})
</script>

<template>
  <ImagePreviewDialog
    waybill
    :title="alt + '图片预览'"
    @close="close"
  >
    <div
      ref="viewport"
      class="waybill-viewport"
      :class="{ 'can-pan': pannable, dragging: !!drag }"
      tabindex="0"
      aria-label="运单图片，滚轮缩放，放大后拖动或按方向键查看，双击切换原始尺寸"
      @pointerdown="startDrag"
      @pointermove="move"
      @lostpointercapture="drag = undefined"
      @wheel.prevent="wheel"
      @dblclick="manualScale === 1 ? fit() : zoom(1, $event)"
      @keydown="keys"
    >
      <div
        class="waybill-photo"
        :class="{ ready }"
        :style="photoStyle"
      >
        <img
          v-if="localUrl && !localFailed"
          :src="localUrl"
          :alt="alt"
          draggable="false"
          @load="loaded"
          @error="localFailed = true"
        >
        <AuthenticatedCatalogImage
          v-else
          :image-id="imageId"
          variant="original"
          full-only
          :alt="alt"
          @load="loaded"
        />
      </div>
    </div>
    <template #actions>
      <span
        v-if="ready"
        class="waybill-dimensions"
      >{{ localUrl && !localFailed ? '本地原图' : '原图' }} · {{ width }} × {{ height }}</span>
      <div
        class="waybill-tools"
        role="group"
        aria-label="运单图片工具"
      >
        <button
          type="button"
          aria-label="缩小"
          :disabled="!ready || scale <= minScale"
          @click="zoom(scale / 1.25)"
        >
          −
        </button>
        <output aria-label="缩放比例">{{ ready ? Math.round(scale * 100) + '%' : '—' }}</output>
        <button
          type="button"
          aria-label="放大"
          :disabled="!ready || scale >= maxScale"
          @click="zoom(scale * 1.25)"
        >
          +
        </button>
        <button
          type="button"
          :aria-pressed="manualScale === undefined"
          :disabled="!ready"
          @click="fit"
        >
          适应窗口
        </button>
        <button
          type="button"
          :aria-pressed="manualScale === 1"
          :disabled="!ready"
          @click="zoom(1)"
        >
          原始尺寸
        </button>
        <button
          type="button"
          aria-label="顺时针旋转 90 度"
          :disabled="!ready"
          @click="rotate"
        >
          <svg
            width="16"
            height="16"
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            stroke-width="2"
            stroke-linecap="round"
            stroke-linejoin="round"
            aria-hidden="true"
          >
            <path d="M21 4v6h-6M21 10a9 9 0 1 0-2 8" />
          </svg>
          旋转
        </button>
      </div>
    </template>
  </ImagePreviewDialog>
</template>

<style scoped>
.waybill-viewport { position: relative; width: 100%; height: 100%; overflow: hidden; user-select: none; touch-action: none; outline-offset: -3px; }
.waybill-viewport.can-pan { cursor: grab; }
.waybill-viewport.dragging { cursor: grabbing; }
.waybill-photo { position: absolute; top: 50%; left: 50%; transform: translate(-50%, -50%); width: 100%; height: 100%; display: grid; place-items: center; }
.waybill-photo.ready { background: #fff; box-shadow: 0 4px 20px #0a111d4d; }
.waybill-viewport .waybill-photo :deep(img) { display: block; width: 100%; height: 100%; object-fit: contain; pointer-events: none; }
.waybill-viewport .waybill-photo:not(.ready) :deep(img) { visibility: hidden; }
.waybill-viewport .waybill-photo :deep(.catalog-image--loading),
.waybill-viewport .waybill-photo :deep(.catalog-image--placeholder) { display: grid; place-items: center; color: #ebf2ff; font-size: 14px; white-space: nowrap; }
.waybill-photo :deep([role="button"]) { padding: 9px 15px; border-radius: 5px; background: white; color: #2054a7; cursor: pointer; }
.waybill-dimensions { margin-right: auto; font-size: 12px; color: var(--muted); font-variant-numeric: tabular-nums; }
.waybill-tools { display: flex; align-items: center; justify-content: center; flex-wrap: wrap; gap: 5px; }
.waybill-tools output { width: 48px; text-align: center; font-size: 13px; font-weight: 600; font-variant-numeric: tabular-nums; }
.waybill-tools button { display: inline-flex; align-items: center; justify-content: center; gap: 5px; white-space: nowrap; }
.waybill-tools button:nth-child(1), .waybill-tools button:nth-child(3) { width: 32px; font-size: 19px; }
.waybill-tools button:not(:disabled):hover, .waybill-tools button[aria-pressed="true"]:not(:disabled) { border-color: #a8c7ef; background: #edf5ff; color: #1e56a8; }
@media (max-width: 690px) {
  .waybill-dimensions { display: none; }
  .waybill-tools { gap: 3px; }
  .waybill-tools button { padding-inline: 6px; }
}
@media (max-width: 430px) {
  .waybill-tools button svg { display: none; }
  .waybill-tools output { width: 40px; }
  .waybill-tools button { padding-inline: 4px; }
}
</style>
