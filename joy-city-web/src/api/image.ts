import axios from 'axios'
import { request, token } from './account'

export type Uploaded = { id: number; url: string | null }

export async function previewFile(id: number, auth = token()) {
  const result = await axios.get<Blob>('/api/v1/files/' + id, {
    headers: { Authorization: 'Bearer ' + auth },
    responseType: 'blob',
    timeout: 10000,
  })
  return URL.createObjectURL(result.data)
}

async function prepare(file: File): Promise<Blob> {
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type))
    throw Error('请选择 JPG、PNG 或 WebP 图片')
  if (file.size > 20 * 1024 * 1024) throw Error('原图需小于 20 MB')
  const bitmap = await createImageBitmap(file).catch(() => {
    throw Error('无法读取这张图片，请更换文件')
  })
  try {
    const scale = Math.min(1, 2400 / Math.max(bitmap.width, bitmap.height))
    if (scale === 1 && file.size < 5 * 1024 * 1024 && file.type !== 'image/webp') return file
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(bitmap.width * scale))
    canvas.height = Math.max(1, Math.round(bitmap.height * scale))
    const ctx = canvas.getContext('2d')!
    ctx.fillStyle = 'white'
    ctx.fillRect(0, 0, canvas.width, canvas.height)
    ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    return await new Promise<Blob>((resolve, reject) =>
      canvas.toBlob((b) => (b ? resolve(b) : reject(Error('图片处理失败'))), 'image/jpeg', 0.88),
    )
  } finally {
    bitmap.close()
  }
}
export async function upload(file: File, auth?: string) {
  const image = await prepare(file)
  const data = new FormData()
  data.append('file', image, image.type === 'image/png' ? 'photo.png' : 'photo.jpg')
  const saved = await request<Uploaded>('POST', '/files', data, auth || true)
  return { ...saved, preview: URL.createObjectURL(image) }
}
