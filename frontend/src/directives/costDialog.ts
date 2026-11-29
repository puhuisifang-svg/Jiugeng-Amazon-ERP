import type { ObjectDirective } from 'vue'
type Options = { close: () => void; blocked?: boolean; returnFocus?: HTMLElement | undefined }
const stack: HTMLElement[] = []
const states = new WeakMap<HTMLElement, { options: Options; destroy: () => void }>()
const controls = (el: HTMLElement) => [...el.querySelectorAll<HTMLElement>('button:not(:disabled),input:not(:disabled),select:not(:disabled),textarea:not(:disabled),a[href],[tabindex]')].filter(node => node.tabIndex >= 0 && node.getAttribute('aria-hidden') !== 'true' && !node.closest('[hidden]') && node.getClientRects().length > 0)
export const vCostDialog: ObjectDirective<HTMLElement, Options> = {
  mounted(el, binding) {
    const previous = binding.value.returnFocus ?? (document.activeElement instanceof HTMLElement ? document.activeElement : null)
    stack.push(el); el.tabIndex = -1
    const active = () => stack.at(-1) === el && !document.querySelector('dialog[open]')
    const focus = () => (controls(el)[0] ?? el).focus()
    const key = (event: KeyboardEvent) => {
      if (!active() || event.defaultPrevented) return
      if (event.key === 'Escape') { event.preventDefault(); event.stopPropagation(); if (!states.get(el)?.options.blocked) states.get(el)?.options.close() }
      if (event.key === 'Tab') {
        const elements = controls(el), first = elements[0], last = elements.at(-1)
        if (!first) { event.preventDefault(); el.focus(); return }
        if (event.shiftKey && (document.activeElement === first || document.activeElement === el)) { event.preventDefault(); last?.focus() }
        else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus() }
      }
    }
    const contain = (event: FocusEvent) => { if (active() && event.target instanceof Node && !el.contains(event.target)) focus() }
    document.addEventListener('keydown', key); document.addEventListener('focusin', contain)
    states.set(el, { options: binding.value, destroy() {
      document.removeEventListener('keydown', key); document.removeEventListener('focusin', contain)
      stack.splice(stack.indexOf(el), 1)
      if (previous?.isConnected) previous.focus()
    } })
    queueMicrotask(() => { if (el.isConnected && active()) focus() })
  },
  updated(el, binding) { const state = states.get(el); if (state) state.options = binding.value },
  beforeUnmount(el) { states.get(el)?.destroy(); states.delete(el) },
}
