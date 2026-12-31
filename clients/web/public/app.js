import {bindStageDrag} from './stage-drag.js'
import {bindRelationship} from './relationship.js'
import {pickMemory, downloadMemory, mergeMemory} from './memory.js'
import {openVault} from './vault.js'
const $=q=>document.querySelector(q)
const el=(tag,cls='',text='')=>{
  const e=document.createElement(tag)
  e.className=cls
  e.textContent=text
  return e
}
const button=(s,fn,c='item')=>{
  const b=el('button',c,s)
  b.onclick=fn
  return b
}
const pick=a=>a[Math.floor(Math.random()*a.length)]
const dialog=$('dialog'), panel=$('#panel'), log=$('#log'), input=$('#input')
let hintTimer,speechTimer,motionTimer,lastTap=0,taps=0
function hint(s){
  const target=dialog.open?$('#notice'):$('#hint')
  target.hidden=false
  target.textContent=s
  clearTimeout(hintTimer)
  hintTimer=setTimeout(()=>target.hidden=true,3600)
}
function modal(title,...items){
  const notice=el('p','warnText')
  notice.id='notice'
  notice.hidden=true
  panel.replaceChildren(el('h2','',title),notice,...items)
  if(!dialog.open)dialog.showModal()
  dialog.scrollTop=0
}
const close=()=>dialog.close()
$('#close').onclick=close
dialog.onclick=e=>{if(e.target===dialog&&e.offsetX<0)close()}
function confirmAction(title,detail,action){
  modal(title,el('p','',detail),button('确定',()=>{close();action()},'primary'),button('取消',close,''))
}
function field(label,value='',max=200,rows=0){
  const wrap=el('label','',label)
  const control=el(rows?'textarea':'input')
  control.maxLength=max
  if(rows)control.rows=rows
  control.value=value
  wrap.append(control)
  return [wrap,control]
}
function toggle(label,on,fn){
  const wrap=el('label','',label)
  const box=el('input')
  box.type='checkbox'
  box.checked=on
  box.onchange=()=>fn(box.checked)
  wrap.prepend(box)
  return wrap
}
function play(name,idle=false){
  clearTimeout(motionTimer)
  $('#doll').src='/assets/anim/'+name+'.webp'
  motionTimer=setTimeout(()=>play(pick(['待机呼吸','待机摇摆','晃脚待机','左右张望','伸个懒腰','打瞌睡']),true),idle?20000+Math.random()*16000:5200)
}
function say(s){
  clearTimeout(speechTimer)
  $('#speech').textContent=s
  $('#speech').hidden=false
  speechTimer=setTimeout(()=>$('#speech').hidden=true,3300)
}
function motion(s){
  for(const [r,n] of [[/晚安|睡吧|困了/,'打瞌睡'],[/难过|不开心|委屈|抱抱/,'轻轻点头'],[/开心|真好|庆祝|恭喜/,'开心跳跃'],[/害羞|想你|喜欢你/,'害羞低头'],[/[？?]$/,'歪头']])if(r.test(s))return play(n)
  play(pick(['点头','碎碎念-前倾聆听','轻轻点头']))
}
bindStageDrag($('#pet'),play,()=>{
  if(!status)return
  taps=Date.now()-lastTap<6000?Math.min(2,taps+1):0
  lastTap=Date.now()
  play(pick(['点击回应','害羞低头','开心跳跃','歪头','抖一抖','被吓一跳','点头','前倾好奇','轻轻点头','原地蹲下','旋转展示']))
  say(pick(status.touch[taps]))
})
play('待机呼吸',true)

let status,vault,state,faces,limit=36,busy=false,photos=[],loading=false,weather='',controller
const empty=()=>({history:[],memory:[],learn:true,relation:'',last:Date.now(),waiting:false,interval:120,city:'',custom:'',alerts:{},auto:false,daily:false,debug:false})
function save(){
  return vault.write(state).catch(()=>{
    $('#storage').textContent='本地保存失败，请检查浏览器存储空间'
    hint('保存失败，请先导出聊天记录')
    throw Error()
  })
}
function refresh(){
  $('#send').disabled=!state||loading||status.blocked
  $('#send').firstChild.textContent=busy?'停止':'发送'
  $('#picBtn').disabled=busy||loading
  $('#faceBtn').disabled=busy||loading
  $('#status').textContent=status.blocked?'已封禁':busy?'正在想…':status.configured?'AI 已接入':'本地互动'
  $('#status').classList.toggle('warn',status.blocked)
}
function time(ts){
  const d=new Date(ts)
  const day=d.toDateString()===new Date().toDateString()?'今天':(d.getMonth()+1)+'月'+d.getDate()+'日'
  return day+'  '+d.toTimeString().slice(0,5)
}
const message=(text,kind='her',extra={})=>({text,kind,ts:Date.now(),...extra})
function sticker(i){
  const img=el('img')
  img.src='/assets/faces/'+i+'.webp'
  img.alt=faces[i]
  img.loading='lazy'
  return img
}
function draw(m){
  const row=el('article',m.kind)
  if(m.kind==='her'){
    const avatar=el('img','avatar')
    avatar.src='/assets/avatar.png'
    avatar.alt='哥伦比娅'
    row.append(avatar)
  }
  const body=el('div','body')
  const parts=m.text.split(/\s*\n+\s*/)
  const split=m.kind==='her'&&parts.length===2&&parts[0].length<=48&&parts[1].length<=56&&!/http|^[#*>-]|[，：、；,]$/m.test(m.text)
  for(const part of split?parts:[m.text]){
    const bubble=el('div','bubble',part)
    bubble.tabIndex=0
    bubble.title='消息选项'
    bubble.onclick=()=>{if(!getSelection().toString())messageMenu(m)}
    bubble.onkeydown=e=>{if(e.key==='Enter')messageMenu(m)}
    bubble.oncontextmenu=e=>{e.preventDefault();messageMenu(m)}
    body.append(bubble)
  }
  if(faces[m.face]){
    const img=sticker(m.face)
    img.onclick=()=>messageMenu(m)
    body.append(img)
  }
  row.append(body)
  if(m.detail)body.append(button('查看详情  ›',()=>modal('回复详情',el('p','',m.text),el('p','',m.detail)),'detail'))
  log.append(row)
  return body.firstChild
}
function render(){
  log.replaceChildren()
  const visible=state.history.filter(m=>!m.intimate||state.intimate)
  if(visible.length>limit)log.append(button('查看更早消息',()=>{
    const before=log.scrollHeight
    limit+=40
    render()
    log.scrollTop=log.scrollHeight-before
  },''))
  let then=0
  for(const m of visible.slice(-limit)){
    if(m.ts-then>900000)log.append(el('time','',time(m.ts)))
    draw(m)
    then=m.ts
  }
  if(!visible.length)log.append(el('time','','从一句问候开始吧'))
  log.scrollTop=log.scrollHeight
}
function messageMenu(m){
  if(busy)return hint('等她说完这一句吧')
  modal('消息选项',el('p','',m.text.slice(0,200)),
    button('复制',async()=>{try{await navigator.clipboard.writeText(m.text);close();hint('已复制')}catch{hint('请长按文字复制')}}),
    button('加入长期记忆',()=>editFact(null,m.text)),
    ...(m.debug?[button('查看诊断',()=>modal('本地诊断',el('p','',JSON.stringify(m.debug,null,2))))]:[]),
    button('删除这条消息',()=>confirmAction('删除这条消息？','长期记忆会保留。',()=>{
      state.history=state.history.filter(item=>item!==m);save();render()
    }),'danger'))
}
function recall(q){
  const scores=state.memory.map(({text,pin})=>{
    let score=pin?10000:0
    for(let i=1;i<q.length;i++){
      const pair=q.slice(i-1,i+1)
      if(!'我的|你的|这个|什么|好像|就是|一个|今天|可以|知道|时候|怎么|还是|记得|记住'.includes(pair)&&text.includes(pair))score+=2
    }
    return {score,text}
  }).reverse().filter(m=>m.score||!q||/记得什么|记得我吗|还记得|我叫什么/.test(q)).sort((a,b)=>b.score-a.score)
  let len=0
  return scores.slice(0,q?6:2).map(m=>m.text).filter(s=>(len+=s.length)<=1800)
}
function editFact(item,initial=''){
  const [wrap,control]=field('想让她记住什么？',(item?.text||initial).slice(0,400),400,3)
  let pin=!!item?.pin
  modal(item?'编辑记忆':'添加记忆',wrap,toggle('置顶',pin,v=>pin=v),button('保存记忆',()=>{
    const text=control.value.trim()
    if(!text)return hint('先写一条记忆吧')
    if(item)Object.assign(item,{text,pin})
    else if(!state.memory.some(m=>m.text===text))state.memory.push({text,pin})
    save();memory()
  },'primary'),...(item?[button('忘记这条',()=>confirmAction('忘记这条记忆？','聊天原文会保留。',()=>{
    state.memory=state.memory.filter(m=>m!==item);save();memory()
  }),'danger')]:[]))
}
function memory(){
  modal('长期记忆',toggle('自动记住重要信息',state.learn,v=>{state.learn=v;save()}),
    el('p','','可以说“记住我喜欢下雨天”。接入 AI 后也能提取偏好和约定。置顶的记忆优先使用。'),
    button('＋  添加记忆',()=>editFact(null),'primary'))
  panel.append(
    button('导出长期记忆', () => confirmAction('导出明文 JSON？', '文件包含长期记忆和置顶状态，可以在另一台设备上导入。', () =>
      downloadMemory(state.memory).catch(error => hint(error.message)))),
    button('导入长期记忆', () => pickMemory(items =>
      confirmAction('合并 '+items.length+' 条记忆？', '已有记忆会保留，相同文本合并置顶状态。', async () => {
        const previous = state.memory
        const merged = mergeMemory(previous, items)
        state.memory = merged
        try { await save(); memory(); hint('记忆已合并') }
        catch { if (state.memory === merged) state.memory = previous }
      }), hint)))
  if(!state.memory.length)panel.append(el('p','','还没有记忆。你们的故事从这里开始。'))
  else panel.append(...[...state.memory].reverse().sort((a,b)=>b.pin-a.pin).map(m=>button((m.pin?'★  ':'')+m.text,()=>editFact(m))),
    button('清空长期记忆',()=>confirmAction('清空所有记忆？','聊天原文会保留。',()=>{state.memory=[];save();memory()}),'danger'))
}
function exportChat(){
  const txt=state.history.map(m=>[new Date(m.ts).toLocaleString(),{her:'哥伦比娅',me:'我',error:'提示'}[m.kind],m.text,m.detail,m.debug?JSON.stringify(m.debug):''].filter(Boolean).join('\n')).join('\n')
  const link=el('a')
  link.download='哥伦比娅-'+Date.now()+'.txt'
  link.href=URL.createObjectURL(new Blob(['\ufeff',txt],{type:'text/plain;charset=utf-8'}))
  link.click()
  setTimeout(()=>URL.revokeObjectURL(link.href),30000)
}
function more(){
  if(busy)return hint('等她说完这一句吧')
  modal('聊天记录',button('导出聊天日志',()=>confirmAction('导出明文 TXT？','包含私人聊天和已开启的诊断记录。分享前请检查内容。',exportChat)),
    toggle('在本机记录诊断详情',state.debug,v=>{state.debug=v;save()}),
    el('p','','记录回复耗时、关联记忆、称呼和上下文条数。点击消息可查看。删除记忆后，旧诊断中仍可能保留副本。'),
    button('仅清空诊断',()=>confirmAction('删除诊断记录和错误详情？','聊天和记忆会保留。',()=>{state.history.forEach(m=>{delete m.debug;delete m.detail});save();render()})),
    button('清空对话',()=>confirmAction('清空聊天记录？','长期记忆和设置会保留。',()=>{state.history=[];save();render()}),'danger'))
}
function prefs(){
  const [rel,control]=field('称呼与关系',state.relation)
  bindRelationship(rel,state,save,render,hint,()=>busy)
  control.placeholder='例如，叫我小月，我们是好朋友'
  modal('设置',el('p','','哥伦比娅 · 网页版 '+status.version),rel,button('保存称呼',()=>{state.relation=control.value.trim();save();close();hint('称呼已保存')},'primary'),
    button('陪伴、天气与提醒',care),button('长期记忆',memory),button('聊天记录与诊断',more),
    el('p','',status.configured?'已接入 AI。发送时会将消息、称呼、相关记忆、天气和近期对话交给中转与模型服务。发图时只发送图片、文字和称呼。':'正在使用手机版自带的本地回复。接入 AI 后可看图和自动提取偏好。'),
    el('p','','聊天和记忆在本浏览器加密保存。同一浏览器的使用者可直接查看。清除本站数据会失去记忆并更换匿名身份。'),
    button('清除聊天、记忆和设置',()=>confirmAction('清除当前浏览器的内容？','此操作无法撤销，匿名身份不会改变。',async()=>{
      if(busy)return hint('请先停止回复')
      state=empty();await save();location.reload()
    }),'danger'))
}
function care(){
  const [interval,n]=field('主动聊天间隔（分钟）',state.interval,4)
  const [custom,c]=field('每日提醒，每行一条',state.custom,1200,3)
  c.placeholder='14:30 午休结束\n20:00 记得散步'
  const [city,w]=field('天气城市',state.city,32)
  w.placeholder='留空关闭'
  let {auto,daily}=state
  modal('陪伴与提醒',el('p','','仅网页在前台时生效。主动聊天在 08:00 至 23:00 之间触发，等你回复后才会再次触发。接入 AI 后会消耗额度。'),
    toggle('主动聊天与记忆关怀',auto,v=>auto=v),interval,toggle('早晚安、用餐与喝水提醒',daily,v=>daily=v),custom,city,
    el('p','','填写城市后，浏览器会向 Open-Meteo 查询天气，不读取定位。'),
    button('保存陪伴设置',()=>{
      if(!/^\d+$/.test(n.value)||+n.value<10||+n.value>1440)return hint('间隔应为 10 至 1440 分钟')
      if(c.value.trim()&&!c.value.trim().split('\n').every(line=>/^([01]\d|2[0-3]):[0-5]\d .+/.test(line)))return hint('提醒格式为 14:30 午休结束')
      Object.assign(state,{auto,daily,interval:+n.value,custom:c.value.trim(),city:w.value.trim(),last:Date.now()})
      save();close();updateWeather()
    },'primary'))
}
async function updateWeather(){
  const city=state.city
  weather=$('#weather').textContent=''
  if(!city)return
  try{
    const get=url=>fetch(url,{signal:AbortSignal.timeout(15000),credentials:'omit'}).then(r=>r.json())
    const place=(await get('https://geocoding-api.open-meteo.com/v1/search?count=1&language=zh&name='+encodeURIComponent(city))).results[0]
    const v=(await get('https://api.open-meteo.com/v1/forecast?latitude='+place.latitude+'&longitude='+place.longitude+'&current=temperature_2m,weather_code')).current
    const k=v.weather_code
    if(city===state.city)weather=$('#weather').textContent=(place.name+' '+(k===0?'晴':k<=3?'多云':k<=48?'雾':k>=95?'雷雨':(k>=71&&k<=77||k>=85)?'雪':'雨')+' '+v.temperature_2m+'℃').slice(0,70)
  }catch{hint('天气查询失败，请检查城市或网络')}
}
function tick(){
  if(!state||busy||loading||document.hidden||dialog.open||status.blocked)return
  const now=new Date(),h=now.getHours(),clock=now.toTimeString().slice(0,5)
  const day=now.toDateString()
  if(state.alerts.day!==day)state.alerts={day}
  if(!state.alerts[clock]){
    const notes=state.custom.split('\n').filter(s=>s.startsWith(clock+' ')).map(s=>s.slice(6))
    const pool=status.reminders[clock]||(['10:00','15:00','20:00'].includes(clock)&&status.reminders.water)
    if(state.daily&&pool)notes.push(pick(pool))
    if(notes.length){
      state.alerts[clock]=true
      state.history.push(message(notes.join('\n'),'her',{skip:true}))
      save();render();motion(notes[0]);return
    }
  }
  if(state.auto&&!state.waiting&&!input.value&&!photos.length&&h>=8&&h<23&&Date.now()-state.last>=state.interval*60000)send(true)
}


function attachments(){
  const strip=$('#attachments')
  strip.replaceChildren()
  photos.forEach(({url},i)=>{
    const tile=el('div','tile')
    const img=el('img')
    img.src=url
    img.alt='第 '+(i+1)+' 张'
    img.onclick=()=>{
      const large=img.cloneNode()
      large.className='preview'
      large.ondblclick=()=>large.classList.toggle('zoom')
      modal(img.alt+' / 共 '+photos.length+' 张',large,button('移除图片',()=>{remove();close()}))
    }
    function remove(){
      if(busy||loading)return
      URL.revokeObjectURL(url)
      photos.splice(i,1)
      attachments()
    }
    tile.append(img,button('×',remove,''))
    strip.append(tile)
  })
}
async function addFiles(files){
  if(busy||loading)return
  loading=true
  refresh()
  try{
    for(const file of files){
      if(photos.length>=6){hint('一次最多发送 6 张图片');break}
      if(!file.type.startsWith('image/')||file.type.includes('svg')){hint('请选择照片或位图');continue}
      const url=URL.createObjectURL(file)
      const img=new Image()
      img.src=url
      try{
        await img.decode()
        const w=img.naturalWidth,h=img.naturalHeight
        if(Math.max(w,h)>8192||w*h>50000000){
          URL.revokeObjectURL(url);hint('图片超过 8192 像素或 5000 万像素，请换一张');continue
        }
        if(!photos.length)hint('JPEG 和 PNG 将按原图发送，可能包含拍摄位置等信息。')
        photos.push({url,file})
        attachments()
      }
      catch{URL.revokeObjectURL(url);hint('图片无法打开，请换一张试试')}
    }
  }finally{loading=false;refresh()}
}
// Keep the selected URLs valid during upload, cancellation and retry.
function abortable(task,signal){
  return new Promise((resolve,reject)=>{
    const stop=()=>reject(signal.reason)
    if(signal.aborted)return stop()
    signal.addEventListener('abort',stop,{once:true})
    task.then(resolve,reject).finally(()=>signal.removeEventListener('abort',stop))
  })
}
async function encodeImages(batch,signal,progress){
  const result=[]
  let bytes=0
  for(const [index,{file,url}] of batch.entries()){
    if(signal.aborted)throw Error()
    progress('正在读取图片 '+(index+1)+'/'+batch.length)
    let blob=file
    if(!['image/jpeg','image/png'].includes(file.type)){
      const img=new Image()
      img.src=url
      await abortable(img.decode(),signal)
      const canvas=el('canvas')
      try{
        canvas.width=img.naturalWidth
        canvas.height=img.naturalHeight
        canvas.getContext('2d').drawImage(img,0,0)
        blob=await abortable(new Promise(ok=>canvas.toBlob(ok,'image/png')),signal)
        if(!blob)throw Error()
      }finally{canvas.width=0}
    }
    bytes+=blob.size
    if(bytes>23*1024*1024)throw new RangeError()
    result.push(await abortable(new Promise((ok,fail)=>{
      const reader=new FileReader()
      reader.onload=()=>ok(reader.result)
      reader.onerror=()=>fail(reader.error)
      reader.readAsDataURL(blob)
    }),signal))
  }
  return result
}
function transferView(bubble){
  const caption=el('span','moonReading'),bar=el('progress','transfer')
  const line=el('span'),amount=el('span')
  caption.append(line,amount)
  bar.max=100
  bubble.replaceChildren(caption,bar)
  let value=0
  return (stage,percent)=>{
    const waiting=stage==='等待模型回复'
    // Each hop carries the same image bytes. Model inference has no percentage.
    if(stage==='上传到服务器')value=Math.max(value,Math.floor(percent/2))
    if(stage==='等待服务器接收')value=Math.max(value,50)
    if(stage==='转发给模型')value=Math.max(value,50+Math.floor(percent/2))
    const reading=value>0||stage==='上传到服务器'
    line.textContent=waiting?'嗯…让我想想。':!reading?'让我看看呀…':value<50?'往我这边靠一点…':value<85?'我在仔细看呢…':'就快看完啦…'
    amount.textContent=reading&&!waiting?value+'%':''
    if(reading&&!waiting)bar.value=value
    else bar.removeAttribute('value')
    bar.setAttribute('aria-label',line.textContent)
    log.scrollTop=log.scrollHeight
  }
}
// XHR reports real browser upload bytes and allows incremental NDJSON replies.
function postChat(body,signal,progress,onPartial){
  return new Promise((resolve,reject)=>{
    const xhr=new XMLHttpRequest()
    let offset=0,settled=false
    const cancel=()=>xhr.abort()
    function finish(value,error){
      if(settled)return
      settled=true
      signal.removeEventListener('abort',cancel)
      if(error)reject(error)
      else resolve(value)
    }
    function consume(){
      if(settled||xhr.status!==200)return
      const data=xhr.responseText
      try{
        while(offset<data.length){
          const end=data.indexOf('\n',offset)
          if(end<0)return
          const row=data.slice(offset,end)
          offset=end+1
          if(!row)continue
          const event=JSON.parse(row)
          if(event.done||event.error)return finish(event)
          if(event.partial)onPartial(event.partial)
          if(event.forward!=null)progress?.('转发给模型',event.forward)
          if(event.reading)progress?.('等待模型回复')
        }
      }catch(e){finish(null,e);xhr.abort()}
    }
    xhr.open('POST','/api/chat')
    xhr.setRequestHeader('Content-Type','application/json')
    xhr.timeout=body.images.length?540000:165000
    xhr.onreadystatechange=()=>{
      if(!settled&&xhr.readyState===2)lastTransfer='服务器响应 HTTP '+xhr.status
    }
    if(body.images.length){
      progress('上传到服务器',0)
      xhr.upload.onprogress=e=>{
        if(e.lengthComputable)progress('上传到服务器',Math.floor(100*e.loaded/e.total))
      }
      xhr.upload.onload=()=>progress('等待服务器接收')
    }
    xhr.onprogress=consume
    xhr.onload=()=>{
      if(settled)return
      if(xhr.status!==200){
        try{finish(JSON.parse(xhr.responseText))}catch(e){finish(null,e)}
        return
      }
      consume()
      if(!settled)finish(null,Error())
    }
    xhr.onerror=xhr.onabort=()=>finish(null,Error())
    xhr.ontimeout=()=>{lastTransfer+=' · 超时';finish({error:'等待超时，请稍后重试。'})}
    if(signal.aborted)throw Error()
    signal.addEventListener('abort',cancel,{once:true})
    xhr.send(JSON.stringify(body))
  })
}
function album(){
  const grid=el('div','faces')
  faces.forEach((name,i)=>{
    const b=button(name,()=>{
      const preview=sticker(i)
      preview.className='preview'
      modal(name,preview,button('发给她',()=>{close();send(false,i)},'primary'),button('返回相册',album))
    },'')
    b.prepend(sticker(i))
    grid.append(b)
  })
  modal('表情相册',grid)
}
function resize(){
  input.style.height=''
  if(input.value)input.style.height=Math.min(input.scrollHeight,110)+'px'
  $('#count').textContent=input.value.length>3500?input.value.length+'/4000':''
}
async function send(auto=false,face=-1){
  if(!state||status.blocked||busy||loading)return
  const plain=!auto&&face===-1
  const text=auto?'':plain?input.value.trim():'[表情 · '+faces[face]+']'
  const picture=plain&&photos.length>0
  if(!auto&&!text&&!picture)return
  if(picture&&!status.configured)return hint('接入 AI 后才能看图，图片草稿已保留')
  const intimate=state.intimate===true&&plain&&!picture
  const history=state.history.filter(m=>!!m.intimate===intimate&&!m.skip&&m.kind!=='error').slice(intimate?-18:-17).map(m=>[m.kind,m.text.slice(0,1500)])
  const prior=history.slice().reverse().find(m=>m[0]==='me')?.[1]||''
  const facts=picture||intimate?[]:recall(auto?'':text+(text.length<12?' '+prior.slice(0,80):''))
  const start=Date.now()
  const relation=state.relation||'自然相处'
  lastTransfer=picture?'读取图片':'准备消息'
  const batch=picture?photos.slice():[]
  if(plain){input.value='';resize()}
  busy=true
  controller=new AbortController()
  const {signal}=controller
  let timer,timedOut=false,problem='图片处理失败，请换一张图片。',detail,view
  refresh()
  const label=batch.length===1?'[图片] ':'['+batch.length+' 张图片] '
  const outgoing=auto?null:message(picture?(label+text).trim():text,'me',{face,skip:picture,intimate})
  if(outgoing)state.history.push(outgoing)
  state.waiting=auto
  state.last=start
  try{
    render()
    const bubble=draw(message('正在想…'))
    if(picture){view=transferView(bubble);$('#status').textContent='在看你的图片…'}
    log.scrollTop=log.scrollHeight
    timer=setTimeout(()=>{timedOut=true;controller.abort()},30000)
    const images=picture?await encodeImages(batch,signal,view):[]
    lastTransfer='保存本地消息'
    const body={text,images,intimate,learn:!intimate&&state.learn,relation,auto,weather,history:picture?[]:history,facts}
    problem='消息未能保存。'
    await abortable(save(),signal)
    clearTimeout(timer)
    problem='连接中断，请稍后重试。'
    lastTransfer='提交消息'
    const event=await postChat(body,signal,(label,percent)=>{
      lastTransfer=label+(Number.isFinite(percent)?' '+percent+'%':'')
      view?.(label,percent)
    },partial=>{
      lastTransfer='接收回复数据'
      if(picture)$('#status').textContent='在回你啦…'
      bubble.textContent=partial
      log.scrollTop=log.scrollHeight
    })
    if(event.blocked)status.blocked=true
    if(event.error){
      problem=event.error;detail=event.detail
      if(detail)lastTransfer='模型接口 '+(String(detail).match(/^HTTP \d{3}/)?.[0]||'未完成')
      throw Error()
    }
    const done=event.done
    if(!done)throw Error()
    lastTransfer='回复完成 · '+((Date.now()-start)/1000).toFixed(1)+' 秒'
    if(!intimate&&state.learn&&done.memory&&!state.memory.some(m=>m.text===done.memory)){
      state.memory.push({text:done.memory,pin:false});hint('已记住')
    }
    const debug=state.debug?{称呼:relation,相关记忆:facts,历史条数:body.history.length,图片数:images.length,耗时毫秒:Date.now()-start}:undefined
    state.history.push(message(done.reply,'her',{face:faces.indexOf(done.face),skip:picture,debug,intimate}))
    if(picture){
      batch.forEach(({url})=>URL.revokeObjectURL(url))
      photos=[]
      attachments()
    }
  }catch(error){
    lastTransfer+=' · '+(timedOut?'超时':signal.aborted?'主动停止':error.name==='SyntaxError'?'返回格式错误':'未完成')+' · '+((Date.now()-start)/1000).toFixed(1)+' 秒'
    if(error instanceof RangeError&&picture)problem='原图合计超过 23 MiB，请分批发送。'
    if(picture)state.history=state.history.filter(m=>m!==outgoing)
    const reason=timedOut?'等待超时':signal.aborted?'已停止回复':problem
    state.history.push(message(reason+(picture?' 图片已保留，可重新发送。':''),'error',{detail,intimate}))
    if(plain&&!input.value){input.value=text;resize()}
    return
  }finally{
    clearTimeout(timer)
    busy=false
    refresh();render();save().catch(()=>{})
  }
  motion(state.history[state.history.length-1].text)
}
async function init(){
  const get=async url=>(await fetch(url)).json()
  ;[status,faces]=await Promise.all([get('/api/status'),get('/assets/faces.json')])
  vault=await openVault(status.profile)
  const existing=await vault.read()
  state=existing||empty()
  if(!existing){
    const legacy=JSON.parse(localStorage.getItem('columbina-web-v1')||'null')
    if(legacy?.history?.length>1){
      state.history=legacy.history.map(m=>({...message(m.content,m.role==='user'?'me':'her'),ts:m.ts}))
    }else state.history=[message(status.welcome)]
    if(legacy){
      state.memory=legacy.memory.map(text=>({text,pin:false}))
      state.learn=legacy.learn
      state.relation=legacy.relation
    }
    await save()
    localStorage.removeItem('columbina-web-v1')
  }
  $('#storage').textContent='聊天与记忆仅在此浏览器加密保存'
  $('#memory').onclick=memory
  $('#prefs').onclick=prefs
  $('#moreBtn').onclick=more
  $('#faceBtn').onclick=album
  $('#picBtn').onclick=()=>$('#files').click()
  $('#files').onchange=e=>{addFiles([...e.target.files]);e.target.value=''}
  $('#send').onclick=()=>busy?controller.abort():send()
  input.onkeydown=e=>{
    if(e.isComposing||e.keyCode===229)return
    if(e.key==='Enter'&&!e.shiftKey&&(!matchMedia('(pointer:coarse)').matches||e.ctrlKey)){
      e.preventDefault()
      send()
    }
  }
  input.oninput=resize
  input.onpaste=e=>{if(e.clipboardData.files.length){e.preventDefault();addFiles([...e.clipboardData.files])}}
  refresh();render()
  updateWeather()
  setInterval(updateWeather,7200000)
  setInterval(tick,15000)
  document.addEventListener('visibilitychange',tick)
}
init().catch(()=>{
  $('#status').textContent='未就绪'
  $('#storage').textContent='请检查本机服务和浏览器存储权限，刷新重试'
  $('#send').disabled=true
})



// Temporary, manual diagnostics. Never copy credentials, IDs or message bodies.
function setupConnectionTest(){
  const test=button('连接测试',openTest,'testLink')
  $('#moreBtn').before(test)
  let running=false
  function openTest(){
    const report=el('p','checkReport')
    report.style.whiteSpace='pre-line'
    report.setAttribute('role','status')
    const start=button('开始测试',run,'primary')
    const copy=button('复制结果',async()=>{
      try{await navigator.clipboard.writeText(report.textContent);hint('结果已复制')}
      catch{hint('请长按测试结果手动复制')}
    })
    const note=el('p','','只发送一条固定测试问候，不读取聊天或图片，不写入记忆。可将结果截图发给站长。')
    const supportsStream=typeof ReadableStream!=='undefined'&&typeof ReadableStream.prototype[Symbol.asyncIterator]==='function'
    const compat=[!supportsStream&&'流迭代',typeof TextDecoderStream==='undefined'&&'流解码',!Array.prototype.findLast&&'findLast',!window.isSecureContext&&'安全连接',!window.crypto?.subtle&&'加密'].filter(Boolean)
    const info='浏览器 · '+(compat.length?'缺少 '+compat.join('、')+'（已启用兼容接收）':'兼容检查通过')
    report.textContent=info+(lastTransfer?'\n最近一次发送 · '+lastTransfer:'')
    modal('连接测试',note,report,start,copy)
    async function run(){
      if(busy||running)return hint('请等当前请求结束后再试')
      running=true
      start.disabled=true
      const began=Date.now()
      const stamp=()=>((Date.now()-began)/1000).toFixed(1)+' 秒'
      const lines=['月下私语 · '+new Date().toISOString().slice(0,19)+' UTC',info]
      if(lastTransfer)lines.push('最近一次发送 · '+lastTransfer)
      const cancel=new AbortController()
      let stage='连接网站',timeout,partial=false,received=false
      const show=()=>report.textContent=[...lines,stage+'… '+stamp()].join('\n')
      const interval=setInterval(show,500)
      const setLimit=ms=>{clearTimeout(timeout);timeout=setTimeout(()=>cancel.abort(),ms)}
      const fail=msg=>{lines.push(stage+' · '+msg+' · '+stamp())}
      const stop=()=>cancel.abort()
      dialog.addEventListener('close',stop,{once:true})
      try{
        show()
        setLimit(12000)
        const get=async()=>{
          const res=await fetch('/api/status',{cache:'no-store',signal:cancel.signal})
          if(!res.ok)throw Error('HTTP '+res.status)
          return res.json()
        }
        const a=await get()
        lines.push('网站连接 · 正常 '+stamp())
        stage='验证会话'
        const b=await get()
        if(!a.profile||a.profile!==b.profile)return fail('Cookie 未保留，请允许本站 Cookie')
        if(b.blocked)return fail('当前浏览器已封禁')
        if(!b.configured)return fail('模型未配置')
        lines.push('会话与模型配置 · 正常 '+stamp())
        stage='提交测试消息'
        show()
        setLimit(45000)
        const res=await fetch('/api/chat',{method:'POST',headers:{'Content-Type':'application/json'},signal:cancel.signal,
          body:JSON.stringify({text:'你好，简单打个招呼吧。',images:[],history:[],facts:[],relation:'自然相处',weather:'',learn:false,auto:false})})
        if(!res.ok)return fail('HTTP '+res.status+(res.status===409?'，已有请求在进行':''))
        lines.push('服务器接收 · HTTP 200 '+stamp())
        stage='等待模型回复'
        let pending=''
        function check(chunk){
          pending+=chunk
          const rows=pending.split('\n')
          pending=rows.pop()
          for(const row of rows){
            if(!row)continue
            stage='解析返回数据'
            const event=JSON.parse(row)
            if(event.error){
              const code=String(event.detail||'').match(/^HTTP \d{3}/)
              stage='模型接口'
              fail(code?code[0]:'未能完成回复')
              return true
            }
            if(!partial&&event.partial){
              lines.push('首段回复 · '+stamp())
              partial=true
            }
            if(event.done?.reply){
              lines.push('完整回复 · 正常 '+stamp())
              if(compat.length)lines.push('当前浏览器缺少部分功能，可换系统浏览器对比。')
              return true
            }
            stage=partial?'接收后续回复':'等待模型回复'
          }
          return false
        }
        if(res.body?.getReader&&typeof TextDecoder!=='undefined'){
          const reader=res.body.getReader(),decoder=new TextDecoder()
          for(;;){
            const item=await reader.read()
            if(item.done)break
            received=true
            if(check(decoder.decode(item.value,{stream:true}))){reader.cancel().catch(()=>{});return}
          }
        }else if(check(await res.text()))return
        fail(received?'数据提前结束':'空响应')
      }catch(e){
        fail(cancel.signal.aborted?'超时或已停止':/^HTTP \d{3}$/.test(e.message)?e.message:e.name==='SyntaxError'?'数据格式错误':'连接中断或浏览器不支持')
      }finally{
        clearInterval(interval)
        clearTimeout(timeout)
        dialog.removeEventListener('close',stop)
        running=false
        report.textContent=lines.join('\n')
        start.textContent='重新测试'
        start.disabled=false
      }
    }
  }
}
let lastTransfer=''
setupConnectionTest()
