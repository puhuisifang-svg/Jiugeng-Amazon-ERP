<script setup lang="ts">
import {computed,inject,ref} from 'vue'
import {visualDevelopment,uploadDevelopmentFile,type Bundle,type Entry} from '@/api/visualDevelopment'
import {createRequestId} from '@/utils/requestId'
import {beijingDateTime} from '@/utils/dateTime'
import {session} from '@/state/session'
import {failureMessage,imageIds,orderDesign} from './sampling'
import {createDeskState,deskStateKey} from './workOrderDrafts'
import DeskIcon from './DeskIcon.vue'

const props=defineProps<{bundle:Bundle;question:Entry;writable:boolean;reviewer?:boolean}>()
const emit=defineEmits<{changed:[bundle:Bundle];locate:[];preview:[id:string];dirty:[value:boolean]}>()
const desk=inject(deskStateKey,createDeskState,true)
const key=computed(()=>props.bundle.project.id+'/'+props.question.id)
const draft=computed(()=>{
  if(!desk.drafts.has(key.value))desk.drafts.set(key.value,{reply:'',revise:false,photos:[],requestId:'',error:''})
  return desk.drafts.get(key.value)!
})
const note=computed(()=>props.question.document)
const order=computed(()=>props.bundle.records.find(r=>r.kind==='SAMPLE'&&r.id===note.value.sampleId))
const canAnswer=computed(()=>props.writable&&props.bundle.project.state==='ACTIVE'&&props.question.state==='OPEN'&&order.value?.state==='SENT'&&!!orderDesign(props.bundle,order.value))
const mayRevise=computed(()=>props.reviewer??session.canAccess(['development.review']))
const status=ref('')
const picker=ref<HTMLInputElement>()
function modify(){draft.value.requestId='';draft.value.error=''}
function attach(e:Event){
  const input=e.target as HTMLInputElement
  modify()
  for(const file of Array.from(input.files||[])){
    if(!/\.(png|webp|jpe?g)$/i.test(file.name)||!file.size||file.size>20*1024*1024){draft.value.error='请选择 20 MB 以内的 JPG、PNG 或 WebP 图片。';continue}
    const list=draft.value.photos
    if(list.length>=20){draft.value.error='每次最多添加 20 张图片。';break}
    if(!list.some(p=>p.file.name===file.name&&p.file.size===file.size&&p.file.lastModified===file.lastModified))list.push({file})
  }
  input.value=''
}
async function send(){
  const d=draft.value, sample=order.value, ticket=props.question, project=props.bundle.project, draftKey=key.value
  if(!canAnswer.value||!d.reply.trim()||desk.sending||!sample)return
  desk.sending=true;emit('dirty',true);d.error=''
  try{
    const photoIds:string[]=[]
    for(const [i,photo] of d.photos.entries()){
      photo.id??=await uploadDevelopmentFile(project.id,photo.file,'SAMPLE',String(sample.document.styleId),n=>{status.value=`上传第 ${i+1} 张 · ${n}%`})
      photoIds.push(photo.id)
    }
    status.value='发送中…'
    let revision=project.revision
    if(photoIds.length){
      const latest=await visualDevelopment.get(project.id)
      const record=latest.records.find(e=>e.id===sample.id&&e.state==='SENT')
      if(latest.project.state!=='ACTIVE'||!record||!orderDesign(latest,record)||record.document.designId!==sample.document.designId||record.document.styleId!==sample.document.styleId||
        !latest.records.some(r=>r.id===ticket.id&&r.state==='OPEN'&&r.document.sampleId===record.id))throw new Error('工单或图纸已更新，请刷新后再核对。')
      revision=latest.project.revision
    }
    d.requestId||=createRequestId()
    const next=await visualDevelopment.command(project.id,{action:'RESOLVE_ANNOTATION',revision,requestId:d.requestId,
      data:{id:ticket.id,sampleId:sample.id,reply:d.reply.trim(),reviseInstruction:mayRevise.value&&d.revise,photoIds}})
    desk.drafts.delete(draftKey)
    emit('changed',next)
  }catch(e){d.error=failureMessage(e)}
  finally{desk.sending=false;status.value='';emit('dirty',false)}
}
</script>
<template>
  <section
    class="nanswer reply-panel"
    aria-label="工厂提问"
  >
    <div class="nl nbetween">
      <h3>工厂提问</h3><span
        class="nchip"
        style="--t:var(--warm)"
      >待答复</span>
    </div>
    <div class="nissue">
      <div class="nl nsmall">
        <span class="navatar">工</span><strong>工厂{{ note.askedBy||note.actor?' · '+(note.askedBy||note.actor):'' }}</strong><small>{{ beijingDateTime(question.createdAt) }}</small>
      </div>
      <p>{{ note.description }}</p>
      <div class="nl">
        <button
          v-for="(id,i) of imageIds(note.photoIds)"
          :key="id"
          class="nlink"
          @click="emit('preview',id)"
        >
          现场照片 {{ i+1 }}
        </button>
        <button
          v-if="note.fileId"
          class="nlink"
          @click="emit('locate')"
        >
          <DeskIcon name="link" />定位图纸标注 1
        </button>
      </div>
    </div>
    <template v-if="canAnswer">
      <label class="nfield">答复内容<textarea
        v-model="draft.reply"
        :disabled="desk.sending"
        rows="3"
        maxlength="2000"
        placeholder="告诉工厂这里怎么做…"
        @input="modify"
        @keydown.ctrl.enter.prevent="send"
        @keydown.meta.enter.prevent="send"
      /></label>
      <div class="nl nbetween">
        <label
          v-if="mayRevise"
          class="ncheck"
        ><input
          v-model="draft.revise"
          type="checkbox"
          :disabled="desk.sending"
          @change="modify"
        >同步补充到本款制作说明</label>
        <input
          ref="picker"
          hidden
          type="file"
          accept=".jpg,.jpeg,.webp,.png"
          multiple
          @change="attach"
        >
        <button
          class="nlink nsmall"
          :disabled="desk.sending"
          @click="picker?.click()"
        >
          <DeskIcon
            name="plus"
            :size="13"
          />附图
        </button>
      </div>
      <button
        v-for="(item,i) in draft.photos"
        :key="i"
        class="nplain"
        :disabled="desk.sending"
        @click="draft.photos.splice(i,1);modify()"
      >
        {{ item.file.name }} · 移除
      </button>
      <p
        v-if="draft.error"
        role="alert"
        class="nflash bad"
      >
        {{ draft.error }}
      </p>
      <button
        class="nsolid nblock"
        :disabled="desk.sending||!draft.reply.trim()"
        @click="send"
      >
        <DeskIcon name="send" />{{ status||'发送答复' }}
      </button>
    </template>
    <small v-else>当前工单仅可查看</small>
  </section>
</template>
<style scoped>
.reply-panel p{white-space:pre-wrap;overflow-wrap:anywhere}
.reply-panel .nissue .nlink{padding:1px 0;font-size:12px}
</style>
