<script setup lang="ts">
import {useMarketWords} from './useMarketWords'
import OpportunityReview from './OpportunityReview.vue'
import KeywordResearch from './KeywordResearch.vue'
const props=defineProps<{opportunity:boolean}>()
const source=useMarketWords(props.opportunity)
</script>
<template>
  <OpportunityReview
    v-if="opportunity"
    :source="source"
  />
  <KeywordResearch
    v-else
    :source="source"
  />
</template>
