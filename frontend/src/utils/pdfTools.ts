import { PDFDocument, PDFName, type PDFPage, type PDFImage, degrees, PrintScaling, EncryptedPDFError, rgb, pushGraphicsState, popGraphicsState, concatTransformationMatrix } from 'pdf-lib'

export const MM = 72 / 25.4
export const DEFAULT_MARGIN_MM = 0
export const MAX_PDF_BYTES = 50 * 1024 * 1024
export async function loadPdf(bytes: Uint8Array) {
  if (!bytes.length) throw new Error('PDF文件为空，请重新选择文件')
  if (bytes.length > MAX_PDF_BYTES) throw new Error('PDF超过50 MB，请分批处理或压缩后重试')
  let doc: PDFDocument
  try { doc = await PDFDocument.load(bytes) }
  catch (error) {
    if (error instanceof Error && error.message === new EncryptedPDFError().message) throw new Error('PDF有密码保护，请先解锁并另存为普通PDF后处理', { cause: error })
    throw new Error('PDF无法读取，文件可能已损坏或不是有效PDF；请更换文件', { cause: error })
  }
  if (!doc.getPageCount() || doc.getPageCount() > 500) throw new Error('支持1～500页的PDF')
  return doc
}
export function ensurePrintable(doc: PDFDocument) {
  // pdf-lib's getForm() removes XFA. Check first so an XFA-only label cannot be silently lost.
  if (doc.catalog.AcroForm()?.has(PDFName.of('XFA')) || doc.getForm().getFields().length) throw new Error('此文件包含交互表单或签名，请先另存为普通PDF后处理')
}
function saveForPrint(doc: PDFDocument) {
  doc.catalog.getOrCreateViewerPreferences().setPrintScaling(PrintScaling.None)
  return doc.save()
}

// Match the visible area used by PDF.js, including offset or oversized crop boxes.
export function visiblePageBox(page: PDFPage) {
  const media = page.getMediaBox(), crop = page.getCropBox()
  const x = Math.max(media.x, crop.x), y = Math.max(media.y, crop.y)
  const width = Math.min(media.x + media.width, crop.x + crop.width) - x
  const height = Math.min(media.y + media.height, crop.y + crop.height) - y
  if (width > 0 && height > 0) return { x, y, width, height }
  if (media.width > 0 && media.height > 0) return media
  throw new Error('页面尺寸异常，请先检查原 PDF，以免导出时裁切内容')
}
export function pageGroups(input: string, total: number): number[][] {
  if (!input.trim()) throw new Error('请输入页码，例如1-3,5,7-9')
  return input.replaceAll('，', ',').split(',').map(part => {
    const match = /^\s*(\d+)\s*(?:-\s*(\d+)\s*)?$/.exec(part)
    if (!match) throw new Error('页码格式不正确，请使用1-3,5这样的格式')
    const start = Number(match[1]), end = Number(match[2] || match[1])
    if (start < 1 || end < start || end > total) throw new Error(`页码必须在1～${total}内，且起始页不能大于结束页`)
    return Array.from({ length: end - start + 1 }, (_, i) => start - 1 + i)
  })
}
export async function splitPdf(bytes: Uint8Array, groups: number[][]) {
  const source = await loadPdf(bytes)
  ensurePrintable(source)
  if (!groups.length || groups.some(group => !group.length || group.some(i => !Number.isInteger(i) || i < 0 || i >= source.getPageCount()))) throw new Error('请选择有效的页面范围')
  const results: Uint8Array[] = []
  for (const group of groups) {
    const out = await PDFDocument.create()
    for (const page of await out.copyPages(source, group)) out.addPage(page)
    results.push(await saveForPrint(out))
  }
  return results
}
export type LabelCrop = { x: number; y: number; width: number; height: number }
export async function squareLabels(bytes: Uint8Array, marginMm = DEFAULT_MARGIN_MM, crops?: (LabelCrop | undefined)[]) {
  if (!Number.isFinite(marginMm) || marginMm < 0 || marginMm > 10) throw new Error('边距应为0～10毫米')
  const source = await loadPdf(bytes)
  ensurePrintable(source)
  const out = await PDFDocument.create(), side = 100 * MM, usable = side - 2 * marginMm * MM
  for (const [index, page] of source.getPages().entries()) {
    if (page.node.Annots()?.size()) throw new Error('标签包含批注，请先另存为普通PDF，以免遗漏批注内容')
    const target = out.addPage([side, side])
    if (!page.node.Contents()) continue
    const original = visiblePageBox(page), candidate = crops?.[index]
    let box = original
    if (candidate && Object.values(candidate).every(Number.isFinite) && candidate.width > 0 && candidate.height > 0) {
      const x = Math.max(original.x, candidate.x), y = Math.max(original.y, candidate.y)
      const width = Math.min(original.x + original.width, candidate.x + candidate.width) - x
      const height = Math.min(original.y + original.height, candidate.y + candidate.height) - y
      // Leave normal full-page labels unchanged; only fit significantly empty margins.
      if (width > 0 && height > 0 && Math.max(original.width, original.height) / Math.max(width, height) > 1.05) box = { x, y, width, height }
    }
    const rotation = ((page.getRotation().angle % 360) + 360) % 360
    const swapped = rotation === 90 || rotation === 270
    const width = swapped ? box.height : box.width, height = swapped ? box.width : box.height
    const scale = Math.min(usable / width, usable / height)
    const embedded = await out.embedPage(page, { left: box.x, bottom: box.y, right: box.x + box.width, top: box.y + box.height })
    const x = (side - width * scale) / 2, y = (side - height * scale) / 2
    const dx = rotation === 180 || rotation === 270 ? width * scale : 0
    const dy = rotation === 90 || rotation === 180 ? height * scale : 0
    target.drawPage(embedded, { x: x + dx, y: y + dy, width: box.width * scale, height: box.height * scale, rotate: degrees(-rotation) })
  }
  return saveForPrint(out)
}
export type PdfImage = { bytes: Uint8Array; format: 'png' | 'jpg' }
function embedOriginal(doc: PDFDocument, image: PdfImage) {
  return image.format === 'png' ? doc.embedPng(image.bytes) : doc.embedJpg(image.bytes)
}
export async function imagesToPdf(images: PdfImage[], size: 'a4' | 'square' | 'original', landscape: boolean, marginMm = DEFAULT_MARGIN_MM) {
  if (!images.length) throw new Error('请先添加图片')
  if (!Number.isFinite(marginMm) || marginMm < 0 || marginMm > 20) throw new Error('边距应为0～20毫米')
  const doc = await PDFDocument.create()
  for (const image of images) {
    const embedded = await embedOriginal(doc, image)
    let w = size === 'square' ? 100 * MM : 210 * MM, h = size === 'square' ? 100 * MM : 297 * MM
    if (size === 'original') { w = embedded.width * .75 + marginMm * MM * 2; h = embedded.height * .75 + marginMm * MM * 2 }
    else if (landscape) [w, h] = [h, w]
    const scale = Math.min((w - marginMm * MM * 2) / embedded.width, (h - marginMm * MM * 2) / embedded.height)
    const width = embedded.width * scale, height = embedded.height * scale
    doc.addPage([w, h]).drawImage(embedded, { x: (w - width) / 2, y: (h - height) / 2, width, height })
  }
  return saveForPrint(doc)
}
// Transparent layers use display coordinates (top-left, including page rotation).
// Keep original PDF objects and annotations intact; never rasterize the source page.
type Placement = { x: number; y: number; width: number; height: number }
export type PdfOverlay = { page: number; png: Uint8Array }
  | { page: number; image: PdfImage; placement: Placement }
  | { page: number; rectangle: Placement & { color: string; filled: boolean } }
export async function overlayPdf(bytes: Uint8Array, layers: PdfOverlay[]) {
  const doc = await loadPdf(bytes)
  ensurePrintable(doc)
  const embeddedImages = new Map<Uint8Array, PDFImage>()
  for (const layer of layers) {
    const page = doc.getPage(layer.page), box = visiblePageBox(page)
    const r = ((page.getRotation().angle % 360) + 360) % 360
    const swapped = r === 90 || r === 270
    const x = box.x + (r === 90 || r === 180 ? box.width : 0), y = box.y + (r === 180 || r === 270 ? box.height : 0)
    const width = swapped ? box.height : box.width, height = swapped ? box.width : box.height
    if ('image' in layer) {
      let image = embeddedImages.get(layer.image.bytes)
      if (!image) {
        image = await embedOriginal(doc, layer.image)
        embeddedImages.set(layer.image.bytes, image)
      }
      const p = layer.placement, angle = r * Math.PI / 180
      page.pushOperators(pushGraphicsState(), concatTransformationMatrix(Math.cos(angle), Math.sin(angle), -Math.sin(angle), Math.cos(angle), x, y))
      page.drawImage(image, { x: p.x * width, y: (1 - p.y - p.height) * height, width: p.width * width, height: p.height * height })
      page.pushOperators(popGraphicsState())
      continue
    }
    if ('rectangle' in layer) {
      const rect = layer.rectangle
      if (!/^#[\da-f]{6}$/i.test(rect.color)) throw new Error('矩形颜色无效，请重新选择颜色')
      const color = rgb(parseInt(rect.color.slice(1, 3), 16) / 255, parseInt(rect.color.slice(3, 5), 16) / 255, parseInt(rect.color.slice(5, 7), 16) / 255)
      const angle = r * Math.PI / 180, inset = rect.filled ? 0 : .5
      // Draw rectangles as vector paths: transparent PNG edges can introduce dark fringes.
      // Use the same display-to-page transform as raster overlays, including rotated crop boxes.
      page.pushOperators(pushGraphicsState(), concatTransformationMatrix(Math.cos(angle), Math.sin(angle), -Math.sin(angle), Math.cos(angle), x, y))
      page.drawRectangle({ x: rect.x * width + inset, y: (1 - rect.y - rect.height) * height + inset,
        width: Math.max(0, rect.width * width - 2 * inset), height: Math.max(0, rect.height * height - 2 * inset),
        ...(rect.filled ? { color, borderWidth: 0 } : { borderColor: color, borderWidth: 1 }) })
      page.pushOperators(popGraphicsState())
      continue
    }
    const image = await doc.embedPng(layer.png)
    page.drawImage(image, { x, y, width, height, rotate: degrees(r) })
  }
  return saveForPrint(doc)
}
export function downloadPdf(bytes: Uint8Array, name: string, mime = 'application/pdf') {
  const url = URL.createObjectURL(new Blob([new Uint8Array(bytes)], { type: mime }))
  const a = document.createElement('a'); a.href = url; a.download = name; a.click()
  setTimeout(() => URL.revokeObjectURL(url), 60000)
}
