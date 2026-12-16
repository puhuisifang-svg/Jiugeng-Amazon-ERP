<script setup lang="ts">
import { ref } from 'vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'
import WaybillViewer from './WaybillViewer.vue'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
defineProps<{ imageAssetId?: string | null | undefined; imageUrl?: string | null | undefined; alt: string; label?: string; waybill?: boolean; localUrl?: string | undefined }>()
const preview = ref(false),failed=ref(false),retry=ref(0)
</script>
<template>
  <button
    v-if="imageAssetId || imageUrl"
    type="button"
    :class="label ? 'text-link purchase-tracking-link' : waybill && localUrl ? 'waybill-uploaded' : 'image-button'"
    :aria-label="`查看${alt}图片`"
    @click="preview = true"
  >
    <span v-if="label">{{ label }}</span><AuthenticatedCatalogImage
      v-else-if="imageAssetId"
      :image-id="imageAssetId"
      :alt="alt"
    /><span
      v-else-if="failed"
      role="button"
      tabindex="0"
      @click.stop="failed=false;retry++"
      @keydown.enter.stop="failed=false;retry++"
    >加载失败 · 重试</span><AuthenticatedCatalogImage
      v-else
      :key="retry"
      class="catalog-image"
      draft-permission="purchases.read"
      :image-url="imageUrl ?? undefined"
      :alt="alt"
    />
    <span v-if="waybill && localUrl">已上传<small>查看原图</small></span>
  </button>
  <span
    v-else
    class="catalog-image catalog-image--placeholder"
    role="img"
    :aria-label="`${alt}暂无图片`"
  >图</span>
  <WaybillViewer
    v-if="preview && waybill && imageAssetId"
    :key="imageAssetId"
    :image-id="imageAssetId"
    :local-url="localUrl"
    :alt="alt"
    @close="preview = false"
  />
  <ImagePreviewDialog
    v-else-if="preview"
    :title="label ? `${alt}图片预览` : '商品图片预览'"
    :description="alt"
    @close="preview = false"
  >
    <AuthenticatedCatalogImage
      v-if="imageAssetId"
      :image-id="imageAssetId"
      variant="original"
      :alt="alt"
    />
    <span
      v-else-if="failed"
      role="button"
      tabindex="0"
      @click.stop="failed=false;retry++"
      @keydown.enter.stop="failed=false;retry++"
    >加载失败 · 重试</span><AuthenticatedCatalogImage
      v-else
      :key="retry"
      variant="original"
      draft-permission="purchases.read"
      :image-url="imageUrl ?? undefined"
      :alt="alt"
    />
  </ImagePreviewDialog>
</template>
<style scoped>
.image-button .catalog-image{object-fit:contain}
#app .waybill-uploaded{display:inline-flex;align-items:center;gap:8px;min-height:48px;padding:4px 8px;border:1px solid var(--line);border-radius:5px;background:white;color:#227747;font-size:12px;text-align:left;cursor:pointer}
#app .waybill-uploaded:hover{border-color:#8eb2e6;background:#f5f9ff}
#app .waybill-uploaded small{display:block;margin-top:3px;font-size:12px;color:#205bb9}
</style>
