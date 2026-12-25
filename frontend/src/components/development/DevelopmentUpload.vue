<script setup lang="ts">
import {ref} from 'vue'
import {uploadDevelopmentFile,fileCategories,type Style} from '@/api/visualDevelopment'
import {vSingleSelect} from '@/directives/singleSelect'
const props=defineProps<{project:string;styles:Style[];disabled?:boolean;initialCategory?:string;initialStyle?:string}>(),emit=defineEmits<{changed:[];busy:[value:boolean]}>()
const category=ref(props.initialCategory||'PRODUCT'),styleId=ref(props.initialStyle||''),jobs=ref<{file:File;category:string;styleId:string;progress:number;error:string;done:boolean}[]>([]),busy=ref(false),error=ref('')
async function run(){if(busy.value)return;busy.value=true;emit('busy',true);try{for(const job of jobs.value.filter(j=>!j.done)){job.error='';try{await uploadDevelopmentFile(props.project,job.file,job.category,job.styleId,n=>job.progress=n);job.done=true;emit('changed')}catch(e){job.error=e instanceof Error?e.message:'上传失败'}}}finally{busy.value=false;emit('busy',false)}}
function add(files:File[]){if(busy.value||props.disabled)return;if(files.length>30){error.value='每批最多选择30个文件';return}error.value='';jobs.value=files.map(file=>({file,category:category.value,styleId:styleId.value,progress:0,error:'',done:false}));void run()}
function select(e:Event){const input=e.target as HTMLInputElement;add(Array.from(input.files??[]));input.value=''}
function paste(e:ClipboardEvent){const list=Array.from(e.clipboardData?.files??[]);if(list.length){e.preventDefault();add(list)}}
</script>
<template>
  <section
    class="dev-upload"
    tabindex="0"
    aria-label="上传开发图片与文件，可粘贴或拖放"
    @paste="paste"
    @dragover.prevent
    @drop.prevent="add(Array.from($event.dataTransfer?.files??[]))"
  >
    <div class="dev-upload-heading">
      <strong>上传图片与文件</strong><span>拖放到此处，或聚焦后粘贴图片</span>
    </div>
    <div class="dev-inline">
      <label>分类<select
        v-model="category"
        v-single-select
        :disabled="busy||disabled"
      ><option
        v-for="(label,key) in fileCategories"
        :key="key"
        :value="key"
      >{{ label }}</option></select></label><label>款式<select
        v-model="styleId"
        v-single-select
        :disabled="busy||disabled"
      ><option value="">通用资料</option><option
        v-for="s in styles"
        :key="s.id"
        :value="s.id"
      >{{ s.name }}</option></select></label><label class="dev-upload-button">＋ 选择图片 / 文件<input
        type="file"
        multiple
        :disabled="busy||disabled"
        accept=".jpg,.jpeg,.png,.webp,.mp4,.pdf,.psd,.psb,.ai,.eps,.svg,.dwg,.dxf,.step,.stp,.zip,.doc,.docx,.xls,.xlsx,.ppt,.pptx"
        @change="select"
      ></label>
    </div><p class="dev-muted">
      图片 ≤20MB · PDF ≤50MB · MP4 和源稿 ≤200MB；源稿需另传预览图。文件上传后立即保存。
    </p><p
      v-if="error"
      role="alert"
    >
      {{ error }}
    </p><div
      v-for="job in jobs"
      :key="job.file.name+job.file.lastModified"
      class="dev-upload-progress"
    >
      <span>{{ job.file.name }}</span><progress
        :value="job.progress"
        max="100"
      /><span>{{ job.done?'已上传':`${job.progress}%` }}</span><span
        v-if="job.error"
        role="alert"
      >{{ job.error }}</span>
    </div><button
      v-if="jobs.some(j=>j.error)"
      class="dev-secondary"
      :disabled="busy||disabled"
      @click="run"
    >
      继续上传失败文件
    </button>
  </section>
</template>
