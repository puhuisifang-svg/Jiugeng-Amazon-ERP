import type { CostInput } from '@/api/costs'

/** Product-cost money is displayed and submitted to three decimal places. */
export function costMoney(value: string | number | null | undefined): string {
  const amount = scaledDecimal(value, 3)
  if (amount == null) return '—'
  const [integer, fraction] = decimalMoney(amount).split('.')
  return `${integer!.replace(/\B(?=(\d{3})+(?!\d))/g, ',')}.${fraction}`
}
export function costPrice(value: number): number {
  return Number.isFinite(Number(value)) ? Number(Number(value).toLocaleString('en-US', { useGrouping: false, minimumFractionDigits: 3, maximumFractionDigits: 3 })) : 0
}
/** Collapse former batch/conversion inputs into actual usage and labor per set. */
export function perSetCost(input: CostInput): CostInput {
  return {
    ...input, unit: '套', baseQuantity: 1,
    materials: input.materials.map(m => ({ ...m,
      quantity: Number((m.quantity * m.conversion * (1 + m.lossPercent / 100) / m.perProducts / input.baseQuantity).toFixed(10)),
      conversion: 1, perProducts: 1, lossPercent: 0,
    })),
    labor: input.labor.map(l => ({ ...l,
      price: costPrice(l.price * l.times / (l.basis === 'BOX' ? l.perProducts : l.basis === 'BATCH' ? input.baseQuantity : 1)),
      basis: 'PIECE', times: 1, perProducts: 1,
    })),
  }
}

// Decimal arithmetic in integer thousandths, matching server HALF_UP rounding.
// Quantity has ten decimal places; intermediate multiplication never uses float money.
function scaledDecimal(value: string | number | null | undefined, scale: number): bigint | null {
  if (value == null || value === '') return null
  const match = String(value).match(/^\+?(\d+)(?:\.(\d*))?(?:e([+-]?\d+))?$/i)
  if (!match) return null
  const exponent = Number(match[3] ?? 0), fraction = match[2] ?? ''
  if (Math.abs(exponent) > 100 || match[1]!.length + fraction.length > 100) return null
  const digits = BigInt(match[1]! + fraction), shift = scale + exponent - fraction.length
  if (shift >= 0) return digits * 10n ** BigInt(shift)
  return roundDivide(digits, 10n ** BigInt(-shift))
}
function roundDivide(value: bigint, divisor: bigint) { return (value + divisor / 2n) / divisor }
function decimalMoney(value: bigint): string { return `${value / 1000n}.${String(value % 1000n).padStart(3, '0')}` }
export interface CostLivePrice { netPrice: string; unit: string }
export function liveProductCost(input: CostInput, prices: ReadonlyMap<string, CostLivePrice>, availableOperations: ReadonlySet<string>) {
  const materialAmounts = input.materials.map(line => {
    const price = prices.get(line.materialId)
    const unitPrice = scaledDecimal(price?.netPrice, 3), quantity = scaledDecimal(line.quantity, 10)
    if (!line.materialId || !price || price.unit !== line.usageUnit || unitPrice == null || quantity == null || quantity <= 0n) return null
    return roundDivide(unitPrice * quantity, 10n ** 10n)
  })
  const laborAmounts = input.labor.map(line => availableOperations.has(line.operationId) ? scaledDecimal(line.price, 3) : null)
  const sum = (values: (bigint | null)[]) => values.some(value => value == null) ? null : values.reduce<bigint>((total, value) => total + value!, 0n)
  const materialTotal = sum(materialAmounts), laborTotal = sum(laborAmounts)
  return {
    materials: materialAmounts.map(value => value == null ? null : decimalMoney(value)),
    labor: laborAmounts.map(value => value == null ? null : decimalMoney(value)),
    materialTotal: materialTotal == null ? null : decimalMoney(materialTotal),
    laborTotal: laborTotal == null ? null : decimalMoney(laborTotal),
    total: materialTotal == null || laborTotal == null ? null : decimalMoney(materialTotal + laborTotal),
  }
}
