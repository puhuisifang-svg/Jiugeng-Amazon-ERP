import { expect, test, type Page, type Download } from '@playwright/test'
import { PDFDocument, PDFName, PDFRawStream, decodePDFRawStream, degrees } from 'pdf-lib'
import JSZip from 'jszip'
import { readFile } from 'node:fs/promises'

const user = { id: 'synthetic-pdf-ui', loginName: 'synthetic-pdf-ui', displayName: '合成验收', role: 'ADMIN', status: 'ENABLED', mustChangePassword: false, capabilities: ['tools.pdf.use'] }

async function pdf() {
  const doc = await PDFDocument.create()
  for (const rotation of [0, 90, 180]) { const page = doc.addPage([306, 432]); page.setCropBox(10, 10, 286, 412); page.setRotation(degrees(rotation)); page.drawText('Synthetic label', { x: 30, y: 300, size: 14 }) }
  return Buffer.from(await doc.save())
}
async function download(page: Page) {
  const ready = page.waitForEvent('download')
  await page.locator('.pdf-actions .primary').click()
  return ready
}
async function bytes(file: Download) { const path = await file.path(); expect(path).not.toBeNull(); return readFile(path!) }
async function expandSettings(page: Page) {
  const toggle = page.locator('.pdf-settings-toggle')
  if (await toggle.isVisible() && await toggle.getAttribute('aria-expanded') === 'false') await toggle.click()
}
for (const viewport of [{ width: 1280, height: 800 }, { width: 800, height: 600 }, { width: 360, height: 800 }]) {
  test(`PDF tools preserve names, output and compact controls at ${viewport.width}px`, async ({ page }, testInfo) => {
    await page.setViewportSize(viewport)
    const errors: string[] = [], unexpected: string[] = []
    page.on('pageerror', error => errors.push(error.message))
    await page.route(/^https?:\/\/[^/]+\/api\//, route => {
      if (new URL(route.request().url()).pathname === '/api/v1/auth/me') return route.fulfill({ json: user })
      unexpected.push(route.request().method()); return route.abort()
    })
    await page.addInitScript(account => { localStorage.setItem('jiugeng.session.user', JSON.stringify(account)); localStorage.setItem('jiugeng.session.token', 'synthetic-ui-fixture') }, user)
    await page.goto('/tools/pdf')
    const buffer = await pdf(), upload = { name: 'Synthetic.source.PDF', mimeType: 'application/pdf', buffer }
    await page.locator('input[type=file]').first().setInputFiles(upload)
    await expandSettings(page)
    await expect(page.locator('.pdf-settings select')).toHaveValue('merge')
    await page.locator('.pdf-settings select').selectOption('ranges', { force: true })
    await page.getByPlaceholder('例如：1-3,5,7-9').fill('1-2,2')
    await expect(page.locator('#pdf-split-summary')).toContainText('重复输出 1 页')
    const archive = await download(page)
    expect(archive.suggestedFilename()).toBe('Synthetic.source.zip')
    const zip = await JSZip.loadAsync(await bytes(archive))
    expect(Object.keys(zip.files)).toEqual(['Synthetic.source-001.pdf', 'Synthetic.source-002.pdf'])
    expect((await PDFDocument.load(await zip.file('Synthetic.source-001.pdf')!.async('uint8array'))).getPageCount()).toBe(2)
    // Open the native replacement for the page tool's select using its data-bound option.
    await page.locator('.pdf-settings select').selectOption('merge', { force: true })
    await expect(page.locator('.pdf-thumbnail canvas').first()).toBeVisible()
    await expect.poll(() => page.locator('.pdf-thumbnail canvas').first().evaluate(el => (el as HTMLCanvasElement).width)).toBeLessThanOrEqual(360)
    const extracted = await download(page)
    expect(extracted.suggestedFilename()).toBe(upload.name)
    expect((await PDFDocument.load(await bytes(extracted))).getPageCount()).toBe(2)

    await page.locator('.pdf-tabs button').nth(2).click()
    await page.locator('input[type=file]').first().setInputFiles(upload)
    await expandSettings(page)
    await expect(page.locator('.pdf-document-page .pdf-preview').first()).toHaveAttribute('aria-busy', 'false')
    await expect(page.locator('.pdf-document-page')).toHaveCount(3)
    await page.getByRole('button', { name: '＋文字', exact: true }).click()
    await page.locator('.layer-settings textarea').fill('中文合成标注\nSynthetic overlay')
    await expect.poll(() => page.locator('.pdf-text-canvas').evaluate(el => (el as HTMLCanvasElement).width)).toBeGreaterThan(0)
    await page.getByRole('button', { name: '复制', exact: true }).click()
    await expect(page.locator('.pdf-layer-list li')).toHaveCount(2)
    await page.getByRole('button', { name: '下移一层', exact: true }).click()
    // Verify the new zoom bounds, Ctrl-wheel handling and independent cross-page edits.
    const zoom = page.getByLabel('缩放比例')
    for (let n = 0; n < 4; n++) await page.getByRole('button', { name: '缩小页面', exact: true }).click()
    await expect(zoom).toHaveText('10%')
    await expect(page.getByRole('button', { name: '缩小页面', exact: true })).toBeDisabled()
    await page.getByRole('button', { name: '适合宽度', exact: true }).click()
    await page.getByRole('button', { name: '前往第1页', exact: true }).click()
    await page.locator('.pdf-document-scroll').hover()
    await page.keyboard.down('Control'); await page.mouse.wheel(0, -100); await page.keyboard.up('Control')
    await expect(zoom).toHaveText('110%')
    await page.getByRole('button', { name: '适合宽度', exact: true }).click()
    await page.getByRole('button', { name: '前往第1页', exact: true }).click()
    await page.locator('.pdf-layer-list button').first().click()
    await page.getByRole('button', { name: '复制到该页', exact: true }).click()
    await expect(page.getByLabel('编辑页码', { exact: true })).toHaveValue('2')
    await page.locator('.layer-settings textarea').fill('独立跨页副本')
    const copiedLayer = page.locator('.pdf-document-page').nth(1).locator('.pdf-layer')
    await copiedLayer.click(); await page.keyboard.press('Delete')
    await expect(copiedLayer).toHaveCount(0)
    await page.getByRole('button', { name: '前往第1页', exact: true }).click()
    await expect(page.locator('.pdf-layer-list li')).toHaveCount(2)
    await page.locator('.pdf-layer-list button').first().click()
    await page.getByRole('button', { name: '复制到该页', exact: true }).click()
    await expect(page.locator('.layer-settings textarea')).toHaveValue('中文合成标注\nSynthetic overlay')

    await expect(page.locator('.pdf-actions .primary')).toBeInViewport()
    if (viewport.width <= 850) await page.locator('.pdf-settings-toggle').click()
    await expect(page.locator('.pdf-document-page.is-active .pdf-stage')).toBeInViewport()
    await expect.poll(() => page.locator('.pdf-document-page.is-active .pdf-preview > canvas').evaluate(el => (el as HTMLCanvasElement).width)).toBeGreaterThan(0)
    await expect(page.locator('.pdf-document-page.is-active .pdf-preview')).toHaveAttribute('aria-busy', 'false')
    await page.screenshot({ path: testInfo.outputPath(`pdf-editor-${viewport.width}.png`) })
    const edited = await download(page)
    expect(edited.suggestedFilename()).toBe(upload.name)
    const output = await PDFDocument.load(await bytes(edited))
    expect(output.getPageCount()).toBe(3)
    expect(output.getPage(1).getRotation().angle).toBe(90)
    expect(output.getPage(0).node.Resources()?.toString()).toContain('/Image')
    expect(output.getPage(1).node.Resources()?.toString()).toContain('/Image')

    const imageFixtures = await page.evaluate(() => {
      const canvas = document.createElement('canvas'); canvas.width = 64; canvas.height = 48
      const ctx = canvas.getContext('2d')!; ctx.fillStyle = '#4382bf'; ctx.fillRect(8, 8, 32, 24)
      return { png: canvas.toDataURL('image/png').split(',')[1]!, jpg: canvas.toDataURL('image/jpeg').split(',')[1]! }
    })
    const png = Buffer.from(imageFixtures.png, 'base64'), jpg = Buffer.from(imageFixtures.jpg, 'base64')
    await page.locator('.pdf-tabs button').nth(1).click()
    await page.locator('input[type=file]').first().setInputFiles([{ name: 'First.png', mimeType: 'image/png', buffer: png }, { name: 'Second.jpg', mimeType: 'image/jpeg', buffer: jpg }])
    await page.locator('.pdf-image-card').nth(1).getByRole('button', { name: '前移' }).click()
    await expandSettings(page)
    await expect(page.locator('.pdf-settings select').first()).toHaveValue('original')
    const pictures = await download(page)
    expect(pictures.suggestedFilename()).toBe('Second.pdf')
    const imagePdf = await PDFDocument.load(await bytes(pictures))
    expect(imagePdf.getPageCount()).toBe(2)
    const originalJpeg = imagePdf.context.enumerateIndirectObjects().find(([, obj]) =>
      obj instanceof PDFRawStream && obj.dict.get(PDFName.of('Filter')) === PDFName.of('DCTDecode'))
    expect(Buffer.from((originalJpeg![1] as PDFRawStream).getContents()).equals(jpg)).toBe(true)
    expect(imagePdf.getPage(0).getWidth()).toBeCloseTo(64 * 72 / 96)
    expect(imagePdf.getPage(0).getHeight()).toBeCloseTo(48 * 72 / 96)
    expect(imagePdf.catalog.getOrCreateViewerPreferences().getPrintScaling()).toBe('None')

    await page.locator('.pdf-tabs button').nth(3).click()
    await expect(page.locator('.pdf-settings input[type=number]')).toHaveValue('0')
    await expect(page.locator('.pdf-settings select')).toHaveValue('false')
    await page.locator('input[type=file]').first().setInputFiles(upload)
    await expect(page.locator('.pdf-actions .primary')).toBeEnabled()
    await expect(page.locator('.pdf-document-page .pdf-preview').first()).toHaveAttribute('aria-busy', 'false')
    await expect(page.locator('.pdf-document-page')).toHaveCount(3)
    const label = await download(page)
    expect(label.suggestedFilename()).toBe(upload.name)
    const labels = await PDFDocument.load(await bytes(label))
    expect(labels.getPageCount()).toBe(3)
    for (const item of labels.getPages()) { expect(item.getWidth()).toBeCloseTo(100 * 72 / 25.4); expect(item.getHeight()).toBeCloseTo(100 * 72 / 25.4) }
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await expect(page.locator('.pdf-actions .primary')).toBeInViewport()
    await expect(page.locator('.pdf-document-page .pdf-preview').first()).toHaveAttribute('aria-busy', 'false')
    await page.screenshot({ path: testInfo.outputPath(`pdf-label-${viewport.width}.png`) })
    expect(unexpected).toEqual([]); expect(errors).toEqual([])
  })
}

test('all 15 pages remain selectable and distant editor pages release their canvas', async ({ page }) => {
  await page.route(/^https?:\/\/[^/]+\/api\//, route => new URL(route.request().url()).pathname === '/api/v1/auth/me' ? route.fulfill({ json: user }) : route.abort())
  await page.addInitScript(account => { localStorage.setItem('jiugeng.session.user', JSON.stringify(account)); localStorage.setItem('jiugeng.session.token', 'synthetic-ui-fixture') }, user)
  const doc = await PDFDocument.create()
  for (let index = 0; index < 15; index++) doc.addPage(index === 1 ? [450, 300] : [300, 450]).drawText(`Synthetic page ${index + 1}`, { x: 20, y: 200 })
  const upload = { name: 'Synthetic15.pdf', mimeType: 'application/pdf', buffer: Buffer.from(await doc.save()) }
  await page.goto('/tools/pdf')
  await page.locator('input[type=file]').first().setInputFiles(upload)
  await expect(page.locator('.pdf-thumbnail')).toHaveCount(15)
  const grid = page.locator('.pdf-thumbnail-grid')
  const mark = grid.locator('.page-check').first()
  for (const [width, columns] of [[1680, 8], [1280, 6], [800, 4], [360, 2]] as const) {
    await page.setViewportSize({ width, height: 800 })
    await expect.poll(() => grid.evaluate(el => getComputedStyle(el).gridTemplateColumns.split(' ').length)).toBe(columns)
    expect(await mark.evaluate(el => {
      const outer = el.getBoundingClientRect(), inner = el.querySelector('svg')!.getBoundingClientRect()
      return Math.max(Math.abs(outer.left + outer.right - inner.left - inner.right), Math.abs(outer.top + outer.bottom - inner.top - inner.bottom))
    })).toBeLessThan(1)
    expect(await grid.evaluate(el => el.scrollWidth <= el.clientWidth + 1)).toBe(true)
    const tops = await grid.locator('.page-check').evaluateAll(elements => elements.slice(0, 2).map(el => el.getBoundingClientRect().top))
    expect(Math.abs(tops[0]! - tops[1]!)).toBeLessThan(1)
  }
  await page.setViewportSize({ width: 1280, height: 800 })
  await expect(page.getByRole('button', { name: '下一组', exact: true })).toHaveCount(0)
  const last = page.getByRole('button', { name: '选择第15页', exact: true })
  await last.click(); await expect(last).toHaveAttribute('aria-pressed', 'false')
  await last.click(); await expect(last).toHaveAttribute('aria-pressed', 'true')
  await page.locator('.pdf-tabs button').nth(2).click()
  await page.locator('input[type=file]').first().setInputFiles(upload)
  await expect(page.locator('.pdf-document-page')).toHaveCount(15)
  const pages = page.locator('.pdf-document-page')
  await expect.poll(() => pages.first().locator('.pdf-preview canvas').evaluate(el => (el as HTMLCanvasElement).width)).toBeGreaterThan(0)
  await page.getByRole('button', { name: '前往第15页', exact: true }).click()
  await expect(page.getByLabel('编辑页码', { exact: true })).toHaveValue('15')
  await expect.poll(() => pages.last().locator('.pdf-preview canvas').evaluate(el => (el as HTMLCanvasElement).width)).toBeGreaterThan(0)
  await expect.poll(() => pages.first().locator('.pdf-preview canvas').evaluate(el => (el as HTMLCanvasElement).width)).toBe(0)
})

test('keeps the inserted bar pattern at full resolution across different page rotations', async ({ page }) => {
  await page.route(/^https?:\/\/[^/]+\/api\//, route => new URL(route.request().url()).pathname === '/api/v1/auth/me' ? route.fulfill({ json: user }) : route.abort())
  await page.addInitScript(account => { localStorage.setItem('jiugeng.session.user', JSON.stringify(account)); localStorage.setItem('jiugeng.session.token', 'synthetic-ui-fixture') }, user)
  await page.goto('/tools/pdf')
  await page.locator('.pdf-tabs button').nth(2).click()
  await page.locator('input[type=file]').first().setInputFiles({ name: 'Label.pdf', mimeType: 'application/pdf', buffer: await pdf() })
  await expect(page.locator('.pdf-document-page')).toHaveCount(3)
  const bars = await page.evaluate(() => {
    const canvas = document.createElement('canvas')
    canvas.width = 1200; canvas.height = 240
    const ctx = canvas.getContext('2d')!
    ctx.fillStyle = 'white'; ctx.fillRect(0, 0, 1200, 240)
    ctx.fillStyle = 'black'
    for (let x = 20; x < 1180; x += 4) ctx.fillRect(x, 0, 1, 240)
    return canvas.toDataURL('image/png').split(',')[1]!
  })
  await page.locator('input[type=file]').nth(1).setInputFiles({ name: 'Pattern.png', mimeType: 'image/png', buffer: Buffer.from(bars, 'base64') })
  await page.locator('.layer-settings input[type=range]').fill('0.6')
  await page.getByRole('button', { name: '复制到该页', exact: true }).click()
  await expect(page.locator('.pdf-layer.image')).toHaveCount(2)
  for (const layer of await page.locator('.pdf-layer.image').all()) {
    const box = await layer.boundingBox()
    expect(box!.width / box!.height).toBeCloseTo(5, 1)
  }
  const output = await PDFDocument.load(await bytes(await download(page)))
  const streams = output.context.enumerateIndirectObjects().map(([, obj]) => obj).filter((obj): obj is PDFRawStream =>
    obj instanceof PDFRawStream && obj.dict.get(PDFName.of('Subtype')) === PDFName.of('Image'))
  expect(streams).toHaveLength(1)
  const pixels = decodePDFRawStream(streams[0]!).decode()
  const row = Buffer.alloc(1200 * 3, 255)
  for (let x = 20; x < 1180; x += 4) row.fill(0, x * 3, x * 3 + 3)
  expect(Buffer.from(pixels).equals(Buffer.concat(Array(240).fill(row)))).toBe(true)
})
