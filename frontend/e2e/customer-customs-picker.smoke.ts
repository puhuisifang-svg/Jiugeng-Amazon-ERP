import { expect, test } from '@playwright/test'

const user = {
  id: 'synthetic-operator', loginName: 'synthetic-operator', displayName: '合成验收',
  role: 'ADMIN', status: 'ENABLED', mustChangePassword: false,
  capabilities: ['customers.read', 'customers.write', 'products.read', 'products.write', 'products.export', 'dashboard.read'],
}
const parents = ['合成父体甲', '合成父体乙']
const items = Array.from({ length: 12 }, (_, i) => ({
  productId: 'p' + Math.floor(i / 6), productName: parents[Math.floor(i / 6)],
  skuCode: 'SYN-' + i, variantId: 'v' + i, skuName: '合成变体 ' + i, customs: null,
}))

test.beforeEach(async ({ page }) => {
  await page.addInitScript(account => {
    localStorage.setItem('jiugeng.session.user', JSON.stringify(account))
    localStorage.setItem('jiugeng.session.token', 'synthetic-token')
  }, user)
  await page.route('**/api/v1/**', route => {
    const request = route.request()
    const { pathname, searchParams } = new URL(request.url())
    if (request.method() !== 'GET') return route.abort()
    if (pathname.endsWith('/auth/me')) return route.fulfill({ json: user })
    if (pathname.endsWith('/customs-shippers')) return route.fulfill({ json: [{ id: 'syn', customerId: 'syn', prefix: 'SYN', name: '合成发货人' }] })
    if (pathname.endsWith('/products')) return route.fulfill({ json: parents.map((productName, i) => ({ id: 'p' + i, productName })) })
    if (pathname.endsWith('/product-customs')) {
      const size = Number(searchParams.get('size')), start = Number(searchParams.get('page')) * size
      return route.fulfill({ json: { items: items.slice(start, start + size), totalCount: items.length } })
    }
    return route.fulfill({ json: { items: [], totalCount: 0 } })
  })
})

test('customer sections restore focus to missing fields and keep the draft', async ({ page }) => {
  await page.goto('/customers/info')
  await page.getByRole('button', { name: '新增客户', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: '新增客户信息' })
  const name = dialog.getByPlaceholder('公司或客户名称')
  await expect(name).toBeFocused()
  await dialog.getByLabel('客户备注').fill('第一行\n第二行')
  await dialog.getByRole('button', { name: '出口资料' }).click()
  await dialog.getByRole('switch').click()
  const save = dialog.getByRole('button', { name: '保存', exact: true })
  await save.click()
  await expect(name).toBeFocused()
  await expect(dialog.getByLabel('客户备注')).toHaveValue('第一行\n第二行')
  await name.fill('合成客户')
  await save.click()
  await expect(dialog.getByLabel('出口公司名称')).toBeFocused()
  await expect(save).toBeInViewport()
})

test('customs SKU picker has one scroll area and accessible checkboxes at desktop and phone widths', async ({ page }) => {
  await page.goto('/compliance/customs')
  await page.getByRole('button', { name: '新建报关单据' }).click()
  await page.locator('select[aria-label="境内发货人"]').selectOption('syn', { force: true })
  await page.getByRole('button', { name: '选择产品 SKU' }).click()
  const picker = page.getByRole('dialog', { name: '选择产品 SKU' })
  const list = picker.getByRole('region', { name: '可滚动数据列表' })
  await expect(picker.locator('th[scope=rowgroup]')).toHaveCount(2)
  for (const width of [1280, 375]) {
    await page.setViewportSize({ width, height: 720 })
    await list.evaluate(element => { element.scrollTop = 0 })
    const choice = picker.getByLabel('选择 SYN-1', { exact: true })
    await choice.setChecked(width === 1280)
    await expect(choice).toBeInViewport()
    await expect.poll(() => picker.evaluate(dialog => {
      const elements = [dialog, ...dialog.querySelectorAll('.access-dialog-body,.table-viewport')]
      return elements.map(element => [element.scrollHeight > element.clientHeight + 1, element.scrollWidth > element.clientWidth + 1])
    })).toEqual([[false, false], [false, false], [true, false]])
    await list.evaluate(element => { element.scrollTop = element.scrollHeight })
    await expect(picker.getByLabel('选择 SYN-9')).toBeInViewport()
    await expect(picker.getByRole('searchbox')).toBeInViewport()
    await expect(picker.getByLabel('下一页')).toBeInViewport()
    await expect(picker.getByRole('button', { name: /添加所选/ })).toBeInViewport()
  }
})

test('SKU selection returns to the full declaration at the newly added items', async ({ page }) => {
  await page.setViewportSize({ width: 1280, height: 760 })
  await page.goto('/compliance/customs')
  await page.getByRole('button', { name: '新建报关单据' }).click()
  const editor = page.locator('.customs-document-editor')
  await editor.locator('select[aria-label="境内发货人"]').selectOption('syn', { force: true })
  const fba = editor.getByLabel('FBA 编号', { exact: true })
  await fba.fill('FBA-TEST1234')
  const scroll = editor.locator('.customs-document-scroll')
  const add = async (indexes: [number, ...number[]]) => {
    const firstNew = await editor.locator('.customs-item-row').count()
    await editor.getByRole('button', { name: '选择产品 SKU' }).click()
    const picker = page.getByRole('dialog', { name: '选择产品 SKU' })
    if (indexes[0] >= 10) await picker.getByLabel('下一页').click()
    for (const i of indexes) await picker.getByLabel('选择 SYN-' + i, { exact: true }).check()
    await picker.getByRole('button', { name: /添加所选/ }).click()
    await expect(picker).toHaveCount(0)
    await expect(fba).toBeVisible()
    await expect(fba).toHaveValue('FBA-TEST1234')
    await expect(editor.getByRole('button', { name: '展开商品明细' })).toBeVisible()
    await expect.poll(() => scroll.evaluate(el => el.scrollTop)).toBeGreaterThan(0)
    if (!firstNew) await expect(editor.locator('.customs-item-toolbar')).toBeInViewport({ ratio: 1 })
    const row = editor.locator('.customs-item-row').nth(firstNew)
    await expect(row.getByLabel(`商品 ${firstNew + 1} 成交数量`, { exact: true })).toBeInViewport({ ratio: 1 })
    await expect(row.locator('.line-product')).toBeInViewport({ ratio: 1 })
    await expect.poll(() => row.evaluate(el => {
      const header = el.closest('table')!.tHead!
      return el.getBoundingClientRect().top >= header.getBoundingClientRect().bottom
    })).toBe(true)
  }
  const scrollable = () => editor.evaluate(el => [el, ...el.querySelectorAll('*')].filter(e => {
    const style = getComputedStyle(e)
    return (e.scrollHeight > e.clientHeight + 1 && ['scroll', 'auto'].includes(style.overflowY)) ||
      (e.scrollWidth > e.clientWidth + 1 && ['scroll', 'auto'].includes(style.overflowX))
  }).map(e => e.classList.contains('customs-document-scroll') && e.scrollWidth <= e.clientWidth + 1))
  await add([0, 1, 2])
  await expect(editor.locator('.customs-item-row')).toHaveCount(3)
  await expect.poll(scrollable).toEqual([true])
  await expect(editor.getByLabel('商品 1 成交数量')).not.toBeFocused()
  await editor.getByRole('button', { name: '展开商品明细' }).click()
  await expect.poll(scrollable).toEqual([])
  await expect(editor.getByLabel('商品 3 总净重（kg）')).toBeInViewport()
  const quantity = editor.getByLabel('商品 1 成交数量')
  await quantity.pressSequentially('2.5')
  await expect(quantity).toHaveValue('2')
  await quantity.fill('20')
  const price = editor.getByLabel('商品 1 申报单价')
  await price.fill('10.5')
  await price.blur()
  await expect(price).toHaveValue('10.50')
  await expect(editor.locator('.customs-paper-total')).toContainText('210.00')
  await editor.getByRole('button', { name: '返回单据资料' }).click()
  await expect(fba).toBeInViewport()
  await expect.poll(() => scroll.evaluate(el => el.scrollTop)).toBe(0)
  await editor.getByRole('button', { name: '展开商品明细' }).click()
  await expect(quantity).toHaveValue('20')
  await add([3, 4, 5, 6, 7, 8, 9])
  await expect(editor.locator('.customs-item-row')).toHaveCount(10)
  await expect.poll(scrollable).toEqual([true])
  await expect(quantity).toHaveValue('20')
  await expect(price).toHaveValue('10.50')
  await scroll.evaluate(el => { el.scrollTop = el.scrollHeight })
  await expect(editor.getByLabel('商品 10 总净重（kg）')).toBeInViewport()
  await expect(editor.locator('.customs-items-table thead')).toBeInViewport()
  await expect(editor.getByRole('button', { name: '保存草稿' })).toBeInViewport()
  await page.setViewportSize({ width: 375, height: 740 })
  await add([10])
  await expect(editor.locator('.customs-item-row')).toHaveCount(11)
  await expect.poll(scrollable).toEqual([true])
  await expect(editor.getByRole('button', { name: '保存草稿' })).toBeInViewport()
})

test('customs validation groups the failed export and review by item and opens the right SKU', async ({ page }) => {
  const detail = '请完善后导出或标记已核对：商品1：品名、商品1：商品编号、商品1：申报要素、商品2：品名、商品2：商品编号、商品2：申报要素'
  const row = {
    id: 'synthetic-check', version: 2, documentNo: 'SYN-CHECK', status: 'DRAFT', itemCount: 2,
    fbaNo: 'FBA-SYN01', warehouse: 'SYN1', createdAt: '2026-10-01T00:00:00Z',
  }
  const fields = { customerId: 'syn', seller: '合成发货人', fbaNo: row.fbaNo, warehouse: row.warehouse, freight: 'USD/20' }
  const lines = ['SYN-COVER-BLUE', 'SYN-COVER-GRAY'].map(sku => ({
    sku, quantity: '10', unit: '件', price: '12.50', cartons: '1', grossWeight: '12', netWeight: '10',
  }))
  await page.route(/\/api\/v1\/customs-documents(?:[/?]|$)/, route => {
    const request = route.request()
    const path = new URL(request.url()).pathname
    if (path.endsWith('/export') || request.method() === 'PUT') return route.fulfill({ status: 400, json: { detail } })
    if (request.method() !== 'GET') return route.abort()
    if (path.endsWith('/' + row.id)) return route.fulfill({ json: { ...row, fields, items: lines } })
    return route.fulfill({ json: { items: [row], totalCount: 1 } })
  })
  await page.setViewportSize({ width: 1280, height: 760 })
  await page.goto('/compliance/customs')
  await page.getByRole('button', { name: '导出', exact: true }).click()
  await expect(page.locator('.check-product')).toHaveCount(2)
  await expect(page.locator('.check-product').last()).toContainText('SYN-COVER-GRAY')
  for (const name of [row.documentNo, '详情']) {
    await page.getByRole('button', { name, exact: true }).click()
    const viewer = page.getByRole('dialog', { name: '报关单据详情' })
    await expect(viewer.getByLabel('FBA 编号', { exact: true })).toBeDisabled()
    await expect(viewer.getByLabel('已人工核对本票资料')).toBeDisabled()
    await expect(viewer.getByRole('button', { name: /保存|选择产品 SKU|移除/ })).toHaveCount(0)
    await viewer.getByRole('button', { name: '查看', exact: true }).first().click()
    const line = page.locator('.customs-line-editor')
    await expect(line.locator('input').first()).toBeDisabled()
    await page.keyboard.press('Escape')
    await expect(line).toHaveCount(0)
    await page.keyboard.press('Escape')
    await expect(viewer).toHaveCount(0)
  }
  await page.getByRole('button', { name: '编辑', exact: true }).click()
  const editor = page.locator('.customs-document-editor')
  await expect(editor).toHaveAccessibleName('编辑报关单据')
  await expect(editor.getByLabel('FBA 编号', { exact: true })).toBeEditable()
  await editor.getByLabel('已人工核对本票资料').check()
  await editor.locator('.customs-document-scroll').evaluate(el => { el.scrollTop = 0 })
  await editor.getByRole('button', { name: '保存已核对资料' }).click()
  const checks = editor.locator('.customs-checks')
  await expect(checks).toBeInViewport({ ratio: 1 })
  await expect(checks.locator('.check-fields')).toHaveText(Array(2).fill('中文申报品名、商品编号（HS）、申报要素'))
  await expect(checks).not.toContainText('商品1：')
  await page.setViewportSize({ width: 375, height: 740 })
  await editor.locator('.customs-checkbar button').click()
  await editor.locator('.customs-checkbar button').click()
  await expect(checks).toBeInViewport({ ratio: 1 })
  expect(await editor.locator('.customs-document-scroll').evaluate(el => el.scrollWidth - el.clientWidth)).toBeLessThanOrEqual(1)
  await checks.getByRole('button', { name: '完善第 2 项商品资料' }).click()
  await expect(page.locator('.customs-line-editor input').first()).toHaveValue('SYN-COVER-GRAY')
})
