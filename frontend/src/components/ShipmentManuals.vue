<script setup lang="ts">
import { ref, watch } from 'vue'
import { catalogApi, type SkuDocument } from '@/api/catalog'
import type { ProductDetailDto } from '@/api/domain'
import ShipmentDocumentPreview from './ShipmentDocumentPreview.vue'
const props = defineProps<{ product: ProductDetailDto | undefined; variantId?: string | null | undefined }>()
const emit = defineEmits<{ state: [value: 'loading' | 'available' | 'empty' | 'error'] }>()
const files = ref<Array<{ variantId: string; sku: string; document: SkuDocument }>>([])
const error = ref(''); const loading = ref(false)
const preview = ref<SkuDocument>()
const previewLoader = ref<(signal: AbortSignal) => Promise<Blob>>()
watch(() => [props.product, props.variantId] as const, async ([product, variantId], _old, cleanup) => {
  preview.value = undefined; files.value = []; error.value = ''; loading.value = false
  emit('state', 'loading')
  if (!product || !variantId) { emit('state', 'empty'); return }
  let active = true; cleanup(() => { active = false }); loading.value = true
  try {
    const result = await Promise.all(product.variants.filter(v => v.id === variantId).map(async v => (await catalogApi.documents(product.id, v.id!, 'MANUAL')).map(document => ({ variantId: v.id!, sku: v.skuCode, document }))))
    if (active) { files.value = result.flat(); emit('state', files.value.length ? 'available' : 'empty') }
  } catch { if (active) { error.value = '说明书加载失败，请刷新重试。'; emit('state', 'error') } }
  finally { if (active) loading.value = false }
}, { immediate: true })
function open(file: typeof files.value[number]) {
  if (!props.product || preview.value) return
  const productId = props.product.id
  previewLoader.value = signal => catalogApi.documentBlob(productId, file.variantId, file.document.id, signal)
  preview.value = file.document
}
</script>
<template>
  <div class="shipment-files">
    <small v-if="loading">加载中…</small>
    <span
      v-else-if="!files.length && !error"
      class="muted"
    >未上传</span>
    <button
      v-for="file in files"
      :key="file.document.id"
      type="button"
      class="shipment-file-link"
      :title="file.document.fileName"
      @click="open(file)"
    >
      {{ file.document.fileName }}
    </button>
    <p
      v-if="error"
      class="shipment-file-error"
      role="alert"
    >
      {{ error }}
    </p>
    <ShipmentDocumentPreview
      v-if="preview && previewLoader"
      :file-name="preview.fileName"
      :load-blob="previewLoader"
      @close="preview = undefined"
    />
  </div>
</template>
