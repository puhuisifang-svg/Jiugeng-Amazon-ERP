import { computed, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import { apiRequest } from '@/api/client'
import { runtimeConfig } from '@/config/runtime'

export interface CollectionState { targetId: string; jobId?: string; status: string | null; reason: string | null; createdAt: string | null }
interface Sources { watchAutomatic?:boolean; sources: { provider: string; approved: boolean; kinds: string[] }[] }
const active = new Set(['QUEUED', 'RUNNING', 'RETRY'])
const terminal = new Set(['SUCCEEDED', 'PARTIAL', 'FAILED', 'CANCELLED'])
const labels: Record<string, string> = { SUBMITTING: '提交中…', QUEUED: '排队中…', RUNNING: '采集中…', RETRY: '等待重试…', UNKNOWN: '尚未确认启动', FAILED: '采集失败', PARTIAL: '部分更新', SUCCEEDED: '已更新', CANCELLED: '已取消' }
function identity(row?: CollectionState) { return row?.jobId ?? row?.createdAt ?? null }

export function useCollectionStatus(
  kind: 'PRODUCT' | 'STORE',
  updated: () => void,
  completed: ((id: string, result: CollectionState) => void) | undefined,
  visibleIds: () => string[],
) {
  const states = shallowRef(new Map<string, CollectionState>())
  const watchAutomatic=ref(true)
  const enabled = ref(false), statusError = ref(''), sourceError = ref(''), busy = ref('')
  const error = computed(() => statusError.value || sourceError.value)
  const requests = ref<Record<string, { previous: string | null; started: number; submitting: boolean; observed: boolean; expired: boolean }>>({})
  let seen = new Set<string>()
  let timer: ReturnType<typeof setInterval> | undefined, inFlight: Promise<void> | undefined
  let stopped = false, repeat = false, readingSources = false, sourcesDue = 0, nextIdleCheck = 0
  function state(id: string): CollectionState | undefined {
    const request = requests.value[id]
    if (request && !request.observed) return { targetId: id, createdAt: null, status: request.submitting ? 'SUBMITTING' : request.expired ? 'UNKNOWN' : 'QUEUED', reason: '更新请求已提交，正在等待采集任务启动；超过两分钟未启动时请刷新状态或重试。' }
    return states.value.get(id)
  }
  function label(id: string) {
    const current = state(id)
    if (kind === 'STORE' && current?.status === 'PARTIAL' && current.reason?.startsWith('鸥鹭补查匹配')) return '鸥鹭补查'
    if (kind === 'STORE' && current?.status === 'SUCCEEDED' && /^鸥鹭补充 (?:[1-9]|0 件，另匹配同店 [1-9])/.test(current.reason ?? '')) return '已更新 · 鸥鹭补充'
    if (current?.status === 'FAILED' && (current.reason?.includes('今日采集额度') || current.reason?.includes('今日采集预算'))) return '今日预算已预留完'
    if (current?.status === 'RETRY' && current.reason?.includes('Apify')) return '采集中…'
    return labels[current?.status ?? ''] ?? '等待首次采集'
  }
  function pending(id: string) {
    const status = state(id)?.status ?? ''
    return status === 'SUBMITTING' || active.has(status)
  }
  function scope() {
    const ids = new Set([...visibleIds(), ...Object.keys(requests.value)])
    for (const [id, row] of states.value) if (active.has(row.status ?? '')) ids.add(id)
    return ids
  }
  async function readBatch(ids: string[]) {
    const known = ids.flatMap(id => {
      const row = states.value.get(id)
      return row?.jobId ? [row.jobId + ':' + row.status] : []
    })
    const params = new URLSearchParams({ kind, ids: ids.join(',') })
    if (known.length) params.set('known', known.join(','))
    return apiRequest<CollectionState[]>('/v1/collection/targets?' + params)
  }
  async function readSources() {
    if (readingSources || Date.now() < sourcesDue) return
    readingSources = true
    try {
      const source = await apiRequest<Sources>('/v1/collection/status')
      if (stopped) return
      if(kind==='STORE')watchAutomatic.value=source.watchAutomatic!==false
      enabled.value = source.sources.some(s => (kind==='STORE'?s.provider==='oalur-us':['amazon-public-us', 'apify-amazon-us'].includes(s.provider)) && s.approved && s.kinds.includes(kind))
      sourcesDue = Date.now() + 60000
      sourceError.value = ''
    } catch (e) {
      if (!stopped) sourceError.value = e instanceof Error ? e.message : '采集来源读取失败'
    } finally { readingSources = false }
  }
  async function poll() {
    const ids = scope(), list = [...ids]
    const batches = []
    for (let i = 0; i < list.length; i += 50) batches.push(readBatch(list.slice(i, i + 50)))
    const results = await Promise.all(batches)
    if (stopped || document.hidden) return
    if (repeat) {
      // Discard changes for rows left behind during a slow request. Requests
      // submitted by this tab and already active jobs remain in scope.
      const current = scope()
      for (const id of ids) if (!current.has(id)) ids.delete(id)
    }
    const next = new Map(states.value)
    let changed = false, reload = false
    for (const id of next.keys()) if (!ids.has(id)) { next.delete(id); changed = true }
    for (const row of results.flat()) {
      const id = row.targetId, previous = next.get(id), status = row.status ?? ''
      // Keep the old baseline if a poll races the POST. A terminal result must
      // still be requested once the submission has been acknowledged.
      if (!ids.has(id) || requests.value[id]?.submitting) continue
      const transition = identity(row) !== identity(previous) || previous?.status !== status
      if (transition || previous?.reason !== row.reason) { next.set(id, row); changed = true }
      // The first read for each visible ID is a baseline, including when it has no job yet.
      if (transition && seen.has(id) && (status === 'SUCCEEDED' || status === 'PARTIAL')) reload = true
      const request = requests.value[id]
      if (!request) continue
      if (active.has(status) || (identity(row) && identity(row) !== request.previous)) request.observed = true
      if (request.observed && terminal.has(status)) {
        delete requests.value[id]
        completed?.(id, row)
      }
    }
    if (changed) states.value = next
    seen = ids
    statusError.value = ''
    if (reload) updated()
  }
  function refresh(): Promise<void> {
    if (stopped || document.hidden || runtimeConfig.authMode === 'mock') return Promise.resolve()
    void readSources()
    if (inFlight) return inFlight
    inFlight = poll().catch(e => {
      if (!stopped) statusError.value = e instanceof Error ? e.message : '更新状态读取失败'
    }).finally(() => {
      inFlight = undefined
      if (repeat) { repeat = false; return refresh() }
    })
    return inFlight
  }
  function scopeChanged() {
    if (inFlight) repeat = true
    else void refresh()
  }
  async function collect(id: string) {
    if (pending(id)) return false
    // Establish the old job before enqueueing, even on a click during first paint.
    if (!seen.has(id)) {
      await refresh()
      if (!seen.has(id) || stopped || pending(id)) return false
    }
    requests.value[id] = { previous: identity(states.value.get(id)), started: Date.now(), submitting: true, observed: false, expired: false }
    busy.value = id; statusError.value = ''
    try {
      await apiRequest(kind === 'PRODUCT' ? `/v1/product-monitoring/${id}/collect` : `/v1/watch/stores/${id}/collect`, { method: 'POST' })
      requests.value[id]!.submitting = false
      return true
    } catch (e) { delete requests.value[id]; statusError.value = e instanceof Error ? e.message : '采集排队失败'; return false }
    finally { if (busy.value === id) busy.value = '' }
  }
  function tick() {
    if (document.hidden) return
    const pendingRequests = Object.values(requests.value)
    for (const request of pendingRequests) if (Date.now() - request.started >= 120000) request.expired = true
    const running = pendingRequests.some(request => !request.expired) || [...states.value.values()].some(row => active.has(row.status ?? ''))
    if (!running && Date.now() < nextIdleCheck) return
    nextIdleCheck = running ? 0 : Date.now() + 30000
    void refresh()
  }
  function resume() {
    if (!document.hidden) { sourcesDue = 0; nextIdleCheck = 0; scopeChanged() }
  }
  watch(() => [...new Set(visibleIds())].join(','), scopeChanged)
  onMounted(() => {
    if (runtimeConfig.authMode === 'mock') return
    document.addEventListener('visibilitychange', resume)
    void refresh()
    timer = setInterval(tick, 5000)
  })
  onBeforeUnmount(() => {
    stopped = true
    clearInterval(timer)
    document.removeEventListener('visibilitychange', resume)
  })
  return { enabled, watchAutomatic, error, busy, state, label, pending, collect, refresh }
}
