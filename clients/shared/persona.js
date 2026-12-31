const fs = require('node:fs')
const path = require('node:path')
const {createCipheriv, createDecipheriv, randomBytes} = require('node:crypto')
const header = Buffer.from('CPROFILE1')
const sealed = path.join(__dirname, 'persona.enc')

function cryptKey() {
  const value = process.env.COLUMBINA_PROFILE_KEY || ''
  if (!/^[a-f0-9]{64}$/i.test(value)) throw Error('需要单独保管的 32 字节解密密钥（64 位十六进制）')
  return Buffer.from(value, 'hex')
}
function decode() {
  const bytes = fs.readFileSync(sealed)
  if (!bytes.subarray(0, header.length).equals(header)) throw Error('资源包格式错误')
  const ivEnd = header.length + 12
  const cipher = createDecipheriv('aes-256-gcm', cryptKey(), bytes.subarray(header.length, ivEnd))
  cipher.setAAD(header)
  cipher.setAuthTag(bytes.subarray(ivEnd, ivEnd+16))
  return Buffer.concat([cipher.update(bytes.subarray(ivEnd+16)), cipher.final()])
}
function stage(target) {
  const bytes = process.env.COLUMBINA_PROFILE_KEY ? decode() : fs.readFileSync(path.join(__dirname,'demo-profile.json'))
  fs.mkdirSync(path.dirname(target), {recursive:true})
  fs.writeFileSync(target, bytes)
}
module.exports = {stage}
if (require.main === module) {
  const [action, file] = process.argv.slice(2)
  if (action === 'unlock' && file) {
    fs.writeFileSync(file, decode(), {flag:'wx',mode:0o600})
  } else if (action === 'seal' && file) {
    const plain = fs.readFileSync(file)
    const profile = JSON.parse(plain)
    const keys = ['persona','style','identity','choices','lines']
    if (Object.keys(profile).length !== keys.length || !keys.every(key=>Object.hasOwn(profile,key))) throw Error('配置文件字段无效')
    const iv = randomBytes(12)
    const cipher = createCipheriv('aes-256-gcm', cryptKey(), iv)
    cipher.setAAD(header)
    const data = Buffer.concat([cipher.update(plain), cipher.final()])
    fs.writeFileSync(sealed, Buffer.concat([header,iv,cipher.getAuthTag(),data]), {flag:'wx'})
  } else throw Error('用法：node persona.js seal|unlock <本机文件>')
}
