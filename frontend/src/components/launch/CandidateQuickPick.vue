<script setup lang="ts">
import {useOalurRefresh} from '@/components/oalur/refresh'
import {computed,onMounted,onBeforeUnmount,ref,watch} from 'vue'
import {oalurApi,type OalurData} from '@/api/oalur'
import type {CandidateItem} from '@/api/candidates'
import {session} from '@/state/session'
import {safeLink} from '@/utils/candidatePresentation'
import {picture,alternatePicture,candidateTitle,canAssess,sourceLabel,candidateStatus} from './candidateFacts'
import CandidateDemand from './CandidateDemand.vue'
import MarketExtras from '../oalur/MarketExtras.vue'
import CandidatePicture from './CandidatePicture.vue'
import CandidateAssessmentDialog from './CandidateAssessmentDialog.vue'
import DeskIcon from '@/components/development/DeskIcon.vue'
import AccessDialog from '@/components/AccessDialog.vue'
const props=defineProps<{item:CandidateItem;canDraft:boolean;writable:boolean;blocked:boolean;index:number;total:number}>()
const emit=defineEmits<{back:[];move:[delta:number];follow:[x:CandidateItem,action:string];draft:[x:CandidateItem,direction:string];saved:[x:CandidateItem];changed:[];project:[id:string]}>()
const assessment=ref<InstanceType<typeof CandidateAssessmentDialog>>()
const toolsTarget=ref<HTMLElement>()
const x=computed(()=>assessment.value?.current??props.item)
const snapshot=computed(()=>x.value.document)
const market=ref<OalurData>(),marketError=ref('')
const researchPane=ref<HTMLElement>()
function resetResearchScroll(){if(researchPane.value)researchPane.value.scrollTop=0}
const researchAsin=computed(()=>assessment.value?.referenceAsin)
const researchEvidence=ref('')
watch(researchAsin,()=>{researchEvidence.value=''}, {flush:'sync'})
function refreshedProduct(data:OalurData){
 if(data.asin!==researchAsin.value||data.site!=='US')return
 market.value=data
 marketError.value=''
}
const displayTitle=computed(()=>candidateTitle(x.value,market.value?.title))
const marketRefresh=ref(0)
useOalurRefresh(()=>{marketRefresh.value++})
watch(()=>[props.item.id,props.item.asin,props.item.document.market,props.item.document.platform,marketRefresh.value] as const,async([id,asin],prior,cleanup)=>{
 let active=true
 cleanup(()=>{active=false})
 if(id!==prior?.[0]||asin!==prior?.[1]||props.item.document.market!==prior?.[2]||props.item.document.platform!==prior?.[3])market.value=undefined
 marketError.value=''
 if(!asin||!/^[A-Z0-9]{10}$/.test(asin)||String(props.item.document.market??'US').toUpperCase()!=='US'||String(props.item.document.platform??'Amazon').toLowerCase()!=='amazon')return
 try{
  const response=await oalurApi.facts('candidates',[asin])
  if(active){
   const product=response[asin]
   market.value=product?.asin===asin&&product.site==='US'?product:undefined
  }
 }catch{if(active)marketError.value='鸥鹭数据暂时无法读取'}
},{immediate:true})
const zoom=ref(false),photo=ref(0)
const expanded=ref(false),longTitle=ref(false),heading=ref<HTMLElement>()
let sizing:ResizeObserver|undefined
function checkTitle(){
 if(!heading.value||expanded.value)return
 longTitle.value=heading.value.scrollHeight>heading.value.clientHeight+1
}
const editable=computed(()=>props.writable&&canAssess(x.value)),ready=computed(()=>canAssess(x.value)&&props.canDraft)
const lock=computed(()=>props.blocked||!!assessment.value?.locked)
const images=computed(()=>{
 const ids=new Set([x.value.pictureId,...(assessment.value?.photoIds??[])])
 const backup=safeLink(market.value?.imageUrl)
 const url=picture(x.value)||backup
 const fallbackUrl=alternatePicture(x.value)||(url!==backup?backup:undefined)
 const result:{file?:string;url?:string;fallbackUrl?:string|undefined}[]=Array.from(ids).flatMap(file=>file?[{file,url,fallbackUrl}]:[])
 if(url)result.push({url,fallbackUrl})
 return result.length?result:[{}]
})
const source=computed(()=>safeLink(snapshot.value.sourceUrl)||(x.value.asin?'https://www.amazon.com/dp/'+encodeURIComponent(x.value.asin):''))
const linked=computed(()=>x.value.developmentProjectId)
const canReadProject=computed(()=>session.canAccess(['development.read']))
async function perform(action:string){
 if(lock.value||!assessment.value||!await assessment.value.persist())return
 const row=x.value
 switch(action){
 case 'back':emit('back');break
 case 'prev':emit('move',-1);break
 case 'next':emit('move',1);break
 case 'draft':emit('draft',row,String(row.document.conclusion||''));break
 default:emit('follow',row,action)
 }
}
function key(e:KeyboardEvent){
 if(lock.value||zoom.value||document.querySelector('dialog[open]')||e.isComposing||e.altKey||e.metaKey||e.ctrlKey||(e.target as HTMLElement)?.closest?.('input,textarea,select,[contenteditable="true"]'))return
 const k=e.key
 if(k==='ArrowLeft'&&props.index>0){e.preventDefault();void perform('prev')}
 if(k==='ArrowRight'&&props.index>=0&&props.index+1<props.total){e.preventDefault();void perform('next')}
 if(k==='Escape'){e.preventDefault();void perform('back')}
}
onMounted(()=>{
 if(heading.value&&typeof ResizeObserver!=='undefined'){
  sizing=new ResizeObserver(checkTitle);sizing.observe(heading.value)
 }
 checkTitle()
 window.addEventListener('keydown',key)
})
onBeforeUnmount(()=>{sizing?.disconnect();window.removeEventListener('keydown',key)})
</script>
<template>
  <section class="quick-page">
    <header class="pick-head">
      <button
        :disabled="lock"
        @click="perform('back')"
      >
        <DeskIcon name="back" />返回挑款
      </button>
      <div
        v-if="index>=0&&total>1"
        class="pick-actions"
      >
        <button
          aria-label="上一款"
          :disabled="lock||index===0"
          @click="perform('prev')"
        >
          ‹
        </button><small>{{ index+1 }} / {{ total }}</small>
        <button
          aria-label="下一款"
          :disabled="lock||index+1>=total"
          @click="perform('next')"
        >
          ›
        </button>
      </div>
      <div
        ref="toolsTarget"
        class="pick-workflow"
      />
    </header>
    <div class="pick-focus">
      <div class="pick-decision">
        <div class="pick-scene">
          <button
            class="pick-hero"
            aria-label="查看商品大图"
            @click="zoom=true"
          >
            <CandidatePicture
              :id="x.id"
              v-bind="images[photo]||images[0]"
              :title="displayTitle"
              gallery
            /><span><DeskIcon name="zoom" /></span>
          </button>
          <div
            v-if="images.length>1"
            class="pick-strip"
          >
            <button
              v-for="(image,i) in images"
              :key="image.file||image.url"
              :aria-label="'商品图 '+(i+1)"
              :aria-pressed="photo===i"
              @click="photo=i"
            >
              <CandidatePicture
                :id="x.id"
                v-bind="image"
                :title="displayTitle"
              />
            </button>
          </div>
        </div>
        <div class="pick-overview">
          <div class="pick-source">
            <span class="pick-market">{{ sourceLabel(x) }} · {{ snapshot.market||'US' }}</span>
            <a
              v-if="source"
              :href="source"
              target="_blank"
              rel="noopener noreferrer"
            >{{ x.asin||'查看原商品' }} <DeskIcon
              name="link"
              :size="14"
            /></a>
            <span class="pick-status">{{ candidateStatus(x) }}</span>
          </div>
          <h2
            ref="heading"
            :class="{clipped:!expanded}"
          >
            {{ displayTitle }}
          </h2>
          <button
            v-if="longTitle"
            class="text-link"
            :aria-expanded="expanded"
            @click="expanded=!expanded"
          >
            {{ expanded?'收起标题':'完整标题' }}
          </button>
        </div>
        <CandidateAssessmentDialog
          ref="assessment"
          inline
          :tools-target="toolsTarget"
          :market="market"
          :research-evidence="researchEvidence"
          :candidate-id="item.id"
          :item="item"
          :reference-only="!writable"
          @saved="emit('saved',$event)"
          @changed="emit('changed')"
        />
      </div>
      <div
        ref="researchPane"
        class="pick-research"
      >
        <MarketExtras
          v-if="researchAsin"
          :key="researchAsin"
          :asin="researchAsin"
          :product="market?.asin===researchAsin?market:undefined"
          module="candidate"
          @updated="refreshedProduct"
          @evidence="researchEvidence=$event"
          @navigate="resetResearchScroll"
        >
          <template #overview>
            <CandidateDemand
              :data="market"
              :error="marketError"
            />
          </template>
        </MarketExtras>
        <CandidateDemand
          v-else
          :data="market"
          :error="marketError"
        />
      </div>
    </div>
    <div
      v-if="!assessment?.failed"
      class="pick-decisions"
    >
      <template v-if="editable">
        <button
          v-if="x.parked"
          :disabled="lock"
          @click="perform('RESUME')"
        >
          放回待挑选
        </button>
        <button
          v-else
          class="plain"
          :disabled="lock"
          @click="perform('PARK')"
        >
          暂不做
        </button>
      </template>
      <span
        v-if="editable&&!canDraft"
        class="pick-permission"
      >转入项目需要新品开发编辑权限</span>
      <button
        v-if="linked&&canReadProject"
        class="pick-main"
        @click="emit('project',linked)"
      >
        查看开发 <DeskIcon name="next" />
      </button>
      <button
        v-else-if="ready"
        class="pick-main"
        :disabled="lock"
        @click="perform('draft')"
      >
        转入新品开发 <DeskIcon name="next" />
      </button>
    </div>
    <AccessDialog
      v-if="zoom"
      wide
      :title="displayTitle"
      @close="zoom=false"
    >
      <CandidatePicture
        :id="x.id"
        v-bind="images[photo]||images[0]"
        :title="displayTitle"
        large
        style="height:min(68vh,700px)"
      />
    </AccessDialog>
  </section>
</template>
