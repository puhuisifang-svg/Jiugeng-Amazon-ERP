<script setup lang="ts">
import {onMounted,onBeforeUnmount,ref,watch} from 'vue'
import {devBlob} from '@/api/visualDevelopment'
import {useImageSession} from '@/utils/useImageSession'
const session=useImageSession()
const props=defineProps<{project:string;file?:string|undefined;original?:boolean;alt?:string}>()
const root=ref<HTMLElement>(),url=ref(''),error=ref(false);let observer:IntersectionObserver|undefined,abort:AbortController|undefined,visible=false
async function load(){abort?.abort();if(url.value)URL.revokeObjectURL(url.value);url.value='';error.value=false;if(!props.file||!visible||!session.value.active)return;const controller=new AbortController();abort=controller;try{const blob=await devBlob(`${props.project}/files/${props.file}/${props.original?'preview':'thumbnail'}`,controller.signal);if(!controller.signal.aborted)url.value=URL.createObjectURL(blob)}catch{if(!controller.signal.aborted)error.value=true}}
onMounted(()=>{if(typeof IntersectionObserver==='undefined'){visible=true;void load();return}observer=new IntersectionObserver(entries=>{if(entries.some(e=>e.isIntersecting)){visible=true;void load();observer?.disconnect()}},{rootMargin:'120px'});if(root.value)observer.observe(root.value)})
watch(()=>[props.project,props.file,props.original,session.value],()=>void load())
onBeforeUnmount(()=>{observer?.disconnect();abort?.abort();if(url.value)URL.revokeObjectURL(url.value)})
</script>
<template>
  <span
    ref="root"
    class="dev-image"
  ><img
    v-if="url"
    :src="url"
    :alt="alt||'开发图片'"
  ><button
    v-else-if="error"
    type="button"
    @click.stop="load"
  >加载失败 · 重试</button><span v-else>{{ file?'加载图片…':'暂无图片' }}</span></span>
</template>
<style scoped>.dev-image{display:flex;width:100%;height:100%;min-height:60px;align-items:center;justify-content:center;background:#f5f7fa;color:#7b879a;font-size:12px;overflow:hidden}.dev-image img{width:100%;height:100%;object-fit:contain}.dev-image button{font-size:12px;background:white;color:#2864c5}</style>
