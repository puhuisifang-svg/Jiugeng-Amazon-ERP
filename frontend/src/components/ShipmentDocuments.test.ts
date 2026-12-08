import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import ShipmentDocuments from './ShipmentDocuments.vue'
import ShipmentFiles from './ShipmentFiles.vue'
import ShipmentManuals from './ShipmentManuals.vue'
import type { ProductDetailDto } from '@/api/domain'

describe('shared shipment document cell', () => {
  it('groups all three categories while keeping upload access explicit and SKU-bound', async () => {
    const product = { id: 'p', variants: [] } as unknown as ProductDetailDto
    const wrapper = mount(ShipmentDocuments, { props: { shipmentId: 's', scope: 'pending-shipments', product, variantId: 'v' }, global: { stubs: { ShipmentFiles: true, ShipmentManuals: true } } })
    expect(wrapper.findAll('.shipment-document-kind').map(label => label.text())).toEqual(['商品标签', '外箱标签', '说明书'])
    const files = wrapper.findAllComponents(ShipmentFiles)
    expect(files.map(file => file.props('kind'))).toEqual(['LABEL', 'CARTON_LABEL'])
    expect(files.every(file => !file.props('editable'))).toBe(true)
    expect(wrapper.getComponent(ShipmentManuals).props('variantId')).toBe('v')
    await wrapper.setProps({ scope: 'today-shipments', editable: true })
    expect(files.every(file => file.props('editable'))).toBe(true)
    wrapper.unmount()
  })
})
