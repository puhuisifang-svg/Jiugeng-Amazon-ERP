<script setup lang="ts">
import {computed,ref} from 'vue'
import AssetArtwork from './AssetArtwork.vue'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import '@/styles/assetVault.css'
import type {ProductDetailDto} from '@/api/domain'
import {uploadLibrary,type LibraryFile} from '@/api/productLibrary'
import AccessDialog from '@/components/AccessDialog.vue'
import {vSingleSelect} from '@/directives/singleSelect'
const dialog=ref<InstanceType<typeof AccessDialog>>()
const props=defineProps<{product:ProductDetailDto;sku:string;mode:'ADD'|'REVISE'|'SCOPE';file?:LibraryFile|undefined;production:boolean;save:(action:string,data:object)=>Promise<boolean>}>()
const emit=defineEmits<{close:[]}>()
const busy=ref(false),error=ref(''),notice=ref(''),selected=ref([...(props.file?.skus||[props.sku])]),kind=ref(props.file?.kind||(props.production?'设计图':'产品图')),note=ref(''),uploads=ref<File[]>([]),uploaded=new Map<File,string>()
const titles={ADD:'补充产品资料',REVISE:'更新生产资料',SCOPE:'调整适用款式'}
const changing=computed(()=>props.mode==='REVISE')
const options={own:'仅当前 SKU',few:'指定多个款式',all:'全部款式'}
const initialScope=props.file?.all?'all':selected.value.length===1?'own':'few'
const modeScope=ref<keyof typeof options>(initialScope)
const all=computed(()=>modeScope.value==='all')
const assigned=computed(()=>modeScope.value==='own'?[props.sku]:modeScope.value==='all'?[props.sku]:selected.value)
const visible=computed(()=>props.product.variants.filter(v=>all.value||assigned.value.includes(v.id||'')))
const dirty=computed(()=>!!uploads.value.length||!!note.value||initialScope!==modeScope.value||JSON.stringify(selected.value)!==JSON.stringify(props.file?.skus||[props.sku]))
const valid=computed(()=>assigned.value.length>0&&assigned.value.length<=200&&(props.mode==='SCOPE'||uploads.value.length>0)&&(!changing.value||!!note.value.trim()))
function choose(event:Event){uploads.value=Array.from((event.target as HTMLInputElement).files||[]);uploaded.clear();error.value=''}
async function submit(){
 if(!valid.value||busy.value)return
 busy.value=true;error.value=''
 try{
  const scope={skus:[...assigned.value],all:all.value}
  if(props.mode==='SCOPE'){
   if(!await props.save('SCOPE',{...scope,id:props.file?.id}))throw new Error('调整未完成，请核对适用款式及现有主图、上架引用。')
  }else{
   for(const f of [...uploads.value]){
    notice.value='正在保存 '+f.name
    if(!uploaded.has(f))uploaded.set(f,await uploadLibrary(props.product.id,f))
    if(!await props.save('ADD',{id:uploaded.get(f),...scope,kind:kind.value,...(changing.value?{previous:props.file?.id,note:note.value.trim()}:{})}))throw new Error('资料未加入，请刷新检查当前版本或权限。已成功的文件会保留。')
    uploads.value=uploads.value.filter(item=>item!==f)
   }
  }
  emit('close')
 }catch(e){error.value=e instanceof Error?e.message:'保存失败，请重试'}finally{busy.value=false;notice.value=''}
}
</script>
<template>
  <AccessDialog
    ref="dialog"
    :title="titles[mode]"
    :busy="busy"
    :dirty="dirty"
    :wide="mode==='SCOPE'"
    @close="emit('close')"
  >
    <div class="jg-vault">
      <fieldset
        class="col"
        :disabled="busy"
      >
        <div
          v-if="file"
          class="between"
        >
          <h3>{{ file.name }} · V{{ file.version+(changing?1:0) }}</h3>
          <span
            class="pill"
            :class="changing?'warn':'info'"
          >{{ changing?'新版本草稿':file.kind }}</span>
        </div>
        <label
          v-if="mode==='ADD'"
          class="field"
        ><span>资料类型</span>
          <select
            v-model="kind"
            v-single-select
          >
            <option
              v-for="k in ['产品图','场景图','尺寸图','实拍','设计图','工艺说明','包装资料','说明书','源稿','上架视频','交接附件']"
              :key="k"
            >{{ k }}</option>
          </select>
        </label>
        <template v-if="mode!=='SCOPE'">
          <label class="field lib-drop">
            <strong>{{ changing?'选择新版文件':'选择文件，可多选' }}</strong>
            <input
              type="file"
              :multiple="!changing"
              accept=".jpg,.jpeg,.png,.webp,.pdf,.mp4,.psd,.psb,.ai,.eps,.svg,.dwg,.dxf,.step,.stp,.zip,.doc,.docx,.xls,.xlsx,.ppt,.pptx"
              @change="choose"
            >
            <small>图片不超过 20 MB，PDF 不超过 50 MB，MP4 和其他资料不超过 200 MB。</small>
          </label>
          <div
            v-if="uploads.length"
            class="col tight"
          >
            <small
              v-for="(item,i) in uploads"
              :key="i"
            >{{ item.name }}</small>
          </div>
        </template>
        <label
          v-if="changing"
          class="field"
        ><span>本次改动</span><textarea
          v-model="note"
          rows="3"
          maxlength="1000"
          placeholder="说明新版与当前生产版的差异及影响"
        /></label>
        <div class="between">
          <h3>{{ changing?'影响款式':'适用款式' }}</h3><small>共 {{ visible.length }} 个 SKU{{ all?' · 含以后新增款式':'' }}</small>
        </div>
        <div
          v-if="!changing"
          class="options"
        >
          <button
            v-for="(title,key) in options"
            :key="key"
            :aria-pressed="modeScope===key"
            @click="modeScope=key"
          >
            {{ title }}
          </button>
        </div>
        <div :class="mode==='SCOPE'?'twocol':'col'">
          <div
            v-if="mode==='SCOPE'&&file"
            class="art full"
          >
            <AssetArtwork
              :product="product.id"
              :asset="file"
            />
          </div>
          <div class="col tight">
            <div
              v-if="!changing&&modeScope==='few'"
              class="variant-choices"
            >
              <label
                v-for="s in product.variants"
                :key="s.id"
                class="check"
              >
                <input
                  v-model="selected"
                  type="checkbox"
                  :disabled="!s.id"
                  :value="s.id"
                >
                <span
                  v-if="s.imageAssetId||s.imageUrl"
                  class="thumb"
                ><AuthenticatedCatalogImage
                  :image-id="s.imageAssetId"
                  :image-url="s.imageUrl"
                  :alt="s.variantName"
                /></span>
                <span>{{ s.variantName }} · {{ s.skuCode }}</span>
              </label>
            </div>
            <div
              v-else
              class="row"
            >
              <span
                v-for="s in visible"
                :key="s.id"
                class="pill info"
              >{{ s.variantName }} · {{ s.skuCode }}</span>
            </div>
            <small v-if="mode==='SCOPE'">同一份资料可以供多款使用。调整适用范围不会替换其他款式的主图。</small>
          </div>
        </div>
        <p
          v-if="mode==='SCOPE'&&file"
          class="notice"
        >
          原适用范围 {{ file.all?'父体通用':product.variants.filter(s=>file?.skus.includes(s.id||'')).map(s=>s.skuCode).join('、') }}
        </p>
        <p
          v-if="changing"
          class="note info"
        >
          保存草稿后，当前 V{{ file?.version }} 仍可使用。启用新版后，已下发的打样单和交接记录保持原版本。
        </p>
        <p
          v-if="assigned.length>200"
          class="note warn"
        >
          一次最多指定 200 个款式。
        </p>
        <p
          v-if="error"
          role="alert"
          class="note danger"
        >
          {{ error }}
        </p><p
          v-if="notice"
          role="status"
        >
          {{ notice }}
        </p>
      </fieldset>
    </div>
    <template #footer>
      <div class="jg-vault panel-foot">
        <button
          class="btnx"
          :disabled="busy"
          @click="dialog?.requestClose()"
        >
          取消
        </button>
        <button
          class="pri"
          :disabled="busy||!valid"
          @click="submit"
        >
          {{ busy?'正在保存…':changing?'保存新版草稿':mode==='SCOPE'?'保存适用范围':'确认保存' }}
        </button>
      </div>
    </template>
  </AccessDialog>
</template>
<style scoped>
.lib-drop{border:1px dashed #b6b2e9;border-radius:8px;background:#f7f7ff;padding:16px}
.jg-vault .variant-choices .thumb{width:34px;height:34px}
</style>
