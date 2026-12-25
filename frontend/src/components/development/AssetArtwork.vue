<script setup lang="ts">
import {ref,watch} from 'vue'
import {libraryBlob,type Media} from '@/api/productLibrary'
import {devBlob} from '@/api/visualDevelopment'
import LibraryThumb from './LibraryThumb.vue'
import DevelopmentImage from './DevelopmentImage.vue'

const props=defineProps<{asset:Media;product?:string;project?:string;full?:boolean}>()
const src=ref(''),failure=ref(false),attempt=ref(0)
watch(()=>[props.asset.id,props.product,props.project,props.full,attempt.value],async(_,__,cleanup)=>{
  if(!props.full||(!props.product&&!props.project))return
  if(!props.asset.media.startsWith('image/')&&!['application/pdf','video/mp4'].includes(props.asset.media))return
  const abort=new AbortController()
  cleanup(()=>{abort.abort();URL.revokeObjectURL(src.value);src.value=''})
  failure.value=false
  try{
    const file=props.product?await libraryBlob(props.product,props.asset.id,false,abort.signal):await devBlob(props.project+'/files/'+props.asset.id+'/preview',abort.signal)
    if(!abort.signal.aborted)src.value=URL.createObjectURL(file)
  }catch{if(!abort.signal.aborted)failure.value=true}
},{immediate:true})
</script>
<template>
  <template v-if="full">
    <span v-if="asset.media==='application/octet-stream'">请下载源文件，在对应软件中打开。</span>
    <button
      v-else-if="failure"
      class="link"
      @click="attempt++"
    >
      预览失败，点击重试
    </button>
    <small v-else-if="!src">正在读取原文件…</small>
    <img
      v-else-if="asset.media.startsWith('image/')"
      :src="src"
      :alt="asset.name"
    >
    <video
      v-else-if="asset.media==='video/mp4'"
      class="frame"
      :src="src"
      controls
    />
    <iframe
      v-else-if="asset.media==='application/pdf'"
      class="frame"
      :src="src"
      :title="asset.name"
    />
  </template>
  <span
    v-else-if="!asset.media.startsWith('image/')"
    class="fileBadge"
  >{{ asset.media==='video/mp4'?'▶ MP4':asset.name.split('.').pop()?.toUpperCase() }}</span>
  <LibraryThumb
    v-else-if="product"
    :id="asset.id"
    :product="product"
    :name="asset.name"
  />
  <DevelopmentImage
    v-else-if="project"
    :project="project"
    :file="asset.id"
    :alt="asset.name"
  />
</template>
