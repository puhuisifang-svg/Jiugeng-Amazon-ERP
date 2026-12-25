import { nextTick, onBeforeUnmount, shallowRef } from 'vue'
import { getSessionToken, SESSION_TOKEN_KEY, SESSION_EXPIRED_EVENT } from '@/api/client'
import { IMAGE_SESSION_CHANGED } from './catalogImageCache'

// Each change also invalidates any object URL still held by a mounted image.
export function useImageSession() {
  const session = shallowRef({ active: true })
  async function changed() {
    // The session store emits before replacing the token. Revoke first, then use the new scope.
    expired()
    const stopped = session.value
    await nextTick()
    if (stopped === session.value && getSessionToken()) session.value = { active: true }
  }
  function expired() { session.value = { active: false } }
  function storage(event: StorageEvent) { if (!event.key || event.key === SESSION_TOKEN_KEY) changed() }
  window.addEventListener(IMAGE_SESSION_CHANGED, changed)
  window.addEventListener(SESSION_EXPIRED_EVENT, expired)
  window.addEventListener('storage', storage)
  onBeforeUnmount(() => {
    window.removeEventListener(IMAGE_SESSION_CHANGED, changed)
    window.removeEventListener(SESSION_EXPIRED_EVENT, expired)
    window.removeEventListener('storage', storage)
  })
  return session
}
