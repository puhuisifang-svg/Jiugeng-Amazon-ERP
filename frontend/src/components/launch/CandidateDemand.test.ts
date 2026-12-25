import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import CandidateDemand from './CandidateDemand.vue'

describe('candidate demand while the provider is unavailable', () => {
  it('leaves all sales and season metrics unpopulated in both periods', async () => {
    const w = mount(CandidateDemand)
    expect(w.text()).toContain('鸥鹭 · 暂无同步数据')
    expect(w.get('.trend-slot').text()).toContain('暂无月销量记录')
    expect(w.findAll('dd').map(d => d.text())).toEqual(Array(3).fill('—'))
    expect(w.find('.season-list').exists()).toBe(false)
    expect(w.get('.season-coverage').text()).toContain('暂无月销量')
    await w.get('.trend-options button').trigger('click')
    expect(w.get('.trend-slot').text()).toContain('暂无日销量记录')
    expect(w.get('.trend-options [aria-pressed=true]').text()).toBe('近 30 天')
    expect(w.find('.method-note').exists()).toBe(false)
    await w.get('.method').trigger('click')
    expect(w.get('.method-note').text()).toContain('下限')
    await w.get('.method').trigger('click')
    expect(w.find('.method-note').exists()).toBe(false)
    w.unmount()
  })

  it('keeps month coverage separate from the chart and reveals season metrics only when complete', async () => {
    const data = { site:'US' as const, asin:'B0EXAMPLE1', observedAt:'2026-12-20T00:00:00Z', asOf:'2026-12-20',
      monthly:{'2026-07':0,'2026-08':42,'2026-09':20,'2026-10':32,'2026-11':36} }
    const w = mount(CandidateDemand, { props:{data} })
    expect(w.get('.season-coverage').text()).toContain('5 / 12')
    expect(w.find('.season-list').exists()).toBe(false)
    await w.get('.trend-options button').trigger('click')
    expect(w.get('.season-coverage').text()).toContain('5 / 12')
    const monthly = Object.fromEntries(['2025-12', ...Array.from({length:11},(_,i)=>'2026-'+String(i+1).padStart(2,'0'))].map((k,i)=>[k,i===4?40:0]))
    await w.setProps({data:{...data,monthly}})
    expect(w.find('.season-coverage').exists()).toBe(false)
    expect(w.get('.season-list').text()).toContain('4月')
    expect(w.get('.season-list').text()).toContain('40')
    w.unmount()
  })

  it('keeps AI ideas separate from buyer keywords and rankings', async () => {
    const w = mount(CandidateDemand)
    expect(w.get('.keyword-head').text()).toContain('自然位')
    expect(w.get('.word-slot').text()).toContain('暂无搜索词数据')
    await w.get('button.ai').trigger('click')
    expect(w.get('.word-slot').text()).toContain('暂无 AI 建议词')
    expect(w.find('.keyword-head').exists()).toBe(false)
    await w.get('[aria-label="关键词来源"] button').trigger('click')
    expect(w.get('.word-slot').text()).toContain('暂无搜索词数据')
    w.unmount()
  })
})
