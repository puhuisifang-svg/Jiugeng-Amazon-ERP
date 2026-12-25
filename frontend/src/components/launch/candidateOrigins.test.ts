import {describe,expect,it,vi} from 'vitest'
import {effectScope,ref} from 'vue'
import {flushPromises} from '@vue/test-utils'
import {useCandidateOrigins} from './candidateOrigins'

const request=vi.hoisted(()=>vi.fn())
vi.mock('@/api/client',()=>({apiRequest:request}))
describe('candidate note attribution',()=>{
  it('labels only fields with evidence, identifies later edits and ignores stale versions',async()=>{
    request.mockResolvedValueOnce({version:2,fields:{reason:'AI',conclusion:'AI_EDITED',simpleRiskNote:'REVISED'}})
    const scope=effectScope(),v=ref(2)
    const {badge,adopt}=scope.run(()=>useCandidateOrigins(()=>'c',()=>v.value,()=>({reason:'text',conclusion:'edited',simpleRiskNote:'note'})))!
    await flushPromises()
    expect(badge('reason','text')).toBe('AI 建议')
    expect(badge('conclusion','edited')).toBe('AI 建议 · 已调整')
    expect(badge('simpleRiskNote','note')).toBe('AI 采纳后已修改')
    expect(badge('reason','new')).toBe('AI 采纳后已修改')
    expect(badge('reason','')).toBe('')
    expect(badge('comparison','text')).toBe('')
    expect(adopt({comparison:'checked'},{id:'t',answer:{comparison:'a',reason:'ignored'}})).toEqual({codexAdopted_comparison:'t'})
    expect(badge('comparison','checked')).toBe('AI 建议 · 已调整')
    request.mockResolvedValueOnce({version:2,fields:{reason:'AI'}})
    v.value=3;await flushPromises()
    expect(badge('reason','text')).toBe('')
    expect(badge('comparison','checked')).toBe('')
    scope.stop()
  })
  it('ignores late responses from the last selection and unavailable data',async()=>{
    let resolve!:(value:unknown)=>void
    request.mockReturnValueOnce(new Promise(r=>{resolve=r})).mockRejectedValueOnce(new Error('unavailable'))
    const scope=effectScope(),id=ref('a')
    const {badge}=scope.run(()=>useCandidateOrigins(()=>id.value,()=>2,()=>({reason:'same'})))!
    id.value='b';await flushPromises()
    resolve({version:2,fields:{reason:'AI'}});await flushPromises()
    expect(badge('reason','same')).toBe('')
    scope.stop()
  })
})
