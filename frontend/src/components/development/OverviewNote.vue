<script setup lang="ts">
import SuggestionBadge from './SuggestionBadge.vue'
import {onBeforeUnmount,onMounted,ref,watch} from 'vue'

const props=defineProps<{title:string;text:string;lines:number;origin?:string|undefined}>()
const content=ref<HTMLElement>()
const expanded=ref(false),clipped=ref(false)
let observer:ResizeObserver|undefined
function measure(){
  const el=content.value
  if(el&&!expanded.value)clipped.value=el.scrollHeight>el.clientHeight+1
}
onMounted(()=>{
  measure()
  if(content.value&&typeof ResizeObserver!=='undefined'){
    observer=new ResizeObserver(measure)
    observer.observe(content.value)
  }
})
watch(()=>props.text,()=>{expanded.value=false})
watch([()=>props.text,expanded],measure,{flush:'post'})
onBeforeUnmount(()=>observer?.disconnect())
</script>

<template>
  <div class="overview-note">
    <div class="nl nbetween">
      <h3>{{ title }} <SuggestionBadge :origin="origin" /></h3>
      <button
        v-if="clipped||expanded"
        type="button"
        class="nlink"
        :aria-expanded="expanded"
        @click="expanded=!expanded"
      >
        {{ expanded?'收起':'展开全文' }}
      </button>
    </div>
    <p
      ref="content"
      :class="{abridged:!expanded}"
      :style="{'--lines':lines}"
    >
      {{ text }}
    </p>
  </div>
</template>

<style scoped>
.overview-note h3 { display:flex; align-items:center; flex-wrap:wrap; gap:8px }
.overview-note .nlink { padding-block:0; font-size:12px }
.overview-note p { margin-top:8px; white-space:pre-line; overflow-wrap:anywhere; line-height:1.8; color:var(--mid); font-size:14px }
.abridged { display:-webkit-box; -webkit-line-clamp:var(--lines); -webkit-box-orient:vertical; overflow:hidden }
</style>
