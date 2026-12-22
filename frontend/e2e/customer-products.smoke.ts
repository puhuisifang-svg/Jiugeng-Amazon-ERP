import { expect, test, type Locator } from '@playwright/test'

const operator = {
  id: 'syn-operator', loginName: 'syn-operator', displayName: '合成验收', status: 'ENABLED', role: 'ADMIN',
  mustChangePassword: false, capabilities: ['customers.read', 'customers.write', 'products.read', 'orders.write'],
}

async function scrollAreas(root: Locator) {
  return root.evaluate(el => [el, ...el.querySelectorAll('*')].filter(node => {
    const style = getComputedStyle(node)
    return node.clientWidth > 1 && node.clientHeight > 1 && (
      (/auto|scroll/.test(style.overflowX) && node.scrollWidth > node.clientWidth + 1)
      || (/auto|scroll/.test(style.overflowY) && node.scrollHeight > node.clientHeight + 1))
  }).map(node => ({ name: node.classList[0], horizontal: node.scrollWidth > node.clientWidth + 1 })))
}

test('customer products keep actions in view, preserve edits and scroll only the product rows', async ({ page }) => {
  const customer = { id: 'syn-c', name: '合成客户', defaultCustomer: true, status: 'ACTIVE' }
  const groups = Array.from({ length: 12 }, (_, i) => ({
    productId: 'p' + i, parentName: i === 2 ? '合成长父体名称'.repeat(12) : '合成父体 ' + i, totalChildCount: 1, items: [{
      sourceStatus: 'ACTIVE',
      product: {
        id: 'cp' + i, productId: 'p' + i, variantId: 'v' + i, customerId: customer.id, customerName: customer.name,
        customerStatus: 'ACTIVE', status: 'ACTIVE', productName: '合成子体 ' + i, priceUnit: '件',
        supplyPrice: null, skuCode: 'SYN-' + i, requirements: '独立包装\n贴外箱标', version: 1,
      },
    }],
  }))
  const skus = groups.map((g, i) => ({
    productId: g.productId, productName: g.parentName, variant: { id: 'v' + i, variantName: '合成子体 ' + i, imageAssetId: 'syn-pic-' + i },
  }))
  const writes: string[] = [], lookups: string[] = []
  await page.addInitScript(user => {
    localStorage.setItem('jiugeng.session.user', JSON.stringify(user))
    localStorage.setItem('jiugeng.session.token', 'synthetic-token')
  }, operator)
  await page.route('**/api/v1/**', route => {
    const request = route.request(), path = new URL(request.url()).pathname
    if (request.method() !== 'GET') {
      writes.push(path)
      if (request.method() === 'PUT' && path.endsWith('/customers/products/cp8')) {
        const next = request.postDataJSON()
        Object.assign(groups[8]!.items[0]!.product, next)
        return route.fulfill({ json: groups[8]!.items[0]!.product })
      }
      return route.abort()
    }
    if (path.includes('/catalog-images/syn-pic-')) return route.fulfill({
      contentType: 'image/svg+xml', body: '<svg xmlns="http://www.w3.org/2000/svg" width="32" height="32"><circle cx="16" cy="16" r="12" fill="#5087aa"/></svg>',
    })
    if (path.endsWith('/customers/products/customs-options')) return route.fulfill({ json: [
      { chinaCode: '1234567890', nameZh: '合成靠垫' }, { chinaCode: '1234567890', nameZh: '合成桌垫' },
    ] })
    if (path.endsWith('/customers/products/customs-history')) {
      const params = new URL(request.url()).searchParams
      lookups.push([params.get('hsCode'), params.get('nameZh')].join('/'))
      return route.fulfill({ json: { items: [{
        id: 'syn-source', customerName: '合成来源', productName: '合成来源商品', skuCode: 'SYN-SRC',
        status: 'ACTIVE', updatedAt: '2026-12-21T00:00:00Z',
        customs: { chinaCode: '1234567890', nameZh: '合成桌垫', measurementUnit: '千克/件',
          elementFields: [{ key: 'brandType', label: '品牌类型' }], elements: { brandType: '历史品牌' } },
      }], totalCount: 1, page: 0, size: 20 } })
    }
    if (path.endsWith('/hs-declaration-schemas/1234567890')) return route.fulfill({ json: {
      code: '1234567890', measurementUnit: '千克', fields: [{ key: 'brandType', label: '品牌类型' }], sourceUrl: '', stale: false,
    } })
    if (path.endsWith('/auth/me')) return route.fulfill({ json: operator })
    if (path.endsWith('/customers')) return route.fulfill({ json: { items: [customer], totalCount: 1 } })
    if (path.endsWith('/products/groups')) return route.fulfill({ json: { items: groups, totalCount: 12, totalChildCount: 12 } })
    if (path.endsWith('/products/skus')) return route.fulfill({ json: { items: skus, totalCount: skus.length } })
    if (path.endsWith('/products')) return route.fulfill({ json: groups.map(g => ({ id: g.productId, productName: g.parentName })) })
    return route.fulfill({ json: { variants: [] } })
  })
  await page.setViewportSize({ width: 1280, height: 760 })
  await page.goto('/customers/products')
  const workspace = page.locator('.customer-products-workspace')
  await expect(workspace.getByRole('button', { name: '收起本页' })).toBeVisible()
  const list = workspace.locator('.customer-product-tree')
  await expect(list.locator('.tree-child')).toHaveCount(12)
  expect(await list.locator('.tree-parent').first().evaluate(el => el.clientHeight)).toBeLessThanOrEqual(40)
  const row = list.locator('.tree-child').nth(8)
  await row.getByRole('checkbox').check()
  await row.getByRole('button', { name: '编辑', exact: true }).click()
  const dialog = page.locator('.customer-product-dialog')
  await dialog.locator('.edit-requirements textarea').fill('分装\n核对数量')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(row.locator('.business-note')).toHaveText('分装\n核对数量')
  await expect(row).toBeInViewport()
  await expect(row.getByRole('checkbox')).toBeChecked()
  await workspace.getByRole('button', { name: '清空已选' }).click()
  await expect(workspace.getByRole('button', { name: '批量下客户订单' })).toBeDisabled()
  await page.setViewportSize({ width: 390, height: 780 })
  await expect.poll(() => scrollAreas(workspace)).toEqual([{ name: 'table-viewport', horizontal: false }])
  expect(await list.locator('.tree-parent').nth(2).evaluate(el => el.clientHeight)).toBeLessThanOrEqual(40)
  await workspace.getByRole('button', { name: '新增客户商品' }).click()
  await dialog.getByRole('button', { name: /选择产品 SKU/ }).click()
  const picker = page.getByRole('dialog', { name: '选择产品 SKU', exact: true })
  await picker.getByRole('button', { name: '全选本页' }).click()
  await expect.poll(() => scrollAreas(picker)).toEqual([{ name: 'sku-picker-table', horizontal: false }])
  await picker.locator('tbody tr').last().scrollIntoViewIfNeeded()
  await expect(picker.getByRole('searchbox')).toBeInViewport()
  await picker.getByRole('button', { name: '确认选择' }).click()
  await expect(dialog.getByLabel('商品1SKU编码')).toBeFocused()
  await expect.poll(() => scrollAreas(dialog)).toEqual([{ name: 'business-dialog-fields', horizontal: false }])
  await dialog.getByLabel('商品12特殊需求').fill('多行\n要求')
  await expect(dialog.getByRole('button', { name: '报关资料' })).toBeInViewport()
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
  await dialog.getByRole('button', { name: '报关资料' }).click()
  const section = dialog.locator('.customer-customs-pane')
  await expect(section.getByRole('img', { name: '合成子体 0', exact: true })).toBeVisible()
  await section.getByRole('button', { name: '选择已有 HS 和品名' }).click()
  const options = page.getByRole('dialog', { name: '选择已有 HS 和品名' })
  await options.getByRole('searchbox').fill('桌垫')
  await options.getByRole('radio').check()
  await options.getByRole('button', { name: '确认使用' }).click()
  const review = page.getByRole('dialog', { name: '核对历史报关资料' })
  await expect(review.getByLabel('品牌类型')).toHaveValue('历史品牌')
  await expect(review.getByRole('button', { name: '确认带入' })).toBeDisabled()
  await review.getByRole('button', { name: '暂不带入' }).click()
  await expect(section.getByLabel('品名', { exact: true })).toHaveValue('合成桌垫')
  await expect(section.getByLabel('计量单位')).toHaveValue('千克')
  await expect(section.getByLabel('品牌类型')).toHaveValue('')
  await section.getByRole('button', { name: '选择已有 HS 和品名' }).click()
  await options.getByRole('radio', { name: /合成桌垫/ }).check()
  await options.getByRole('button', { name: '确认使用' }).click()
  await expect(review.getByLabel('品牌类型')).toHaveValue('历史品牌')
  expect(lookups).toEqual(['1234567890/合成桌垫', '1234567890/合成桌垫'])
  await review.getByLabel('品牌类型').fill('合成品牌')
  await review.getByLabel('已核对，可带入').check()
  await review.getByRole('button', { name: '确认带入' }).click()
  await expect(section.getByLabel('计量单位')).toHaveValue('千克/件')
  await expect(section.getByLabel('品牌类型')).toHaveValue('合成品牌')
  await section.getByRole('combobox').click()
  await page.getByRole('option', { name: '2. 合成子体 1', exact: true }).click()
  await expect(section.getByRole('img', { name: '合成子体 1', exact: true })).toBeVisible()
  await expect(section.getByLabel('品名', { exact: true })).toHaveValue('')
  await section.getByRole('combobox').click()
  await page.getByRole('option', { name: '1. 合成子体 0', exact: true }).click()
  await expect(section.getByLabel('品牌类型')).toHaveValue('合成品牌')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
  expect(writes).toEqual(['/api/v1/customers/products/cp8'])
})
