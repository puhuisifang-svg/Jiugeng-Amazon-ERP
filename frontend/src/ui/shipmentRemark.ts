import type { NameStyleSpan } from '@/utils/productName'
import type { TodayShipment } from '@/api/dashboard'

// Compare whole fields only. Keep the original remark intact so its style offsets remain valid.
export function separateRequirements(item: Pick<TodayShipment, 'remark' | 'customerProduct'>) {
  const requirements = item.customerProduct?.requirements
  const comparable = (text?: string) => text?.trim().replace(/\r\n?/g, '\n') ?? ''
  return requirements?.trim() && comparable(requirements) !== comparable(item.remark) ? requirements : ''
}

// One whitelisted flag per UTF-16 code unit, matching textarea selection offsets.
// Never parse a remark as HTML, even if it came from an older client.
export function remarkRuns(text: string, format?: string | null) {
  const flags = format?.length === text.length && /^[0-3]+$/.test(format) ? format : ''
  const runs: NameStyleSpan[] = []
  for (let start = 0; start < text.length;) {
    const style = Number(flags[start] ?? 0)
    let end = start + 1
    while (end < text.length && flags[end] === flags[start]) end++
    runs.push({ start, end, bold: !!(style & 1), color: style & 2 ? 'RED' : 'BLACK' })
    start = end
  }
  return runs
}

export function remarkFlags(runs: NameStyleSpan[]) {
  const flags = runs.map(run => String(Number(run.bold) + (run.color === 'RED' ? 2 : 0)).repeat(run.end - run.start)).join('')
  return /[1-3]/.test(flags) ? flags : ''
}
