<script setup lang="ts">
import {computed,ref} from 'vue'
import {type CandidateItem} from '@/api/candidates'
import {facts,canAssess,picture,alternatePicture,candidateTitle,sourceLabel,readError,compactReference} from './candidateFacts'
import {launchApi,rows} from '@/api/launch'
import {confirmAction} from '@/state/uiConfirmation'
import DeskIcon from '@/components/development/DeskIcon.vue'
import CandidatePicture from './CandidatePicture.vue'
const props=defineProps<{items:CandidateItem[];writable:boolean;canDraft:boolean}>()
const emit=defineEmits<{close:[];open:[id:string];draft:[primary:CandidateItem,direction:string,others:CandidateItem[]]}>()
const eligible=(x:CandidateItem)=>canAssess(x)&&x.document.simpleRisk!=='BLOCKED'
const main=ref(props.items.find(eligible)?.id),busy=ref(false),error=ref('')
const primary=computed(()=>props.items.find(x=>x.id===main.value))
const others=computed(()=>props.items.filter(x=>x.id!==main.value))
const point=(x:CandidateItem)=>String(x.document.conclusion||x.document.directions||x.document.reason||'').trim()
const ideas=ref(Object.fromEntries(props.items.map(x=>[x.id,point(x).slice(0,230)])))
const parts=ref(props.items.filter(point).map(x=>x.id))
const direction=computed(()=>[...new Set(props.items.filter(x=>parts.value.includes(x.id)).map(x=>ideas.value[x.id]?.trim()).filter(Boolean))].join('；'))
async function link(){
 const x=primary.value
 if(!x||busy.value||!props.writable)return
 busy.value=true;error.value=''
 try{
  const api=launchApi(false),r=await api.get(x.id)
  const w='version' in r.workspace?r.workspace:await api.initialize(x.id)
  if(r.hasDevelopment)throw new Error('主候选已变更，请刷新')
  if(rows(w.document,'references').length&&!await confirmAction('主候选已有参考，确认用本次对比替换？'))return
  await api.save(x.id,w.version,{...w.document,references:others.value.map(compactReference),comparison:direction.value||w.document.comparison||''})
  emit('open',x.id)
 }catch(e){error.value=readError(e)}finally{busy.value=false}
}
</script>
<template>
  <section class="pick-compare">
    <header class="pick-head">
      <button @click="emit('close')">
        <DeskIcon name="back" />返回挑款
      </button><h2>对比 {{ items.length }} 款</h2>
      <div class="pick-actions">
        <button
          v-if="writable"
          :disabled="busy||!primary"
          @click="link"
        >
          保存到主候选
        </button>
        <button
          v-if="canDraft"
          class="pick-main"
          :disabled="!primary||busy"
          @click="primary&&emit('draft',primary,direction,others)"
        >
          转入新品开发 <DeskIcon name="next" />
        </button>
      </div>
    </header>
    <p
      v-if="error"
      role="alert"
    >
      {{ error }}
    </p>
    <p
      v-if="!primary"
      class="pick-hint"
    >
      这些商品只能作为参考。请选择一款未转开发、可评估的商品作为主参考。
    </p>
    <div class="pick-compare-grid">
      <article
        v-for="x in items"
        :key="x.id"
        :class="{chosen:x.id===main}"
      >
        <CandidatePicture
          :id="x.id"
          gallery
          :file="x.pictureId"
          :url="picture(x)"
          :fallback-url="alternatePicture(x)"
          :title="candidateTitle(x)"
        />
        <h3>{{ candidateTitle(x) }}</h3><small>{{ x.asin||sourceLabel(x) }} · {{ x.document.market||'US' }}</small>
        <dl>
          <dt>参考售价</dt><dd>{{ facts(x).price }}</dd><dt>近月购买</dt><dd>{{ facts(x).sales }}</dd>
          <dt>评分 / 评分数</dt><dd>{{ facts(x).rating }} / {{ facts(x).count }}</dd><dt>排名</dt><dd>{{ facts(x).rank }}</dd>
        </dl>
        <small v-if="facts(x).supplement">{{ facts(x).supplement }}</small>
        <details><summary>查看依据</summary><p>记录日期 {{ facts(x).date||'—' }}</p><p>选品依据 {{ x.document.reason||'—' }}</p><p>开发方向 {{ x.document.conclusion||'—' }}</p><p>风险初判 {{ x.document.simpleRiskNote||'—' }}</p></details>
        <label><input
          v-model="parts"
          type="checkbox"
          :value="x.id"
        >参考这一点</label>
        <textarea
          v-model="ideas[x.id]"
          :aria-label="candidateTitle(x)+'参考点'"
          rows="2"
          maxlength="230"
          placeholder="想借鉴哪一点？"
          @input="!parts.includes(x.id)&&parts.push(x.id)"
        />
        <button
          :aria-pressed="main===x.id"
          :disabled="!eligible(x)"
          @click="main=x.id"
        >
          {{ main===x.id?'✓ 主参考':eligible(x)?'设为主参考':'仅供参考' }}
        </button>
      </article>
    </div>
    <div class="pick-hint">
      <b>准备怎么改</b><p>{{ direction||'勾选想借鉴的特点，也可以转入开发后再补充。' }}</p>
    </div>
  </section>
</template>
