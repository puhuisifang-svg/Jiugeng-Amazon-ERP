export function missingMarketValue(value:unknown){
 return value==null||typeof value==='string'&&/^(?:[-—]*|未知|未观测|暂无数据|暂无|N\/A)$/i.test(value.trim())
}

// An ASIN is also the default label before the first collection. Never persist a display fallback.
export function marketTitle(asin:string|null|undefined,...values:unknown[]){
 for(const value of values){
  if(typeof value==='string'&&!missingMarketValue(value)&&value.trim().toUpperCase()!==asin?.toUpperCase())return value
 }
 return asin||''
}
