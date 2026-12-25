<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import { createRequestId } from '@/utils/requestId'
import { visualDevelopment, type Bundle, type Entry } from '@/api/visualDevelopment'
import { failureMessage, orderDesign } from './sampling'
import DeskIcon from './DeskIcon.vue'

interface Draft { checked: string[]; reason: string }
const props = defineProps<{bundle: Bundle; entry: Entry; writable: boolean; reviewer: boolean; draft?: Draft | undefined}>()
const emit = defineEmits<{ reviewed: [pass: boolean]; draft: [draft: Draft]; busy: [value: boolean] }>()
const design = computed(() => orderDesign(props.bundle, props.entry))
const task = computed(() => props.entry.document)
const photos = computed(() => task.value.results?.[0]?.photoIds ?? [])
const requirements = computed(() => design.value?.document.requirements ?? [])
const checked = ref<string[]>([...(props.draft?.checked ?? [])]), reason = ref(props.draft?.reason || ''), error = ref('')
const confirm = ref(false), submitted = ref(false)
watch([checked, reason], () => {
  error.value = ''
  emit('draft', { checked: [...checked.value], reason: reason.value })
})
const busy = ref(false)
const allowed = computed(() => !submitted.value && props.writable && props.reviewer && props.bundle.project.state === 'ACTIVE'
  && props.entry.state === 'RECEIVED' && !!design.value && photos.value.length > 0 && !!requirements.value.length)
const allPass = computed(() => requirements.value.every(r => checked.value.includes(r.id)) && checked.value.includes('matches-style'))
const done = computed(() => requirements.value.filter(r => checked.value.includes(r.id)).length + Number(checked.value.includes('matches-style')))
async function review(pass: boolean) {
  if (!allowed.value || busy.value || (pass && !allPass.value)) return
  if (!pass && !reason.value.trim()) { error.value = '请填写修改意见，工厂会在下一轮打样单看到。'; return }
  if (pass && !confirm.value) { confirm.value = true; return }
  busy.value = true
  emit('busy', true)
  error.value = ''
  try {
    const checks = requirements.value.map(r => ({
      requirementId: r.id, result: checked.value.includes(r.id) ? 'PASS' : 'FAIL', note: '',
    }))
    const evidence = checks.filter(c => c.result === 'PASS').length + ' / ' + checks.length + ' 项要求通过，'
      + (checked.value.includes('matches-style') ? '实拍与款式一致' : '实拍与款式尚未核实')
    const result = {
      styleId: task.value.styleId, photoIds: photos.value, conclusion: pass ? 'PASS' : 'FIX',
      evidence, reason: reason.value.trim(), final: pass, checks,
    }
    await visualDevelopment.command(props.bundle.project.id, {
      requestId: createRequestId(), action: 'REVIEW_SAMPLE', revision: props.bundle.project.revision,
      data: { id: props.entry.id, results: [result], reissue: !pass },
    })
    submitted.value = true
    emit('reviewed', pass)
  } catch (ex) { error.value = failureMessage(ex) }
  finally { confirm.value = busy.value = false; emit('busy', false) }
}
</script>
<template>
  <div class="nanswer ndx-review-form">
    <div class="nl nbetween">
      <h2>样品验收</h2>
      <span class="nchip">{{ submitted ? '已提交' : '待验收' }}</span>
    </div>
    <div class="nl nbetween">
      <small>图纸 V{{ task.designVersion }} · 第 {{ task.round }} 轮</small>
      <span
        class="nrec"
        aria-live="polite"
      >
        <DeskIcon
          name="sampling"
          :size="15"
        />{{ done }} / {{ requirements.length + 1 }} 项已核对
      </span>
    </div>
    <details
      v-if="task.workNote||design?.document.description"
      class="review-context"
    >
      <summary>本轮要求与制作说明</summary>
      <p
        v-if="task.workNote"
        class="nissue"
      >
        本轮要求 {{ task.workNote }}
      </p>
      <p v-if="design?.document.description">
        {{ design.document.description }}
      </p>
    </details>
    <div>
      <label
        v-for="row in requirements"
        :key="row.id"
        class="ncheck"
      >
        <input
          v-model="checked"
          type="checkbox"
          :value="row.id"
          :disabled="busy || !allowed"
        >
        <span>{{ row.name }} {{ row.value }}</span>
      </label>
      <label class="ncheck">
        <input
          v-model="checked"
          type="checkbox"
          value="matches-style"
          :disabled="busy || !allowed"
        >
        <span>实拍与当前款式、规格一致</span>
      </label>
    </div>
    <label class="nfield">
      <span>验收意见</span>
      <textarea
        v-model="reason"
        rows="2"
        maxlength="2000"
        placeholder="退回重打时填写原因"
        :disabled="busy || !allowed"
      />
    </label>
    <small v-if="reason.trim()">退回后沿用本轮图纸，修改意见会随新一轮打样单发给工厂。</small>
    <p
      v-if="!allowed && !submitted"
      class="sampling-error"
      role="alert"
    >
      请核对验收权限、本轮图纸、验收要求和实拍是否齐全。
    </p>
    <p
      v-else-if="error"
      class="sampling-error"
      role="alert"
    >
      {{ error }}
    </p>
    <div class="nl nbetween npush">
      <button
        type="button"
        class="nplain nmin"
        :disabled="busy || !allowed"
        @click="review(false)"
      >
        退回重打
      </button>
      <button
        type="button"
        class="nsolid"
        :disabled="busy || !allowed || !allPass"
        @click="review(true)"
      >
        <DeskIcon name="sampling" />通过验收
      </button>
    </div>
    <AccessDialog
      v-if="confirm"
      title="确认实样验收"
      :busy="busy"
      @close="confirm = false"
    >
      <div class="sampling-ui sampling-stack">
        <strong>{{ bundle.project.title }} · {{ task.styleName }}</strong>
        <p>第 {{ task.round }} 轮 · 图纸 V{{ task.designVersion }} · {{ photos.length }} 张实拍</p>
        <p>已核对全部 {{ done }} 项。确认后仅此款样品通过验收，可继续定样交接。</p>
        <p v-if="reason.trim()">
          验收意见 {{ reason }}
        </p>
      </div>
      <template #footer>
        <button
          type="button"
          class="secondary-action"
          :disabled="busy"
          @click="confirm = false"
        >
          返回审样
        </button>
        <button
          type="button"
          class="primary-action"
          :disabled="busy || !allowed || !allPass"
          @click="review(true)"
        >
          确认通过
        </button>
      </template>
    </AccessDialog>
  </div>
</template>
