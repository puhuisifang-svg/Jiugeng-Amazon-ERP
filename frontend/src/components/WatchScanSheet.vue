<script setup lang="ts">
import {ref} from 'vue'
import type {useWatchScanAi} from '@/composables/useWatchScanAi'
import {chosen,price,taskLabel,tone,variantName,stateName,handled,type Choice,type Variant} from '@/composables/watchScan'
import Icon from './WatchScanIcon.vue'
import Photo from './WatchScanImage.vue'
import Advice from './WatchScanAdvice.vue'
import Claim from './WatchScanClaim.vue'
import Actions from './WatchScanActions.vue'
defineProps<{ai:ReturnType<typeof useWatchScanAi>;busy:boolean;writable:boolean}>()
defineEmits<{choose:[row:Variant,choice:Choice];back:[]}>()
const closing=ref('')
const claim=ref<InstanceType<typeof Claim>>()
</script>
<template>
  <section class="sheet-ai">
    <div class="head-ai between">
      <div class="line">
        <button
          :disabled="busy"
          @click="$emit('back')"
        >
          <Icon name="back" />返回列表
        </button>
        <h2>{{ ai.sheet==='history'?'AI 分析记录':'批量初筛' }}</h2>
        <span class="tag blue">{{ ai.sheet==='history'?ai.total:ai.rows.length }} 款</span>
      </div>
      <div
        class="ai-summary"
        aria-live="polite"
      >
        <b>{{ ai.sheet==='history'?'本页':'' }}已返回 {{ ai.returned }} / {{ ai.active.length }}</b>
        <span v-if="ai.reused.length">复用 {{ ai.reused.length }} 份</span>
        <span>只用已有资料</span>
        <button
          class="link"
          @click="ai.refresh();claim?.checkPair()"
        >
          <Icon name="refresh" />刷新
        </button>
      </div>
    </div>
    <Claim
      v-if="ai.active.some(t=>!t.answer)"
      ref="claim"
      :tasks="ai.active"
      @refresh="ai.refresh()"
    />
    <div
      v-if="!ai.rows.length"
      class="box no-data muted"
    >
      {{ ai.reading?'正在读取分析记录…':ai.error?'暂时无法读取分析记录':'当前没有可查看的分析记录' }}
    </div>
    <div
      v-else
      class="box results"
    >
      <template
        v-for="f in ai.rows"
        :key="f.key"
      >
        <template
          v-for="v in [chosen(f,ai.selection[f.key])]"
          :key="v.product.asin"
        >
          <article
            v-for="task in ai.tasks[f.key]?[ai.tasks[f.key]!]:[]"
            :key="task.id"
            class="result-line"
            :class="{active:ai.expanded===f.key}"
          >
            <Photo :item="v.product" />
            <div class="result-info">
              <div class="line">
                <h3 :title="v.product.title">
                  {{ v.product.title }}
                </h3>
                <span
                  class="aiLabel"
                  :class="task.answer?tone(task.answer):'missing'"
                ><Icon name="ai" />{{ taskLabel(task) }}</span>
                <span
                  v-if="ai.reused.includes(f.key)"
                  class="sm muted"
                >已复用</span>
              </div>
              <div class="sub">
                {{ task.answer?.summary??(task.state==='QUEUED'?'等待开发机领取。':'已领取，等待返回建议。') }}
              </div>
              <div class="line sm muted">
                {{ v.product.shops[0]?.name }} · {{ price(v.product) }} · {{ v.product.asin }}
                <span v-if="f.variants.length>1">{{ f.variants.length }} 个变体共用</span>
                <button
                  v-if="task.answer"
                  class="link"
                  :aria-expanded="ai.expanded===f.key"
                  @click="ai.expand(f.key)"
                >
                  {{ ai.expanded===f.key?'收起':'查看依据' }}<Icon :name="ai.expanded===f.key?'up':'down'" />
                </button>
              </div>
            </div>
            <div
              v-if="task.answer"
              class="result-side"
            >
              <label
                v-if="f.variants.length>1"
                class="line sm muted"
              >仅处理
                <select
                  :value="v.product.asin"
                  aria-label="选择处理变体"
                  :disabled="busy"
                  @change="ai.selectVariant(f.key,($event.target as HTMLSelectElement).value)"
                >
                  <option
                    v-for="opt in f.variants"
                    :key="opt.product.asin"
                    :value="opt.product.asin"
                  >{{ variantName(f,opt) }}{{ handled(opt)?' · '+stateName(opt):'' }}</option>
                </select>
              </label>
              <Actions
                :row="v"
                :task="task"
                :writable="writable"
                :busy="busy"
                @choose="$emit('choose',v,$event)"
              />
            </div>
            <div
              v-else-if="closing===task.id"
              class="line"
            >
              <span class="sm muted">取消后将无法回传</span>
              <button @click="closing=''">
                保留
              </button>
              <button
                class="amber"
                :disabled="ai.busy"
                @click="ai.cancel(task)"
              >
                确认取消
              </button>
            </div>
            <button
              v-else
              class="ghost sm"
              @click="closing=task.id"
            >
              取消任务
            </button>
            <div
              v-if="ai.expanded===f.key&&task.answer"
              class="result-more"
            >
              <Advice
                :task="task"
                compact
              />
            </div>
          </article>
        </template>
      </template>
    </div>
    <div class="between sm muted">
      <span>分析不改变待看状态。选择去向后才会处理对应商品。</span>
      <div
        v-if="ai.sheet==='history'&&ai.total>10"
        class="line"
      >
        <button
          :disabled="ai.page===1"
          @click="ai.history(ai.page-1)"
        >
          上一页
        </button>
        {{ ai.page }} / {{ Math.ceil(ai.total/10) }}
        <button
          :disabled="ai.page*10>=ai.total"
          @click="ai.history(ai.page+1)"
        >
          下一页
        </button>
      </div>
    </div>
  </section>
</template>
