// Per-layer budget; only the user's caption may influence retrieval.
export function imageFacts(text,normal,extra=[]){
  if(/逐字|原样|原文|转写|翻译|复述|只回复|ocr|translate|transcrib/i.test(text))return []
  const q=text.slice(0,128)
  function select(list){
    const best=new Map()
    for(const {text:s,pin} of [...list].reverse()){
      if(!s||/密码|密钥|私钥|验证码|账号|银行卡|身份证|令牌|sk-|api.?key|bearer |token|\d{11}/i.test(s))continue
      let score=(/取名|起名|叫作|叫做|称作|称为|专属|暗号|约定|昵称|名字|「[^」]{1,32}」|“[^”]{1,32}”/.test(s)?40:0)+(pin?20:0)
      for(let i=1;i<q.length;i++){
        const token=q.slice(i-1,i+1)
        if(!'这个|什么|怎么|那个|我们|一下|这是|你看|图片'.includes(token)&&s.includes(token))score+=3
      }
      const key=s.replace(/\s+/g,' ').trim().slice(0,280)
      if(key&&score)best.set(key,Math.max(best.get(key)||0,score))
    }
    return [...best.keys()].sort((a,b)=>best.get(b)-best.get(a)).slice(0,5)
  }
  return [...new Set([...select(normal),...select(extra)])]
}
