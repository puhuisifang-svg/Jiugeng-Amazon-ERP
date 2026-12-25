<script setup lang="ts">
import {session} from '@/state/session'
import {evidence} from '../oalur/research'
import {standardColors as colors} from './deskProgress'
import { computed, ref, shallowRef, watch } from 'vue'
import AccessDialog from '@/components/AccessDialog.vue'
import { createRequestId } from '@/utils/requestId'
import {drawingFormat,sketchPreview} from './designSketch'
import { uploadDevelopmentFile, visualDevelopment, type Bundle, type Entry, type Requirement, type Style } from '@/api/visualDevelopment'
import CodexTasks from './CodexTasks.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import DesignFiles from './DesignFiles.vue'
import DeskIcon from './DeskIcon.vue'
import { shade } from './deskProgress'
import SamplingGallery from './SamplingGallery.vue'
import SamplingIssue from './SamplingIssue.vue'
import { applicable, failureMessage, imageIds, latestDesign, isFactoryOrder, orderFor, sampleLabel, drawingLabel } from './sampling'
import './sampling.css'

const props = defineProps<{sharedProof?:string;bundle: Bundle; styleId: string; writable: boolean; reviewer: boolean}>()
const emit = defineEmits<{changed: []; back: []; pick: [id: string]; navigate: [tab: string, styleId?: string]; dirty: [value: boolean]}>()
const current = shallowRef(props.bundle)
const project = computed(() => current.value.project)
const confirmed = computed(() => latestDesign(current.value))
const working = computed(() => current.value.records.find(r => r.kind === 'DESIGN' && ['PENDING','DRAFT'].includes(r.state)))
const seed = computed(() => working.value || confirmed.value)
const panel = ref<''|'files'|'draw'|'styles'|'issue'|'confirm'|'codex'>('')
const busy = ref(false), error = ref(''), notice = ref(''), style = ref(''), extra = ref('')
const instructionDetails=ref<HTMLDetailsElement>()
const sketch=ref<{file:File;style:string;id?:string}>()
const baseline = ref(''), codex = ref<InstanceType<typeof CodexTasks>>()
const canWrite = computed(() => props.writable && ['ACTIVE','DRAFT'].includes(project.value.state))
const pending = computed(() => working.value?.state === 'PENDING')
const editable = computed(() => canWrite.value && !pending.value && !busy.value)
const ready = computed(() => project.value.document.analysis?.confirmed === 'yes')
const first = '材料与工艺', second = '细节要求'
function fromRecord(entry?: Entry) {
  const doc = entry?.document
  const base = project.value.document
  const requirements = doc?.requirements ?? base.requirements ?? []
  const previews = [...(doc?.previewIds ?? [])]
  const dimensions = imageIds(doc?.dimensionIds)
  return {
    styles: (doc?.styles ?? base.styles).map(s => ({ ...s })),
    materials: requirements.find(r => r.name === first)?.value ?? '',
    details: requirements.find(r => r.name === second)?.value ?? '',
    inherited: requirements.filter(r => ![first,second].includes(r.name)),
    specifications: doc?.specifications ?? base.specifications,
    description: doc?.description || '',
    previews, sources: [...(doc?.sourceIds ?? [])], dimensions: Array.isArray(doc?.dimensionIds) ? dimensions : previews.slice(0,1),
    reason: doc?.noSourceReason || '',
  }
}
const form = ref(fromRecord(seed.value))
baseline.value = JSON.stringify(form.value)
const dirty = computed(() => !!sketch.value || JSON.stringify(form.value) !== baseline.value)
const selected = computed(() => form.value.styles.find(s => s.id === style.value) ?? form.value.styles[0])
const selectedId = computed(() => selected.value?.id ?? '')
const savedStyle = computed(() => project.value.document.styles.some(s => s.id === selectedId.value))
const previews = computed(() => applicable(current.value, form.value.previews, selectedId.value))
const archived = computed(() => !working.value && !!confirmed.value && !dirty.value)
function load(bundle: Bundle) {
  current.value = bundle
  form.value = fromRecord(seed.value)
  baseline.value = JSON.stringify(form.value)
}
watch(() => props.bundle, bundle => {
  if (bundle.project.id !== project.value.id) {
    panel.value = ''
    sketch.value=undefined
    notice.value = error.value = ''
    style.value = props.styleId
    load(bundle)
  } else if (!dirty.value && !busy.value && bundle.project.revision >= project.value.revision) load(bundle)
}, {immediate: true})
watch(() => props.styleId, id => { style.value = id }, {immediate:true})
watch(dirty, value => emit('dirty', value))
function openStyles() {
  variants.value = form.value.styles.map(s => ({...s}))
  const placeholder = variants.value.length === 1 && variants.value[0]?.name === '默认款' ? variants.value[0] : undefined
  editVariant(placeholder && !locked(placeholder) ? placeholder : undefined)
  panel.value = 'styles'
}
function openCodex() {
  if(!editable.value||sketch.value)return
  if (!savedStyle.value) { error.value = '请先确认新增款式的设计版本，再使用 AI 设计。'; return }
  panel.value = 'codex'
}
function openIssue() {
  if (!confirmed.value || !canWrite.value) { error.value = '请先确认设计图纸，确认后就能下发打样。'; return }
  if (dirty.value || working.value) { error.value = '当前有未发布的图纸，请先确认图纸。若要下发已发布的版本，请进入工厂打样。'; return }
  panel.value = 'issue'
}
defineExpose({ openIssue, openStyles, openCodex })
const variants = ref<Style[]>([])
const editing = ref(''), length = ref(''), width = ref(''), color = ref('')

const size = computed(() => length.value && width.value ? length.value + ' × ' + width.value + ' cm' : '')
const nextName = computed(() => [extra.value.trim(), size.value].filter(Boolean).join(' · '))
const duplicate = computed(() => variants.value.some(s => s.id !== editing.value && s.name === nextName.value))
const canAdd = computed(() => editable.value && !!extra.value.trim() && nextName.value.length <= 120 && !duplicate.value
  && (!!editing.value || variants.value.length < 100)
  && ((!length.value && !width.value) || [length.value,width.value].every(n => /^\d{1,5}(\.\d{1,2})?$/.test(n) && Number(n) > 0)))
function locked(s: Style) {
  return !!project.value.document.styleDesignIds?.[s.id] || !!project.value.document.finalSamples?.[s.id]
    || current.value.records.some(row => isFactoryOrder(row) && row.document.styleId === s.id)
}
function editVariant(s?: Style) {
  editing.value = s?.id || ''
  extra.value = s?.name === '默认款' ? '' : s?.size ? s.name.replace(' · ' + s.size, '') : s?.name || ''
  color.value = s?.color || ''
  length.value = s?.width || ''
  width.value = s?.height || ''
}
function addStyle() {
  if (!canAdd.value) return
  const next: Style = {id:editing.value || createRequestId(), name:nextName.value, color:color.value,
    width:length.value, height:width.value, size:size.value}
  form.value.styles = editing.value ? variants.value.map(s => s.id === editing.value ? next : s) : [...variants.value, next]
  selectStyle(next.id)
  panel.value = ''
  notice.value = '款式已更新到当前草稿，保存后确认图纸即可按款下发。'
}
function applyFiles(files: string[], dimensions: string[], reason: string) {
  if (panel.value === 'files') {
    form.value.sources = files
    form.value.reason = reason
  } else {
    form.value.previews = files
    form.value.dimensions = dimensions
  }
  panel.value = ''
  error.value = ''
}
const localMarket=ref('')
watch(()=>[project.value.id,project.value.document.asin,project.value.document.market,session.canAccess(['selection.read']),props.sharedProof] as const,async([,asin,site,allowed,shared],_,cleanup)=>{
 localMarket.value=''
 if(!allowed||shared||(site||'US')!=='US'||!asin||!/^[A-Z0-9]{10}$/.test(asin))return
 let active=true
 cleanup(()=>{active=false})
 try{
  const source=JSON.parse(project.value.document.sourceSnapshot||'{}').oalur
  if(source?.source==='鸥鹭'&&source.site==='US'&&source.asin===asin)return
 }catch{ /* A legacy snapshot may contain only text. */ }
 try{
  const item=(await (await import('@/api/market')).market.query({kind:'MARKET',module:'development',asin},true)).product
  if(active&&item?.site==='US'&&item.asin===asin)localMarket.value=evidence(item)
 }catch{ /* Design remains usable without optional market data. */ }
},{immediate:true})
const marketEvidence=computed<Record<string,string>>(()=>{
 const doc=project.value.document
 const fields:Record<string,string>={}
 if(!session.canAccess(['selection.read'])||(doc.market||'US')!=='US'||!doc.asin)return fields
 if(props.sharedProof||localMarket.value)return {oalurEvidence:props.sharedProof||localMarket.value}
 try{
  const item=JSON.parse(doc.sourceSnapshot||'{}').oalur
  if(item?.source==='鸥鹭'&&item.site==='US'&&item.asin===doc.asin)fields.oalurEvidence=evidence(item,undefined,[],undefined,'转入快照')
 }catch{ /* Older development records have no structured source. */ }
 return fields
})
const designInputs=computed(()=>({
  ...marketEvidence.value,
  materials:form.value.materials,details:form.value.details,description:form.value.description,
  goal:project.value.document.analysis?.improvement||project.value.document.goal||'',
  risk:project.value.document.analysis?.risk||'',variant:JSON.stringify(selected.value),
  specifications:JSON.stringify(form.value.specifications).slice(0,10000),drawingFormat,
}))
const designFiles=computed(()=>[...new Set([...previews.value,...current.value.files.filter(f=>
  ['REFERENCE','PRODUCT'].includes(f.category)&&(!f.styleId||f.styleId===selectedId.value)
  &&(f.mediaType.startsWith('image/')||f.mediaType==='application/pdf')).map(f=>f.id)])])
async function insertSketch(){
  const pending=sketch.value
  if(!pending||!editable.value)return
  busy.value=true
  error.value=''
  notice.value='正在将 AI 草图加入本款设计…'
  const {id,revision}=project.value
  try{
    pending.id??=await uploadDevelopmentFile(id,pending.file,'DESIGN',pending.style,()=>{})
    const latest=await visualDevelopment.get(id)
    if(project.value.id!==id)return
    if(latest.project.revision!==revision+1){
      notice.value=''
      error.value='项目已更新。草图已上传，请刷新核对后在“更新设计图”中选取。'
      sketch.value=undefined
      return
    }
    current.value=latest
    form.value.previews=[...new Set([pending.id,...form.value.previews])]
    sketch.value=undefined
    notice.value='草图已加入本款。请核对后保存，尺寸图需单独标记。'
    emit('changed')
  }catch(ex){
    notice.value=''
    error.value=failureMessage(ex)
  }finally{busy.value=false}
}
function applySuggestions(values: Record<string,string>) {
  if(!editable.value)return
  if(values.materials)form.value.materials=values.materials
  if(values.details)form.value.details=values.details
  if(values.description)form.value.description=values.description
  panel.value=''
  notice.value='建议已带入制作说明，请核对后保存草稿。'
  if(values.drawing){
    const image=sketchPreview(values.drawing)
    if(!image){error.value='草图无法预览，请重新生成。';return}
    const data=Uint8Array.from(atob(image.split(',')[1]!),c=>c.charCodeAt(0))
    sketch.value={file:new File([data],'AI 设计草图 · V'+version.value+'.png',{type:'image/png'}),style:selectedId.value}
    void insertSketch()
  }
}
const checkRequirements=computed(()=>[
  ...form.value.inherited,{name:first,value:form.value.materials},{name:second,value:form.value.details},
].filter(row=>row.value?.trim()))
function requirements() {
  const rows: Requirement[] = [...form.value.inherited]
  for (const [name,value] of [[first,form.value.materials],[second,form.value.details]] as const) {
    if (!value.trim()) continue
    const old = seed.value?.document.requirements?.find(r => r.name === name)
    rows.push({id: old?.id || createRequestId(), name, value: value.trim(), required: true})
  }
  return rows
}
async function command(action: string, data: object) {
  current.value = await visualDevelopment.command(project.value.id, {
    action, data, requestId: createRequestId(), revision: project.value.revision,
  })
}
function selectStyle(id: string) {
  style.value = id
  emit('pick', id)
}
function shortName(s: Style) {
  return s.size && s.name.endsWith(' · ' + s.size) ? s.name.slice(0, -s.size.length - 3) : s.name
}
const version = computed(() => working.value?.sequence ?? (confirmed.value?.sequence ?? 0) + 1)
const inUse = computed(() => {
  const id = project.value.document.styleDesignIds?.[selectedId.value]
  return current.value.records.find(r => r.kind === 'DESIGN' && r.id === id)
})
const tiles = computed(() => {
  const bundle = current.value
  const files = new Map(bundle.files.map(f => [f.id, f]))
  const shared = form.value.previews.find(id => !files.get(id)?.styleId)
  return form.value.styles.map(s => {
    const file = form.value.previews.find(id => files.get(id)?.styleId === s.id) ?? shared
    const order = orderFor(bundle, s.id)
    const label = project.value.document.finalSamples?.[s.id] ? '已定样' : order ? sampleLabel(bundle, order) : '未下发'
    const tone = ['已定样','已通过'].includes(label) ? 'good'
      : ['需改样','未通过','待验收','等设计答复'].includes(label) ? 'warm' : order ? 'brand' : 'sub'
    return { s, file, label, tone }
  })
})
async function publish(operation: 'save'|'confirm'|'withdraw', checked = false) {
  if (!canWrite.value || busy.value) return
  if (operation === 'confirm') {
    if (!ready.value) { error.value = '请先确认选品分析与风险。'; return }
    if (!form.value.previews.length) { error.value = '请先上传设计图。'; return }
    if (!form.value.sources.length && !form.value.reason.trim()) { if(instructionDetails.value)instructionDetails.value.open=true; error.value = '请添加源稿或填写无需源稿的原因。'; return }
    if (!requirements().length) { error.value = '请填写材料与工艺或细节要求，供工厂制作与验收。'; return }
    if (archived.value) { openIssue(); return }
    if (!checked) { panel.value = 'confirm'; return }
    panel.value = ''
  }
  error.value = notice.value = ''
  busy.value = true
  try {
    if (operation === 'withdraw') {
      await command('WITHDRAW_DESIGN', {id: working.value?.id})
      notice.value = '已撤回，可修改设计草稿。'
    } else {
      if (!pending.value && (dirty.value || !working.value)) {
        const f = form.value
        await command('SAVE_DESIGN', {
          name: seed.value?.document.name || project.value.title, description: f.description,
          styles: f.styles, requirements: requirements(), specifications: f.specifications,
          previewIds: f.previews, sourceIds: f.sources, dimensionIds: f.dimensions,
          noSourceReason: f.sources.length ? '' : f.reason.trim(),
        })
        baseline.value = JSON.stringify(form.value)
      }
      if (operation === 'confirm') {
        if (!pending.value) await command('SUBMIT_DESIGN', {id: working.value?.id})
        if (props.reviewer) {
          await command('CONFIRM_DESIGN', {id: working.value?.id})
          notice.value = '图纸已确认，未勾选的款式继续使用原图。'
          panel.value = 'issue'
        } else notice.value = '图纸已提交，等待审核人员确认。'
      } else notice.value = '设计草稿已保存。'
    }
    load(current.value)
    emit('dirty', false)
    emit('changed')
  } catch (ex) {
    error.value = failureMessage(ex)
    if (current.value.project.revision !== props.bundle.project.revision) emit('changed')
  } finally { busy.value = false }
}
function issued(id: string) {
  panel.value = ''
  emit('changed')
  emit('navigate','sampling',id)
}
</script>
<template>
  <section class="design-container">
    <div class="ndx design-studio">
      <header class="nl nbetween">
        <div class="nl">
          <button
            class="nentry"
            type="button"
            @click="emit('back')"
          >
            <DeskIcon name="back" />返回款式工作台
          </button>
          <small>设计图纸</small>
        </div>
        <button
          type="button"
          class="nplain nsmall"
          @click="openStyles"
        >
          <DeskIcon name="layers" />管理款式
        </button>
      </header>
      <div class="nlab">
        <div class="nblueprint">
          <div class="nl nbetween">
            <div
              v-if="selected"
              class="nidentity"
            >
              <i
                class="nswatch"
                :style="{'--tone':shade(selected)}"
              />
              <h2>{{ shortName(selected) }}</h2>
              <span class="nmeta">{{ selected.size }}</span>
            </div>
            <button
              v-if="savedStyle&&selectedId&&editable&&!sketch"
              type="button"
              class="nplain design-codex"
              @click="openCodex"
            >
              <DeskIcon name="codex" />AI 设计图纸
            </button>
            <button
              v-if="sketch&&!busy"
              type="button"
              class="nplain design-codex"
              @click="insertSketch"
            >
              重试加入 AI 草图
            </button>
            <small v-if="!savedStyle">确认新增款式后可使用 AI 设计。</small>
            <small>共用图纸{{ archived ? ' V' + confirmed?.sequence : ' · 新版本草稿 V' + version }}</small>
          </div>
          <small
            v-if="notice&&notice.includes('草图')"
            role="status"
          >{{ notice }}</small>
          <SamplingGallery
            :key="selectedId"
            :bundle="current"
            :files="previews"
            :dimensions="form.dimensions"
          >
            <button
              v-if="editable"
              type="button"
              class="nplain"
              @click="panel = 'draw'"
            >
              <DeskIcon name="plus" />上传尺寸图、3D 效果或细节图
            </button>
          </SamplingGallery>
        </div>
        <section class="nreview">
          <div class="nanswer">
            <div class="nl nbetween">
              <h2>工厂制作说明</h2>
              <span
                class="nchip"
                :style="{'--t':archived ? 'var(--good)' : 'var(--warm)'}"
              >{{ pending ? '待确认' : archived ? '已确认' : '设计草稿' }}</span>
            </div>
            <small>共用版本 · {{ form.styles.length }} 款 尺寸按款式标注</small>
            <label class="nfield">
              <span>材料与工艺</span>
              <textarea
                v-model="form.materials"
                :disabled="!editable"
                rows="3"
                maxlength="2000"
                placeholder="写清材料、尺寸、加工方法和允许误差"
              />
            </label>
            <label class="nfield">
              <span>细节要求</span>
              <textarea
                v-model="form.details"
                :disabled="!editable"
                rows="2"
                maxlength="2000"
                placeholder="列出需要特别注意和实拍验收的部位"
              />
            </label>
            <div class="nl">
              <button
                type="button"
                class="nfilebutton"
                @click="panel = 'draw'"
              >
                <DeskIcon name="design" />{{ editable ? form.previews.length ? '更新设计图' : '上传尺寸图' : '查看图纸' }}
              </button>
              <button
                type="button"
                class="nlink nsmall"
                @click="panel = 'files'"
              >
                <DeskIcon name="link" />源稿与说明书{{ form.sources.length ? ' · ' + form.sources.length : '' }}
              </button>
            </div>
            <details
              ref="instructionDetails"
              :open="editable&&!form.sources.length&&!confirmed"
            >
              <summary>改款方向、源稿与验收要求</summary>
              <label
                v-if="!form.sources.length && editable"
                class="nfield"
              >
                <span>无需源稿的原因</span>
                <input
                  v-model="form.reason"
                  maxlength="1000"
                  placeholder="如工厂可直接按图制作"
                >
              </label>
              <p>{{ project.document.goal || project.document.analysis?.improvement || '确认开发资料后，在这里查看改款方向。' }}</p>
              <label
                v-if="form.description||editable"
                class="nfield"
              >
                <span>设计说明</span>
                <textarea
                  v-model="form.description"
                  maxlength="2000"
                  rows="2"
                  :disabled="!editable"
                  placeholder="记录结构、改版和制作要点"
                />
              </label>
              <p
                v-for="r in [...form.specifications,...form.inherited]"
                :key="r.id"
              >
                {{ r.name }} {{ r.value }}
              </p>
              <p v-if="!form.sources.length && form.reason && !editable">
                无需源稿的原因 {{ form.reason }}
              </p>
              <button
                type="button"
                class="nlink nsmall"
                @click="emit('navigate','analysis',selectedId)"
              >
                查看来源与风险 <DeskIcon name="next" />
              </button>
            </details>
            <small v-if="inUse && inUse.id !== confirmed?.id">
              本款在用图纸 V{{ inUse.sequence }}，重新下发前保持原版。
            </small>
            <p
              v-if="error"
              role="alert"
              class="design-error"
            >
              {{ error }}
            </p>
            <p
              v-else-if="notice&&!notice.includes('草图')"
              role="status"
              class="design-notice"
            >
              {{ notice }}
            </p>
            <div
              v-if="canWrite"
              class="nl npush"
            >
              <button
                v-if="pending"
                type="button"
                class="nplain nsmall"
                :disabled="busy"
                @click="publish('withdraw')"
              >
                撤回修改
              </button>
              <button
                v-else-if="!archived"
                type="button"
                class="nplain nsmall"
                :disabled="busy || !dirty"
                @click="publish('save')"
              >
                保存草稿
              </button>
              <button
                v-if="!ready"
                type="button"
                class="nsolid sampling-action ngrow"
                @click="emit('navigate','analysis',selectedId)"
              >
                先确认开发资料
              </button>
              <button
                v-else-if="!pending || reviewer"
                type="button"
                class="nsolid sampling-action ngrow"
                :disabled="busy"
                @click="publish('confirm')"
              >
                <DeskIcon :name="archived ? 'send' : 'sampling'" />
                {{ busy ? '正在保存…' : archived ? '选择款式打样' : reviewer ? '确认图纸 V' + version : '提交图纸确认' }}
              </button>
              <small v-else>等待审核人员确认。</small>
            </div>
            <button
              v-if="confirmed"
              type="button"
              class="nlink nsmall"
              @click="emit('navigate','listing',selectedId)"
            >
              <DeskIcon name="listing" />同时准备上架素材
            </button>
          </div>
        </section>
      </div>
      <div
        class="nfilm"
        aria-label="预览款式"
      >
        <button
          v-for="{s,file,label,tone} in tiles"
          :key="s.id"
          type="button"
          class="nstyle"
          :aria-pressed="s.id === selectedId"
          @click="selectStyle(s.id)"
        >
          <span class="nmini">
            <DevelopmentImage
              v-if="file"
              :project="project.id"
              :file="file"
              :alt="s.name"
            />
            <i
              v-else
              class="nswatch"
              :style="{'--tone':shade(s)}"
            />
          </span>
          <span class="ngrow">
            <strong>{{ shortName(s) }}</strong><small>{{ s.size }}</small>
            <span
              class="nstext"
              :style="{'--t':'var(--' + tone + ')'}"
            >
              <i class="ndot" />{{ label }}
            </span>
          </span>
          <DeskIcon
            v-if="s.id === selectedId"
            name="next"
            :size="14"
          />
        </button>
      </div>
    </div>
    <AccessDialog
      v-if="panel === 'codex'"
      title="AI 设计图纸与核查"
      :busy="!!codex?.busy"
      wide
      @close="panel = ''"
    >
      <CodexTasks
        v-if="savedStyle && selectedId"
        ref="codex"
        kind="design"
        embedded
        :project-id="project.id"
        :style-id="selectedId"
        :revision="project.revision"
        :values="designInputs"
        :labels="{drawing:'设计草图',description:'设计说明',materials:first,details:second}"
        :file-ids="designFiles"
        :readonly="!editable"
        @apply="applySuggestions"
      />
    </AccessDialog>
    <AccessDialog
      v-if="panel === 'confirm'"
      :title="(reviewer ? '确认图纸 V' : '提交图纸 V') + version"
      :busy="busy"
      @close="panel = ''"
    >
      <div class="design-check">
        <strong>{{ selected?.name }} · 共用版本 · {{ form.styles.length }} 款</strong>
        <p
          v-for="(r,index) in checkRequirements"
          :key="r.name+index"
        >
          {{ r.name }} {{ r.value }}
        </p>
        <div class="design-check-grid">
          <figure
            v-for="id in previews"
            :key="id"
          >
            <DevelopmentImage
              :project="project.id"
              :file="id"
              :alt="drawingLabel(current,id,form.dimensions)"
            />
            <figcaption>{{ drawingLabel(current,id,form.dimensions) }}</figcaption>
          </figure>
        </div>
        <p v-if="!previews.length">
          本款暂无适用图纸，请核对图纸的款式范围。
        </p>
        <small>图纸将成为后续下发的共用版本。在制款继续使用本轮的版本，只有重新下发的款式会换图。</small>
      </div>
      <template #footer>
        <button
          type="button"
          class="secondary-action"
          :disabled="busy"
          @click="panel = ''"
        >
          返回检查
        </button>
        <button
          type="button"
          class="primary-action"
          :disabled="busy"
          @click="publish('confirm', true)"
        >
          {{ reviewer ? '确认并选款打样' : '提交图纸确认' }}
        </button>
      </template>
    </AccessDialog>
    <DesignFiles
      v-if="panel === 'files' || panel === 'draw'"
      :source="panel === 'files'"
      :bundle="current"
      :editable="editable"
      :previews="form.previews"
      :sources="form.sources"
      :dimensions="form.dimensions"
      :reason="form.reason"
      @close="panel = ''"
      @refreshed="current = $event; emit('changed')"
      @apply="applyFiles"
    />
    <AccessDialog
      v-if="panel === 'styles'"
      title="管理项目款式"
      @close="panel = ''"
    >
      <section class="sampling-ui">
        <div
          v-for="s in variants"
          :key="s.id"
          class="sampling-option"
          :class="{'is-selected': editing === s.id}"
        >
          <span
            class="sampling-swatch"
            :style="{backgroundColor:shade(s)}"
          />
          <strong class="sampling-grow">{{ s.name }}</strong>
          <span
            v-if="locked(s)"
            class="sampling-badge"
          >已下发</span>
          <button
            v-else-if="editable"
            type="button"
            class="sampling-link"
            @click="editVariant(s)"
          >
            编辑
          </button>
        </div>
        <template v-if="editable">
          <div class="sampling-row sampling-stage">
            <h3 class="sampling-grow">
              {{ editing ? '编辑款式' : '增加款式' }}
            </h3>
            <button
              v-if="editing"
              type="button"
              class="sampling-link"
              @click="editVariant()"
            >
              ＋ 增加款式
            </button>
          </div>
          <div
            class="sampling-row"
            aria-label="常用颜色"
          >
            <button
              v-for="c in colors"
              :key="c.hex"
              type="button"
              class="sampling-secondary"
              :aria-pressed="color === c.hex"
              @click="color = c.hex; extra = c.name"
            >
              <span
                class="sampling-swatch"
                :style="{backgroundColor:c.hex,width:'18px',height:'18px'}"
              />{{ c.name }}
            </button>
          </div>
          <label>颜色或款式名称
            <input
              v-model="extra"
              class="sampling-input"
              maxlength="120"
              placeholder="可直接输入其他颜色或款式名称"
              @input="color = ''"
              @keydown.enter.prevent="addStyle"
            >
          </label>
          <div class="sampling-row">
            <label class="sampling-grow">长度（cm）
              <input
                v-model.trim="length"
                class="sampling-input"
                inputmode="decimal"
                placeholder="选填，如 153"
              >
            </label>
            <label class="sampling-grow">宽度（cm）
              <input
                v-model.trim="width"
                class="sampling-input"
                inputmode="decimal"
                placeholder="选填，如 103"
              >
            </label>
          </div>
          <small>共用图纸只需上传一次。已下发款式不改名，改颜色或尺寸请新增款式。</small>
          <p
            v-if="duplicate"
            class="sampling-error"
          >
            已有相同名称的款式。
          </p>
          <p
            v-else-if="nextName.length > 120"
            class="sampling-error"
          >
            款式名称和尺寸合计不超过 120 个字。
          </p>
          <p
            v-else-if="(length || width) && extra.trim() && !canAdd"
            class="sampling-error"
          >
            请同时填写有效的长和宽，最多两位小数。
          </p>
        </template>
        <p v-else>
          {{ pending ? '请先撤回待确认图纸，在草稿中增加款式。' : '当前项目只读，需在可编辑的设计草稿中增加款式。' }}
        </p>
      </section>
      <template #footer>
        <button
          type="button"
          class="secondary-action"
          @click="panel = ''"
        >
          关闭
        </button>
        <button
          v-if="editable"
          type="button"
          class="primary-action"
          :disabled="!canAdd"
          @click="addStyle"
        >
          {{ editing ? '更新款式' : '新增款式' }}
        </button>
      </template>
    </AccessDialog>
    <SamplingIssue
      v-if="panel === 'issue' && confirmed"
      :bundle="current"
      :design="confirmed"
      :style-id="selectedId"
      :writable="canWrite"
      @close="panel = ''"
      @issued="issued"
    />
  </section>
</template>

<style scoped>
.design-container{min-width:0}
.ndx.design-studio{display:grid;grid-template-columns:minmax(0,1fr);gap:12px;background:transparent;border:0;border-radius:0;overflow:visible}
.design-studio .nblueprint{min-width:0}
.design-studio .nidentity,.design-studio .nfilm .ngrow{overflow-wrap:anywhere;white-space:normal}
.design-studio .nreview .nanswer{gap:10px}
.design-studio .nreview details{font-size:12px;color:var(--mid)}
.design-studio .nreview summary{cursor:pointer}
.design-studio .nreview details p{white-space:pre-wrap;margin-top:5px}
.ndx.design-studio .nblueprint button.design-codex{color:#f6f5ff;background:#4d4eae;border:1px solid #9193ef;margin-left:auto;font-weight:600;gap:6px}
.ndx.design-studio .nblueprint button.design-codex:hover{background:#6464c7}
.design-studio .nblueprint small[role=status]{color:#c5efea}
.design-studio .design-error{color:var(--red)}
.design-studio .design-notice{color:var(--good)}
.design-studio .nfilm .nmini :deep(.dev-image){min-height:0}
.design-studio .nfilm .nmini .nswatch{width:26px;height:26px;border-radius:7px}
.design-studio .nblueprint :deep(.sampling-gallery){grid-template-rows:minmax(240px,1fr) auto;flex:1}
.design-studio .nblueprint :deep(.sampling-drawing),
.design-studio .nblueprint :deep(.sampling-empty){
  background-color:transparent;
  background-image:linear-gradient(90deg,#9dbec513 1px,transparent 1px),linear-gradient(#9dbec513 1px,transparent 1px),radial-gradient(ellipse at 46% 46%,#88b6c017,transparent 70%);
  background-size:24px 24px,24px 24px,100% 100%;color:var(--dust);border:0;flex:1
}
.design-studio .nblueprint :deep(.sampling-drawing .mark-surface),
.design-studio .nblueprint :deep(.sampling-drawing .mark-surface:not(:disabled):hover){padding:0;min-height:0;background:transparent;border-radius:0}
.design-studio .nblueprint :deep(.sampling-empty .nplain){color:var(--chalk);border-color:#ffffff35;background:#ffffff0f}
.design-studio .nblueprint :deep(.sampling-art-name),
.design-studio .nblueprint :deep(.sampling-zoom){color:var(--chalk);background:#223745e6;border:0;padding:6px 9px;border-radius:7px}
.design-studio .nblueprint :deep(.sampling-zoom){position:absolute;top:10px;right:10px;min-height:30px;width:30px;padding:0}
.design-studio .nblueprint :deep(.sampling-strip){justify-content:center}
.design-studio .nblueprint :deep(.sampling-strip>button){background:#ffffff0f;color:var(--dust);padding:5px 9px 5px 5px;max-width:180px;gap:6px;font-size:12px}
.design-studio .nblueprint :deep(.sampling-strip>button[aria-pressed=true]),
.design-studio .nblueprint :deep(.sampling-strip>button:hover){background:#ffffff25;color:var(--chalk)}
.design-studio .nblueprint :deep(.sampling-mini){width:40px;height:32px}
.design-check{display:grid;gap:12px;overflow-wrap:anywhere}
.design-check p{margin:0;white-space:pre-wrap}
.design-check-grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(124px,100%),1fr));gap:10px}
.design-check-grid figure{margin:0;min-width:0}
.design-check-grid :deep(.dev-image){height:115px;border-radius:8px}
.design-check-grid figcaption{font-size:12px;margin-top:4px}
@container(max-width:710px){
  .design-studio .nlab,.design-studio .nfilm{grid-template-columns:minmax(0,1fr)}
}
</style>
