<script setup lang="ts">
import {evidenceLabel,marketPrompt} from '../oalur/research'
import {computed,onMounted} from 'vue'
import type {Adoption} from '../launch/candidateOrigins'
import {sketchPreview} from './designSketch'
import DevelopmentImage from './DevelopmentImage.vue'
import { useCodexTask, type TaskOptions } from '@/composables/useCodexTask'

const props = defineProps<TaskOptions & {embedded?:boolean;focusField?:string|undefined}>()
const opportunity=computed(()=>props.projectId.startsWith('opportunity:'))
const guidance=computed(()=>props.values.oalurEvidence||opportunity.value&&props.values.evidence?marketPrompt(opportunity.value):'')
const emit = defineEmits<{ restoreEvidence:[evidence:string]; apply: [values: Record<string,string>];adopted:[values:Record<string,string>,source:Adoption] }>()
const {
  root, opened, loaded, busy, failure, notice, showPair, challenge, pair, task, prompt, previews,
  edits, checked, values, changed, instruction, actionable, answerKeys, openCodex, refresh, toggle,
  submit:send, resolve, linkDevice, copyInstruction, names, stateNames,
} = useCodexTask(props,(_,fields)=>{
  emit('apply',fields)
  if(adoption)emit('adopted',fields,adoption)
})
function submit(){send(guidance.value)}
let adoption:Adoption|undefined
const drawing=computed(()=>props.kind==='design'&&edits.value.drawing?sketchPreview(edits.value.drawing):'')
const createDrawing='请根据款式、改款要求、规格和所选参考图，设计原创结构草图。用 drawingFormat 指定的格式回传 drawing，并给出材料、工艺、细节和改版说明。未知尺寸标待确认，不照搬参考图。'
const auditDrawing='核查所选图纸、工艺和尺寸冲突，只回传材料与工艺、细节要求和改版建议，不生成新图。请标出需人工确认的风险。'
const inputNames:Record<string,string>={oalurEvidence:'鸥鹭市场证据',evidence:'市场证据与问题',market:'站点',candidate:'候选快照',proof:'人工核查记录',price:'参考售价',rating:'评分',reviews:'评论数',monthlySales:'近月购买 / 销量',verdict:'当前判断',context:'款式与规格',goal:'改款目标',specifications:'规格',risk:'风险线索',drawingFormat:'图纸格式要求',variant:'当前款式'}
const limit=(key:string)=>key==='drawing'?16000:props.kind==='analysis'?4000:props.kind==='listing'?12000:2000
function applyChecked(){
  if(!task.value?.answer||invalid.value)return
  adoption={id:task.value.id,answer:task.value.answer}
  resolve(true)
}
const invalid=computed(()=>checked.value.some(k=>!edits.value[k]?.trim()||edits.value[k]!.trim().length>limit(k)||(k==='drawing'&&!drawing.value)))
const step=computed(()=>!task.value?0:task.value.state==='RETURNED'?2:1)
onMounted(()=>{
 if(props.kind==='design'&&props.labels.drawing)prompt.value=createDrawing
 if(props.kind==='listing'){
  prompt.value+=' 广告建议请按投放目标、关键词与否定词、预算测试和复盘指标分段，不虚构流量、竞价或转化数据。'
  if(props.focusField&&props.labels[props.focusField])prompt.value='优先完善「'+props.labels[props.focusField]+'」。'+prompt.value
 }
 if(opportunity.value)prompt.value='根据本次查词和参考商品判断机会，分别写出机会判断、改款方向、风险和验证计划。'
 if(props.embedded)openCodex()
})
defineExpose({openCodex,busy})
</script>

<template>
  <section
    ref="root"
    class="jg-codex-task"
  >
    <div class="jg-ct-bar">
      <button
        v-if="!embedded"
        type="button"
        class="dev-secondary"
        :aria-expanded="opened"
        @click="toggle"
      >
        Codex · {{ names[kind] }}{{ task ? ' · ' + stateNames[task.state] : '' }} {{ opened ? '收起' : '展开' }}
      </button>
      <div
        v-if="embedded"
        class="task-steps"
      >
        <span
          v-for="(name,i) in ['提交资料','开发机领取','核对建议']"
          :key="name"
          :class="{active:i===step,done:i<step}"
        >{{ i+1 }} · {{ name }}</span>
      </div>
      <button
        v-if="opened"
        type="button"
        class="dev-link"
        :disabled="busy"
        @click="refresh"
      >
        刷新状态
      </button>
    </div>
    <p
      v-if="notice"
      role="status"
    >
      {{ notice }}
    </p>
    <div
      v-if="opened"
      class="jg-ct-body"
      :aria-busy="busy"
    >
      <div class="jg-ct-bar">
        <strong>{{ task?stateNames[task.state]:pair.fingerprint?'开发机已配对':'首次使用请先配对开发机' }}</strong>
        <button
          type="button"
          class="dev-link"
          :disabled="busy"
          @click="showPair = !showPair"
        >
          {{ pair.fingerprint ? '已配对 · ' + pair.fingerprint : '配对开发机' }}
        </button>
      </div>
      <div
        v-if="showPair"
        class="jg-ct-notice"
      >
        <p>请在自己的开发机 Codex 中调用 jiugeng_erp 的 jg_pair，核对 ERP 地址后粘贴公开配对码。仅授权本人提交的任务，最长 4 小时，退出 ERP 或重启连接器后需重新配对。</p>
        <div class="jg-ct-bar">
          <input
            v-model="challenge"
            aria-label="公开配对码"
            placeholder="JG- 开头的公开配对码，请勿输入密码"
            maxlength="67"
            autocomplete="off"
          >
          <button
            type="button"
            class="dev-secondary"
            :disabled="!actionable || !challenge.trim()"
            @click="linkDevice(false)"
          >
            {{ pair.fingerprint ? '更换配对' : '确认授权' }}
          </button>
          <button
            v-if="pair.fingerprint"
            type="button"
            class="dev-link"
            :disabled="!actionable"
            @click="linkDevice(true)"
          >
            解除配对
          </button>
        </div>
      </div>
      <p v-if="!loaded && busy">
        正在读取任务…
      </p>
      <template v-else-if="loaded && !task">
        <details>
          <summary>核对提交资料 · {{ Object.keys(values).length }} 个字段</summary>
          <div
            v-for="(value, field) in values"
            :key="field"
            class="jg-ct-input"
          >
            <b>{{ labels[field] ?? inputNames[field] ?? field }}</b> {{ value || '未填写' }}
          </div>
        </details>
        <div v-if="fileIds.length">
          <small>选附图片或 PDF 首页预览 · {{ previews.length }}/6</small>
          <div class="jg-ct-previews">
            <label
              v-for="(file, index) in fileIds"
              :key="file"
            >
              <DevelopmentImage
                :project="projectId"
                :file="file"
                :alt="'预览 ' + (index + 1)"
              />
              <input
                v-model="previews"
                type="checkbox"
                :value="file"
                :disabled="!actionable || previews.length >= 6 && !previews.includes(file)"
              >
              预览 {{ index + 1 }}
            </label>
          </div>
        </div>
        <div
          v-if="kind==='design'&&labels.drawing"
          class="task-modes"
        >
          <button
            type="button"
            :aria-pressed="prompt===createDrawing"
            @click="prompt=createDrawing"
          >
            生成设计草图
          </button>
          <button
            type="button"
            :aria-pressed="prompt===auditDrawing"
            @click="prompt=auditDrawing"
          >
            核查已有图纸
          </button>
        </div>
        <label class="jg-ct-field">
          任务要求
          <textarea
            v-model="prompt"
            rows="3"
            :maxlength="4000-guidance.length-1"
            :disabled="!actionable"
          />
        </label>
        <div class="jg-ct-bar">
          <strong v-if="guidance">{{ evidenceLabel(values.oalurEvidence||values.evidence) }}</strong>
          <small v-if="guidance">{{ guidance }}</small>
          <small>领取后会将本页列出的资料提供给开发机 Codex，提交不会修改当前内容。</small>
          <button
            type="button"
            class="dev-primary"
            :disabled="!actionable || !prompt.trim() || prompt.trim().length+guidance.length+1>4000"
            @click="submit"
          >
            提交任务
          </button>
        </div>
      </template>
      <template v-else-if="task">
        <div class="jg-ct-notice">
          <b>{{ task.source.title }} · {{ task.source.variant }} {{ stateNames[task.state] }}</b>
          <p v-if="task.source.values.evidence||task.source.values.oalurEvidence">
            {{ evidenceLabel(task.source.values.evidence||task.source.values.oalurEvidence) }}
          </p>
          <p>{{ task.source.prompt }}</p>
          <small>{{ task.id }} {{ task.source.files.map(file => file.name).join('、') }}</small>
        </div>
        <div
          v-if="changed&&opportunity&&!task.stale&&task.source.values.evidence"
          class="jg-ct-warning"
        >
          当前选择或试算与提交时不同。可恢复本任务的关键词、参考款和试算，已保存的方案不会被改写。
          <button
            type="button"
            class="dev-link"
            :disabled="busy"
            @click="emit('restoreEvidence',task.source.values.evidence)"
          >
            恢复本次分析条件
          </button>
        </div>
        <p
          v-else-if="changed"
          class="jg-ct-warning"
        >
          来源已更新。旧任务无法覆盖当前内容，请关闭后按新资料重新提交。
        </p>
        <div
          v-if="task.state !== 'RETURNED'"
          class="jg-ct-bar"
        >
          <p class="claim-help">
            复制下面的指令，发给已配对的开发机 Codex。回传后点击“刷新状态”核对建议。
          </p>
          <input
            readonly
            aria-label="领取指令"
            :value="instruction"
          >
          <button
            type="button"
            class="dev-secondary"
            @click="copyInstruction"
          >
            复制领取指令
          </button>
        </div>
        <template v-else>
          <div class="jg-ct-bar">
            <small>未勾选的字段保留原文。仅带入草稿，不会自动确认或发布。</small>
            <button
              type="button"
              class="dev-link"
              :disabled="changed || !actionable"
              @click="checked = checked.length === answerKeys.length ? [] : [...answerKeys]"
            >
              {{ checked.length === answerKeys.length ? '取消全选' : '全选' }}
            </button>
          </div>
          <div
            v-for="k in answerKeys"
            :key="k"
            class="jg-ct-review"
          >
            <label>
              <input
                v-model="checked"
                type="checkbox"
                :value="k"
                :disabled="!actionable || changed"
              >
              采用 · {{ task.source.labels[k] }}
            </label>
            <figure
              v-if="k==='drawing'&&kind==='design'"
              class="sketch-review"
            >
              <img
                v-if="drawing"
                :src="drawing"
                alt="AI 设计草图预览"
              >
              <figcaption v-if="drawing">
                采纳后作为当前款式的 PNG 草图加入设计预览，不会自动设为尺寸图或下发工厂。
              </figcaption>
              <p
                v-else
                role="alert"
                class="jg-ct-warning"
              >
                图纸格式无法预览，请取消勾选这项或重新发起设计任务。其他建议仍可采用。
              </p>
            </figure>
            <div
              v-else
              class="jg-ct-compare"
            >
              <div class="jg-ct-notice">
                <small>当前内容</small>
                <div class="jg-ct-input">
                  {{ values[k] || '未填写' }}
                </div>
              </div>
              <label class="jg-ct-field">
                Codex 建议
                <textarea
                  v-model="edits[k]"
                  :disabled="!actionable || changed"
                  rows="4"
                  :maxlength="limit(k)"
                />
                <small
                  v-if="(edits[k]?.length??0)>limit(k)"
                  role="alert"
                >请精简至 {{ limit(k) }} 字以内</small>
              </label>
            </div>
          </div>
        </template>
        <div class="jg-ct-bar">
          <button
            type="button"
            class="dev-link"
            :disabled="!actionable"
            @click="resolve(false)"
          >
            {{ task.state === 'RETURNED' ? '舍弃草稿' : '撤销任务' }}
          </button>
          <button
            v-if="task.state === 'RETURNED'"
            type="button"
            class="dev-primary"
            :disabled="!actionable || changed || !checked.length || invalid"
            @click="applyChecked"
          >
            采用勾选项到草稿
          </button>
        </div>
      </template>
      <p
        v-if="failure"
        role="alert"
        class="jg-ct-warning"
      >
        {{ failure }}
      </p>
    </div>
  </section>
</template>

<style scoped>
.jg-codex-task{min-width:0;max-width:100%;font-size:13px;overflow-wrap:anywhere;container-type:inline-size}
.jg-ct-bar{display:flex;align-items:center;justify-content:space-between;gap:var(--ui-section-gap,6px);flex-wrap:wrap}
.jg-ct-body,.jg-ct-review,.jg-ct-field{display:flex;flex-direction:column;gap:8px;min-width:0}
.jg-ct-body{margin-top:6px;border:1px solid var(--line,#dde4ee);background:#fff;border-radius:8px;padding:12px;color:#1f304c}
.jg-ct-review{border-top:1px solid var(--line,#dde4ee);padding-top:10px}
.jg-ct-notice{background:#f4f7fd;border-radius:6px;padding:10px;min-width:0}
.jg-ct-input{white-space:pre-wrap;overflow-wrap:anywhere}
.jg-ct-compare{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
.jg-ct-previews{display:grid;grid-template-columns:repeat(auto-fill,minmax(92px,1fr));gap:8px}
.jg-ct-previews label{display:block;cursor:pointer}
.jg-ct-previews .dev-image{height:84px}
.jg-ct-bar input,.jg-ct-field textarea{border:1px solid #cad6ea;border-radius:6px;min-width:0;min-height:var(--ui-control-height,32px);padding:7px 10px;font:inherit;width:100%;color:#263854;background:white}
.jg-ct-bar input{flex:1 1 190px}
.jg-ct-field textarea{resize:vertical;line-height:1.5}
.jg-ct-body input[type=checkbox]{width:16px;height:16px;vertical-align:middle;accent-color:#325cbd}
.jg-ct-body summary{cursor:pointer;color:#325cbd}
.jg-ct-body small{color:#586987;line-height:1.5}
.jg-ct-body .jg-ct-warning{color:#9b480f}
.jg-ct-body p{margin:4px 0;line-height:1.6}
.jg-codex-task button:disabled{opacity:.55;cursor:not-allowed}
.jg-codex-task .dev-link,.jg-codex-task .dev-secondary,.jg-codex-task .dev-primary{min-height:var(--ui-control-height,32px);padding:5px 10px;font:inherit;cursor:pointer;border-radius:6px}
.jg-codex-task .dev-link{border:none;color:#245cba;background:none}
.jg-codex-task .dev-secondary{border:1px solid #c6d6ef;color:#245cba;background:#fff}
.jg-codex-task .dev-primary{border:1px solid var(--ui-primary-bg,#21834a);color:#fff;background:var(--ui-primary-bg,#21834a)}
@container(max-width:580px){.jg-ct-compare{grid-template-columns:minmax(0,1fr)}}
.task-steps,.task-modes {display:flex;align-items:center;gap:8px;flex-wrap:wrap}
.task-steps span,.task-modes button{border:0;border-radius:7px;padding:7px 11px;background:#f3f6fb;color:#62738d;font:inherit}
.task-modes button{cursor:pointer}
.task-steps .active,.task-modes [aria-pressed=true]{color:#4237ae;background:#eeecff;font-weight:600}
.task-steps .done{color:#137259;background:#eaf8f3}
.sketch-review{margin:0;color:#486079}
.sketch-review img{display:block;width:100%;border:1px solid #dae4ef;border-radius:8px}
.jg-ct-body .claim-help{width:100%;color:#334e73}
.jg-ct-body{gap:14px;padding:16px;margin-top:12px}
.jg-ct-review>label{font-weight:600;color:#314a79}
.jg-ct-body>.jg-ct-bar:last-of-type{position:sticky;bottom:-1px;padding:10px 0;background:white;box-shadow:0 -8px 0 white,0 10px 0 white;border-top:1px solid #e2e8f1}
</style>
