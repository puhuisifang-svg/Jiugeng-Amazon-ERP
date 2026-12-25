import type { Bundle, Entry, EntryDocument } from '@/api/visualDevelopment'

export const isFactoryOrder = (entry: Entry) => entry.kind === 'SAMPLE' && entry.document.factoryOrder === true
export const ticketsFor = (bundle: Bundle, sample: Entry) => bundle.records
  .filter(item => item.kind === 'ANNOTATION' && item.document.sampleId === sample.id)
  .sort((a, b) => a.sequence - b.sequence)
export const awaitingAck = (note: Entry) => note.state === 'RESOLVED' && !note.document.acknowledgedAt
export const latestDesign = (bundle: Bundle) => bundle.records
  .filter(row => row.kind === 'DESIGN' && row.state === 'CONFIRMED')
  .sort((a, b) => b.sequence - a.sequence)[0]
export const orderFor = (bundle: Bundle, styleId: string) => bundle.records
  .filter(e => isFactoryOrder(e) && e.document.styleId === styleId && e.state !== 'SUPERSEDED')
  .sort((a, b) => b.sequence - a.sequence)[0]
export const orderDesign = (bundle: Bundle, order: Entry) => bundle.records.find(e =>
  e.kind === 'DESIGN' && e.id === order.document.designId && ['CONFIRMED', 'HISTORICAL'].includes(e.state))
export function sampleLabel(bundle: Bundle, entry: Entry) {
  const data = entry.document
  if (entry.state === 'SUPERSEDED') return '已换版'
  if (entry.state === 'REVIEWED') {
    const result = data.results?.[0]
    if (result?.final) return '已定样'
    if (result?.conclusion === 'PASS') return '已通过'
    return result?.conclusion === 'FIX' ? '需改样' : '未通过'
  }
  if (!orderDesign(bundle, entry)) return '待重新下发'
  if (entry.state === 'RECEIVED') return '待验收'
  const notes = ticketsFor(bundle, entry)
  if (notes.some(n => n.state === 'OPEN')) return '等设计答复'
  if (notes.some(awaitingAck)) return '答复待确认'
  return data.startedAt ? '打样中' : '待打样'
}
export function imageIds(raw: unknown): string[] {
  return Array.isArray(raw) ? raw.filter((v): v is string => typeof v === 'string') : []
}
export const failureMessage = (error: unknown) => error instanceof Error ? error.message : '操作失败，请重试'
export const applicable = (bundle: Bundle, ids: string[], styleId: string) => ids.filter(id => {
  const file = bundle.files.find(f => f.id === id)
  return !file?.styleId || file.styleId === styleId
})
export function instructions(doc?: EntryDocument) {
  const rows = [...(doc?.specifications ?? []), ...(doc?.requirements ?? [])]
    .map(item => [item.name, item.value].filter(Boolean).join('　'))
  return [...new Set([doc?.description, ...rows].filter((item): item is string => !!item?.trim()))]
}
export function drawingLabel(bundle: Bundle, id: string, dimensions: string[]) {
  const title = bundle.files.find(f => f.id === id)?.name.replace(/\.[^.]+$/, '')
  if (dimensions.includes(id)) return '尺寸图'
  return title || '设计图'
}
export function tone(name: string) {
  const colors: Record<string, string> = {
    黑: '#303a48', 灰: '#97a4b1', 沙: '#c8aa87', 棕: '#957056', 米: '#ebe2cc',
    白: '#f4f4f0', 绿: '#6e997c', 蓝: '#7393bc', 红: '#b54f53', 粉: '#e6acb6',
    黄: '#debb5f', 紫: '#9881b9', 橙: '#e49146',
  }
  const key = Object.keys(colors).find(c => name.includes(c))
  return key ? colors[key] : '#beccdf'
}
