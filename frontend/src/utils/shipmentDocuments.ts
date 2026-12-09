const changedEvent = 'jiugeng:shipment-documents-changed'
export function notifyShipmentDocuments(shipmentIds: string[]) {
  window.dispatchEvent(new CustomEvent<string[]>(changedEvent, { detail: shipmentIds }))
}
export function onShipmentDocumentsChanged(listener: (ids: string[]) => void) {
  const handler = (event: Event) => listener((event as CustomEvent<string[]>).detail)
  window.addEventListener(changedEvent, handler)
  return () => window.removeEventListener(changedEvent, handler)
}
