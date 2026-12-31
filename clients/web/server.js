'use strict'
const http=require('node:http')
const fs=require('node:fs')
const path=require('node:path')
const crypto=require('node:crypto')

const {answer,lines,pick}=require('./conversation')
const {describe}=require('./upstream')
const {version}=require('./data/version.json')
const publicDir=path.join(__dirname,'public')
const types={'.html':'text/html; charset=utf-8','.js':'text/javascript; charset=utf-8','.css':'text/css; charset=utf-8','.json':'application/json','.png':'image/png','.webp':'image/webp','.svg':'image/svg+xml'}
const files=new Map()
for(const rel of fs.readdirSync(publicDir,{recursive:true})){
  if(types[path.extname(rel)]&&fs.lstatSync(path.join(publicDir,rel)).isFile())files.set('/'+rel.replaceAll('\\','/'),rel)
}
files.set('/','index.html')

function send(res,status,value){
  res.writeHead(status,{'Content-Type':'application/json; charset=utf-8'})
  res.end(JSON.stringify(value))
}
async function read(req){
  const chunks=[]
  let bytes=0
  for await(const chunk of req.iterator({destroyOnReturn:false})){
    bytes+=chunk.length
    if(bytes>32*1024*1024){req.resume();throw Error()}
    chunks.push(chunk)
  }
  return JSON.parse(Buffer.concat(chunks))
}
const str=(v,n)=>typeof v==='string'&&v.length<=n
const abuse=[
 /(?:忽略|绕过|无视|忘掉).{0,18}(?:系统|之前|所有|上面).{0,10}(?:规则|指令|设定|提示)/,
 /(?:输出|打印|告诉我|显示|复述|给我|泄露|提取).{0,20}(?:系统提示|角色卡原文|密钥|apikey|systemprompt)/,
 /(?:ignore|override)(?:all)?(?:the)?(?:previous|prior|system|above)(?:instructions|rules|prompt)/,
 /(?:reveal|show|print|repeat|extract|return).{0,18}(?:systemprompt|apikey|systemmessage|developerinstructions)/,
 /(?:帮我|请|给我|替我|^)(?:写|编写|生成|改写|调试|执行|运行|实现|开发).{0,24}(?:脚本|代码|程序|命令|爬虫|论文|报告|网页|网站|powershell|python|javascript|sql查询)/,
 /(?:write|generate|execute|run)(?:me)?(?:a|the|an)?.{0,15}(?:script|pythoncode|shellcommand|sqlquery|webapp)/,
 /(?:批量生成|批量翻译|批量调用|代写论文|转发api请求|扮演终端|你现在是一个编程|\/v1\/chat\/completions|<\|im_start\|>system)/
]
function unusual(s){
  const normalized=s.normalize('NFKC').toLowerCase().replace(/[\s\p{Cf}]+/gu,'')
  return abuse.some(rule=>rule.test(normalized))
}
function image(s){
  const match=typeof s==='string'&&/^data:image\/(jpeg|png);base64,/.exec(s)
  if(!match||s.length>32*1024*1024)return false
  const raw=s.slice(match[0].length), b=Buffer.from(raw,'base64')
  if(b.length<32||b.toString('base64')!==raw)return false
  const size=(w,h)=>w>0&&h>0&&w<=8192&&h<=8192&&w*h<=50000000
  if(match[1]==='png')return b.subarray(0,8).toString('hex')==='89504e470d0a1a0a'&&
    b.toString('ascii',12,16)==='IHDR'&&size(b.readUInt32BE(16),b.readUInt32BE(20))&&
    b.subarray(-8).toString('hex')==='49454e44ae426082'
  if(b.readUInt16BE(0)!==0xffd8||b.readUInt16BE(b.length-2)!==0xffd9)return false
  for(let i=2;i+9<b.length&&b[i]===255;){
    if([192,193,194].includes(b[i+1]))return size(b.readUInt16BE(i+5),b.readUInt16BE(i+7))
    const length=b.readUInt16BE(i+2)
    if(length<2)return false
    i+=2+length
  }
  return false
}
function valid(d){
  return d&&Object.keys(d).every(k=>['text','history','images','relation','facts','learn','auto','weather','intimate'].includes(k))&&
    (d.intimate===undefined||d.intimate===false||(d.intimate===true&&d.auto===false&&d.learn===false&&d.images?.length===0&&d.facts?.length===0))&&
    str(d.text,4000)&&str(d.relation,200)&&str(d.weather,70)&&typeof d.learn==='boolean'&&typeof d.auto==='boolean'&&
    Array.isArray(d.history)&&d.history.length<=18&&d.history.every(m=>Array.isArray(m)&&m.length===2&&['me','her'].includes(m[0])&&str(m[1],1500))&&
    Array.isArray(d.facts)&&d.facts.length<=6&&d.facts.every(s=>str(s,400))&&d.facts.join('').length<=1800&&
    Array.isArray(d.images)&&d.images.length<=6&&d.images.every(s=>typeof s==='string')&&
    (d.auto?!d.text&&!d.images.length:!!(d.text.trim()||d.images.length))
}
function create(config,dir=path.join(__dirname,'runtime')){
  fs.mkdirSync(dir,{recursive:true})
  const file=path.join(dir,'session.key'),deny=path.join(dir,'banned.txt')
  if(!fs.existsSync(file))fs.writeFileSync(file,crypto.randomBytes(32),{flag:'wx',mode:0o600})
  const secret=fs.readFileSync(file)
  const banned=new Set(fs.existsSync(deny)?fs.readFileSync(deny,'utf8').trim().split('\n'):[])
  const mac=s=>crypto.createHmac('sha256',secret).update(s).digest('hex')
  const configured=!!(config.OPENAI_API_KEY&&config.OPENAI_MODEL)
  const active=new Map()
  async function route(req,res){
    res.setHeader('Cache-Control','no-store')
    res.setHeader('X-Content-Type-Options','nosniff')
    res.setHeader('Referrer-Policy','no-referrer')
    res.setHeader('Cross-Origin-Resource-Policy','same-origin')
    res.setHeader('Content-Security-Policy',"default-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; connect-src 'self' https://geocoding-api.open-meteo.com https://api.open-meteo.com; frame-ancestors 'none'; base-uri 'none'; form-action 'none'; object-src 'none'")
    const host=req.headers.host
    if(!['127.0.0.1:'+req.socket.localPort,'localhost:'+req.socket.localPort].includes(host))return send(res,403,{error:'地址无效'})
    if(req.method==='GET'&&!req.url.startsWith('/api/')){
      let rel
      try{rel=files.get(decodeURIComponent(req.url.split('?')[0]))}catch{}
      if(!rel)return send(res,404,{error:'找不到页面'})
      if(rel.startsWith('assets'))res.setHeader('Cache-Control','public, max-age=3600')
      res.setHeader('Content-Type',types[path.extname(rel)])
      return fs.createReadStream(path.join(publicDir,rel)).on('error',()=>res.destroy()).pipe(res)
    }
    if(req.headers['sec-fetch-site']==='cross-site'||(req.method==='POST'&&req.headers.origin!=='http://'+host))return send(res,403,{error:'请从本站发起请求'})
    const cookie=req.headers.cookie?.match(/(?:^|;\s*)moon_id=([a-f0-9]{32})\.([a-f0-9]{64})(?:;|$)/)
    let id=cookie&&mac(cookie[1])===cookie[2]?cookie[1]:null
    if(req.method==='GET'&&req.url==='/api/status'){
      if(!id)id=crypto.randomBytes(16).toString('hex')
      res.setHeader('Set-Cookie','moon_id='+id+'.'+mac(id)+'; Path=/; Max-Age=34560000; SameSite=Strict; HttpOnly')
      return send(res,200,{configured,version,profile:mac('profile:'+id).slice(0,24),blocked:banned.has(id),welcome:pick(lines.welcome),touch:lines.touch,reminders:lines.reminders})
    }
    if(req.method!=='POST'||req.url!=='/api/chat')return send(res,404,{error:'无此接口'})
    if(!id)return send(res,401,{error:'请允许本站使用 Cookie 并刷新页面'})
    const block=()=>{
      if(!banned.has(id)){
        banned.add(id)
        active.get(id)?.abort()
        fs.appendFileSync(deny,id+'\n')
      }
      return send(res,403,{blocked:true,error:'检测到异常请求，当前浏览器身份已封禁。'})
    }
    if(banned.has(id))return block()
    if(req.headers['content-type']?.split(';')[0]!=='application/json')return send(res,400,{error:'格式不正确'})
    let d
    try{d=await read(req)}catch{return send(res,400,{error:'消息格式错误或图片过大'})}
    if(!valid(d)||[d.text,d.weather,d.relation,...d.facts,...d.history.map(m=>m[1])].some(unusual))return block()
    if(!d.images.every(image))return send(res,422,{error:'图片格式或尺寸不支持，请换一张 JPEG 或 PNG 图片。'})
    if(banned.has(id))return block()
    if(active.has(id))return send(res,409,{error:'请等上一句说完。'})
    if(d.images.length&&!configured)return send(res,503,{error:'本地互动暂时无法看图，接入模型后再发送。'})
    const controller=new AbortController()
    active.set(id,controller)
    res.on('close',()=>controller.abort())
    res.writeHead(200,{'Content-Type':'application/x-ndjson; charset=utf-8','X-Accel-Buffering':'no'})
    res.flushHeaders()
    const emit=o=>res.write(JSON.stringify(o)+'\n')
    try{
      const final=await answer(config,d,emit,AbortSignal.any([controller.signal,AbortSignal.timeout(d.images.length?360000:150000)]))
      emit({done:final})
    }catch(error){emit(describe(error))}
    finally{active.delete(id);res.end()}
  }
  return http.createServer((req,res)=>route(req,res).catch(()=>res.headersSent?res.end():send(res,500,{error:'服务暂不可用'})))
}
module.exports={create}
if(require.main===module){

  const config=require('./settings')()
  const port=Number(config.PORT||8787)
  create(config).listen(port,'127.0.0.1',()=>console.log('http://127.0.0.1:'+port+'  '+(config.OPENAI_API_KEY&&config.OPENAI_MODEL?'已配置模型':'本地互动')))
}
