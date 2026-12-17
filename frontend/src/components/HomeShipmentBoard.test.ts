import { mount, type VueWrapper } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import HomeShipmentBoard from './HomeShipmentBoard.vue'
import HomeShipmentCard from './HomeShipmentCard.vue'
import type { TodayShipment } from '@/api/dashboard'
const item = (id: string, batch?: string, date = '2026-12-14') => ({ id, shipDate: date, latestShipAt: `${date}T15:59:00Z`, productName: id, quantity: 220, boxCount: 10, shipmentType: batch ? 'FBA' : 'DOMESTIC', ...(batch ? { fba: { batch: { id: batch, details: { name: batch, market: '合成美国站' } } } } : {}) }) as TodayShipment
describe('home shipping lanes', () => {
  it('shows flat complete lists without exposing customer or batch grouping', () => {
    const rows = [item('domestic'), ...Array.from({ length: 11 }, (_, i) => item(`fba-${i}`, 'batch-a')), item('other-batch', 'batch-b'), item('other-date', 'batch-a', '2026-12-15')]
    const wrapper = mount(HomeShipmentBoard, { props: { items: rows, scope: 'today-shipments', selectedIds: [], disabled: false }, global: { stubs: { HomeShipmentCard: true, RouterLink: true } } })
    expect(wrapper.findAll('.shipment-lane')).toHaveLength(2)
    expect(wrapper.findAll('.shipment-order-group')).toHaveLength(0)
    expect(wrapper.findAll('.shipment-fba-group')).toHaveLength(0)
    expect(wrapper.find('.domestic-shipment-rows').findAllComponents({ name: 'HomeShipmentCard' })).toHaveLength(1)
    const foreign: VueWrapper<InstanceType<typeof HomeShipmentCard>>[] = wrapper.get('.fba-product-grid').findAllComponents(HomeShipmentCard)
    expect(foreign).toHaveLength(13)
    expect(wrapper.findAll('.shipment-family')).toHaveLength(13)
    expect(wrapper.find('.shipment-family-heading').exists()).toBe(false)
    expect(foreign.map(card=>card.props('item').id)).toEqual(rows.slice(1).map(row=>row.id))
    expect(wrapper.findAll('h2').map(h=>h.text())).toEqual(['国内','国外'])
    for (const text of ['batch-a','batch-b','合成美国站','自营 FBA','客户订单']) expect(wrapper.text()).not.toContain(text)
    wrapper.unmount()
  })
  it('keeps both empty lanes visible without sample data', () => {
    const wrapper = mount(HomeShipmentBoard, { props: { items: [], scope: 'pending-shipments', selectedIds: [], disabled: false } })
    expect(wrapper.findAll('.shipment-lane-empty')).toHaveLength(2)
    expect(wrapper.findAll('.shipment-fba-group')).toHaveLength(0)
    wrapper.unmount()
  })
})
