import { shallowReactive } from 'vue'
import { dashboardApi, type PendingShipment } from '@/api/dashboard'
import { createRequestId } from '@/utils/requestId'
import { storedAmountError, validShipmentQuantity } from './shipmentAmounts'
import { shipmentRejected } from './shipmentRetry'

export type BoxPlan = {
  boxCount: number
  quantity: number
  remainingBoxes: number
  remainingQuantity: number
  perBox: number | null
  inferred: boolean
  error: string
}

export function boxPlan(item: PendingShipment, value: string | number): BoxPlan {
  const total = item.quantity
  const foreign = item.shipmentType === 'FBA'
  const boxes = foreign ? Number(value) : item.boxCount
  const inferred = foreign && item.fba?.unitsPerBox == null
  let error = storedAmountError(item)
  if (error) return { boxCount: 0, quantity: 0, remainingBoxes: item.boxCount, remainingQuantity: item.quantity, perBox: null, inferred, error }
  const units = inferred ? total / item.boxCount : item.fba?.unitsPerBox ?? 0
  const validPack = validShipmentQuantity(units)
    && (item.boxCount - 1) * units < total && total <= item.boxCount * units
  if ((foreign && !/^\d+$/.test(String(value))) || !Number.isSafeInteger(boxes) || boxes < 1 || boxes > item.boxCount) error = `请输入 1 至 ${item.boxCount} 的整数箱数`
  else if (boxes < item.boxCount) {
    if (item.orderAllocation || !item.fba) error = '此记录仅支持整单转入'
    else if (!validPack) error = inferred ? '请先补充每箱装量，或选择全部转入' : '每箱装量与总数不符，请先核对或选择全部转入'
  }
  const moved = error ? 0 : boxes === item.boxCount ? total : boxes * units
  return {
    boxCount: error ? 0 : boxes, quantity: moved, remainingBoxes: error ? item.boxCount : item.boxCount - boxes,
    remainingQuantity: total - moved, perBox: validPack ? units : null, inferred, error,
  }
}

export function useShipmentTransfer() {
  type Attempt = { key: string; input: Parameters<typeof dashboardApi.transferToToday>[1] }
  const attempts = shallowReactive(new Map<string, Attempt>())
  function pending(item: PendingShipment) { return attempts.get(item.id + ':' + item.version)?.input }
  async function submit(item: PendingShipment, day: string, boxes: number) {
    const identity = item.id + ':' + item.version
    const previous = attempts.get(identity)
    const plan = boxPlan(item, previous?.input.boxCount ?? boxes)
    if (plan.error) throw new Error(plan.error)
    const attempt = previous ?? { key: createRequestId(), input: {
      quantity: plan.quantity, boxCount: plan.boxCount, remark: item.remark, latestShipTime: day + 'T23:59',
      imageId: item.imageId, version: item.version,
    } }
    attempts.set(identity, attempt)
    try {
      const result = await dashboardApi.transferToToday(item.id, attempt.input, attempt.key)
      attempts.delete(identity)
      return result
    } catch (e) {
      if (shipmentRejected(e)) attempts.delete(identity)
      throw e
    }
  }
  return { pending, submit }
}
