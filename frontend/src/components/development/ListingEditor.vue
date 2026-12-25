<script setup lang="ts">
import {computed,ref,watch} from 'vue'
import {vSingleSelect} from '@/directives/singleSelect'
import {confirmAction} from '@/state/uiConfirmation'
import type {Listing,ListingInput,Media} from '@/api/productLibrary'
import {beijingDateTime} from '@/utils/dateTime'
import AccessDialog from '@/components/AccessDialog.vue'
import CodexTasks from './CodexTasks.vue'
import DeskIcon from './DeskIcon.vue'
import AssetIcon from './AssetIcon.vue'
import AssetArtwork from './AssetArtwork.vue'
import {marketNames,marketName,marketLabel} from './assetMarkets'
import '@/styles/assetVault.css'

const props=defineProps<{marketProof?:string;revision?:number|undefined;projectId:string;styleId:string;site:string;context:string;list:Record<string,Listing>;history:Record<string,Listing[]>;media:Media[];busy:boolean;writable:boolean;canFinalize:boolean}>()
const emit=defineEmits<{save:[data:ListingInput];media:[];dirty:[value:boolean];site:[value:string]}>()
const labels={title:'商品标题',bullets:'五点描述',description:'商品描述',keywords:'搜索关键词',intro:'简介视频脚本',ad:'广告视频脚本',aplus:'高级 A+ 图文方案',adAdvice:'广告建议'}
const areas={gallery:'产品图片',title:'标题',bullets:'五点描述',description:'产品描述',keywords:'搜索关键词',aplus:'高级 A+',intro:'简介视频',ad:'广告视频',adAdvice:'广告建议'}
const icons={gallery:'gallery',title:'title',bullets:'list',description:'file',keywords:'keywords',intro:'video',ad:'video',aplus:'aplus',adAdvice:'campaign'}
const writingHints={
 title:'用核心品名、主要规格和适用场景概括商品',bullets:'每行一条，结合已验证的实样信息',description:'说明适用场景、材质、尺寸、使用方法和注意事项',
 keywords:'按主要用途、目标用户和商品特征整理搜索词',aplus:'按模块描述卖点、配图和画面文案',intro:'按时间顺序写镜头、动作、字幕和旁白',
 ad:'写清前几秒的使用痛点、产品演示与行动引导',adAdvice:'先写要验证的投放目标，再列出词组、匹配方式、否定词、预算上限和复盘条件。',
}
const adviceOutline='投放目标与人群\n\n关键词与商品定向\n\n否定词与排除项\n\n试投预算与出价依据\n\n复盘时间与调整条件\n'
const area=ref<keyof typeof areas>('gallery')
const site=ref(props.site||'US'),fields=ref<Record<string,string>>({}),mainId=ref(''),ids=ref<string[]>([]),checked=ref(false),baseline=ref('')
const editing=ref(false),review=ref(false),picker=ref(false),preview=ref<Media>(),tasks=ref<InstanceType<typeof CodexTasks>>(),ai=ref(false)
const sites=computed(()=>[...new Set([props.site,...Object.keys(props.list),...Object.keys(marketNames)].filter(Boolean))])
const product=computed(()=>props.projectId.startsWith('sku:')?props.projectId.slice(4):'')
const current=computed(()=>props.list[site.value])
const finalized=computed(()=>!!current.value?.complete&&!editing.value)
const canEdit=computed(()=>props.writable&&!finalized.value)
const ordered=computed(()=>[...props.media].sort((a,b)=>(ids.value.indexOf(a.id)+1||9999)-(ids.value.indexOf(b.id)+1||9999)))
const main=computed(()=>ordered.value.find(f=>f.id===mainId.value))
const candidates=computed(()=>ordered.value.filter(f=>f.id!==mainId.value))
const shots=computed(()=>ordered.value.filter(m=>m.media.startsWith('image/')&&ids.value.includes(m.id)).slice(0,3))
const snapshot=computed(()=>JSON.stringify([fields.value,mainId.value,ids.value]))
const dirty=computed(()=>baseline.value!==snapshot.value)
const unlisted=computed(()=>ids.value.filter(id=>!props.media.some(f=>f.id===id)))
const missing=computed(()=>[...(!main.value?['站点主图']:[]),...Object.entries(labels).filter(([k])=>k!=='adAdvice'&&!fields.value[k]?.trim()).map(([,label])=>label)])
const aiFiles=computed(()=>product.value?[]:ordered.value.filter(f=>ids.value.includes(f.id)&&(f.media.startsWith('image/')||f.media==='application/pdf')).slice(0,6).map(f=>f.id))
watch(dirty,value=>emit('dirty',value))
function load(v?:Listing){
 fields.value=Object.fromEntries(Object.keys(labels).map(k=>[k,v?.fields?.[k]||'']))
 mainId.value=v?.mainId||'';ids.value=[...(v?.fileIds||[])];checked.value=false;review.value=false;picker.value=false
}
watch(()=>[props.projectId,props.styleId,site.value,JSON.stringify(current.value)].join('|'),()=>{
 load(current.value);baseline.value=snapshot.value;editing.value=false
},{immediate:true})
async function discard(){if(await confirmAction('确定放弃当前未保存的修改？',{unsaved:true})){load(current.value);editing.value=false}}
async function change(event:Event){
 const select=event.target as HTMLSelectElement,value=select.value
 select.value=site.value
 if(!dirty.value||await confirmAction('切换站点将放弃当前未保存的内容，继续吗？',{unsaved:true})){site.value=value;emit('site',value)}
}
function toggle(id:string){
 if(ids.value.includes(id)){ids.value=ids.value.filter(x=>x!==id);if(mainId.value===id)mainId.value=''}
 else if(ids.value.length<100)ids.value.push(id)
}
function setMain(id:string){if(!ids.value.includes(id)&&ids.value.length>=100)return;mainId.value=id;ids.value=[id,...ids.value.filter(x=>x!==id)];picker.value=false}
function move(id:string,delta:number){const i=ids.value.indexOf(id);if(i<0||i+delta<(mainId.value?1:0)||i+delta>=ids.value.length)return;ids.value.splice(i,1);ids.value.splice(i+delta,0,id)}
async function restore(item:Listing){if(await confirmAction('将此版本带入编辑区？保存后才会生效。')){editing.value=true;load(item)}}
function submit(complete:boolean){
 if(!canEdit.value||props.busy||unlisted.value.length||complete&&(!checked.value||!props.canFinalize||missing.value.length))return
 emit('save',{market:site.value,mainId:mainId.value,fileIds:[...ids.value],fields:{...fields.value},checked:complete&&checked.value,complete})
 review.value=false
}
const legacyInputs=computed(()=>{
 if(fields.value.adAdvice)return []
 const old=(record:Record<string,string>)=>Object.fromEntries(Object.entries(record).filter(([key])=>key!=='adAdvice'))
 return [{values:{...old(fields.value),market:site.value,context:props.context},labels:old(labels)}]
})
const nextArea=computed(()=>(Object.keys(areas) as (keyof typeof areas)[]).find(key=>
 key!==area.value&&key!=='adAdvice'&&(key==='gallery'?!main.value:!fields.value[key]?.trim())))
function openCodex(){if(!props.writable)return;if(finalized.value)editing.value=true;ai.value=true}
function adoptListing(values:Record<string,string>){
 Object.assign(fields.value,values)
 if(!values[area.value]){
  const key=(Object.keys(areas) as (keyof typeof areas)[]).find(k=>values[k])
  if(key)area.value=key
 }
 ai.value=false
}
defineExpose({openCodex})
</script>
<template>
  <section
    class="jg-vault col"
    aria-label="亚马逊上架资料"
  >
    <div class="between site-actions">
      <div class="line">
        <select
          v-single-select
          aria-label="站点"
          :value="site"
          :disabled="busy"
          @change="change"
        >
          <option
            v-for="key in sites"
            :key="key"
            :value="key"
          >
            {{ marketLabel(key) }}
          </option>
        </select>
        <div class="listing-progress">
          <span>{{ finalized?'已定稿 · 未发布':'必填 '+(8-missing.length)+' / 8' }}</span>
          <progress
            v-if="!finalized"
            :value="8-missing.length"
            max="8"
            aria-label="必填资料完成度"
          />
        </div>
        <small
          v-if="dirty"
          class="unsaved"
        >未保存</small>
      </div>
      <div class="line">
        <button
          v-if="writable&&finalized"
          class="btnx"
          :disabled="busy"
          @click="editing=true"
        >
          重新编辑
        </button>
        <template v-else-if="canEdit">
          <button
            v-if="dirty||editing"
            class="low"
            :disabled="busy"
            @click="discard"
          >
            放弃修改
          </button>
          <button
            class="lightx"
            :disabled="busy"
            @click="openCodex"
          >
            <DeskIcon name="codex" />{{ area==='adAdvice'?'生成广告建议':'Codex 上架助手' }}
          </button>
          <button
            class="btnx"
            :disabled="busy"
            @click="checked=false;review=true"
          >
            核对定稿
          </button>
          <button
            class="pri"
            :disabled="busy||!!unlisted.length"
            @click="submit(false)"
          >
            <AssetIcon name="check" />保存草稿
          </button>
        </template>
      </div>
    </div>
    <fieldset
      class="listing"
      :disabled="busy"
    >
      <aside aria-label="上架素材分类">
        <button
          v-for="(title,key) in areas"
          :key="key"
          :aria-pressed="area===key"
          @click="area=key"
        >
          <AssetIcon :name="icons[key]" /><span>{{ title }}</span><span
            v-if="key==='gallery'?main:fields[key]?.trim()"
            class="ok"
            aria-label="已填写"
          >✓</span>
        </button>
      </aside>
      <div class="col">
        <template v-if="area==='gallery'">
          <div class="between">
            <h3>{{ marketName(site) }}主图</h3>
            <button
              v-if="canEdit&&media.some(f=>f.media.startsWith('image/'))"
              class="link"
              @click="picker=true"
            >
              <AssetIcon name="gallery" />{{ main?'更换主图':'指定主图' }}
            </button>
          </div>
          <button
            v-if="main"
            class="site-main"
            :aria-label="'预览站点主图 '+main.name"
            @click="preview=main"
          >
            <AssetArtwork
              :asset="main"
              :product="product"
              :project="projectId"
            />
          </button>
          <div
            v-else
            class="notice"
          >
            本站点尚未设置主图。可以先准备文案，后补图片和视频。
          </div>
          <div class="between">
            <strong>附图与视频 · 已选 {{ ids.length-(main?1:0) }}</strong><button
              class="link"
              @click="emit('media')"
            >
              {{ product?'查看产品图库':'上传产品图或交接资料' }} ↗
            </button>
          </div>
          <div
            v-if="candidates.length"
            class="media-strip"
          >
            <div
              v-for="m in candidates"
              :key="m.id"
              class="col tight"
            >
              <button
                class="tile"
                :aria-label="'预览 '+m.name"
                :aria-pressed="ids.includes(m.id)"
                @click="preview=m"
              >
                <span class="art"><AssetArtwork
                  :asset="m"
                  :product="product"
                  :project="projectId"
                /></span><span class="tn"><span
                  class="clip"
                  :title="m.name"
                >{{ m.name }}</span></span>
              </button>
              <div
                v-if="canEdit"
                class="between"
              >
                <label class="check"><input
                  type="checkbox"
                  :checked="ids.includes(m.id)"
                  :disabled="!ids.includes(m.id)&&ids.length>=100"
                  @change="toggle(m.id)"
                >{{ ids.includes(m.id)?'第 '+(ids.indexOf(m.id)+1)+' 位':'选用' }}</label>
                <button
                  v-if="m.media.startsWith('image/')"
                  class="link"
                  :disabled="!ids.includes(m.id)&&ids.length>=100"
                  @click="setMain(m.id)"
                >
                  设主图
                </button>
              </div>
              <div
                v-if="canEdit&&ids.includes(m.id)"
                class="between"
              >
                <button
                  class="link"
                  :disabled="ids.indexOf(m.id)<(mainId?2:1)"
                  @click="move(m.id,-1)"
                >
                  前移
                </button>
                <button
                  class="link"
                  :disabled="ids.at(-1)===m.id"
                  @click="move(m.id,1)"
                >
                  后移
                </button>
              </div>
            </div>
          </div>
          <div class="between">
            <small>站点主图独立维护，更换后 ERP 识别图保持不变。</small><button
              v-if="canEdit&&main"
              class="link"
              @click="toggle(main.id)"
            >
              移除主图
            </button>
          </div>
        </template>
        <template v-else>
          <div
            v-if="area==='aplus'&&main"
            class="showcase"
          >
            <div><small>{{ marketName(site) }} · A+</small>{{ fields.title||main.name }}</div>
            <span
              class="art"
              style="height:145px"
            ><AssetArtwork
              :asset="main"
              :product="product"
              :project="projectId"
            /></span>
          </div>
          <div
            v-if="(area==='intro'||area==='ad')&&shots.length"
            class="strip"
          >
            <button
              v-for="(f,i) in shots"
              :key="f.id"
              class="tile"
              @click="preview=f"
            >
              <span class="art"><AssetArtwork
                :asset="f"
                :product="product"
                :project="projectId"
              /></span><span class="tn">分镜参考 0{{ i+1 }}</span>
            </button>
          </div>
          <div
            v-if="area==='adAdvice'"
            class="advice-hint"
          >
            <div><strong>广告建议 · 选填</strong><p>制定试投和复盘计划。只保存建议，不会创建广告或产生投放费用。</p></div>
            <button
              v-if="canEdit&&!fields.adAdvice?.trim()"
              class="btnx"
              @click="fields.adAdvice=adviceOutline"
            >
              插入提纲
            </button>
          </div>
          <label class="field"><strong v-if="area!=='adAdvice'">{{ labels[area] }}</strong>
            <textarea
              v-model="fields[area]"
              :aria-label="labels[area]"
              :readonly="!canEdit"
              :rows="area==='adAdvice'?13:area==='bullets'?9:7"
              maxlength="12000"
              :placeholder="writingHints[area]"
            />
          </label>
          <div class="between">
            <small>{{ fields[area]?.length||0 }} / 12000 · 仅保存本站点资料，不向亚马逊发布。</small>
            <button
              v-if="canEdit&&['intro','ad','aplus'].includes(area)"
              class="link"
              @click="emit('media')"
            >
              {{ product?'查看产品图库':area==='aplus'?'上传图文素材':'上传成片' }} ↗
            </button>
          </div>
        </template>
        <div
          v-if="unlisted.length"
          class="note warn"
        >
          有 {{ unlisted.length }} 份素材已不在适用范围。<button
            v-if="canEdit"
            class="link"
            @click="unlisted.forEach(toggle)"
          >
            移除失效引用
          </button>
        </div>
        <div
          v-if="canEdit"
          class="between editor-end"
        >
          <small>{{ !canFinalize&&!product?'打样期间先存草稿，实样通过后再定稿。':'广告建议为选填，不影响定稿。' }}</small>
          <button
            v-if="nextArea"
            class="link"
            @click="area=nextArea"
          >
            继续补充 · {{ areas[nextArea] }} <DeskIcon name="next" />
          </button>
        </div>
      </div>
    </fieldset>
    <AccessDialog
      v-if="canEdit&&ai"
      :title="marketName(site)+' · '+(area==='adAdvice'?'广告建议':'Codex 上架助手')"
      wide
      :busy="!!tasks?.busy"
      @close="ai=false"
    >
      <CodexTasks
        :key="site"
        ref="tasks"
        embedded
        :revision="revision"
        :project-id="projectId"
        :style-id="styleId"
        kind="listing"
        :values="{...fields,market:site,context,...(site==='US'&&marketProof?{oalurEvidence:marketProof}:{})}"
        :labels="labels"
        :file-ids="aiFiles"
        :readonly="busy"
        :focus-field="area"
        :legacy-inputs="legacyInputs"
        @apply="adoptListing"
      />
    </AccessDialog>
    <details
      v-if="history[site]?.length"
      class="details"
    >
      <summary>历史版本 · {{ history[site]?.length }}</summary>
      <details
        v-for="(v,i) in history[site]"
        :key="i"
        class="notice"
      >
        <summary>{{ v.at?beijingDateTime(v.at):'交接资料' }} {{ v.by }} · {{ v.complete?'定稿':'草稿' }} {{ v.fields.title||'未命名' }}</summary>
        <p
          v-for="(label,key) in labels"
          :key="key"
          class="tall"
        >
          <b>{{ label }}</b> {{ v.fields[key]||'—' }}
        </p>
        <p>素材 {{ v.fileIds?.length||0 }} 份</p>
        <button
          v-if="writable"
          class="link"
          :disabled="busy"
          @click="restore(v)"
        >
          恢复到草稿
        </button>
      </details>
    </details>
    <AccessDialog
      v-if="picker"
      title="指定站点主图"
      wide
      @close="picker=false"
    >
      <div class="jg-vault batch-wrap">
        <div class="batch">
          <button
            v-for="m in media.filter(f=>f.media.startsWith('image/'))"
            :key="m.id"
            class="tile"
            :aria-pressed="mainId===m.id"
            :disabled="!ids.includes(m.id)&&ids.length>=100"
            @click="setMain(m.id)"
          >
            <span class="art"><AssetArtwork
              :asset="m"
              :product="product"
              :project="projectId"
            /></span><span class="tn">{{ m.name }}</span>
          </button>
        </div>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="preview"
      :title="preview.name"
      wide
      @close="preview=undefined"
    >
      <div class="jg-vault">
        <div class="art frame">
          <AssetArtwork
            :asset="preview"
            :product="product"
            :project="projectId"
            full
          />
        </div>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="review"
      :title="marketName(site)+'上架资料核对'"
      @close="review=false"
    >
      <div class="jg-vault col">
        <p
          v-if="!canFinalize"
          class="note warn"
        >
          实样确认并具备审核权限后可定稿。
        </p>
        <p
          v-if="missing.length"
          class="notice"
        >
          待补齐 {{ missing.join('、') }}
        </p>
        <div
          v-else
          class="review"
        >
          <div
            v-for="(text,key) in labels"
            :key="key"
            class="receipt"
          >
            <dt>{{ text }}</dt><dd class="tall">
              {{ fields[key]||'未填写（选填）' }}
            </dd>
          </div>
        </div>
        <label class="check"><input
          v-model="checked"
          type="checkbox"
          :disabled="!canFinalize||!!missing.length"
        >已按实样核对主图、文案和规格</label>
        <small>仅在 ERP 定稿，不会向亚马逊发布。</small>
      </div>
      <template #footer>
        <div class="jg-vault panel-foot">
          <button
            class="btnx"
            @click="review=false"
          >
            取消
          </button>
          <button
            class="pri"
            :disabled="!checked||!canFinalize||!!missing.length||!!unlisted.length||busy"
            @click="submit(true)"
          >
            确认定稿
          </button>
        </div>
      </template>
    </AccessDialog>
  </section>
</template>
<style scoped>
.media-strip{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,132px),1fr));gap:11px}
.media-strip .tile{width:100%}
.media-strip .check{padding:0;font-size:12px;gap:5px}
.site-actions{padding:6px 0 10px;gap:10px}
.listing-progress{display:grid;gap:4px;min-width:94px;color:var(--muted);font-size:12px}
.listing-progress progress{appearance:none;width:100%;height:5px;accent-color:var(--action);border:0;border-radius:4px;overflow:hidden}
.listing-progress progress::-webkit-progress-bar{background:#e8edf5}
.listing-progress progress::-webkit-progress-value{background:var(--action)}
.listing-progress progress::-moz-progress-bar{background:var(--action)}
.unsaved{color:#a4560e}
.advice-hint{display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;padding:15px;border-radius:10px;background:#f1f5ff;color:#334d8c}
.advice-hint p{font-size:12px;margin-top:5px}
.jg-vault .listing aside button{border-radius:7px;gap:8px}
.jg-vault .listing aside button[aria-pressed=true]{color:var(--action);background:var(--over);font-weight:600}
.jg-vault .listing .field textarea{font-size:14px;line-height:1.75;padding:12px}
.editor-end{padding-top:12px;border-top:1px solid var(--line)}
</style>
