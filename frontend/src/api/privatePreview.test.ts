import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearSessionToken, SESSION_EXPIRED_EVENT, setSessionToken } from './client'
import { clearImageCache, IMAGE_SESSION_CHANGED } from '@/utils/catalogImageCache'
import { readAttachment } from './launch'
import { devBlob } from './visualDevelopment'
import { libraryBlob } from './productLibrary'

describe('private image previews', () => {
  const fetchImage = vi.fn()
  beforeEach(() => {
    setSessionToken('synthetic-viewer', false)
    fetchImage.mockReset().mockImplementation(async () => ({
      ok: true, status: 200, blob: async () => new Blob(['preview'], { type: 'image/jpeg' }),
    }))
    vi.stubGlobal('fetch', fetchImage)
  })
  afterEach(() => { clearImageCache(); clearSessionToken(); vi.unstubAllGlobals() })
  it('coalesces concurrent requests, but never caches original downloads', async () => {
    const candidate = () => readAttachment('CANDIDATE', 'idea', {id:'photo'}, undefined, true)
    const project = () => devBlob('p/files/photo/thumbnail')
    const library = () => libraryBlob('parent', 'photo', true)
    for (const request of [candidate, project, library]) {
      const [first, second] = await Promise.all([request(), request()])
      expect(first).toBe(second)
      expect(await request()).toBe(first)
    }
    expect(fetchImage).toHaveBeenCalledTimes(3)
    expect(fetchImage.mock.calls.map(args => args[0])).toEqual([
      expect.stringContaining('/selection/workbench/idea/pictures/photo'),
      expect.stringContaining('/development/projects/p/files/photo/thumbnail'),
      expect.stringContaining('/products/parent/library/files/photo?thumbnail=true'),
    ])
    for (let i=0; i<2; i++) {
      await devBlob('p/files/photo/preview')
      await readAttachment('CANDIDATE', 'idea', {id:'photo'})
      await libraryBlob('parent', 'photo')
    }
    expect(fetchImage).toHaveBeenCalledTimes(9)
  })
  it('invalidates previews on permission changes, expiry, and new sessions', async () => {
    const read = () => devBlob('project/files/photo/thumbnail')
    await read()
    window.dispatchEvent(new Event(IMAGE_SESSION_CHANGED))
    await read()
    setSessionToken('synthetic-other', false)
    await read()
    expect(fetchImage).toHaveBeenCalledTimes(3)
    const expired = vi.fn()
    window.addEventListener(SESSION_EXPIRED_EVENT, expired, {once:true})
    fetchImage.mockResolvedValueOnce({ok:false, status:401})
    await expect(devBlob('project/files/other/thumbnail')).rejects.toThrow()
    expect(expired).toHaveBeenCalledOnce()
    await read()
    clearSessionToken()
    await expect(read()).rejects.toThrow('请重新登录')
    expect(fetchImage).toHaveBeenCalledTimes(5)
  })
  it('keeps a second caller alive when one view closes and retries invalid content', async () => {
    const path = 'project/files/file/thumbnail'
    const controller = new AbortController()
    const first = devBlob(path, controller.signal)
    const second = devBlob(path)
    controller.abort()
    await expect(first).rejects.toMatchObject({name:'AbortError'})
    await expect(second).resolves.toMatchObject({type:'image/jpeg'})
    expect(fetchImage).toHaveBeenCalledOnce()
    clearImageCache()
    fetchImage.mockResolvedValueOnce({ok:true, blob:async () => new Blob(['oops'], {type:'text/html'})})
    await expect(devBlob(path)).rejects.toThrow('预览图片无效')
    await expect(devBlob(path)).resolves.toMatchObject({type:'image/jpeg'})
  })
})
