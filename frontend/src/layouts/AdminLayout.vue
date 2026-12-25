<script setup lang="ts">
import { navigationDomains as definitions } from '@/config/navigation'
import { pageTitles } from '@/state/pageTitles'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink, RouterView, useRoute, useRouter } from 'vue-router'

import OalurNotice from '@/components/oalur/OalurNotice.vue'
import { appRoutes } from '@/router'
import { session } from '@/state/session'

const accountLabel = computed(() => {
  const user = session.user.value
  if (!user) return ''
  const name = user.displayName?.trim() || user.loginName
  const roles = [...new Set((user.roles?.length ? user.roles.map(role => role.name) : [user.role])
    .map(role => role.trim()).filter(role => role && role !== name))]
  return [name, roles.join('、')].filter(Boolean).join(' · ')
})

const route = useRoute()
const router = useRouter()
const navigation = ref<HTMLElement>()
const content = ref<HTMLElement>()
const openDomain = ref('')
const visited = ref<string[]>([])
const tabMenu = ref<{ path: string; x: number; y: number }>()
const tabMenuElement = ref<HTMLElement>()
const menuLeft = ref(8)
const menuPanel = ref<HTMLElement>()
const menuMaxHeight = ref(400)
let hoverTimer: ReturnType<typeof setTimeout> | undefined
function cancelHoverClose() { clearTimeout(hoverTimer) }
function leaveNavigation() { cancelHoverClose(); hoverTimer = setTimeout(() => closeMenu(), 180) }
function positionMenu() {
  const panel = menuPanel.value
  const trigger = navigation.value?.querySelector<HTMLElement>(`[data-domain="${openDomain.value}"]`)
  if (!panel || !trigger) return
  const rect = trigger.getBoundingClientRect()
  const width = panel.getBoundingClientRect().width
  // Center on the trigger like the reference, then keep both edges inside the viewport.
  menuLeft.value = Math.max(8, Math.min(rect.left + rect.width / 2 - width / 2, window.innerWidth - width - 8))
  menuMaxHeight.value = Math.max(0, window.innerHeight - panel.getBoundingClientRect().top - 8)
}
function hoverDomain(title: string) {
  cancelHoverClose(); openDomain.value = title
  void nextTick(positionMenu)
}
async function openTabMenu(event: MouseEvent | KeyboardEvent, path: string) {
  const rect = (event.currentTarget as HTMLElement).getBoundingClientRect()
  const x = 'clientX' in event ? event.clientX : rect.left
  const y = 'clientY' in event ? event.clientY : rect.bottom
  tabMenu.value = { path, x: Math.max(8, Math.min(x, window.innerWidth - 168)), y: Math.max(8, Math.min(y, window.innerHeight - 124)) }
  await nextTick(); tabMenuElement.value?.querySelector<HTMLButtonElement>('button')?.focus()
}
async function closeTabs(mode: 'current' | 'others' | 'all') {
  const path = tabMenu.value?.path
  tabMenu.value = undefined
  if (!path) return
  if (mode === 'current') { await closeTab(path); return }
  const target = mode === 'others' ? entries.value.find(item => item.path === path) : home.value ?? entries.value[0]
  if (!target) return
  if (currentEntry.value?.path !== target.path && await router.push(`/${target.path}`)) return
  visited.value = target.path === 'home' ? [] : [target.path]
}

const entries = computed(() => (appRoutes.find(item => item.path === '/')?.children ?? [])
  .filter(item => !item.meta?.hidden && session.canAccess(item.meta?.capabilities)))
const domains = computed(() => definitions.map(domain => ({
  ...domain,
  rows: domain.groups.map(group => ({ group, items: entries.value.filter(item => item.meta?.group === group) }))
    .filter(row => row.items.length),
})).filter(domain => domain.rows.length))
const currentEntry = computed(() => entries.value.find(item => `/${item.path}` === route.path)
  ?? entries.value.filter(item => route.path.startsWith(`/${item.path}/`)).sort((a, b) => b.path.length - a.path.length)[0]
  ?? entries.value.find(item => `/${item.path}` === route.meta.parentPath)
  ?? (route.path.startsWith('/inventory/') ? entries.value.find(item => item.path === 'materials') : undefined))
const activeDomain = computed(() => domains.value.find(domain => domain.rows.some(row => row.items.includes(currentEntry.value!)))?.title)
const breadcrumbs = computed(() => (route.meta.breadcrumbs ?? [
  { title: activeDomain.value ?? '工作台' },
  { title: String(route.meta.title) },
]).map((item,index,all)=>index===all.length-1 && pageTitles[route.path] ? {...item,title:pageTitles[route.path]!} : item))
const home = computed(() => entries.value.find(item => item.path === 'home'))
const tabs = computed(() => visited.value.map(path => entries.value.find(item => item.path === path)).filter(item => item !== undefined))
const expanded = computed(() => domains.value.find(domain => domain.title === openDomain.value))

watch([() => route.fullPath, entries], () => {
  openDomain.value = ''
  tabMenu.value = undefined
  visited.value = visited.value.filter(path => entries.value.some(item => item.path === path))
  const entry = currentEntry.value
  if (entry && entry.path !== 'home' && !visited.value.includes(entry.path)) {
    visited.value = [...visited.value, entry.path].slice(-10)
  }
}, { immediate: true })

// The workspace, rather than the document, owns page scrolling.
watch(() => route.fullPath, () => {
  if (content.value) {
    content.value.scrollTop = 0
    content.value.scrollLeft = 0
  }
}, { flush: 'post' })

function closeMenu(restoreFocus = false) {
  cancelHoverClose()
  const title = openDomain.value
  openDomain.value = ''
  if (restoreFocus) navigation.value?.querySelector<HTMLButtonElement>(`[data-domain="${title}"]`)?.focus()
}
function onOutside(event: PointerEvent) {
  if (event.target instanceof Node && !navigation.value?.contains(event.target)) closeMenu()
  if (event.target instanceof Node && !tabMenuElement.value?.contains(event.target)) tabMenu.value = undefined
}
function onEscape(event: KeyboardEvent) {
  if (event.key === 'Escape') tabMenu.value = undefined
  if (event.key === 'Escape' && openDomain.value) closeMenu(true)
}
async function focusPanel(title: string) {
  hoverDomain(title)
  await nextTick()
  navigation.value?.querySelector<HTMLAnchorElement>('.mega-panel a')?.focus()
}
function onFocusOut(event: FocusEvent) {
  if (event.relatedTarget instanceof Node && !navigation.value?.contains(event.relatedTarget)) closeMenu()
}
async function closeTab(path: string) {
  if (currentEntry.value?.path === path) {
    const remaining = tabs.value.filter(item => item.path !== path)
    const target = remaining.at(-1) ?? home.value ?? entries.value.find(item => item.path !== path)
    if (!target) return
    if (await router.push(`/${target.path}`)) return
  }
  visited.value = visited.value.filter(item => item !== path)
}
async function logout() {
  await session.logout()
  await router.replace('/login')
}
onMounted(() => {
  document.addEventListener('pointerdown', onOutside)
  document.addEventListener('keydown', onEscape)
  window.addEventListener('resize', positionMenu)
})
onBeforeUnmount(() => {
  cancelHoverClose()
  document.removeEventListener('pointerdown', onOutside)
  document.removeEventListener('keydown', onEscape)
  window.removeEventListener('resize', positionMenu)
})
</script>

<template>
  <div class="erp-shell">
    <a
      class="skip-navigation"
      href="#main-content"
    >跳转到内容</a>
    <header class="erp-header">
      <div
        ref="navigation"
        class="erp-navigation"
        @focusout="onFocusOut"
        @mouseenter="cancelHoverClose"
        @mouseleave="leaveNavigation"
      >
        <RouterLink
          class="erp-brand"
          to="/home"
          aria-label="九更亚马逊 ERP"
          @click="closeMenu()"
          @mouseenter="closeMenu()"
        >
          <span class="erp-brand__mark">九</span>
          <span>九更 <strong>ERP</strong></span>
        </RouterLink>
        <nav
          class="domain-nav"
          aria-label="主菜单"
          @scroll="positionMenu"
        >
          <button
            v-for="domain in domains"
            :key="domain.title"
            type="button"
            :data-domain="domain.title"
            :class="{ 'is-active': activeDomain === domain.title, 'is-open': openDomain === domain.title }"
            :aria-expanded="openDomain === domain.title"
            :aria-controls="openDomain === domain.title ? 'navigation-panel' : undefined"
            @mouseenter="hoverDomain(domain.title)"
            @click="hoverDomain(domain.title)"
            @keydown.down.prevent="focusPanel(domain.title)"
          >
            {{ domain.title }} <span
              class="domain-chevron"
              aria-hidden="true"
            >⌄</span>
          </button>
        </nav>
        <div
          v-if="expanded"
          id="navigation-panel"
          ref="menuPanel"
          class="mega-panel"
          :style="{ left: `${menuLeft}px`, '--menu-max-height': `${menuMaxHeight}px` }"
          :aria-label="`${expanded.title}功能`"
        >
          <div class="mega-panel__body">
            <section
              v-for="row in expanded.rows"
              :key="row.group"
              class="mega-row"
            >
              <h2><span aria-hidden="true">{{ expanded.icon }}</span>{{ row.group }}</h2>
              <div class="mega-links">
                <RouterLink
                  v-for="item in row.items"
                  :key="item.path"
                  :to="`/${item.path}`"
                  :class="{ 'is-current': currentEntry?.path === item.path }"
                  :aria-current="currentEntry?.path === item.path ? 'page' : undefined"
                  @click="closeMenu()"
                >
                  {{ item.meta?.title }}
                </RouterLink>
              </div>
            </section>
          </div>
        </div>
      </div>
      <div class="erp-account">
        <span class="platform-label">亚马逊</span>
        <span
          class="erp-account__user"
          aria-label="当前账号"
        >{{ accountLabel }}</span>
        <button
          type="button"
          @click="logout"
        >
          退出
        </button>
      </div>
    </header>
    <nav
      class="workspace-tabs"
      aria-label="最近访问页面"
    >
      <RouterLink
        v-if="home"
        to="/home"
        class="home-tab"
        :class="{ 'is-current': currentEntry?.path === 'home' }"
        aria-label="首页"
      >
        <span aria-hidden="true">⌂</span>
      </RouterLink>
      <div
        v-for="item in tabs"
        :key="item.path"
        class="workspace-tab"
        :class="{ 'is-current': currentEntry?.path === item.path }"
        @contextmenu.prevent="openTabMenu($event, item.path)"
        @keydown.shift.f10.prevent="openTabMenu($event, item.path)"
      >
        <RouterLink
          :to="`/${item.path}`"
          :aria-current="currentEntry?.path === item.path ? 'page' : undefined"
        >
          {{ item.meta?.title }}
        </RouterLink>
        <button
          type="button"
          :aria-label="`关闭${item.meta?.title}页签`"
          @click="closeTab(item.path)"
        >
          ×
        </button>
      </div>
      <span
        v-if="!tabs.length"
        class="tabs-hint"
      >从上方菜单打开功能，最近访问的页面将在这里显示</span>
    </nav>
    <nav
      class="page-heading"
      aria-label="面包屑"
    >
      <div class="page-heading__trail">
        <template
          v-for="(item, index) in breadcrumbs"
          :key="`${item.title}-${index}`"
        >
          <span
            v-if="index"
            aria-hidden="true"
          >/</span><RouterLink
            v-if="item.to"
            :to="item.to"
          >
            {{ item.title }}
          </RouterLink><h1 v-else-if="index === breadcrumbs.length - 1">
            {{ item.title }}
          </h1><span v-else>{{ item.title }}</span>
        </template>
      </div>
    </nav>
    <div
      v-if="tabMenu"
      ref="tabMenuElement"
      class="tab-context-menu"
      :style="{ left: `${tabMenu.x}px`, top: `${tabMenu.y}px` }"
      aria-label="页签操作"
    >
      <button
        type="button"
        @click="closeTabs('current')"
      >
        关闭页签
      </button>
      <button
        type="button"
        @click="closeTabs('others')"
      >
        关闭其他
      </button>
      <button
        type="button"
        @click="closeTabs('all')"
      >
        关闭全部
      </button>
    </div>
    <main
      id="main-content"
      ref="content"
      class="erp-content"
      tabindex="-1"
    >
      <RouterView />
      <OalurNotice
        v-if="session.canAccess(['system.users.manage'])"
        :key="session.user.value?.id||'admin'"
      />
    </main>
    <div
      id="workspace-pagination"
      class="workspace-pagination"
    />
  </div>
</template>

<style scoped>
.erp-shell { display: grid; grid-template-rows: auto auto auto minmax(0, 1fr) auto; height: 100vh; height: 100dvh; overflow: hidden; background: #f0f2f7; }
.workspace-pagination { position: relative; z-index: 7; min-width: 0; background: white; }
.workspace-pagination:empty { display: none; }
.erp-shell > * { min-width: 0; }
.erp-header { position: relative; z-index: 12; display: flex; align-items: stretch; justify-content: space-between; min-height: var(--ui-header-height); color: #e4e9f5; background: #101c3b; }
.erp-navigation { display: flex; min-width: 0; align-items: stretch; }
.erp-brand { display: flex; flex: 0 0 auto; align-items: center; gap: 10px; padding: 0 16px 0 12px; color: inherit; white-space: nowrap; font-size: 17px; text-decoration: none; }
.erp-brand:hover { color: white; background: #192746; }
.erp-brand strong { font-size: 13px; color: #9eaccb; font-weight: 500; }
.erp-brand__mark { display: grid; width: 26px; height: 26px; place-items: center; color: #101c3b; background: #ffb448; border-radius: 8px; font-weight: 800; }
.domain-nav { display: flex; overflow-x: auto; }
.domain-nav button { position: relative; flex: 0 0 auto; min-width: 64px; padding: 0 12px; color: #c8d0e3; border: 0; background: transparent; cursor: pointer; font-size: 13px; line-height: 20px; font-weight: 500; }
.domain-nav button:hover, .domain-nav button.is-open { color: white; background: #293858; }
.domain-nav button.is-active::after { position: absolute; bottom: 0; left: 20px; right: 20px; height: 3px; background: #ffb448; content: ''; }
.domain-chevron { margin-left: 6px; color: #8d9bb9; font-size: 12px; }
.erp-account { display: flex; flex: 0 0 auto; align-items: center; gap: 10px; padding: 0 12px; font-size: 12px; }
.platform-label { padding: 6px 12px; color: #cbd4ec; background: #283451; border-radius: 16px; }
.erp-account button { padding: 8px 0; color: #d7dff0; border: 0; background: transparent; cursor: pointer; }
.mega-panel { position: absolute; top: calc(100% + 6px); width: max-content; min-width: min(570px, calc(100vw - 16px)); max-width: calc(100vw - 16px); color: white; background: #232c48; border-radius: 4px; box-shadow: 0 6px 12px #10172b40; }
.mega-panel::before { position: absolute; inset: -6px 0 auto; height: 6px; content: ''; }
.mega-panel__body { max-height: var(--menu-max-height); overflow-y: auto; padding: 0 16px; border-radius: inherit; }
.mega-row { display: grid; grid-template-columns: 96px minmax(0, 1fr); align-items: center; min-height: 49px; padding: 8px 0; }
.mega-row + .mega-row { border-top: 1px dashed #46516a; }
.mega-row h2 { display: flex; align-items: center; gap: 8px; margin: 0; padding-right: 12px; color: #b8c1d5; border-right: 1px solid #46516a; font-size: 12px; line-height: 16px; white-space: nowrap; }
.mega-row h2 span { color: #ffb448; font-size: 16px; }
.mega-links { display: flex; flex-wrap: wrap; gap: 0; min-width: 0; }
.mega-links a { padding: 6px 12px; border-radius: 2px; font-size: 12px; font-weight: 600; line-height: 20px; white-space: nowrap; text-decoration: none; }
.tab-context-menu { position: fixed; z-index: 25; width: 160px; padding: 4px; border: 1px solid var(--line); border-radius: 6px; background: white; box-shadow: 0 6px 24px #17203326; }
.tab-context-menu button { display: block; width: 100%; min-height: 36px; padding: 0 12px; text-align: left; border: 0; border-radius: 4px; background: white; color: var(--ink); cursor: pointer; font-size: 13px; }
.tab-context-menu button:hover { background: var(--accent-soft); }
.mega-links a:hover, .mega-links a.is-current { color: #ffb448; background: #3a435d; }
.workspace-tabs { min-width: 0; display: flex; align-items: stretch; min-height: var(--ui-tabs-height); padding: 2px 8px 0; overflow-x: auto; color: #e0e6f6; background: #2b4083; }
.home-tab { display: grid; flex: 0 0 44px; place-items: center; margin-right: 8px; border-radius: 4px 4px 0 0; text-decoration: none; font-size: 20px; }
.workspace-tab { display: flex; flex: 0 0 auto; align-items: center; margin-right: 4px; border-radius: 4px 4px 0 0; font-size: 12px; line-height: 18px; }
.workspace-tab a { display: flex; align-items: center; height: 100%; padding: 2px 10px; text-decoration: none; }
.workspace-tab button { margin-right: 7px; width: 24px; height: 24px; color: inherit; background: transparent; border: 0; border-radius: 4px; cursor: pointer; }
.workspace-tab button:hover { background: #8191bd40; }
.workspace-tab:hover, .home-tab:hover { background: #3b5192; }
.workspace-tab.is-current, .home-tab.is-current { color: #233b79; background: #f0f2f7; }
.tabs-hint { padding: 4px 12px; color: #d0d9ef; font-size: 12px; white-space: nowrap; }
.page-heading { display: flex; align-items: center; min-height: var(--ui-breadcrumb-height); padding: 0 12px; background: white; border-bottom: 1px solid #e5e8ef; }
.page-heading__trail { display: flex; flex-wrap: nowrap; align-items: center; gap: 8px; min-width: 0; overflow-x: auto; white-space: nowrap; color: #8992a4; font-size: 12px; line-height: 18px; }
.page-heading__trail > * { flex-shrink: 0; display: inline-flex; align-items: center; min-height: 24px; }
.page-heading__trail a { color: #53617a; font-weight: 400; text-decoration: none; }
.page-heading__trail a:hover { color: #ff8a34; }
.page-heading h1 { margin: 0; color: #202c43; font-size: 12px; font-weight: 600; }
.page-heading__brand { color: #8a94a6; font-size: 12px; }
.erp-content { min-height: 0; overflow: auto; overscroll-behavior: contain; padding: var(--ui-page-padding); outline: none; }
.erp-shell :is(a, button):focus-visible { outline: 2px solid #ffb448; outline-offset: -3px; }
.skip-navigation { position: fixed; z-index: 30; top: -60px; left: 16px; padding: 12px; color: #101c3b; background: #ffb448; }
.skip-navigation:focus { top: 4px; }
@media (max-width: 1100px) {
  .erp-brand { padding-inline: 16px; }
  .domain-nav button { min-width: 60px; padding-inline: 10px; }
  .erp-account { gap: 10px; padding-inline: 14px; }
  .platform-label { display: none; }
}
@media (max-width: 720px) {
  .erp-header { flex-wrap: wrap; }
  .erp-navigation { width: 100%; min-height: var(--ui-header-height); }
  .erp-brand { font-size: 14px; padding-inline: 12px; }
  .erp-brand strong { display: none; }
  .domain-nav { flex: 1; }
  .domain-nav button { min-width: 60px; padding-inline: 10px; }
  .erp-account { justify-content: flex-end; width: 100%; min-height: 28px; background: #192746; }
  .mega-panel__body { padding-inline: 12px; }
  .mega-row { grid-template-columns: 96px minmax(0, 1fr); }
  .page-heading { padding: 0 8px; }
  .erp-content { padding: var(--ui-page-padding); }
  .home-tab { flex-basis: 28px; margin-right: 2px; }
  .page-heading__brand { display: none; }
}
</style>
