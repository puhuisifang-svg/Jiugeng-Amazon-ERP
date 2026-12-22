<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch, type Ref } from 'vue'
import JSZip from 'jszip'
import { labelContentBounds } from '@/utils/labelContentBounds'
import PdfPagePreview from '@/components/PdfPagePreview.vue'
import PdfTextLayer from '@/components/PdfTextLayer.vue'
import PdfContinuousDocument from '@/components/PdfContinuousDocument.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import { normalizePdfImage, MAX_PDF_IMAGE_TOTAL, MAX_PDF_IMAGE_PIXELS } from '@/utils/pdfImageInput'
import { drawPdfText } from '@/utils/pdfTextLayout'
import { vSingleSelect } from '@/directives/singleSelect'
import { DEFAULT_MARGIN_MM, downloadPdf, ensurePrintable, visiblePageBox, imagesToPdf, loadPdf, MAX_PDF_BYTES, MM, overlayPdf, pageGroups, splitPdf, squareLabels, type PdfImage, type PdfOverlay } from '@/utils/pdfTools'

type Tab = 'split' | 'images' | 'edit' | 'fba'
type ImageItem = PdfImage & { id: number; name: string; url: string; pixels: number; sourceSize: number }
type Layer = { id: number; page: number; kind: 'text' | 'image' | 'highlight' | 'rectangle'; x: number; y: number; width: number; height: number; text: string; color: string; fontSize: number; filled?: boolean; url?: string; image?: PdfImage & { aspect: number } }
const tabs: { id: Tab; title: string; description: string }[] = [
  { id: 'split', title: '拆分PDF', description: '按范围拆分，或提取指定页面' },
  { id: 'images', title: '图片转PDF', description: '支持JPG、PNG，多张图片按顺序合并' },
  { id: 'edit', title: '编辑PDF文件', description: '添加文字、图片、矩形及高亮标注' },
  { id: 'fba', title: 'FBA外箱标转换', description: '完整等比缩放，输出100 × 100毫米标签' },
]
const tab = ref<Tab>('split'), fileInput = ref<HTMLInputElement>(), overlayInput = ref<HTMLInputElement>()
// Each tool owns its files, output and working settings for the lifetime of this page.
function createTabState() {
  return {
    source: shallowRef<Uint8Array>(), result: shallowRef<Uint8Array>(), name: ref(''), pageCount: ref(0), page: ref(0),
    message: ref(''), error: ref(''), ranges: ref(''), splitMode: ref('merge'),
    fitContent: ref(false), margin: ref(DEFAULT_MARGIN_MM), imageMargin: ref(DEFAULT_MARGIN_MM), paper: ref<'a4' | 'square' | 'original'>('original'), landscape: ref(false),
    pageSizes: ref<{ width: number; height: number }[]>([]), images: ref<ImageItem[]>([]), layers: ref<Layer[]>([]), selectedId: ref<number>(), dimensions: ref({ width: 595, height: 842 }),
  }
}
const states = { split: createTabState(), images: createTabState(), edit: createTabState(), fba: createTabState() }
function activeRef<T>(select: (state: ReturnType<typeof createTabState>) => Ref<T>) {
  return computed({ get: () => select(states[tab.value]).value, set: (value: T) => { select(states[tab.value]).value = value } })
}
const source = activeRef(s => s.source), result = activeRef(s => s.result), name = activeRef(s => s.name), pageCount = activeRef(s => s.pageCount), page = activeRef(s => s.page)
const settingsCollapsed = ref(false)
const busy = ref(false), message = activeRef(s => s.message), error = activeRef(s => s.error), ranges = activeRef(s => s.ranges), splitMode = activeRef(s => s.splitMode)
const fitContent = activeRef(s => s.fitContent)
const margin = activeRef(s => s.margin), imageMargin = activeRef(s => s.imageMargin), paper = activeRef(s => s.paper), landscape = activeRef(s => s.landscape)
const images = activeRef<ImageItem[]>(s => s.images), layers = activeRef<Layer[]>(s => s.layers), selectedId = activeRef(s => s.selectedId), dimensions = activeRef(s => s.dimensions)
const pageSizes = activeRef(s => s.pageSizes)
const fbaPageSizes = computed(() => result.value ? Array.from({ length: pageCount.value }, () => ({ width: 100 * MM, height: 100 * MM })) : pageSizes.value)
const extraction = computed(() => tab.value === 'split' && splitMode.value === 'merge')
const selectedPages = computed(() => { try { return [...new Set(pageGroups(ranges.value, pageCount.value).flat())].sort((a,b) => a-b) } catch { return [] } })
const splitSummary = computed(() => {
  if (!source.value) return { groups: [] as number[][], error: '', pages: 0, duplicates: 0 }
  try {
    let groups = splitMode.value === 'each' ? Array.from({ length: pageCount.value }, (_, i) => [i]) : pageGroups(ranges.value, pageCount.value)
    const all = groups.flat(), unique = new Set(all)
    if (splitMode.value === 'merge') groups = [[...unique].sort((a, b) => a - b)]
    return { groups, error: '', pages: unique.size, duplicates: all.length - unique.size }
  } catch (error) { return { groups: [] as number[][], error: error instanceof Error ? error.message : '页码范围无效', pages: 0, duplicates: 0 } }
})
const thumbnailPages = computed(() => Array.from({ length: pageCount.value }, (_, i) => i))
function togglePage(index: number) {
  const pages = new Set(selectedPages.value)
  if (pages.has(index)) pages.delete(index); else pages.add(index)
  ranges.value = [...pages].sort((a,b) => a-b).map(i => i+1).join(',')
}
const stage = ref<HTMLElement>()
let sequence = 0
const selected = computed(() => layers.value.find(l => l.id === selectedId.value))
const visibleLayers = computed(() => layers.value.filter(l => l.page === page.value))
const copyTargetPage = ref(1)
watch([page, pageCount, source], () => {
  copyTargetPage.value = page.value + 1 < pageCount.value ? page.value + 1 : Math.max(0, page.value - 1)
}, { flush: 'sync' })
const preview = computed(() => result.value || source.value)
const title = computed(() => tabs.find(t => t.id === tab.value)!)
const baseName = computed(() => tab.value === 'images'
  ? (images.value[0]?.name.replace(/\.[^.]+$/, '') || '图片')
  : (name.value.replace(/\.pdf$/i, '') || '文件'))
const outputName = computed(() => tab.value === 'images' ? `${baseName.value}.pdf` : name.value)
const canExport = computed(() => !busy.value && (tab.value === 'images' ? images.value.length > 0 : !!source.value))
const outputLabel = computed(() => extraction.value ? '合并所选页面并下载' : ({ split: '拆分并下载', images: '生成PDF', edit: '保存并下载', fba: '转换并下载' })[tab.value])
function resetResult() { result.value = undefined; message.value = ''; error.value = '' }
for (const state of Object.values(states)) {
  watch([state.fitContent, state.margin, state.imageMargin, state.paper, state.landscape, state.ranges, state.splitMode], () => {
    state.result.value = undefined; state.message.value = ''; state.error.value = ''
  }, { flush: 'sync' })
}
watch([tab, page], () => { endDrag?.() }, { flush: 'sync' })
async function run(action: () => Promise<void>) {
  if (busy.value) return
  busy.value = true; error.value = ''; message.value = ''
  try { await action() } catch (e) { error.value = e instanceof RangeError ? '文件处理超出浏览器可用内存，请减少页数或图片后重试；当前内容已保留' : e instanceof Error ? e.message : '处理失败，当前内容已保留，请重试' }
  finally { busy.value = false }
}
function chooseFile() { fileInput.value?.click() }
async function acceptFiles(files: File[]) {
  await run(async () => {
    if (!files.length) return
    if (tab.value === 'images') {
      if (images.value.length + files.length > 50 || files.reduce((n, f) => n + f.size, 0) + images.value.reduce((n, i) => n + i.sourceSize, 0) > MAX_PDF_IMAGE_TOTAL) throw new Error('最多50张图片，合计不超过100 MB')
      const pending: ImageItem[] = []
      try {
        let bytes = images.value.reduce((sum, image) => sum + image.bytes.length, 0)
        let pixels = images.value.reduce((sum, image) => sum + image.pixels, 0)
        for (const file of files) {
          const image = await normalizePdfImage(file)
          pending.push({ ...image, id: ++sequence, name: file.name })
          bytes += image.bytes.length; pixels += image.pixels
          if (bytes > MAX_PDF_IMAGE_TOTAL) throw new Error('转换后的图片合计超过 100 MB，请减少图片或降低分辨率')
          if (pixels > MAX_PDF_IMAGE_PIXELS) throw new Error('图片累计超过 1 亿像素，请分批转换以避免浏览器内存不足')
        }
      }
      catch (e) { pending.forEach(i => URL.revokeObjectURL(i.url)); throw e }
      resetResult(); images.value.push(...pending)
    } else {
      const file = files[0]!
      if (files.length !== 1 || !/\.pdf$/i.test(file.name) || file.size > MAX_PDF_BYTES) throw new Error('每次请选择一个PDF文件，最大50 MB')
      const bytes = new Uint8Array(await file.arrayBuffer()), doc = await loadPdf(bytes)
      ensurePrintable(doc)
      const sizes = doc.getPages().map(p => {
        const box = visiblePageBox(p), rotated = Math.abs(p.getRotation().angle % 180) === 90
        return { width: rotated ? box.height : box.width, height: rotated ? box.width : box.height }
      })
      resetResult()
      source.value = bytes; pageCount.value = doc.getPageCount(); page.value = 0; name.value = file.name
      pageSizes.value = sizes
      ranges.value = `1-${pageCount.value}`; clearLayers()
      if (tab.value === 'fba') result.value = await convertLabels(bytes)
    }
  })
}
function fileChange(event: Event) { const input = event.target as HTMLInputElement; void acceptFiles(Array.from(input.files || [])); input.value = '' }
function drop(event: DragEvent) { if (!busy.value) void acceptFiles(Array.from(event.dataTransfer?.files || [])) }
function moveImage(index: number, delta: number) { const next = index + delta; if (next < 0 || next >= images.value.length) return; const [item] = images.value.splice(index, 1); images.value.splice(next, 0, item!); resetResult() }
function removeImage(index: number) { URL.revokeObjectURL(images.value[index]!.url); images.value.splice(index, 1); resetResult() }
function clearLayers() { layers.value.forEach(l => { if (l.url) URL.revokeObjectURL(l.url) }); layers.value = []; selectedId.value = undefined }
function addLayer(kind: Layer['kind']) {
  resetResult()
  const layer: Layer = { id: ++sequence, page: page.value, kind, x: .1, y: .1, width: .35, height: .09, text: '请输入文字', color: kind === 'highlight' ? '#facc15' : kind === 'rectangle' ? '#ffffff' : '#111827', filled: true, fontSize: 16 }
  layers.value.push(layer); selectedId.value = layer.id
  return layer
}
// Width and height are fractions of *different* page axes. Refit on cross-page copy.
function fitImage(layer: Layer, width: number, maxHeight = 1 - layer.y) {
  const size = pageSizes.value[layer.page]!
  const ratio = size.width / size.height / layer.image!.aspect
  layer.width = Math.min(width, 1 - layer.x, maxHeight / ratio)
  layer.height = layer.width * ratio
}
function resizeImage(layer: Layer, event: Event) {
  fitImage(layer, (event.target as HTMLInputElement).valueAsNumber)
}
async function addOverlay(event: Event) {
  const input = event.target as HTMLInputElement, file = input.files?.[0]; input.value = ''
  if (!file) return
  await run(async () => {
    const image = await normalizePdfImage(file, false)
    const layer = addLayer('image')
    layer.url = image.url
    layer.image = { bytes: image.bytes, format: image.format, aspect: image.aspect }
    fitImage(layer, layer.width, .8)
  })
}
function deleteSelectedLayer(event: KeyboardEvent) {
  if (tab.value !== 'edit' || busy.value || event.isComposing || event.ctrlKey || event.metaKey || event.altKey || !['Delete', 'Backspace'].includes(event.key) || !selected.value || selected.value.page !== page.value) return
  const target = event.target
  if (target instanceof Element && target.closest('input, textarea, select, [contenteditable]:not([contenteditable="false"])')) return
  event.preventDefault(); event.stopPropagation(); removeLayer()
}
function removeLayer() { if (busy.value) return; endDrag?.(); const l = selected.value; if (l?.url) URL.revokeObjectURL(l.url); layers.value = layers.value.filter(i => i.id !== selectedId.value); selectedId.value = undefined; resetResult() }
function layerName(layer: Layer) { return layer.kind === 'text' ? layer.text || '空文字' : ({ image: '图片', highlight: '高亮', rectangle: '矩形' })[layer.kind] }
function reorderLayer(delta: number) {
  if (busy.value || !selected.value) return
  const current = visibleLayers.value.indexOf(selected.value), target = visibleLayers.value[current + delta]
  if (!target) return
  const from = layers.value.indexOf(selected.value), to = layers.value.indexOf(target)
  ;[layers.value[from], layers.value[to]] = [layers.value[to]!, layers.value[from]!]
  resetResult()
}
async function duplicateLayer(targetPage = page.value) {
  if (busy.value || !selected.value || selected.value.page !== page.value || !Number.isInteger(targetPage) || targetPage < 0 || targetPage >= pageCount.value) return
  const original = selected.value
  let copiedId: number | undefined
  await run(async () => {
    const url = original.url ? URL.createObjectURL(await (await fetch(original.url)).blob()) : undefined
    const copy: Layer = { ...original, id: ++sequence, page: targetPage }
    if (url) copy.url = url
    if (copy.image && targetPage !== original.page) fitImage(copy, original.width)
    if (targetPage === original.page) layers.value.splice(layers.value.indexOf(original) + 1, 0, copy)
    else layers.value.push(copy)
    copiedId = copy.id; resetResult()
  })
  // Navigate after the busy lock has cleared, so the continuous document can scroll to the copy.
  if (copiedId !== undefined) {
    page.value = targetPage; selectedId.value = copiedId
    if (targetPage !== original.page) message.value = `已复制到第 ${targetPage + 1} 页，可继续编辑`
  }
}
function nudgeLayer(event: KeyboardEvent, layer: Layer) {
  if (busy.value || !['ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown'].includes(event.key)) return
  event.preventDefault(); page.value = layer.page; selectedId.value = layer.id
  const size = pageSizes.value[layer.page] || dimensions.value
  const step = event.shiftKey ? 10 : 1
  layer.x = Math.max(0, Math.min(1 - (layer.kind === 'text' ? 0 : layer.width), layer.x + (event.key === 'ArrowRight' ? step : event.key === 'ArrowLeft' ? -step : 0) / size.width))
  layer.y = Math.max(0, Math.min(1 - (layer.kind === 'text' ? 0 : layer.height), layer.y + (event.key === 'ArrowDown' ? step : event.key === 'ArrowUp' ? -step : 0) / size.height))
  resetResult()
}
function layerStyle(l: Layer, width: number, size: { width: number; height: number }) {
  return { left: `${l.x * 100}%`, top: `${l.y * 100}%`, width: l.kind === 'text' ? undefined : `${l.width * 100}%`, height: l.kind === 'text' ? undefined : `${l.height * 100}%`, fontSize: `${l.fontSize * width / size.width}px`, color: l.color, background: l.kind === 'highlight' ? `${l.color}66` : l.kind === 'rectangle' && l.filled ? l.color : undefined, borderColor: l.kind === 'rectangle' ? l.color : undefined, borderWidth: l.kind === 'rectangle' ? `${width / size.width}px` : undefined }
}
let endDrag: (() => void) | undefined
function drag(event: PointerEvent, layer: Layer) {
  if (busy.value || event.button !== 0) return
  event.preventDefault(); selectedId.value = layer.id; (event.currentTarget as HTMLElement).focus({ preventScroll: true }); resetResult(); endDrag?.()
  const rect = (event.currentTarget as HTMLElement).closest('.pdf-stage')!.getBoundingClientRect(), target = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const startX = event.clientX, startY = event.clientY, x = layer.x, y = layer.y
  const move = (e: PointerEvent) => { layer.x = Math.max(0, Math.min(1 - target.width / rect.width, x + (e.clientX - startX) / rect.width)); layer.y = Math.max(0, Math.min(1 - target.height / rect.height, y + (e.clientY - startY) / rect.height)) }
  const end = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', end); window.removeEventListener('pointercancel', end); endDrag = undefined }
  endDrag = end; window.addEventListener('pointermove', move); window.addEventListener('pointerup', end); window.addEventListener('pointercancel', end)
}
type Corner = 'nw' | 'ne' | 'sw' | 'se'
const resizeCorners: { corner: Corner; label: string }[] = [{ corner: 'nw', label: '左上' }, { corner: 'ne', label: '右上' }, { corner: 'sw', label: '左下' }, { corner: 'se', label: '右下' }]
function resizeLayer(event: PointerEvent, layer: Layer, corner: Corner) {
  if (busy.value || event.button !== 0 ) return
  event.preventDefault(); endDrag?.(); selectedId.value = layer.id; resetResult()
  const rect = (event.currentTarget as HTMLElement).closest('.pdf-stage')!.getBoundingClientRect()
  if (!rect.width || !rect.height) return
  const startX = event.clientX, startY = event.clientY
  const left = layer.x, top = layer.y, right = left + layer.width, bottom = top + layer.height
  const move = (e: PointerEvent) => {
    const dx = (e.clientX - startX) / rect.width, dy = (e.clientY - startY) / rect.height
    const x = corner.includes('w') ? Math.max(0, Math.min(right - .02, left + dx)) : left
    const y = corner.includes('n') ? Math.max(0, Math.min(bottom - .02, top + dy)) : top
    const r = corner.includes('e') ? Math.min(1, Math.max(left + .02, right + dx)) : right
    const b = corner.includes('s') ? Math.min(1, Math.max(top + .02, bottom + dy)) : bottom
    Object.assign(layer, { x, y, width: r - x, height: b - y })
  }
  const end = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', end); window.removeEventListener('pointercancel', end); endDrag = undefined }
  endDrag = end; window.addEventListener('pointermove', move); window.addEventListener('pointerup', end); window.addEventListener('pointercancel', end)
}
async function renderLayers() {
  if (layers.value.some(l => l.kind === 'text' && (!Number.isFinite(l.fontSize) || l.fontSize < 6 || l.fontSize > 120))) throw new Error('字号应为6～120pt')
  await document.fonts?.ready
  const output: PdfOverlay[] = []
  for (const pageIndex of new Set(layers.value.map(l => l.page))) {
    const { width: w, height: h } = pageSizes.value[pageIndex]!
    const scale = Math.min(3, 4000 / Math.max(w, h))
    const canvas = document.createElement('canvas'); canvas.width = Math.ceil(w * scale); canvas.height = Math.ceil(h * scale)
    try {
      const ctx = canvas.getContext('2d')
      if (!ctx) throw new Error('浏览器无法绘制标注，请关闭其他大文件后重试')
      ctx.scale(canvas.width / w, canvas.height / h)
      let rasterDrawn = false
      const flushRaster = async () => {
        if (!rasterDrawn) return
        const blob = await new Promise<Blob>((resolve, reject) => canvas.toBlob(b => b ? resolve(b) : reject(new Error('标注导出失败，请减少单页标注后重试')), 'image/png'))
        output.push({ page: pageIndex, png: new Uint8Array(await blob.arrayBuffer()) })
        ctx.clearRect(0, 0, w, h)
        rasterDrawn = false
      }
      for (const l of layers.value.filter(i => i.page === pageIndex)) {
        if (l.kind === 'image') {
          if (!l.image) throw new Error('图片图层缺失，请重新添加图片')
          await flushRaster()
          output.push({ page: pageIndex, image: l.image, placement: { x: l.x, y: l.y, width: l.width, height: l.height } })
          continue
        }
        if (l.kind === 'rectangle') {
          await flushRaster()
          output.push({ page: pageIndex, rectangle: { x: l.x, y: l.y, width: l.width, height: l.height, color: l.color, filled: l.filled !== false } })
          continue
        }
        ctx.save(); ctx.fillStyle = l.color; ctx.strokeStyle = l.color
        if (l.kind === 'text') {
          drawPdfText(ctx, l, l.x * w, l.y * h)
        } else if (l.kind === 'highlight') { ctx.globalAlpha = .4; ctx.fillRect(l.x * w, l.y * h, l.width * w, l.height * h) }
        ctx.restore()
        rasterDrawn = true
      }
      await flushRaster()
    } finally { canvas.width = 0; canvas.height = 0 }
  }
  return output
}
async function convertLabels(bytes: Uint8Array) {
  const bounds = fitContent.value ? await labelContentBounds(bytes) : undefined
  return squareLabels(bytes, margin.value, bounds)
}
async function exportFile() {
  await run(async () => {
    if (tab.value === 'split') {
      if (splitSummary.value.error) throw new Error(splitSummary.value.error)
      const groups = splitSummary.value.groups
      const outputs = await splitPdf(source.value!, groups)
      if (outputs.length === 1) downloadPdf(outputs[0]!, outputName.value)
      else {
        const zip = new JSZip()
        outputs.forEach((bytes, i) => zip.file(`${baseName.value}-${String(i + 1).padStart(3, '0')}.pdf`, bytes))
        downloadPdf(await zip.generateAsync({ type: 'uint8array' }), `${baseName.value}.zip`, 'application/zip')
      }
      message.value = `已生成${outputs.length}个PDF，下载已开始`
    } else if (tab.value === 'images') {
      result.value = await imagesToPdf(images.value, paper.value, landscape.value, imageMargin.value); page.value = 0
      downloadPdf(result.value, outputName.value); message.value = `已生成${images.value.length}页PDF，下载已开始`
    } else if (tab.value === 'edit') {
      const bytes = await overlayPdf(source.value!, await renderLayers())
      downloadPdf(bytes, outputName.value); message.value = '编辑结果已生成，下载已开始'
    } else {
      result.value = await convertLabels(source.value!)
      downloadPdf(result.value, outputName.value); message.value = '转换完成。打印请选择100×100毫米纸张、实际大小（100%）'
    }
  })
}
function paste(event: ClipboardEvent) {
  if (tab.value !== 'images' || busy.value || ['INPUT', 'TEXTAREA'].includes((event.target as HTMLElement)?.tagName)) return
  const files = Array.from(event.clipboardData?.files || []).filter(f => f.type.startsWith('image/'))
  if (files.length) { event.preventDefault(); void acceptFiles(files) }
}
onMounted(() => { window.addEventListener('paste', paste); if (typeof window.matchMedia === 'function') settingsCollapsed.value = window.matchMedia('(max-width:850px)').matches })
onBeforeUnmount(() => { endDrag?.(); window.removeEventListener('paste', paste); for (const state of Object.values(states)) { state.images.value.forEach(i => URL.revokeObjectURL(i.url)); state.layers.value.forEach(l => { if (l.url) URL.revokeObjectURL(l.url) }) } })
</script>
<template>
  <section
    class="pdf-tools"
    @keydown="deleteSelectedLayer"
  >
    <div class="pdf-command-bar">
      <nav
        class="pdf-tabs"
        aria-label="PDF工具"
      >
        <button
          v-for="item in tabs"
          :key="item.id"
          type="button"
          :class="{ active: tab === item.id }"
          :aria-current="tab === item.id ? 'page' : undefined"
          :disabled="busy"
          @click="tab = item.id"
        >
          {{ item.title }}
        </button>
        <span>文件仅在当前浏览器处理</span>
      </nav>
      <div class="pdf-actions">
        <div><strong>{{ title.title }}</strong><span>{{ title.description }}</span></div>
        <button
          type="button"
          class="primary"
          :disabled="!canExport"
          @click="exportFile"
        >
          {{ busy ? '正在处理…' : outputLabel }}
        </button>
      </div>
    </div>
    <p
      v-if="error"
      role="alert"
      class="pdf-error"
    >
      <span>{{ error }}</span><button
        type="button"
        aria-label="关闭错误提示"
        @click="error = ''"
      >
        ×
      </button>
    </p>
    <SuccessToast :message="message" />
    <input
      :key="tab"
      ref="fileInput"
      class="hidden-input"
      type="file"
      :accept="tab === 'images' ? 'image/jpeg,image/png,.jpg,.jpeg,.png' : 'application/pdf,.pdf'"
      :multiple="tab === 'images'"
      @change="fileChange"
    >
    <input
      ref="overlayInput"
      class="hidden-input"
      type="file"
      accept="image/jpeg,image/png"
      @change="addOverlay"
    >
    <button
      class="pdf-settings-toggle secondary"
      type="button"
      :aria-expanded="!settingsCollapsed"
      aria-controls="pdf-tool-settings"
      @click="settingsCollapsed = !settingsCollapsed"
    >
      {{ settingsCollapsed ? '展开文件与工具设置' : '收起设置，查看预览' }}
    </button>
    <div
      class="pdf-workspace"
      :class="{ 'settings-collapsed': settingsCollapsed, 'editor-workspace': tab === 'edit' && source }"
    >
      <aside
        id="pdf-tool-settings"
        class="pdf-settings"
      >
        <button
          class="pdf-upload"
          :class="{ 'has-file': tab === 'images' ? images.length > 0 : !!source }"
          type="button"
          :disabled="busy"
          @click="chooseFile"
          @dragover.prevent
          @drop.prevent="drop"
        >
          <b class="upload-icon">＋</b><strong>{{ tab === 'images' ? '添加图片' : source ? '更换PDF文件' : '选择PDF文件' }}</strong>
          <span>{{ tab === 'images' ? 'JPG / PNG · 支持拖入、粘贴' : '拖入PDF · 最大50 MB / 500页' }}</span>
        </button>
        <div
          v-if="source && tab !== 'images'"
          class="pdf-file-info"
        >
          <strong :title="name">{{ name }}</strong><span>共{{ pageCount }}页</span>
        </div>
        <template v-if="tab === 'split'">
          <label>拆分方式<select
            v-model="splitMode"
            v-single-select
            :disabled="busy"
          ><option value="merge">提取页面，合为一个PDF</option><option value="ranges">按范围拆分为多个PDF</option><option value="each">每页拆分为一个PDF</option></select></label>
          <label v-if="splitMode !== 'each'">页面范围<input
            v-model="ranges"
            :disabled="busy"
            placeholder="例如：1-3,5,7-9"
            :aria-invalid="!!splitSummary.error"
            aria-describedby="pdf-split-summary"
          ></label>
          <p class="pdf-hint">
            页码从1开始，逗号分隔不同范围。多个文件将打包为ZIP下载。
          </p>
          <div
            v-if="source"
            id="pdf-split-summary"
            class="pdf-split-summary"
            aria-live="polite"
          >
            <span
              v-if="splitSummary.error"
              class="pdf-range-error"
            >{{ splitSummary.error }}</span>
            <template v-else>
              <strong>已选 {{ splitSummary.pages }} 页 · 生成 {{ splitSummary.groups.length }} 个文件</strong>
              <span v-if="splitSummary.duplicates">{{ splitMode === 'merge' ? '重叠页码已去重，按原文档顺序合并' : `范围重叠，将重复输出 ${splitSummary.duplicates} 页内容` }}</span>
              <span>{{ splitSummary.groups.length > 1 ? `${baseName}.zip` : outputName }}</span>
            </template>
          </div>
        </template>
        <template v-if="tab === 'images'">
          <label>纸张<select
            v-model="paper"
            v-single-select
            :disabled="busy"
          ><option value="a4">A4</option><option value="square">100 × 100毫米</option><option value="original">跟随图片尺寸（保留原图像素）</option></select></label>
          <label v-if="paper === 'a4'">方向<select
            v-model="landscape"
            v-single-select
            :disabled="busy"
          ><option :value="false">纵向</option><option :value="true">横向</option></select></label>
          <label>边距（毫米）<input
            v-model.number="imageMargin"
            type="number"
            min="0"
            max="20"
            :disabled="busy"
          ></label>
          <p class="pdf-hint">
            每张图片一页，可调整顺序。保留原图像素，不做有损重压缩；跟随尺寸按96 DPI换算纸张大小，不降低分辨率。条码请按实际大小打印，避免二次缩放。最多50张，每张20 MB；原文件与转换后各不超过100 MB，累计不超过1亿像素。
          </p>
          <button
            v-if="result"
            class="secondary"
            :disabled="busy"
            @click="result = undefined"
          >
            返回图片排序
          </button>
        </template>
        <template v-if="tab === 'fba'">
          <div class="pdf-spec">
            <strong>100 × 100 <small>mm</small></strong><span>正方形标签 · 保留矢量条码</span>
          </div>
          <label>适配方式<select
            v-model="fitContent"
            v-single-select
            :disabled="busy"
          ><option :value="true">自动去除空白边缘</option><option :value="false">保留完整页面</option></select></label>
          <label>打印边距（毫米）<input
            v-model.number="margin"
            type="number"
            min="0"
            max="10"
            :disabled="busy"
          ></label>
          <button
            type="button"
            class="secondary"
            :disabled="!source || busy"
            @click="run(async () => { result = await convertLabels(source!) })"
          >
            预览转换效果
          </button>
          <p class="pdf-hint">
            {{ fitContent ? '自动去白边会改变标签大小，请逐页核对条码及四周留白。' : '保留原页和条码留白，按比例适配。若大纸张上的标签过小，可选自动去白边。' }}
            0 毫米表示不额外加边。请按实际大小（100%）试印并扫码，确认无裁切后再批量打印。
          </p>
        </template>
        <template v-if="tab === 'edit'">
          <p class="pdf-hint">
            拖动内容调整位置，拖动矩形四角调整大小。图片按原像素等比嵌入。请勿遮挡条码及四周留白，打印前先试扫。
          </p>
          <div
            v-if="visibleLayers.length"
            class="pdf-layer-panel"
          >
            <strong>第 {{ page + 1 }} 页图层 · {{ visibleLayers.length }} <small>上方在前</small></strong>
            <ol
              class="pdf-layer-list"
              aria-label="当前页图层"
            >
              <li
                v-for="layer in [...visibleLayers].reverse()"
                :key="layer.id"
              >
                <button
                  type="button"
                  :disabled="busy"
                  :aria-pressed="selectedId === layer.id"
                  :title="layerName(layer)"
                  @click="selectedId = layer.id"
                  @keydown="nudgeLayer($event, layer)"
                >
                  {{ layerName(layer) }}
                </button>
              </li>
            </ol>
            <div
              v-if="selected && selected.page === page"
              class="pdf-layer-controls"
            >
              <button
                type="button"
                :disabled="busy"
                title="在当前页复制"
                @click="duplicateLayer()"
              >
                复制
              </button>
              <button
                type="button"
                :disabled="busy || visibleLayers.indexOf(selected) === visibleLayers.length - 1"
                @click="reorderLayer(1)"
              >
                上移一层
              </button>
              <button
                type="button"
                :disabled="busy || visibleLayers.indexOf(selected) === 0"
                @click="reorderLayer(-1)"
              >
                下移一层
              </button>
            </div>
            <div
              v-if="selected && selected.page === page && pageCount > 1"
              class="pdf-layer-copy-target"
            >
              <label>复制到<select
                v-model.number="copyTargetPage"
                v-single-select
                aria-label="复制目标页"
                :disabled="busy"
              ><option
                v-for="index in thumbnailPages"
                :key="index"
                :value="index"
                :disabled="index === page"
              >第 {{ index + 1 }} 页{{ index === page ? '（当前页）' : '' }}</option></select></label>
              <button
                type="button"
                class="secondary"
                :disabled="busy || copyTargetPage === page"
                @click="duplicateLayer(copyTargetPage)"
              >
                复制到该页
              </button>
            </div>
            <small>方向键微调 1pt，Shift＋方向键 10pt</small>
          </div>
          <fieldset
            v-if="selected && selected.page === page"
            :disabled="busy"
            class="layer-settings"
          >
            <legend>选中内容</legend>
            <label v-if="selected.kind === 'text'">文字<textarea
              v-model="selected.text"
              rows="3"
              maxlength="2000"
            /></label>
            <label v-if="selected.kind === 'text'">字号（pt）<input
              v-model.number="selected.fontSize"
              type="number"
              min="6"
              max="120"
            ></label>
            <label v-if="selected.kind !== 'image'">颜色<input
              v-model="selected.color"
              type="color"
            ></label>
            <label v-if="selected.kind === 'rectangle'">样式<select
              v-model="selected.filled"
              v-single-select
            ><option :value="true">实心填充</option><option :value="false">空心边框</option></select></label>
            <label v-if="selected.kind === 'image'">图片大小（等比缩放）<input
              :value="selected.width"
              type="range"
              :min="Math.min(.02, selected.width)"
              :max="Math.min(1 - selected.x, (1 - selected.y) * selected.width / selected.height)"
              step="any"
              @input="resizeImage(selected, $event)"
            ></label>
            <template v-else-if="selected.kind !== 'text'">
              <label>宽度<input
                v-model.number="selected.width"
                type="range"
                min="0.02"
                :max="1-selected.x"
                step="0.01"
              ></label>
              <label>高度<input
                v-model.number="selected.height"
                type="range"
                min="0.02"
                :max="1-selected.y"
                step="0.01"
              ></label>
            </template>
            <button
              type="button"
              class="pdf-danger"
              @click="removeLayer"
            >
              移除选中内容
            </button>
          </fieldset>
          <p
            v-if="layers.length"
            class="pdf-hint"
          >
            已添加{{ layers.length }}项内容，滚动或点击缩略图继续编辑。
          </p>
        </template>
      </aside>
      <main class="pdf-content">
        <template v-if="tab === 'images' && !result">
          <div
            v-if="images.length"
            class="pdf-image-grid"
          >
            <article
              v-for="(item, index) in images"
              :key="item.id"
              class="pdf-image-card"
            >
              <img
                :src="item.url"
                :alt="item.name"
                loading="lazy"
                decoding="async"
              ><p :title="item.name">
                {{ index + 1 }}. {{ item.name }}
              </p>
              <div>
                <button
                  :disabled="index === 0 || busy"
                  @click="moveImage(index, -1)"
                >
                  前移
                </button><button
                  :disabled="index === images.length - 1 || busy"
                  @click="moveImage(index, 1)"
                >
                  后移
                </button><button
                  class="pdf-danger"
                  :disabled="busy"
                  @click="removeImage(index)"
                >
                  移除
                </button>
              </div>
            </article>
          </div>
          <button
            v-else
            class="pdf-empty"
            :disabled="busy"
            @click="chooseFile"
            @dragover.prevent
            @drop.prevent="drop"
          >
            <b>JPG / PNG → PDF</b><span>点击选择或拖入图片，也可直接粘贴截图</span>
          </button>
        </template>
        <template v-else-if="source && extraction">
          <div class="pdf-pagebar">
            <strong>已选 {{ selectedPages.length }} / {{ pageCount }} 页</strong>
            <button
              :disabled="busy"
              @click="ranges = `1-${pageCount}`"
            >
              全选
            </button>
            <button
              :disabled="busy"
              @click="ranges = ''"
            >
              清空
            </button>
            <span>点击页面选择，按原文档顺序合并</span>
          </div>
          <div class="pdf-thumbnail-grid">
            <div
              v-for="index in thumbnailPages"
              :key="index"
              role="button"
              :tabindex="busy ? -1 : 0"
              class="pdf-thumbnail"
              :class="{ checked: selectedPages.includes(index) }"
              :aria-pressed="selectedPages.includes(index)"
              :aria-label="`选择第${index+1}页`"
              :aria-disabled="busy"
              @click="!busy && togglePage(index)"
              @keydown.enter.self.prevent="!busy && togglePage(index)"
              @keydown.space.self.prevent="!busy && togglePage(index)"
            >
              <PdfPagePreview
                :bytes="source"
                :page="index"
                :size="pageSizes[index]"
                thumbnail
              />
              <span class="page-caption">
                <span
                  class="page-check"
                  aria-hidden="true"
                >
                  <svg
                    v-if="selectedPages.includes(index)"
                    viewBox="0 0 16 16"
                    width="16"
                    height="16"
                    fill="none"
                    stroke="currentColor"
                    stroke-width="2.2"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  ><path d="m3 8 3.3 3.3L13 4.7" /></svg>
                </span>
                第 {{ index + 1 }} 页
              </span>
            </div>
          </div>
        </template>
        <PdfContinuousDocument
          v-else-if="tab === 'edit' && source"
          v-model:page="page"
          :bytes="source"
          :sizes="pageSizes"
          :busy="busy"
        >
          <template #tools>
            <div class="pdf-edit-actions">
              <button
                :disabled="!source || busy"
                @click="addLayer('text')"
              >
                ＋文字
              </button><button
                :disabled="!source || busy"
                @click="overlayInput?.click()"
              >
                ＋图片
              </button>
              <button
                :disabled="!source || busy"
                @click="addLayer('highlight')"
              >
                高亮标注
              </button><button
                :disabled="!source || busy"
                @click="addLayer('rectangle')"
              >
                矩形框
              </button>
              <button
                type="button"
                class="pdf-danger"
                :disabled="busy || !selected || selected.page !== page"
                @click="removeLayer"
              >
                删除选中
              </button>
            </div>
          </template>
          <template #default="{ page: index, size, width }">
            <div
              v-for="layer in layers.filter(item => item.page === index)"
              :key="layer.id"
              class="pdf-layer"
              :class="[layer.kind, { selected: page === index && selectedId === layer.id }]"
              :style="layerStyle(layer, width, size)"
              role="button"
              tabindex="0"
              :aria-label="`选择${layer.kind === 'text' ? layer.text : '标注'}`"
              @pointerdown="drag($event, layer)"
              @keydown="nudgeLayer($event, layer)"
              @keydown.enter="selectedId = layer.id"
            >
              <img
                v-if="layer.kind === 'image'"
                :src="layer.url"
                alt="新增图片"
                draggable="false"
              ><PdfTextLayer
                v-if="layer.kind === 'text'"
                :layer="layer"
                :scale="width / size.width"
              />
              <template v-if="layer.kind === 'rectangle' && page === index && selectedId === layer.id">
                <span
                  v-for="handle in resizeCorners"
                  :key="handle.corner"
                  class="pdf-resize-handle"
                  :class="handle.corner"
                  :aria-label="`${handle.label}缩放手柄`"
                  :title="`拖动${handle.label}调整大小`"
                  @pointerdown.stop="resizeLayer($event, layer, handle.corner)"
                />
              </template>
            </div>
          </template>
        </PdfContinuousDocument>
        <PdfContinuousDocument
          v-else-if="tab === 'fba' && preview"
          v-model:page="page"
          :bytes="preview"
          :sizes="fbaPageSizes"
          :busy="busy"
          readonly
        >
          <template #tools>
            <span class="pdf-hint">{{ result ? '转换后 · 100 × 100 mm' : '原文件' }} · 共 {{ pageCount }} 页</span>
          </template>
        </PdfContinuousDocument>
        <template v-else-if="preview">
          <div class="pdf-pagebar">
            <button
              :disabled="page === 0 || busy"
              @click="page--"
            >
              上一页
            </button>
            <label>第<input
              v-model.number="page"
              type="hidden"
            ><select
              v-model.number="page"
              v-single-select
              :disabled="busy"
              aria-label="预览页码"
            ><option
              v-for="(_, i) in (tab === 'images' ? images.length : pageCount)"
              :key="i"
              :value="i"
            >{{ i + 1 }}</option></select>页 / {{ tab === 'images' ? images.length : pageCount }}页</label>
            <button
              :disabled="page >= (tab === 'images' ? images.length : pageCount)-1 || busy"
              @click="page++"
            >
              下一页
            </button>
            <span>{{ (dimensions.width/MM).toFixed(1) }} × {{ (dimensions.height/MM).toFixed(1) }} mm{{ tab === 'fba' ? result ? ' · 转换后' : ' · 原文件' : '' }}</span>
          </div>
          <div class="pdf-paper-area">
            <div
              ref="stage"
              class="pdf-stage"
              :class="{ square: tab === 'fba' && result }"
            >
              <PdfPagePreview
                :bytes="preview"
                :page="page"
                @dimensions="dimensions = $event"
              />
            </div>
          </div>
        </template>
        <button
          v-else
          class="pdf-empty"
          :disabled="busy"
          @click="chooseFile"
          @dragover.prevent
          @drop.prevent="drop"
        >
          <b>{{ tab === 'fba' ? 'FBA → 100 × 100 mm' : 'PDF' }}</b><span>选择或拖入PDF，查看页面预览</span><small>文件不会上传到服务器，关闭页面后不保留</small>
        </button>
      </main>
    </div>
  </section>
</template>
<style scoped>
.pdf-content:has(.pdf-thumbnail-grid) { container-type:inline-size; }
.pdf-thumbnail-grid { display:grid; grid-template-columns:repeat(6,minmax(0,1fr)); gap:10px; padding:10px; max-height:max(240px,calc(100dvh - 310px)); overflow:auto; align-items:stretch; }
@container (min-width:1320px) { .pdf-thumbnail-grid { grid-template-columns:repeat(8,minmax(0,1fr)); } }
@container (max-width:919px) { .pdf-thumbnail-grid { grid-template-columns:repeat(4,minmax(0,1fr)); } }
@container (max-width:579px) { .pdf-thumbnail-grid { grid-template-columns:repeat(2,minmax(0,1fr)); gap:8px; padding:8px; } }
.pdf-tools .pdf-thumbnail { cursor:pointer; position:relative; display:flex; flex-direction:column; align-items:center; gap:8px; min-width:0; padding:10px 9px 8px; border:1px solid #d8e0eb; border-radius:8px; background:white; color:#526078; font-variant-numeric:tabular-nums; }
.pdf-tools .pdf-thumbnail.checked { border-color:#279164; background:#f3fbf7; color:#166340; box-shadow:inset 0 0 0 1px #279164; }
.pdf-tools .pdf-thumbnail:hover { border-color:#23825c; }
.pdf-tools .pdf-thumbnail:focus-visible { outline:2px solid var(--accent); outline-offset:2px; }
.pdf-thumbnail :deep(.pdf-preview) { margin-block:auto; }
.pdf-thumbnail :deep(canvas) { pointer-events:none; }
.page-check { display:grid; place-items:center; flex:none; width:20px; height:20px; box-sizing:border-box; border:1px solid #99a9bf; border-radius:5px; background:white; }
.page-check svg { display:block; }
.checked .page-check { background:#198455; border-color:#198455; color:white; }
.page-caption { display:flex; align-items:center; justify-content:center; gap:7px; min-height:24px; font-weight:600; }
.pdf-tools { display:flex; flex-direction:column; gap:8px; color:#26364d; font-size:13px; }
.pdf-tabs { display:flex; align-items:center; gap:16px; padding:0 10px; background:#fff; border:1px solid #e4e9f0; border-radius:8px; flex-wrap:wrap; }
.pdf-tabs button { border:0; border-bottom:2px solid transparent; border-radius:0; background:none; color:#64748b; min-height:var(--ui-control-height,32px); padding:0 2px; font-size:13px; }
.pdf-tabs button.active { color:#2874d7; border-bottom-color:#2874d7; font-weight:600; }
.pdf-tabs>span { margin-left:auto; color:#8491a3; font-size:12px; }
.pdf-actions { display:flex; justify-content:space-between; align-items:center; gap:12px; padding:4px 10px; background:white; border:1px solid #e4e9f0; border-radius:8px; }
.pdf-actions>div { display:flex; gap:14px; align-items:center; flex-wrap:wrap; }.pdf-actions span { color:#7c889a; }
.pdf-tools button { cursor:pointer; }.pdf-tools button:disabled { cursor:not-allowed; opacity:.5; }
.pdf-tools .primary { background:#2878df; border:1px solid #2878df; color:white; min-height:var(--ui-control-height,32px); border-radius:6px; padding:0 18px; font-weight:600; white-space:nowrap; }
.pdf-workspace { display:grid; grid-template-columns:240px minmax(0,1fr); gap:6px; align-items:start; }
.pdf-settings { display:flex; flex-direction:column; gap:8px; padding:8px; background:#fff; border:1px solid #e4e9f0; border-radius:8px; }
.pdf-settings label { display:flex; flex-direction:column; gap:4px; font-size:13px; color:#526078; }
.pdf-settings input:not([type=range]):not([type=color]), .pdf-settings textarea { width:100%; min-width:0; min-height:var(--ui-control-height,32px); box-sizing:border-box; border:1px solid #dce3ec; border-radius:6px; padding:5px 8px; font-size:13px; color:#26364d; background:white; }
.pdf-settings textarea { resize:vertical; }.pdf-settings input[type=color] { width:100%; height:34px; border:1px solid #dce3ec; border-radius:6px; background:#fff; }
.pdf-upload { display:flex; flex-direction:column; gap:8px; align-items:center; justify-content:center; min-height:80px; background:#f7faff; border:1px dashed #afc7e8; border-radius:8px; color:#2874d7; }
.pdf-upload span { font-size:12px; color:#78889d; }.upload-icon { font-size:25px; font-weight:400; }
.pdf-file-info { display:flex; flex-direction:column; gap:6px; padding-bottom:6px; border-bottom:1px solid #edf0f5; }.pdf-file-info strong { overflow-wrap:anywhere; font-weight:500; }.pdf-file-info span { color:#8a96a6; }
.pdf-hint { margin:0; line-height:1.7; font-size:12px; color:#7d8a9e; }
.pdf-spec { display:flex; flex-direction:column; gap:8px; padding:8px; text-align:center; border-radius:8px; background:#eff6ff; }.pdf-spec strong { font-size:18px; color:#2874d7; }.pdf-spec small { font-size:13px; }.pdf-spec span { color:#6a7d96; font-size:12px; }
.pdf-content { min-width:0; border:1px solid #e1e7ef; background:#eef2f7; border-radius:8px; overflow:hidden; }
.pdf-empty { display:flex; width:100%; min-height:280px; align-items:center; justify-content:center; gap:8px; flex-direction:column; border:0; background:transparent; color:#8795a9; }
.pdf-empty b { color:#a3b7d3; font-size:28px; font-weight:500; }.pdf-empty small { color:#97a3b3; }
.pdf-pagebar { display:flex; flex-wrap:wrap; align-items:center; gap:8px; padding:4px 8px; background:white; border-bottom:1px solid #dfe6ef; }
.pdf-pagebar label { display:flex; align-items:center; gap:6px; white-space:nowrap; }.pdf-pagebar :deep(.single-select-trigger) { width:62px; min-height:30px; }.pdf-pagebar>span { margin-left:auto; color:#8190a2; font-size:12px; }
.pdf-pagebar button, .pdf-edit-actions button, .secondary, .pdf-image-card button, .layer-settings button { background:white; border:1px solid #d9e2ee; border-radius:5px; color:#47729f; padding:6px 10px; font-size:12px; min-height:32px; }
.pdf-paper-area { overflow:auto; max-height:calc(100vh - 255px); min-height:280px; padding:12px; }.pdf-stage { max-width:620px; width:100%; margin:auto; position:relative; overflow:hidden; }.pdf-stage.square { max-width:560px; }
.pdf-edit-actions { display:flex; flex-wrap:wrap; gap:4px; }
.layer-settings { display:flex; flex-direction:column; gap:8px; margin:0; padding:8px; border:1px solid #e0e7f0; border-radius:6px; min-width:0; }.layer-settings legend { color:#697e99; font-size:12px; padding:0 4px; }
.pdf-layer { position:absolute; cursor:move; touch-action:none; box-sizing:border-box; line-height:1.3; font-family:"PingFang SC","Microsoft YaHei",sans-serif; user-select:none; }.pdf-resize-handle { position:absolute; width:24px; height:24px; touch-action:none; z-index:2; }
.pdf-resize-handle::after { content:''; position:absolute; inset:8px; background:#fff; border:1px solid #2580ed; box-sizing:border-box; }
.pdf-resize-handle.nw { left:-12px; top:-12px; cursor:nwse-resize; }.pdf-resize-handle.ne { right:-12px; top:-12px; cursor:nesw-resize; }.pdf-resize-handle.sw { left:-12px; bottom:-12px; cursor:nesw-resize; }.pdf-resize-handle.se { right:-12px; bottom:-12px; cursor:nwse-resize; }
.pdf-layer.text { white-space:pre; }.pdf-layer.selected { outline:1px dashed #2580ed; outline-offset:3px; }.pdf-layer.rectangle { border:1px solid; }.pdf-layer img { display:block; width:100%; height:100%; pointer-events:none; }
.pdf-image-grid { display:grid; grid-template-columns:repeat(auto-fill,minmax(180px,1fr)); gap:8px; padding:8px; max-height:calc(100vh - 220px); overflow:auto; }.pdf-image-card { padding:10px; border:1px solid #e2e8f0; border-radius:8px; background:#fff; min-width:0; }.pdf-image-card img { width:100%; height:170px; object-fit:contain; background:#f8fafc; }.pdf-image-card p { overflow:hidden; text-overflow:ellipsis; white-space:nowrap; font-size:12px; }.pdf-image-card>div { display:flex; gap:5px; }.pdf-tools .pdf-danger { color:#dc5454; }
.pdf-error,.pdf-success { margin:0; padding:9px 14px; border-radius:6px; line-height:1.5; }.pdf-error { color:#bb3939; background:#fff1f1; }.pdf-success { color:#218056; background:#edf9f2; }.hidden-input { display:none; }
.pdf-command-bar { position:sticky; top:var(--ui-sticky-top,0px); z-index:5; display:grid; gap:6px; background:var(--surface,#f5f7fa); }
.pdf-upload.has-file { min-height:var(--ui-control-height,32px); flex-direction:row; gap:6px; padding:4px 8px; }
.pdf-upload.has-file span,.pdf-upload.has-file .upload-icon { display:none; }
.pdf-pagebar { position:sticky; top:0; z-index:2; }
.pdf-settings-toggle { display:none; }
.pdf-split-summary { display:grid; gap:4px; padding:6px 8px; background:#f3f7fc; border-radius:4px; font-size:12px; overflow-wrap:anywhere; }
.pdf-range-error { color:#b42318; }
.pdf-layer-panel { display:grid; gap:6px; border-top:1px solid var(--line); padding-top:8px; }
.pdf-layer-panel strong { font-size:12px; display:flex; justify-content:space-between; }.pdf-layer-panel small { color:var(--muted); font-size:11px; font-weight:400; }
.pdf-layer-list { list-style:none; margin:0; padding:0; max-height:160px; overflow:auto; display:grid; gap:3px; }
.pdf-layer-list button { width:100%; min-height:28px; text-align:left; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; border:1px solid var(--line); background:white; color:var(--ink); border-radius:4px; padding:3px 6px; }
.pdf-layer-list button[aria-pressed=true] { background:#edf5ff; border-color:#91b8ec; color:var(--accent); }
.pdf-layer-controls { display:flex; flex-wrap:wrap; gap:4px; }.pdf-layer-controls button { min-height:28px; padding:3px 6px; font-size:12px; background:white; border:1px solid var(--line); color:var(--accent); border-radius:4px; }
.pdf-layer-copy-target { display:flex; align-items:end; gap:6px; }
.pdf-layer-copy-target label { flex:1; min-width:0; }
.pdf-layer-copy-target button { flex:none; padding:4px 8px; }
.pdf-layer-copy-target :deep(.single-select-trigger) { width:100%; min-width:0; }
.pdf-error { display:flex; align-items:start; gap:8px; }.pdf-error span { flex:1; }.pdf-error button { border:0; background:none; color:inherit; }
@media(min-width:851px) { .pdf-settings { position:sticky; top:calc(var(--ui-sticky-top,0px) + 84px); max-height:calc(100dvh - 220px); overflow:auto; } }
@media(max-width:850px) { .pdf-settings-toggle { display:block; text-align:left; }.settings-collapsed .pdf-settings { display:none; }.pdf-workspace { grid-template-columns:1fr; }.pdf-settings { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); }.pdf-tabs { gap:14px; }.pdf-tabs>span { display:none; }.pdf-paper-area { max-height:65dvh; }.pdf-empty { min-height:300px; } }
@media(max-width:480px) { .pdf-settings { grid-template-columns:1fr; }.pdf-actions span { display:none; }.pdf-paper-area { padding:12px; } }
.editor-workspace { grid-template-columns:minmax(0,1fr) 224px; }
.editor-workspace>.pdf-settings { grid-column:2; grid-row:1; }
.editor-workspace>.pdf-content { grid-column:1; grid-row:1; }
@media(max-width:850px) {
  .editor-workspace { grid-template-columns:1fr; }
  .editor-workspace>.pdf-settings { grid-column:1; grid-row:auto; }
  .editor-workspace>.pdf-content { grid-column:1; grid-row:auto; }
}
</style>
