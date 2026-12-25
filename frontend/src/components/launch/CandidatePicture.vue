<script setup lang="ts">
import {ref,watch,onMounted,onBeforeUnmount} from 'vue'
import {readAttachment} from '@/api/launch'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import DeskIcon from '@/components/development/DeskIcon.vue'
import {useImageSession} from '@/utils/useImageSession'
const session=useImageSession()
const props=defineProps<{id:string;file?:string|undefined;url?:string|undefined;fallbackUrl?:string|undefined;title:string;large?:boolean;gallery?:boolean}>()
const local=ref(''),failure=ref(false)
const element=ref<HTMLElement>(),visible=ref(false)
let observer:IntersectionObserver|undefined
onMounted(()=>{
 if(!element.value||typeof IntersectionObserver==='undefined'){visible.value=true;return}
 observer=new IntersectionObserver(([entry])=>{if(entry?.isIntersecting){visible.value=true;observer?.disconnect()}},{rootMargin:'200px'})
 observer.observe(element.value)
})
onBeforeUnmount(()=>observer?.disconnect())
watch(()=>[props.id,props.file,props.large,visible.value,session.value],async(_,__,cleanup)=>{
 const request=new AbortController()
 let blob=''
 cleanup(()=>{request.abort();if(blob)URL.revokeObjectURL(blob)})
 local.value='';failure.value=false
 if(!props.file||!visible.value||!session.value.active)return
 try{const data=await readAttachment('CANDIDATE',props.id,{id:props.file},request.signal,!props.large)
 if(!request.signal.aborted&&['image/png','image/jpeg'].includes(data.type)){blob=URL.createObjectURL(data);local.value=blob}
 else if(!request.signal.aborted)failure.value=true}
 catch{if(!request.signal.aborted)failure.value=true}
},{immediate:true})
</script>
<template>
  <span
    ref="element"
    class="idea-picture"
    :class="{'idea-original':large}"
  >
    <img
      v-if="local"
      :src="local"
      :alt="title"
      @error="local='';failure=true"
    >
    <AuthenticatedCatalogImage
      v-else-if="url&&(!file||failure)"
      :image-url="url"
      :fallback-url="fallbackUrl"
      :alt="title"
      :gallery="gallery"
      :variant="large?'original':gallery?'gallery':'thumbnail'"
    />
    <span
      v-else
      class="idea-no-photo"
    ><DeskIcon
      name="design"
      :size="24"
    />{{ failure?'图片暂不可用':file?'加载中':'暂无参考图' }}</span>
  </span>
</template>
<style scoped>
.idea-picture{display:grid;grid-template:minmax(0,1fr) / minmax(0,1fr);place-items:center;overflow:hidden;min-width:0;color:#899cb3;background:#f5f7fa}
.idea-picture :deep(img),.idea-picture :deep(.catalog-image){min-width:0;min-height:0;width:100%;height:100%;max-width:100%;max-height:100%;object-fit:contain}
.idea-picture.idea-original :deep(img){object-fit:scale-down}
.idea-no-photo{display:grid;justify-items:center;gap:6px;font-size:12px}
</style>
