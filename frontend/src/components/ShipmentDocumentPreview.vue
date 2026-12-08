<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import AccessDialog from './AccessDialog.vue'

const props = defineProps<{ fileName: string; loadBlob: (signal: AbortSignal) => Promise<Blob> }>()
const emit = defineEmits<{ close: [] }>()
const loading = ref(false), error = ref(''), printError = ref(''), url = ref(''), source = ref(''), ready = ref(false)
const frame = ref<HTMLIFrameElement>()
const extension = computed(() => props.fileName.split('.').pop()?.toLowerCase())
const supported = computed(() => ['pdf', 'png', 'jpg', 'jpeg', 'txt'].includes(extension.value ?? ''))
let sequence = 0, controller: AbortController | undefined
function escapeHtml(text: string) { return text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!) }
function release() { if (url.value) URL.revokeObjectURL(url.value); url.value = ''; source.value = ''; ready.value = false }
async function load() {
  const current = ++sequence
  controller?.abort(); controller = new AbortController(); release()
  loading.value = true; error.value = ''; printError.value = ''
  try {
    const blob = await props.loadBlob(controller.signal)
    if (current !== sequence) return
    // The download endpoint returns an attachment. Only allow known inert formats inline.
    const type = ({ pdf: 'application/pdf', png: 'image/png', jpg: 'image/jpeg', jpeg: 'image/jpeg', txt: 'text/plain;charset=utf-8' } as Record<string, string>)[extension.value ?? ''] ?? 'application/octet-stream'
    url.value = URL.createObjectURL(blob.slice(0, blob.size, type))
    if (extension.value === 'txt') {
      const text = await blob.text()
      if (current !== sequence) return
      source.value = `<html><head><meta charset="utf-8"><style>pre{white-space:pre-wrap;overflow-wrap:anywhere;font:14px/1.6 monospace}</style></head><body><pre>${escapeHtml(text)}</pre></body></html>`
    } else if (['png', 'jpg', 'jpeg'].includes(extension.value ?? '')) {
      source.value = `<html><head><style>html,body{margin:0;height:100%}body{display:flex;align-items:center;justify-content:center}img{max-width:100%;max-height:100%;object-fit:contain}@media print{body{display:block;height:auto}img{max-width:100%;height:auto}}</style></head><body><img src="${url.value}" alt=""></body></html>`
    }
  } catch (e) { if (current === sequence) error.value = e instanceof Error ? e.message : '文件加载失败，请重试。' }
  finally { if (current === sequence) loading.value = false }
}
function print() {
  if (!ready.value || !supported.value) return
  printError.value = ''
  try {
    if (!frame.value?.contentWindow) throw new Error('not ready')
    frame.value.contentWindow.focus(); frame.value.contentWindow.print()
  } catch { printError.value = '浏览器未能打开打印窗口，请用下方“新窗口打开”后打印。' }
}
watch(() => [props.fileName, props.loadBlob], () => void load(), { immediate: true })
onBeforeUnmount(() => { sequence++; controller?.abort(); release() })
</script>
<template>
  <Teleport to="#app">
    <AccessDialog
      :title="fileName"
      dialog-class="shipment-document-preview"
      @close="emit('close')"
    >
      <p
        v-if="loading"
        class="document-state"
        role="status"
      >
        正在打开文件…
      </p>
      <div
        v-else-if="error"
        class="document-state"
        role="alert"
      >
        <p>{{ error }}</p><button
          type="button"
          @click="load"
        >
          重新加载
        </button>
      </div>
      <iframe
        v-else-if="url && supported"
        ref="frame"
        :title="fileName"
        :src="source ? undefined : url"
        :srcdoc="source || undefined"
        @load="ready = true"
      />
      <p
        v-else
        class="document-state"
      >
        {{ extension === 'zpl' ? '这是标签打印机指令文件，请下载后使用标签打印软件打印。' : '此格式需下载后使用对应软件打开、打印。' }}
      </p>
      <template #footer>
        <span
          v-if="printError"
          class="document-error"
          role="alert"
        >{{ printError }}</span>
        <a
          v-if="url && supported && !error"
          :href="url"
          target="_blank"
          rel="noopener"
        >新窗口打开</a>
        <a
          v-if="url && !error"
          :href="url"
          :download="fileName"
        >下载原文件</a>
        <button
          type="button"
          @click="emit('close')"
        >
          关闭
        </button>
        <button
          v-if="supported"
          type="button"
          class="primary-button"
          :disabled="!ready || loading || !!error"
          @click="print"
        >
          打印
        </button>
      </template>
    </AccessDialog>
  </Teleport>
</template>
<style>
.access-dialog.shipment-document-preview{width:min(1000px,calc(100vw - 24px));height:min(780px,calc(100dvh - 24px))}
.shipment-document-preview>header h2{overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.shipment-document-preview>.access-dialog-body{display:flex;flex:1;min-height:0;padding:0}
.shipment-document-preview iframe{width:100%;height:100%;flex:1;border:0;background:#f6f8fb}
.shipment-document-preview .document-state{margin:auto;padding:24px;text-align:center;color:var(--muted);font-size:13px}
.shipment-document-preview footer a{color:var(--accent);font-size:13px;text-decoration:underline;padding:6px}
.shipment-document-preview .document-error{color:#b42318;font-size:12px;margin-right:auto}
</style>
