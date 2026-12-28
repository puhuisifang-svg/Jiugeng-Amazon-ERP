<script setup lang="ts">
import type {Product} from '@/composables/watchScan'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
defineProps<{item:Product;full?:boolean}>()
</script>
<template>
  <span class="shot">
    <AuthenticatedCatalogImage
      v-if="item.imageUrl"
      :image-url="item.imageUrl"
      :alt="item.asin"
      :variant="full?'original':'gallery'"
    />
    <span v-else>暂无图片</span>
  </span>
</template>
