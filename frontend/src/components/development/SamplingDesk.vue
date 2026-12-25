<script setup lang="ts">
import { computed, nextTick, inject, ref, watch } from 'vue'
import type { Bundle, Entry } from '@/api/visualDevelopment'
import AccessDialog from '@/components/AccessDialog.vue'
import DeskIcon from './DeskIcon.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import SamplingTask from './SamplingTask.vue'
import SamplingIssue from './SamplingIssue.vue'
import SamplingCompare from './SamplingCompare.vue'
import SamplingReview from './SamplingReview.vue'
import WorkOrderReply from './WorkOrderReply.vue'
import {
  applicable, awaitingAck, imageIds, instructions, isFactoryOrder, latestDesign, orderDesign, orderFor, sampleLabel, ticketsFor, tone,
} from './sampling'
import './sampling.css'
import {createDeskState, deskStateKey} from './workOrderDrafts'

const props = defineProps<{bundle: Bundle; styleId: string; writable: boolean; reviewer: boolean; focused?: boolean}>()
const emit = defineEmits<{changed: []; navigate: [tab: string, styleId?: string]; back: []; dirty: [value: boolean]}>()
const task = ref<InstanceType<typeof SamplingTask>>(), viewer = ref<InstanceType<typeof SamplingCompare>>()
const panel = ref<HTMLElement>()
const selected = ref(''), issue = ref(false), history = ref(false), notice = ref(''), past = ref('')
const reviewBusy = ref(false), replyDirty = ref(false)
const locked = computed(() => reviewBusy.value || replyDirty.value || !!task.value?.busy)
watch(locked, value => emit('dirty', value))
const drafts = inject(deskStateKey,createDeskState,true).reviews
const design = computed(() => latestDesign(props.bundle))
const styles = computed(() => props.bundle.project.document.styles.length ? props.bundle.project.document.styles : design.value?.document.styles ?? [])
const current = computed(() => styles.value.find(s => s.id === selected.value) ?? styles.value[0])
const currentId = computed(() => current.value?.id || '')
const previous = computed(() => props.bundle.records.filter(e =>
  isFactoryOrder(e) && e.document.styleId === currentId.value).sort((a,b) => b.sequence - a.sequence))
const latest = computed(() => orderFor(props.bundle, currentId.value))
const entry = computed(() => previous.value.find(e => e.id === past.value) ?? latest.value)
const draftKey = computed(() => [props.bundle.project.id, entry.value?.id, entry.value?.document.designId].join('/'))
const isPast = computed(() => !!entry.value && entry.value.id !== latest.value?.id)
const issuedDesign = computed(() => entry.value ? orderDesign(props.bundle, entry.value) : design.value)
const drawings = computed(() => applicable(props.bundle, (entry.value || design.value)?.document.previewIds ?? [], currentId.value))
const version = computed(() => entry.value ? '图纸 V' + (entry.value.document.designVersion ?? issuedDesign.value?.sequence ?? '—') :
  design.value ? '预览 V' + design.value.sequence + ' · 未下发' : '待确认设计')
const result = computed(() => entry.value?.document.results?.[0])
const active = computed(() => props.writable && props.bundle.project.state === 'ACTIVE')
const writableOrder = computed(() => active.value && !isPast.value && !!issuedDesign.value)
const canReview = computed(() => writableOrder.value && props.reviewer && entry.value?.state === 'RECEIVED')
const canAct = computed(() => writableOrder.value && entry.value?.state === 'SENT')
const notes = computed(() => entry.value ? ticketsFor(props.bundle, entry.value) : [])
const waiting = computed(() => notes.value.find(e => e.state === 'OPEN'))
const answered = computed(() => notes.value.find(awaitingAck))
const lines = computed(() => instructions(issuedDesign.value?.document).filter(line => line !== entry.value?.document.workNote))
const tiles = computed(() => styles.value.map(s => {
  const order = orderFor(props.bundle, s.id)
  const label = order ? sampleLabel(props.bundle, order) : '未下发'
  const files = applicable(props.bundle, (order || design.value)?.document.previewIds ?? [], s.id)
  const photo = order?.document.results?.[0]?.photoIds[0]
  const color = order?.state === 'REVIEWED' && order.document.results?.[0]?.final ? 'good' :
    label.includes('答复') || label.includes('需改') || label === '待验收' ? 'warm' : order ? 'brand' : 'sub'
  return {...s, label, colorKey: color, thumb: photo || files[0], order}
}))
watch([() => props.bundle.project.id, () => props.styleId], () => {
  selected.value = props.styleId
  notice.value = past.value = ''
  issue.value = history.value = false
}, { immediate: true })
watch(() => waiting.value?.id, () => { replyDirty.value = false })
function select(id: string) {
  if (locked.value) return
  selected.value = id
  past.value = notice.value = ''
  emit('navigate', 'sampling', id)
}
function openIssue() {
  if (locked.value) return
  if (!design.value || !active.value) { notice.value = '请先确认共用图纸，并确保项目处于开发中。'; return }
  issue.value = true
}
function focusPanel() {
  nextTick(() => {
    if(window.innerWidth<900)panel.value?.scrollIntoView?.({block:'nearest'})
    panel.value?.querySelector<HTMLElement>('textarea:not(:disabled), input:not(:disabled)')?.focus({ preventScroll: true })
  })
}
function openReview() {
  if (canReview.value) focusPanel()
  else notice.value = '只有收到本款实拍后，验收人员才能核对样品。'
}
function locate(note: Entry) {
  viewer.value?.locate(note)
  if (panel.value?.parentElement) panel.value.parentElement.scrollIntoView?.({block:'nearest'})
}
function openReply() {
  if (canAct.value && waiting.value) {
    locate(waiting.value)
    focusPanel()
  } else notice.value = '当前款式没有可处理的问题工单。'
}
function issued(id: string) {
  issue.value = false
  select(id)
  emit('changed')
}
function reviewed(pass: boolean) {
  delete drafts[draftKey.value]
  past.value = ''
  notice.value = pass ? '本款已通过验收，可继续定样交接。' : '已退回重打，本款新一轮任务已发至工厂首页。'
  emit('changed')
}
function showRound(row: Entry) {
  if (locked.value) return
  past.value = row.id === latest.value?.id ? '' : row.id
  history.value = false
  notice.value = ''
}
defineExpose({ openIssue, openReview, openReply })
</script>
<template>
  <section class="ndx sampling-desk">
    <header class="nl nbetween">
      <div class="nl">
        <button
          type="button"
          class="nentry"
          :disabled="locked"
          @click="emit('back')"
        >
          <DeskIcon name="back" />{{ focused ? '返回款式工作台' : '返回项目总览' }}
        </button>
        <small>{{ entry?.state === 'RECEIVED' ? '对照验收' : '打样跟进' }}</small>
      </div>
      <div class="nl">
        <button
          v-if="previous.length > 1"
          type="button"
          class="nlink nsmall"
          :disabled="locked"
          @click="history = true"
        >
          <DeskIcon name="history" />历次打样
        </button>
        <button
          v-if="entry"
          type="button"
          class="nlink nsmall"
          @click="task?.openManual()"
        >
          制作说明
        </button>
        <button
          v-if="active && design"
          type="button"
          class="nlink nsmall"
          :disabled="locked"
          @click="openIssue"
        >
          ＋ 选款打样
        </button>
        <button
          type="button"
          class="nplain nmin"
          :disabled="locked"
          @click="emit('navigate', 'styles', currentId)"
        >
          <DeskIcon name="layers" />管理款式
        </button>
      </div>
    </header>
    <p
      v-if="notice"
      class="nfill"
      role="status"
    >
      {{ notice }}
    </p>
    <div
      v-if="isPast"
      class="nl nbetween nfill"
    >
      <strong>查看历史记录 · 第 {{ entry?.document.round }} 轮 · {{ version }}</strong>
      <button
        type="button"
        class="nlink"
        @click="past = ''"
      >
        返回当前轮次
      </button>
    </div>
    <div class="nlab">
      <SamplingCompare
        :key="draftKey + currentId"
        ref="viewer"
        :bundle="bundle"
        :variant="current"
        :drawings="drawings"
        :photos="result?.photoIds || []"
        :dimensions="imageIds(issuedDesign?.document.dimensionIds)"
        :version="version"
        :note="waiting || answered"
      />
      <section
        ref="panel"
        class="nreview"
      >
        <div
          v-if="!entry"
          class="nanswer"
        >
          <h2>未下发打样</h2>
          <small>{{ design ? '共用设计已确认，可以与其他款式一起下发。' : '设计图确认后，可按需选择要打样的款式。' }}</small>
          <button
            type="button"
            class="nlink nsmall"
            @click="emit('navigate', 'design', currentId)"
          >
            查看设计图纸
          </button>
          <button
            v-if="active && design"
            type="button"
            class="nsolid nblock npush"
            @click="openIssue"
          >
            <DeskIcon name="send" />选款打样
          </button>
        </div>
        <SamplingReview
          v-else-if="canReview"
          :key="draftKey"
          :bundle="bundle"
          :entry="entry"
          :writable="writableOrder"
          :reviewer="reviewer"
          :draft="drafts[draftKey]"
          @draft="drafts[draftKey] = $event"
          @busy="reviewBusy = $event"
          @reviewed="reviewed"
        />
        <WorkOrderReply
          v-else-if="waiting"
          :key="waiting.id"
          :bundle="bundle"
          :question="waiting"
          :writable="canAct"
          :reviewer="reviewer"
          @locate="locate(waiting)"
          @preview="task?.openPhoto($event)"
          @dirty="replyDirty = $event"
          @changed="emit('changed')"
        />
        <div
          v-else
          class="nanswer"
        >
          <div class="nl nbetween">
            <h2>{{ result?.final ? '样品合格' : answered ? '设计回复' : entry.state === 'SENT' ? '工厂制作中' : '样品实拍' }}</h2>
            <span class="nchip">{{ sampleLabel(bundle, entry) }}</span>
          </div>
          <small>{{ version }} · 第 {{ entry.document.round }} 轮</small>
          <p
            v-if="entry.document.workNote"
            class="nissue"
          >
            本轮要求 {{ entry.document.workNote }}
          </p>
          <template v-if="answered">
            <p class="nfill">
              {{ answered.document.reply }}
            </p>
            <small>等待工厂在首页确认答复。</small>
          </template>
          <template v-else-if="entry.state === 'SENT'">
            <p
              v-if="lines.length"
              class="nfill"
            >
              {{ lines.join('\n') }}
            </p>
            <small>{{ entry.document.startedAt ? '请拍摄样品整体和关键细节，照片将归到本款和本轮。' : '已下发至工厂首页。请先核对图纸和本轮制作要求。' }}</small>
            <div
              v-if="canAct"
              class="nl npush"
            >
              <button
                v-if="entry.document.startedAt && task?.networkHost"
                type="button"
                class="nlink nsmall"
                @click="task?.copyLink()"
              >
                手机拍照
              </button>
              <button
                type="button"
                class="nplain nmin"
                :disabled="locked || !drawings.length"
                @click="task?.ask(viewer?.active || '')"
              >
                圈图提问
              </button>
              <button
                v-if="entry.document.startedAt"
                type="button"
                class="nsolid"
                :disabled="locked"
                @click="task?.upload()"
              >
                上传实拍
              </button>
              <button
                v-else
                type="button"
                class="nsolid"
                :disabled="locked"
                @click="task?.begin()"
              >
                开始打样
              </button>
            </div>
          </template>
          <template v-else>
            <p
              v-if="result?.reason"
              class="nfill"
            >
              {{ result.reason }}
            </p>
            <p v-if="result?.evidence">
              {{ result.evidence }}
            </p>
            <small v-if="entry.state === 'RECEIVED'">本轮实拍已提交，等待有验收权限的人员核对。</small>
            <button
              v-if="result?.final"
              type="button"
              class="nsolid nblock npush"
              @click="emit('navigate', 'handover', currentId)"
            >
              <DeskIcon name="handover" />定样并交接
            </button>
          </template>
        </div>
        <p
          v-if="task?.error && !task.mode"
          role="alert"
        >
          {{ task.error }}
        </p>
        <p
          v-if="task?.copied"
          role="status"
        >
          {{ task.copied }}
        </p>
        <input
          v-if="task?.manualLink"
          readonly
          :value="task.manualLink"
          aria-label="打样单链接"
          @focus="($event.target as HTMLInputElement).select()"
        >
        <details
          v-if="notes.length"
          :key="draftKey"
          class="nrule"
        >
          <summary>工单记录 · {{ notes.length }}</summary>
          <article
            v-for="note in notes"
            :key="note.id"
            class="nfill"
          >
            <strong>{{ note.document.askedBy }} · {{ note.state === 'OPEN' ? '待答复' : note.state === 'SUPERSEDED' ? '已换版' : awaitingAck(note) ? '待工厂确认' : '已确认' }}</strong>
            <p>{{ note.document.description }}</p>
            <p v-if="note.document.reply">
              {{ note.document.resolvedBy }} {{ note.document.reply }}
            </p>
            <button
              type="button"
              class="nlink nsmall"
              @click="locate(note)"
            >
              查看问题位置
            </button>
            <div class="nl">
              <button
                v-for="photo in [...imageIds(note.document.photoIds), ...imageIds(note.document.replyPhotoIds)]"
                :key="photo"
                class="nmini"
                type="button"
                aria-label="查看工单附图"
                @click="task?.openPhoto(photo)"
              >
                <DevelopmentImage
                  :project="bundle.project.id"
                  :file="photo"
                  alt="工单附图"
                />
              </button>
            </div>
          </article>
        </details>
      </section>
    </div>
    <div
      class="nfilm"
      aria-label="打样款式"
    >
      <button
        v-for="s in tiles"
        :key="s.id"
        type="button"
        class="nstyle"
        :disabled="locked"
        :aria-pressed="s.id === currentId"
        @click="select(s.id)"
      >
        <span
          class="nmini"
          :style="{ '--back': tone(s.color || s.name) }"
        >
          <DevelopmentImage
            v-if="s.thumb"
            :project="bundle.project.id"
            :file="s.thumb"
            :alt="s.name"
          />
        </span>
        <span class="ngrow">
          <strong>{{ s.name.split(' · ')[0] }}</strong><small>{{ s.name.split(' · ').slice(1).join(' · ') || s.size || [s.width, s.height].filter(Boolean).join(' × ') }}</small>
          <span
            class="nstext"
            :style="{ '--t': 'var(--' + s.colorKey + ')' }"
          >
            <span class="ndot" />{{ s.label }}
            <small v-if="s.order">第 {{ s.order.document.round }} 轮 · V{{ s.order.document.designVersion }}</small>
          </span>
        </span>
        <DeskIcon
          v-if="s.id === currentId"
          name="next"
          :size="14"
        />
      </button>
    </div>
    <SamplingTask
      v-if="entry"
      :key="entry.id"
      ref="task"
      :bundle="bundle"
      :entry="entry"
      :factory="false"
      headless
      :writable="writableOrder"
      :reviewer="reviewer"
      @changed="emit('changed')"
    />
    <SamplingIssue
      v-if="issue && design"
      :bundle="bundle"
      :design="design"
      :style-id="currentId"
      :writable="active"
      @close="issue = false"
      @issued="issued"
    />
    <AccessDialog
      v-if="history"
      title="历次打样"
      @close="history = false"
    >
      <div class="sampling-ui sampling-list">
        <strong>{{ current?.name }}</strong>
        <button
          v-for="row in previous"
          :key="row.id"
          type="button"
          class="sampling-option"
          :aria-pressed="row.id === entry?.id"
          @click="showRound(row)"
        >
          <span class="sampling-grow">第 {{ row.document.round }} 轮 · 图纸 V{{ row.document.designVersion }}{{ row.id === latest?.id ? ' · 当前' : '' }}</span>
          <span class="sampling-badge">{{ sampleLabel(bundle, row) }}</span>
          <small v-if="row.document.results?.[0]?.reason">{{ row.document.results[0].reason }}</small>
        </button>
      </div>
    </AccessDialog>
  </section>
</template>
<style scoped>
.sampling-desk{display:flex;flex-direction:column;gap:14px;min-width:0;overflow-wrap:anywhere}
.nreview{min-width:0}
.nreview :deep(p){white-space:pre-wrap}
.nreview :deep([role=alert]){color:#af2e23}
.nreview summary{cursor:pointer;color:var(--mid);font-size:12px}
.nreview article{margin-top:8px}
.nmini :deep(.dev-image){min-height:0}
.nfilm .nstyle{min-width:0}
.nfilm .nstext{flex-wrap:wrap}
@container (max-width: 830px){.sampling-desk .nlab{grid-template-columns:minmax(0,1fr)}.sampling-desk .nfilm{grid-template-columns:repeat(2,minmax(0,1fr))}}
@container (max-width: 540px){.sampling-desk .nfilm{grid-template-columns:minmax(0,1fr)}}
</style>
