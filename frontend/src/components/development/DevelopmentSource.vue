<script setup lang="ts">
import CandidatePicture from '../launch/CandidatePicture.vue'
import {computed,ref} from 'vue'
import type {ProjectDocument} from '@/api/visualDevelopment'
import {rows,type Document,downloadAttachment,type LaunchAttachment} from '@/api/launch'
import {session} from '@/state/session'
import {safeLink} from '@/utils/candidatePresentation'
const props=defineProps<{document:ProjectDocument}>()
const failure=ref('')
async function retrieve(file:LaunchAttachment){
 failure.value=''
 try{await downloadAttachment('CANDIDATE',props.document.sourceCandidateId!,file)}
 catch{failure.value='下载失败，请检查附件是否可用后重试。'}
}
const snapshot=computed<{references?:{id:string;title:string;pictureId?:string;imageUrl?:string;observation?:{imageUrl?:string;oalurImageUrl?:string};oalur?:{imageUrl?:string};asin?:string;sourceUrl?:string;reason?:string;conclusion?:string}[];attachments?:LaunchAttachment[];observation?:Record<string,unknown>}>(()=>{
 try{return JSON.parse(props.document.sourceSnapshot||'{}')||{}}catch{return {}}
})
const source=computed<Document>(()=>{
  try{const value=JSON.parse(props.document.sourceSnapshot||'{}').workspace;return value&&typeof value==='object'&&!Array.isArray(value)?value:{}}catch{return {}}
})
</script>
<template>
  <details
    v-if="document.sourceCandidateId"
    class="dev-section dev-source"
  >
    <summary>查看转入时的候选评估与附件</summary>
    <p v-if="source.name">
      原候选 · {{ source.name }}
    </p>
    <p v-if="document.sourceTransferNote">
      {{ document.sourceTransferNote }}
    </p>
    <p v-else>
      保留转入项目时的评估资料，供设计与打样参考。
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
    <div
      v-if="snapshot.references?.length"
      class="dev-source-list"
    >
      <h3>竞品参考 · {{ snapshot.references.length }}</h3>
      <p
        v-for="x in snapshot.references"
        :key="x.id"
      >
        <CandidatePicture
          v-if="session.canAccess(['selection.read'])&&(x.pictureId||x.imageUrl||x.observation?.imageUrl||x.oalur?.imageUrl)"
          :id="x.id"
          :file="x.pictureId"
          :url="safeLink(x.imageUrl)||safeLink(x.observation?.imageUrl)||safeLink(x.oalur?.imageUrl)"
          :fallback-url="safeLink(x.oalur?.imageUrl)||safeLink(x.observation?.oalurImageUrl)"
          :title="x.title"
          style="width:88px;height:80px"
        />
        <b>{{ x.title }} {{ x.asin }}</b> {{ x.conclusion||x.reason }}
        <RouterLink
          v-if="session.canAccess(['selection.read'])"
          :to="'/selection/candidates/'+x.id"
        >
          查看候选 ↗
        </RouterLink>
      </p>
    </div>
    <div
      v-if="snapshot.attachments?.length&&session.canAccess(['selection.read'])"
      class="dev-source-list"
    >
      <h3>候选参考附件 · 仅供分析</h3><p
        v-if="failure"
        role="alert"
      >
        {{ failure }}
      </p>
      <button
        v-for="file in snapshot.attachments"
        :key="file.id"
        @click="retrieve(file)"
      >
        {{ file.name }} ↓
      </button>
    </div>
    <div class="dev-source-links">
      <RouterLink
        v-if="session.canAccess(['selection.read'])"
        :to="`/selection/candidates/${document.sourceCandidateId}`"
      >
        查看来源候选 ↗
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
