import { mount, flushPromises } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ProjectCreate from '@/components/development/ProjectCreate.vue'
import QuickDraft from './QuickDraft.vue'

const h = vi.hoisted(() => ({ list: vi.fn(), draft: vi.fn(), employees: vi.fn() }))
vi.mock('@/api/candidates', () => ({ candidatesApi: { list: h.list, draft: h.draft } }))
vi.mock('@/api/visualDevelopment', () => ({ visualDevelopment: { employees: h.employees } }))
vi.mock('@/state/session', () => ({ session: { canAccess: () => true, user: { value: { id: 'tester' } } } }))
const global = { stubs: {
  AccessDialog: { template: '<section><slot/><slot name="footer"/></section>' },
  CandidatePicture: true, DatePicker: true,
} }
const primary = { id:'example', title:'Example', source:'OTHER', state:'NEW', legacy_state:'NEW', owner:'test',
  version:3, followVersion:2, document:{ conclusion:'Round corners', market:'JP' } }

beforeEach(() => {
  vi.clearAllMocks()
  h.list.mockResolvedValue({ items:[primary], total:1 })
  h.employees.mockResolvedValue([])
})

describe('direct candidate handover', () => {
  it('uses the same explicit confirmation from development and keeps the selection on cancel', async () => {
    const w=mount(ProjectCreate,{ props:{ employees:[] },global })
    await flushPromises()
    expect(h.list).toHaveBeenCalledWith(expect.objectContaining({state:'TODO'}))
    expect(w.text()).not.toMatch(/审核|已通过|重建/)
    await w.get('.np-candidates button').trigger('click')
    await w.get('.dev-primary').trigger('click')
    expect(w.getComponent(QuickDraft).props('direction')).toBe('Round corners')
    expect(h.draft).not.toHaveBeenCalled()
    w.getComponent(QuickDraft).vm.$emit('close')
    await flushPromises()
    expect(w.get('.np-candidates button').attributes('aria-pressed')).toBe('true')
    await w.get('.dev-primary').trigger('click')
    h.draft.mockResolvedValueOnce({id:'project'})
    await w.get('#pick-draft').trigger('submit')
    await flushPromises()
    expect(h.draft).toHaveBeenCalledExactlyOnceWith('example',expect.objectContaining({
      version:3, followVersion:2, direction:'Round corners', transfer:expect.objectContaining({title:'Example',market:'JP'}),
    }))
    expect(w.emitted('created')).toEqual([['project',false]])
    w.unmount()
  })
  it('prevents a second submit and retains the direction on conflict', async () => {
    const w=mount(QuickDraft,{props:{primary,direction:'Keep this change'},global})
    let fail!: (reason:Error)=>void
    h.draft.mockImplementationOnce(()=>new Promise((_,reject)=>{fail=reject}))
    const form=w.get('#pick-draft')
    await form.trigger('submit')
    await form.trigger('submit')
    expect(h.draft).toHaveBeenCalledTimes(1)
    fail(new Error('状态已变化'))
    await flushPromises()
    expect(w.get('[role=alert]').text()).toBe('状态已变化')
    expect(w.get<HTMLTextAreaElement>('textarea').element.value).toBe('Keep this change')
    expect(w.emitted('created')).toBeUndefined()
    w.unmount()
  })
  it('blocks known risks from every entry', async () => {
    const w=mount(QuickDraft,{props:{primary:{...primary,document:{simpleRisk:'BLOCKED'}},direction:''},global})
    await w.get('#pick-draft').trigger('submit')
    expect(w.get('[role=alert]').text()).toContain('阻断风险')
    expect(h.draft).not.toHaveBeenCalled()
    w.unmount()
  })
})
