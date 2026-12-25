import type { NameStyleSpan } from '@/utils/productName'
import type { TodayShipment } from '@/api/dashboard'

const normalized = (text?: string) => text?.trim().replace(/\r\n?/g, '\n') ?? ''

// Seed the editable draft once. An explicit edit or an empty string is authoritative after that.
export function initialShipmentRemark(order?: string, line?: string) {
  const header = normalized(order)
  const detail = normalized(line)
  return header && detail && header !== detail ? `${header}\n${detail}` : header || detail
}

// The order editor may have copied the entire special requirement into a line note.
// Compare complete blocks, never substrings. Keep rich text and its offsets intact.
export function separateRequirements(item: Pick<TodayShipment, 'remark' | 'customerProduct' | 'orderAllocation'>) {
  const requirements = item.customerProduct?.requirements
  const special = normalized(requirements)
  const note = normalized(item.remark)
  if (!special || special === note) return ''
  if (item.orderAllocation && (note.startsWith(special + '\n') || note.endsWith('\n' + special))) return ''
  return requirements ?? ''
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
