const fs = require('node:fs')
const path = require('node:path')
const {stageContent} = require('../shared/content')
const {stageArt} = require('../shared/art')
const {version} = require('../release.json')
const test = process.argv[2] === '--test'
const out = path.resolve(test ? __dirname : process.argv[2] || __dirname)
const source = test ? path.join(__dirname,'test-fixtures') : process.env.COLUMBINA_CONTENT
const data = path.join(out,'data')
const assets = path.join(out,'public/assets')
const stories = stageContent(data, source)
// Earlier generated layouts used separate plaintext fields. They are no longer read.
for(const old of ['persona.txt','identity.md','phrases.json','style.txt']) fs.rmSync(path.join(data,old),{force:true})
stageArt(assets,path.join(assets,'moon.png'),path.join(data,'reference.png'))
fs.copyFileSync(path.join(assets,'moon.png'),path.join(assets,'avatar.png'))
fs.copyFileSync(path.join(__dirname,'../shared/night.webp'),path.join(assets,'night.webp'))
fs.copyFileSync(path.join(__dirname,'../android/app/src/main/assets/faces.json'),path.join(assets,'faces.json'))
fs.writeFileSync(path.join(data,'version.json'),JSON.stringify({version,stories})+'\n')
console.log('跨端版 '+version+' · 运行资源已就绪')
