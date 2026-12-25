<script setup lang="ts">
import { computed, ref } from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import { session } from '@/state/session'
import { createRequestId } from '@/utils/requestId'
import { devDownload, uploadDevelopmentFile, visualDevelopment, type Bundle, type DevFile } from '@/api/visualDevelopment'
import DevelopmentImage from './DevelopmentImage.vue'
import { failureMessage } from './sampling'

const props = defineProps<{bundle: Bundle; source: boolean; editable: boolean; previews: string[]; sources: string[]; dimensions: string[]; reason: string}>()
const emit = defineEmits<{
  close: []
  refreshed: [bundle: Bundle]
  apply: [files: string[], dimensions: string[], reason: string]
}>()
const chosen = ref([...(props.source ? props.sources : props.previews)])
const sizes = ref([...props.dimensions])
const reason = ref(props.reason), styleId = ref(''), progress = ref(''), busy = ref(false), error = ref('')
const pendingPreview = ref<Record<string, string>>({})
const available = computed(() => props.bundle.files.filter(file => (props.source
  ? file.category === 'SOURCE' : file.category === 'DESIGN' && file.mediaType.startsWith('image/')) || chosen.value.includes(file.id)))
const allowed = computed(() => session.canAccess(['development.download']))
const previewOptions = (file: DevFile) => props.bundle.files.filter(f => props.previews.includes(f.id)
  && (!f.styleId || f.styleId === file.styleId))
const requiresLink = (file: DevFile) => file.mediaType === 'application/octet-stream' && !file.previewId
const styleName = (id?: string) => props.bundle.project.document.styles.find(s => s.id === id)?.name || '共用'
async function download(file: DevFile) {
  error.value = ''
  try { await devDownload(props.bundle.project.id + '/files/' + file.id + '/download', file.name) }
  catch (ex) { error.value = failureMessage(ex) }
}
async function upload(event: Event) {
  const target = event.target as HTMLInputElement
  const incoming = Array.from(target.files || [])
  target.value = ''
  if (!props.editable || busy.value || !incoming.length) return
  if (incoming.length > 30) { error.value = '每批最多选择 30 个文件。'; return }
  busy.value = true
  error.value = ''
  const project = props.bundle.project
  try {
    for (const file of incoming) {
      if (!props.source && !/\.(png|jpe?g|webp)$/i.test(file.name)) throw new Error('请上传 JPG、PNG 或 WebP 格式的设计图。')
      const id = await uploadDevelopmentFile(project.id, file, props.source ? 'SOURCE' : 'DESIGN', styleId.value,
        n => { progress.value = file.name + ' · ' + n + '%' })
      if (!props.source && !sizes.value.length) sizes.value.push(id)
      if (!chosen.value.includes(id)) chosen.value.push(id)
    }
  } catch (ex) { error.value = failureMessage(ex) }
  finally {
    try { emit('refreshed', await visualDevelopment.get(project.id)) }
    catch (ex) { error.value = failureMessage(ex) }
    busy.value = false
    progress.value = ''
  }
}
async function apply() {
  if (!props.editable || busy.value) return
  busy.value = true
  error.value = ''
  let current = props.bundle
  try {
    if (props.source) {
      for (const file of available.value.filter(f => chosen.value.includes(f.id) && requiresLink(f))) {
        const previewId = pendingPreview.value[file.id] || previewOptions(file)[0]?.id
        if (!previewId) throw new Error('请先为 ' + file.name + ' 上传适用的设计图，作为源稿预览。')
        current = await visualDevelopment.metadata(current.project.id, file.id, {
          requestId: createRequestId(), revision: current.project.revision, previewId, sortOrder: file.sortOrder,
        })
        emit('refreshed', current)
      }
    }
    emit('apply', chosen.value, sizes.value.filter(id => chosen.value.includes(id)), reason.value.trim())
  } catch (ex) { error.value = failureMessage(ex) }
  finally { busy.value = false }
}
</script>
<template>
  <AccessDialog
    :title="source ? '源稿与说明书' : '更新共用图纸'"
    :busy="busy"
    @close="emit('close')"
  >
    <section class="sampling-ui">
      <div
        v-if="editable"
        class="sampling-row"
      >
        <select
          v-model="styleId"
          aria-label="上传文件适用款式"
          :disabled="busy"
          class="sampling-select"
        >
          <option value="">
            所有款式共用
          </option>
          <option
            v-for="s in bundle.project.document.styles"
            :key="s.id"
            :value="s.id"
          >
            仅 {{ s.name }}
          </option>
        </select>
        <label class="sampling-secondary sampling-file">
          {{ source ? '选择源稿或说明书' : '选择图片' }}
          <input
            type="file"
            multiple
            :disabled="busy"
            :accept="source ? '.pdf,.step,.stp,.dwg,.dxf,.psd,.psb,.ai,.eps,.svg,.doc,.docx,.ppt,.pptx,.xls,.xlsx,.zip' : '.jpg,.jpeg,.png,.webp'"
            @change="upload"
          >
        </label>
      </div>
      <small>{{ source ? 'PDF ≤ 50 MB，设计源稿 ≤ 200 MB。3D 等源稿需要选择一张设计图用于预览。' : 'JPG、PNG 或 WebP，每张 ≤ 20 MB。勾选要保留的图纸，并标记尺寸图，便于定样交接。' }}</small>
      <p
        v-if="progress"
        role="status"
      >
        {{ progress }}
      </p>
      <div class="sampling-list">
        <div
          v-for="f in available"
          :key="f.id"
          class="sampling-option"
          :class="{'is-selected':chosen.includes(f.id)}"
        >
          <label class="sampling-row sampling-grow">
            <input
              v-model="chosen"
              type="checkbox"
              :value="f.id"
              :disabled="busy || !editable"
            >
            <span
              v-if="!source || f.mediaType === 'application/pdf'"
              class="sampling-mini"
            >
              <DevelopmentImage
                :project="bundle.project.id"
                :file="f.id"
                :alt="f.name"
              />
            </span>
            <span class="sampling-grow">{{ f.name }}<small>{{ styleName(f.styleId) }}</small></span>
          </label>
          <label
            v-if="!source && chosen.includes(f.id)"
            class="sampling-row"
          >
            <input
              v-model="sizes"
              type="checkbox"
              :value="f.id"
              :disabled="busy || !editable"
            >尺寸图
          </label>
          <select
            v-if="source && chosen.includes(f.id) && requiresLink(f)"
            class="sampling-select"
            :disabled="busy || !editable"
            :aria-label="f.name + ' 的预览图'"
            :value="pendingPreview[f.id] || previewOptions(f)[0]?.id || ''"
            @change="pendingPreview[f.id] = ($event.target as HTMLSelectElement).value"
          >
            <option
              v-if="!previewOptions(f).length"
              value=""
            >
              需先上传设计图
            </option>
            <option
              v-for="image in previewOptions(f)"
              :key="image.id"
              :value="image.id"
            >
              {{ image.name }}
            </option>
          </select>
          <button
            v-if="allowed"
            type="button"
            class="sampling-link"
            @click="download(f)"
          >
            下载
          </button>
        </div>
      </div>
      <label v-if="source && !chosen.length">无需源稿的原因
        <textarea
          v-model="reason"
          :disabled="busy || !editable"
          rows="2"
          maxlength="1000"
          placeholder="例如工厂可直接按尺寸图制作"
        />
      </label>
      <p
        v-if="error"
        class="sampling-error"
        role="alert"
      >
        {{ error }}
      </p>
    </section>
    <template #footer>
      <button
        class="secondary-action"
        type="button"
        :disabled="busy"
        @click="emit('close')"
      >
        {{ editable ? '取消' : '关闭' }}
      </button>
      <button
        v-if="editable"
        class="primary-action"
        type="button"
        :disabled="busy"
        @click="apply"
      >
        使用所选文件 · {{ chosen.length }}
      </button>
    </template>
  </AccessDialog>
</template>
