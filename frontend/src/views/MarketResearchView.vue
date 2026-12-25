<script setup lang="ts">
import {useRoute} from 'vue-router'
import MarketProducts from '@/components/oalur/MarketProducts.vue'
import MarketWords from '@/components/oalur/MarketWords.vue'
import '@/styles/oalurResearch.css'
const route=useRoute()
</script>
<template>
  <div class="og-work">
    <MarketProducts
      v-if="['selection-search','selection-new'].includes(String(route.name))"
      :key="route.fullPath"
      :fresh="route.name==='selection-new'"
    />
    <MarketWords
      v-else
      :key="route.fullPath"
      :opportunity="route.name==='selection-opportunity'"
    />
  </div>
</template>
