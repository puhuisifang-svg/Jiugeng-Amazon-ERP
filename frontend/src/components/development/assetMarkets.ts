export const marketNames:Record<string,string>={
  US:'美国',CA:'加拿大',MX:'墨西哥',UK:'英国',DE:'德国',FR:'法国',IT:'意大利',ES:'西班牙',JP:'日本',AU:'澳大利亚',NL:'荷兰',SE:'瑞典',PL:'波兰',BE:'比利时',IN:'印度',BR:'巴西',AE:'阿联酋',SA:'沙特',SG:'新加坡',TR:'土耳其',
}
const languages:Record<string,string>={US:'英语',CA:'英语',MX:'西班牙语',UK:'英语',DE:'德语',FR:'法语',IT:'意大利语',ES:'西班牙语',JP:'日语',AU:'英语',NL:'荷兰语',SE:'瑞典语',PL:'波兰语',BE:'法语',IN:'英语',BR:'葡萄牙语',AE:'阿拉伯语',SA:'阿拉伯语',SG:'英语',TR:'土耳其语'}
export const marketName=(key:string)=>(marketNames[key]||key)+'站'
export const marketLabel=(key:string)=> marketName(key)+(languages[key]?' · '+languages[key]:'')+' ('+key+')'
