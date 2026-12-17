import { expect, test } from '@playwright/test'

// The home page also loads purchase styles. A cold start on the management route
// alone cannot detect styles that accidentally turn the table into a grid.
for (const scope of ['pending', 'today']) {
  test(`home → ${scope} shipments retains aligned columns across both lanes`, async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 })
    const errors: string[] = []
    page.on('pageerror', e => errors.push(e.message))
    const user = { id: 'syn-user', loginName: 'synthetic', displayName: '合成验收', role: 'ADMIN', status: 'ENABLED',
      mustChangePassword: false, capabilities: ['dashboard.read', 'products.read', 'dashboard.shipments.manage', 'purchases.read'] }
    const day = '2026-12-16'
    const rows = Array.from({ length: 20 }, (_, i) => ({
      productId: 'syn-product', productCode: 'SYN-' + i, productName: '合成商品 ' + i, id: 'syn-' + i, variantId: 'syn-sku',
      quantity: i % 2 ? 40 : 20, quantityUnit: i % 2 ? '件' : 'SET', boxCount: i % 2 ? 1 : 20, version: 0,
      customerProduct: { id: 'syn-cp', customerName: '合成客户', customerProductCode: 'SYN-CP' }, latestShipAt: day + 'T15:59:00Z',
    }))
    const data = (pending: boolean, foreign: boolean) => rows.map(row => ({
      ...row, ...(pending ? { plannedShipDate: day, status: 'PENDING' } : { shipDate: day, status: 'ACTIVE' }),
      shipmentType: foreign ? 'FBA' : 'DOMESTIC',
      fba: foreign ? { batch: { id: 'syn-batch', details: { warehouse: '合成仓', merchant: '合成店铺' } }, unitsPerBox: 10 } : null,
    }))
    await page.addInitScript(account => {
      localStorage.setItem('jiugeng.session.user', JSON.stringify(account))
      localStorage.setItem('jiugeng.session.token', 'synthetic-session')
    }, user)
    await page.route('**/api/v1/**', route => {
      const { pathname, searchParams } = new URL(route.request().url())
      if (pathname.endsWith('/purchases/manage/shipment-summaries')) return route.fulfill({ json: {} })
      if (route.request().method() !== 'GET') { errors.push('Unexpected write to ' + pathname); return route.abort() }
      if (pathname.endsWith('/auth/me')) return route.fulfill({ json: user })
      if (pathname.endsWith('/products')) return route.fulfill({ json: [{ id: 'syn-product', variants: [] }] })
      if (pathname.endsWith('/documents') || pathname.includes('shipment-documents')) return route.fulfill({ json: [] })
      if (pathname.endsWith('-shipments')) {
        const items = data(pathname.endsWith('/pending-shipments'), searchParams.get('shipmentType') === 'FBA')
        return route.fulfill({ json: { items, totalCount: 20, totalElements: 20, totalPages: 1, size: 20, page: 0, businessDate: day } })
      }
      return route.fulfill({ json: { items: [], totalCount: 0, total: 0, businessDate: day } })
    })
    await page.goto('/home')
    await page.locator(`#tab-${scope}-shipments`).click()
    await page.locator(`a[href="/dashboard-maintenance/${scope}-shipments"]`).first().click()
    const table = page.locator('.shipping-maintenance .table-viewport table')
    for (const foreign of [false, true]) {
      if (foreign) await page.locator('.shipment-tab.is-foreign').click()
      await expect(table.locator('tbody tr')).toHaveCount(20)
      await expect(table).toContainText(foreign ? '合成店铺' : '合成客户')
      if (foreign) await expect(table).not.toContainText('合成仓')
      await expect(table).toHaveCSS('display', 'table')
      await table.locator('tbody tr').nth(12).scrollIntoViewIfNeeded()
      const aligned = await table.evaluate((element: HTMLTableElement) => {
        const header = element.tHead!.rows[0]!.cells
        const left = (cell: Element) => cell.getBoundingClientRect().left
        return Array.from(element.tBodies[0]!.rows).every(row => {
          const metrics = row.querySelectorAll('.number-col strong')
          return Math.abs(left(row.querySelector('.shipment-stats')!) - left(header[4]!)) < 1
            && Math.abs(left(row.cells[row.cells.length - 1]!) - left(header[header.length - 1]!)) < 1
            && Math.abs(metrics[0]!.getBoundingClientRect().top - metrics[1]!.getBoundingClientRect().top) < 1
        })
      })
      expect(aligned).toBe(true)
      const exportImage = page.locator('.shipment-tools .shipment-export-button')
      await expect(exportImage).toBeDisabled()
      await page.getByLabel('全选本页可处理记录').check()
      await expect(page.locator('.selection-summary')).toContainText('400 件')
      await expect(page.locator('.selection-summary')).toContainText('200 套')
      await exportImage.click()
      const preview = page.getByRole('dialog', { name: '发货图片导出预览' })
      await expect(preview.getByRole('alert')).toContainText('20 条产品图片不可用')
      await expect(preview.locator('img')).toHaveJSProperty('naturalWidth', foreign ? 2322 : 1600)
      const [download] = await Promise.all([page.waitForEvent('download'), preview.getByRole('link', { name: '下载图片' }).click()])
      expect(download.suggestedFilename()).toBe((foreign ? '国外' : '') + (scope === 'pending' ? '待发货' : '今日发货') + '清单_' + day + '.png')
      expect(await download.failure()).toBeNull()
      await page.keyboard.press('Escape')
      await expect(preview).toHaveCount(0)
      await page.locator('.shipment-batch-action').click()
      await expect(page.locator('.batch-entry')).toHaveCount(20)
      await page.getByRole('button', { name: '取消', exact: true }).click()
    }
    expect(errors).toEqual([])
  })
}
