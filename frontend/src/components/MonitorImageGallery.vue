<script setup lang="ts">
import { ref, watch } from 'vue'
import AuthenticatedCatalogImage from './AuthenticatedCatalogImage.vue'
import ImagePreviewDialog from './ImagePreviewDialog.vue'
const props = withDefaults(defineProps<{ images: string[]; fallbackUrl?: string | undefined; alt?: string; expanded?: boolean }>(), { alt: '商品图片', expanded: false, fallbackUrl: undefined })
const active = ref<number | null>(null)
watch(() => props.images.join('\n'), () => { active.value = null })
function move(delta: number) {
  if (active.value !== null) active.value = Math.max(0, Math.min(props.images.length - 1, active.value + delta))
}
function open(index: number, event: MouseEvent) {
  ;(event.currentTarget as HTMLElement).focus({ preventScroll: true })
  active.value = index
}
</script>
<template>
  <div
    class="monitor-gallery"
    :class="{ 'monitor-gallery--expanded': expanded }"
  >
    <template v-if="images.length">
      <button
        v-for="(url, index) in (expanded ? images : images.slice(0, 1))"
        :key="url"
        type="button"
        class="monitor-gallery-thumb"
        :aria-label="`查看${alt}，第${index + 1}张，共${images.length}张`"
        @click.stop="open(index, $event)"
      >
        <AuthenticatedCatalogImage
          :image-url="url"
          :fallback-url="index===0?fallbackUrl:undefined"
          :alt="`${alt} ${index + 1}`"
        />
        <span
          v-if="!expanded && images.length > 1"
          class="monitor-gallery-count"
        >{{ images.length }} 张</span>
      </button>
    </template>
    <span
      v-else
      class="monitor-gallery-empty"
    >暂无图片</span>
    <ImagePreviewDialog
      v-if="active !== null && images[active]"
      title="商品图片预览"
      :description="`${alt} · ${active + 1} / ${images.length}`"
      @close="active = null"
    >
      <AuthenticatedCatalogImage
        :key="images[active]!"
        variant="original"
        :image-url="images[active]"
        :fallback-url="active===0?fallbackUrl:undefined"
        :alt="`${alt} ${active + 1}`"
      />
      <template
        v-if="images.length > 1"
        #actions
      >
        <button
          type="button"
          :disabled="active === 0"
          @click="move(-1)"
        >
          上一张
        </button>
        <span aria-live="polite">{{ active + 1 }} / {{ images.length }}</span>
        <button
          type="button"
          :disabled="active === images.length - 1"
          @click="move(1)"
        >
          下一张
        </button>
      </template>
    </ImagePreviewDialog>
  </div>
</template>
<style scoped>
.monitor-gallery{min-width:0;max-width:100%}
.monitor-gallery-thumb{position:relative;display:inline-flex;align-items:center;justify-content:center;width:64px;height:72px;min-width:0!important;min-height:0!important;padding:0!important;border:1px solid var(--line)!important;border-radius:5px;background:white!important;cursor:zoom-in;overflow:hidden}
.monitor-gallery-thumb :deep(.catalog-image){width:100%;height:100%;object-fit:contain}
.monitor-gallery-count{position:absolute;bottom:0;right:0;padding:2px 6px;border-radius:4px 0 0 0;background:#edf4ff;color:#2864c5;font-size:12px;font-weight:600;pointer-events:none}
.monitor-gallery.pmd-image .monitor-gallery-thumb{width:112px;height:112px}
.monitor-gallery--expanded{display:flex;flex-wrap:wrap;gap:10px}
.monitor-gallery--expanded .monitor-gallery-thumb{width:112px;height:112px;flex:none}
.monitor-gallery-empty{color:var(--muted);font-size:12px}
.monitor-gallery-thumb:focus-visible{outline:2px solid var(--accent);outline-offset:2px}
</style>
