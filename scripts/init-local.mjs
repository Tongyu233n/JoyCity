// Run once from a fresh clone. Never copy or print an existing secret.
import { randomBytes } from 'node:crypto'
import { readFile, writeFile } from 'node:fs/promises'

const server = new URL('../joy-city-server/', import.meta.url)
const template = await readFile(new URL('.env.example', server), 'utf8')
const key = randomBytes(32).toString('base64')
const config = template.replace(/^joycity\.jwt-key=$/m, 'joycity.jwt-key=' + key)
if (config === template) throw new Error('缺少 joycity.jwt-key 配置占位符')

try {
  await writeFile(new URL('.env', server), config, { flag: 'wx', mode: 0o600 })
  console.log('已创建 joy-city-server/.env 并生成 JWT 密钥。请填写本机 MySQL 和 Redis 的连接信息。')
} catch (e) {
  if (e.code !== 'EEXIST') throw e
  console.log('已保留现有 joy-city-server/.env。体验场需要 server.address=127.0.0.1 和 joycity.venue-demo=true。')
}
