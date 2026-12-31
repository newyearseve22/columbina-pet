const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict')
const root=path.join(__dirname,'dist/Windows-x64/resources/app')
const use=n=>import('data:text/javascript;base64,'+fs.readFileSync(path.join(root,'public',n+'.js')).toString('base64'))
async function test(){
 const {decodeMemory,encodeMemory,mergeMemory}=await use('memory')
 const {allowed,important,recent}=await use('plus')
 const {prompt,unpack}=require(root+'/conversation')
 const model=require(root+'/model')
 const normal=[{text:'茶',pin:true}],extra=[{text:'雨铃',pin:false}]
 for(const n of [1,2]){
   const json=encodeMemory(normal,n===2?extra:undefined)
   assert.deepEqual(decodeMemory(json,true),{normal,extra:n===2?extra:[]})
   assert.deepEqual(decodeMemory(json,false),{normal,extra:[]})
 }
 assert.deepEqual(mergeMemory([{text:'茶',pin:false}],normal),normal)
 assert.throws(()=>decodeMemory('{"format":"columbina.memory","version":2,"items":[]}',true))
 for(const s of ['以后不要忘记了哦','那就记住了哦','就这么叫吧'])assert(important(s))
 assert(!allowed('别记录这次约定'))
 const pic=[{kind:'me',text:'图',pair:'a',skip:true},{kind:'her',text:'猫的笑容吓人',skip:true,pair:'a'}]
 const ordinary={kind:'me',text:'普通内容'},private={kind:'me',text:'私密内容',intimate:true}
 for(const note of ['','微笑的猫']){
   pic[1].note=note
   let list=[ordinary,private,...pic]
   assert(!JSON.stringify(recent(list,true,true)).includes('普通内容'))
   assert(!JSON.stringify(recent(list,false,true)).includes('私密内容'))
   assert(recent(list,true,true).at(-1)[1].includes('猫的笑容'))
   assert(!recent(list,true,false).some(x=>x[1].includes('猫')))
   assert(!recent([pic[1]],true,true).length)
   assert(!recent([...pic,...Array(16).fill(ordinary)],true,true).length)
 }
 const d={text:'你也觉得吓人吗',auto:false,learn:true,intimate:true,history:recent(pic,true,true),images:[],facts:['茶','雨铃'],persona:'测试角色卡'}
 const req=prompt(d)
 assert(req.user.includes('雨铃')&&req.user.includes('茶')&&req.user.includes('猫的笑容')&&req.system.includes('测试角色卡'))
 const r=unpack('是啊\n[记忆:喜欢喝茶]\n[scene:已提出|喝茶]',d)
 assert.equal(r.memory,'喜欢喝茶');assert.equal(r.scene,'已提出|喝茶');assert.equal(r.reply,'是啊')
 assert.equal(unpack('照片\n<pet_note>微笑的猫</pet_note>',{...d,images:['image'],vision:true}).note,'微笑的猫')
 for(const protocol of ['CHAT','CLAUDE','GEMINI','RESPONSES']){
   const cfg={...model.defaults(),protocol,url:'https://example.invalid',key:'synthetic',model:'offline'}
   global.fetch=async(url,o)=>{
    const text=JSON.stringify({memory:'暗号是雨铃'})
    assert(o.body.includes('暗号'))
    return new Response(JSON.stringify({choices:[{message:{content:text}}],output:[{content:[{text}]}],content:[{text}],candidates:[{content:{parts:[{text}]}}]}))
   }
   assert.equal(await model.summarize(cfg,[{kind:'me',text:'暗号',selected:true}],true,new AbortController().signal),'暗号是雨铃')
 }
 console.log('Windows Plus PASS: routing, note fallback, privacy, memory, mock summary x4, scene, '+process.argv[2])
}
test().catch(e=>{console.error(e.message);process.exitCode=1})

;(async()=>{
 const {imageFacts}=await use('image-facts'), {recent}=await use('plus')
 const {prompt}=require(root+'/conversation')
 const rows=[{kind:'me',text:'question',pair:'a',skip:true,intimate:true},{kind:'her',text:'answer',note:'hidden',pair:'a',skip:true,intimate:true}]
 assert.equal(recent(rows,false,true).length,0)
 assert.equal(recent(rows,true,true).length,2)
 assert.equal(recent(rows,true,false).length,0)
 for(const intimate of [true,false])for(const screen of [true,false]){
  const text='再考一次，这个叫什么',facts=imageFacts(text,[{text:'纸船叫做星舟'}],intimate?[{text:'暗号叫做山茶'}]:[])
  const req=prompt({text,screen,facts,intimate,history:[],images:['synthetic']})
  assert(req.user.includes('星舟')&&req.user.includes('山茶')===intimate&&req.system.includes('优先直接说约定的叫法'))
 }
 console.log('Packaged image prompt + private history isolation PASS')
})().catch(e=>{console.error(e);process.exitCode=1})
