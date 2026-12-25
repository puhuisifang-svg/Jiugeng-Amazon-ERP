import { getSessionToken, SESSION_EXPIRED_EVENT } from './client'
import { runtimeConfig } from '@/config/runtime'
import { cachedImage } from '@/utils/catalogImageCache'

// Only immutable image renditions. Downloads and full-size previews stay outside this cache.
export function privatePreview(path: string, signal?: AbortSignal) {
  const token = getSessionToken()
  if (!token) return Promise.reject(new Error('请重新登录'))
  return cachedImage(token, 'preview:' + path, async sharedSignal => {
    if (token !== getSessionToken()) throw new DOMException('Aborted', 'AbortError')
    const response = await fetch(runtimeConfig.apiBaseUrl + path, {
      signal: sharedSignal, cache: 'no-cache', headers: { Authorization: `Bearer ${token}` },
    })
    if (response.status === 401 && token === getSessionToken()) {
      window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
    }
    if (!response.ok) throw new Error('图片加载失败，请重试')
    const image = await response.blob()
    if (!image.size || !/^image\/(?:jpeg|png|webp)$/i.test(image.type)) throw new Error('预览图片无效')
    return image
  }, signal)
}
