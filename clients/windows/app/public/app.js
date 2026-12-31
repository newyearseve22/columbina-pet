import {imageFacts} from './image-facts.js'
import {bindStageDrag} from './stage-drag.js'
import {recent,allowed,important} from './plus.js'
import {pickMemory, downloadMemory, mergeMemory} from './memory.js'
import {openVault} from './vault.js'
import {openModelSettings} from './models-ui.js'
const desktop=window.desktop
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
const thinkingLines={
  text:['等我想一想。','让我把这句话想完。','我在想怎么跟你说。'],
  photo:['让我仔细看看这张图。','我想多看一眼，再慢慢跟你说。','你给我看的这张，我想好好看看。'],
  album:['让我一张一张看，好吗？','这几张我想放在一起看看。','等我把这几张都看一遍。'],
  screen:['你圈出来的地方，让我看看。','让我看看你那边的画面。','我想仔细看一眼你给我看的这一幕。']
}
const lastThinking=new Map()
function thinkingLine(kind){
  const line=pick(thinkingLines[kind].filter(s=>s!==lastThinking.get(kind)))
  lastThinking.set(kind,line)
  return line
}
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
const empty=()=>({history:[],memory:[],extra:[],learnExtra:true,vision:true,learn:true,relation:'',last:Date.now(),waiting:false,interval:120,city:'',custom:'',alerts:{},auto:false,daily:true,debug:true})
function save(){
  return vault.write(state).catch(()=>{
    $('#storage').textContent='本地保存失败，请检查本机存储空间'
    hint('保存失败，请先导出聊天记录')
    throw Error()
  })
}
function refresh(){
  input.placeholder=state?.intimate?'18+ · 亲密对话…':'想和我聊点什么'
  $('#send').disabled=!state||loading||status.blocked
  $('#send').firstChild.textContent=busy?'停止':'发送'
  $('#picBtn').disabled=busy||loading
  $('#faceBtn').disabled=busy||loading
  $('#status').textContent=status.blocked?'已封禁':busy?'让我想想…':status.configured?'我在听 · AI 已接入':'我在这里 · 本地互动'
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
  if(!visible.length)log.append(el('time','','我在呢。今天想从哪里聊起？'))
  log.scrollTop=log.scrollHeight
}
function messageMenu(m){
  if(busy)return hint('等我把这句话说完，好吗？')
  modal('消息选项',el('p','',m.text.slice(0,200)),
    button('复制',async()=>{try{await navigator.clipboard.writeText(m.text);close();hint('这句话给你，已经可以粘贴了。')}catch{hint('请长按文字复制')}}),
    button('加入长期记忆',()=>selectMessages(m)),
    ...(m.debug?[button('查看诊断',()=>modal('本地诊断',el('p','',JSON.stringify(m.debug,null,2))))]:[]),
    button('删除这条消息',()=>confirmAction('删除这条消息？','你让我记住的事，我还会记得。',()=>{
      scene=null;state.history=state.history.filter(item=>item!==m);save();render()
    }),'danger'))
}
function recall(q,list=state.memory){
  const scores=list.map(({text,pin})=>{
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
let scene=null
function cardEditor(){
  const [box,c]=field('仅在这台电脑上生效',state.persona||'',40000,13)
  modal('人设与角色卡',box,
    button('保存角色卡',async()=>{state.persona=c.value.trim();await save();close();hint('角色卡已保存')},'primary'),
    button('恢复默认卡（保存后生效）',()=>{c.value=''}))
}
function switchMode(){
  if(busy)return hint('请等待当前回复')
  const next=!state.intimate
  confirmAction(next?'我已满 18 岁，开启亲密回应？':'关闭亲密回应？',
    next?'推荐 GPT；DeepSeek、Qwen 等可能拦截，效果随服务商和版本变化。普通记忆继续有效，额外使用亲密记忆。文字、截图或相册图片及相关记忆会发给已配置的 AI（包括视觉模型）。主动问候仍走普通模式。':'隐藏亲密对话和记忆，不删除数据。',
    async()=>{
      if(busy)return hint('请等待当前回复')
      state.intimate=next
      try{await save();scene=null;render();refresh()}
      catch{state.intimate=!next;render();refresh();hint('切换失败，原模式已保留')}
    })
}
function editFact(item,initial='',area='memory',retry){
  if(area==='extra'&&!state.intimate)return
  const [box,c]=field('确认后写入，最多 400 字',item?.text||initial,400,6)
  let pin=!!item?.pin
  modal(area==='extra'?'编辑亲密记忆':'编辑普通记忆',box,toggle('置顶',pin,v=>pin=v),button('保存记忆',async()=>{
    const text=c.value.trim()
    if(!text||text.length>400)return hint('请输入 1–400 字')
    if(area==='extra'&&!state.intimate)return
    if(state[area].some(m=>m!==item&&m.text===text))return hint('已有相同记忆')
    if(item)Object.assign(item,{text,pin})
    else state[area].push({text,pin})
    await save();memory(area);hint('已保存到'+(area==='extra'?'亲密':'普通')+'长期记忆')
  },'primary'),...(retry?[button('重新总结',retry)]:[]),
  ...(item?[button('忘记这条',()=>confirmAction('忘记这条记忆？','聊天记录仍会保留。',async()=>{
    state[area]=state[area].filter(m=>m!==item);await save();memory(area)
  }),'danger')]:[]))
}
function selectMessages(m){
  const area=m.intimate?'extra':'memory'
  const items=state.history.slice(0,state.history.indexOf(m)+1).filter(x=>!!x.intimate===!!m.intimate&&x.kind!=='error').slice(-24)
  const chosen=new Set([m])
  function use(ai){
    const rows=items.filter(x=>chosen.has(x))
    if(!rows.length)return hint('请至少选择一条消息')
    const raw=rows.map(x=>x.text).join('\n')
    if(!ai)return editFact(null,raw,area)
    if(!status.configured)return hint('请先配置 AI 或选择保存原文')
    const i=items.indexOf(rows[0])
    const context=items.slice(Math.max(0,i-6),i).concat(rows)
    async function run(){
      const marker=el('p','','正在整理…')
      modal('AI 总结',marker,button('取消',close))
      const s=await desktop.summary({rows:context.map(x=>({kind:x.kind,text:x.text,selected:chosen.has(x)})),intimate:!!m.intimate}).catch(()=>'')
      if(!marker.isConnected||!dialog.open||!rows.every(x=>state.history.includes(x)))return
      editFact(null,s||raw,area,run)
      if(!s)hint('未生成摘要，已显示原文')
    }
    confirmAction('总结选中消息？','将选中消息及此前 '+(context.length-rows.length)+' 条同区文字发给当前 AI，每条最多 1500 字，不发送图片。',run)
  }
  modal('多选 · 加入长期记忆',button('AI 总结',()=>use(true),'primary'),button('保存原文',()=>use(false)),
    ...[...items].reverse().map(x=>toggle((x.kind==='her'?'娅娅：':'我：')+x.text.slice(0,80),x===m,v=>v?chosen.add(x):chosen.delete(x))))
}
function memory(area){
  const both=!!state.intimate
  if(area!=='memory'&&area!=='extra')area=both?'extra':'memory'
  if(!both)area='memory'
  const extra=area==='extra',learn=extra?'learnExtra':'learn'
  modal(extra?'亲密记忆 · 18+':'普通长期记忆',
    ...(both?[button(extra?'查看普通记忆':'查看亲密记忆',()=>memory(extra?'memory':'extra'))]:[]),
    toggle('自动记住重要信息',state[learn],v=>{state[learn]=v;save()}),
    el('p','','重要约定漏记时可能额外请求一次 AI。右键消息可多选总结。'),
    button('＋ 添加记忆',()=>editFact(null,'',area),'primary'),
    button(both?'导出全部长期记忆':'导出长期记忆',()=>confirmAction('导出明文 JSON？',both?'包含普通和亲密记忆及置顶状态，请妥善保管。':'仅包含普通记忆和置顶状态。',()=>{
      if(both===!!state.intimate)downloadMemory(state.memory,both?state.extra:undefined).catch(e=>hint(e.message))
    })),
    button('导入长期记忆',()=>pickMemory(({normal,extra})=>{
      if(both!==!!state.intimate)return
      confirmAction('合并普通 '+normal.length+' 条'+(both?'、亲密 '+extra.length+' 条':'（仅导入普通记忆）')+'？','分区去重并合并置顶状态。',async()=>{
        if(both!==!!state.intimate)return
        const old=[state.memory,state.extra]
        state.memory=mergeMemory(state.memory,normal)
        if(both)state.extra=mergeMemory(state.extra,extra)
        try{await save();memory(area);hint('记忆已合并')}catch{[state.memory,state.extra]=old}
      })
    },hint,both)))
  const list=state[area]
  if(!list.length)panel.append(el('p','','这一页还是空的。'))
  else panel.append(...[...list].reverse().sort((a,b)=>b.pin-a.pin).map(m=>button((m.pin?'★  ':'')+m.text,()=>editFact(m,'',area))),
    button('清空本区记忆',()=>confirmAction('仅清空当前分区？','保留聊天记录和另一区记忆。',async()=>{state[area]=[];await save();memory(area)}),'danger'))
}
function exportChat(){
  const txt=state.history.filter(m=>!m.intimate||state.intimate).map(m=>[new Date(m.ts).toLocaleString(),{her:'哥伦比娅',me:'我',error:'提示'}[m.kind],m.text,m.detail,m.debug?JSON.stringify(m.debug):''].filter(Boolean).join('\n')).join('\n')
  desktop.exportText(txt).then(ok=>{if(ok)hint('我们聊过的话，都收在你选的文件里了。')}).catch(()=>hint('导出失败，请检查保存位置'))
}
function more(){
  if(busy)return hint('等我把这句话说完，好吗？')
  modal('聊天记录',button('导出聊天日志',()=>confirmAction('导出明文 TXT？','文件里会有我们的私聊和已记录的诊断信息，是明文。要给别人看，先过一眼，好吗？',exportChat)),
    toggle('在本机记录诊断详情',state.debug,v=>{state.debug=v;save()}),
    el('p','','记录回复耗时、关联记忆、称呼和上下文条数。点击消息可查看。删除记忆后，旧诊断中仍可能保留副本。'),
    button('仅清空诊断',()=>confirmAction('删除诊断记录和错误详情？','我们聊过的话和记下的事都会留下。',()=>{state.history.forEach(m=>{delete m.debug;delete m.detail});save();render()})),
    button('清空对话',()=>confirmAction('清空聊天记录？','你让我记住的事，还有你的设置，都会留下。',()=>{scene=null;state.history=[];desktop.newSession();save();render()}),'danger'))
}
async function prefs(){
  const options=await desktop.options()
  const login=toggle('开机自启动（登录 Windows 后显示桌宠）',options.login,async checked=>{
    const current=await desktop.setLogin(checked)
    login.querySelector('input').checked=current.login
    if(current.login!==checked)hint('设置未生效，请检查 Windows 启动应用设置')
  })
  const shortcutLabel=el('label','','分享屏幕快捷键')
  const keys=el('select')
  options.shortcuts.forEach(key=>keys.add(new Option(key,key)))
  keys.value=options.shortcut
  keys.onchange=async()=>{
    const result=await desktop.setShortcut(keys.value)
    if(result.error){hint(result.error);keys.value=(await desktop.options()).shortcut}
    else hint('下次想给我看屏幕，按 '+keys.value+' 就好。')
  }
  shortcutLabel.append(keys)

  const [rel,control]=field('称呼与关系',state.relation)

  const word=el('span','relationship-word','关系')
  rel.firstChild.textContent='称呼与'
  rel.firstChild.after(word)
  let taps=0
  word.onclick=e=>{
    e.preventDefault()
    if(++taps===5){taps=0;switchMode()}
  }
  control.placeholder='例如，叫我小月，我们是好朋友'
  modal('设置',el('p','','哥伦比娅 Plus · Windows '+status.version),login,shortcutLabel,...(options.shortcutActive?[]:[el('p','warnText','当前快捷键被占用，可换一个或在桌宠右键菜单中选择「分享屏幕」。')]),rel,button('保存称呼',async()=>{state.relation=control.value.trim();await save();close();hint(state.relation?'好，以后就照你说的称呼你。':'好，那就先随意一点。')},'primary'),
    button('AI 接口与模型',modelSettings),
    button('人设与角色卡',cardEditor),
    toggle('记住近期看图对话 · 保留图片问答和笔记',state.vision,v=>{state.vision=v;save()}),button('收起到桌宠',()=>{close();desktop.petMode()}),button('陪伴、天气与提醒',care),button('长期记忆',memory),button('聊天记录与诊断',more),
    el('p','',status.configured?'和我用 AI 聊天时，你选的接口会收到聊天所需的上下文，包括称呼、相关记忆和近期对话。给我看图时，也会发去这次的图片和问题。分享屏幕时还可以附上我的参考图。':'现在我用本地回复陪你说说话。接上 AI 后，我也能看你发来的图片，留意你提过的喜好。'),
    el('p','','我们的聊天和记忆，都加密收在你这个 Windows 账号的应用数据目录里。'),
    button('清除聊天、记忆和陪伴设置',()=>confirmAction('清除本机聊天、记忆和陪伴设置？','此操作无法撤销。',async()=>{
      if(busy)return hint('我还在回你。先点一下「停止」，好吗？')
      scene=null;state=empty();await save();location.reload()
    }),'danger'))
}
function care(){
  const [interval,n]=field('主动聊天间隔（分钟）',state.interval,4)
  const [custom,c]=field('每日提醒，每行一条',state.custom,1200,3)
  c.placeholder='14:30 午休结束\n20:00 记得散步'
  const [city,w]=field('天气城市',state.city,32)
  w.placeholder='留空关闭'
  let {auto,daily}=state
  modal('陪伴与提醒',el('p','','桌宠开着、桌面也解锁的时候，我就能提醒你。要是你愿意，我会在 08:00 到 23:00 之间主动来聊天，等你回我再来。用 AI 主动聊天也会消耗接口额度。'),
    toggle('主动聊天与记忆关怀',auto,v=>auto=v),interval,toggle('早晚安、用餐与喝水提醒',daily,v=>daily=v),custom,city,
    el('p','','告诉我城市名，我就去 Open-Meteo 看看那里的天气。只用城市名就够了，不会读取你的位置。'),
    button('保存陪伴设置',async()=>{
      if(!/^\d+$/.test(n.value)||+n.value<10||+n.value>1440)return hint('间隔应为 10 至 1440 分钟')
      if(c.value.trim()&&!c.value.trim().split('\n').every(line=>/^([01]\d|2[0-3]):[0-5]\d .+/.test(line)))return hint('提醒格式为 14:30 午休结束')
      Object.assign(state,{auto,daily,interval:+n.value,custom:c.value.trim(),city:w.value.trim(),last:Date.now()})
      await save();close();hint('记下了，就按你选的时间来。');updateWeather()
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
async function tick(){
  if(!state||busy||loading||document.querySelector('dialog[open]')||status.blocked)return
  if(!await desktop.awake())return
  const now=new Date(),h=now.getHours(),clock=now.toTimeString().slice(0,5)
  const day=now.toDateString()
  if(state.alerts.day!==day)state.alerts={day}
  if(!state.alerts[clock]){
    const notes=state.custom.split('\n').filter(s=>s.startsWith(clock+' ')).map(s=>s.slice(6))

    if(notes.length){
      state.alerts[clock]=true;state.lastCare=Date.now()
      state.history.push(message(notes.join('\n'),'her',{skip:true}))
      save();render();motion(notes[0]);desktop.notice(notes.join("\n"));return
    }
  }
  if(input.value||photos.length||Date.now()-state.last<180000||Date.now()-(state.lastCare||0)<600000)return
  if(state.daily){
    const minute=h*60+now.getMinutes()
    const slot=['08:00','12:00','18:30','22:30','23:30','09:30','11:30','13:30','15:30','17:30','19:30'].find(t=>{
      const d=minute-Number(t.slice(0,2))*60-Number(t.slice(3))
      return d>=0&&d<10&&!state.alerts[t]
    })
    if(slot){state.alerts[slot]=true;return send(true,-1,slot)}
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
      modal(img.alt+' / 共 '+photos.length+' 张',large,...(i?[button('移到最前',()=>{if(busy||loading)return;photos.unshift(...photos.splice(i,1));attachments();close()})]:[]),button('移除图片',()=>{remove();close()}))
    }
    function remove(){
      if(busy||loading)return
      URL.revokeObjectURL(url)
      photos.splice(i,1)
      attachments()
    }
    tile.append(el('span','photo-number',String(i+1)),img,button('×',remove,''))
    strip.append(tile)
  })
}
async function addFiles(files,screenImage=false){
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
        if(!screenImage&&photos.some(p=>p.screen)){URL.revokeObjectURL(url);hint('请先发送或移除截图');break}
        photos.push({url,file,screen:screenImage})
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
    progress(index+1)
    let blob=file
    if(!batch[index].screen){
      const img=new Image()
      img.src=url
      await abortable(img.decode(),signal)
      const canvas=el('canvas')
      try{
        const multi=batch.length>1
        const scale=Math.min(1,(multi?1536:2048)/Math.max(img.naturalWidth,img.naturalHeight))
        canvas.width=Math.max(1,Math.round(img.naturalWidth*scale))
        canvas.height=Math.max(1,Math.round(img.naturalHeight*scale))
        const ctx=canvas.getContext('2d')
        if(multi){ctx.fillStyle='#fff';ctx.fillRect(0,0,canvas.width,canvas.height)}
        ctx.drawImage(img,0,0,canvas.width,canvas.height)
        blob=await abortable(new Promise(ok=>canvas.toBlob(ok,multi?'image/jpeg':'image/png',.90)),signal)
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
async function postChat(body,signal){
  const cancel=()=>desktop.stop()
  signal.throwIfAborted()
  signal.addEventListener('abort',cancel,{once:true})
  try{
    return await desktop.reply(body)
  }finally{signal.removeEventListener('abort',cancel)}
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
async function send(auto=false,face=-1,cue=""){
  if(!state||status.blocked||busy||loading)return
  const plain=!auto&&face===-1
  const text=auto?'':plain?input.value.trim():'[表情 · '+faces[face]+']'
  const picture=plain&&photos.length>0
  if(!auto&&!text&&!picture)return
  if(picture&&!status.configured)return hint('图片给你留着呢。在设置里接上能看图的 AI，我们就能一起看了。')
  const intimate=state.intimate===true&&plain
  const history=recent(state.history,intimate,state.vision&&!auto,picture)
  const area=intimate?'extra':'memory'
  const learn=!auto&&!picture&&state[intimate?'learnExtra':'learn']&&allowed(text)
  const pair=picture?crypto.randomUUID():null
  const prior=history.slice().reverse().find(m=>m[0]==='me')?.[1]||''
  const query=auto?'':text+(text.length<12?' '+prior.slice(0,80):'')
  const facts=picture?imageFacts(text,state.memory,intimate?state.extra:[]):[...new Set([...recall(query),...(intimate?recall(query,state.extra):[])])]
  const start=Date.now()
  const relation=state.relation||'自然相处'
  const batch=picture?photos.slice():[]
  if(plain){input.value='';resize()}
  busy=true
  controller=new AbortController()
  const {signal}=controller
  let timer,timedOut=false,problem='图片处理失败，请换一张图片。',detail
  refresh()
  const label=batch.length===1?'[图片] ':'['+batch.length+' 张图片] '
  const outgoing=auto?null:message(picture?(label+text).trim():text,'me',{face,skip:picture,pair,intimate})
  if(outgoing)state.history.push(outgoing)
  if(!auto)state.waiting=false
  if(!auto)state.last=start
  try{
    render()
    const kind=!picture?'text':batch[0].screen?'screen':batch.length>1?'album':'photo'
    const bubble=draw(message(picture?'给我一点时间，好吗？':thinkingLine(kind)))
    log.scrollTop=log.scrollHeight
    timer=setTimeout(()=>{timedOut=true;controller.abort()},30000)
    const images=picture?await encodeImages(batch,signal,n=>{
      $('#status').textContent=batch.length>1?'把图排好 · '+n+'/'+batch.length:'等图片过来…'
    }):[]
    const body={text,images,screen:picture&&batch[0].screen,intimate,learn,relation,auto,weather,history:picture&&!state.vision?[]:history,facts,persona:state.persona,vision:state.vision,cue,scene:intimate&&!picture&&scene&&Date.now()-scene.time<900000?scene.value:undefined}
    problem='消息未能保存。'
    await abortable(save(),signal)
    clearTimeout(timer)
    problem='连接中断，请稍后重试。'
    if(picture){
      bubble.textContent=thinkingLine(kind)
      $('#status').textContent='我在看呢'
    }
    if(picture&&!!state.intimate!==intimate)throw Error("模式切换")
    const event=await postChat(body,signal)
    signal.throwIfAborted()
    if(event.error){
      problem=event.error;detail=event.detail
      throw Error()
    }
    const done=event.done
    if(!done)throw Error()
    if(auto&&(input.value||photos.length||dialog.open||Date.now()-start>120000||!await desktop.awake()))return
    if(intimate&&!picture)scene=done.scene?{value:done.scene,time:Date.now()}:null
    const debug=state.debug&&!intimate?{称呼:relation,相关记忆:picture?[]:facts,历史条数:body.history.length,图片数:images.length,耗时毫秒:Date.now()-start}:undefined
    state.history.push(message(done.reply,'her',{face:faces.indexOf(done.face),skip:picture,pair,note:done.note,debug,intimate}))
    const commit=async note=>{
      if(!note||!state.history.includes(outgoing)||!!state.intimate!==intimate||!state[intimate?'learnExtra':'learn']||state[area].some(m=>m.text===note))return
      state[area].push({text:note,pin:false})
      await save()
      hint('已保存到'+(intimate?'亲密':'普通')+'长期记忆')
    }
    if(learn&&done.memory)await commit(done.memory)
    else if(learn&&status.configured&&!done.storyUsed&&important(text)){
      const rows=state.history.filter(x=>!!x.intimate===intimate&&!x.skip&&x.kind!=='error').slice(-9)
      desktop.summary({intimate,rows:rows.map(x=>({text:x.text,kind:x.kind,selected:x===outgoing}))}).then(s=>{
        if(rows.every(x=>state.history.includes(x)))return commit(s)
      }).catch(()=>{})
    }
    if(!auto)state.last=Date.now()
    if(auto){state.lastCare=Date.now();if(!cue)state.waiting=true}
    desktop.notice(done.reply,!auto)
    if(picture){
      batch.forEach(({url})=>URL.revokeObjectURL(url))
      photos=[]
      attachments()
    }
  }catch(error){
    if(error instanceof RangeError&&picture)problem='原图合计超过 23 MiB，请分批发送。'
    if(picture)state.history=state.history.filter(m=>m!==outgoing)
    if(auto){if(!cue)state.waiting=false;state.lastCare=Date.now();return}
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
  ;[status,faces]=await Promise.all([desktop.status(),get('/assets/faces.json')])
  vault=await openVault(status.profile)
  const existing=await vault.read()
  state={...empty(),...existing}
  if(existing && existing.learnExtra===undefined)state.learnExtra=state.learn!==false
  if(!existing){
    state.history=[message(status.welcome)]
    await save()
  }
  $('#storage').textContent='我们聊过的话，都收在这台电脑里。'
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
  const full=button('完整聊天',()=>desktop.fullChat(),'full-chat')
  document.querySelector('nav').prepend(full)
  desktop.onMode(compact=>{document.body.classList.toggle('compact',compact);if(compact)input.focus()})
  document.addEventListener('keydown',e=>{if(e.key==='Escape'&&!document.querySelector('dialog[open]')&&document.body.classList.contains('compact'))desktop.petMode()})
  const float=button('收起到桌宠',()=>desktop.petMode(),'collapse-chat')
  float.title='隐藏聊天窗口，保留桌宠'
  const minimize=el('span','minimize-mark','−');minimize.setAttribute('aria-hidden','true');float.prepend(minimize)
  document.querySelector('nav').prepend(float)
  const captureButton=button('分享屏幕',captureScreen,'')
  captureButton.title='分享整个屏幕、一个窗口或框选区域'
  $('#faceBtn').after(captureButton)
  desktop.onCapture(captureScreen)
  desktop.onFocus(()=>{if(!dialog.open)input.focus()})
  refresh();render()
  updateWeather()
  setInterval(updateWeather,7200000)
  setInterval(tick,15000)
  document.addEventListener('visibilitychange',tick)
}
init().catch(()=>{
  $('#status').textContent='未就绪'
  $('#storage').textContent='请检查本机存储空间和权限，重新打开程序'
  input.placeholder=state?.intimate?'18+ · 亲密对话…':'想和我聊点什么'
  $('#send').disabled=true
})



async function modelSettings(){
  if(busy)return hint('我还有一句话没说完，等我一下。')
  await openModelSettings({desktop,el,button,modal,field,toggle,hint,close,onSaved:async()=>{
    status=await desktop.status();refresh();await prefs()
  }})
}
let capturing=false
async function captureScreen(){
  if(capturing||!state||document.querySelector('.screen-preview'))return
  capturing=true
  try{
    const shot=await desktop.capture()
    if(shot.canceled)return
    if(shot.error){await desktop.fullChat();return hint(shot.error)}
    const preview=el('dialog','screen-preview')
    const img=el('img','preview')
    img.src=shot.url
    img.alt='分享预览 · '+shot.label
    img.ondblclick=()=>img.classList.toggle('zoom')
    const [label,question]=field('想让我看看哪里？',input.value,4000,2)
    question.placeholder='想问什么，都可以写在这里。'
    const note=el('p','warnText')
    const cancel=()=>preview.close()
    let sending=false
    const copy=async()=>{
      if(await desktop.copyShot(shot.url))cancel()
      else note.textContent='复制失败，请重新截图'
    }
    const submit=async()=>{
      if(!status.configured){note.textContent='想和我一起看图的话，先在设置里给我接上能看图的模型吧。';return}
      if(photos.length||busy||loading){note.textContent='请先处理聊天中的图片草稿或等待当前回复结束。';return}
      sending=true
      const raw=atob(shot.url.split(',')[1]),bytes=Uint8Array.from(raw,c=>c.charCodeAt(0))
      const file=new File([bytes],'当前屏幕.png',{type:'image/png'})
      input.value=question.value.trim()||'看看这个，跟我聊聊你在意的内容吧。'
      cancel()
      if(dialog.open)close()
      await addFiles([file],true)
      if(photos.length)await send()
    }
    preview.append(el('h2','','分享屏幕 · '+shot.label),img,label,note,button('发送给哥伦比娅',submit,'primary'),button('复制图片',copy),button('取消',cancel))
    document.body.append(preview)
    preview.showModal()
    const timer=setTimeout(cancel,180000)
    preview.addEventListener('close',()=>{
      clearTimeout(timer);preview.remove();img.removeAttribute('src');shot.url=''
      if(shot.returnToPet&&!sending)desktop.hideChat()
    },{once:true})
  }finally{capturing=false}
}
