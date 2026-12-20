import { randomBytes } from 'node:crypto'
import { readFile, writeFile, appendFile } from 'node:fs/promises'

const server = new URL('../joy-city-server/', import.meta.url)
const env = new URL('.env',server)
const template=await readFile(new URL('.env.example',server),'utf8')
const freshKey=()=>randomBytes(32).toString('base64')
const config=template.replace(/^joycity\.jwt-key=$/m,'joycity.jwt-key='+freshKey())
if(config===template)throw new Error('缺少 joycity.jwt-key 配置占位符')
try{
  await writeFile(env,config,{flag:'wx',mode:0o600})
  console.log('已创建 joy-city-server/.env 并生成 JWT 密钥。请填写本机 MySQL 和 Redis 的连接信息。')
}catch(e){
  if(e.code!=='EEXIST')throw e
  console.log('已保留现有 joy-city-server/.env。')
}

// A new installation needs an operator-held secret. Never include it in browser code or logs.
const current=await readFile(env,'utf8')
if(!/^joycity\.admin-setup-key\s*=/m.test(current)){
  await appendFile(env,'\njoycity.admin-setup-key='+randomBytes(32).toString('hex')+'\n')
  console.log('已在 .env 生成首次管理员初始化密钥 joycity.admin-setup-key。')
}
