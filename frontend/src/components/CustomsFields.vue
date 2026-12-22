<script setup lang="ts">
import { computed,ref,watch,watchEffect,onBeforeUnmount } from 'vue'
import { profileFields, hsSchemaApi, applyHsSchema, profileElements, type CustomsProfile } from '@/api/customs'
const emit=defineEmits<{ 'hs-input': [code: string] }>()
const model=defineModel<CustomsProfile>({required:true})
const props=defineProps<{disabled?:boolean}>()
const fields=computed(()=>model.value.elementFields||Object.values(profileElements(model.value)).some(Boolean)?profileFields(model.value):[])
const hsInput=ref<HTMLInputElement>()
const loading=ref(false),lookupError=ref(''),source=ref(''),stale=ref(false)
let seq=0,timer:ReturnType<typeof setTimeout>|undefined
async function lookup(){
 const code=model.value.chinaCode??'',current=++seq
 if(!/^[0-9]{10}$/.test(code)||props.disabled)return
 loading.value=true;lookupError.value=''
 try{const schema=await hsSchemaApi.get(code);if(current!==seq||model.value.chinaCode!==code)return;model.value=applyHsSchema(model.value,schema);source.value=schema.sourceUrl;stale.value=schema.stale}
 catch(e){if(current===seq)lookupError.value=e instanceof Error?e.message:'查询失败，请重试'}finally{if(current===seq)loading.value=false}
}
watch(()=>model.value.chinaCode,(code)=>{
 ++seq;clearTimeout(timer);loading.value=false;lookupError.value='';source.value='';stale.value=false
 if(props.disabled||model.value.schemaCode===code&&model.value.elementFields?.length)return
 if(/^[0-9]{10}$/.test(code??'')){loading.value=true;timer=setTimeout(()=>void lookup(),350)}
},{immediate:true})
onBeforeUnmount(()=>{++seq;clearTimeout(timer)})
const mismatch=computed(()=>!!model.value.elementFields&&model.value.schemaCode!==model.value.chinaCode)
watchEffect(()=>{hsInput.value?.setCustomValidity(loading.value?'正在查询HS申报要素，请稍候':lookupError.value|| (mismatch.value?'请先完成HS申报要素查询':''))})
const elements=computed(()=>profileElements(model.value))
function update(key:string,value:string){model.value={...model.value,elements:{...elements.value,[key]:value}}}
function hsInputChanged(event: Event){enableStructured();emit('hs-input',(event.target as HTMLInputElement).value)}
function enableStructured(){if(!model.value.elements)model.value={...model.value,elements:elements.value}}
</script>
<template>
  <fieldset
    class="customs-fields operation-form form-wide"
    :class="{ 'customs-customer': !!$slots.toolbar }"
    :disabled="disabled"
  >
    <legend v-if="!$slots.toolbar">
      出口美国 · 申报要素
    </legend>
    <div
      v-if="$slots.toolbar"
      class="form-wide customs-header"
    >
      <strong>出口美国 · 申报要素</strong>
      <slot name="toolbar" />
    </div>
    <p
      v-else
      class="form-wide customs-help"
    >
      选择此客户商品制作报关单时，自动带入以下资料；单据内修改不覆盖客户商品档案。
    </p>
    <label>{{ $slots.toolbar ? 'HS 编码' : 'HS' }}<input
      ref="hsInput"
      v-model="model.chinaCode"
      inputmode="numeric"
      pattern="[0-9]{10}"
      maxlength="10"
      :placeholder="$slots.toolbar ? '输入 10 位编码' : '填写已确认的10位HS编码'"
      :required="model.state==='REVIEWED'"
      :aria-invalid="mismatch||undefined"
      @input="hsInputChanged"
    ></label>
    <label>品名<input
      v-model="model.nameZh"
      :placeholder="$slots.toolbar ? '填写申报品名' : undefined"
      maxlength="200"
      :required="model.state==='REVIEWED'"
      @input="enableStructured"
    ></label>
    <label v-if="$slots.toolbar">计量单位<input
      v-model="model.measurementUnit"
      maxlength="100"
      placeholder="随 HS 带出，可修改"
    ></label>
    <div
      v-if="!$slots.toolbar || loading || lookupError || source || !model.chinaCode || mismatch"
      class="form-wide customs-help"
      role="status"
    >
      <span v-if="loading">正在查询 HS 申报要素…</span>
      <span
        v-else-if="lookupError"
        class="error"
      >{{ lookupError }} <button
        type="button"
        class="text-action"
        @click="lookup"
      >重试</button></span>
      <span v-else-if="source"><a
        :href="source"
        target="_blank"
        rel="noopener noreferrer"
      >HS 字段来源</a>{{ stale?' · 当前使用已缓存资料，来源暂时无法刷新':'' }}</span>
      <span v-else-if="!model.chinaCode">{{ $slots.toolbar ? '选择已有资料或手动输入 HS 编码后，将自动显示对应要素和计量单位。' : '输入 10 位 HS 编码，自动带出对应字段和计量单位。' }}</span>
      <span v-if="mismatch && !loading"> HS 已变化，查询成功后才能保存新字段。</span>
    </div>
    <div
      v-if="$slots.toolbar && fields.length"
      class="form-wide customs-detail-title"
    >
      申报明细
    </div>
    <label
      v-for="[key,label] in fields"
      :key="key"
      :class="{'form-wide':key==='other'}"
    >{{ label }}<textarea
      v-if="key==='other'"
      :value="elements[key]??''"
      maxlength="8000"
      rows="3"
      @input="update(key,($event.target as HTMLTextAreaElement).value)"
    /><input
      v-else
      :value="elements[key]??''"
      maxlength="1000"
      @input="update(key,($event.target as HTMLInputElement).value)"
    ></label>
    <label v-if="!$slots.toolbar">计量单位<input
      v-model="model.measurementUnit"
      maxlength="100"
      placeholder="随 HS 带出，可核对修改"
    ></label>
    <p
      v-if="$slots.toolbar"
      class="form-wide customs-note"
    >
      仅对当前客户的这件商品生效。制作报关单时会自动带入，单据内的修改不影响商品档案。
    </p>
  </fieldset>
</template>
<style scoped>
.customs-fields{min-width:0;border:1px solid var(--line);border-radius:6px;padding:12px;display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px 16px}.customs-help{color:var(--muted);font-size:12px;margin:0;line-height:1.6}.customs-fields legend{font-size:13px;font-weight:600}.customs-fields label{font-size:13px;min-width:0}.customs-fields textarea{min-height:72px}.customs-fields .form-wide{grid-column:1/-1}@media(max-width:600px){.customs-fields{grid-template-columns:1fr}}
#app .customs-fields.customs-customer {
  display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:12px 16px; align-items:end;
  padding:0; border:0; margin:0; min-width:0;
}
.customs-header { display:flex; flex-wrap:wrap; gap:8px 10px; align-items:center; justify-content:space-between; }
.customs-header strong, .customs-detail-title { font-size:14px; font-weight:600; color:#223954; }
.customs-detail-title { border-top:1px solid #e4ebf3; padding-top:14px; margin-top:2px; }
#app .customs-customer label { display:grid; gap:6px; color:#53677f; min-width:0; line-height:1.5; font-size:13px; }
#app .customs-customer label :is(input,textarea) { width:100%; min-width:0; font-size:13px; padding:7px 10px; font-weight:400; color:#1c2e45; }
#app .customs-customer label input { height:36px; min-height:36px; }
.customs-customer .customs-help { margin-top:-4px; font-size:12px; color:#607994; }
.customs-customer .customs-help a { color:#2864b8; }
.customs-note { font-size:12px; line-height:1.6; margin:0; color:#6a7e94; }
@container (max-width:660px) {
  #app .customs-fields.customs-customer { grid-template-columns:repeat(2,minmax(0,1fr)); gap:10px 12px; }
}
@container (max-width:460px) {
  #app .customs-fields.customs-customer { grid-template-columns:1fr; }
}
</style>
