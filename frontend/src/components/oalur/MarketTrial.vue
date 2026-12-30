<script setup lang="ts">
import {computed} from 'vue'
import {fields,calculate,type Cost} from './research'
import {num,usd} from '@/api/market'
const props=defineProps<{modelValue:Cost;grouped?:boolean;review?:boolean}>()
type Group={name:string;keys:(keyof Cost)[]}
const groups:Group[]=[
 {name:'销售目标',keys:['price','volume','target','fx']},
 {name:'采购与运输',keys:['purchase','pack','freight']},
 {name:'平台费用',keys:['fba','commission','other']},
 {name:'推广与投入',keys:['ad','loss','invest']},
]
const sections=computed<Group[]>(()=>props.review?[
 {name:'采购与物流',keys:['price','fba','commission','purchase','pack','freight']},
 {name:'费用与目标',keys:['fx','other','ad','loss','volume','invest','target']},
]:props.grouped?groups:[{name:'',keys:Object.keys(fields) as (keyof Cost)[]}])
const filled=computed(()=>Object.keys(fields).filter(key=>typeof props.modelValue[key as keyof Cost]==='number').length)
const emit=defineEmits<{ 'update:modelValue':[value:Cost] }>()
const d=computed(()=>calculate(props.modelValue))
function change(k:keyof Cost,e:Event){
 const el=e.target as HTMLInputElement
 emit('update:modelValue',{...props.modelValue,[k]:el.value===''?'':el.valueAsNumber})
}
</script>
<template>
  <div
    class="og-trial"
    :class="{'grouped-trial':grouped,'review-trial':review}"
  >
    <div class="og-line trial-intro">
      <b v-if="!grouped">单件贡献试算</b>
      <small v-else>已填 {{ filled }} / {{ Object.keys(fields).length }} 项</small>
      <small>假设值 · 不计税费及未填入的费用</small><slot />
    </div>
    <div
      v-for="section in sections"
      :key="section.name"
      class="trial-section"
    >
      <h4 v-if="section.name">
        {{ section.name }}
      </h4>
      <div class="og-fields">
        <label
          v-for="k in section.keys"
          :key="k"
        >{{ fields[k] }}<input
          type="number"
          min="0"
          :aria-label="fields[k]"
          :step="k==='volume'?1:'any'"
          :value="modelValue[k]"
          placeholder="待填"
          @input="change(k,$event)"
        ></label>
      </div>
    </div>
    <template v-if="d">
      <div class="og-kpis">
        <span>单件贡献<b>{{ usd(d.profit) }}</b></span><span>贡献率<b :class="d.met?'og-up':'og-warn'">{{ num(d.margin,'%') }}</b></span><span>保本售价<b>{{ usd(d.even) }}</b></span>
      </div>
      <p>降价 10% 后 {{ usd(d.down) }} / 件 单位固定成本涨 10% 后 {{ usd(d.up) }} / 件</p>
      <p>月贡献 {{ usd(d.month) }} 收回投入 {{ d.units==null?'无法回收':num(d.units,' 件') }} 保本广告费率 {{ num(d.admax,'%') }}</p>
      <div
        class="og-band"
        :class="{'og-warn':!d.met}"
      >
        {{ d.met?'达到目标':'未达到目标' }} · 采购上限 {{ d.maxBuy<0?'当前成本下无法达标':'¥'+d.maxBuy.toFixed(2) }} · 广告费率上限 {{ d.adTarget<0?'需先降本':num(d.adTarget,'%') }}
      </div>
    </template>
    <small v-else>请填齐所有假设，无费用请填 0。售价、汇率须大于 0，费率合计和目标贡献率均须低于 100%，月销为整数。</small>
    <details><summary>核对计算口径</summary>单件贡献 = 售价 × (1 − 佣金率 − 广告费率 − 损耗率) − (采购 + 包装 + 头程) ÷ 汇率 − FBA − 其他费用。一次性投入仅用于计算回本件数。佣金率可按鸥鹭佣金金额 ÷ 参考价估算。</details>
  </div>
</template>

<style scoped>
.grouped-trial { gap:12px; container:cost / inline-size }
.trial-section { min-width:0 }
.grouped-trial .trial-intro { gap:6px 12px }
.grouped-trial .trial-intro small:first-child { color:#2555a5; font-weight:600 }
.grouped-trial .trial-intro :deep(button) { color:#2055b1; background:#f0f5ff; border-color:transparent; border-radius:7px; font-size:12px; margin-left:auto }
.grouped-trial h4 { margin:0 0 7px; color:#304764; font-size:13px; line-height:20px; font-weight:630 }
.grouped-trial .trial-section+.trial-section { border-top:1px solid #edf1f6; padding-top:10px }
.grouped-trial .og-fields { grid-template-columns:repeat(3,minmax(0,1fr)); gap:9px 12px }
.grouped-trial:not(.review-trial) .og-fields:has(label:nth-child(4)) { grid-template-columns:repeat(4,minmax(0,1fr)) }
.grouped-trial .og-fields label { min-width:0; gap:5px; color:#546882 }
.grouped-trial .og-fields input {
  width:100%; min-width:0; height:36px; border:1px solid #d9e1eb; border-radius:7px; padding:5px 10px;
  font-size:14px; font-variant-numeric:tabular-nums; color:#182f4b; appearance:textfield; background:#fbfcfe;
}
.grouped-trial input::-webkit-inner-spin-button,.grouped-trial input::-webkit-outer-spin-button { appearance:none; margin:0 }
.grouped-trial .og-fields input:focus { background:white; border-color:#507bd1 }
.grouped-trial .og-kpis>span { display:grid; gap:4px; border-radius:8px; background:#edf6f5; color:#366761 }
@container cost (max-width:495px) {
 .grouped-trial .trial-section .og-fields:has(label:nth-child(4)) { grid-template-columns:repeat(2,minmax(0,1fr)) }
 .grouped-trial .og-fields { column-gap:7px }
}
@container cost (max-width:310px) {
 .grouped-trial .og-fields { grid-template-columns:repeat(2,minmax(0,1fr)) }
}
</style>
