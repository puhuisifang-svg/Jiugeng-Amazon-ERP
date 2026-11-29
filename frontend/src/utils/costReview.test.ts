import { expect, it } from 'vitest'
import { assignmentChanges, costExportName, costHistoryChanges } from './costReview'
import type { CostVersion } from '@/api/costs'
import type { ProductMaterialRelationDto } from '@/api/domain'
const input = { unit: '套', baseQuantity: 1, materials: [], labor: [], noMaterialReason: '', noLaborReason: '' }
const snapshot = { name: '合成产品/灰', sku: 'SYN:01', input, materials: [{ name: '灰布', unit: '米', input: { materialId: 'm1', quantity: 2, usageUnit: '米', conversion: 1, perProducts: 1, lossPercent: 0, remark: '' }, amount: '4.000', price: '2.000', error: '' }], labor: [], total: '4.000', materialTotal: '4.000', laborTotal: '0.000', errors: [], sourceHash: 'internal-hash' }
const version: CostVersion = { id: 'v', variantId: 's', versionNumber: 2, status: 'DRAFT', input, snapshot, revision: 0, reason: '', createdAt: '', publishedAt: null, stale: false }
it('shows added, changed and removed associations without internal ids', () => {
  const relation = { materialId: 'm1', materialName: '灰布', standardQuantity: 1, unit: '米', lossRate: 0, enabled: true } as ProductMaterialRelationDto
  const changes = assignmentChanges([relation, { ...relation, materialId: 'm2', materialName: '旧拉链' }], version)
  expect(changes).toEqual([{ label: '调整 · 灰布', before: '1 米', after: '2 米' }, { label: '移除关联 · 旧拉链', before: '1 米', after: '停用此关联（不删除辅料档案）' }])
  expect(assignmentChanges([], version)[0]?.label).toBe('新增 · 灰布')
})
it('renders named field changes for both historical and newer audit formats', () => {
  const event = { id: 'e', action: 'COST_DRAFT_UPDATE', actorLoginName: '', actorDisplayName: '', occurredAt: '', beforeValue: { value: snapshot }, afterValue: { value: { snapshot: { ...snapshot, total: '6.000', materialTotal: '6.000', materials: [{ ...snapshot.materials[0], amount: '6.000', input: { ...snapshot.materials[0]!.input, quantity: 3 } }] }, remark: '增加用量' } } }
  const changes = costHistoryChanges(event)
  expect(changes).toContainEqual({ label: '成本合计', before: '4.000', after: '6.000' })
  expect(changes.find(c => c.label === '材料 · 灰布')?.after).toContain('每套用量 3 米')
  expect(JSON.stringify(changes)).not.toContain('internal-hash'); expect(JSON.stringify(changes)).not.toContain('materialId')
  expect(costHistoryChanges({ ...event, beforeValue: null, afterValue: { value: snapshot } }).some(c => c.label === '成本合计')).toBe(true)
})
it('exports a safe name including product sku and version', () => {
  expect(costExportName(version)).toBe('产品成本-合成产品_灰-SYN_01-V2.csv')
})
