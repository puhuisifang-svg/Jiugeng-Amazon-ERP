<script setup lang="ts">
import {computed,nextTick,ref} from 'vue'
import {beijingDateTime} from '@/utils/dateTime'
import SuggestionBadge from './SuggestionBadge.vue'

const value=defineModel<string>({required:true})
const props=defineProps<{candidate:boolean;writable:boolean;origin?:string|undefined}>()
const raw=ref(false)
const input=ref<HTMLTextAreaElement>()

// CandidateIntake joins the source, observations and free-form notes. Never reserialize this preview.
const rows=computed(()=>{
  const text=value.value||''
  if(!props.candidate||props.origin||!text.includes(' · '))return []
  const parts=text.split(' · ')
  const result:{label:string;content:string}[]=[]
  const date=(s:string)=>{
    if(!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(?:\.\d+)?(?:Z|[+-]\d\d:\d\d)$/.test(s))return ''
    const local=beijingDateTime(s)
    return local==='—'?'':local+' 北京时间'
  }
  for(let i=0;i<parts.length;i++){
    const part=parts[i]!
    const previous=result.at(-1)
    if(i===0&&['鸥鹭','候选池','产品监控'].includes(part)&&/^(亚马逊子体公开购买量|人工录入近月购买|人工录入近30天销量)$/.test(parts[1]||'')){
      const source=part+' · '+parts[++i]
      const period=parts[i+1]==='近一个月'?'（'+parts[++i]+'）':''
      result.push({label:'数据来源',content:source+period})
      continue
    }
    const fact=part.match(/^(评分数|排名|采集|鸥鹭补充|候选已采纳鸥鹭) (.+)$/)
    if(fact){
      const label=fact[1]!,content=fact[2]!
      if(label==='采集')result.push({label:'采集时间',content:date(content)||content})
      else if(label==='评分数')result.push({label,content:content.replace(/^\(([\d,]+)\)$/,'$1')})
      else result.push({label,content})
    }else if(previous?.label==='鸥鹭补充'&&date(part)){
      previous.content+=' · '+date(part)
    }else if(previous?.label==='补充记录'){
      previous.content+=' · '+part
    }else result.push({label:'补充记录',content:part})
  }
  return result.some(r=>r.label!=='补充记录')?result:[]
})
async function toggle(){
  raw.value=!raw.value
  await nextTick()
  if(raw.value)input.value?.focus({preventScroll:true})
}
</script>

<template>
  <div class="observation field">
    <div class="observation-heading">
      <strong>市场观察与疑问</strong>
      <SuggestionBadge :origin="origin" />
      <button
        v-if="rows.length"
        type="button"
        @click="toggle"
      >
        {{ raw?'分项查看':writable?'编辑原文':'查看原文' }}
      </button>
    </div>
    <dl v-if="rows.length&&!raw">
      <div
        v-for="(row,i) in rows"
        :key="i"
      >
        <dt>{{ row.label }}</dt>
        <dd>{{ row.content }}</dd>
      </div>
    </dl>
    <textarea
      v-else
      ref="input"
      v-model="value"
      :readonly="!writable"
      :rows="rows.length?5:3"
      maxlength="4000"
      aria-label="市场观察与疑问"
      placeholder="记录评论中的使用问题、销量线索和证据来源"
      @input="raw=true"
    />
  </div>
</template>

<style scoped>
.observation-heading{display:flex;align-items:center;gap:6px;flex-wrap:wrap;min-height:24px;color:#364965}
.observation-heading button{margin-left:auto;min-height:24px;color:#235dbf;font-size:12px}
.observation-heading button:hover{text-decoration:underline}
.observation dl{background:#f7f9fc;border-radius:8px;padding:4px 12px;font-weight:400;display:grid;container:observation / inline-size}
.observation dl>div{display:grid;grid-template-columns:6em minmax(0,1fr);gap:8px;padding:7px 0;line-height:1.6}
.observation dl>div+div{border-top:1px solid #e7ecf4}
.observation dt{font-size:12px;color:#60748e;line-height:21px}
.observation dd{font-variant-numeric:tabular-nums;white-space:pre-wrap;color:#223b56;overflow-wrap:anywhere}
.observation textarea{line-height:1.7;min-height:76px;font-size:13px;resize:vertical}
@container observation (max-width:310px){.observation dl>div{grid-template-columns:1fr;gap:1px}}
</style>
