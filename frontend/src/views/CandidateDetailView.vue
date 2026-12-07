<script setup lang="ts">
import { beijingDateTime } from '@/utils/dateTime'


import SelectionResearchPanel from '@/components/SelectionResearchPanel.vue'
import SuccessToast from "@/components/SuccessToast.vue"
import { computed, onMounted, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { domainApi } from '@/api/domain'
import type { CandidateDetailDto } from '@/api/resources'
import SyntheticNotice from '@/components/SyntheticNotice.vue'
import { session } from '@/state/session'
import { runtimeConfig } from '@/config/runtime'

const route = useRoute()
const candidateId = computed(() => String(route.params.candidateId))
const detail = ref<CandidateDetailDto | null>(null)
const content = ref('')
const evidenceName = ref('')
const evidenceUrl = ref('')
const evidenceDescription = ref('')
const loading = ref(true)
const saving = ref(false)
const error = ref('')
const success = ref('')
const writable = computed(() => session.canAccess(['selection.write']))

async function load() {
  loading.value = true; error.value = ''
  try { detail.value = (await domainApi.candidateDetail(candidateId.value)).item }
  catch { error.value = '候选详情加载失败。' }
  finally { loading.value = false }
}

async function addNote() {
  const note = content.value.trim()
  if (!note) { error.value = '评审记录不能为空。'; return }
  saving.value = true; error.value = ''; success.value = ''
  try {
    detail.value = (await domainApi.addCandidateNote(candidateId.value, note)).item
    content.value = ''
    success.value = '评审记录已追加。'
  } catch { error.value = '评审记录保存失败。' }
  finally { saving.value = false }
}

async function addEvidence() {
  const name = evidenceName.value.trim()
  const url = evidenceUrl.value.trim()
  const description = evidenceDescription.value.trim()
  if (!name) { error.value = '证据名称不能为空。'; return }
  try {
    if (new URL(url).protocol !== 'https:') throw new Error('not https')
  } catch { error.value = '证据链接必须是有效的 HTTPS URL。'; return }
  saving.value = true; error.value = ''; success.value = ''
  try {
    detail.value = (await domainApi.addCandidateEvidence(candidateId.value, { name, url, ...(description ? { description } : {}) })).item
    evidenceName.value = ''; evidenceUrl.value = ''; evidenceDescription.value = ''
    success.value = '证据附件已追加。'
  } catch { error.value = '证据附件保存失败，请检查名称和 HTTPS 链接。' }
  finally { saving.value = false }
}

onMounted(load)
</script>

<template>
  <section class="page-stack">
    <SyntheticNotice v-if="runtimeConfig.authMode === 'mock'" />
    <p>
      <RouterLink to="/selection/candidates">
        ← 返回候选池
      </RouterLink>
    </p>
    <p
      v-if="loading"
      class="data-state"
    >
      正在加载…
    </p>
    <p
      v-if="error"
      class="data-state data-state--error"
      role="alert"
    >
      {{ error }}
    </p>
    <SuccessToast :message="success" />
    <template v-if="detail">
      <RouterLink
        v-if="detail.candidate.status === 'APPROVED' && runtimeConfig.authMode !== 'mock'"
        class="primary-link"
        :to="`/product-development/${detail.candidate.id}?source=candidate`"
      >
        进入新品开发
      </RouterLink>
      <article class="panel compact-panel">
        <div class="card-heading">
          <div><strong>{{ detail.candidate.asin }}</strong><h2>{{ detail.candidate.title }}</h2></div>
          <span class="placeholder-badge">{{ detail.candidate.status }}</span>
        </div>
        <p>综合分：{{ detail.candidate.weightedScore ?? '未完成' }} · 类目：{{ detail.candidate.category ?? '—' }} · 负责人：{{ detail.candidate.owner ?? '—' }}</p>
        <p>
          来源：{{ detail.candidate.source ?? '—' }}<template v-if="detail.candidate.sourceStore">
            / {{ detail.candidate.sourceStore }}
          </template>
        </p>
        <p v-if="detail.candidate.sourceEventId">
          来源链路：{{ detail.candidate.sourceRunId }} → {{ detail.candidate.sourceEventId }}
        </p>
        <p v-if="detail.candidate.selectionReason">
          选品理由：{{ detail.candidate.selectionReason }}
        </p>
      </article>
      <SelectionResearchPanel
        v-if="runtimeConfig.authMode !== 'mock'"
        :candidate-id="candidateId"
        :writable="writable"
        :status="detail.candidate.status"
        @changed="load"
      />
      <form
        v-if="writable"
        class="panel operation-form"
        @submit.prevent="addNote"
      >
        <h2>追加评审记录</h2>
        <label class="form-wide">记录内容<textarea
          v-model="content"
          maxlength="1000"
          placeholder="记录判断、风险或下一步验证动作"
        /></label>
        <button
          :disabled="saving"
          type="submit"
        >
          {{ saving ? '保存中…' : '追加记录' }}
        </button>
      </form>
      <form
        v-if="writable"
        class="panel operation-form evidence-form"
        @submit.prevent="addEvidence"
      >
        <h2>追加证据附件</h2>
        <label>证据名称<input
          v-model="evidenceName"
          maxlength="200"
          required
        ></label>
        <label class="form-wide">HTTPS 链接<input
          v-model="evidenceUrl"
          maxlength="1000"
          pattern="https://.*"
          placeholder="https://example.com/evidence"
          required
          type="url"
        ></label>
        <label class="form-wide">说明（可选）<textarea
          v-model="evidenceDescription"
          maxlength="1000"
          placeholder="记录证据用途或核验结论"
        /></label>
        <button
          :disabled="saving"
          type="submit"
        >
          {{ saving ? '保存中…' : '追加证据' }}
        </button>
      </form>
      <p
        v-else
        class="data-state"
      >
        当前角色只能查看评审记录和证据附件。
      </p>
      <section
        class="card-list"
        aria-label="证据附件"
      >
        <h2>证据附件</h2>
        <article
          v-for="evidenceItem in (detail.evidence ?? [])"
          :key="evidenceItem.id"
          class="panel compact-panel"
        >
          <p>
            <a
              :href="evidenceItem.url"
              target="_blank"
              rel="noopener noreferrer"
            >{{ evidenceItem.name }}</a>
          </p>
          <p v-if="evidenceItem.description">
            {{ evidenceItem.description }}
          </p>
          <small>{{ evidenceItem.addedByName }} · {{ evidenceItem.addedByRole }} · {{ beijingDateTime(evidenceItem.createdAt) }}</small>
        </article>
        <p
          v-if="!(detail.evidence ?? []).length"
          class="data-state"
        >
          暂无证据附件。
        </p>
      </section>
      <section
        class="card-list"
        aria-label="评审记录"
      >
        <article
          v-for="note in detail.notes"
          :key="note.id"
          class="panel compact-panel"
        >
          <p>{{ note.content }}</p>
          <small>{{ note.authorName }} · {{ note.authorRole }} · {{ beijingDateTime(note.createdAt) }}</small>
        </article>
        <p
          v-if="!detail.notes.length"
          class="data-state"
        >
          暂无评审记录。
        </p>
      </section>
    </template>
  </section>
</template>
