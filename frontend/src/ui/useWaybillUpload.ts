import { onBeforeUnmount, ref, watch } from 'vue'
import { catalogApi } from '@/api/catalog'
import { SESSION_EXPIRED_EVENT, SESSION_TOKEN_KEY } from '@/api/client'
import { IMAGE_SESSION_CHANGED } from '@/utils/catalogImageCache'
import type { UploadProgress } from '@/utils/imageUpload'

// The selected file belongs only to this draft. Saved rows always use authenticated reads.
export function useWaybillUpload(imageId: () => string | null, apply: (id: string) => void) {
  const localUrl = ref(''), uploading = ref(false)
  let revision = 0
  function clear() {
    revision++
    if (localUrl.value) URL.revokeObjectURL(localUrl.value)
    localUrl.value = ''
  }
  function storage(event: StorageEvent) {
    if (!event.key || event.key === SESSION_TOKEN_KEY) clear()
  }
  watch(imageId, clear, { flush: 'sync' })
  window.addEventListener(IMAGE_SESSION_CHANGED, clear)
  window.addEventListener(SESSION_EXPIRED_EVENT, clear)
  window.addEventListener('storage', storage)
  onBeforeUnmount(() => {
    clear()
    window.removeEventListener(IMAGE_SESSION_CHANGED, clear)
    window.removeEventListener(SESSION_EXPIRED_EVENT, clear)
    window.removeEventListener('storage', storage)
  })
  async function upload(file: File, progress?: UploadProgress) {
    const start = revision
    uploading.value = true
    try {
      const receipt = await catalogApi.uploadImage('PURCHASE_WAYBILL', file, progress)
      if (revision !== start) throw new Error('运单或登录状态已变化，请重新上传。')
      apply(receipt.id)
      if (/^image\/(jpeg|png|webp)$/.test(file.type)) {
        try { localUrl.value = URL.createObjectURL(file) }
        catch { /* A failed local preview still has an authenticated server image. */ }
      }
    } finally {
      uploading.value = false
    }
  }
  return { uploading, upload, localUrl }
}
