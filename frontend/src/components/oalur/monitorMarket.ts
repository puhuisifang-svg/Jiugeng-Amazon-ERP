import {missingMarketValue as missing} from './marketFacts'
import type {MonitorFields, MonitorTarget} from '@/api/monitoring'
import type {OalurData} from '@/api/oalur'
import {monitorImages} from '@/utils/monitorImages'
import {beijingDate} from '@/utils/dateTime'

const labels={
 title:'标题',availability:'可售状态',bullets:'五点描述',brand:'品牌',imageUrl:'主图',listedAt:'上架时间',dimensions:'产品尺寸',weight:'重量',
 price:'价格',smallCategoryRank:'小类排名',largeCategoryRank:'大类排名',rating:'星级',ratingCount:'评分数',
}
export const marketColumns=['price','smallCategoryRank','largeCategoryRank','rating','ratingCount','listedAt'] as const

// Keep the source object intact for history, edits, collection status and change comparisons.
export function monitorMarket(row:MonitorTarget, market?:OalurData){
 const data=row.enabled&&row.marketplace==='US'&&market?.site==='US'&&market.asin===row.asin?market:undefined
 const fields:MonitorFields={...row.fields}
 const added=new Set<string>()
 if(data){
  const fill=<K extends keyof typeof labels>(key:K,v:MonitorFields[K])=>{
   const idLabel=key==='title'&&fields.title?.trim().toUpperCase()===row.asin
   if((!idLabel&&!missing(fields[key]))||missing(v))return
   fields[key]=v
   added.add(key)
  }
  for(const key of ['title','brand','dimensions','weight','listedAt'] as const)fill(key,data[key])
  if(!fields.bullets?.some(line=>!missing(line))&&data.bullets?.some(line=>!missing(line))){
   fields.bullets=data.bullets
   added.add('bullets')
  }
  if(!monitorImages(fields).length&&data.imageUrl&&monitorImages({imageUrl:data.imageUrl}).length){
   fields.imageUrl=data.imageUrl
   added.add('imageUrl')
  }
  if(data.availability)fill('availability',data.availability)
  if(data.price!=null&&data.price>=0)fill('price',data.price)
  if(added.has('price'))fields.currency='USD'
  if(data.rating!=null)fill('rating',String(data.rating))
  if(data.ratingCount!=null)fill('ratingCount',String(data.ratingCount))
  if(data.subBsr&&data.subBsr>0)fill('smallCategoryRank','#'+data.subBsr)
  if(data.bsr&&data.bsr>0)fill('largeCategoryRank','#'+data.bsr)
 }
 const note=added.size&&data?'鸥鹭补充 · '+[...added].map(k=>labels[k as keyof typeof labels]).join('、')+' · '+beijingDate([...added].map(k=>data.fieldTimes?.[k==='largeCategoryRank'?'bsr':k==='smallCategoryRank'?'subBsr':k]||data.observedAt).sort()[0]||data.observedAt)+(data.stale?.length?' · 含历史值':''):''
 return {row,fields,added,note,data}
}
