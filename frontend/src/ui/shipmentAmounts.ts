const maxBoxes = 2147483647
const maxQuantity = 999999999

export function validShipmentQuantity(value: number) {
  return Number.isInteger(value) && value > 0 && value <= maxQuantity
}

export function shipmentAmountError(quantity: number, boxes: number, pack?: number | '' | null) {
  if (quantity > maxQuantity) return '发货数量不能超过 999,999,999。'
  if (boxes > maxBoxes) return '箱数不能超过 2,147,483,647。'
  if (typeof pack === 'number' && pack > maxQuantity) return '每箱装量不能超过 999,999,999。'
  const fields: string[] = []
  if (!validShipmentQuantity(quantity)) fields.push('发货数量')
  if (!Number.isInteger(boxes) || boxes < 1) fields.push('箱数')
  if (pack != null && pack !== '' && !validShipmentQuantity(pack)) fields.push('每箱装量')
  return fields.length ? fields.join('、') + '须为正整数。' : ''
}

export function storedAmountError(row: { quantity: number; boxCount: number; fba?: { unitsPerBox?: number | null } | null }) {
  const error = shipmentAmountError(row.quantity, row.boxCount, row.fba?.unitsPerBox)
  return error ? error + '请先在完整编辑中更正原记录。' : ''
}

export function shipmentNumberInput(field: '数量' | '箱数' | '每箱装量', available?: number) {
  const max = field === '箱数' ? maxBoxes : maxQuantity
  return {
    class: 'shipment-number', title: field + '须为正整数',
    min: 1, step: 1, max: Math.min(available ?? max, max),
    inputmode: 'numeric' as const,
  }
}
