<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {ApiError} from '@/api/client'
import {visualDevelopment} from '@/api/visualDevelopment'
import {candidatesApi,type CandidateItem} from '@/api/candidates'
import {createRequestId} from '@/utils/requestId'
import {session} from '@/state/session'
import {vSingleSelect} from '@/directives/singleSelect'
import AccessDialog from '@/components/AccessDialog.vue'
import {standardColors} from './deskProgress'
import DeskIcon from './DeskIcon.vue'
import QuickDraft from '@/components/launch/QuickDraft.vue'
const props=defineProps<{employees:{id:string;name:string}[]}>()
const emit=defineEmits<{created:[id:string,existing:boolean];close:[];busy:[v:boolean]}>()
const access=session.canAccess(['selection.read'])
const confirming=ref(false)
const mode=ref(access?0:2),query=ref(''),page=ref(1),total=ref(0),loading=ref(false)
const found=ref<(CandidateItem&{developmentProjectId?:string})[]>([]),selected=ref<typeof found.value[number]>()
const form=ref({title:'',ref:'',goal:'',market:localStorage.getItem('jg.development.market')||'US',ownerId:session.user.value?.id||''})
const error=ref(''),busy=ref(false),retry=ref(false),request=ref<object>(),modal=ref<InstanceType<typeof AccessDialog>>()
const variant=ref({name:'',width:'',height:'',color:''})
const hasSize=computed(()=>!!(variant.value.width||variant.value.height))
const size=computed(()=>hasSize.value?variant.value.width+' × '+variant.value.height+' cm':'')
const validSize=computed(()=>!hasSize.value||[variant.value.width,variant.value.height].every(v=>/^\d{1,5}(\.\d{1,2})?$/.test(v)&&Number(v)>0))
const canSubmit=computed(()=>mode.value===0?!!selected.value:validSize.value&&!!(form.value.ref.trim()&&form.value.title.trim()&&form.value.ownerId))
let epoch=0
async function find(n:number){
 const key=++epoch
 loading.value=true;error.value='';selected.value=undefined;found.value=[]
 try{const result=await candidatesApi.list({q:query.value,source:'',owner:'',state:'TODO',page:n,size:10})
 if(key===epoch){found.value=result.items;total.value=result.total;page.value=n}}
 catch(e){if(key===epoch)error.value=e instanceof Error?e.message:'候选池读取失败'}
 finally{if(key===epoch)loading.value=false}
}
watch(mode,m=>{epoch++;error.value='';form.value.ref='';if(!m)void find(1)},{immediate:true})
async function submit(){
 if(!canSubmit.value||busy.value)return
 if(mode.value===0){
  if(selected.value?.developmentProjectId)emit('created',selected.value.developmentProjectId,true)
  else confirming.value=true
  return
 }
 busy.value=true;emit('busy',true);error.value=''
 try{
 const f=form.value
 const link=mode.value===1,asin=link&&/^[A-Z0-9]{10}$/i.test(f.ref)
 const style=variant.value
 const styles=style.name||hasSize.value?[{...style,id:createRequestId(),name:[style.name||'默认款',size.value].filter(Boolean).join(' · '),size:size.value}]:undefined
 request.value??={title:f.title,styles,ownerId:f.ownerId,market:f.market,sourceKind:link?'LINK':'IDEA',sourceUrl:link&&!asin?f.ref:'',asin:asin?f.ref.toUpperCase():'',idea:link?'':f.ref,goal:f.goal,target:f.goal,requestId:createRequestId()}
 const project=(await visualDevelopment.create(request.value)).id
 localStorage.setItem('jg.development.market',f.market)
 emit('busy',false);emit('created',project,false)
 }catch(e){
 error.value=e instanceof Error?e.message:'创建失败，请重试'
 retry.value=!!request.value&&!(e instanceof ApiError&&e.status>=400&&e.status<500)
 if(!retry.value)request.value=undefined
 }finally{busy.value=false;emit('busy',false)}
}
</script>
<template>
  <div
    v-if="confirming&&selected"
    class="pick-page candidate-transfer-host"
  >
    <QuickDraft
      :primary="selected"
      :direction="String(selected.document.conclusion||'')"
      @close="confirming=false"
      @created="emit('created',$event,false)"
    />
  </div>
  <AccessDialog
    v-else
    ref="modal"
    title="新建项目"
    dialog-class="npd-modal"
    :dirty="!!(form.title||form.goal||form.ref||variant.name||hasSize)"
    :busy="busy||retry"
    @close="emit('close')"
  >
    <div class="npd sheet">
      <fieldset
        class="stack"
        :disabled="busy||retry"
      >
        <div class="marks">
          <button
            v-for="(label,i) in ['候选池','商品链接','自己的创意']"
            :key="label"
            :aria-pressed="mode===i"
            :disabled="i===0&&!access"
            @click="mode=i"
          >
            {{ label }}
          </button>
        </div>
        <template v-if="mode===0">
          <form
            class="row"
            @submit.prevent="find(1)"
          >
            <input
              v-model.trim="query"
              class="grow"
              aria-label="搜索候选池"
              placeholder="输入候选名称或 ASIN"
            ><button class="plain">
              搜索
            </button>
          </form>
          <div class="np-candidates">
            <button
              v-for="item in found"
              :key="item.id"
              :aria-pressed="selected?.id===item.id"
              @click="selected=item"
            >
              <span class="grow"><strong>{{ item.title }}</strong><small>{{ [item.asin,item.source,item.owner].filter(Boolean).join(' · ') }}</small></span><span
                class="pill"
                :class="item.hasDevelopment?'info':'ok'"
              >{{ item.hasDevelopment?'继续已有项目':'待挑选' }}</span>
            </button>
            <p
              v-if="!found.length&&!error"
              class="blurb"
            >
              {{ loading?'正在读取候选…':'暂无待挑选的商品，可从商品链接或自己的创意开始。' }}
            </p>
          </div>
          <div
            v-if="total>10"
            class="spread"
          >
            <button
              class="back"
              :disabled="page<=1"
              @click="find(page-1)"
            >
              上一页
            </button><small>{{ page }} / {{ Math.ceil(total/10) }}</small><button
              class="back"
              :disabled="page*10>=total"
              @click="find(page+1)"
            >
              下一页
            </button>
          </div>
          <small>选择一款待挑选商品，下一步确认项目资料。</small>
        </template>
        <template v-else>
          <label class="field"><span>{{ mode===1?'平台链接或 ASIN':'创意与用途' }}</span><textarea
            v-model.trim="form.ref"
            :rows="mode===1?1:2"
            maxlength="2000"
            :placeholder="mode===1?'粘贴亚马逊或其他平台链接':'描述你发现的需求'"
          /></label>
          <label class="field"><span>项目名称</span><input
            v-model.trim="form.title"
            maxlength="300"
            placeholder="填写新品名称"
          ></label>
          <label class="field"><span>希望做哪些改变</span><textarea
            v-model.trim="form.goal"
            rows="2"
            maxlength="2000"
            placeholder="一句话描述开发方向"
          /></label>
          <div class="splitrow">
            <label class="field"><span>负责人</span><select
              v-model="form.ownerId"
              v-single-select
            ><option
              v-for="person in props.employees"
              :key="person.id"
              :value="person.id"
            >{{ person.name }}</option></select></label>
            <label class="field"><span>目标站点</span><input
              v-model.trim="form.market"
              maxlength="30"
              placeholder="US"
            ></label>
          </div>
          <div class="spread first-style">
            <strong>首个款式</strong><small>项目内可继续增加颜色和尺寸</small>
          </div>
          <div
            class="row"
            aria-label="常用颜色"
          >
            <button
              v-for="c in standardColors"
              :key="c.hex"
              class="plain"
              type="button"
              :aria-pressed="variant.color===c.hex"
              @click="variant.name=c.name;variant.color=c.hex"
            >
              <span
                class="swatch"
                :style="{background:c.hex}"
              />{{ c.name }}
            </button>
          </div>
          <div class="first-spec">
            <label class="field"><span>款式名称</span><input
              v-model.trim="variant.name"
              maxlength="80"
              placeholder="默认款"
              @input="variant.color=''"
            ></label>
            <label class="field"><span>长（cm）</span><input
              v-model.trim="variant.width"
              inputmode="decimal"
              placeholder="选填"
              maxlength="8"
            ></label>
            <label class="field"><span>宽（cm）</span><input
              v-model.trim="variant.height"
              inputmode="decimal"
              placeholder="选填"
              maxlength="8"
            ></label>
          </div>
          <small
            v-if="!validSize"
            class="warn"
            role="alert"
          >请同时填写长和宽，最多两位小数，且大于 0。</small>
        </template>
      </fieldset><p
        v-if="error"
        role="alert"
        class="warn"
      >
        {{ error }}
      </p>
    </div>
    <template #footer>
      <button
        class="dev-secondary"
        :disabled="busy||retry"
        @click="modal?.requestClose()"
      >
        取消
      </button><button
        class="dev-primary"
        :disabled="!canSubmit||busy"
        @click="submit"
      >
        {{ retry?'核对原请求结果':mode===0?(selected?.hasDevelopment?'进入已有项目':'下一步'):'进入选品分析' }} <DeskIcon name="next" />
      </button>
    </template>
  </AccessDialog>
</template>

<style scoped>
.first-style{border-top:1px solid #e1e7f0;padding-top:13px}
.first-spec{display:grid;grid-template-columns:2fr 1fr 1fr;gap:12px}
.first-spec label{min-width:0}
.npd .plain[aria-pressed=true]{border-color:#365bd6;background:#edf2ff;color:#365bd6}
@media(max-width:540px){.first-spec{grid-template-columns:repeat(2,minmax(0,1fr))}.first-spec label:first-child{grid-column:1/-1}}
</style>
