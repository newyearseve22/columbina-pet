export const allowed=q=>!/逐字|原样|翻译|转写|复述|ocr|(?:不要|别|不必|不用|禁止).{0,10}(?:记住|记录|保存|记下)/i.test(q.replace(/(?:不要|别)忘记/g,''))
export const important=q=>allowed(q)&&/记住|记下|不要忘|别忘|约定|秘密|暗号|专属称呼|取名|起名|就叫|就这么叫|说定了|以后.{0,16}(叫|称呼|想|都|一起)|我喜欢/.test(q)&&!/记住了吗|还记得/.test(q)
export function recent(items,intimate,vision,picture=false){
  const clean=items.filter(x=>x.kind!=='error')
  const tail=clean.slice(-17)
  const paired=new Set(tail.filter((x,i)=>vision&&(intimate||(!x.intimate&&!tail[i+1]?.intimate))&&x.pair&&x.kind==='me'&&tail[i+1]?.kind==='her'&&tail[i+1].pair===x.pair).map(x=>x.pair))
  const ordinary=new Set(clean.filter(x=>!x.skip&&!!x.intimate===(picture?false:intimate)).slice(-17))
  return clean.filter(x=>ordinary.has(x)||tail.includes(x)&&paired.has(x.pair)).map(x=>[x.kind,x.pair?x.text+(x.note?'\n〔先前画面资料，仅作背景〕'+x.note:''):x.text.slice(0,1500)])
}
