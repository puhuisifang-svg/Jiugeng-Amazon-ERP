import { computed, nextTick, ref, watch, type Ref } from 'vue'
import type { ProductDetailDto, ProductVariantDto, SkuListItemDto } from '@/api/domain'
import { customersApi } from '@/api/customers'

export interface ProductGroup {
  product: ProductDetailDto
  children: SkuListItemDto[]
}

export function productRow(product: ProductDetailDto, variant: ProductVariantDto): SkuListItemDto {
  return {
    productId: product.id, productName: product.productName, productCode: product.productCode,
    ...(product.productType ? { productType: product.productType } : {}), productStatus: product.status, variant,
    businessAvailable: product.status === 'ACTIVE' && variant.status === 'ACTIVE',
    ...(product.updatedAt ? { updatedAt: product.updatedAt } : {}),
  }
}

// The links endpoint returns all relationships for the requested IDs on page zero.
// Only its customer picker options are paginated. Cache no longer than the product snapshot.
export function useProductCustomerCounts(product: () => ProductDetailDto | undefined) {
  const cache = new WeakMap<ProductDetailDto, Map<string, number>>()
  const counts = ref<Map<string, number>>()
  const failed = ref(false)
  const retry = ref(0)
  watch([product, retry], ([current], _, cleanup) => {
    counts.value = current && cache.get(current)
    failed.value = false
    if (!current || counts.value) return
    const ids = current.variants.flatMap(v => v.id ? [v.id] : [])
    let stale = false
    const timer = setTimeout(async () => {
      try {
        const customers = new Map(ids.map(id => [id, new Set<string>()]))
        for (let start = 0; start < ids.length; start += 100) {
          const result = await customersApi.productLinks(ids.slice(start, start + 100))
          if (stale) return
          for (const link of result.links) customers.get(link.variantId)?.add(link.customerId)
        }
        counts.value = new Map([...customers].map(([id, links]) => [id, links.size]))
        cache.set(current, counts.value)
      } catch { if (!stale) failed.value = true }
    }, 120)
    cleanup(() => { stale = true; clearTimeout(timer) })
  }, { immediate: true })
  return { counts, failed, retry }
}

interface ListPosition {
  top: number
  left: number
}
export interface ProductPosition {
  parentId: string
  parentTop: number
  childOffsets: Record<string, ListPosition>
  showAll: boolean
}

// Only move the intended scroll container. scrollIntoView would also move the workspace.
function reveal(list: HTMLElement, item: HTMLElement, inset = 0) {
  const bounds = list.getBoundingClientRect()
  const row = item.getBoundingClientRect()
  const top = bounds.top + inset
  if (row.top < top || row.height > list.clientHeight - inset) list.scrollTop += row.top - top
  else if (row.bottom > bounds.top + list.clientHeight) list.scrollTop += row.bottom - bounds.top - list.clientHeight
}

export function useProductSplit(groups: Ref<ProductGroup[]>) {
  const parentList = ref<HTMLElement>()
  const childPanel = ref<HTMLElement>()
  const parentId = ref('')
  const showAll = ref(false)
  const activeGroup = computed(() => groups.value.find(g => g.product.id === parentId.value) ?? groups.value[0])
  const matchedIds = computed(() => new Set(activeGroup.value?.children.map(row => row.variant.id)))
  const partial = computed(() => !!activeGroup.value && activeGroup.value.children.length < activeGroup.value.product.variants.length)
  const currentRows = computed(() => {
    const group = activeGroup.value
    if (!group) return []
    if (!partial.value || !showAll.value) return group.children
    return group.product.variants.map(variant => productRow(group.product, variant))
  })
  let parentTop = 0
  let offsets = new Map<string, ListPosition>()
  const viewport = () => childPanel.value?.querySelector<HTMLElement>('.table-viewport')
  const positionKey = () => parentId.value + (showAll.value ? ':all' : ':matches')

  function capture() {
    if (parentList.value) parentTop = parentList.value.scrollTop
    const list = viewport()
    if (list && list.style.display !== 'none' && parentId.value) offsets.set(positionKey(), { top: list.scrollTop, left: list.scrollLeft })
  }
  function snapshot(): ProductPosition {
    capture()
    return { parentId: parentId.value, parentTop, childOffsets: Object.fromEntries(offsets), showAll: showAll.value }
  }
  function resetPosition(saved?: ProductPosition) {
    parentId.value = saved?.parentId ?? ''
    parentTop = Number(saved?.parentTop) || 0
    offsets = new Map(Object.entries(saved?.childOffsets ?? {}))
    showAll.value = saved?.showAll === true
  }
  const parentOffscreen = ref(false)
  watch([parentList, activeGroup], ([list], _old, cleanup) => {
    parentOffscreen.value = false
    const row = list?.querySelector<HTMLElement>('.is-current')
    if (!list || !row || typeof IntersectionObserver === 'undefined') return
    let active = true
    const observer = new IntersectionObserver(([entry]) => {
      if (active && entry) parentOffscreen.value = entry.intersectionRatio < 0.99
    }, { root: list, threshold: [0, 0.99] })
    observer.observe(row)
    cleanup(() => { active = false; observer.disconnect() })
  }, { flush: 'post' })
  function locateParent() {
    const list = parentList.value
    const item = list?.querySelector<HTMLElement>('.is-current')
    if (list && item) reveal(list, item)
  }
  function restoreChildren(variantId?: string) {
    const list = viewport()
    if (!list || list.style.display === 'none') return
    const previous = offsets.get(positionKey())
    list.scrollTop = previous?.top ?? 0
    list.scrollLeft = previous?.left ?? 0
    if (variantId) revealVariant(variantId)
  }
  function revealVariant(variantId?: string) {
    const list = viewport()
    if (!list || !variantId) return
    const row = Array.from(list.querySelectorAll<HTMLElement>('[data-variant-id]')).find(el => el.dataset.variantId === variantId)
    if (row) reveal(list, row, list.querySelector('thead')?.offsetHeight)
  }
  async function restore(parent?: string, variant?: string) {
    const next = groups.value.find(g => g.product.id === parent) ?? activeGroup.value
    if (next?.product.id !== parentId.value || parent) showAll.value = false
    parentId.value = next?.product.id ?? ''
    await nextTick()
    if (parentList.value) parentList.value.scrollTop = parentTop
    if (parent) locateParent()
    restoreChildren(variant)
  }
  async function chooseParent(id: string) {
    if (id === parentId.value) return
    capture()
    parentId.value = id
    showAll.value = false
    await nextTick()
    locateParent()
    restoreChildren()
  }
  async function parentKey(event: KeyboardEvent, index: number) {
    const offset = { ArrowUp: index - 1, ArrowDown: index + 1, Home: 0, End: groups.value.length - 1 }[event.key]
    if (offset == null) return
    event.preventDefault()
    const next = groups.value[offset]
    if (!next) return
    await chooseParent(next.product.id)
    parentList.value?.querySelector<HTMLButtonElement>('.is-current .parent-toggle')?.focus({ preventScroll: true })
  }
  async function toggleScope() {
    capture()
    showAll.value = !showAll.value
    await nextTick()
    // Keep the matched item in view when its siblings are revealed for context.
    restoreChildren(showAll.value ? activeGroup.value?.children[0]?.variant.id : undefined)
  }
  return { parentList, parentOffscreen, childPanel, activeGroup, currentRows, matchedIds, partial, showAll,
    snapshot, resetPosition, capture, restore, restoreChildren, chooseParent, locateParent, revealVariant, parentKey, toggleScope }
}
