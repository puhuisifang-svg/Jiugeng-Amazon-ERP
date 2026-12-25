<script setup lang="ts">
import {computed,ref} from 'vue'
import {market,num,usd} from '@/api/market'
import {syncError,type OalurData} from '@/api/oalur'
import {session} from '@/state/session'
import {signals} from './research'
import '@/styles/oalurResearch.css'
const props=defineProps<{asin:string}>()
const rows=ref<(OalurData&{day:string})[]>([]),msg=ref(''),limits=ref({price:10,sales:20,rank:30}),busy=ref(false)
const alerts=computed(()=>signals(rows.value,limits.value.price,limits.value.sales,limits.value.rank))
const checked=ref('')
const fingerprint=computed(()=>JSON.stringify([rows.value.slice(0,2).map(r=>[r.day,r.price,r.sales30,r.bsr]),alerts.value]))
const can=computed(()=>session.canAccess(['selection.write','selection.read']))
async function toggle(e:Event){
 if(!(e.target as HTMLDetailsElement).open||busy.value)return
 busy.value=true;msg.value=''
 try{
  rows.value=await market.history(props.asin)
  if(can.value){
   const saved=(await market.mine<typeof limits.value&{checked?:string}>('ALERT')).find(x=>x.key===props.asin)?.data
   if(saved){limits.value={price:saved.price,sales:saved.sales,rank:saved.rank};checked.value=saved.checked||''}
  }
 }catch(err){msg.value=syncError(err)}finally{busy.value=false}
}
async function save(ack=false){
 try{
  if(Object.values(limits.value).some(v=>typeof v!=='number'||v<0))throw new Error('请填写有效的非负数值')
  const next=ack?fingerprint.value:checked.value
  await market.save('ALERT',props.asin,{...limits.value,checked:next});checked.value=next
  msg.value=ack?'本次变化已核对':'已保存，打开此页时按最近两个观测日比较'
 }catch(e){msg.value=syncError(e)}
}
</script>
<template>
  <details
    class="og-panel"
    @toggle="toggle"
  >
    <summary>鸥鹭历史与变化提醒 · 美国站</summary>
    <div class="og-line">
      <label
        v-for="(label,k) in {price:'价格',sales:'销量',rank:'大类 BSR'}"
        :key="k"
      >{{ label }} ± <input
        v-model="limits[k]"
        min="0"
        type="number"
        style="width:76px"
      > %</label>
      <button
        v-if="can"
        @click="save()"
      >
        保存我的阈值
      </button>
      <button
        v-if="can&&alerts.length"
        :disabled="checked===fingerprint"
        @click="save(true)"
      >
        {{ checked===fingerprint?'已核对':'标为已核对' }}
      </button>
      <small>0 表示关闭。仅本页提示，BSR 数字越小排名越靠前。</small>
    </div>
    <div
      class="og-band"
      :class="{'og-warn':alerts.length}"
    >
      {{ busy?'读取中…':alerts.join(' · ')||(rows.length<2?'至少需要两个不同观测日':'可比项未触发变化提醒') }} {{ msg }}
    </div>
    <div
      v-if="rows.length"
      class="og-scroll"
      style="max-height:240px"
    >
      <table>
        <thead><tr><th>美国站观测日</th><th>售价</th><th>近 30 天销量</th><th>大类 BSR</th><th>评分数</th><th>卖家数</th></tr></thead><tbody>
          <tr
            v-for="r in rows"
            :key="r.day"
          >
            <td>{{ r.day }}</td><td>{{ usd(r.price) }}</td><td>{{ num(r.sales30) }}</td><td>{{ num(r.bsr) }}</td><td>{{ num(r.ratingCount) }}</td><td>{{ num(r.sellerCount) }}</td>
          </tr>
        </tbody>
      </table>
    </div>
  </details>
</template>
