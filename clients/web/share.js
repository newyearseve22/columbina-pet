'use strict'
const http=require('node:http')
const crypto=require('node:crypto')
const fs=require('node:fs')
const path=require('node:path')
const {spawn}=require('node:child_process')
const {parseEnv}=require('node:util')
const run=path.join(__dirname,'runtime')
const linkFile=path.join(run,'分享网址.txt')
const stopFile=path.join(run,'end-share')
const newToken=()=>crypto.randomBytes(24).toString('base64url')
const entry=String.raw`<!doctype html><html lang="zh-CN"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>哥伦比娅</title><style>body{background:#101522;color:#e8ecf3;font:16px system-ui;text-align:center;margin:30vh 20px}h1{font-size:22px}p{color:#b5c9ff}</style>
<h1>哥伦比娅</h1><p>请使用站长发来的完整链接打开。</p>
<script>
async function enter(){
 const key=location.hash.slice(1)
 if(!/^[A-Za-z0-9_-]{32}$/.test(key))return
 const hint=document.querySelector('p')
 hint.textContent='正在连接…'
 try{
  const res=await fetch('/enter',{method:'POST',headers:{'X-Invite':key}})
  if(res.ok){history.replaceState(null,'','/');location.reload();return}
 }catch{}
 hint.textContent='链接无效或连接中断，请确认站长仍在分享。'
}
addEventListener('hashchange',enter)
enter()
</script></html>`

// An independent loopback gateway. Only explicitly allowed paths reach the fixed chat service.
function gateway(port,access){
  const host='127.0.0.1:'+port
  const cookieName='__Host-moon_share'
  let session=newToken(),invite=access.token
  return http.createServer((req,res)=>{
    if(invite!==access.token){invite=access.token;session=newToken()}
    const deny=(code=403)=>{res.writeHead(code);res.end()}
    res.setHeader('Cache-Control','private, no-store')
    res.setHeader('X-Robots-Tag','noindex, nofollow, noarchive')
    res.setHeader('Referrer-Policy','no-referrer')
    res.setHeader('X-Content-Type-Options','nosniff')
    res.setHeader('Content-Security-Policy',"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'")
    if(!access.host||req.headers.host!==access.host||req.headers['x-forwarded-proto']!=='https')return deny()
    const get=req.method==='GET',post=req.method==='POST'
    const same=req.headers.origin==='https://'+access.host
    if(post&&(!same||req.headers['sec-fetch-site']==='cross-site'))return deny()
    if(post&&req.url==='/enter'){
      if(req.headers['x-invite']!==access.token)return deny()
      res.setHeader('Set-Cookie',cookieName+'='+session+'; HttpOnly; Secure; SameSite=Strict; Path=/')
      return deny(204)
    }
    const auth=req.headers.cookie?.split(/;\s*/).includes(cookieName+'='+session)
    if(!auth){
      if(get&&req.url==='/'){
        res.setHeader('Content-Type','text/html; charset=utf-8')
        return res.end(entry)
      }
      return deny()
    }
    if(!(post&&req.url==='/api/chat'||get&&(
       /^\/(?:index\.html|(?:app\.js|style\.css|vault\.js|memory\.js|relationship\.js)(?:\?v=[\d.]+)?|api\/status)?$/.test(req.url)||
       /^\/assets\/(?:anim\/|faces\/)?[^/\\?#]+\.(webp|png|json)$/.test(req.url))))return deny(404)
    const headers={host,'sec-fetch-site':'same-origin'}
    if(post){
      if(req.headers['content-type']?.split(';')[0]!=='application/json')return deny(415)
      if(Number(req.headers['content-length'])>32*1024*1024)return deny(413)
      headers.origin='http://'+host
      headers['content-type']='application/json'
    }
    const id=req.headers.cookie?.match(/(?:^|;\s*)(moon_id=[a-f0-9]{32}\.[a-f0-9]{64})(?:;|$)/)
    if(id)headers.cookie=id[1]
    const upstream=http.request({hostname:'127.0.0.1',port,path:req.url,method:req.method,headers,agent:false},r=>{
      for(const k of ['content-type','content-security-policy','cross-origin-resource-policy','x-accel-buffering']){
        if(r.headers[k])res.setHeader(k,r.headers[k])
      }
      if(r.headers['set-cookie'])res.setHeader('Set-Cookie',r.headers['set-cookie'].map(s=>s+'; Secure'))
      res.writeHead(r.statusCode)
      r.on('error',()=>res.destroy())
      r.pipe(res)
    })
    upstream.on('error',()=>res.headersSent?res.destroy():deny(502))
    res.on('close',()=>upstream.destroy())
    if(post)req.pipe(upstream)
    else upstream.end()
  })
}

// Keep the loopback gateway running while the temporary SSH connection is replaced.
function reconnect(open,publish,revoke,initialDelay=3000){
  let stopped=false,child,retry,deadline,delay=initialDelay
  function connect(){
    if(stopped)return
    const current=child=open()
    const output=require('node:readline').createInterface({input:current.stdout})
    let host=''
    deadline=setTimeout(()=>{
      console.error('隧道连接超时。')
      current.kill()
    },65000)
    output.on('line',line=>{
      if(stopped||child!==current)return
      let event
      try{event=JSON.parse(line)}catch{return}
      const next=event?.data?.address
      if(typeof next!=='string'||!/^[a-z0-9-]+\.(?:app\.)?lhr\.life$/.test(next)||next===host)return
      clearTimeout(deadline)
      delay=initialDelay
      host=next
      publish(host)
    })
    current.stderr.on('data',s=>{
      if(!s.toString().includes('Welcome'))console.error(s.toString().slice(-240))
    })
    current.on('error',err=>console.error(err.code))
    current.once('close',()=>{
      clearTimeout(deadline)
      child=null
      if(stopped)return
      revoke()
      console.error('分享中断，'+delay/1000+' 秒后重连。')
      retry=setTimeout(connect,delay)
      delay=Math.min(60000,delay*2)
    })
  }
  connect()
  return ()=>{
    stopped=true
    clearTimeout(deadline)
    clearTimeout(retry)
    child?.kill()
  }
}

async function main(){
  fs.mkdirSync(run,{recursive:true})
  if(process.argv.includes('--stop')){
    fs.writeFileSync(stopFile,'stop')
    console.log('已发送停止分享指令。')
    return
  }
  const file=path.join(__dirname,'.env')
  const config=fs.existsSync(file)?parseEnv(fs.readFileSync(file,'utf8')):{}
  const port=Number(config.PORT||8787)
  const exe=path.join(process.env.ProgramFiles,'Git/usr/bin/ssh.exe')
  if(!fs.existsSync(exe))throw Error('请先安装 Git for Windows。')
  const local='http://127.0.0.1:'+port
  const status=await fetch(local+'/api/status',{redirect:'error',signal:AbortSignal.timeout(4000)}).then(r=>r.json()).catch(()=>null)
  if(!status?.profile||!status?.version)throw Error('请先启动网站。')
  const state=path.join(run,'sharing.json')
  if(fs.existsSync(state)){
    const prev=JSON.parse(fs.readFileSync(state,'utf8'))
    try{process.kill(prev.pid,0);throw Error('已有分享进程，请先停止分享。')}catch(e){if(e.code!=='ESRCH')throw e}
  }
  if(fs.existsSync(state))fs.unlinkSync(state)
  fs.writeFileSync(state,JSON.stringify({pid:process.pid}),{flag:'wx'})
  for(const f of [stopFile,linkFile])fs.rmSync(f,{force:true})
  const access={token:newToken()}
  const proxy=gateway(port,access)
  await new Promise(resolve=>proxy.listen(0,'127.0.0.1',resolve))
  const env={NO_PROXY:'localhost,127.0.0.1'}
  for(const k of ['PROGRAMDATA','HOMEDRIVE','HOMEPATH','SystemRoot','TEMP','TMP','WINDIR','PATH','USERPROFILE','LOCALAPPDATA','APPDATA'])if(process.env[k])env[k]=process.env[k]
  const args=['-F','/dev/null','-T','-o','BatchMode=yes','-o','ConnectTimeout=15',
    '-o','IdentitiesOnly=yes','-o','IdentityFile=none','-o','IdentityAgent=none',
    '-o','StrictHostKeyChecking=accept-new','-o','UserKnownHostsFile=runtime/localhost-run-hosts',
    '-o','ServerAliveInterval=20','-o','ServerAliveCountMax=3','-o','ExitOnForwardFailure=yes',
    '-R','80:127.0.0.1:'+proxy.address().port,'nokey@localhost.run','--','--output','json','--inject-http-proxy-headers']
  const disconnect=reconnect(
    ()=>spawn(exe,args,{cwd:__dirname,windowsHide:true,env,stdio:['pipe','pipe','pipe']}),
    host=>{
      access.token=newToken()
      access.host=host
      const link='https://'+host+'/#'+access.token
      fs.writeFileSync(linkFile,link+'\r\n')
      console.log('仅私发完整链接，关闭窗口即停止分享：\n'+link)
    },
    ()=>{
      access.host=null
      fs.rmSync(linkFile,{force:true})
    })
  let done=false
  function stop(code=0){
    if(done)return
    done=true
    proxy.closeAllConnections()
    proxy.close()
    disconnect()
    for(const f of [state,stopFile,linkFile])fs.rmSync(f,{force:true})
    console.log('外部分享已关闭。')
    process.exit(code)
  }
  process.on('SIGINT',()=>stop())
  process.on('SIGTERM',()=>stop())
  setInterval(()=>{if(fs.existsSync(stopFile))stop()},800)
  console.log('正在连接 localhost.run 临时隧道…')
}
if(require.main===module)main().catch(e=>{console.error(e.message);process.exit(1)})
module.exports={gateway,reconnect}
