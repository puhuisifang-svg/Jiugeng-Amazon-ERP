<script setup lang="ts">
import SingleFileUpload from '@/components/SingleFileUpload.vue'
import { ref, watch, onBeforeUnmount } from 'vue'
import { onShipmentDocumentsChanged } from '@/utils/shipmentDocuments'
import { dashboardApi, type ShipmentDocument } from '@/api/dashboard'
import { ApiError } from '@/api/client'
import SuccessToast from './SuccessToast.vue'
import ShipmentDocumentPreview from './ShipmentDocumentPreview.vue'

const props = defineProps<{ shipmentId: string; scope: 'today-shipments' | 'pending-shipments'; kind: ShipmentDocument['kind']; editable?: boolean }>()
const files = ref<ShipmentDocument[]>([]); const loading = ref(false); const busy = ref(false); const error = ref(''); const success = ref('')
const preview = ref<ShipmentDocument>()
const previewLoader = ref<(signal: AbortSignal) => Promise<Blob>>()
function open(file: ShipmentDocument) {
  if (preview.value || busy.value) return
  const { scope, shipmentId } = props
  previewLoader.value = signal => dashboardApi.documentBlob(scope, shipmentId, file.id, signal)
  preview.value = file
}
let sequence = 0
async function load() {
  const request = ++sequence; loading.value = true; error.value = ''
  try { const result = await dashboardApi.documents(props.scope, props.shipmentId, props.kind); if (request === sequence) files.value = result }
  catch { if (request === sequence) error.value = '文件加载失败，请重试。' }
  finally { if (request === sequence) loading.value = false }
}
watch(() => [props.scope, props.shipmentId, props.kind], () => { preview.value = undefined; files.value = []; void load() }, { immediate: true })
const unsubscribe = onShipmentDocumentsChanged(ids => {
  if (props.scope === 'today-shipments' && props.kind === 'CARTON_LABEL' && ids.includes(props.shipmentId)) void load()
})
onBeforeUnmount(() => { unsubscribe(); sequence++ })
async function upload(file: File) {
  if (!file || busy.value) return
  error.value = ''; success.value = ''
  if (!file.size || file.size > 10 * 1024 * 1024) { error.value = '文件不能为空，且不能超过 10 MB。';  return false }
  busy.value = true
  try { const document = await dashboardApi.uploadDocument(props.shipmentId, props.kind, file); files.value.unshift(document); success.value = '标签上传成功。' }
  catch (e) { error.value = e instanceof ApiError ? e.message : '上传失败，请重试。' ; return false }
  finally { busy.value = false }
}
</script>

<template>
  <div class="shipment-files">
    <small v-if="loading">加载中…</small>
    <span
      v-else-if="!files.length && !error"
      class="muted"
    >未上传</span>
    <button
      v-for="file in files"
      :key="file.id"
      type="button"
      class="shipment-file-link"
      :disabled="busy"
      :title="file.fileName"
      @click="open(file)"
    >
      {{ file.fileName }}
    </button>
    <SingleFileUpload
      v-if="editable"
      title="标签文件"
      compact
      accept=".pdf,.png,.jpg,.jpeg,.txt,.zpl"
      :max-mb="10"
      :disabled="busy || loading"
      :upload="upload"
    />
    <p
      v-if="error"
      class="shipment-file-error"
      role="alert"
    >
      {{ error }} <button
        type="button"
        :disabled="busy || loading"
        @click="load"
      >
        重新加载
      </button>
    </p>
    <ShipmentDocumentPreview
      v-if="preview && previewLoader"
      :file-name="preview.fileName"
      :load-blob="previewLoader"
      @close="preview = undefined"
    />
    <SuccessToast :message="success" />
  </div>
</template>

<style scoped>
.shipment-files{gap:5px;min-width:132px;max-width:180px}.shipment-files .shipment-file-link{max-width:180px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;padding:3px 5px;border-radius:4px;font-size:12px;min-height:28px}
</style>
