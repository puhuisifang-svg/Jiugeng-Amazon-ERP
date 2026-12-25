import { mount, flushPromises } from '@vue/test-utils'
import { nextTick, ref } from 'vue'
import { createMemoryHistory, createRouter } from 'vue-router'
import { afterEach, describe, expect, it, vi } from 'vitest'

import { appRoutes } from '@/router'
import { session } from '@/state/session'
import AdminLayout from './AdminLayout.vue'

const wrappers: ReturnType<typeof mount>[] = []
afterEach(() => {
  wrappers.splice(0).forEach(wrapper => wrapper.unmount())
  vi.restoreAllMocks()
})

async function setup(path = '/home', allowed = ref<string[] | null>(null)) {
  vi.spyOn(session, 'canAccess').mockImplementation(capabilities => !capabilities?.length
    || allowed.value === null || capabilities.every(item => allowed.value?.includes(item)))
  const children = appRoutes.find(item => item.path === '/')!.children!
  const router = createRouter({ history: createMemoryHistory(), routes: children.map(item => ({
    path: `/${item.path}`, ...(item.name ? { name: item.name } : {}), ...(item.meta ? { meta: item.meta } : {}), component: { template: '<div />' },
  })) })
  await router.push(path)
  await router.isReady()
  const wrapper = mount(AdminLayout, { attachTo: document.body, global: { plugins: [router], stubs: { RouterView: true } } })
  wrappers.push(wrapper)
  await flushPromises()
  return { wrapper, router }
}

describe('horizontal navigation shell', () => {
  it.each([
    ['系统管理员', ['系统管理员'], '系统管理员'],
    ['合成测试账号', ['系统管理员'], '合成测试账号 · 系统管理员'],
    ['系统管理员', ['系统管理员', '采购员', '采购员'], '系统管理员 · 采购员'],
    ['合成测试账号', [], '合成测试账号 · ADMIN'],
  ] as [string, string[], string][])('avoids repeating the account name while retaining distinct roles: %s / %j', async (displayName, roleNames, expected) => {
    vi.spyOn(session.user, 'value', 'get').mockReturnValue({
      id: 'synthetic-account', loginName: 'synthetic-account', displayName, role: 'ADMIN',
      status: 'ENABLED', mustChangePassword: false, capabilities: [],
      roles: roleNames.map((name, index) => ({ id: `synthetic-role-${index}`, name, status: 'ENABLED' })),
    })
    const { wrapper } = await setup()
    expect(wrapper.get('[aria-label="当前账号"]').text()).toBe(expected)
  })

  it.each(['/products/example', '/products/example/variants', '/products/example/documents'])('links product detail breadcrumbs back to products: %s', async path => {
    const { wrapper, router } = await setup(path)
    expect(wrapper.get('.page-heading__trail').text()).toBe('商品/产品管理/产品详情')
    await wrapper.get('.page-heading__trail a[href="/products"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/products')
  })
  it('keeps the Oalur ERP quota under settings for administrators only', async () => {
    const permissions = ref<string[] | null>(['selection.read','selection.write'])
    const { wrapper } = await setup('/settings', permissions)
    await wrapper.get('[data-domain="设置"]').trigger('click')
    expect(wrapper.find('a[href="/system/oalur-quota"]').exists()).toBe(false)
    permissions.value = ['system.users.manage']
    await nextTick()
    await wrapper.get('[data-domain="设置"]').trigger('click')
    expect(wrapper.get('a[href="/system/oalur-quota"]').text()).toContain('鸥鹭额度设置')
  })
  it('centers the measured panel, clamps viewport edges and repositions on resize', async () => {
    const { wrapper } = await setup()
    let left = 900
    vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockImplementation(function (this: HTMLElement) {
      return { left: this.matches('.mega-panel') ? 0 : left, top: 50, width: this.matches('.mega-panel') ? 570 : 72 } as DOMRect
    })
    await wrapper.get('[data-domain="设置"]').trigger('click')
    await nextTick()
    expect(wrapper.get<HTMLElement>('.mega-panel').element.style.left).toBe(`${window.innerWidth - 578}px`)
    left = 400
    window.dispatchEvent(new Event('resize'))
    await nextTick()
    expect(wrapper.get<HTMLElement>('.mega-panel').element.style.left).toBe('151px')
    left = 10
    await wrapper.get('.domain-nav').trigger('scroll')
    expect(wrapper.get<HTMLElement>('.mega-panel').element.style.left).toBe('8px')
    expect(wrapper.get<HTMLElement>('.mega-panel').element.style.getPropertyValue('--menu-max-height')).toBe(`${window.innerHeight - 58}px`)
  })
  it('cancels pending dismissal when switching domains and dismisses over the brand', async () => {
    const { wrapper } = await setup()
    vi.useFakeTimers()
    try {
      await wrapper.get('[data-domain="商品"]').trigger('mouseenter')
      await wrapper.get('.erp-navigation').trigger('mouseleave')
      await wrapper.get('[data-domain="客户"]').trigger('mouseenter')
      await vi.advanceTimersByTimeAsync(200)
      expect(wrapper.get('.mega-panel').text()).toContain('客户信息')
      await wrapper.get('.erp-brand').trigger('mouseenter')
      expect(wrapper.find('.mega-panel').exists()).toBe(false)
    } finally { vi.useRealTimers() }
  })
  it('opens menus on hover and permits moving into the second level', async () => {
    const { wrapper } = await setup('/products')
    await wrapper.get('[data-domain="商品"]').trigger('mouseenter')
    expect(wrapper.get('.mega-panel').text()).toContain('产品管理')
    await wrapper.get('[data-domain="客户"]').trigger('mouseenter')
    expect(wrapper.get('.mega-panel').text()).toContain('客户信息')
    await wrapper.get('.erp-navigation').trigger('mouseleave')
    await wrapper.get('.erp-navigation').trigger('mouseenter')
    expect(wrapper.find('.mega-panel').exists()).toBe(true)
    vi.useFakeTimers()
    try {
      await wrapper.get('.erp-navigation').trigger('mouseleave')
      await vi.advanceTimersByTimeAsync(200)
      expect(wrapper.find('.mega-panel').exists()).toBe(false)
    } finally { vi.useRealTimers() }
  })
  it('offers close, close others and close all on tab context menus', async () => {
    const { wrapper, router } = await setup('/products')
    await router.push('/materials')
    await wrapper.findAll('.workspace-tab')[0]!.trigger('contextmenu', { clientX: 200, clientY: 70 })
    expect(wrapper.get('.tab-context-menu').text()).toContain('关闭页签')
    await wrapper.get('.tab-context-menu').findAll('button')[1]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/products')
    expect(wrapper.findAll('.workspace-tab')).toHaveLength(1)
    await wrapper.get('.workspace-tab').trigger('contextmenu')
    await wrapper.get('.tab-context-menu').findAll('button')[2]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/home')
    expect(wrapper.findAll('.workspace-tab')).toHaveLength(0)
  })
  it('does not remove tabs if navigation is blocked by unsaved changes', async () => {
    const { wrapper, router } = await setup('/products')
    router.beforeEach(() => false)
    await wrapper.get('.workspace-tab').trigger('contextmenu')
    await wrapper.get('.tab-context-menu').findAll('button')[2]!.trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/products')
    expect(wrapper.findAll('.workspace-tab')).toHaveLength(1)
  })
  it('keeps compact navigation and an accessible breadcrumb without a repeated brand strip', async () => {
    const { wrapper } = await setup('/products')
    expect(wrapper.get('nav[aria-label="面包屑"] h1').text()).toBe('产品管理')
    expect(wrapper.find('.page-heading__brand').exists()).toBe(false)
    expect(wrapper.find('nav[aria-label="主菜单"]').exists()).toBe(true)
    expect(wrapper.find('nav[aria-label="最近访问页面"]').exists()).toBe(true)
  })
  it('groups customer information and products under permission-gated customer management', async () => {
    const allowed = ref<string[] | null>(['customers.read'])
    const { wrapper } = await setup('/customers/info', allowed)
    expect(wrapper.get('.page-heading__trail').text()).toBe('客户/客户管理/客户信息')
    await wrapper.get('[data-domain="客户"]').trigger('click')
    expect(wrapper.get('.mega-panel').text()).toContain('客户管理')
    expect(wrapper.get('a[href="/customers/products"]').text()).toBe('客户商品')
    expect(wrapper.find('a[href="/customers/invoices"]').exists()).toBe(false)
    allowed.value = []; await nextTick()
    expect(wrapper.find('[data-domain="客户"]').exists()).toBe(false)
  })
  it('groups shipment management and statistics under shipping with permission gating', async () => {
    const allowed = ref<string[] | null>(['dashboard.read', 'dashboard.shipments.manage'])
    const { wrapper } = await setup('/shipping/statistics', allowed)
    expect(wrapper.get('[data-domain="发货"]').classes()).toContain('is-active')
    await wrapper.get('[data-domain="发货"]').trigger('click')
    expect(wrapper.get('.mega-panel').text()).toContain('发货管理')
    expect(wrapper.get('.mega-panel').text()).toContain('今日发货管理')
    expect(wrapper.get('.mega-panel').text()).toContain('待发货管理')
    expect(wrapper.get('.mega-panel').text()).toContain('发货统计')
    allowed.value = ['dashboard.read']; await nextTick()
    expect(wrapper.find('[data-domain="发货"]').exists()).toBe(false)
  })
  it('keeps monitoring, candidates and sync ahead of selection research after permission filtering', async () => {
    const allowed = ref<string[] | null>(null)
    const { wrapper } = await setup('/selection/candidates', allowed)
    await wrapper.get('[data-domain="选品"]').trigger('click')
    const titles = () => wrapper.findAll('.mega-panel a').map(link => link.text())
    expect(titles()).toEqual(['上新监控', '产品监控', '候选池', '鸥鹭同步', '搜产品', '潜力新品', '机会分析', '关键词研究'])
    allowed.value = ['watch.read', 'selection.read']
    await nextTick()
    await wrapper.get('[data-domain="选品"]').trigger('click')
    expect(titles()).toEqual(['上新监控', '候选池', '搜产品', '潜力新品', '机会分析', '关键词研究'])
  })
  it.each(['/product-monitoring', '/product-monitoring/example'])('groups monitoring under selection without granting other selection access: %s', async path => {
    const { wrapper, router } = await setup(path, ref(['monitoring.read']))
    expect(wrapper.find('[data-domain="产品监控"]').exists()).toBe(false)
    expect(wrapper.get('[data-domain="选品"]').classes()).toContain('is-active')
    await wrapper.get('[data-domain="选品"]').trigger('click')
    expect(wrapper.findAll('.mega-row h2').map(item => item.text())).toEqual(['☆选品管理'])
    expect(wrapper.findAll('.mega-panel a')).toHaveLength(1)
    expect(wrapper.get('.mega-panel a[href="/product-monitoring"]').text()).toBe('产品监控')
    await wrapper.get('.mega-panel a[href="/product-monitoring"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/product-monitoring')
  })
  it('navigates to the home page from the brand', async () => {
    const { wrapper, router } = await setup('/products')

    await wrapper.get('a.erp-brand[href="/home"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.path).toBe('/home')
  })

  it('groups existing permitted routes and closes the panel after navigating', async () => {
    const { wrapper, router } = await setup()
    await wrapper.get('[data-domain="商品"]').trigger('click')
    expect(wrapper.get('.mega-panel').text()).toContain('产品管理')
    expect(wrapper.get('.mega-panel').text()).toContain('辅料管理')
    expect(wrapper.get('.mega-panel').text()).not.toContain('辅料库存')
    expect(wrapper.get('.mega-panel').text()).not.toContain('导入')
    await wrapper.get('.mega-panel a[href="/materials"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/materials')
    expect(wrapper.find('.mega-panel').exists()).toBe(false)
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('辅料管理')
  })

  it('shows purchase management under products only to permitted users', async () => {
    const allowed = ref<string[] | null>(['dashboard.read', 'purchases.read'])
    const { wrapper, router } = await setup('/purchases/orders', allowed)
    expect(wrapper.find('[data-domain="采购"]').exists()).toBe(false)
    expect(wrapper.get('[data-domain="商品"]').classes()).toContain('is-active')
    expect(wrapper.get('.page-heading__trail').text()).toBe('商品/采购管理')
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('采购管理')
    await wrapper.get('[data-domain="商品"]').trigger('click')
    const panel = wrapper.get('.mega-panel')
    expect(panel.text()).not.toContain('采购看板')
    expect(panel.get('h2').text()).toContain('产品管理')
    expect(panel.get('a[href="/purchases/orders"]').text()).toBe('采购管理')
    expect(panel.text()).not.toContain('收货记录')
    await panel.get('a[href="/purchases/orders"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/purchases/orders')

    allowed.value = ['dashboard.read']
    await nextTick()
    expect(wrapper.find('[data-domain="商品"]').exists()).toBe(false)
  })

  it.each([
    ['/watch/stores', '上新监控'],
  ])('uses consistent selection labels for %s', async (path, title) => {
    const { wrapper } = await setup(path)
    expect(wrapper.get('.page-heading__trail').text()).toBe(`选品/${title}`)
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain(title)
    await wrapper.get('[data-domain="选品"]').trigger('click')
    expect(wrapper.get(`.mega-panel a[href="${path}"]`).text()).toBe(title)
    expect(wrapper.findAll('.mega-row')).toHaveLength(1)
    expect(wrapper.find('.mega-panel a[href="/watch/events"]').exists()).toBe(false)
    expect(wrapper.get('.mega-panel').text()).not.toContain('店铺监控')
  })

  it('keeps the purchase detail breadcrumb linked to purchase management', async () => {
    const { wrapper, router } = await setup('/purchases/orders/example')
    expect(wrapper.get('.page-heading__trail').text()).toBe('商品/采购管理/采购单详情')
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('采购管理')
    await wrapper.get('.page-heading__trail a[href="/purchases/orders"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/purchases/orders')
  })

  it('resets workspace scrolling on navigation without nesting navigation bars in the scroller', async () => {
    const { wrapper, router } = await setup('/products')
    const content = wrapper.get<HTMLElement>('#main-content').element
    expect(content.querySelector('.erp-header, .workspace-tabs, .page-heading')).toBeNull()
    content.scrollTop = 480
    content.scrollLeft = 100
    await router.push('/watch/stores')
    await nextTick()
    expect(content.scrollTop).toBe(0)
    expect(content.scrollLeft).toBe(0)
  })

  it('never exposes hidden routes or unauthorized groups and removes revoked tabs', async () => {
    const allowed = ref<string[] | null>(['dashboard.read', 'products.read'])
    const { wrapper } = await setup('/products', allowed)
    expect(wrapper.find('[data-domain="选品"]').exists()).toBe(false)
    await wrapper.get('[data-domain="商品"]').trigger('click')
    expect(wrapper.find('.mega-panel a[href="/products/new"]').exists()).toBe(false)
    expect(wrapper.find('.mega-panel a[href="/imports"]').exists()).toBe(false)
    allowed.value = ['dashboard.read']
    await nextTick()
    expect(wrapper.find('[data-domain="商品"]').exists()).toBe(false)
    expect(wrapper.find('.workspace-tab').exists()).toBe(false)
    expect(wrapper.find('.mega-panel').exists()).toBe(false)
  })

  it('maps detail pages to their parent and keeps tabs unique', async () => {
    const { wrapper, router } = await setup('/products/example/variants')
    expect(wrapper.get('[data-domain="商品"]').classes()).toContain('is-active')
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('产品管理')
    await router.push('/imports')
    await router.push('/products')
    expect(wrapper.findAll('.workspace-tab')).toHaveLength(2)
    await router.push('/inventory/ledger')
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('辅料管理')
  })

  it('shows material child pages as clickable third-level breadcrumbs', async () => {
    const { wrapper, router } = await setup('/inventory/ledger')
    const trail = wrapper.get('.page-heading__trail')
    expect(trail.text()).toContain('商品/辅料管理/库存流水')
    await trail.get('a[href="/materials"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/materials')

    await router.push('/imports')
    expect(wrapper.get('.page-heading__trail').text()).toContain('商品/辅料管理/导入')
    expect(wrapper.get('.workspace-tab.is-current').text()).toContain('辅料管理')
  })

  it('closes an active tab and navigates to another available page', async () => {
    const { wrapper, router } = await setup('/products')
    await router.push('/imports')
    await wrapper.get('button[aria-label="关闭辅料管理页签"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/products')
    await wrapper.get('button[aria-label="关闭产品管理页签"]').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/home')
    expect(wrapper.findAll('.workspace-tab')).toHaveLength(0)
  })

  it('supports keyboard entry, Escape focus restoration and outside dismissal', async () => {
    const { wrapper } = await setup()
    await wrapper.get('[data-domain="商品"]').trigger('keydown', { key: 'ArrowDown' })
    expect(document.activeElement).toBe(wrapper.get('.mega-panel a').element)
    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await nextTick()
    expect(wrapper.find('.mega-panel').exists()).toBe(false)
    expect(document.activeElement).toBe(wrapper.get('[data-domain="商品"]').element)
    await wrapper.get('[data-domain="选品"]').trigger('click')
    document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }))
    await nextTick()
    expect(wrapper.find('.mega-panel').exists()).toBe(false)
  })
})
