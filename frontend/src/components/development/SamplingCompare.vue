<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { devDownload, type Bundle, type Entry, type Style } from '@/api/visualDevelopment'
import { session } from '@/state/session'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import DeskIcon from './DeskIcon.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import SamplingDrawing from './SamplingDrawing.vue'
import { drawingLabel, failureMessage, tone } from './sampling'

const props = defineProps<{
  bundle: Bundle; variant?: Style | undefined; drawings: string[]; photos: string[]
  dimensions: string[]; version: string; note?: Entry | undefined
}>()
const all = computed(() => [...props.drawings, ...props.photos])
const paired = computed(() => !!props.photos.length && !!props.drawings.length)
const comparing = ref(paired.value), detail = ref(false)
const active = ref(all.value[0] ?? ''), preview = ref(''), error = ref('')
const subject = ref<Entry>()
const original = computed(() => props.drawings.find(id=>props.dimensions.includes(id)) ?? props.drawings[0] ?? '')
const detailFile = computed(() => {
  const extras = props.drawings.filter(id=>id!==original.value)
  return extras.find(id => /细节|局部|工艺|特写/.test(name(id))) ?? extras.filter(id => !props.dimensions.includes(id)).at(-1) ?? extras[0]
})
const pair = computed(() => [
  detail.value ? detailFile.value || original.value : original.value,
  (detail.value ? props.photos.at(-1) : props.photos[0]) ?? '',
])
const shown = computed(() => comparing.value && paired.value ? pair.value : active.value ? [active.value] : [])
const origin = ref('50% 50%')
const magnify = computed(() => detail.value && (!detailFile.value || props.photos.length < 2))
const canDownload = computed(() => session.canAccess(['development.download']))
const name = (id: string) => props.bundle.files.find(f => f.id === id)?.name || (props.photos.includes(id) ? '样品实拍' : '设计图纸')
const caption = (id: string) => props.photos.includes(id) ? '样品实拍 ' + (props.photos.indexOf(id) + 1) : drawingLabel(props.bundle, id, props.dimensions)
function locate(note: Entry) {
  const id = note.document.fileId
  if (!id || !props.drawings.includes(id)) return
  subject.value = note
  active.value = id
  toggle(false)
}
function pin(id: string) {
  const note = subject.value?.document
  return note?.fileId === id && typeof note.x === 'number' && typeof note.y === 'number' ? {x: note.x, y: note.y} : undefined
}
watch(() => props.note, note => { if (note) locate(note); else subject.value = undefined }, {immediate:true})
watch(all, ids => {
  if (!ids.includes(active.value)) active.value = ids[0] || ''
  if (!ids.includes(preview.value)) preview.value = ''
})
watch(paired, enabled => toggle(enabled))
function toggle(compare: boolean) {
  comparing.value = compare
  detail.value = false
  origin.value = '50% 50%'
}
function pan(event: PointerEvent) {
  if (!magnify.value) return
  const box = (event.currentTarget as HTMLElement).getBoundingClientRect()
  if (box.width && box.height) origin.value = (event.clientX - box.left) / box.width * 100 + '% ' + (event.clientY - box.top) / box.height * 100 + '%'
}
async function download() {
  error.value = ''
  try { await devDownload(props.bundle.project.id + '/files/' + preview.value + '/download', name(preview.value)) }
  catch (ex) { error.value = failureMessage(ex) }
}
function step(delta: number) {
  preview.value = all.value[(all.value.indexOf(preview.value) + delta + all.value.length) % all.value.length] ?? ''
  error.value = ''
}
defineExpose({ locate, active })
</script>
<template>
  <div class="nblueprint">
    <div class="nl nbetween">
      <div class="nidentity">
        <span
          class="nswatch"
          :style="{ '--tone': tone(variant?.color || variant?.name || '') }"
        />
        <h2>{{ variant?.name.split(' · ')[0] || '打样图纸' }}</h2>
        <span class="nmeta">{{ variant?.name.split(' · ').slice(1).join(' · ') || variant?.size || [variant?.width, variant?.height].filter(Boolean).join(' × ') }}</span>
      </div>
      <div
        v-if="paired"
        class="nselect"
      >
        <button
          type="button"
          :aria-pressed="!comparing"
          @click="toggle(false)"
        >
          <DeskIcon name="design" />单图
        </button>
        <button
          type="button"
          :aria-pressed="comparing"
          @click="toggle(true)"
        >
          <DeskIcon name="layers" />对照
        </button>
      </div>
      <small v-else>{{ version }}</small>
    </div>
    <div
      class="bluegrid"
      :class="{ twins: comparing && paired, magnified: magnify }"
      :style="{ '--focus': origin }"
    >
      <figure
        v-for="id in shown"
        :key="id"
        class="nscene"
        @pointermove="pan"
      >
        <SamplingDrawing
          :project="bundle.project.id"
          :file="id"
          :alt="name(id)"
          :point="pin(id)"
          :marking="false"
          @zoom="preview = id"
        />
        <span
          class="ncaption"
          :title="name(id)"
        >{{ photos.includes(id) ? caption(id) : caption(id) + ' · ' + version }}</span>
        <button
          type="button"
          class="nexpand"
          :aria-label="'放大' + caption(id)"
          @click="preview = id"
        >
          <DeskIcon name="analysis" />
        </button>
      </figure>
      <div
        v-if="!shown.length"
        class="nscene"
      >
        暂无可查看的图纸
      </div>
    </div>
    <div
      v-if="paired && comparing"
      class="nlabtools"
    >
      <button
        type="button"
        :aria-pressed="!detail"
        @click="detail = false"
      >
        <DeskIcon name="layers" />整体
      </button>
      <button
        type="button"
        :aria-pressed="detail"
        @click="detail = true"
      >
        <DeskIcon name="analysis" />同步看细节
      </button>
    </div>
    <div
      v-else-if="all.length"
      class="nthumbstrip"
    >
      <button
        v-for="id in all"
        :key="id"
        type="button"
        :aria-pressed="active === id"
        :title="name(id)"
        @click="active = id"
      >
        <span class="nmini"><DevelopmentImage
          :project="bundle.project.id"
          :file="id"
          :alt="name(id)"
        /></span>
        <span class="name">{{ caption(id) }}</span>
      </button>
    </div>
    <ImagePreviewDialog
      v-if="preview"
      :title="name(preview)"
      waybill
      @close="preview = ''; error = ''"
    >
      <DevelopmentImage
        :project="bundle.project.id"
        :file="preview"
        :alt="name(preview)"
        original
      />
      <template #actions>
        <button
          v-if="all.length > 1"
          type="button"
          @click="step(-1)"
        >
          上一张
        </button>
        <button
          v-if="all.length > 1"
          type="button"
          @click="step(1)"
        >
          下一张
        </button>
        <button
          v-if="canDownload"
          type="button"
          @click="download"
        >
          下载原图
        </button>
        <span
          v-if="error"
          role="alert"
        >{{ error }}</span>
      </template>
    </ImagePreviewDialog>
  </div>
</template>
<style scoped>
.nblueprint,.nscene,.nidentity{min-width:0}
.nblueprint .bluegrid{align-items:stretch}
.nblueprint .bluegrid .nscene{margin:0;max-height:none}
.nscene :deep(.sampling-drawing){position:absolute;inset:0;min-height:0;background:none;border:0;padding:0}
.nscene :deep(.drawing-canvas img){max-height:100cqh}
.magnified :deep(.drawing-canvas){transform:scale(2);transform-origin:var(--focus)}
.ncaption,.name{max-width:calc(100% - 54px);overflow:hidden;text-overflow:ellipsis;white-space:nowrap;pointer-events:none}
.nthumbstrip{overflow-x:auto;max-width:100%}
.nblueprint .nthumbstrip button{flex-shrink:0}
.nthumbstrip :deep(.dev-image){min-height:0}
.nscene :deep(.mark-surface:hover){background:transparent}
@container (max-width: 630px){.bluegrid.twins{flex-direction:column}.bluegrid.twins .nscene{min-height:200px}}
</style>
