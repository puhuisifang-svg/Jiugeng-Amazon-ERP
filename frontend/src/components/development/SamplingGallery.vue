<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Bundle } from '@/api/visualDevelopment'
import { devDownload } from '@/api/visualDevelopment'
import { session } from '@/state/session'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import SamplingDrawing from './SamplingDrawing.vue'
import { drawingLabel, failureMessage } from './sampling'

const props = defineProps<{
  bundle: Bundle
  files: string[]
  dimensions: string[]
  file?: string | undefined
  point?: {x: number; y: number} | undefined
  factory?: boolean
}>()
const emit = defineEmits<{ choose: [id: string] }>()
const current = ref(''), zoom = ref(false), error = ref('')
const file = computed(() => props.file || current.value)
const name = (id: string) => props.bundle.files.find(f => f.id === id)?.name || '设计图纸'
const canDownload = computed(() => session.canAccess(['development.download']))
watch(() => props.files, files => {
  if (!files.includes(current.value)) current.value = files[0] ?? ''
  if (!files.length) zoom.value = false
}, { immediate: true })
function choose(id: string) {
  current.value = id
  emit('choose', id)
}
async function download() {
  error.value = ''
  try { await devDownload(props.bundle.project.id + '/files/' + file.value + '/download', name(file.value)) }
  catch (ex) { error.value = failureMessage(ex) }
}
</script>
<template>
  <div
    v-if="file"
    class="sampling-gallery"
    :class="{ 'is-factory': factory }"
  >
    <div class="sampling-main-art">
      <SamplingDrawing
        :project="bundle.project.id"
        :file="file"
        :alt="name(file)"
        :point="point"
        :marking="false"
        @zoom="zoom = true"
      />
      <span
        class="sampling-art-name"
        :title="name(file)"
      >{{ drawingLabel(bundle, file, dimensions) }}</span>
      <button
        type="button"
        class="sampling-zoom"
        aria-label="查看大图"
        @click="zoom = true"
      >
        <svg
          width="16"
          height="16"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          stroke-width="2"
          aria-hidden="true"
        >
          <path d="M9 3H3v6m12-6h6v6M9 21H3v-6m12 6h6v-6" />
        </svg>
      </button>
    </div>
    <div class="sampling-strip">
      <button
        v-for="(id, index) in files"
        :key="id"
        type="button"
        :aria-pressed="file === id"
        :title="name(id)"
        @click="choose(id)"
      >
        <span class="sampling-mini">
          <DevelopmentImage
            :project="bundle.project.id"
            :file="id"
            :alt="'图纸 ' + (index + 1)"
          />
        </span>
        <span>{{ drawingLabel(bundle, id, dimensions) }}</span>
      </button>
    </div>
    <ImagePreviewDialog
      v-if="zoom"
      :title="name(file)"
      waybill
      @close="zoom = false; error = ''"
    >
      <DevelopmentImage
        :project="bundle.project.id"
        :file="file"
        :alt="name(file)"
        original
      />
      <template #message>
        <span
          v-if="error"
          role="alert"
        >{{ error }}</span>
        <span v-else>{{ files.indexOf(file) + 1 }} / {{ files.length }}</span>
      </template>
      <template #actions>
        <template v-if="files.length > 1">
          <button
            type="button"
            :disabled="files.indexOf(file) <= 0"
            @click="choose(files[files.indexOf(file) - 1] || file)"
          >
            上一张
          </button>
          <button
            type="button"
            :disabled="files.indexOf(file) === files.length - 1"
            @click="choose(files[files.indexOf(file) + 1] || file)"
          >
            下一张
          </button>
        </template>
        <button
          v-if="canDownload"
          type="button"
          @click="download"
        >
          下载原图
        </button>
      </template>
    </ImagePreviewDialog>
  </div>
  <div
    v-else
    class="sampling-empty"
  >
    <svg
      width="42"
      height="42"
      viewBox="0 0 48 48"
      stroke="currentColor"
      stroke-width="1.8"
      fill="none"
      aria-hidden="true"
    >
      <rect
        x="5"
        y="8"
        width="38"
        height="32"
        rx="5"
      />
      <circle
        cx="17"
        cy="18"
        r="4"
      />
      <path d="m5 35 11-9 8 7 8-11 11 11" />
    </svg>
    <strong>此款暂没有设计图纸</strong>
    <slot />
  </div>
</template>
