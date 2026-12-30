<script setup lang="ts">
import {computed} from 'vue'
import {receipt} from '@/api/market'
import Icon from '../WatchScanIcon.vue'
import {splitAsins,type MarketWordsSource} from './useMarketWords'
const props=defineProps<{request:NonNullable<MarketWordsSource['preview']['value']>;busy:boolean;can:boolean}>()
defineEmits<{confirm:[];cancel:[]}>()
const stats=computed(()=>{
 const {answer,checks,search}=props.request
 const exact=search.kind.startsWith('EXACT')
 const total=search.asin?splitAsins(search.asin).length:search.term.split(',').length
 const missing=checks.filter(a=>a.state==='MISS'||a.state==='STALE').length
 const estimate=exact?answer.note?.match(/待补查\s*(\d+)\s*词（预计\s*(\d+)\s*次/):null
 const need=estimate?Number(estimate[1]):exact&&missing?total:missing
 const calls=estimate?Number(estimate[2]):exact?Math.ceil(need/100):need
 return {total,need,calls}
})
</script>
<template>
  <div class="pad stack">
    <div class="line">
      <h3>确认按需查询</h3><small>美国站 · {{ request.search.kind==='REVERSE'?'反查流量词':request.search.kind==='DISTRIBUTION'?'流量分布':request.search.kind==='FREQUENCY'?'词频':request.search.period||'上一个完整周期' }}{{ ['MONTH','WEEK'].includes(request.search.kind)?' · 第 '+request.page+' 页':'' }}</small>
      <button
        class="out end"
        :disabled="busy"
        @click="$emit('cancel')"
      >
        <Icon name="back" />返回
      </button>
    </div>
    <div class="metrics well">
      <div><small>查询{{ request.search.asin?'商品':'关键词' }}</small><strong>{{ stats.total }}</strong></div>
      <div><small>本地可复用</small><strong>{{ stats.total-stats.need }}</strong></div>
      <div><small>待补查</small><strong>{{ stats.need }}</strong></div>
      <div><small>预计新增请求</small><strong class="blue">{{ stats.calls }} 次</strong></div>
    </div>
    <div class="well">
      <div class="terms-preview">
        {{ request.search.asin||request.search.term }}
      </div>
      <small
        v-for="(check,k) in request.checks"
        :key="k"
        class="receipt"
      >{{ request.search.asin?splitAsins(request.search.asin)[k]+' · ':'' }}{{ receipt(check) }}</small>
    </div>
    <div class="line">
      <small>优先复用有效资料，实际调用以确认时的时效和鸥鹭计费为准。</small>
      <button
        class="out end"
        :disabled="busy"
        @click="$emit('cancel')"
      >
        取消
      </button>
      <button
        v-if="can"
        class="main"
        :disabled="busy"
        @click="$emit('confirm')"
      >
        {{ stats.calls?'确认按需查询':request.search.kind.startsWith('EXACT')?'复用并保存查询组':'复用本地结果' }}
      </button>
    </div>
  </div>
</template>
