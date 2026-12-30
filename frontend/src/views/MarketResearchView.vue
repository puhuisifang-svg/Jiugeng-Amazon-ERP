<script setup lang="ts">
import {ref,watch} from 'vue'
import {useRoute,RouterLink} from 'vue-router'
import {session} from '@/state/session'
import MarketProducts from '@/components/oalur/MarketProducts.vue'
import MarketWords from '@/components/oalur/MarketWords.vue'
import '@/styles/oalurResearch.css'
const route=useRoute()
const wordPath=ref(''),returnToWords=ref(false)
// These sibling routes share the view. Cache only the most recent keyword desk.
watch(()=>[route.fullPath,route.name] as const,([path],previous)=>{
 returnToWords.value=previous?.[1]==='selection-keywords'&&route.name!=='selection-keywords'
 if(route.name==='selection-keywords'&&(!wordPath.value||route.query.asin||route.query.term))wordPath.value=path
},{immediate:true})
</script>
<template>
  <div
    :class="route.name==='selection-keywords'?'kw-host':route.name==='selection-opportunity'?'op-host':'og-work'"
    :style="returnToWords?{display:'grid',gridTemplateRows:'auto minmax(0,1fr)',gap:'var(--ui-section-gap)'}:undefined"
  >
    <RouterLink
      v-if="returnToWords"
      class="kw-return"
      :to="wordPath"
    >
      ← 返回关键词研究
    </RouterLink>
    <KeepAlive :max="1">
      <MarketWords
        v-if="route.name==='selection-keywords'"
        :key="JSON.stringify([session.user.value?.id,wordPath])"
        :opportunity="false"
      />
    </KeepAlive>
    <MarketProducts
      v-if="['selection-search','selection-new'].includes(String(route.name))"
      :key="route.fullPath"
      :fresh="route.name==='selection-new'"
    />
    <MarketWords
      v-else-if="route.name==='selection-opportunity'"
      :key="route.fullPath"
      opportunity
    />
  </div>
</template>
<style scoped>
.kw-return{font-size:13px;font-weight:600;color:#215dc7;justify-self:start;padding:4px 6px;text-decoration:none}
.kw-return:hover{text-decoration:underline}
</style>
