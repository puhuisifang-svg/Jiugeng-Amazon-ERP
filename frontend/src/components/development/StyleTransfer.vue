<script setup lang="ts">
import {computed,getCurrentInstance,ref,watch} from 'vue'
import {domainApi,type ProductDetailDto} from '@/api/domain'
import {createHandover,type Handover,type HandoverInput} from '@/api/developmentHandover'
import {type Bundle,fileCategories} from '@/api/visualDevelopment'
import {session} from '@/state/session'
import {createRequestId} from '@/utils/requestId'
import {vSingleSelect} from '@/directives/singleSelect'
import AccessDialog from '@/components/AccessDialog.vue'
import DevelopmentImage from './DevelopmentImage.vue'
import AssetIcon from './AssetIcon.vue'
import {progress,shade} from './deskProgress'
import {marketName} from './assetMarkets'
import '@/styles/assetVault.css'

const props=defineProps<{bundle:Bundle;styleId:string;rows:Handover[];writable:boolean}>()
const emit=defineEmits<{done:[row:Handover];samples:[];pick:[id:string]}>()
const showPicker=!!getCurrentInstance()?.vnode.props?.onPick
const project=computed(()=>props.bundle.project),style=computed(()=>project.value.document.styles.find(s=>s.id===props.styleId))
const saved=ref<Handover>()
const receipts=computed(()=>saved.value&&!props.rows.some(r=>r.id===saved.value?.id)?[...props.rows,saved.value]:props.rows)
const receipt=computed(()=>receipts.value.find(r=>r.styleId===props.styleId))
const accepted=(id:string)=>props.bundle.records.find(e=>e.kind==='SAMPLE'&&e.state==='REVIEWED'&&e.id===project.value.document.finalSamples?.[id]&&e.document.results?.some(r=>r.styleId===id&&r.final&&r.conclusion==='PASS'))
const final=computed(()=>accepted(props.styleId))
const design=computed(()=>props.bundle.records.find(e=>e.kind==='DESIGN'&&['CONFIRMED','HISTORICAL'].includes(e.state)&&e.id===final.value?.document.designId))
const photos=computed(()=>final.value?.document.results?.find(r=>r.styleId===props.styleId)?.photoIds||[])
const relevant=computed(()=>props.bundle.files.filter(f=>!f.styleId||f.styleId===props.styleId))
const drawings=computed(()=>relevant.value.filter(f=>f.category==='DESIGN'&&design.value?.document.previewIds?.includes(f.id)))
const dimensions=computed(()=>{
 const ids=design.value?.document.dimensionIds
 if(Array.isArray(ids))return drawings.value.filter(f=>ids.includes(f.id))
 const first=design.value?.document.previewIds?.find(id=>drawings.value.some(f=>f.id===id))
 return drawings.value.filter(f=>f.id===first)
})
const images=computed(()=>relevant.value.filter(f=>f.mediaType.startsWith('image/')&&(f.category==='PRODUCT'||f.category==='SAMPLE'&&photos.value.includes(f.id)||drawings.value.some(d=>d.id===f.id))))
const canEnter=computed(()=>session.canAccess(['samples.write']))
const canCreate=computed(()=>props.writable&&session.canAccess(['products.write']))
const ongoing=computed(()=>progress(props.bundle,receipts.value))
const statusFor=(id:string)=>ongoing.value.find(s=>s.id===id)?.status||'未下发'
const choices=computed(()=>project.value.document.styles.map(s=>{
 const row=receipts.value.find(r=>r.styleId===s.id)
 const sample=accepted(s.id)
 const file=row?.mainFileId||sample?.document.results?.find(r=>r.styleId===s.id)?.photoIds[0]||props.bundle.files.find(f=>f.category==='PRODUCT'&&f.styleId===s.id)?.id||ongoing.value.find(t=>t.id===s.id)?.design?.document.previewIds?.find(id=>props.bundle.files.some(f=>f.id===id&&(!f.styleId||f.styleId===s.id)))
 return {...s,file,tag:row?row.sampleRemoved?'已移除':row.locationCode||'样品待入库':sample?'验收合格':statusFor(s.id)}
}))
const inspected=ref(''), choosingCover=ref(false)
const mode=ref('new'),main=ref(''),name=ref(''),skuName=ref(''),code=ref(''),location=ref(''),parentId=ref(''),skuId=ref(''),search=ref(''),includeDesign=ref(true),includeListing=ref(true)
const viewed=computed(()=>images.value.find(f=>f.id===inspected.value)?.id||main.value)
const products=ref<ProductDetailDto[]>([]),busy=ref(false),loading=ref(false),error=ref(''),pending=ref<HandoverInput>()
const review=ref(false),inventory=ref(false),zoom=ref(''),reviewRevision=ref(0)
const parent=computed(()=>products.value.find(p=>p.id===parentId.value))
const matches=computed(()=>products.value.filter(p=>p.id===parentId.value||[p.productCode,p.productName,...p.variants.map(s=>s.skuCode)].join(' ').toLowerCase().includes(search.value.trim().toLowerCase())))
const variants=computed(()=>parent.value?.variants.filter(s=>s.status==='ACTIVE'&&!receipts.value.some(r=>r.skuId===s.id))||[])
const lockedParent=computed(()=>receipts.value[0])
const target=computed(()=>mode.value==='new'?name.value.trim():parent.value?.productName||lockedParent.value?.productName)
const skuLabel=computed(()=>mode.value==='link'?variants.value.find(s=>s.id===skuId.value)?.skuCode:code.value.trim()||'自动分配')
const marketText=computed(()=>[...new Set(props.bundle.records.filter(e=>e.kind==='LISTING'&&e.document.styleId===props.styleId).map(e=>marketName(String(e.document.market||'US'))))].join('、'))
const filesToSend=computed(()=>[
 {title:'定样实拍与尺寸图',files:relevant.value.filter(f=>photos.value.includes(f.id)||dimensions.value.includes(f)||f.id===main.value)},
 {title:'设计与生产资料',files:relevant.value.filter(f=>f.id!==main.value&&(f.category==='HANDOVER'||design.value?.document.sourceIds?.includes(f.id)||drawings.value.includes(f)&&!dimensions.value.includes(f)))},
 {title:'上架素材',files:relevant.value.filter(f=>f.category==='PRODUCT'&&f.id!==main.value)},
])
const fileName=(id:string)=>props.bundle.files.find(f=>f.id===id)?.name
watch(mode,next=>{skuId.value='';if(next==='link'||next==='add'&&!lockedParent.value)void load()})
async function load(){
 if(products.value.length||loading.value||!canCreate.value||!final.value||receipt.value)return
 loading.value=true;error.value=''
 try{products.value=(await domainApi.products()).items.filter(p=>p.status==='ACTIVE')}
 catch{error.value='产品列表加载失败，请重试。'}finally{loading.value=false}
}
watch(()=>project.value.id,()=>{saved.value=undefined})
watch(()=>[project.value.id,props.styleId,lockedParent.value?.productId,final.value?.id].join('/'),()=>{
 inspected.value='';choosingCover.value=false
 mode.value=lockedParent.value?'add':'new'
 parentId.value=lockedParent.value?.productId||'';name.value=project.value.title;skuName.value=style.value?.name||''
 main.value=images.value.find(f=>photos.value.includes(f.id))?.id||images.value[0]?.id||''
 location.value=skuId.value=code.value=search.value=error.value=zoom.value='';pending.value=undefined
 includeDesign.value=includeListing.value=true;review.value=inventory.value=false
},{immediate:true})
const valid=computed(()=>canCreate.value&&!receipt.value&&design.value&&images.value.some(f=>f.id===main.value)&&photos.value.length&&dimensions.value.length&&(mode.value==='new'?name.value.trim():parentId.value)&&(mode.value==='link'?variants.value.some(s=>s.id===skuId.value):skuName.value.trim()))
async function submit(){
 if(!valid.value||busy.value||!design.value||!final.value)return
 if(reviewRevision.value!==project.value.revision){review.value=false;error.value='项目已更新，请重新核对本款交接信息。';return}
 const input:HandoverInput={requestId:createRequestId(),revision:project.value.revision,styleId:props.styleId,designId:design.value.id,sampleId:final.value.id,mainFileId:main.value,includeDesign:includeDesign.value,includeListing:includeListing.value,locationCode:canEnter.value?location.value.trim():'',...(mode.value==='new'?{productName:name.value.trim()}:{productId:parentId.value}),...(mode.value==='link'?{skuId:skuId.value}:{skuName:skuName.value.trim(),skuCode:code.value.trim()})}
 const key=(v:HandoverInput)=>JSON.stringify({...v,requestId:''})
 if(pending.value&&key(pending.value)===key(input))input.requestId=pending.value.requestId
 busy.value=true;pending.value=input;error.value=''
 try{const row=await createHandover(project.value.id,input);saved.value=row;pending.value=undefined;review.value=false;emit('done',row)}
 catch(e){error.value=e instanceof Error?e.message:'交接失败，请重试'}finally{busy.value=false}
}
</script>
<template>
  <div class="jg-vault">
    <div class="transfer-workspace">
      <section class="paper">
        <nav
          v-if="showPicker"
          class="stageSwitch transfer-switch"
          aria-label="按款式交接"
        >
          <button
            v-for="s in choices"
            :key="s.id"
            :disabled="busy"
            :aria-pressed="styleId===s.id"
            @click="emit('pick',s.id)"
          >
            <span
              class="transfer-color"
              :style="{backgroundColor:shade(s)}"
            />
            <b>{{ s.name }}</b>
            <small>{{ s.tag }}</small>
          </button>
        </nav>
        <div class="sectionTitle between">
          <div class="col tight">
            <div class="row">
              <h1>{{ receipt?'交接回执':final?'定样交接':'等待验收' }}</h1><span :class="['pill',receipt?'ok':final?'warn':'info']">{{ receipt?'已交接':final?'待定样交接':statusFor(styleId) }}</span>
            </div>
          </div>
          <RouterLink
            v-if="session.canAccess(['products.read'])"
            class="link"
            :to="{name:'products'}"
          >
            产品管理 ↗
          </RouterLink>
        </div>
        <div class="inner col">
          <template v-if="receipt">
            <div class="between">
              <h2>{{ receipt.styleName||style?.name }}</h2><span :class="['pill',receipt.locationCode?'ok':'warn']">{{ receipt.sampleRemoved?'样品已移除':receipt.locationCode?'已建档 · 已入库':'已建档 · 待入库' }}</span>
            </div>
            <div class="handLayout">
              <div class="col">
                <button
                  v-if="receipt.mainFileId"
                  class="bigimg"
                  aria-label="查看交接封面"
                  @click="zoom=receipt.mainFileId"
                >
                  <span class="art"><DevelopmentImage
                    :project="project.id"
                    :file="receipt.mainFileId"
                    alt="交接封面"
                  /></span>
                </button><small>交接封面 · {{ fileName(receipt.mainFileId) }}</small>
                <div class="strip">
                  <button
                    v-for="id in [...(receipt.dimensionFileIds||[]),...(receipt.photoIds||[])]"
                    :key="id"
                    class="tile"
                    @click="zoom=id"
                  >
                    <span class="art"><DevelopmentImage
                      :project="project.id"
                      :file="id"
                    /></span>
                    <span class="tn">{{ receipt.photoIds.includes(id)?'定样实拍':'尺寸图' }}</span>
                  </button>
                </div>
              </div>
              <div class="col">
                <div class="review">
                  <div class="receipt">
                    <dt>产品父体</dt><dd>{{ receipt.productName }}</dd>
                  </div>
                  <div class="receipt">
                    <dt>SKU</dt><dd>{{ receipt.skuCode }} · {{ receipt.skuName }}</dd>
                  </div>
                  <div class="receipt">
                    <dt>验收批次</dt><dd>图纸 V{{ receipt.designVersion }} · 第 {{ receipt.sampleRound }} 轮</dd>
                  </div>
                  <div class="receipt">
                    <dt>定样交接</dt><dd>定样实拍与尺寸图{{ receipt.includeDesign?'、设计与生产资料':'' }}</dd>
                  </div>
                  <div class="receipt">
                    <dt>上架素材</dt><dd>{{ receipt.includeListing?'作为草稿带入，后续独立核定':'未随本次交接' }}</dd>
                  </div>
                  <div class="receipt">
                    <dt>样品库位</dt><dd>{{ receipt.sampleRemoved?'样品已移除':receipt.locationCode||'待入库' }}</dd>
                  </div>
                </div>
                <div class="notice">
                  这里保留交接时的资料。产品换图或更新图纸后仍可回看。
                </div>
                <div class="receipt-actions">
                  <RouterLink
                    v-if="session.canAccess(['products.read'])"
                    class="pri"
                    :to="{name:'products',query:{library:receipt.skuCode}}"
                  >
                    查看产品资料
                  </RouterLink>
                  <RouterLink
                    v-if="!receipt.sampleRemoved&&session.canAccess(['samples.read'])"
                    class="btnx"
                    :to="{path:'/samples',query:{handoverId:receipt.id,...(receipt.sampleLocationId?{sampleSku:receipt.skuCode}:{pendingSku:receipt.skuCode})}}"
                  >
                    {{ receipt.sampleLocationId||!canEnter?'查看样品登记':'补充库位' }}
                  </RouterLink>
                </div>
              </div>
            </div>
          </template>
          <div
            v-else-if="!final||!design"
            class="handLayout"
          >
            <span class="art full"><DevelopmentImage
              :project="project.id"
              :file="choices.find(s=>s.id===styleId)?.file||relevant.find(f=>f.category==='PRODUCT')?.id||project.document.coverId"
            /></span>
            <div class="col">
              <h2>{{ style?.name }}</h2><p>本款还没有合格的最终样品。验收通过后即可建档，其他款式可独立交接。</p><div>
                <button
                  class="lightx"
                  @click="emit('samples')"
                >
                  查看打样验收 →
                </button>
              </div>
            </div>
          </div>
          <div
            v-else-if="!canCreate"
            class="notice"
          >
            交接需要开发、验收和产品维护权限，项目须在开发中。
          </div>
          <fieldset
            v-else
            class="col"
            :disabled="busy"
          >
            <div class="between">
              <div class="row">
                <h2>{{ style?.name }}</h2><span class="pill ok">验收合格</span>
              </div><small>图纸 V{{ design.sequence }} · 第 {{ final.document.round || final.sequence }} 轮</small>
            </div>
            <div class="handLayout">
              <div class="col">
                <div class="between">
                  <h3>本款资料</h3><small>{{ images.length }} 张</small>
                </div>
                <button
                  v-if="viewed"
                  class="bigimg"
                  aria-label="查看识别图大图"
                  @click="zoom=viewed"
                >
                  <span class="art"><DevelopmentImage
                    :project="project.id"
                    :file="viewed"
                    original
                  /></span><span class="expand"><AssetIcon name="expand" /></span>
                </button>
                <div class="strip">
                  <button
                    v-for="f in images"
                    :key="f.id"
                    class="tile"
                    :aria-pressed="viewed===f.id"
                    @click="inspected=f.id"
                  >
                    <span class="art"><DevelopmentImage
                      :project="project.id"
                      :file="f.id"
                      :alt="f.name"
                    /></span>
                    <span class="tn"><span
                      class="clip"
                      :title="f.name"
                    >{{ dimensions.includes(f)?'尺寸图':fileCategories[f.category] }} · {{ f.name }}</span></span>
                    <span
                      v-if="main===f.id"
                      class="tick"
                    >✓</span>
                  </button>
                </div>
                <div class="between">
                  <small class="fill">{{ mode==='link'?'交接封面':'ERP 识别图' }} · {{ fileName(main)||'未选择' }}</small>
                  <button
                    class="link"
                    :disabled="!images.length"
                    @click="choosingCover=true"
                  >
                    <AssetIcon name="gallery" />选择封面
                  </button>
                </div>
                <small>{{ mode==='link'?'只设置本次交接封面，保留已有 SKU 的 ERP 识别图。':'供产品列表与仓库识别。亚马逊主图可单独维护。' }}</small>
              </div>
              <div class="col transfer-form">
                <div class="between">
                  <h3>产品与 SKU</h3><span class="pill vio">{{ mode==='new'?'新建父体':mode==='add'?'沿用父体':'沿用 SKU' }}</span>
                </div>
                <div class="options">
                  <button
                    v-if="!lockedParent"
                    :aria-pressed="mode==='new'"
                    @click="mode='new'"
                  >
                    创建新父体
                  </button>
                  <button
                    :aria-pressed="mode==='add'"
                    @click="mode='add'"
                  >
                    已有父体加款
                  </button>
                  <button
                    :aria-pressed="mode==='link'"
                    @click="mode='link'"
                  >
                    关联已有 SKU
                  </button>
                </div>
                <label
                  v-if="mode==='new'"
                  class="field"
                ><span>父体名称</span><input
                  v-model="name"
                  maxlength="180"
                ></label>
                <div
                  v-else-if="lockedParent"
                  class="notice"
                >
                  <small>沿用本项目父体</small><h3>{{ lockedParent.productName }}</h3>
                </div>
                <template v-else>
                  <label class="field"><span>查找父体</span><input
                    v-model="search"
                    type="search"
                    placeholder="产品名称、编码或 SKU"
                    @input="parentId='';skuId=''"
                  ></label>
                  <label class="field"><span>产品父体</span><select
                    v-model="parentId"
                    v-single-select
                    @change="skuId=''"
                  >
                    <option value="">{{ loading?'正在加载…':'请选择父体' }}</option>
                    <option
                      v-for="p in matches"
                      :key="p.id"
                      :value="p.id"
                    >{{ p.productName }} · {{ p.productCode }}</option>
                  </select></label>
                </template>
                <label
                  v-if="mode==='link'"
                  class="field"
                ><span>匹配 SKU</span>
                  <select
                    v-model="skuId"
                    v-single-select
                  ><option value="">{{ loading?'正在加载…':'选择未关联的子体' }}</option><option
                    v-for="s in variants"
                    :key="s.id"
                    :value="s.id"
                  >{{ s.skuCode }} · {{ s.variantName }}</option></select>
                </label>
                <div
                  v-else
                  class="sku-fields"
                >
                  <label class="field"><span>子体名称</span><input
                    v-model="skuName"
                    maxlength="180"
                  ></label>
                  <label class="field"><span>SKU 编码</span><input
                    v-model="code"
                    maxlength="80"
                    placeholder="留空自动分配"
                  ></label>
                </div>
                <label
                  v-if="canEnter"
                  class="field"
                ><span>样品库位（选填）</span><input
                  v-model="location"
                  maxlength="80"
                  placeholder="例如 A-03-05"
                ></label>
                <small>{{ canEnter?'暂不填写就先建档，样品进入「待入库」。':'交接后由样品管理员登记库位。' }}</small>
                <div class="section transfer-checklist">
                  <div class="between">
                    <h3>交接清单</h3><button
                      class="link"
                      @click="inventory=true"
                    >
                      查看明细
                    </button>
                  </div>
                  <div class="setline">
                    <div>
                      <label class="check"><input
                        type="checkbox"
                        checked
                        disabled
                      ><b>定样实拍与尺寸图</b></label><small>保留本轮实拍 {{ photos.length }} 张与图纸 V{{ design.sequence }}</small>
                    </div><span class="pill ok">随款归档</span>
                  </div>
                  <div class="setline">
                    <div>
                      <label class="check"><input
                        v-model="includeDesign"
                        type="checkbox"
                      ><b>设计与生产资料</b></label><small>工艺要求、源稿、说明书与包装示意</small>
                    </div><span class="pill info">{{ includeDesign?'关联共用资料':'留在项目' }}</span>
                  </div>
                  <div class="setline">
                    <div>
                      <label class="check"><input
                        v-model="includeListing"
                        type="checkbox"
                      ><b>{{ marketText }}上架素材</b></label><small>自有产品图、站点文案与视频脚本，保留已有站点资料</small>
                    </div><span class="pill warn">{{ includeListing?'草稿待核对':'留在项目' }}</span>
                  </div>
                </div>
                <div class="why">
                  竞品参考图、风险核查和未采用的设计留在开发项目。上架草稿不会阻止建档。
                </div>
                <p
                  v-if="!photos.length||!dimensions.length"
                  class="note warn"
                >
                  缺少本款定样实拍或确认图纸，请先核对本轮打样依据。
                </p>
                <p
                  v-if="error"
                  class="note danger"
                  role="alert"
                >
                  {{ error }} <button
                    v-if="!products.length&&mode!=='new'"
                    class="link"
                    @click="load"
                  >
                    重试加载
                  </button>
                </p>
                <div class="between">
                  <small>仅处理「{{ style?.name }}」，其他款式不变。</small><button
                    class="pri"
                    :disabled="!valid"
                    @click="error='';reviewRevision=project.revision;review=true"
                  >
                    核对交接单 →
                  </button>
                </div>
              </div>
            </div>
          </fieldset>
        </div>
      </section>
    </div>
    <AccessDialog
      v-if="choosingCover"
      title="选择封面"
      wide
      @close="choosingCover=false"
    >
      <div class="jg-vault cover-gallery">
        <button
          v-for="f in images"
          :key="f.id"
          class="tile"
          :aria-pressed="main===f.id"
          @click="main=f.id;inspected=f.id;choosingCover=false"
        >
          <span class="art"><DevelopmentImage
            :project="project.id"
            :file="f.id"
            :alt="f.name"
          /></span>
          <span class="tn"><span
            class="clip"
            :title="f.name"
          >{{ dimensions.includes(f)?'尺寸图':fileCategories[f.category] }} · {{ f.name }}</span></span>
          <span
            v-if="main===f.id"
            class="tick"
          >✓</span>
        </button>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="inventory"
      title="本款交接明细"
      @close="inventory=false"
    >
      <div class="jg-vault col">
        <div
          v-for="(group,i) in filesToSend"
          :key="group.title"
          class="col tight"
        >
          <div class="between">
            <h3>{{ group.title }}</h3><span class="pill info">{{ !i||(i===1?includeDesign:includeListing)?'随款交接':'留在项目' }}</span>
          </div>
          <div
            v-for="f in group.files"
            :key="f.id"
            class="line"
          >
            <AssetIcon name="file" />{{ f.name }}
          </div>
          <small v-if="i===1">{{ design?.document.requirements?.length||0 }} 项工艺要求 · {{ design?.document.specifications?.length||0 }} 项规格</small>
          <small v-if="i===2">{{ marketText||'暂无站点文案' }}</small>
        </div>
      </div>
    </AccessDialog>
    <AccessDialog
      v-if="review"
      title="核对定样交接"
      :busy="busy"
      wide
      @close="review=false"
    >
      <div class="jg-vault col">
        <div class="between">
          <h2>{{ style?.name }}</h2><span class="pill ok">验收合格 · 图纸 V{{ design?.sequence }} · 第 {{ final?.document.round || final?.sequence }} 轮</span>
        </div>
        <div class="twocol">
          <div class="col tight">
            <span class="art full"><DevelopmentImage
              :project="project.id"
              :file="main"
              original
            /></span><small>{{ mode==='link'?'交接封面，保留原 SKU 识别图':'ERP 识别图' }} · {{ fileName(main) }}</small>
          </div>
          <div>
            <div class="receipt">
              <dt>{{ mode==='new'?'新建父体':'沿用父体' }}</dt><dd>{{ target }}</dd>
            </div>
            <div class="receipt">
              <dt>{{ mode==='link'?'关联 SKU':'新建 SKU' }}</dt><dd>{{ skuLabel }} {{ mode!=='link'?' · '+skuName:'' }}</dd>
            </div>
            <div class="receipt">
              <dt>样品库位</dt><dd>{{ location.trim()||'稍后补充 · 待入库' }}</dd>
            </div>
            <div class="receipt">
              <dt>正式资料</dt><dd>尺寸图、实拍{{ includeDesign?'、设计与生产资料':'' }}</dd>
            </div>
            <div class="receipt">
              <dt>上架素材</dt><dd>{{ includeListing?'作为草稿带入':'本次不带入' }}</dd>
            </div>
          </div>
        </div>
        <div class="note info">
          确认后生成本款交接记录，可直接查看产品资料和样品登记。其他款式保持不变。
        </div>
        <p
          v-if="error"
          role="alert"
          class="note danger"
        >
          {{ error }}
        </p>
      </div>
      <template #footer>
        <div class="jg-vault panel-foot">
          <button
            class="btnx"
            :disabled="busy"
            @click="review=false"
          >
            返回修改
          </button>
          <button
            class="pri"
            :disabled="busy||!valid"
            @click="submit"
          >
            {{ busy?'正在交接…':'确认建档并交接' }}
          </button>
        </div>
      </template>
    </AccessDialog>
    <AccessDialog
      v-if="zoom"
      :title="fileName(zoom)||'查看交接图片'"
      wide
      @close="zoom=''"
    >
      <div class="jg-vault">
        <div class="art frame">
          <DevelopmentImage
            :project="project.id"
            :file="zoom"
            original
          />
        </div>
      </div>
    </AccessDialog>
  </div>
</template>
<style scoped>
.jg-vault .handLayout label.field{flex:none}
.jg-vault{--action:#365bd6;--solid:#3459d8;--over:#eff3ff}
.jg-vault .transfer-switch button small{margin:0}
.jg-vault .transfer-switch{display:flex;flex-direction:row;align-items:center;gap:8px;flex-wrap:wrap;padding:13px var(--gutter) 0}
.jg-vault .transfer-switch button{padding:7px 10px;border:1px solid var(--line);border-radius:8px;gap:7px}
.jg-vault .transfer-switch button[aria-pressed=true]{background:var(--over);color:var(--action);border-color:#adc1f5}
.jg-vault .transfer-color{flex:none;width:12px;height:12px;border:1px solid #122d431f;border-radius:50%}
.jg-vault .transfer-form{gap:9px}
.jg-vault .transfer-checklist{border:0;background:#f7f9fc;border-radius:10px;padding:10px 12px}
.jg-vault .transfer-checklist .setline{padding:6px 0;gap:8px}
.jg-vault .transfer-form .options{padding:3px;background:#f3f5f9;border-radius:9px;gap:3px}
.jg-vault .transfer-form .options button{border-color:transparent;padding:6px}
.jg-vault .transfer-form .options button[aria-pressed=true]{background:white;border-color:var(--line);box-shadow:0 1px 3px #121d3912}
.jg-vault .receipt-actions{display:grid;gap:9px;text-align:center}
.jg-vault .sku-fields{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px}
.jg-vault.cover-gallery{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,148px),1fr));gap:10px}
.jg-vault.cover-gallery .art{height:125px}
.jg-vault .handLayout .bigimg .art{height:clamp(188px,30cqw,375px)}
@container(min-width:760px){.jg-vault .handLayout{grid-template-columns:minmax(0,1.12fr) minmax(0,1fr);gap:18px}}
@container(max-width:420px){.jg-vault .sku-fields{grid-template-columns:minmax(0,1fr)}}
.jg-vault .handLayout .bigimg{flex:none}
</style>
