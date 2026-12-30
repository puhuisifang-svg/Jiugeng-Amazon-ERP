<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {market} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import AuthenticatedCatalogImage from '../AuthenticatedCatalogImage.vue'
import Icon from '../WatchScanIcon.vue'
import {splitAsins} from './useMarketWords'

const props=defineProps<{single:boolean;busy:boolean;back:boolean}>()
const ids=defineModel<string>({required:true})
const emit=defineEmits<{close:[];local:[]}>()
const selected=computed(()=>splitAsins(ids.value))
const cards=ref<OalurData[]>([]),page=ref(0),more=ref(false),loading=ref(false),failure=ref('')
const search=ref(''),filter=ref('')
async function lookup(index=0){
 if(loading.value)return
 const q=index===0?search.value.trim():filter.value
 loading.value=true;failure.value=''
 try{
  const response=await market.library(q,index)
  cards.value=response.rows;more.value=response.more;page.value=index;filter.value=q
 }catch(e){failure.value=syncError(e)}finally{loading.value=false}
}
function toggle(a:string){
 const rows=selected.value
 if(rows.includes(a))ids.value=rows.filter(x=>x!==a).join(', ')
 else ids.value=props.single?a:[...rows,a].join(', ')
}
onMounted(()=>lookup())
</script>
<template>
  <div class="pad stack">
    <div class="line">
      <h3>{{ single?'选择单款商品':'对比竞品' }}</h3>
      <small>{{ single?'1 款':'最多 6 款 · 支持批量粘贴' }}</small>
      <button
        v-if="back"
        class="out end"
        :disabled="busy"
        @click="emit('close')"
      >
        <Icon name="back" />返回
      </button>
    </div>
    <textarea
      v-model="ids"
      class="word-input"
      :disabled="busy"
      rows="2"
      aria-label="输入 ASIN"
      :placeholder="single?'输入一个 ASIN':'粘贴 ASIN，多个用逗号、空格或换行分隔'"
      @keydown.ctrl.enter.prevent="emit('local')"
      @keydown.meta.enter.prevent="emit('local')"
    />
    <div class="line">
      <b>本地商品</b><small>已选 {{ selected.length }} 款</small>
      <button
        class="link"
        :disabled="busy||!selected.length"
        @click="ids=''"
      >
        清空选择
      </button>
      <form
        class="end line"
        @submit.prevent="lookup()"
      >
        <input
          v-model="search"
          type="search"
          aria-label="查找本地商品"
          maxlength="120"
          placeholder="输入 ASIN 或商品名"
          :disabled="loading"
        >
        <button
          class="out"
          :disabled="loading"
        >
          <Icon name="search" />查找
        </button>
      </form>
    </div>
    <div
      v-if="failure"
      class="fail"
      role="alert"
    >
      {{ failure }}
    </div>
    <small v-else-if="loading">正在读取本地商品…</small>
    <small v-else-if="!cards.length">本地暂无匹配商品，可直接输入 ASIN。</small>
    <div
      v-else
      class="miniGrid"
    >
      <button
        v-for="p in cards"
        :key="p.asin"
        class="choice"
        :aria-pressed="selected.includes(p.asin)"
        :disabled="busy||(!single&&selected.length>=6&&!selected.includes(p.asin))"
        @click="toggle(p.asin)"
      >
        <AuthenticatedCatalogImage
          :image-url="p.imageUrl"
          :alt="p.asin"
        />
        <span class="grow"><b
          :title="p.title"
          class="cut"
        >{{ p.title||p.brand||'暂无标题' }}</b><small>{{ p.asin }}</small></span>
        <Icon
          v-if="selected.includes(p.asin)"
          name="check"
        />
      </button>
    </div>
    <div class="line picker-foot">
      <div
        v-if="more||page"
        class="line compact"
      >
        <button
          :disabled="!page||loading"
          @click="lookup(page-1)"
        >
          上一页
        </button>
        {{ page+1 }}
        <button
          :disabled="!more||loading"
          @click="lookup(page+1)"
        >
          下一页
        </button>
      </div>
      <small v-else>仅查本地不消耗鸥鹭额度</small>
      <div class="end line compact">
        <slot />
      </div>
    </div>
  </div>
</template>
