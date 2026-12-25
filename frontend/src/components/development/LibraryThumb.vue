<script setup lang="ts">
import {ref,watch,onBeforeUnmount,onMounted} from 'vue'
import {libraryBlob} from '@/api/productLibrary'
import {useImageSession} from '@/utils/useImageSession'
const session=useImageSession()
const props=defineProps<{product:string;id:string;name:string}>()
const src=ref(''),host=ref<HTMLElement>(),failed=ref(false),visible=ref(false)
let observer:IntersectionObserver|undefined
onMounted(()=>{if(host.value&&typeof IntersectionObserver!=='undefined'){observer=new IntersectionObserver(items=>{if(items.some(i=>i.isIntersecting)){visible.value=true;observer?.disconnect()}},{rootMargin:'180px'});observer.observe(host.value)}else visible.value=true})
onBeforeUnmount(()=>observer?.disconnect())
watch(()=>[visible.value,props.id,props.product,session.value],async(_,__,cleanup)=>{
 if(!visible.value||!session.value.active)return
 const controller=new AbortController()
 cleanup(()=>{controller.abort();URL.revokeObjectURL(src.value);src.value=''})
 failed.value=false
 try{const blob=await libraryBlob(props.product,props.id,true,controller.signal);if(!controller.signal.aborted)src.value=URL.createObjectURL(blob)}
 catch{if(!controller.signal.aborted)failed.value=true}
},{immediate:true})
</script>
<template>
  <span
    ref="host"
    class="lib-thumb"
  ><img
    v-if="src"
    :src="src"
    :alt="name"
  ><span v-else>{{ failed?'预览不可用':'加载中…' }}</span></span>
</template>
<style scoped>.lib-thumb{display:grid;place-items:center;width:100%;height:100%;overflow:hidden;color:#677792;font-size:12px}.lib-thumb img{width:100%;height:100%;object-fit:contain;min-height:0}</style>
