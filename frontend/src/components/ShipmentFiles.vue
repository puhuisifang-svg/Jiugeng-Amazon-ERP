<script setup lang="ts">
import { confirmAction } from '@/state/uiConfirmation'
import SingleFileUpload from '@/components/SingleFileUpload.vue'
import { ref, watch, onBeforeUnmount } from 'vue'
import { notifyShipmentDocuments, onShipmentDocumentsChanged } from '@/utils/shipmentDocuments'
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
async function remove(file: ShipmentDocument) {
  if (busy.value || loading.value || !props.editable || props.scope !== 'today-shipments' || props.kind !== 'CARTON_LABEL') return
  const shipmentId = props.shipmentId, request = sequence
  busy.value = true
  error.value = ''; success.value = ''
  try {
    if (!await confirmAction(`删除外箱标签“${file.fileName}”？其他标签和生成历史会保留。`)) return
    if (request !== sequence) return
    await dashboardApi.deleteCartonLabel(shipmentId, file.id)
    if (request !== sequence) return
    files.value = files.value.filter(item => item.id !== file.id)
    if (preview.value?.id === file.id) preview.value = undefined
    success.value = '外箱标签已删除。'
    notifyShipmentDocuments([shipmentId])
  } catch (e) {
    if (request === sequence) error.value = e instanceof ApiError ? e.message : '删除失败，请重试。'
  } finally { busy.value = false }
}
</script>

<template>
  <div class="shipment-files">
    <small v-if="loading">加载中…</small>
    <span
      v-else-if="!files.length && !error"
      class="muted"
    >未上传</span>
    <div
      v-for="file in files"
      :key="file.id"
      class="shipment-file-row"
    >
      <button
        type="button"
        class="shipment-file-link"
        :disabled="busy"
        :title="file.fileName"
        @click="open(file)"
      >
        {{ file.fileName }}
      </button>
      <button
        v-if="editable && scope === 'today-shipments' && kind === 'CARTON_LABEL'"
        type="button"
        class="shipment-file-delete"
        :disabled="busy || loading"
        :aria-label="`删除外箱标签 ${file.fileName}`"
        @click="remove(file)"
      >
        删除
      </button>
    </div>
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
.shipment-file-row{display:flex;align-items:center;gap:6px;min-width:0}.shipment-file-row .shipment-file-link{flex:1;min-width:0}.shipment-file-row .shipment-file-delete{flex:none;padding:4px;min-height:32px;border:0;background:transparent;color:var(--danger,#c33);font-size:12px;cursor:pointer}.shipment-file-delete:hover:not(:disabled){text-decoration:underline}.shipment-file-delete:disabled{opacity:.5;cursor:default}
</style>
