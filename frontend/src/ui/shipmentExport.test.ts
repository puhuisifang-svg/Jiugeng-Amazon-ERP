import { afterEach, describe, expect, it, vi } from 'vitest'
import { createShipmentImage, wrapExportText, wrapShipmentName } from './shipmentExport'
import type { PendingShipment, TodayShipment } from '@/api/dashboard'
import { domainApi } from '@/api/domain'
vi.mock('@/api/domain', () => ({ domainApi: { product: vi.fn(async () => ({ variants: [] })) } }))
afterEach(() => vi.restoreAllMocks())
describe('shipment image export', () => {
  it('retains mixed color and weight across manual and automatic wrapping', () => {
    const context = { font: '', measureText: (text: string) => ({ width: [...text].length * 10 } as TextMetrics) }
    const item = { productName: '黑色\n610cm', namePresentation: { highlighted: false, styles: [{ start: 0, end: 3, color: 'BLACK', bold: true }, { start: 3, end: 8, color: 'RED', bold: false }] } } as TodayShipment
    const lines = wrapShipmentName(context, item, 30)
    expect(lines[0]![0]).toMatchObject({ text: '黑色', color: '#172033', font: 'bold 26px sans-serif' })
    expect(lines[1]![0]).toMatchObject({ text: '610', color: '#c62828', font: 'normal 26px sans-serif' })
    expect(lines[2]![0]).toMatchObject({ text: 'cm', color: '#c62828' })
    expect(lines.flat().every(run => run.x + run.width <= 30)).toBe(true)
  })
  it('rejects legacy records without guessing a SKU', async () => {
    await expect(createShipmentImage([{ productId: 'p1' } as TodayShipment], '2026-10-17')).rejects.toThrow('未绑定客户商品')
  })
  it('wraps Chinese, long strings and explicit newlines without losing text', () => {
    const context = { measureText: (text: string) => ({ width: [...text].length * 10 } as TextMetrics) }
    expect(wrapExportText(context, '产品名称很长\n小心轻放', 30)).toEqual(['产品名', '称很长', '小心轻', '放'])
  })
  it('renders required fields and reports missing product images', async () => {
    const fillText = vi.fn()
    const context = { font: '', fillStyle: '', fillRect: vi.fn(), fillText, measureText: (text: string) => ({ width: text.length * 26 }), beginPath: vi.fn(), moveTo: vi.fn(), lineTo: vi.fn(), stroke: vi.fn() }
    const textColors: Record<string, string> = {}
    const textFonts: Record<string, string> = {}
    fillText.mockImplementation((text: string) => { textColors[text] = context.fillStyle; textFonts[text] = context.font })
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(context as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(callback => callback(new Blob(['png'], { type: 'image/png' })))
    const result = await createShipmentImage([{ productId: 'p1', variantId: 'v1', customerProduct: { id: 'v1', customerId: 'c1', customerName: '合成客户', productId: 'p1', variantId: 'v1', customerProductCode: 'CP-1', requirements: '' }, productName: '测试产品', quantity: 3, boxCount: 2, remark: '小心轻放\n第二行' } as TodayShipment], '2026-10-16')
    expect(result.blob.type).toBe('image/png'); expect(result.missingImages).toBe(1)
    const text = fillText.mock.calls.map(call => call[0]).join('|')
    for (const value of ['2026-10-16', '测试产品', '3 套', '2 箱', '小心轻放', '图片不可用']) expect(text).toContain(value)
    expect(fillText).toHaveBeenCalledWith('今日发货清单--', 40, 62)
    expect(fillText).toHaveBeenCalledWith('发货日期：2026-10-16', 40 + context.measureText('今日发货清单--').width, 62)
    expect(textColors['今日发货清单--']).toBe('#172033')
    expect(textColors['发货日期：2026-10-16']).toBe('#dc2626')
    expect(fillText.mock.calls.filter(call => call[0].includes('发货日期'))).toHaveLength(1)
    for (const value of ['客户：', '客户编码：', '合成客户', 'CP-1']) expect(text).not.toContain(value)
    expect(fillText).toHaveBeenCalledWith('测试产品', 220, 280)
    expect(fillText).toHaveBeenCalledWith('3 套', 650, 280)
    expect(fillText).toHaveBeenCalledWith('小心轻放', 960, 262)
    expect(fillText).toHaveBeenCalledWith('第二行', 960, 298)
    for (const value of ['测试产品', '3 套', '2 箱', '小心轻放', '第二行']) expect(textFonts[value]).toBe('bold 26px sans-serif')
    for (const value of ['测试产品', '3 套', '2 箱']) expect(textColors[value]).toBe('#172033')
    for (const value of ['小心轻放', '第二行']) expect(textColors[value]).toBe('#dc2626')
  })
  it('rejects mixed domestic and foreign selection before loading images', async () => {
    const item={productId:'p1',variantId:'v1',customerProduct:{id:'cp1'}} as TodayShipment
    await expect(createShipmentImage([item,{...item,shipmentType:'FBA'}],'2026-12-15')).rejects.toThrow('国内和国外商品请分别勾选导出')
  })
  it.each(['DOMESTIC', 'FBA'] as const)('labels each pending %s row with its own date and reuses the parent lookup', async shipmentType => {
    const fillText = vi.fn()
    const context = { font: '', fillStyle: '', fillRect: vi.fn(), fillText, measureText: (text: string) => ({ width: text.length * 12 }), beginPath: vi.fn(), moveTo: vi.fn(), lineTo: vi.fn(), stroke: vi.fn() }
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(context as unknown as CanvasRenderingContext2D)
    vi.spyOn(HTMLCanvasElement.prototype, 'toBlob').mockImplementation(callback => callback(new Blob(['png'])))
    vi.mocked(domainApi.product).mockClear()
    const rows = ['2026-12-17', '2026-12-20'].map((plannedShipDate, i) => ({
      productId: 'parent', variantId: 'v' + i, productName: '合成产品' + i, shipmentType, plannedShipDate, customerProduct: { id: 'cp', requirements: '保留备注' },
      quantity: 12, boxCount: 2, remark: '保留备注', quantityUnit: '套',
    })) as PendingShipment[]
    const { missingImages } = await createShipmentImage(rows, '2026-12-17 至 2026-12-20', '待发货')
    expect(missingImages).toBe(2)
    expect(domainApi.product).toHaveBeenCalledTimes(1)
    expect(rows[0]!.remark).toBe('保留备注')
    const text = fillText.mock.calls.map(row => row[0]).join('|')
    for (const value of ['待发货', '计划日期：2026-12-17', '计划日期：2026-12-20', '保留备注']) expect(text).toContain(value)
    expect(text).not.toContain('今日发货')
    expect(text).not.toContain('特殊需求')
    expect(text.split('保留备注')).toHaveLength(3)
    if (shipmentType === 'FBA') expect(text).toContain('每箱装量待填写')
  })
  it('rejects oversized domestic exports before loading any product images', async () => {
    const context = { measureText: (text: string) => ({ width: text.length * 20 }) }
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(context as unknown as CanvasRenderingContext2D)
    vi.mocked(domainApi.product).mockClear()
    const row = { productId: 'p', variantId: 'v', productName: '商品', customerProduct: { id: 'cp' }, remark: '备注\n'.repeat(100) } as TodayShipment
    await expect(createShipmentImage(Array(10).fill(row), '2026-12-17')).rejects.toThrow('分批导出')
    expect(domainApi.product).not.toHaveBeenCalled()
  })
  it.each([1,5,6,11])('exports %s foreign products in groups of at most five columns without losing fields', async count => {
    const calls:{text:string;x:number;y:number;color:string}[]=[]
    const context={font:'',fillStyle:'',fillRect:vi.fn(),fillText:(text:string,x:number,y:number)=>calls.push({text,x,y,color:context.fillStyle}),measureText:(text:string)=>({width:[...text].length*10}),beginPath:vi.fn(),moveTo:vi.fn(),lineTo:vi.fn(),stroke:vi.fn()}
    vi.spyOn(HTMLCanvasElement.prototype,'getContext').mockReturnValue(context as unknown as CanvasRenderingContext2D)
    const dimensions:{width:number;height:number}[]=[]
    vi.spyOn(HTMLCanvasElement.prototype,'toBlob').mockImplementation(function(this:HTMLCanvasElement, callback){dimensions.push({width:this.width,height:this.height});callback(new Blob(['png'],{type:'image/png'}))})
    const items=Array.from({length:count},(_,i)=>({id:`f${i}`,shipmentType:'FBA',productId:'p1',variantId:'v1',customerProduct:{id:'cp1',requirements:i===count-1?'特殊包装':''},productName:`合成国外${i+1}`,quantity:i+1,quantityUnit:'SET',boxCount:i+1,remark:i===count-1?'第一行备注\n第二行备注':'包装备注',fba:{labelCode:`SYN-${i+1}`,unitsPerBox:30}})) as TodayShipment[]
    const result=await createShipmentImage(items,'2026-12-15')
    expect(result.missingImages).toBe(count)
    expect(dimensions[0]!.width).toBe(222+420*Math.min(5,count))
    expect(calls.filter(c=>c.text==='产品图片')).toHaveLength(Math.ceil(count/5))
    expect(calls.filter(c=>c.text==='每箱30套')).toHaveLength(count)
    const packY = calls.find(c => c.text === '每箱30套')!.y
    expect(packY).toBeGreaterThan(calls.find(c => c.text === '1 箱')!.y)
    expect(packY).toBeLessThan(calls.find(c => c.text === 'SYN-1')!.y)
    for(let i=1;i<=count;i++){
      expect(calls.find(c=>c.text===`SYN-${i}`)).toMatchObject({color:'#ff0000'})
      expect(calls.some(c=>c.text===`合成国外${i}`)).toBe(true)
    }
    for(const text of ['第一行备注','第二行备注','特殊需求：特殊包装'])expect(calls.find(c=>c.text===text)).toMatchObject({color:'#ff0000'})
    if(count>5){const first=calls.find(c=>c.text==='合成国外1')!,sixth=calls.find(c=>c.text==='合成国外6')!;expect(sixth.x).toBe(first.x);expect(sixth.y).toBeGreaterThan(first.y)}
    expect(calls.some(c=>c.text==='今日发货清单--')).toBe(false)
  })

})
