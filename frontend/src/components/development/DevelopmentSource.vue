<script setup lang="ts">
import {computed} from 'vue'
import type {ProjectDocument} from '@/api/visualDevelopment'
import {rows,type Document} from '@/api/launch'
import {session} from '@/state/session'
import {safeLink} from '@/utils/candidatePresentation'
const props=defineProps<{document:ProjectDocument}>()
const source=computed<Document>(()=>{
  try{const value=JSON.parse(props.document.sourceSnapshot||'{}').workspace;return value&&typeof value==='object'&&!Array.isArray(value)?value:{}}catch{return {}}
})
</script>
<template>
  <details
    v-if="document.sourceCandidateId"
    class="dev-section dev-source"
  >
    <summary>来源评估 · {{ source.name||'选品候选' }}</summary>
    <p v-if="document.sourceTransferNote">
      {{ document.sourceTransferNote }}
    </p>
    <p v-else>
      保留候选通过时的评估资料，供设计与打样参考。
    </p>
    <dl>
      <template
        v-for="(label,key) in {owner:'评估负责人',reason:'机会与依据',conclusion:'开发方向',simpleRiskNote:'风险初判依据'}"
        :key="key"
      >
        <dt>{{ label }}</dt><dd>{{ source[key]||'未填写' }}</dd>
      </template>
    </dl>
    <div
      v-if="rows(source,'specs').length"
      class="dev-source-list"
    >
      <h3>原始规格</h3>
      <p
        v-for="(row,index) in rows(source,'specs')"
        :key="index"
      >
        <b>{{ row.name||'未命名规格' }}</b>：{{ row.target||'未填写目标' }} {{ row.unit }}
      </p>
    </div>
    <div
      v-if="rows(source,'requirements').length"
      class="dev-source-list"
    >
      <h3>原始开发要求</h3>
      <p
        v-for="(row,index) in rows(source,'requirements')"
        :key="index"
      >
        <b>{{ row.proposal||'开发要求' }}</b>：{{ row.standard||'未填写验收标准' }}
      </p>
    </div>
    <div class="dev-source-links">
      <RouterLink
        v-if="session.canAccess(['selection.read'])"
        :to="`/selection/candidates/${document.sourceCandidateId}`"
      >
        查看候选与审核记录 ↗
      </RouterLink>
      <a
        v-if="safeLink(source.sourceUrl)"
        :href="safeLink(source.sourceUrl)"
        target="_blank"
        rel="noopener noreferrer"
      >参考商品 ↗</a>
    </div>
  </details>
</template>
<style scoped>
.dev-source summary{cursor:pointer;font-size:14px;font-weight:600;line-height:24px}
.dev-source>p{color:var(--muted);font-size:12px;line-height:1.7}
.dev-source dl{display:grid;grid-template-columns:100px minmax(0,1fr);gap:12px;font-size:13px;line-height:1.7}
.dev-source dt{color:var(--muted)}.dev-source dd{margin:0;white-space:pre-wrap;overflow-wrap:anywhere}
.dev-source-list{font-size:13px;border-top:1px solid var(--line);padding-top:12px;margin-top:14px}
.dev-source-list h3{font-size:13px;margin:0}.dev-source-list p{white-space:pre-wrap;overflow-wrap:anywhere;line-height:1.7}
.dev-source-links{display:flex;gap:16px;flex-wrap:wrap;font-size:13px;margin-top:16px}
</style>
