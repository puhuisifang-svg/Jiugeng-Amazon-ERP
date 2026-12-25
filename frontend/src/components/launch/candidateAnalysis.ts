import type { Document } from '@/api/launch'
import { rows } from '@/api/launch'
import type { CandidateItem } from '@/api/candidates'
import { safeLink } from '@/utils/candidatePresentation'
import { facts, firstFact } from './candidateFacts'
import { manualMetrics, metrics } from './candidateMarket'

export const analysisLabels: Record<string,string> = {reason:'机会与依据',conclusion:'开发方向',simpleRiskNote:'风险初判依据',comparison:'竞品对比结论'}
export const analysisLimits: Record<string,number> = {reason:4000,conclusion:2000,simpleRiskNote:3900,comparison:4000}

// Both entry points use the same snapshot. Keep the two prior schemas readable only
// when their full contents and source revision still match the outstanding task.
export function candidateAnalysis(item: CandidateItem, d: Document) {
  const manual=manualMetrics(d).map(key=>metrics[key]).join('、')
  const sourceOfSales=firstFact(d.salesValue)?d:item.observation??{}
  const basis=Object.fromEntries(['salesType','salesPeriod','salesSource'].flatMap(k=>firstFact(sourceOfSales[k])?[[k,firstFact(sourceOfSales[k])]]:[]))
  const stats={...facts({...item,document:d}),...basis,...(manual?{manualFields:manual}:{})}
  const source=safeLink(d.sourceUrl)||(item.asin?'https://www.amazon.com/dp/'+encodeURIComponent(item.asin):'')
  const quick={
    name:item.title,asin:item.asin||'',sourceUrl:source,market:String(d.market||'US'),
    reason:String(d.reason||''),facts:JSON.stringify(stats),references:JSON.stringify(rows(d,'references')),conclusion:String(d.conclusion||''),
  }
  const brief=Object.fromEntries(Object.entries({
    name:d.name,market:d.market,asin:d.asin,sourceUrl:d.sourceUrl,reason:d.reason,conclusion:d.conclusion,
    simpleRiskNote:d.simpleRiskNote,comparison:d.comparison,
    facts:JSON.stringify(Object.fromEntries(['referencePrice','rating','ratingCount','salesValue','rank'].map(key=>[key,firstFact(d[key])||null]))),
    references:quick.references,directions:d.directions,
  }).map(([k,v])=>[k,String(v??'')]))
  return {
    stats,
    values:{...brief,...quick,name:String(d.name||item.title),asin:String(d.asin||item.asin||'')},
    legacyInputs:[{values:quick,labels:{conclusion:'开发方向'}},{values:brief,labels:analysisLabels}],
  }
}
