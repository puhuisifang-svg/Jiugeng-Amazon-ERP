<script setup lang="ts">
import {computed} from 'vue'
import type {DevFile} from '@/api/visualDevelopment'
import DevelopmentImage from './DevelopmentImage.vue'
const props=defineProps<{project:string;files:DevFile[];modelValue:string[];images?:boolean;label:string}>(),emit=defineEmits<{'update:modelValue':[ids:string[]]}>()
const options=computed(()=>props.files.filter(f=>!props.images||f.mediaType.startsWith('image/')))
function choose(id:string){emit('update:modelValue',props.modelValue.includes(id)?props.modelValue.filter(v=>v!==id):[...props.modelValue,id])}
</script>
<template>
  <fieldset class="dev-file-picker">
    <legend>{{ label }}</legend><p
      v-if="!options.length"
      class="dev-muted"
    >
      先在产品资料上传{{ images?'图片':'文件' }}，再回到这里选择。
    </p><label
      v-for="file in options"
      :key="file.id"
      :class="{'is-selected':modelValue.includes(file.id)}"
    ><input
      type="checkbox"
      :checked="modelValue.includes(file.id)"
      @change="choose(file.id)"
    ><DevelopmentImage
      v-if="file.mediaType.startsWith('image/')"
      :project="project"
      :file="file.id"
      :alt="file.name"
    /><span
      v-else
      class="dev-file-icon"
    >源稿</span><span>{{ file.name }}</span></label>
  </fieldset>
</template>
