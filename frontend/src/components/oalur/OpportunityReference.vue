<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {RouterLink} from 'vue-router'
import {market,receipt,usd,type Answer} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import AuthenticatedCatalogImage from '../AuthenticatedCatalogImage.vue'
import {checkReference} from './research'
const props=defineProps<{term:string;current:string;busy:boolean}>()
const emit=defineEmits<{link:[product:OalurData|undefined,confirmed:boolean,notice:string]}>()
const search=ref(''),filter=ref(''),rows=ref<OalurData[]>([]),page=ref(0),more=ref(false)
const loading=ref(false),error=ref(''),candidate=ref<Answer>()
const asin=computed(()=>search.value.trim().toUpperCase())
const locked=computed(()=>props.busy||loading.value)
async function lookup(n=0){
 if(locked.value)return
 const text=n===0?search.value.trim():filter.value
 if(/^[A-Z0-9]{10}$/i.test(text))return select(text.toUpperCase())
 loading.value=true;error.value=''
 try{
  const response=await market.library(text,n)
  rows.value=response.rows;more.value=response.more;page.value=n;filter.value=text
 }catch(e){error.value=syncError(e)}finally{loading.value=false}
}
async function select(id:string){
 if(locked.value)return
 loading.value=true;error.value=''
 try{
  const response=await market.query({module:'opportunity',kind:'MARKET',asin:id},true)
  if(!response.product){error.value='本地没有商品资料，可到搜产品按 ASIN 查询。'+receipt(response);return}
  if(props.term&&checkReference(props.term,response.product.title))candidate.value=response
  else emit('link',response.product,false,receipt(response))
 }catch(e){error.value=syncError(e)}finally{loading.value=false}
}
onMounted(()=>lookup())
</script>
<template>
  <template v-if="candidate?.product">
    <strong>{{ candidate.product.title||'商品缺少标题' }}</strong>
    <div>{{ candidate.product.asin }} · {{ usd(candidate.product.price) }}</div>
    <div class="op-surface warn">
      商品和当前关键词匹配度较低，请先核对用途。更换后重新带入此商品的试算。
    </div>
    <div class="op-row spread">
      <button
        :disabled="locked"
        @click="candidate=undefined"
      >
        重新选择
      </button>
      <button
        class="op-primary"
        :disabled="locked"
        @click="emit('link',candidate.product,true,receipt(candidate))"
      >
        已核对为同类，确认关联
      </button>
    </div>
  </template>
  <template v-else>
    <form
      class="op-row"
      @submit.prevent="lookup()"
    >
      <label class="op-row fill">本地商品<input
        v-model="search"
        class="fill"
        type="search"
        maxlength="120"
        placeholder="输入 ASIN 或商品名"
        :disabled="locked"
      ></label>
      <button
        type="submit"
        class="op-soft"
        :disabled="locked"
      >
        {{ /^[A-Z0-9]{10}$/.test(asin)?'关联本地商品':'查找' }}
      </button>
    </form>
    <div class="op-row spread">
      <RouterLink :to="{path:'/selection/search',query:/^[A-Z0-9]{10}$/.test(asin)?{asin}:{term:search.trim()||term}}">
        搜相关产品 →
      </RouterLink>
      <button
        v-if="current"
        class="op-plain warn"
        :disabled="locked"
        @click="emit('link',undefined,false,'已解除关联')"
      >
        解除关联 · {{ current }}
      </button>
    </div>
    <p
      v-if="error"
      class="warn"
      role="alert"
    >
      {{ error }}
    </p>
    <p
      v-if="loading"
      role="status"
    >
      正在读取本地资料…
    </p>
    <p v-else-if="!rows.length">
      未找到匹配的本地商品
    </p>
    <div class="op-grid">
      <article
        v-for="p in rows"
        :key="p.asin"
        class="op-stack op-box"
      >
        <AuthenticatedCatalogImage
          :image-url="p.imageUrl"
          :alt="p.asin"
        />
        <b>{{ p.title||'缺少商品标题，请核对用途' }}</b>
        <small>{{ p.asin }} · 售价 {{ usd(p.price) }} · FBA {{ usd(p.fbaFee) }}</small>
        <button
          :disabled="locked"
          :class="{'op-soft':current===p.asin}"
          @click="select(p.asin)"
        >
          {{ current===p.asin?'重新关联当前款':'用作参考' }}
        </button>
      </article>
    </div>
    <div
      v-if="more||page"
      class="op-row spread"
    >
      <button
        :disabled="locked||!page"
        @click="lookup(page-1)"
      >
        上一页
      </button>
      第 {{ page+1 }} 页
      <button
        :disabled="locked||!more"
        @click="lookup(page+1)"
      >
        下一页
      </button>
    </div>
  </template>
</template>
