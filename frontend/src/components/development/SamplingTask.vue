<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { createRequestId } from '@/utils/requestId'
import { devDownload, uploadDevelopmentFile, visualDevelopment, type Bundle, type Entry } from '@/api/visualDevelopment'
import AccessDialog from '@/components/AccessDialog.vue'
import ImagePreviewDialog from '@/components/ImagePreviewDialog.vue'
import { session } from '@/state/session'
import DevelopmentImage from './DevelopmentImage.vue'
import SamplingDrawing from './SamplingDrawing.vue'
import SamplingGallery from './SamplingGallery.vue'
import { awaitingAck, failureMessage, imageIds, applicable, instructions, orderDesign, sampleLabel, ticketsFor } from './sampling'

const props = defineProps<{bundle: Bundle; entry: Entry; writable: boolean; factory: boolean; reviewer?: boolean; headless?: boolean}>()
const emit = defineEmits<{changed: [bundle: Bundle]; review: []; handover: []; issue: []}>()
const task = computed(() => props.entry.document)
const project = computed(() => props.bundle.project)
const design = computed(() => orderDesign(props.bundle, props.entry))
const drawings = computed(() => task.value.previewIds ?? [])
const canAct = computed(() => props.writable && props.entry.state === 'SENT' && project.value.state === 'ACTIVE' && !!design.value)
const canDownload = computed(() => session.canAccess(['development.download']))
const manual = ref(false), revise = ref(false)
const sourceIds = computed(() => applicable(props.bundle, design.value?.document.sourceIds ?? [], String(task.value.styleId)))
const workNote = computed(() => {
  const reply=answered.value[0]?.document.reply?.trim()
  const note=String(task.value.workNote || '').trim()
  return reply && note.endsWith('\n'+reply) ? note.slice(0,-reply.length).trim() : note
})
const lines = computed(() => {
  const written = new Set(String(task.value.workNote || '').split('\n').map(t=>t.trim()).filter(Boolean))
  return instructions(design.value?.document).map(line=>line.split('\n').filter(part=>!written.has(part.trim())).join('\n')).filter(Boolean)
})
const preview = ref(''), copied = ref(''), manualLink = ref('')
const networkHost = !['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)
async function copyLink() {
  const url = new URL(window.location.href)
  url.search = ''
  url.hash = ''
  url.searchParams.set('sample', props.entry.id)
  try {
    await navigator.clipboard.writeText(url.href)
    copied.value = '已复制打样单链接，请在手机登录同一账号打开'
    manualLink.value = ''
  } catch {
    copied.value = '请复制链接，在手机登录同一账号打开'
    manualLink.value = url.href
  }
}
const notes = computed(() => ticketsFor(props.bundle, props.entry))
const waiting = computed(() => notes.value.find(e => e.state === 'OPEN'))
const answered = computed(() => notes.value.filter(awaitingAck))
const result = computed(() => task.value.results?.[0])
const status = computed(() => sampleLabel(props.bundle, props.entry))
const file = ref(''), focused = ref(''), busy = ref(false), error = ref(''), submission = ref('')
const subject = computed(() => notes.value.find(n => n.id === focused.value))
const pin = computed(() => {
  const note = subject.value?.document
  return note && note.fileId === file.value && typeof note.x === 'number' && typeof note.y === 'number' ? {x: note.x, y: note.y} : undefined
})
const fileName = (id: string) => props.bundle.files.find(f => f.id === id)?.name ?? '图纸'
const mode = ref<'' | 'question' | 'answer' | 'return'>('')
const text = ref(''), point = ref<{x:number; y:number}>()
const photos = ref<{file:File; id?:string; url:string}[]>([])
const focusDrawing = ref<HTMLElement>()
const help = computed(() => mode.value === 'question' ? '圈图提问' : mode.value === 'answer' ? '答复工厂问题' : '回传样品实拍')
watch(() => props.entry.id, () => {
  file.value = drawings.value[0] ?? ''
  focused.value = ''
  error.value = ''
}, {immediate:true})
watch(() => waiting.value?.id ?? answered.value[0]?.id, () => {
  const active = waiting.value ?? answered.value[0]
  if (!active) focused.value = ''
  if (active?.document.fileId && !mode.value) {
    focused.value = active.id
    file.value = active.document.fileId
  }
}, {immediate:true})
function choose(id: string) { file.value = id; focused.value = '' }
function locate(note: Entry) {
  focused.value = note.id
  file.value = note.document.fileId ?? ''
  focusDrawing.value?.scrollIntoView?.({block: 'nearest'})
}
function start(action: 'question'|'answer'|'return', note?: Entry) {
  if (note) locate(note)
  mode.value = action
  error.value = ''
  text.value = ''
  point.value = undefined
  revise.value = false
}
function close() {
  photos.value.forEach(p => URL.revokeObjectURL(p.url))
  photos.value = []
  mode.value = ''
  text.value = ''
  point.value = undefined
  error.value = ''
}
onBeforeUnmount(close)
function remove(index: number) {
  const photo = photos.value.splice(index, 1)[0]
  if (photo) URL.revokeObjectURL(photo.url)
}
function add(e: Event) {
  const target = e.target as HTMLInputElement
  error.value = ''
  for (const photo of Array.from(target.files ?? [])) {
    if (!/\.(jpe?g|png|webp)$/i.test(photo.name) || photo.size > 20*1024*1024 || !photo.size) {
      error.value = '请使用 20 MB 以内的 JPG、PNG 或 WebP 图片。'
      continue
    }
    if (photos.value.length >= 20) { error.value = '每次最多选择 20 张实拍。'; break }
    if (!photos.value.some(p => p.file.name === photo.name && p.file.lastModified === photo.lastModified && p.file.size === photo.size)) {
      photos.value.push({file: photo, url: URL.createObjectURL(photo)})
    }
  }
  target.value = ''
}
async function download(id: string) {
  error.value = ''
  try { await devDownload(`${project.value.id}/files/${id}/download`, fileName(id)) }
  catch(ex) { error.value = failureMessage(ex) }
}
async function command(action: string, details: Record<string, unknown> = {}) {
  if (busy.value || !canAct.value) return
  busy.value = true
  error.value = ''
  const id = project.value.id, sampleId = props.entry.id
  try {
    const photoIds: string[] = []
    for (const [index, photo] of photos.value.entries()) {
      const uploaded = photo.id ?? await uploadDevelopmentFile(id, photo.file, 'SAMPLE', String(task.value.styleId), n => {
        submission.value = '正在上传第 ' + (index + 1) + ' 张照片 · ' + n + '%'
      })
      photo.id = uploaded
      photoIds.push(uploaded)
    }
    submission.value = '正在提交…'
    let revision = project.value.revision
    if (photoIds.length) {
      const latest = await visualDevelopment.get(id)
      const record = latest.records.find(e => e.id === sampleId && e.state === 'SENT')
      if (!record || !orderDesign(latest, record) || record.document.designId !== task.value.designId || record.document.styleId !== task.value.styleId) {
        throw new Error('打样单已变更，请重新核对图纸和款式。')
      }
      revision = latest.project.revision
    }
    const next = await visualDevelopment.command(id, {
      action, revision, requestId: createRequestId(), data: {sampleId, ...details, photoIds},
    })
    close()
    emit('changed', next)
  } catch (ex) {
    error.value = failureMessage(ex)
  } finally { busy.value = false; submission.value = '' }
}
function submit() {
  if (mode.value === 'return') return command('RETURN_SAMPLE')
  if (mode.value === 'question' && point.value) return command('SAMPLE_QUESTION', {fileId: file.value, ...point.value, description: text.value.trim()})
  if (mode.value === 'answer' && subject.value) return command('RESOLVE_ANNOTATION', {id: subject.value.id, reply: text.value.trim(), reviseInstruction: revise.value && !!props.reviewer})
}
function openReply() {
  if (waiting.value && canAct.value) start('answer', waiting.value)
}
function ask(id: string) {
  if (!canAct.value || waiting.value || !drawings.value.includes(id)) return
  choose(id)
  start('question')
}
function upload() {
  if (canAct.value && task.value.startedAt && !waiting.value && !answered.value.length) start('return')
}
defineExpose({
  openReply, ask, upload, copyLink, networkHost, copied, manualLink, busy, error, mode,
  openManual: () => { manual.value = true },
  openPhoto: (id: string) => { preview.value = id },
  begin: () => command('START_SAMPLE'),
})
</script>
<template>
  <section
    class="sampling-ui sampling-task"
    :class="{ 'sampling-columns': !factory && !headless }"
    :style="headless ? { display: 'contents' } : undefined"
  >
    <section
      v-if="!headless"
      class="sampling-stack"
      :class="{ 'sampling-panel': !factory }"
    >
      <header class="sampling-row">
        <div
          v-if="factory"
          class="sampling-grow"
        >
          <h3>{{ project.title }}</h3>
          <strong>{{ task.styleName }} · 第 {{ task.round }} 轮</strong>
          <small>{{ task.sentDate }} 下发 {{ bundle.owner }}</small>
        </div>
        <h3
          v-else
          class="sampling-grow"
        >
          打样图纸
        </h3>
        <span class="sampling-badge">图纸 V{{ task.designVersion }} · {{ entry.state === 'SUPERSEDED' ? '历史版' : '已下发' }}</span>
        <button
          v-if="!factory"
          type="button"
          class="sampling-link"
          @click="manual = true"
        >
          制作说明
        </button>
      </header>
      <div :class="factory?'workshop-layout':'sampling-stack'">
        <div
          ref="focusDrawing"
          class="workshop-gallery"
        >
          <SamplingGallery
            :bundle="bundle"
            :files="drawings"
            :file="file"
            :point="pin"
            :factory="factory"
            :dimensions="imageIds(design?.document.dimensionIds)"
            @choose="choose"
          />
        </div>
        <div class="sampling-stack workshop-notes">
          <h3 v-if="factory">
            制作说明
          </h3>
          <div
            v-if="factory && (waiting || answered.length)"
            class="sampling-message sampling-attention"
          >
            <strong>{{ waiting ? '问题已提交，等待答复' : '设计已回复，请确认' }}</strong>
            <p>{{ waiting?.document.description ?? answered[0]?.document.reply }}</p>
            <div
              v-if="!waiting && answered[0]"
              class="sampling-pictures"
            >
              <button
                v-for="photo in imageIds(answered[0].document.replyPhotoIds)"
                :key="photo"
                type="button"
                aria-label="查看答复附图"
                @click="preview = photo"
              >
                <DevelopmentImage
                  :project="project.id"
                  :file="photo"
                  alt="答复附图"
                />
              </button>
            </div>
          </div>
          <div
            v-if="workNote"
            class="sampling-message sampling-attention"
          >
            <strong>{{ Number(task.round) > 1 ? '本轮修改' : '本轮要求' }}</strong>
            <p>{{ workNote }}</p>
          </div>
          <div
            v-if="lines.length"
            class="sampling-list"
          >
            <p
              v-for="(line, index) in lines"
              :key="line"
              class="sampling-instruction"
            >
              <em>{{ index + 1 }}</em>{{ line }}
            </p>
          </div>
          <details
            v-if="notes.length"
            class="sampling-history"
          >
            <summary>工单记录 · {{ notes.length }}</summary>
            <article
              v-for="note in notes"
              :key="note.id"
              class="sampling-note"
            >
              <header class="sampling-row">
                <strong>{{ note.document.askedBy }} · {{ note.state === 'OPEN' ? '待答复' : note.state === 'SUPERSEDED' ? '已换版' : awaitingAck(note) ? '待工厂确认' : '已确认' }}</strong>
                <button
                  type="button"
                  class="sampling-link"
                  @click="locate(note)"
                >
                  查看问题位置
                </button>
              </header>
              <p>{{ note.document.description }}</p>
              <p v-if="note.document.reply">
                {{ note.document.resolvedBy }} {{ note.document.reply }}
              </p>
              <div class="sampling-pictures">
                <button
                  v-for="photo in [...imageIds(note.document.photoIds), ...imageIds(note.document.replyPhotoIds)]"
                  :key="photo"
                  type="button"
                  aria-label="查看工单附图"
                  @click="preview = photo"
                >
                  <DevelopmentImage
                    :project="project.id"
                    :file="photo"
                    alt="工单附图"
                  />
                </button>
              </div>
            </article>
          </details>
          <p
            v-if="error && !mode"
            class="sampling-error"
            role="alert"
          >
            {{ error }}
          </p>
          <p
            v-if="copied"
            role="status"
          >
            {{ copied }}
          </p>
          <input
            v-if="manualLink"
            readonly
            :value="manualLink"
            aria-label="打样单链接"
            @focus="($event.target as HTMLInputElement).select()"
          >
          <footer
            v-if="factory"
            class="sampling-row sampling-actions"
          >
            <button
              type="button"
              class="sampling-link"
              @click="manual = true"
            >
              制作说明
            </button>
            <template v-if="canAct">
              <button
                v-if="waiting"
                type="button"
                class="sampling-secondary"
                @click="locate(waiting)"
              >
                查看问题位置
              </button>
              <template v-else>
                <button
                  v-if="task.startedAt && networkHost && !answered.length"
                  type="button"
                  class="sampling-link"
                  @click="copyLink"
                >
                  手机拍照
                </button>
                <button
                  type="button"
                  class="sampling-secondary"
                  :disabled="busy"
                  @click="start('question')"
                >
                  {{ answered.length ? '继续追问' : '圈图提问' }}
                </button>
                <button
                  v-if="answered[0]"
                  type="button"
                  class="sampling-action"
                  :disabled="busy"
                  @click="command('ACK_SAMPLE_REPLY', {id: answered[0].id})"
                >
                  {{ answered.length > 1 ? '确认答复 · 剩 ' + answered.length + ' 条' : '确认答复，继续打样' }}
                </button>
                <button
                  v-else-if="!task.startedAt"
                  type="button"
                  class="sampling-action"
                  :disabled="busy"
                  @click="command('START_SAMPLE')"
                >
                  开始打样
                </button>
                <button
                  v-else
                  type="button"
                  class="sampling-action"
                  :disabled="busy"
                  @click="start('return')"
                >
                  回传实拍
                </button>
              </template>
            </template>
            <small v-else>当前打样单只读</small>
          </footer>
        </div>
      </div>
    </section>
    <aside
      v-if="!factory && !headless"
      class="sampling-panel sampling-stack"
    >
      <slot name="styles" />
      <section class="sampling-stack sampling-stage">
        <header class="sampling-row">
          <h3 class="sampling-grow">
            {{ waiting ? '工单 · 等待答复' : answered.length ? '设计回复' : entry.state === 'SENT' ? '回传样品' : '样品实拍' }}
          </h3>
          <span class="sampling-badge info">{{ status }}</span>
        </header>
        <template v-if="waiting">
          <p class="sampling-message sampling-attention">
            {{ waiting.document.description }}
          </p>
          <div class="sampling-pictures">
            <button
              v-for="photo in imageIds(waiting.document.photoIds)"
              :key="photo"
              type="button"
              aria-label="查看现场照片"
              @click="preview = photo"
            >
              <DevelopmentImage
                :project="project.id"
                :file="photo"
                alt="问题现场"
              />
            </button>
          </div>
          <button
            v-if="canAct"
            type="button"
            class="sampling-action"
            :disabled="busy"
            @click="start('answer', waiting)"
          >
            处理问题
          </button>
        </template>
        <template v-else-if="answered[0]">
          <p class="sampling-message">
            {{ answered[0].document.reply }}
          </p>
          <small>等待工厂在首页确认答复。</small>
        </template>
        <template v-else-if="entry.state === 'SENT'">
          <p class="sampling-message">
            {{ task.startedAt ? '请拍摄样品整体和关键细节，照片将归到本款和本轮。' : '已下发至工厂首页。请先核对图纸和本轮制作要求。' }}
          </p>
          <div
            v-if="canAct"
            class="sampling-row"
          >
            <button
              v-if="task.startedAt && networkHost"
              type="button"
              class="sampling-link"
              @click="copyLink"
            >
              手机拍照
            </button>
            <button
              type="button"
              class="sampling-secondary"
              :disabled="busy"
              @click="start('question')"
            >
              圈图提问
            </button>
            <button
              v-if="task.startedAt"
              type="button"
              class="sampling-action sampling-grow"
              :disabled="busy"
              @click="start('return')"
            >
              上传实拍
            </button>
            <button
              v-else
              type="button"
              class="sampling-action sampling-grow"
              :disabled="busy"
              @click="command('START_SAMPLE')"
            >
              开始打样
            </button>
          </div>
        </template>
        <template v-else>
          <div class="sampling-pictures">
            <button
              v-for="photo in result?.photoIds"
              :key="photo"
              type="button"
              aria-label="放大查看样品实拍"
              @click="preview = photo"
            >
              <DevelopmentImage
                :project="project.id"
                :file="photo"
                alt="样品实拍"
              />
            </button>
          </div>
          <p
            v-if="result?.reason"
            class="sampling-message"
          >
            {{ result.reason }}
          </p>
          <button
            v-if="entry.state === 'RECEIVED' && reviewer && writable && project.state === 'ACTIVE' && design"
            type="button"
            class="sampling-action"
            @click="emit('review')"
          >
            验收样品
          </button>
          <button
            v-if="result?.final"
            type="button"
            class="sampling-action"
            @click="emit('handover')"
          >
            查看定样交接
          </button>
        </template>
      </section>
    </aside>
    <ImagePreviewDialog
      v-if="preview"
      :title="fileName(preview)"
      waybill
      @close="preview = ''"
    >
      <DevelopmentImage
        :project="project.id"
        :file="preview"
        :alt="fileName(preview)"
        original
      />
      <template #actions>
        <button
          v-if="canDownload"
          type="button"
          @click="download(preview)"
        >
          下载原图
        </button>
      </template>
    </ImagePreviewDialog>
    <AccessDialog
      v-if="manual"
      title="制作说明"
      @close="manual = false"
    >
      <div class="sampling-ui">
        <strong>{{ task.styleName }} · 第 {{ task.round }} 轮 · 图纸 V{{ task.designVersion }}</strong>
        <p
          v-if="task.workNote"
          class="sampling-message sampling-attention"
        >
          {{ task.workNote }}
        </p>
        <p
          v-for="(line, index) in lines"
          :key="line"
          class="sampling-instruction"
        >
          <em>{{ index + 1 }}</em>{{ line }}
        </p>
        <div
          v-for="id in sourceIds"
          :key="id"
          class="sampling-row"
        >
          <span class="sampling-grow">{{ fileName(id) }}</span>
          <button
            v-if="canDownload"
            type="button"
            class="sampling-link"
            @click="download(id)"
          >
            下载
          </button>
          <small v-else>需要下载权限</small>
        </div>
        <p
          v-if="error"
          class="sampling-error"
          role="alert"
        >
          {{ error }}
        </p>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="mode"
      :title="help"
      :wide="mode !== 'return'"
      :busy="busy"
      :dirty="!!(text.trim() || point || photos.length)"
      @close="close"
    >
      <section
        class="sampling-ui"
        :class="{ 'sampling-review': mode !== 'return' }"
      >
        <div
          v-if="mode !== 'return'"
          class="sampling-stack"
        >
          <SamplingDrawing
            :project="project.id"
            :file="file"
            :alt="fileName(file)"
            :marking="mode === 'question'"
            :point="mode === 'question' ? point : pin"
            @pin="point = $event"
            @zoom="preview = file"
          />
          <small v-if="mode === 'question'">点击图纸标出问题位置，可再次点击调整。</small>
          <small>第 {{ task.round }} 轮 · 图纸 V{{ task.designVersion }} · {{ fileName(file) }}</small>
        </div>
        <div class="sampling-stack">
          <strong>{{ project.title }} · {{ task.styleName }} · 第 {{ task.round }} 轮</strong>
          <template v-if="mode !== 'return'">
            <template v-if="mode === 'answer'">
              <p class="sampling-message sampling-attention">
                {{ subject?.document.description }}
              </p>
              <div class="sampling-pictures">
                <button
                  v-for="photo in imageIds(subject?.document.photoIds)"
                  :key="photo"
                  type="button"
                  aria-label="查看现场照片"
                  @click="preview = photo"
                >
                  <DevelopmentImage
                    :project="project.id"
                    :file="photo"
                    alt="问题现场"
                  />
                </button>
              </div>
            </template>
            <p
              v-else-if="answered[0]"
              class="sampling-message"
            >
              上次答复 {{ answered[0].document.reply }}
            </p>
            <label>{{ mode === 'question' ? '问题描述' : '给工厂的答复' }}
              <textarea
                v-model="text"
                rows="4"
                maxlength="2000"
                :disabled="busy"
                :placeholder="mode === 'question' ? '描述遇到的问题，附图说明现场情况' : '说明具体做法，标明关键尺寸与注意事项'"
              />
            </label>
            <label
              v-if="mode === 'answer' && reviewer"
              class="sampling-option"
            >
              <input
                v-model="revise"
                type="checkbox"
                :disabled="busy"
              >同步修改本款制作说明并发布新版本
            </label>
          </template>
          <p
            v-else
            class="sampling-message"
          >
            请上传本轮样品整体和细节实拍。提交后进入验收，本轮任务将从工厂首页移除。
          </p>
          <div class="sampling-row">
            <label class="sampling-secondary sampling-file">
              {{ mode === 'return' ? '选择实拍照片' : '添加附图（选填）' }}
              <input
                type="file"
                multiple
                accept="image/png,image/jpeg,image/webp"
                :disabled="busy"
                @change="add"
              >
            </label>
            <label class="sampling-secondary sampling-file sampling-camera">拍照
              <input
                type="file"
                capture="environment"
                accept="image/*"
                :disabled="busy"
                @change="add"
              >
            </label>
            <small>{{ photos.length }}/20 张 · 每张最多 20 MB</small>
          </div>
          <div
            v-if="photos.length"
            class="sampling-pictures"
          >
            <button
              v-for="(image, index) in photos"
              :key="image.url"
              type="button"
              :disabled="busy"
              :aria-label="'移除照片 ' + (index+1)"
              @click="remove(index)"
            >
              <img
                :src="image.url"
                :alt="image.file.name"
              >
              <span>移除</span>
            </button>
          </div>
          <p
            v-if="busy"
            role="status"
          >
            {{ submission }}
          </p>
          <p
            v-if="error"
            role="alert"
            class="sampling-error"
          >
            {{ error }}
          </p>
        </div>
      </section>
      <template #footer>
        <button
          type="button"
          class="secondary-action"
          :disabled="busy"
          @click="close"
        >
          取消
        </button>
        <button
          class="primary-action"
          type="button"
          :disabled="busy || !canAct || (mode === 'return' ? !photos.length : !text.trim() || (mode === 'question' && !point))"
          @click="submit"
        >
          {{ mode === 'return' ? '提交验收' : mode === 'answer' ? '发送给工厂确认' : '提交问题工单' }}
        </button>
      </template>
    </AccessDialog>
  </section>
</template>
<style src="./sampling.css"></style>
