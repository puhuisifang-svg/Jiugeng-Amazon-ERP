<script setup lang="ts">
import {computed,nextTick,onBeforeUnmount,ref,watch} from 'vue'
import DeskIcon from '@/components/development/DeskIcon.vue'

const props=defineProps<{
  title:string;value:string;origin:string;editable?:boolean;disabled?:boolean
  placeholder?:string;limit?:number
}>()
const emit=defineEmits<{change:[text:string]}>()
const open=ref(false),editing=ref(false),clipped=ref(false)
const preview=ref<HTMLElement>(),input=ref<HTMLTextAreaElement>()
const editor=computed(()=>props.editable&&(editing.value||!props.value))
const paragraphs=computed(()=>props.value.trim().split(/\r?\n\s*\r?\n/).filter(Boolean))
let observer:ResizeObserver|undefined
function measure(){
  if(preview.value&&!open.value)clipped.value=preview.value.scrollHeight>preview.value.clientHeight+1
}
watch(preview,el=>{
  observer?.disconnect()
  if(el&&typeof ResizeObserver!=='undefined'){
    observer=new ResizeObserver(measure)
    observer.observe(el)
  }
  measure()
},{flush:'post'})
watch(()=>props.value,()=>{open.value=false;measure()},{flush:'post'})
onBeforeUnmount(()=>observer?.disconnect())
async function edit(){
  editing.value=!editing.value
  await nextTick()
  if(editing.value)input.value?.focus()
}
</script>

<template>
  <section class="candidate-note">
    <div class="note-head">
      <h4>{{ title }}</h4>
      <span
        v-if="origin"
        class="note-origin"
        :class="{adjusted:origin!=='AI 建议'}"
      >
        <DeskIcon
          name="codex"
          :size="13"
        />{{ origin }}
      </span>
      <div class="note-commands">
        <button
          v-if="!editor&&(clipped||open||paragraphs.length>1)"
          type="button"
          :aria-expanded="open"
          @click="open=!open"
        >
          {{ open?'收起':'展开全文' }}
        </button>
        <button
          v-if="editable&&(!editor||editing&&value)"
          type="button"
          :disabled="disabled"
          :aria-label="(editing?'预览':'编辑')+title"
          @click="edit"
        >
          {{ editing?'预览':'编辑' }}
        </button>
        <slot />
      </div>
    </div>
    <textarea
      v-if="editor"
      ref="input"
      :value="value"
      :aria-label="title"
      :placeholder="placeholder"
      :maxlength="limit"
      :readonly="!editable"
      :disabled="disabled"
      rows="2"
      @input="editing=true;emit('change',($event.target as HTMLTextAreaElement).value)"
    />
    <div
      v-else
      ref="preview"
      class="note-copy"
      :class="{abridged:!open,empty:!value}"
    >
      <template v-if="paragraphs.length">
        <div
          v-for="(line,i) in open?paragraphs:paragraphs.slice(0,1)"
          :key="i"
        >
          {{ line }}
        </div>
      </template>
      <template v-else>
        {{ placeholder||'暂未填写' }}
      </template>
    </div>
  </section>
</template>

<style scoped>
.candidate-note { min-width:0; overflow-wrap:anywhere; color:#243955 }
.note-head,.note-origin,.note-commands { display:flex; align-items:center; flex-wrap:wrap; gap:8px }
.note-head { min-height:26px; margin-bottom:4px }
.note-head h4 { font-size:14px; color:#182d47; font-weight:660; margin:0 }
.note-origin { gap:4px; background:#f0efff; color:#5940ac; border-radius:6px; padding:2px 7px; font-size:12px; font-weight:550; line-height:18px }
.note-origin.adjusted { color:#36547d; background:#eaf1f9 }
.note-copy>div+div { margin-top:8px }
.note-commands { margin-left:auto; gap:4px }
.candidate-note .note-commands button { cursor:pointer; border:0; font:inherit; font-size:12px; font-weight:550; line-height:20px; min-height:26px; padding:3px 6px; background:none; color:#245dc2; border-radius:5px }
.candidate-note .note-commands button:hover { background:#edf4ff }
.note-copy { white-space:pre-line; font-size:14px; line-height:1.75; color:#354c67 }
.note-copy.empty { font-size:13px; color:#62768e }
.abridged { display:-webkit-box; -webkit-line-clamp:3; -webkit-box-orient:vertical; overflow:hidden }
.candidate-note textarea { box-sizing:border-box; width:100%; field-sizing:content; font:inherit; font-size:14px; line-height:1.7; padding:9px 12px; color:#1c3450; background:#fafcff; border:1px solid #d8e1ee; border-radius:8px; overflow-wrap:anywhere; resize:vertical; scroll-margin-bottom:76px }
.candidate-note textarea:focus { outline:2px solid #2463bc2e; border-color:#4177c9 }
</style>
