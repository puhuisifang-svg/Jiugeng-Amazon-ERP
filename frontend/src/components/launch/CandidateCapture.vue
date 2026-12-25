<script setup lang="ts">
import {computed,ref,onBeforeUnmount} from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import {launchApi,uploadAttachment} from '@/api/launch'
import {session} from '@/state/session'
import {createRequestId} from '@/utils/requestId'
import {readError} from './candidateFacts'
import DeskIcon from '@/components/development/DeskIcon.vue'

const emit=defineEmits<{close:[];created:[id:string,existing:boolean]}>()
const raw=ref(''),name=ref(''),owner=ref(session.user.value?.displayName||''),note=ref('')
const photo=ref<File>(),preview=ref(''),busy=ref(false),error=ref(''),created=ref(''),dialog=ref<InstanceType<typeof AccessDialog>>()
const requestId=createRequestId()
const dirty=computed(()=>!!(raw.value||name.value||note.value||photo.value))
const source=computed(()=>raw.value.trim())
const asin=computed(()=>source.value.toUpperCase().match(/^[A-Z0-9]{10}$/)?.[0]||(/^https?:[/][/](?:[a-z0-9-]+[.])*amazon[.]com[/]/i.test(source.value)?source.value.match(/[/](?:dp|gp[/]product)[/]([a-z0-9]{10,16})(?:[/?#]|$)/i)?.[1]?.toUpperCase():undefined))
const link=computed(()=>/^https?:[/][/]/i.test(source.value))
const channel=computed(()=>asin.value?'AMAZON':link.value?'LINK':photo.value?'PHOTO':'IDEA')
function pick(file?:File){
 if(!file||busy.value)return
 if(!['image/jpeg','image/png'].includes(file.type)||file.size>5242880){error.value='请使用 5 MB 以内的 PNG 或 JPG 图片';return}
 if(preview.value)URL.revokeObjectURL(preview.value)
 error.value='';photo.value=file;preview.value=URL.createObjectURL(file)
}
function paste(e:ClipboardEvent){const file=e.clipboardData?.files[0];if(file){e.preventDefault();pick(file)}}
onBeforeUnmount(()=>{if(preview.value)URL.revokeObjectURL(preview.value)})
async function submit(){
 if(busy.value||(!source.value&&!photo.value))return
 busy.value=true;error.value=''
 try{
  const text=source.value,amazon=!!asin.value
  let label=name.value.trim()||asin.value
  if(link.value&&!amazon){
   const parsed=new URL(text)
   if(parsed.protocol!=='https:'||parsed.username||parsed.password)throw new Error('请使用有效的 HTTPS 商品链接')
   label ||= parsed.hostname
  }
  if(!owner.value.trim())throw new Error('请在收集信息中填写负责人')
  if(!created.value){
   const result=await launchApi(false).create({type:amazon?'AMAZON':'OTHER',asinOrUrl:amazon?text:'',title:(label||text||photo.value?.name||'图片灵感').slice(0,300),owner:owner.value.trim(),reason:note.value.trim()||(!link.value&&!amazon?text:''),sourceUrl:link.value&&!amazon?text:'',requestId,channel:channel.value})
   if(result.reused){emit('created',result.id,true);return}
   created.value=result.id
  }
  if(photo.value)await uploadAttachment('CANDIDATE',created.value,photo.value)
  emit('created',created.value,false)
 }catch(e){error.value=(created.value?'已收下候选，图片未上传成功，可重试。':'')+readError(e)}finally{busy.value=false}
}
</script>
<template>
  <AccessDialog
    ref="dialog"
    title="收集候选"
    dialog-class="pick-dialog"
    :busy="busy"
    :dirty="dirty&&!created"
    @close="created?emit('created',created,false):emit('close')"
  >
    <form
      id="capture-idea"
      class="pick-form"
      @submit.prevent="submit"
      @paste="paste"
    >
      <label>商品链接、ASIN 或一句想法<textarea
        v-model="raw"
        :disabled="busy||!!created"
        maxlength="1000"
        rows="3"
        autofocus
        placeholder="粘贴商品链接、ASIN，或写下想做的产品…"
      /></label>
      <label
        class="pick-drop"
        @dragover.prevent
        @drop.prevent="pick($event.dataTransfer?.files[0])"
      >
        <img
          v-if="preview"
          :src="preview"
          alt="候选参考图"
        ><DeskIcon
          v-else
          name="design"
          :size="20"
        />
        <span>{{ photo?'点击更换图片':'粘贴、拖入图片或点击选择' }}</span>
        <input
          type="file"
          aria-label="选择参考图"
          accept="image/png,image/jpeg"
          :disabled="busy"
          @change="pick(($event.target as HTMLInputElement).files?.[0])"
        >
      </label>
      <p>收集时任选一项即可。重复 ASIN 会打开原候选，保留已有资料。</p>
      <details>
        <summary>收集信息（选填）</summary>
        <fieldset :disabled="busy||!!created">
          <label>商品名称<input
            v-model="name"
            maxlength="300"
          ></label><label>负责人<input
            v-model="owner"
            maxlength="100"
          ></label><label>选品想法<textarea
            v-model="note"
            rows="2"
            maxlength="1000"
          /></label>
        </fieldset>
      </details>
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
        {{ created?'保留候选并关闭':'取消' }}
      </button><button
        form="capture-idea"
        type="submit"
        class="primary-button"
        :disabled="busy||(!source&&!photo)"
      >
        {{ busy?'收集中…':created?'重试上传':'收下' }}
      </button>
    </template>
  </AccessDialog>
</template>
