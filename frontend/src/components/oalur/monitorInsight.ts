import { beijingDate } from '@/utils/dateTime'
import { timeline } from './demand'
import type { monitorMarket } from './monitorMarket'

type Summary = ReturnType<typeof monitorMarket>
type Tone = 'lead' | 'watch' | 'verify' | 'quiet'
const maxAge = 48 * 3600_000
export const screening = { sales: 100, rating: 4.2, samples: 30, increase: 20 }
export const screeningText = [
  '近 30 天销量达到 '+screening.sales+' 件，且满足以下任一条件时优先跟进。',
  '① 最近三个完整月销量连续上升，第三个月比首月至少增长 '+screening.increase+'%。',
  '② 评分不高于 '+screening.rating+' 星，且至少有 '+screening.samples+' 个评分。需要查看差评才能确认改款方向。',
  '手填销量优先，未填时采用鸥鹭 API。父体预估、子体购买标识、过期数据均不计入。仅用于初筛，未评估利润及侵权风险。',
]
function fresh(stamp: string | null | undefined, now: number) {
  const age = now - Date.parse(stamp || '')
  return age >= 0 && age <= maxAge
}
function parseRating(raw?: string | null) {
  const match = String(raw ?? '').trim().match(/^([0-5](?:\.\d+)?)(?:\s*(?:out of 5(?: stars)?|\/\s*5|星))?$/i)
  return match && Number(match[1]) <= 5 ? Number(match[1]) : undefined
}
function parseCount(raw?: string | null) {
  const match = String(raw ?? '').trim().match(/^(\d+|\d{1,3}(?:,\d{3})+)(?:\s*(?:ratings?|个评分))?$/i)
  return match ? Number(match[1]!.replaceAll(',', '')) : undefined
}

// Sources stay independent. In particular an explicit manual zero is not a missing value.
export function monitorInsight(summary: Summary, now = Date.now()) {
  const { row, data, fields, added } = summary
  const time = (key: string) => data?.fieldTimes?.[key] || data?.observedAt
  const usable = (key: string) => !data?.stale?.includes(key) && fresh(time(key), now)
  const recent = (key: string) => added.has(key) ? usable(key) : fresh(row.observedAt, now)
  const manual = row.sales30Days != null
  const api = data?.channel === 'API' ? data.sales30 : undefined
  const sales = row.sales30Days ?? api
  const oldSales = data?.sales30 != null && !usable('sales30')
  const salesSource = manual ? '手填' : api != null ? oldSales ? '鸥鹭 · 历史' : '鸥鹭 API' : '未填写'
  const rating = parseRating(fields.rating)
  const count = parseCount(fields.ratingCount)
  const ratingText = rating != null ? String(rating) : fields.rating || '—'
  const countText = count != null ? count.toLocaleString() : fields.ratingCount || '—'
  const price = fields.price == null ? '—' : (fields.currency && fields.currency !== 'USD' ? fields.currency+' ' : 'US$ ')+fields.price.toFixed(2)
  const series = data?.monthly ? timeline(data,true).slice(-3) : []
  const [a,b,c] = series.map(p => p.value)
  const comparable = data?.channel==='API' && usable('monthly') && a!=null && b!=null && c!=null
  const rising = comparable && a>0 && a<b && b<c && (c-a)*100 >= screening.increase*a
  const falling = comparable && a>b && b>c
  const friction = rating!=null && rating>0 && rating<=screening.rating && count!=null && count>=screening.samples
  const staleRating = !recent('rating') || !recent('ratingCount')
  const isHigh = (v:number) => v>=screening.sales
  const rank = fields.smallCategoryRank?.match(/^#\s*[\d,]+/)?.[0] || fields.smallCategoryRank || '—'
  const keys = {sales30:'近 30 天销量',monthly:'月销量',purchases:'子体购买',rating:'星级',ratingCount:'评分数',reviewCount:'评论数',price:'售价',subBsr:'小类排名'}
  const dates = () => data ? Object.entries(keys).flatMap(([key,label]) => data[key as keyof typeof keys] != null
    ? [{label,date:beijingDate(time(key)||null),old:!usable(key)}] : []) : []
  function result(tone:Tone,label:string,reason:string,next:string) {
    return {tone,label,reason,next,price,sales,salesSource,manual,oldSales,ratingText,countText,series,rank,dates,
      oldTrend: !usable('monthly'),oldPurchases: !usable('purchases'),
      salesDate:api!=null ? beijingDate(time('sales30') || null) : '',
      staleRating:!!(fields.rating || fields.ratingCount) && staleRating,
      stalePrice:fields.price!=null && !recent('price'),
    }
  }
  if(!row.enabled) return result('quiet','已暂停','监控已暂停','恢复监控后再核对最新表现。')
  if(row.source==='SYNTHETIC') return result('quiet','演示数据','合成观测','请使用真实商品进行判断。')
  if(fields.availability==='UNAVAILABLE') return result('verify','先核实','最近记录为不可售','先确认是否断货或已下架，再看需求变化。')
  if(sales==null) {
    if(data?.sales30!=null) return result('verify','待补销量','仅有父体预估','核对子体销量，避免把整个父体的需求算给单款。')
    if(data?.purchases) return result('verify','待补销量','仅有子体购买标识','购买标识可能只是下限，请核对近 30 天销量。')
    return result('verify','待补销量','缺少近 30 天销量','先核对近 30 天销量，再判断是否值得跟进。')
  }
  if(!manual && oldSales) return result('verify','需更新','销量已过期','先更新鸥鹭销量，再判断当前需求。')
  if(manual && api!=null && !oldSales && (isHigh(api)!==isHigh(sales) || (api===0)!==(sales===0)))
    return result('verify','先核实','手填与 API 销量有分歧','请核对两者的统计日期和商品范围，手填值已保留。')
  if(sales===0) return result('quiet','暂缓跟进','近 30 天销量为 0','核对可售状态和库存，排除断货影响。')
  if(!isHigh(sales)) return result('watch','持续观察','销量未到初筛线','先跟踪需求变化，再决定是否加入候选。')
  if(falling) return result('watch','持续观察','连续两个月回落','核对淡旺季和促销记录，避免高估当前需求。')
  if(rising) return result('lead','优先跟进','连续两个月增长','对照关键词和季节性，确认增长能否持续。')
  if(friction && !staleRating) return result('lead','优先跟进','有销量，评分偏低','抽查近期低星评论，寻找能通过改款解决的重复问题。')
  if(friction && staleRating) return result('verify','需更新','评分依据已过期','请先核对最新评分和评分数。')
  if(!rating || count==null || count<screening.samples) return result('watch','持续观察','评分样本不足','对照同类商品并补充评论样本，再判断改款空间。')
  return result('watch','持续观察','销量达到初筛线','暂未发现明确的增长或改款信号，建议核对成本和竞品。')
}
