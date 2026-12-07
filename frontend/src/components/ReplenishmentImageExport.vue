<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AccessDialog from './AccessDialog.vue'
import { replenishmentApi, type ReplenishmentPlan } from '@/api/replenishment'
import { downloadPlanBlob, renderReplenishmentImage, replenishmentImagePages } from '@/ui/replenishmentImageExport'
const props = defineProps<{ id: string; needed?: boolean }>()
const emit = defineEmits<{ close: [] }>()
const plan = ref<ReplenishmentPlan>(), page = ref(0), loading = ref(false), downloading = ref(false), error = ref(''), warnings = ref<string[]>([]), previewUrl = ref(''), progress = ref('')
const pages = computed(() => plan.value ? replenishmentImagePages(plan.value, props.needed) : [])
let controller = new AbortController(), currentBlob: Blob | undefined
function clearPreview() { if (previewUrl.value) URL.revokeObjectURL(previewUrl.value); previewUrl.value = ''; currentBlob = undefined }
async function preview() {
  if (!plan.value || !pages.value[page.value]) return
  controller.abort(); controller = new AbortController(); loading.value = true; error.value = ''; warnings.value = []; clearPreview()
  try { const result = await renderReplenishmentImage(plan.value, pages.value[page.value]!, page.value + 1, pages.value.length, controller.signal); currentBlob = result.blob; previewUrl.value = URL.createObjectURL(result.blob); warnings.value = result.warnings }
  catch (e) { if (!controller.signal.aborted) error.value = e instanceof Error ? e.message : '图片生成失败' }
  finally { loading.value = false }
}
async function load() { loading.value = true; error.value = ''; try { plan.value = await replenishmentApi.imageData(props.id); await preview() } catch (e) { error.value = e instanceof Error ? e.message : '导出内容读取失败' } finally { loading.value = false } }
async function changePage(delta: number) { page.value += delta; await preview() }
async function download() {
  if (!plan.value || !currentBlob || downloading.value || loading.value) return
  const name = plan.value.details.name
  if (pages.value.length === 1) { downloadPlanBlob(currentBlob, `${name}.png`); return }
  downloading.value = true; error.value = ''; warnings.value = []; const failures: string[] = []
  try {
    const { default: JSZip } = await import('jszip'), zip = new JSZip()
    for (let i = 0; i < pages.value.length; i++) {
      progress.value = `正在生成 ${i + 1} / ${pages.value.length} 张`
      const result = await renderReplenishmentImage(plan.value, pages.value[i]!, i + 1, pages.value.length, controller.signal)
      zip.file(`${String(i + 1).padStart(2, '0')}.png`, result.blob); failures.push(...result.warnings)
    }
    warnings.value = [...new Set(failures)]
    downloadPlanBlob(await zip.generateAsync({ type: 'blob', compression: 'STORE' }), `${name}-图片.zip`)
    progress.value = '图片已生成，下载已开始'
  } catch (e) { error.value = e instanceof Error ? e.message : '导出失败，请重试' } finally { downloading.value = false }
}
onMounted(load)
onBeforeUnmount(() => { controller.abort(); clearPreview() })
</script>
<template>
  <AccessDialog
    title="导出备货图片"
    wide
    dialog-class="plan-image-export"
    :busy="downloading"
    @close="emit('close')"
  >
    <p class="plan-muted">
      每张最多 3 项商品；使用已保存的备货数量、箱数和备注。
    </p>
    <p
      v-if="error"
      class="plan-error"
      role="alert"
    >
      {{ error }} <button
        :disabled="loading || downloading"
        @click="load"
      >
        重试
      </button>
    </p>
    <p
      v-if="warnings.length"
      class="plan-notice"
      role="status"
    >
      {{ warnings.length }} 项商品图片加载失败，导出图已标注，可重试：{{ warnings.join('、') }} <button
        :disabled="loading || downloading"
        @click="preview"
      >
        重新加载图片
      </button>
    </p>
    <p
      v-if="loading"
      role="status"
    >
      正在生成预览…
    </p>
    <p
      v-else-if="plan && !pages.length"
      class="plan-empty"
    >
      当前范围没有可导出的商品。
    </p>
    <img
      v-if="previewUrl"
      :src="previewUrl"
      alt="备货计划导出图片预览"
      class="plan-export-preview"
    >
    <template #footer>
      <span
        class="plan-footnote"
        role="status"
      >{{ progress || `共 ${pages.length} 张` }}</span>
      <button
        v-if="pages.length > 1"
        :disabled="loading || downloading || page === 0"
        @click="changePage(-1)"
      >
        上一张
      </button>
      <span v-if="pages.length > 1">{{ page + 1 }} / {{ pages.length }}</span>
      <button
        v-if="pages.length > 1"
        :disabled="loading || downloading || page === pages.length - 1"
        @click="changePage(1)"
      >
        下一张
      </button>
      <button
        :disabled="downloading"
        @click="emit('close')"
      >
        关闭
      </button>
      <button
        class="ui-button-primary"
        :disabled="loading || downloading || !previewUrl"
        @click="download"
      >
        {{ downloading ? '导出中…' : pages.length > 1 ? '下载全部图片 ZIP' : '下载 PNG 图片' }}
      </button>
    </template>
  </AccessDialog>
</template>
<style scoped>
.plan-export-preview{display:block;max-width:100%;height:auto;margin:12px auto;border:1px solid #dce2eb}
</style>
