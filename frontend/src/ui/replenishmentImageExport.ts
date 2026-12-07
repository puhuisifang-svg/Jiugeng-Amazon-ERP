import type { PlanItem, ReplenishmentPlan } from '@/api/replenishment'
import { catalogApi } from '@/api/catalog'

export function replenishmentImagePages(plan: ReplenishmentPlan, needed = false): PlanItem[][] {
  const rows = plan.details.items.filter(i => !needed || Number(i.quantity) > 0)
  return Array.from({ length: Math.ceil(rows.length / 3) }, (_, i) => rows.slice(i * 3, i * 3 + 3))
}
export function replenishmentImageCells(item: PlanItem): string[] {
  return [item.product.name, String(item.quantity), item.cartons == null || item.cartons === '' ? '—' : String(item.cartons), item.product.labelCode || '—', item.remark || '—']
}
function wrap(ctx: CanvasRenderingContext2D, text: string, width: number): string[] {
  return text.replace(/\r\n?/g, '\n').split('\n').flatMap(paragraph => {
    const lines: string[] = []; let current = ''
    for (const char of paragraph) { if (current && ctx.measureText(current + char).width > width) { lines.push(current); current = '' } current += char }
    lines.push(current); return lines
  })
}
async function loadImage(item: PlanItem, signal: AbortSignal) {
  const p = item.product
  if (!p.imageId && !p.imageUrl) return null
  const controller = new AbortController(), abort = () => controller.abort()
  signal.addEventListener('abort', abort, { once: true })
  const timer = setTimeout(abort, 12000)
  try {
    signal.throwIfAborted()
    const blob = p.imageId ? await catalogApi.imageBlob(p.imageId, 'original', controller.signal) : await catalogApi.externalImageBlob(p.imageUrl!, 'original', controller.signal)
    const url = URL.createObjectURL(blob)
    try { const image = new Image(); image.src = url; await image.decode(); return image } finally { URL.revokeObjectURL(url) }
  } finally { clearTimeout(timer); signal.removeEventListener('abort', abort) }
}
export async function renderReplenishmentImage(plan: ReplenishmentPlan, rows: PlanItem[], page: number, totalPages: number, signal: AbortSignal) {
  if (!rows.length || rows.length > 3) throw Error('每张图片需包含 1–3 项商品')
  await document.fonts.ready
  signal.throwIfAborted()
  const canvas = document.createElement('canvas'), ctx = canvas.getContext('2d')
  if (!ctx) throw Error('浏览器无法生成图片')
  const labelWidth = 230, columnWidth = 430, width = labelWidth + columnWidth * rows.length
  const font = '"Microsoft YaHei", "PingFang SC", sans-serif'
  ctx.font = `bold 30px ${font}`
  const title = wrap(ctx, plan.details.name, width - labelWidth - 32)
  ctx.font = `bold 26px ${font}`
  const cells = rows.map(item => replenishmentImageCells(item).map(text => wrap(ctx, text, columnWidth - 32)))
  const heights = Array.from({ length: 5 }, (_, r) => Math.max(54, ...cells.map(c => c[r]!.length * 34 + 20)))
  const headingHeight = Math.max(72, title.length * 40 + 20), imageHeight = 430, footerHeight = 52
  canvas.width = width; canvas.height = headingHeight + imageHeight + heights.reduce((a, b) => a + b, 0) + footerHeight
  ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, width, canvas.height)
  const center = (lines: string[], x: number, y: number, w: number, h: number, lineHeight = 34) => {
    ctx.textAlign = 'center'; ctx.textBaseline = 'middle'
    lines.forEach((text, i) => ctx.fillText(text, x + w / 2, y + (h - lines.length * lineHeight) / 2 + (i + .5) * lineHeight))
  }
  ctx.fillStyle = '#ef1111'; ctx.font = `bold 30px ${font}`
  center(['备货计划'], 0, 0, labelWidth, headingHeight); center(title, labelWidth, 0, width - labelWidth, headingHeight, 40)
  let y = headingHeight
  const rowHeights = [imageHeight, ...heights], labels = ['产品图片', '产品名称', '备货数量', '箱数', '标签编码', '备注']
  const boundaries = [y]
  rowHeights.forEach((h, r) => {
    ctx.fillStyle = '#ffff00'; ctx.fillRect(0, y, labelWidth, h); ctx.fillStyle = '#111'; ctx.font = `bold 28px ${font}`
    center([labels[r]!], 0, y, labelWidth, h)
    if (r > 0) cells.forEach((cell, col) => { ctx.font = `bold 26px ${font}`; ctx.fillStyle = r === 1 ? '#111' : '#ed1414'; center(cell[r - 1]!, labelWidth + col * columnWidth, y, columnWidth, h) })
    y += h; boundaries.push(y)
  })
  const warnings: string[] = []
  for (let col = 0; col < rows.length; col++) {
    signal.throwIfAborted()
    let img: HTMLImageElement | null = null, failed = false
    try { img = await loadImage(rows[col]!, signal) } catch { signal.throwIfAborted(); failed = true; warnings.push(rows[col]!.product.name) }
    const x = labelWidth + col * columnWidth
    if (img) {
      const scale = Math.min((columnWidth - 20) / img.naturalWidth, (imageHeight - 20) / img.naturalHeight)
      const w = img.naturalWidth * scale, h = img.naturalHeight * scale
      ctx.drawImage(img, x + (columnWidth - w) / 2, headingHeight + (imageHeight - h) / 2, w, h)
    } else { ctx.fillStyle = '#64748b'; ctx.font = `24px ${font}`; center([failed ? '图片加载失败' : '暂无图片'], x, headingHeight, columnWidth, imageHeight) }
  }
  ctx.strokeStyle = '#111'; ctx.lineWidth = 2
  for (const row of [0, ...boundaries]) { ctx.beginPath(); ctx.moveTo(0, row + 1); ctx.lineTo(width, row + 1); ctx.stroke() }
  for (const x of [0, ...Array.from({ length: rows.length + 1 }, (_, i) => labelWidth + i * columnWidth)]) { ctx.beginPath(); ctx.moveTo(Math.min(width - 1, x + 1), x > labelWidth ? headingHeight : 0); ctx.lineTo(Math.min(width - 1, x + 1), y); ctx.stroke() }
  ctx.fillStyle = '#64748b'; ctx.font = `20px ${font}`
  center([`计划日期：${plan.details.planDate}    第 ${page} / ${totalPages} 张`], 0, y, width, footerHeight)
  signal.throwIfAborted()
  const blob = await new Promise<Blob>((resolve, reject) => canvas.toBlob(b => b ? resolve(b) : reject(Error('图片生成失败')), 'image/png'))
  canvas.width = 0; canvas.height = 0
  return { blob, warnings }
}
export function downloadPlanBlob(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob), a = document.createElement('a')
  a.href = url; a.download = name.replace(/[\\/:*?"<>|]/g, '-'); a.click(); setTimeout(() => URL.revokeObjectURL(url), 1000)
}
