import type {OalurData} from '@/api/oalur'

export function timeline(data:OalurData|undefined, monthly:boolean) {
 if(!data?.asOf)return []
 const anchor=new Date(data.asOf+'T00:00:00Z')
 if(!Number.isFinite(anchor.getTime()))return []
 const span=monthly?12:30
 return Array.from({length:span},(_,i)=>{
  const point=new Date(anchor)
  if(monthly)point.setUTCMonth(point.getUTCMonth()+i-span,1)
  else point.setUTCDate(point.getUTCDate()+i-span+(data.channel==='API'?1:0))
  const key=point.toISOString().slice(0,monthly?7:10)
  return {key,value:(monthly?data.monthly:data.daily)?.[key]}
 })
}
export function seasonality(data:OalurData|undefined) {
 const series=timeline(data,true)
 const values=series.flatMap(p=>p.value==null?[]:[p.value])
 if(values.length!==12)return undefined
 const mean=values.reduce((a,b)=>a+b,0)/12,peak=Math.max(...values)
 const high=series.filter(p=>p.value!>mean),low=series.filter(p=>p.value!<mean)
 const months=(rows:typeof series)=>rows.map(p=>Number(p.key.slice(5))+'月').join('、')||'—'
 return {mean:Math.round(mean),peak,high:months(high),low:months(low),
  peakMonth:peak===0?'—':months(series.filter(p=>p.value===peak)),
  peakTotal:high.length?high.reduce((s,p)=>s+p.value!,0):undefined}
}
