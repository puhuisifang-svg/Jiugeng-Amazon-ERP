import type { CostInput, CostVersion } from '@/api/costs'
import type { ProductMaterialRelationDto } from '@/api/domain'
import type { DashboardHistoryEvent } from '@/api/dashboard'
import { costMoney } from './productCost'

export interface CostChange { label: string; before: string; after: string }
const text = (value: unknown) => value == null || value === '' ? '—' : String(value)
const usage = (quantity: number, unit: string, loss: number, remark?: string) => `${quantity} ${unit}${loss ? ` · 损耗 ${Number((loss * 100).toFixed(4))}%` : ''}${remark ? ` · 备注：${remark}` : ''}`
export function assignmentChanges(existing: ProductMaterialRelationDto[], version: CostVersion): CostChange[] {
  const active = existing.filter(row => row.enabled), changes: CostChange[] = []
  for (const line of version.snapshot.materials) {
    const old = active.find(row => row.materialId === line.input.materialId), m = line.input
    const quantity = Number((m.quantity * m.conversion / m.perProducts / version.input.baseQuantity).toFixed(10))
    const after = usage(quantity, line.unit, m.lossPercent / 100, m.remark)
    const before = old ? usage(Number(old.standardQuantity), old.unit, Number(old.lossRate), old.remark) : '未关联'
    if (before !== after) changes.push({ label: `${old ? '调整' : '新增'} · ${line.name}`, before, after })
  }
  for (const old of active) if (!version.snapshot.materials.some(line => line.input.materialId === old.materialId)) changes.push({ label: `移除关联 · ${old.materialName}`, before: usage(Number(old.standardQuantity), old.unit, Number(old.lossRate), old.remark), after: '停用此关联（不删除辅料档案）' })
  return changes
}
export function publishBlocker(version: CostVersion) {
  return version.stale ? '辅料、价格或加工项目已变化，请编辑草稿并保存更新。' : version.snapshot.errors.join('；')
}
// Accept both older { value: snapshot } events and newer { value: { snapshot, remark } } events.
function record(value: unknown): Record<string, unknown> { return value && typeof value === 'object' && !Array.isArray(value) ? value as Record<string, unknown> : {} }
function unpack(value: unknown) { const wrapper = record(value), content = record(wrapper.value ?? wrapper); return { snapshot: record(content.snapshot ?? content), remark: content.remark } }
export function costHistoryChanges(event: DashboardHistoryEvent): CostChange[] {
  const before = unpack(event.beforeValue), after = unpack(event.afterValue), changes: CostChange[] = []
  const add = (label: string, a: string, b: string) => { if (a !== b) changes.push({ label, before: a, after: b }) }
  for (const [field, label] of [['materialTotal', '材料费'], ['laborTotal', '人工费'], ['total', '成本合计']]) add(label!, costMoney(before.snapshot[field!] as string), costMoney(after.snapshot[field!] as string))
  add('备注', text(before.remark), text(after.remark))
  for (const kind of ['materials', 'labor'] as const) {
    type Line = { name: string; input: Record<string, unknown>; price?: string; amount: string }
    const rows = (v: unknown): Line[] => Array.isArray(v) ? v.filter(x => x && typeof x === 'object' && x.input && typeof x.input === 'object') : []
    const oldRows = rows(before.snapshot[kind]), nextRows = rows(after.snapshot[kind]), used = new Set<number>()
    const key = kind === 'materials' ? 'materialId' : 'operationId'
    const describe = (line: Line, snapshot: Record<string, unknown>) => {
      const i = line.input, base = Number(record(snapshot.input).baseQuantity ?? 1)
      if (kind === 'materials') {
        const qty = Number(i.quantity) * Number(i.conversion ?? 1) / Number(i.perProducts ?? 1) / base * (1 + Number(i.lossPercent ?? 0) / 100)
        return `每套用量 ${Number(qty.toFixed(10))} ${text(i.usageUnit)} · 单价 ${costMoney(line.price)} · 材料费 ${costMoney(line.amount)}${i.remark ? ` · 备注：${text(i.remark)}` : ''}`
      }
      return `人工费 ${costMoney(line.amount)}${i.remark ? ` · 备注：${text(i.remark)}` : ''}`
    }
    nextRows.forEach((line, index) => {
      const found = oldRows.findIndex((old, i) => !used.has(i) && old.input[key] === line.input[key]); if (found >= 0) used.add(found)
      add(`${kind === 'materials' ? '材料' : '人工'} · ${line.name || `明细 ${index + 1}`}`, found < 0 ? '未添加' : describe(oldRows[found]!, before.snapshot), describe(line, after.snapshot))
    })
    oldRows.forEach((line, index) => { if (!used.has(index)) add(`${kind === 'materials' ? '移除材料' : '移除人工'} · ${line.name || `明细 ${index + 1}`}`, describe(line, before.snapshot), '已移除') })
  }
  for (const [key, label] of [['noMaterialReason', '无需材料说明'], ['noLaborReason', '无需人工说明']]) add(label!, text(record(before.snapshot.input)[key!]), text(record(after.snapshot.input)[key!]))
  return changes
}
export function editorFingerprint(input: CostInput | undefined, remark: string) { return JSON.stringify({ input, remark: remark.trim() }) }
export function costExportName(version: CostVersion) {
  const safe = (value: string) => [...value].map(char => char.charCodeAt(0) < 32 || /[\\/:*?"<>|]/.test(char) ? '_' : char).join('').trim().slice(0, 70) || '未命名'
  return `产品成本-${safe(version.snapshot.name)}-${safe(version.snapshot.sku)}-V${version.versionNumber}.csv`
}
