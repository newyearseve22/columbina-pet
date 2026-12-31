const fs=require('node:fs'),assert=require('node:assert/strict'),path=require('node:path')
async function test(){
 const file=path.join(__dirname,'app/public/image-facts.js')
 const {imageFacts}=await import('data:text/javascript;base64,'+fs.readFileSync(file).toString('base64'))
 const normal=[{text:'纸船灯笼的专属名字是「星舟」'},{text:'密码',pin:true},{text:'无关信息'}]
 const extra=[{text:'暗号是「山茶」'}]
 assert.deepEqual(imageFacts('这个叫什么',normal),[normal[0].text])
 assert.deepEqual(imageFacts('这个叫什么',normal,extra),[normal[0].text,extra[0].text])
 assert.equal(imageFacts('翻译',normal,extra).length,0)
 assert.equal(imageFacts('',Array.from({length:30},(_,i)=>({text:'约定'+i}))).length,5)
 console.log('PASS image memory: alias, layers, exclusion, cap')
}
test().catch(e=>{console.error(e);process.exitCode=1})
