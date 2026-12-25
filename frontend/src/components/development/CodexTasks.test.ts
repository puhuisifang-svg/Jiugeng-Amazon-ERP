import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import CodexTasks from './CodexTasks.vue'
import { parseSketch } from './designSketch'

const request = vi.hoisted(() => vi.fn())
vi.mock('@/api/client', () => ({ apiRequest: request }))
vi.mock('./DevelopmentImage.vue', () => ({ default: { template: '<span />' } }))

const props = {
  projectId: 'project-1', styleId: '', kind: 'analysis' as const,
  values: { goal: '原始目标', risk: '原有风险', context: '只读资料' },
  labels: { goal: '改款目标', risk: '风险分析' },
  fileIds: [] as string[],
}
const task = {
  id: 'task-1', state: 'RETURNED', stale: false,
  source: { ...props, files: [], title: '测试项目', variant: '', prompt: '给出建议' },
  answer: { goal: '目标建议', risk: '风险建议' },
}
function mockApi(active: unknown) {
  request.mockImplementation(async (path: string, init?: RequestInit) => {
    if (path.includes('/current?')) return active
    if (path.endsWith('/pair')) return {}
    const body = JSON.parse(String(init?.body))
    if (path.endsWith('/resolve')) return body.selected
    if (path.endsWith('/submit')) return { ...task, state: 'QUEUED', answer: null, source: { ...body, files: [] } }
    throw new Error('意外请求')
  })
}
describe('机会分析条件',()=>{
 it('仅对同一有效查询提供恢复，已更新来源仍需重提',async()=>{
  const evidence=JSON.stringify({资料:{term:{term:'sample',period:'2026-11'}}})
  for(const stale of [false,true]){
   mockApi({...task,stale,source:{...task.source,values:{evidence}}})
   const w=mount(CodexTasks,{props:{...props,projectId:'opportunity:example',embedded:true}})
   await flushPromises()
   const restore=w.findAll('button').find(b=>b.text()==='恢复本次分析条件')
   expect(!!restore).toBe(!stale)
   if(restore){
    await restore.trigger('click')
    expect(w.emitted('restoreEvidence')?.[0]).toEqual([evidence])
   }
   w.unmount()
  }
 })
})
describe('设计草图', () => {
  it('仅接受画布内的结构示意，拒绝空图、外链、越界或过多图元', () => {
    const draw = (shapes: unknown[]) => parseSketch(JSON.stringify({ title: '结构图', shapes }))
    const outline = ['rect', 30, 50, 460, 200]
    expect(draw([outline, ['text', 50, 100, '尺寸待核查']])?.shapes).toHaveLength(2)
    expect(draw([['text', 50, 100, '无结构']])).toBeUndefined()
    expect(draw([outline, ['image', 0, 0, 'https://example.invalid/']])).toBeUndefined()
    expect(draw([['circle', 10, 10, 30]])).toBeUndefined()
    expect(draw([['rect', 10, 10, 1000, 600]])).toBeUndefined()
    expect(draw(Array(181).fill(outline))).toBeUndefined()
    expect(parseSketch('<svg/>')).toBeUndefined()
  })
})

describe('Codex 任务面板', () => {
  beforeEach(() => { request.mockReset() })

  it('仅展开时读取状态，不自动提交或附加文件', async () => {
    mockApi({})
    const panel = mount(CodexTasks, { props: { ...props, fileIds: ['preview-1'] } })
    expect(request).not.toHaveBeenCalled()
    await panel.get('[aria-expanded]').trigger('click')
    await flushPromises()
    expect(request).toHaveBeenCalledTimes(2)
    expect(panel.get<HTMLInputElement>('input[type=checkbox]').element.checked).toBe(false)
    await panel.get('button.dev-primary').trigger('click')
    await flushPromises()
    const sent = request.mock.calls.find(([path]) => String(path).endsWith('/submit'))
    expect(JSON.parse(sent?.[1].body)).toMatchObject({ values: props.values, labels: props.labels, fileIds: [] })
    expect(panel.text()).toContain('待人工领取')
    expect(panel.emitted('apply')).toBeUndefined()
    panel.unmount()
  })

  it('先由人工勾选并编辑，只把选中的字段带入编辑区', async () => {
    mockApi(task)
    const panel = mount(CodexTasks, { props })
    await panel.get('[aria-expanded]').trigger('click')
    await flushPromises()
    expect(panel.get('button.dev-primary').attributes()).toHaveProperty('disabled')
    expect(panel.text()).toContain('原始目标')
    await panel.get('input[value="goal"]').setValue(true)
    await panel.get('.jg-ct-compare textarea').setValue('优化后的目标')
    await panel.get('button.dev-primary').trigger('click')
    await flushPromises()
    expect(panel.emitted('apply')).toEqual([[{ goal: '优化后的目标' }]])
    expect(panel.text()).toContain('请核对后保存')
    panel.unmount()
  })

  it('本地编辑或服务端资料过期时禁止覆盖', async () => {
    mockApi(task)
    const panel = mount(CodexTasks, { props })
    await panel.get('[aria-expanded]').trigger('click')
    await flushPromises()
    await panel.get('input[value="goal"]').setValue(true)
    await panel.setProps({ values: { ...props.values, risk: '刚刚录入了新信息' } })
    expect(panel.text()).toContain('来源已更新')
    expect(panel.get('button.dev-primary').attributes()).toHaveProperty('disabled')
    mockApi({ ...task, stale: true })
    await panel.setProps({ values: props.values })
    await panel.get('.jg-ct-bar button.dev-link').trigger('click')
    await flushPromises()
    expect(panel.text()).toContain('来源已更新')
    expect(panel.get('button.dev-primary').attributes()).toHaveProperty('disabled')
    expect(panel.emitted('apply')).toBeUndefined()
    panel.unmount()
  })

  it('同一 SKU 资料版本变化时，即使文字相同也不能采用旧建议', async () => {
    mockApi({ ...task, revision: 5 })
    const panel = mount(CodexTasks, { props: { ...props, projectId: 'sku:product', styleId: 'sku1', kind: 'listing', revision: 5 } })
    await panel.get('[aria-expanded]').trigger('click')
    await flushPromises()
    await panel.get('input[value="goal"]').setValue(true)
    expect(panel.get('button.dev-primary').attributes()).not.toHaveProperty('disabled')
    await panel.setProps({ revision: 6 })
    expect(panel.text()).toContain('来源已更新')
    expect(panel.get('button.dev-primary').attributes()).toHaveProperty('disabled')
    expect(panel.emitted('apply')).toBeUndefined()
    panel.unmount()
  })

  it('切换款式后，较早返回的请求不会污染新款式', async () => {
    let finish: (value: unknown) => void = () => {}
    request.mockImplementation((path: string) => path.includes('projectId=project-1')
      ? new Promise(resolve => { finish = resolve }) : Promise.resolve({}))
    const panel = mount(CodexTasks, { props })
    await panel.get('[aria-expanded]').trigger('click')
    await panel.setProps({ projectId: 'sku:second', styleId: 'variant-2', kind: 'listing' })
    await flushPromises()
    finish(task)
    await flushPromises()
    expect(panel.text()).toContain('上架资料')
    expect(panel.text()).not.toContain('草稿待核对')
    expect(panel.text()).toContain('提交任务')
    panel.unmount()
  })
})
