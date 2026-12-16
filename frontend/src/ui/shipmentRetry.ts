import { ApiError } from '@/api/client'

// A timeout or lost response may arrive after the server committed the shipment.
export function shipmentRejected(error: unknown) {
  return error instanceof ApiError && error.status >= 400 && error.status < 500 && ![408, 429].includes(error.status)
}
