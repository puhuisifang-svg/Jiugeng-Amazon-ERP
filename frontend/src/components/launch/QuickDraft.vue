<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {session} from '@/state/session'
import {visualDevelopment} from '@/api/visualDevelopment'
import {candidatesApi,type CandidateItem} from '@/api/candidates'
import {vSingleSelect} from '@/directives/singleSelect'
import AccessDialog from '@/components/AccessDialog.vue'
import DatePicker from '@/components/DatePicker.vue'
import CandidatePicture from './CandidatePicture.vue'
import {picture,alternatePicture,readError} from './candidateFacts'
import {rows} from '@/api/launch'
import '@/styles/candidateDesk.css'

const props=defineProps<{primary:CandidateItem;others?:CandidateItem[]|undefined;direction:string}>()
const emit=defineEmits<{close:[];created:[id:string]}>()
const item=props.primary,dialog=ref<InstanceType<typeof AccessDialog>>(),busy=ref(false),error=ref('')
const employees=ref<{id:string;name:string}[]>([])
const title=ref(item.title),direction=ref(props.direction),owner=ref(session.user.value?.id||''),end=ref(''),market=ref(String(item.document.market||'US')),styles=ref('')
const ownerName=computed(()=>employees.value.find(x=>x.id===owner.value)?.name||session.user.value?.displayName||'本人')
const blocked=computed(()=>item.document.simpleRisk==='BLOCKED'||rows(item.document,'risks').some(r=>r.conclusion==='BLOCKED'))
const initial=[title.value,direction.value,owner.value,market.value,'','']
const dirty=computed(()=>[title.value,direction.value,owner.value,market.value,styles.value,end.value].some((v,i)=>v!==initial[i]))
const otherNames=computed(()=>props.others?.map(x=>x.title)??rows(item.document,'references').map(x=>x.title))
onMounted(async()=>{try{employees.value=await visualDevelopment.employees()}catch{error.value='暂时无法加载负责人，可保留本人继续。'}})
async function create(){
 if(!title.value.trim()||busy.value||blocked.value)return
 busy.value=true;error.value=''
 try{
  const variants=styles.value.split(/[、，,]/).map(x=>x.trim()).filter(Boolean).map(name=>({name}))
  const result=await candidatesApi.draft(item.id,{version:item.version,followVersion:item.followVersion||0,direction:direction.value.trim(),references:props.others?.map(x=>x.id),transfer:{title:title.value.trim(),ownerId:owner.value,market:market.value,endDate:end.value,styles:variants}})
  emit('created',result.id)
 }catch(e){error.value=readError(e)}finally{busy.value=false}
}
</script>
<template>
  <AccessDialog
    ref="dialog"
    title="转入新品开发"
    dialog-class="pick-dialog"
    :dirty="dirty"
    :busy="busy"
    @close="emit('close')"
  >
    <form
      id="pick-draft"
      class="pick-form"
      @submit.prevent="create"
    >
      <div class="draft-origin">
        <CandidatePicture
          :id="item.id"
          :file="item.pictureId"
          :url="picture(item)"
          :fallback-url="alternatePicture(item)"
          :title="item.title"
        />
        <div>
          <b>主参考 · {{ item.title }}</b><p v-if="otherNames.length">
            另带入 {{ otherNames.length }} 款参考 · {{ otherNames.join('、') }}
          </p><p v-else>
            {{ item.asin || '候选池' }}
          </p>
        </div>
      </div>
      <label>项目名称<input
        v-model="title"
        required
        maxlength="300"
      ></label>
      <label>改款方向<textarea
        v-model="direction"
        maxlength="2000"
        rows="3"
        placeholder="还没想好可以留空"
      /></label>
      <details>
        <summary>负责人 {{ ownerName }} · {{ market }} · {{ styles||'首批款式可后补' }}</summary>
        <div class="draft-detail">
          <label>开发负责人<select
            v-model="owner"
            v-single-select
          ><option
            v-for="e in employees"
            :key="e.id"
            :value="e.id"
          >{{ e.name }}</option></select></label>
          <label>站点<select
            v-model="market"
            v-single-select
          ><option
            v-for="code in ['US','CA','MX','UK','DE','FR','IT','ES','JP','AU']"
            :key="code"
          >{{ code }}</option></select></label>
          <label>首批款式<input
            v-model="styles"
            maxlength="800"
            placeholder="例如 炭黑、浅沙"
          ></label>
          <label>计划完成日期<DatePicker
            v-model="end"
            start-label="计划完成日期"
          /></label>
        </div>
      </details>
      <p
        v-if="blocked"
        role="alert"
      >
        请先在候选池中处理已标记的阻断风险。
      </p>
      <p v-else>
        确认后将创建项目并打开新品开发。请在项目中继续选品分析和风险核查，确认设计后再下发打样。
      </p>
      <p
        v-if="error"
        role="alert"
      >
        {{ error }}
      </p>
    </form>
    <template #footer>
      <button
        :disabled="busy"
        @click="dialog?.requestClose()"
      >
        取消
      </button>
      <button
        form="pick-draft"
        type="submit"
        class="primary-button"
        :disabled="busy||blocked||!title.trim()"
      >
        {{ busy?'正在转入…':'确认转入新品开发' }}
      </button>
    </template>
  </AccessDialog>
</template>
