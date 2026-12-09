/** Only abbreviate a recognizable province/city; never expose the full street address on a label. */
export function shortDestination(address = ''): string {
  const text = address.trim().replace(/\s+/g, '').replace(/^中国/, '')
  const municipality = text.match(/^(北京|上海|天津|重庆)市?([^省市区县]{1,8}[区县])?/)
  if (municipality) return municipality[1]! + (municipality[2]?.replace(/[区县]$/, '') ?? '')
  const province = text.match(/^(河北|山西|辽宁|吉林|黑龙江|江苏|浙江|安徽|福建|江西|山东|河南|湖北|湖南|广东|海南|四川|贵州|云南|陕西|甘肃|青海|台湾)(?:省)?(.+?市)/)
  if (province) return province[1]! + province[2]!.replace(/市$/, '')
  const region = text.match(/^(内蒙古|广西|西藏|宁夏|新疆)(?:壮族自治区|回族自治区|维吾尔自治区|自治区)?(.+?市)/)
  if (region) return region[1]! + region[2]!.replace(/市$/, '')
  if (/^(香港|澳门)/.test(text)) return text.slice(0, 2)
  return ''
}
