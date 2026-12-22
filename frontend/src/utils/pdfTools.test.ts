// @vitest-environment node
import { describe, expect, it } from 'vitest'
import { PDFDocument, PDFArray, PDFName, PDFRawStream, decodePDFRawStream, degrees, rgb } from 'pdf-lib'
import { ensurePrintable, imagesToPdf, loadPdf, MM, overlayPdf, pageGroups, splitPdf, squareLabels, visiblePageBox } from './pdfTools'
const png = Uint8Array.from(Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII=', 'base64'))
async function fixture() {
  const doc = await PDFDocument.create()
  for (const rotation of [0,90,180,270]) { const page = doc.addPage([306,432]); page.setRotation(degrees(rotation)); page.drawRectangle({x:10,y:20,width:100,height:200,color:rgb(1,0,0)}) }
  return doc.save()
}
describe('browser PDF tools', () => {
  it('leaves vector bars intact in an unscaled square and preserves empty pages', async () => {
    const src = await PDFDocument.create()
    const side = 100 * MM
    const page = src.addPage([side, side])
    for (const x of [0, 5, 10, side - 1]) page.drawRectangle({ x, y: 30, width: 1, height: 80 })
    src.addPage([side, side])
    const bytes = await src.save()
    const out = await PDFDocument.load(await squareLabels(bytes))
    expect(out.getPageCount()).toBe(2)
    const resources = out.getPage(0).node.Resources()!
    expect(resources.toString()).toContain('EmbeddedPdfPage')
    function matrices(doc: PDFDocument) {
      const ops = (doc.getPage(0).node.Contents() as PDFArray).lookup(0, PDFRawStream)
      return Buffer.from(decodePDFRawStream(ops).decode()).toString().split('\n')
        .filter(line => line.endsWith(' cm')).map(line => line.split(' ').slice(0, 6).map(Number))
    }
    expect(matrices(out)).toHaveLength(4)
    for (const matrix of matrices(out)) expect(matrix).toEqual([1, 0, 0, 1, 0, 0])
    expect(out.getPage(1).node.Contents()).toBeUndefined()
    const padded = await PDFDocument.load(await squareLabels(bytes, 2))
    expect(matrices(padded)[0]![4]).toBeCloseTo(2 * MM, 8)
    expect(matrices(padded)[2]![0]).toBeCloseTo(.96, 8)
    expect(matrices(padded)[2]![3]).toBeCloseTo(.96, 8)
  })
  it('uses the visible intersection for offset and oversized crop boxes', async () => {
    const doc = await PDFDocument.create()
    const page = doc.addPage([300, 400])
    page.setCropBox(-10, 20, 400, 410)
    expect(visiblePageBox(page)).toEqual({ x: 0, y: 20, width: 300, height: 380 })
  })
  it('refuses XFA before pdf-lib can remove form-based labels', async () => {
    const doc = await PDFDocument.create()
    doc.addPage()
    doc.catalog.set(PDFName.of('AcroForm'), doc.context.obj({ Fields: [], XFA: [] }))
    expect(() => ensurePrintable(doc)).toThrow('交互表单')
    expect(doc.catalog.AcroForm()!.has(PDFName.of('XFA'))).toBe(true)
  })
  it('embeds the original image once even when copied onto rotated pages', async () => {
    const src = await fixture()
    const image = { bytes: png, format: 'png' as const }
    const output = await PDFDocument.load(await overlayPdf(src, [0, 1, 2, 3].map(page => ({
      page, image, placement: { x: .1, y: .3, width: .3, height: .15 },
    }))))
    const images = output.context.enumerateIndirectObjects().filter(([, obj]) =>
      obj instanceof PDFRawStream && obj.dict.get(PDFName.of('Subtype')) === PDFName.of('Image'))
    expect(images).toHaveLength(1)
    expect(output.catalog.getOrCreateViewerPreferences().getPrintScaling()).toBe('None')
  })
  it('validates ranges and keeps requested order, including Chinese separators', () => {
    expect(pageGroups('3-4，1', 4)).toEqual([[2,3],[0]])
    for (const input of ['', '0', '3-1', '1-5', '1,,2', 'NaN', '1.5']) expect(() => pageGroups(input, 4)).toThrow()
  })
  it('splits actual pages without changing dimensions or rotation', async () => {
    const files = await splitPdf(await fixture(), [[2,0],[1]])
    const first = await PDFDocument.load(files[0]!)
    expect(first.catalog.getOrCreateViewerPreferences().getPrintScaling()).toBe('None')
    expect(first.getPageCount()).toBe(2)
    expect(first.getPage(0).getRotation().angle).toBe(180)
    expect(first.getPage(1).getSize()).toEqual({ width:306, height:432 })
    expect((await PDFDocument.load(files[1]!)).getPageCount()).toBe(1)
    await expect(splitPdf(await fixture(), [[4]])).rejects.toThrow()
  })
  it('converts every rotated page to exactly 100mm square, keeps vector content and disables print scaling', async () => {
    const doc = await PDFDocument.load(await squareLabels(await fixture(), 2))
    expect(doc.getPageCount()).toBe(4)
    for (const page of doc.getPages()) {
      expect(page.getWidth()).toBeCloseTo(100*MM, 6)
      expect(page.getHeight()).toBeCloseTo(100*MM, 6)
      expect(page.getRotation().angle).toBe(0)
      expect(page.node.Resources()?.toString()).toContain('/EmbeddedPdfPage')
    }
    expect(doc.catalog.getOrCreateViewerPreferences().getPrintScaling()).toBe('None')
    await expect(squareLabels(await fixture(), 51)).rejects.toThrow()
  })
  it('generates one page per image with selected paper, orientation and margin', async () => {
    const original = await PDFDocument.load(await imagesToPdf([{ bytes: png, format: 'png' }], 'original', false))
    expect(original.getPage(0).getSize()).toEqual({ width: .75, height: .75 })
    expect(original.catalog.getOrCreateViewerPreferences().getPrintScaling()).toBe('None')
    const doc = await PDFDocument.load(await imagesToPdf([{bytes:png,format:'png'},{bytes:png,format:'png'}], 'a4', true, 5))
    expect(doc.getPageCount()).toBe(2)
    expect(doc.getPage(0).getWidth()).toBeCloseTo(297*MM)
    expect(doc.getPage(0).getHeight()).toBeCloseTo(210*MM)
    await expect(imagesToPdf([], 'a4', false, 0)).rejects.toThrow()
    await expect(imagesToPdf([{bytes:png,format:'png'}], 'square', false, NaN)).rejects.toThrow()
  })
  it('overlays only the selected page and preserves original rotation', async () => {
    const doc = await PDFDocument.load(await overlayPdf(await fixture(), [{page:1,png}]))
    expect(doc.getPageCount()).toBe(4)
    expect(doc.getPage(1).getRotation().angle).toBe(90)
    expect(doc.getPage(1).node.Resources()?.toString()).toContain('/Image')
    expect(doc.getPage(0).node.Resources()?.toString()).not.toContain('/Image')
  })
  it('exports filled rectangles without a raster fringe or stroke, preserving hollow outlines and layer order', async () => {
    const source = await PDFDocument.create(); source.addPage([306,432])
    const rectangle = { x:.1,y:.1,width:.35,height:.09,color:'#ffffff',filled:true }
    const out = await PDFDocument.load(await overlayPdf(await source.save(), [
      {page:0,png}, {page:0,rectangle}, {page:0,png},
      {page:0,rectangle:{...rectangle,color:'#ff0000',filled:false}},
    ]))
    const contents = out.getPage(0).node.Contents()
    if (!(contents instanceof PDFArray)) throw new Error('Missing PDF content streams')
    const operators = Array.from({length:contents.size()}, (_, i) => {
      const stream = out.context.lookup(contents.get(i))
      if (!(stream instanceof PDFRawStream)) throw new Error('Expected a saved PDF stream')
      return Buffer.from(decodePDFRawStream(stream).decode()).toString()
    }).join('\n')
    const filled = operators.indexOf('1 1 1 rg'), outline = operators.indexOf('1 0 0 RG')
    expect(operators.slice(0, filled)).toContain(' Do')
    const between = operators.slice(filled, outline)
    expect(between).toContain('\nf\n')
    expect(between).not.toMatch(/\n(?:S|B|b)\n/)
    expect(between).toContain(' Do')
    expect(operators.slice(outline)).toContain('\nS\n')
  })
  it.each([0,90,180,270])('keeps a vector rectangle inside the rotated crop-box coordinate system (%s degrees)', async rotation => {
    const source=await PDFDocument.create();const page=source.addPage([306,432]);page.setCropBox(10,20,280,380);page.setRotation(degrees(rotation))
    const out=await PDFDocument.load(await overlayPdf(await source.save(),[{page:0,rectangle:{x:.1,y:.1,width:.35,height:.09,color:'#ffffff',filled:true}}]))
    expect(out.getPage(0).getCropBox()).toEqual({x:10,y:20,width:280,height:380})
    expect(out.getPage(0).getRotation().angle).toBe(rotation)
    expect(out.getPage(0).node.Resources()?.toString()).not.toContain('/Image')
  })
  it('rejects corrupt files and refuses to silently lose interactive fields', async () => {
    await expect(loadPdf(new Uint8Array([1,2,3]))).rejects.toThrow('PDF无法读取')
    const doc = await PDFDocument.create(); const page = doc.addPage()
    doc.getForm().createTextField('name').addToPage(page)
    expect(() => ensurePrintable(doc)).toThrow('交互表单')
    await expect(splitPdf(await doc.save(), [[0]])).rejects.toThrow('交互表单')
  })
  it('fits detected content on every rotated page while preserving vector resources', async () => {
    const crops = Array.from({length:4}, () => ({x:0,y:200,width:306,height:232}))
    const doc = await PDFDocument.load(await squareLabels(await fixture(), 2, crops))
    expect(doc.getPageCount()).toBe(4)
    for (const page of doc.getPages()) {
      expect(page.getWidth()).toBeCloseTo(100*MM)
      expect(page.node.Resources()?.toString()).toContain('/EmbeddedPdfPage')
    }
    // Invalid bounds must safely retain the original page.
    expect((await PDFDocument.load(await squareLabels(await fixture(), 2, [{x:999,y:999,width:1,height:1}]))).getPageCount()).toBe(4)
  })

  it('distinguishes empty and encrypted PDFs without attempting to remove their protection', async () => {
    await expect(loadPdf(new Uint8Array())).rejects.toThrow('文件为空')
    const doc = await PDFDocument.create(); doc.addPage()
    doc.context.trailerInfo.Encrypt = doc.context.register(doc.context.obj({}))
    await expect(loadPdf(await doc.save())).rejects.toThrow('密码保护')
  })

})
