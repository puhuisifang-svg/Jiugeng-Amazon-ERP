<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { session } from '@/state/session'
import type { HomePendingProduct } from '@/api/dashboard'
import { visualDevelopment, type Bundle } from '@/api/visualDevelopment'
import DevelopmentImage from './DevelopmentImage.vue'
import AccessDialog from '@/components/AccessDialog.vue'
import SamplingGallery from './SamplingGallery.vue'
import SamplingTask from './SamplingTask.vue'
import { failureMessage, isFactoryOrder } from './sampling'

const props = defineProps<{ items: HomePendingProduct[] }>()
const emit = defineEmits<{changed: []}>()
const linked = ref(new URLSearchParams(window.location.search).get('sample') ?? '')
const choice = ref(''), query = ref(''), error = ref(''), loading = ref(false)
const bundle = ref<Bundle>()
const lastSubmission=ref<{bundle:Bundle;photos:string[];label:string}>()
const receiptOpen=ref(false)
const label = (name: string) => {
  const [title, ...details] = name.split(' · ')
  return {title, style: details.join(' · ')}
}
const visible = computed(() => {
  const needle = query.value.trim().toLocaleLowerCase()
  return props.items.filter(item => [item.productName, item.owner, item.remark, item.number]
    .join(' ').toLocaleLowerCase().includes(needle))
})
const selected = computed(() => {
  if (!choice.value && linked.value && !query.value.trim()) return props.items.find(o => o.id === linked.value)
  return visible.value.find(o => o.id === choice.value) ?? visible.value[0]
})
const entry = computed(() => bundle.value?.records.find(i => isFactoryOrder(i) && i.id === selected.value?.id && i.state === 'SENT'))
const write = computed(() => session.canAccess(['development.write']))
let sequence = 0
async function open() {
  const id = selected.value?.developmentId
  const request = ++sequence
  error.value = ''
  if (bundle.value?.project.id !== id || !entry.value) bundle.value = undefined
  if (!id) { loading.value = false; return }
  loading.value = true
  try {
    const detail = await visualDevelopment.get(id)
    if (request === sequence) bundle.value = detail
  } catch (ex) {
    if (request === sequence) error.value = failureMessage(ex)
  } finally {
    if (request === sequence) loading.value = false
  }
}
function changed(detail: Bundle) {
  const received=detail.records.find(row=>row.id===entry.value?.id&&row.state==='RECEIVED'&&isFactoryOrder(row))
  const photos=received?.document.results?.find(r=>r.styleId===received.document.styleId)?.photoIds
  if (received&&photos?.length){
    lastSubmission.value={bundle:detail,photos,label:[detail.project.title,received.document.styleName,'第 '+received.document.round+' 轮'].join(' · ')}
  }
  if (linked.value && !detail.records.some(row => row.id === linked.value && row.state === 'SENT')) linked.value = ''
  if (detail.project.id === selected.value?.developmentId) {
    sequence++
    loading.value = false
    bundle.value = detail
  }
  emit('changed')
}
watch([() => selected.value?.id, () => selected.value?.remark], () => void open(), { immediate: true })
</script>
<template>
  <div
    v-if="lastSubmission"
    class="factory-result"
    role="status"
  >
    <strong>实拍已回传 · {{ lastSubmission.label }}</strong>
    <button
      type="button"
      class="secondary-action"
      @click="receiptOpen=true"
    >
      查看刚提交的样品
    </button>
  </div>
  <AccessDialog
    v-if="lastSubmission&&receiptOpen"
    title="已回传的样品实拍"
    wide
    @close="receiptOpen=false"
  >
    <div class="sampling-ui sampling-stack">
      <strong>{{ lastSubmission.label }} · {{ lastSubmission.photos.length }} 张</strong>
      <SamplingGallery
        :bundle="lastSubmission.bundle"
        :files="lastSubmission.photos"
        :dimensions="[]"
      />
    </div>
  </AccessDialog>
  <section
    v-if="!items.length"
    class="factory-empty"
  >
    <h3>暂无待打样任务</h3>
    <p>新图纸下发或样品退回后，任务会出现在这里。</p>
  </section>
  <section
    v-else
    class="factory-board"
    aria-label="工厂打样单"
  >
    <aside>
      <div class="factory-filter">
        <strong>我的打样单 <span>{{ visible.length }}</span></strong>
        <input
          v-model="query"
          type="search"
          aria-label="筛选打样单"
          placeholder="搜产品、款式或状态"
        >
      </div>
      <nav aria-label="选择打样单">
        <button
          v-for="item in visible"
          :key="item.id"
          type="button"
          :aria-pressed="item.id === selected?.id"
          @click="choice = item.id; linked = ''"
        >
          <span class="factory-cover">
            <DevelopmentImage
              v-if="item.developmentId"
              :project="item.developmentId"
              :file="item.imageId"
              :alt="item.productName"
            />
          </span>
          <span class="factory-summary">
            <strong>{{ label(item.productName).title }}</strong>
            <span
              v-if="label(item.productName).style"
              class="factory-style"
            >{{ label(item.productName).style }}</span>
            <span>{{ item.number }}</span>
            <span class="factory-due">
              <b :class="{ issue: item.remark === '等设计答复', reply: item.remark === '答复待确认' }">{{ item.remark === '制作中' ? '打样中' : item.remark === '待开始' ? '待打样' : item.remark }}</b>
              <span v-if="item.expectedCompletionDate">{{ item.expectedCompletionDate }} 前</span>
            </span>
          </span>
        </button>
        <p v-if="!visible.length">
          没有匹配的任务
        </p>
      </nav>
    </aside>
    <div class="factory-main">
      <p
        v-if="error"
        role="alert"
      >
        {{ error }} <button
          type="button"
          class="secondary-action"
          @click="open"
        >
          重新加载
        </button>
      </p>
      <SamplingTask
        v-else-if="entry && bundle"
        :key="entry.id"
        :entry="entry"
        :bundle="bundle"
        :writable="write"
        factory
        @changed="changed"
      />
      <p
        v-else-if="loading"
        role="status"
      >
        正在读取图纸…
      </p>
      <p
        v-else-if="linked && !selected"
        role="status"
      >
        该打样单已结束或不可访问。请从任务列表重新选择。
      </p>
      <p
        v-else-if="!visible.length"
        role="status"
      >
        请尝试其他关键词。
      </p>
      <p
        v-else
        role="status"
      >
        打样单已更新 <button
          type="button"
          class="secondary-action"
          @click="emit('changed')"
        >
          重新读取任务
        </button>
      </p>
    </div>
  </section>
</template>
<style scoped>
.factory-result{display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px;padding:8px 12px;border:1px solid #c6e6dd;border-radius:9px;background:#eefaf6;color:#126953;margin-bottom:8px;font-size:13px}
.factory-result strong{overflow-wrap:anywhere}
.factory-empty{padding:52px 12px;text-align:center;background:white;border:1px solid #dfe6f0;border-radius:12px}.factory-empty p{font-size:13px;color:#5d6e89}
.factory-board{display:grid;grid-template-columns:clamp(222px,22%,310px) minmax(0,1fr);gap:13px;flex:1;min-height:0;color:#19253b;font-size:13px}
.factory-board aside,.factory-main{border:1px solid var(--line,#dfe5ef);background:#fff;min-height:0;min-width:0;border-radius:var(--home-radius,10px)}
.factory-board aside{display:flex;flex-direction:column;overflow:hidden}
.factory-main{overflow:auto;overscroll-behavior:contain;padding:16px;scrollbar-gutter:stable;container-type:inline-size}
.factory-filter{display:flex;align-items:center;gap:8px;padding:10px;border-bottom:1px solid var(--line,#dfe5ef)}
.factory-filter strong{white-space:nowrap;font-size:16px}
.factory-filter span{color:#295dc4}
.factory-filter input{flex:1;min-width:0;box-sizing:border-box;border:1px solid #d7deea;border-radius:var(--ui-field-radius,4px);font:inherit;min-height:var(--ui-control-height,32px);padding:4px 8px}
.factory-board nav{padding:6px;overflow:auto;min-height:0;overscroll-behavior:contain}
.factory-board nav button{display:flex;width:100%;align-items:center;gap:10px;background:#fff;cursor:pointer;color:inherit;font:inherit;text-align:left;padding:10px 8px;border-radius:9px;border:1px solid transparent}
.factory-board nav button:hover{background:#f6f8fc}
.factory-board nav button[aria-pressed=true]{border-color:#295dc4;background:#ebf2ff}
.factory-cover{display:block;width:72px;height:64px;flex:none;overflow:hidden;border-radius:5px;border:1px solid #e6eaf3}
.factory-summary{display:grid;gap:4px;flex:1;min-width:0;overflow-wrap:anywhere;font-size:12px;color:#606c83}
.factory-summary strong{font-size:14px;line-height:1.5;color:#19253b}
.factory-due{display:flex;flex-wrap:wrap;justify-content:space-between;gap:4px}
.factory-style{font-size:13px;color:#34445d}.factory-main :deep(.sampling-instruction){font-size:14px}
.factory-due b{font-size:12px;color:#295dc4;background:#e4eeff;padding:2px 7px;border-radius:5px}.factory-due b.issue,.factory-due b.reply{background:#fff0dc}.factory-due .issue{color:#955312}.factory-due .reply{color:#ac550e}
.factory-board button:focus-visible,.factory-board input:focus-visible{outline:2px solid #295dc4;outline-offset:1px}
@media(max-width:780px){
.factory-board{grid-template-columns:minmax(0,1fr);grid-template-rows:auto minmax(0,1fr);gap:6px}
.factory-filter{padding:6px}.factory-board nav{display:flex;overflow-x:auto}.factory-board nav button{flex:0 0 min(80vw,280px);padding:6px}
.factory-cover{width:48px;height:48px}.factory-cover :deep(.dev-image){min-height:0}.factory-main{padding:8px}
}
</style>
