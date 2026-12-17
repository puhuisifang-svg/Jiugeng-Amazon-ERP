import { domainApi } from '@/api/domain'
import { catalogApi } from '@/api/catalog'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { shipmentImageNotes } from './shipmentImageNotes'
import { nameRuns } from '@/utils/productName'
import { shipmentUnit, shipmentQuantitySummary } from './shipmentUnits'

type Shipment = TodayShipment | PendingShipment
export type ShipmentImageTitle = '今日发货' | '待发货' | '往日未发' | '已发货'
type ImageSlot = { item: Shipment; x: number; y: number; size: number }
type ExportRun = { text: string; color: string; font: string; x: number; width: number }
export function wrapShipmentName(context: Pick<CanvasRenderingContext2D, 'measureText' | 'font'>, item: Shipment, width: number): ExportRun[][] {
  const runs = nameRuns(item.productName, item.namePresentation?.styles, item.namePresentation?.highlighted)
    .map(run => ({ text: run.text, color: run.color === 'RED' ? '#c62828' : '#172033', font: `${run.bold ? 'bold' : 'normal'} 26px sans-serif` }))
  const lines: ExportRun[][] = [[]]; let x = 0
  for (const run of runs) {
    context.font = run.font
    for (const character of run.text) {
      if (character === '\n') { lines.push([]); x = 0; continue }
      let line = lines[lines.length - 1]!
      let last = line.at(-1)
      let same = last?.font === run.font && last?.color === run.color
      let measured = context.measureText((same ? last!.text : '') + character).width
      if (x > 0 && x + measured - (same ? last!.width : 0) > width) {
        lines.push([]); line = lines[lines.length - 1]!; x = 0; last = undefined; same = false; measured = context.measureText(character).width
      }
      if (same && last) { x += measured - last.width; last.text += character; last.width = measured }
      else { line.push({ text: character, font: run.font, color: run.color, x, width: measured }); x += measured }
    }
  }
  return lines
}

export function wrapExportText(context: Pick<CanvasRenderingContext2D, 'measureText'>, text: string, width: number): string[] {
  const lines: string[] = []
  for (const paragraph of text.split('\n')) {
    let line = ''
    for (const character of paragraph) {
      if (line && context.measureText(line + character).width > width) { lines.push(line); line = '' }
      line += character
    }
    lines.push(line)
  }
  return lines
}
async function productImage(productRequest: ReturnType<typeof domainApi.product>, variantId: string): Promise<HTMLImageElement | undefined> {
  let url = ''; let owned = false
  try {
    const product = await productRequest
    const variant = product.variants.find(v => v.id === variantId)
    if (!variant) return undefined
    if (variant.imageAssetId) { url = URL.createObjectURL(await catalogApi.imageBlob(variant.imageAssetId, 'original')); owned = true }
    else url = variant.imageUrl ?? ''
    if (!url) return undefined
    return await new Promise<HTMLImageElement | undefined>(resolve => {
      const image = new Image(); image.crossOrigin = 'anonymous'; image.referrerPolicy = 'no-referrer'
      const timer = window.setTimeout(() => { image.src = ''; resolve(undefined) }, 10000)
      image.onload = () => { clearTimeout(timer); resolve(image) }
      image.onerror = () => { clearTimeout(timer); resolve(undefined) }
      image.src = url
    })
  } catch { return undefined }
  finally { if (owned) URL.revokeObjectURL(url) }
}
function setCanvasSize(canvas: HTMLCanvasElement, width: number, height: number) {
  if (height > 32760 || height * width > 64_000_000) throw new Error('选中商品或备注较多，图片超出浏览器大小限制，请分批导出。')
  canvas.width = width
  canvas.height = height
}

// Render a variant into all its rows at once, without keeping a page of decoded originals in memory.
async function finishImage(context: CanvasRenderingContext2D, canvas: HTMLCanvasElement, slots: ImageSlot[]) {
  const products = new Map<string, ReturnType<typeof domainApi.product>>()
  const variants = new Map<string, ImageSlot[]>()
  for (const slot of slots) {
    const key = slot.item.productId + ':' + slot.item.variantId
    if (!variants.has(key)) variants.set(key, [])
    variants.get(key)!.push(slot)
  }
  const groups = variants.values()
  let missingImages = 0
  async function draw() {
    for (const group of groups) {
      const { productId, variantId } = group[0]!.item
      if (!products.has(productId)) products.set(productId, domainApi.product(productId))
      const image = await productImage(products.get(productId)!, variantId!)
      for (const { x, y, size, item } of group) {
        if (image) {
          const scale = Math.min(size / image.naturalWidth, size / image.naturalHeight)
          const w = image.naturalWidth * scale, h = image.naturalHeight * scale
          context.drawImage(image, x - w / 2, y - h / 2, w, h)
        } else {
          missingImages++
          context.font = item.shipmentType === 'FBA' ? 'bold 24px sans-serif' : '20px sans-serif'
          context.fillStyle = '#8a5260'
          context.fillText('图片不可用', x - context.measureText('图片不可用').width / 2, y)
        }
      }
    }
  }
  await Promise.all(Array.from({ length: Math.min(4, variants.size) }, draw))
  const blob = await new Promise<Blob>((resolve, reject) => canvas.toBlob(value => value ? resolve(value) : reject(new Error('生成图片失败，请重试。')), 'image/png'))
  return { blob, missingImages }
}

export async function createShipmentImage(items: Shipment[], date: string, heading: ShipmentImageTitle = '今日发货', confirmedUnits: ReadonlySet<string> = new Set()): Promise<{ blob: Blob; missingImages: number }> {
  if (!items.length) throw new Error('没有可导出的发货记录。')
  if (items.some(item => !item.variantId || !item.customerProduct)) throw new Error('存在未绑定客户商品的历史记录，请先编辑补选后再导出。')
  const foreign = items[0]!.shipmentType === 'FBA'
  if (items.some(item => (item.shipmentType === 'FBA') !== foreign)) throw new Error('国内和国外商品请分别勾选导出。')
  const dates = items.map(item => 'shipDate' in item ? item.shipDate : item.plannedShipDate)
  const multipleDates = new Set(dates).size > 1
  const rowsWithNotes = items.map((item, index) => {
    const { text } = shipmentImageNotes(item, confirmedUnits.has(item.id))
    const note = [multipleDates ? `计划日期：${dates[index]}` : '', text].filter(Boolean).join('\n') || '—'
    return { item, note }
  })
  if (foreign) return createForeignShipmentImage(rowsWithNotes, date, heading)
  await document.fonts?.ready
  const canvas = document.createElement('canvas'); const context = canvas.getContext('2d')
  if (!context) throw new Error('当前浏览器不支持图片导出。')
  const slots: ImageSlot[] = []
  const rows = rowsWithNotes.map(({ item, note }) => {
    context.font = 'bold 26px sans-serif'
    const name = wrapShipmentName(context, item, 400)
    context.font = 'bold 26px sans-serif'
    const remark = wrapExportText(context, note, 580)
    return { item, name, remark, height: Math.max(160, Math.max(name.length, remark.length) * 36 + 40) }
  })
  setCanvasSize(canvas, 1600, 240 + rows.reduce((sum, row) => sum + row.height, 0))
  context.fillStyle = '#ffffff'; context.fillRect(0, 0, canvas.width, canvas.height)
  const title = heading + '清单--'
  const dateLabel = heading === '今日发货' ? '发货日期' : '计划发货日期'
  context.fillStyle = '#172033'; context.font = 'bold 40px sans-serif'; context.fillText(title, 40, 62)
  context.fillStyle = '#dc2626'; context.fillText(`${dateLabel}：${date}`, 40 + context.measureText(title).width, 62)
  context.font = '24px sans-serif'; context.fillStyle = '#566176'
  context.fillText(`共 ${items.length} 条    数量：${shipmentQuantitySummary(items)}    箱数：${items.reduce((sum, item) => sum + item.boxCount, 0)} 箱`, 40, 110)
  context.fillStyle = '#edf1f7'; context.fillRect(40, 140, 1520, 60)
  context.fillStyle = '#42516a'; context.font = 'bold 24px sans-serif'
  context.textBaseline = 'middle'
  for (const [label, x] of [['产品图片', 55], ['产品名称', 220], ['发货数量', 650], ['发货箱数', 800], ['备注', 960]] as const) context.fillText(label, x, 170)
  let y = 200
  for (const [index, row] of rows.entries()) {
    if (index % 2 === 1) { context.fillStyle = '#f8fafc'; context.fillRect(40, y, 1520, row.height) }
    context.fillStyle = '#172033'; context.font = 'bold 26px sans-serif'
    const center = y + row.height / 2
    row.name.forEach((line, i) => line.forEach(run => {
      context.fillStyle = run.color; context.font = run.font
      context.fillText(run.text, 220 + run.x, center + (i - (row.name.length - 1) / 2) * 36)
    }))
    context.fillStyle = '#172033'; context.font = 'bold 26px sans-serif'
    context.fillText(`${row.item.quantity} ${shipmentUnit(row.item.quantityUnit)}`, 650, center); context.fillText(`${row.item.boxCount} 箱`, 800, center)
    context.fillStyle = '#dc2626'
    row.remark.forEach((line, i) => context.fillText(line, 960, center + (i - (row.remark.length - 1) / 2) * 36))
    slots.push({ item: row.item, x: 120, y: center, size: 130 })
    y += row.height; context.strokeStyle = '#e2e7ee'; context.beginPath(); context.moveTo(40, y); context.lineTo(1560, y); context.stroke()
  }
  return finishImage(context, canvas, slots)
}

async function createForeignShipmentImage(items: { item: Shipment; note: string }[], date: string, heading: ShipmentImageTitle) {
  await document.fonts?.ready
  const canvas = document.createElement('canvas'), context = canvas.getContext('2d')
  if (!context) throw new Error('当前浏览器不支持图片导出。')
  const labelWidth = 220, productWidth = 420, imageHeight = 420, headingHeight = 72, groupGap = 24
  const slots: ImageSlot[] = []
  const products = items.map(({ item, note }) => {
    const name = wrapShipmentName(context, item, productWidth - 28)
    context.font = 'bold 26px sans-serif'
    const label = wrapExportText(context, item.fba?.labelCode || '待填写', productWidth - 28)
    const pack = item.fba?.unitsPerBox == null ? '每箱装量待填写' : `每箱${item.fba.unitsPerBox}${shipmentUnit(item.quantityUnit)}`
    const remark = wrapExportText(context, note, productWidth - 28)
    context.font = 'bold 24px sans-serif'
    const packLines = wrapExportText(context, pack, productWidth - 28)
    context.font = 'bold 30px sans-serif'
    const quantity = wrapExportText(context, `${item.quantity.toLocaleString('zh-CN')} ${shipmentUnit(item.quantityUnit)}`, productWidth - 28)
    return { item, name, label, remark, packLines, quantity }
  })
  const groups = []
  for (let i = 0; i < products.length; i += 5) {
    const rows = products.slice(i, i + 5)
    const heights = [imageHeight, Math.max(56, ...rows.map(row => row.name.length * 36 + 20)),
      Math.max(52, ...rows.map(row => row.quantity.length * 36 + 16)),
      Math.max(...rows.map(row => 44 + row.packLines.length * 36)),
      Math.max(52, ...rows.map(row => row.label.length * 34 + 18)), Math.max(52, ...rows.map(row => row.remark.length * 36 + 20))]
    groups.push({ rows, heights, height: heights.reduce((sum, value) => sum + value, 0) })
  }
  const height = headingHeight + groups.reduce((sum, group) => sum + group.height, 0) + (groups.length - 1) * groupGap + 2
  const width = labelWidth + Math.min(5, items.length) * productWidth + 2
  setCanvasSize(canvas, width, height)
  context.fillStyle = '#ffffff'; context.fillRect(0, 0, width, height)
  context.textBaseline = 'middle'; context.fillStyle = '#ff0000'; context.font = 'bold 40px sans-serif'
  context.fillText('发国外', 12, headingHeight / 2)
  context.font = 'bold 34px sans-serif'; context.fillText(`${heading}  ${date}`, labelWidth + 12, headingHeight / 2)
  const centerText = (lines: string[], x: number, y: number, height: number, color = '#ff0000', size = 26) => {
    context.font = `bold ${size}px sans-serif`; context.fillStyle = color
    lines.forEach((line, i) => context!.fillText(line, x + (productWidth - context!.measureText(line).width) / 2, y + height / 2 + (i - (lines.length - 1) / 2) * 36))
  }
  let top = headingHeight
  const labels = ['产品图片', '产品名称', '下单数量', '箱数', '标签编码', '备注']
  for (const group of groups) {
    let y = top
    group.heights.forEach((height, rowIndex) => {
      context.fillStyle = '#ffff00'; context.fillRect(1, y, labelWidth, height)
      context.font = 'bold 30px sans-serif'; context.fillStyle = '#000000'
      context.fillText(labels[rowIndex]!, rowIndex === 0 ? (labelWidth - context.measureText(labels[0]!).width) / 2 : 12, y + height / 2)
      group.rows.forEach((row, column) => {
        const x = labelWidth + column * productWidth
        if (rowIndex === 0) {
          slots.push({ item: row.item, x: x + productWidth / 2, y: y + height / 2, size: imageHeight - 24 })
        } else if (rowIndex === 1) {
          row.name.forEach((line, lineIndex) => {
            const lineWidth = line.reduce((sum, run) => sum + run.width, 0)
            line.forEach(run => { context.font = run.font; context.fillStyle = run.color; context.fillText(run.text, x + (productWidth - lineWidth) / 2 + run.x, y + height / 2 + (lineIndex - (row.name.length - 1) / 2) * 36) })
          })
        } else if (rowIndex === 2) centerText(row.quantity, x, y, height, '#ff0000', 30)
        else if (rowIndex === 3) {
          centerText([`${row.item.boxCount} 箱`], x, y, 44, '#ff0000', 30)
          centerText(row.packLines, x, y + 44, height - 44, '#ff0000', 24)
        } else centerText(rowIndex === 4 ? row.label : row.remark, x, y, height)
      })
      y += height
    })
    context.strokeStyle = '#000000'; context.lineWidth = 2; context.beginPath()
    const right = labelWidth + group.rows.length * productWidth
    let lineY = top
    for (const height of [...group.heights, 0]) { context.moveTo(1, lineY); context.lineTo(right, lineY); lineY += height }
    for (const x of [1, ...Array.from({ length: group.rows.length + 1 }, (_, index) => labelWidth + index * productWidth)]) { context.moveTo(x, top); context.lineTo(x, top + group.height) }
    context.stroke(); top += group.height + groupGap
  }
  return finishImage(context, canvas, slots)
}
