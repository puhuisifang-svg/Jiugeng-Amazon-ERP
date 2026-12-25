import {flushPromises,mount} from '@vue/test-utils'
import {afterEach,beforeEach,describe,expect,it,vi} from 'vitest'
import CandidatePicture from './CandidatePicture.vue'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'

const read=vi.hoisted(()=>vi.fn())
vi.mock('@/api/launch',()=>({readAttachment:read}))
const props={id:'candidate',title:'候选参考图',url:'https://example.invalid/source.jpg'}
const global={stubs:{AuthenticatedCatalogImage:true}}

describe('candidate reference pictures',()=>{
  beforeEach(()=>{
    vi.stubGlobal('IntersectionObserver',undefined)
    read.mockReset()
  })
  afterEach(()=>vi.unstubAllGlobals())
  it('uses original remote images for a large view and thumbnails for small views',async()=>{
    const w=mount(CandidatePicture,{props,global})
    const image=()=>w.getComponent(AuthenticatedCatalogImage)
    expect(image().props('variant')).toBe('thumbnail')
    await w.setProps({gallery:true})
    expect(image().props('variant')).toBe('gallery')
    await w.setProps({large:true,gallery:false})
    expect(image().props('variant')).toBe('original')
    expect(image().props('imageUrl')).toBe(props.url)
    expect(read).not.toHaveBeenCalled()
    w.unmount()
  })
  it('switches attachment resolution and falls back to the original remote image if the attachment fails',async()=>{
    read.mockRejectedValue(new Error('unavailable'))
    const w=mount(CandidatePicture,{props:{...props,file:'photo'},global})
    await flushPromises()
    expect(read).toHaveBeenCalledWith('CANDIDATE',props.id,{id:'photo'},expect.anything(),true)
    await w.setProps({large:true})
    await flushPromises()
    expect(read).toHaveBeenLastCalledWith('CANDIDATE',props.id,{id:'photo'},expect.anything(),false)
    expect(w.getComponent(AuthenticatedCatalogImage).props('variant')).toBe('original')
    w.unmount()
  })
})
