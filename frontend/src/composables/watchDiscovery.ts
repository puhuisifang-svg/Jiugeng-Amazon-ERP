import type { WatchEventDto } from '@/api/resources'
import { beijingDate } from '@/utils/dateTime'
import { isNovel, noveltyLabel, noveltyStatus } from './watchNovelty'

export interface StoreProduct {
  provider: string
  asin: string
  title: string
  firstAt: string
  lastAt: string
  missingCount: number
  missingAt: string | null
  imageUrl?: string
  fallbackImageUrl?: string
  oalurFields?: string[]
  oalurListedAt?: string
  price?: number
  priceType?: string
  rating?: string
  ratingCount?: number
  event?: WatchEventDto
}

const dayMs = 86_400_000
const pacific = new Intl.DateTimeFormat('en-CA', {
  timeZone:'America/Los_Angeles', year:'numeric', month:'2-digit', day:'2-digit',
})
function localDay(ms: number) {
  if (!Number.isFinite(ms)) return NaN
  const parts = Object.fromEntries(pacific.formatToParts(ms).map(p=>[p.type,p.value]))
  return Date.parse(parts.year+'-'+parts.month+'-'+parts.day)
}
export function discoveryStart(end: string, days: number) {
  return new Date(Date.parse(end) - (days - 1) * dayMs).toISOString().slice(0,10)
}
export function lastSeen(products: StoreProduct[]) {
  return products.reduce((last, p) => Math.max(last, Date.parse(p.lastAt) || 0), 0)
}

function discoveryWindow(now:number) {
  const end = beijingDate(now)
  return {end, start:discoveryStart(end,7), siteDay:localDay(now)}
}

// Discovery is grouped by Beijing day. The Amazon age follows WatchNoveltyTarget's US site clock.
export function discoverySignal(event: WatchEventDto | undefined, product: StoreProduct | undefined, now: number, active: boolean,
  window = discoveryWindow(now), day = event ? beijingDate(event.detectedAt) : '') {
  const seen = Date.parse(product?.lastAt || '')
  const stale = !Number.isFinite(seen) || seen > now || now - seen > 48 * 3600_000
  const status = event && noveltyStatus(event)
  const available = event?.availableDate
  const detected = Date.parse(event?.detectedAt || '')
  const listed = available && /^\d{4}-\d\d-\d\d$/.test(available) ? Date.parse(available) : NaN
  const age = Number.isFinite(listed) ? (localDay(detected) - listed) / dayMs : NaN
  const valid = Number.isFinite(age) && age >= 0 && new Date(listed).toISOString().slice(0,10) === available
  const ageLabel = valid ? (age === 0 ? '可用当天发现' : '可用后 '+age+' 天发现') : ''
  const result = (tone:'early'|'watch'|'verify'|'quiet', label:string, reason:string) =>
    ({tone, label, reason, ageLabel, stale, observed: !!product})
  if (product && product.missingCount >= 2) return result('verify','多次未见','先核对商品页，不能据此确认下架')
  if (!event) return result('quiet','在册商品','没有上架事件，不计入新品')
  if (status === 'OLD' || status === 'EXCLUDED') return result('quiet',noveltyLabel(event),ageLabel || '不计入新品')
  if (!isNovel(event)) return result('verify','待核实',available ? '核对首次可用日期' : '缺首次可用日期')
  if (!active) return result('quiet','监控已暂停','恢复后再看新变化')
  if (!product) return result('verify','待核实商品','仅有上架记录')
  if (stale) return result('verify','待复查','缺少近 48 小时观测')
  if (!valid) return result('watch',noveltyLabel(event),'首次可用日期待核实')
  const recent = detected <= now && day >= window.start && day <= window.end
  const currentAge = (window.siteDay - listed) / dayMs
  if (recent && currentAge <= 14 && status !== 'SUSPECTED')
    return result('early','优先跟踪','首次可用至今 '+currentAge+' 天')
  return result('watch',noveltyLabel(event),ageLabel)
}

export function discoveryIndex(products: StoreProduct[], events: WatchEventDto[], now: number, active: boolean) {
  const byAsin = new Map(products.map(p=>[p.asin,p]))
  const latest = new Map<string,WatchEventDto>()
  const days = new Map<WatchEventDto,string>()
  const signals = new Map<WatchEventDto,ReturnType<typeof discoverySignal>>()
  const window = discoveryWindow(now)
  const {start, end} = window
  let listed = 0, novel = 0, early = 0, pending = 0
  for (const event of events) {
    const day = beijingDate(event.detectedAt)
    const signal = discoverySignal(event,byAsin.get(event.asin),now,active,window,day)
    days.set(event,day)
    signals.set(event,signal)
    const prev = latest.get(event.asin)
    if (!prev || Date.parse(event.detectedAt) > Date.parse(prev.detectedAt)) latest.set(event.asin,event)
    if (day === end) { listed++; if (isNovel(event)) novel++ }
    if (day >= start && day <= end) {
      if (signal.tone === 'early') early++
      if (noveltyStatus(event) === 'PENDING') pending++
    }
  }
  return {byAsin, latest, days, signals, listed, novel, early, pending, start, end}
}
