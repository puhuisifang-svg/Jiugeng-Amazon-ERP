import type { Document } from '@/api/launch'
import { firstFact,supplementDate } from './candidateFacts'

export const metrics={referencePrice:'参考售价',rating:'评分',ratingCount:'评分数',salesValue:'近月购买',rank:'类目排名'}
export type Metric=keyof typeof metrics
export const metricKeys=Object.keys(metrics) as Metric[]
export const examples:Record<Metric,string>={
  referencePrice:'如 27.99 USD', rating:'0–5', ratingCount:'如 189', salesValue:'如 100 或 100+', rank:'如 #60 in Dog Litter Boxes',
}

export function manualMetrics(d:Document) {
  const fields=String(d.manualMetrics||'').split(',')
  return metricKeys.filter(key=>fields.includes(key)&&firstFact(d[key]))
}

export function marketError(key:Metric,value:string) {
  const v=value.trim()
  if(!v)return ''
  switch(key){
    case 'referencePrice': {
      const amount=v.replace(/^(?:[A-Z]{3}\s*|[$€£¥￥])|\s*[A-Z]{3}$/i,'')
      return /^(?:\d+|\d{1,3}(?:,\d{3})+)(?:\.\d{1,2})?$/.test(amount)?'':'请输入非负金额，最多两位小数，可带币种'
    }
    case 'rating':
      return /^\d+(?:\.\d+)?$/.test(v)&&Number(v)<=5?'':'评分应在 0 到 5 之间'
    case 'ratingCount':
      return /^(?:\d+|\d{1,3}(?:,\d{3})+)$/.test(v)?'':'评分数应为非负整数'
    case 'salesValue':
      return /^(?:\d+|\d{1,3}(?:,\d{3})+|\d+(?:\.\d+)?[KM])\+?$/i.test(v)?'':'请输入购买数或下限，如 100 或 100+'
    case 'rank':
      return /[1-9]/.test(v)&&!/^#?\s*(?:-|0+(?!\d)|[\d,]*\.)/.test(v)?'':'请输入正整数排名，可附类目名称'
  }
}

// The assessment is editable. Never mutate the observation or attach its source to a typed value.
export function setMetric(d:Document,key:Metric,value:string,observation?:Record<string,unknown>) {
  const fields=new Set(manualMetrics(d))
  if(value.trim()&&!observation)fields.add(key)
  else fields.delete(key)
  if(fields.size)d.manualMetrics=[...fields].join(',')
  else delete d.manualMetrics
  if(value.trim())d[key]=value
  else delete d[key]
  if(key==='salesValue'){
    for(const field of ['salesSource','salesType','salesPeriod']){
      const source=firstFact(observation?.[field])
      if(source)d[field]=source
      else delete d[field]
    }
    if(!observation&&value.trim()){
      d.salesSource='候选池 · 人工录入近月购买'
      d.salesType='MANUAL'
    }
  }
  const date=supplementDate(observation,key)
  if(date)d['oalurDate_'+key]=date
  else delete d['oalurDate_'+key]
  if(date||observation?.observedAt)d.observedAt=date||String(observation?.observedAt).slice(0,10)
}
