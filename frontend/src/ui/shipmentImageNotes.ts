import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { separateRequirements } from './shipmentRemark'
import { shipmentUnit } from './shipmentUnits'
import { validShipmentQuantity } from './shipmentAmounts'

type Shipment = PendingShipment | TodayShipment
export interface PackReview {
  pack: string
  differentAmount: boolean
  canFold: boolean
  requirements: string
}

// Only a complete, standalone packing instruction can be moved out of the note.
// A suffix such as “个配件” is not a unit, even when the number happens to match.
const commonUnits = new Set(['个', '件', '套', '只', '双', '对', '包', '盒', '袋', '组', '条', '张', '片', '卷', '根', '支', '台', '本', '米', '公斤', '千克', '克', 'kg', 'pcs', 'pc', 'set', 'sets'])
const conditionalPacking = /尾箱|末箱|最后|混装|混箱|拼箱|例外|除外|不足|余数|剩余|散装|特殊情况|如果|若|仅限|改为|改成|空运|海运|否则|按需|除非|默认|通常|临时|适用|不含|另装|原定/u

function packingClauses(value: string, unit: string) {
  const parts = value.split(/([，,。；;\n])/u)
  const clauses = []
  for (let i = 0; i < parts.length; i += 2) {
    const candidate = parts[i]!.trim().replace(/[０-９]/g, digit => String.fromCharCode(digit.charCodeAt(0) - 0xfee0))
    const match = /^每箱(?:装量|装)?\s*(?:为|[：:])?\s*(\d{1,9})\s*([^\d\s]+)$/u.exec(candidate)
    if (!match || (match[2] !== unit && !commonUnits.has(match[2]!.toLowerCase()))) continue
    clauses.push({ amount: Number(match[1]), unit: match[2]!, index: i })
  }
  const index = clauses[0]?.index
  let folded = value
  if (index !== undefined && clauses.length === 1) {
    // When removing a phrase between two instructions, prefer keeping a line break.
    const dropNext = index === 0 || (parts[index - 1] === '\n' && index + 1 < parts.length)
    parts.splice(dropNext ? index : index - 1, 2)
    folded = parts.join('').trim()
  }
  return { clauses, folded }
}

export function shipmentImageNotes(item: Shipment, confirmUnit = false) {
  let remark = item.remark?.trim().replace(/\r\n?/g, '\n') ?? ''
  let requirements = separateRequirements(item).trim().replace(/\r\n?/g, '\n')
  const amount = item.fba?.unitsPerBox
  const unit = shipmentUnit(item.quantityUnit)
  let review: PackReview | undefined

  if (item.shipmentType === 'FBA' && amount != null && validShipmentQuantity(amount) && item.quantityUnit) {
    const note = packingClauses(remark, unit)
    const special = packingClauses(requirements, unit)
    const clauses = [...note.clauses, ...special.clauses]
    const differentAmount = clauses.some(c => c.amount !== amount)
    const differentUnit = clauses.some(c => c.unit !== unit)
    // Keep the full context when another amount, packing instruction or exception remains.
    const rest = [note.folded, special.folded].join('\n')
    const canFold = !differentAmount && clauses.length > 0 && clauses.every(c => c.unit === clauses[0]!.unit) &&
      !rest.includes('每箱') && !conditionalPacking.test(rest) && !/[0-9０-９]/u.test(rest)
    if (differentAmount || differentUnit) {
      review = { pack: `每箱${amount}${unit}`, differentAmount, canFold, requirements }
    }
    if (canFold && (!differentUnit || confirmUnit)) {
      remark = note.folded
      requirements = special.folded
    }
  }
  const text = [remark, requirements && requirements !== remark ? `特殊需求：${requirements}` : ''].filter(Boolean).join('\n')
  return { text, review }
}
