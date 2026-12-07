<script setup lang="ts">
import { ref } from 'vue'
import type { PlanProduct } from '@/api/replenishment'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'
defineProps<{ product: PlanProduct }>()
const preview = ref(false)
</script>
<template>
  <button
    v-if="product.imageId || product.imageUrl"
    type="button"
    class="plan-image"
    :aria-label="`查看${product.name}图片`"
    @click="preview = true"
  >
    <AuthenticatedCatalogImage
      :image-id="product.imageId"
      :image-url="product.imageUrl"
      :alt="product.name"
    />
  </button>
  <span
    v-else
    class="plan-image plan-image--empty"
  >暂无图片</span>
  <ImagePreviewDialog
    v-if="preview"
    :title="product.name"
    @close="preview = false"
  >
    <AuthenticatedCatalogImage
      :image-id="product.imageId"
      :image-url="product.imageUrl"
      :alt="product.name"
      variant="original"
    />
  </ImagePreviewDialog>
</template>
<style scoped>
.plan-image{display:flex;flex:none;width:56px;height:56px;align-items:center;justify-content:center;padding:0!important;border:1px solid var(--line)!important;border-radius:6px;background:#f6f8fb!important;overflow:hidden}.plan-image :deep(img){width:100%;height:100%;object-fit:contain}.plan-image--empty{font-size:11px;color:#7b8799}.plan-image :deep(.catalog-image){width:100%;height:100%}
</style>
