import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { oalurApi, type ErpQuota } from '@/api/oalur'
import OalurQuotaView from './OalurQuotaView.vue'
import OalurSyncView from './OalurSyncView.vue'

const balance: ErpQuota = {
  total: 10000, consumed: 20, requests: 27, reserved: 1, remaining: 9979, revision: 3, startedAt: '2026-12-25T01:00:00Z',
}
const global = { stubs: { RouterLink: RouterLinkStub } }
afterEach(() => vi.restoreAllMocks())

describe('environment-specific Oalur quota', () => {
  it('opens key management on demand without discarding an unsaved quota or issuing a token', async () => {
    vi.spyOn(oalurApi, 'erpQuota').mockResolvedValue(balance)
    const read = vi.spyOn(oalurApi, 'status').mockResolvedValue({
      settings: { automatic: false, hour: 8, monitoring: true, candidates: true, revision: 0,
        monthly: false, dailyPoint: false, keywords: false }, connection: 'UNBOUND', account: null, verifiedAt: null,
      installed: false, keyState: 'NEW', accessKind: null, completedAt: null, quotaAt: null, remaining: null, invokes: null, run: null,
    })
    const init = vi.spyOn(oalurApi, 'initializeKey')
    const w = mount(OalurQuotaView, { global: { stubs: { ...global.stubs, AccessDialog: { template: '<section><slot/><slot name="footer"/></section>' } } } })
    await flushPromises()
    expect(read).not.toHaveBeenCalled()
    await w.get('#quota-total').setValue('15000')
    await w.findAll('button').find(b => b.text()==='密钥与账号')!.trigger('click')
    await flushPromises()
    expect(w.text()).toContain('生成密钥并继续')
    expect(init).not.toHaveBeenCalled()
    expect((w.get('#quota-total').element as HTMLInputElement).value).toBe('15000')
    w.unmount()
  })
  it('shows ERP availability immediately after the shared account and links to the settings entry', async () => {
    vi.spyOn(oalurApi, 'status').mockResolvedValue({
      erpQuota: balance, settings: { automatic: true, hour: 8, monitoring: true, candidates: true, revision: 8,
        monthly: false, dailyPoint: false, keywords: true }, connection: 'READY', account: null, verifiedAt: null,
      installed: true, accessKind: 'APP', completedAt: null, quotaAt: null, remaining: 20200, invokes: 79800, run: null,
    })
    vi.spyOn(oalurApi, 'items').mockResolvedValue({ total: 0, candidateCount: 0, items: [] })
    const w = mount(OalurSyncView, { global })
    await flushPromises()
    const cards = w.findAll('.numbers > div')
    expect(cards[2]?.text()).toContain('API 剩余额度')
    expect(cards[3]?.text()).toContain('九更ERP额度')
    expect(cards[3]?.text()).toContain('9,979')
    expect(cards[3]?.text()).toContain('累计消耗 20')
    expect(w.getComponent(RouterLinkStub).props('to')).toBe('/system/oalur-quota')
    w.unmount()
  })

  it('validates the occupied minimum and changes the total without replacing usage or contacting Oalur', async () => {
    vi.spyOn(oalurApi, 'erpQuota').mockResolvedValue(balance)
    const provider = vi.spyOn(oalurApi, 'quota')
    const save = vi.spyOn(oalurApi, 'setErpQuota').mockResolvedValue({ ...balance, total: 15000, remaining: 14979, revision: 4 })
    const w = mount(OalurQuotaView, { global })
    await flushPromises()
    expect(w.text()).toContain('业务请求次数27')
    expect(w.text()).toContain('2026-12-25 09:00:00')
    const input = w.get('input')
    for (const invalid of ['', '-1', '1.5', '1e4', '20', '9999999999']) {
      await input.setValue(invalid)
      expect(input.attributes('aria-invalid')).toBe('true')
      await w.get('form').trigger('submit')
    }
    expect(save).not.toHaveBeenCalled()
    await input.setValue('21')
    expect(w.text()).toContain('暂停新的业务查询')
    await input.setValue('15000')
    expect(w.text()).toContain('保存后可用 14,979')
    await w.get('form').trigger('submit')
    await flushPromises()
    expect(save).toHaveBeenCalledWith(15000, 3)
    expect(w.get('[role=status]').text()).toContain('已更新')
    expect(w.get('.og-kpis').text()).toContain('14,979')
    expect(provider).not.toHaveBeenCalled()
    w.unmount()
  })

  it('retains unsaved values on revision conflict and revalidates against new usage on refresh', async () => {
    vi.spyOn(oalurApi, 'erpQuota').mockResolvedValueOnce(balance).mockResolvedValue({ ...balance, revision: 4, consumed: 29, remaining: 9970 })
    vi.spyOn(oalurApi, 'setErpQuota').mockRejectedValue(new Error('额度设置已被修改'))
    const w = mount(OalurQuotaView, { global })
    await flushPromises()
    await w.get('input').setValue('25')
    await w.get('form').trigger('submit')
    await flushPromises()
    expect(w.get('[role=alert]').text()).toContain('额度设置已被修改')
    await w.get('button').trigger('click')
    await flushPromises()
    expect(w.get<HTMLInputElement>('input').element.value).toBe('25')
    expect(w.get('button[type=submit]').attributes('disabled')).toBeDefined()
    w.unmount()
  })
})
