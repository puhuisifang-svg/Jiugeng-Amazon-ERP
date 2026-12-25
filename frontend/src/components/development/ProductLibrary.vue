<script setup lang="ts">
import {computed,ref,onMounted,onBeforeUnmount,watch,nextTick} from 'vue'
import {onBeforeRouteLeave} from 'vue-router'
import SkuDocumentsPanel from '@/components/SkuDocumentsPanel.vue'
import {catalogApi} from '@/api/catalog'
import {readLibrary,saveLibrary,libraryBlob,uploadLibrary,downloadBlob,type LibraryFile,type Library,type ListingInput} from '@/api/productLibrary'
import {getProductHandovers,type Handover} from '@/api/developmentHandover'
import type {ProductDetailDto} from '@/api/domain'
import {beijingDateTime} from '@/utils/dateTime'
import {session} from '@/state/session'
import {confirmAction} from '@/state/uiConfirmation'
import {vSingleSelect} from '@/directives/singleSelect'
import AccessDialog from '@/components/AccessDialog.vue'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import AssetIcon from './AssetIcon.vue'
import AssetArtwork from './AssetArtwork.vue'
import {marketName,marketLabel,marketNames} from './assetMarkets'
import '@/styles/assetVault.css'
import LibraryEdit from './LibraryEdit.vue'
import ListingEditor from './ListingEditor.vue'

const props=defineProps<{product:ProductDetailDto;initialSku:string}>()
const emit=defineEmits<{cover:[sku:string,id:string];dirty:[value:boolean];picked:[sku:string]}>()
const lib=ref<Library>(),receipts=ref<Handover[]>([]),sku=ref(''),busy=ref(false),loading=ref(false),error=ref(''),notice=ref(''),dirty=ref(false),tab=ref('gallery'),filter=ref(''),selected=ref<string[]>([]),version=ref(false)
const modal=ref<{mode:'ADD'|'REVISE'|'SCOPE';file?:LibraryFile|undefined}>(),preview=ref<LibraryFile>()
const tabs={gallery:'产品图库',docs:'设计与生产',amz:'亚马逊上架',log:'操作记录'}
const current=computed(()=>props.product.variants.find(v=>v.id===sku.value))
const detail=computed(()=>lib.value?.document.skus?.[sku.value]||{})
const receipt=computed(()=>receipts.value.find(r=>r.skuId===sku.value))
const writable=computed(()=>session.canAccess(['products.write'])&&props.product.status==='ACTIVE'&&current.value?.status==='ACTIVE')
const applies=(f:LibraryFile)=>f.all||f.skus.includes(sku.value)
const files=computed(()=>Object.values(lib.value?.document.files||{}).filter(applies))
const formal=computed(()=>files.value.filter(f=>!f.draft&&!f.historical))
const gallery=computed(()=>{
 const ids=detail.value.order??[]
 const index=(f:LibraryFile)=>{const i=ids.indexOf(f.id);return i<0?Number.MAX_SAFE_INTEGER:i}
 return formal.value.filter(f=>f.media.startsWith('image/')||f.media==='video/mp4').sort((a,b)=>index(a)-index(b))
})
const docs=computed(()=>files.value.filter(f=>!f.draft&&(!f.historical||version.value)&&(!!f.previous||f.historical||!f.media.startsWith('image/')&&f.media!=='video/mp4'||['设计图','尺寸图','工艺说明','说明书','包装资料','交接附件','实拍','源稿'].includes(f.kind))).sort((a,b)=>(b.at||'').localeCompare(a.at||'')))
const available=computed(()=>tab.value==='docs'?docs.value:gallery.value)
const shown=computed(()=>available.value.filter(f=>!filter.value||f.kind===filter.value))
const tags=computed(()=>[...new Set(available.value.map(f=>f.kind))])
const skuLabel=(id:string)=>props.product.variants.find(s=>s.id===id)?.skuCode||'历史款式'
const scope=(f:LibraryFile)=>f.all?'父体通用':f.skus.length===1?'本款专用':f.skus.length+' 款共用'
const erp=computed(()=>current.value?.imageAssetId===detail.value.erpAssetId?detail.value.erp:undefined)
const name=(f:LibraryFile)=>f.name.replace(/[\\/]/g,'_')
const message=(e:unknown)=>e instanceof Error?e.message:'操作失败，请重试'
async function load(){
 loading.value=true;error.value='';notice.value=''
 try{const [data,rows]=await Promise.all([readLibrary(props.product.id),getProductHandovers(props.product.id)]);lib.value=data;receipts.value=rows;selected.value=[];dirty.value=false}
 catch(e){error.value=message(e)}finally{loading.value=false}
}
watch([()=>props.initialSku,()=>props.product.variants],([id,variants])=>{
 const target=variants.find(v=>v.id===id||v.skuCode===id)?.id||variants[0]?.id||''
 if(!sku.value)sku.value=target
 else if(sku.value!==target)void choose(tab.value,target)
},{immediate:true})
watch(()=>dirty.value||busy.value,value=>emit('dirty',value))
function beforeUnload(e:BeforeUnloadEvent){if(dirty.value||busy.value){e.preventDefault();e.returnValue=''}}
onMounted(()=>{window.addEventListener('beforeunload',beforeUnload);void load()})
onBeforeUnmount(()=>{window.removeEventListener('beforeunload',beforeUnload);emit('dirty',false)})
async function leave(){return !busy.value&&(!dirty.value||await confirmAction('上架资料还未保存，确定离开吗？',{unsaved:true}))}
onBeforeRouteLeave(leave)
async function choose(next:string,id=sku.value){if((next===tab.value&&id===sku.value)||!await leave())return;dirty.value=false;filter.value='';selected.value=[];version.value=false;notice.value=error.value='';tab.value=next;sku.value=id;focusId.value='';emit('picked',id);await nextTick()
 if(workspace.value)workspace.value.scrollTop=0
 revealSku()
}
// Keep the selected variant in view without scrolling the outer ERP workspace.
function revealSku(){
 const rail=workspace.value?.querySelector<HTMLElement>('.skus')
 const selected=rail?.querySelector<HTMLElement>('button[aria-pressed=true]')
 if(!rail||!selected||!rail.clientWidth)return
 const box=rail.getBoundingClientRect(),row=selected.getBoundingClientRect()
 const inset=rail.querySelector<HTMLElement>('h3')?.offsetHeight||0
 if(row.top<box.top+inset)rail.scrollTop+=row.top-box.top-inset
 else if(row.bottom>box.bottom)rail.scrollTop+=row.bottom-box.bottom
 if(row.left<box.left)rail.scrollLeft+=row.left-box.left
 else if(row.right>box.right)rail.scrollLeft+=row.right-box.right
}
watch(sku,()=>nextTick(revealSku),{immediate:true})
defineExpose({leave,revealSku})
async function command(action:string,data:object){
 if(!lib.value||busy.value)return false
 busy.value=true;error.value='';notice.value=''
 try{
  lib.value=await saveLibrary(props.product.id,sku.value,lib.value.revision,action,data)
  notice.value=lib.value.events[0]?.detail||'已保存'
  if(action==='ERP_IMAGE'&&detail.value.erpAssetId)emit('cover',sku.value,detail.value.erpAssetId)
  if(action==='LISTING')dirty.value=false
  if(action==='ADD'&&'id' in data&&typeof data.id==='string')focusId.value=data.id
  if(action==='ADD'||action==='SCOPE'){filter.value='';selected.value=[]}
  return true
 }catch(e){error.value=message(e);return false}finally{busy.value=false}
}
async function copyCover(){
 const variant=current.value
 if(!variant||busy.value)return
 busy.value=true;error.value='';notice.value='正在读取原图…'
 try{
  const blob=variant.imageAssetId?await catalogApi.imageBlob(variant.imageAssetId,'original'):await catalogApi.externalImageBlob(variant.imageUrl||'','original')
  const ext=({'image/png':'png','image/webp':'webp','image/jpeg':'jpg'} as Record<string,string>)[blob.type]
  if(!ext)throw new Error('原图格式不支持加入图库，请另行上传 JPG、PNG 或 WebP 原图。')
  const name=variant.skuCode.replace(/[^A-Za-z0-9_-]/g,'_').slice(0,80)+'-ERP.'+ext
  const id=await uploadLibrary(props.product.id,new File([blob],name,{type:blob.type}))
  busy.value=false
  await command('ADD',{id,kind:'产品图',skus:[sku.value],all:false})
 }catch(e){error.value=message(e);notice.value=''}finally{busy.value=false}
}
function open(mode:'ADD'|'REVISE'|'SCOPE',file?:LibraryFile){modal.value={mode,file}}
async function download(items:LibraryFile[]){
 if(!items.length||busy.value)return
 busy.value=true;notice.value=error.value=''
 try{
  if(items.length===1){downloadBlob(await libraryBlob(props.product.id,items[0]!.id),name(items[0]!));return}
  if(items.reduce((n,f)=>n+f.size,0)>250*1024*1024)throw new Error('单次打包超过 250 MB，请减少选择后分批下载。')
  const Zip=(await import('jszip')).default,zip=new Zip()
  for(const [i,f] of items.entries()){notice.value='准备下载 '+(i+1)+' / '+items.length;zip.file((i+1)+'-'+name(f),await libraryBlob(props.product.id,f.id))}
  downloadBlob(await zip.generateAsync({type:'blob'}),(current.value?.skuCode||'产品')+'-资料.zip');notice.value='已打包 '+items.length+' 份资料'
 }catch(e){error.value=message(e);notice.value=''}finally{busy.value=false}
}
const saveListing=(data:ListingInput)=>command('LISTING',data)
const workspace=ref<HTMLElement>(),focusId=ref(''),site=ref('US'),showAll=ref(false)
const chosen=computed(()=>shown.value.find(f=>f.id===focusId.value)||shown.value.find(f=>f.id===erp.value)||shown.value[0])
const eventList=computed(()=>lib.value?.events.filter(e=>showAll.value||e.skuId===sku.value)||[])
const sites=computed(()=>[...new Set([...Object.keys(detail.value.listings||{}),...Object.keys(marketNames)])])
const role=ref<'erp'|'market'>()
const roleName=computed(()=>role.value==='erp'?'ERP 识别图':marketName(site.value)+'主图')
const listing=computed(()=>detail.value.listings?.[site.value])
const canImportListing=computed(()=>writable.value&&!listing.value&&receipt.value?.includeListing===false
 &&session.canAccess(['development.read','development.write','development.review']))
async function importListing(){
 const handoverId=receipt.value?.id,market=site.value
 if(!canImportListing.value||!handoverId||busy.value||dirty.value)return
 if(!await confirmAction('从本款定样交接的开发资料带入'+marketName(market)+'草稿？仅带入该站文案和已选素材，其他站点和 ERP 识别图保持不变。'))return
 if(!canImportListing.value||handoverId!==receipt.value?.id||site.value!==market||dirty.value||tab.value!=='amz')return
 await command('IMPORT_LISTING',{handoverId,market})
}
const roles=(f:LibraryFile)=>[erp.value===f.id?'ERP 识别图':'',...Object.entries(detail.value.listings||{}).filter(([,v])=>v.mainId===f.id).map(([s])=>marketName(s)+'主图')].filter(Boolean)
const prior=computed(()=>files.value.find(f=>f.id===(role.value==='erp'?erp.value:listing.value?.mainId)))
const currentCover=computed(()=>current.value?.imageAssetId||current.value?.imageUrl)
const selectedFiles=computed(()=>shown.value.filter(f=>selected.value.includes(f.id)))
const previewGroup=computed(()=>files.value.filter(f=>f.group===preview.value?.group).sort((a,b)=>b.version-a.version))
const nextDraft=(f:LibraryFile)=>files.value.find(x=>x.previous===f.id&&x.draft)
const mayDownload=(f:LibraryFile)=>f.media!=='application/octet-stream'||session.canAccess(['development.download'])
const affected=(f:LibraryFile)=>f.all?'全部款式，含后续新增款':f.skus.map(skuLabel).join('、')
const batch=ref(false),order=ref<string[]>([]),drag=ref(''),batchDialog=ref<InstanceType<typeof AccessDialog>>()
const arranged=computed(()=>order.value.map(id=>gallery.value.find(f=>f.id===id)).filter((f):f is LibraryFile=>!!f))
const moved=computed(()=>order.value.join('|')!==gallery.value.map(f=>f.id).join('|'))
const position=computed(()=>selected.value.length===1?order.value.indexOf(selected.value[0]!):-1)
function startBatch(){selected.value=[];order.value=gallery.value.map(f=>f.id);batch.value=true}
function toggleSelection(id:string){if(selected.value.includes(id))selected.value=selected.value.filter(x=>x!==id);else selected.value.push(id)}
function move(from:number,to:number){
 if(!writable.value||from<0||to<0||to>=order.value.length||from===to)return
 const [item]=order.value.splice(from,1);if(item)order.value.splice(to,0,item)
}
async function saveOrder(){if(await command('ORDER',{ids:order.value}))batch.value=false}
async function changeRole(){
 const f=chosen.value
 if(!f||!writable.value||!role.value)return
 if(role.value==='erp'){
  if(await command('ERP_IMAGE',{id:f.id}))role.value=undefined
 }else{
  const next=[f.id,...(listing.value?.fileIds||[]).filter(id=>id!==f.id)]
  if(next.length>100){error.value='站点已选 100 份素材。请先在上架资料中取消一份，再更换主图。';return}
  if(await saveListing({market:site.value,fields:{...listing.value?.fields},mainId:f.id,fileIds:next,checked:false,complete:false}))role.value=undefined
 }
}
async function revision(action:'ACTIVATE'|'DISCARD',file:LibraryFile){
 const text=action==='DISCARD'?'确定舍弃 V'+file.version+' 草稿？现有正式版保持不变。':'确认启用 V'+file.version+'？涉及 '+affected(file)+'。旧版留档，已下发的打样单保持不变。'
 if(await confirmAction(text)&&await command(action,{id:file.id}))preview.value=undefined
}
function showModal(mode:'SCOPE'|'REVISE',file:LibraryFile){preview.value=undefined;open(mode,file)}
const overviews=computed(()=>[...(detail.value.specifications||[]),...(detail.value.requirements||[])])
const listingMedia=computed(()=>files.value.filter(f=>!f.draft&&(f.media.startsWith('image/')||f.media==='video/mp4')&&(!f.historical||Object.values(detail.value.listings||{}).some(v=>v.fileIds?.includes(f.id)))))
</script>
<template>
  <section
    ref="workspace"
    class="jg-vault library-pane"
    aria-label="产品资料"
  >
    <div class="library-work">
      <aside class="library-rail">
        <div
          class="skus"
          aria-label="当前款式"
        >
          <h3>产品款式</h3>
          <button
            v-for="s in product.variants"
            :key="s.id"
            :aria-pressed="s.id===sku"
            :disabled="busy"
            :title="s.variantName+' · '+s.skuCode"
            @click="choose(tab,s.id)"
          >
            <span class="thumb"><AuthenticatedCatalogImage
              v-if="s.imageAssetId||s.imageUrl"
              :image-id="s.imageAssetId"
              :image-url="s.imageUrl"
              :alt="s.variantName"
            /><AssetIcon
              v-else
              name="gallery"
            /></span>
            <span class="col tight fill">
              <b class="clip">{{ s.variantName||s.skuCode }}</b>
              <small
                v-if="s.variantName"
                class="clip"
              >{{ s.skuCode }}</small>
            </span>
          </button>
        </div>
        <RouterLink
          v-if="receipt&&!receipt.sampleRemoved&&session.canAccess(['samples.read'])"
          class="btnx library-sample"
          :to="{path:'/samples',query:{handoverId:receipt.id,...(receipt.sampleLocationId?{sampleSku:receipt.skuCode}:{pendingSku:receipt.skuCode})}}"
        >
          <AssetIcon name="layers" />样品与库位
        </RouterLink>
      </aside>
      <div class="library-main">
        <div class="library-pin col">
          <nav
            class="subbar"
            aria-label="产品资料分类"
          >
            <button
              v-for="(title,key) in tabs"
              :key="key"
              :aria-pressed="tab===key"
              :disabled="busy"
              @click="choose(key)"
            >
              <AssetIcon :name="key" />{{ title }}
            </button>
          </nav>
          <div
            v-if="error"
            role="alert"
            class="note danger between"
          >
            {{ error }}
            <button
              class="link"
              :disabled="busy"
              @click="leave().then(ok=>{if(ok)void load()})"
            >
              重新加载
            </button>
          </div>
          <div
            v-else-if="notice"
            class="between notice"
            role="status"
          >
            {{ notice }}<button
              class="link"
              aria-label="关闭提示"
              @click="notice=''"
            >
              ×
            </button>
          </div>
        </div>
        <div class="col">
          <small
            v-if="loading"
            role="status"
          >正在加载产品资料…</small>
          <div
            v-else-if="!current"
            class="notice"
          >
            先在子体列表添加 SKU，再整理资料。
          </div>
          <template v-else-if="lib">
            <div
              v-if="receipt"
              class="between library-source"
            >
              <div class="row">
                <span class="pill info">{{ receipt.skuCode }}</span>
                <small>定样 V{{ receipt.designVersion }} · 第 {{ receipt.sampleRound }} 轮</small>
                <span :class="['pill',receipt.sampleRemoved||!receipt.locationCode?'warn':'ok']">{{ receipt.sampleRemoved?'已移除':receipt.locationCode?'样品库位 '+receipt.locationCode:'样品待入库' }}</span>
              </div>
              <RouterLink
                v-if="session.canAccess(['development.read'])"
                class="link"
                :to="{path:'/product-development/'+receipt.projectId,query:{tab:'handover',styleId:receipt.styleId}}"
              >
                查看定样交接 ↗
              </RouterLink>
            </div>
            <template v-if="tab==='gallery'||tab==='docs'">
              <div class="between galleryhead">
                <div class="line">
                  <h3>{{ tab==='gallery'?'全部图片与视频':'正式生产资料' }} <span class="dim">{{ shown.length }}</span></h3>
                  <span class="dim mono">· {{ current.skuCode }}</span>
                  <select
                    v-if="tags.length>1||filter"
                    v-model="filter"
                    v-single-select
                    aria-label="资料类型"
                    @change="selected=[]"
                  >
                    <option value="">
                      全部类型
                    </option><option
                      v-for="tag in tags"
                      :key="tag"
                    >
                      {{ tag }}
                    </option>
                  </select>
                </div>
                <div class="row">
                  <button
                    v-if="tab==='gallery'&&gallery.length"
                    class="low"
                    :disabled="busy"
                    @click="startBatch"
                  >
                    <AssetIcon name="order" />排序与下载
                  </button>
                  <button
                    v-if="writable"
                    class="pri"
                    :disabled="busy"
                    @click="open('ADD')"
                  >
                    <AssetIcon name="plus" />{{ tab==='gallery'?'添加图片':'补充资料' }}
                  </button>
                </div>
              </div>
              <template v-if="tab==='gallery'">
                <template v-if="chosen">
                  <div class="gal">
                    <section class="bigart">
                      <button
                        class="bigimg"
                        :class="{blueprint:chosen.kind==='尺寸图'}"
                        aria-label="查看大图"
                        @click="preview=chosen"
                      >
                        <span class="art"><AssetArtwork
                          :asset="chosen"
                          :product="product.id"
                        /></span>
                        <span class="rolemark"><span
                          v-for="text in roles(chosen)"
                          :key="text"
                          class="pill"
                        >{{ text }}</span></span>
                        <span class="expand"><AssetIcon name="expand" /></span>
                      </button>
                      <div class="caption col tight">
                        <div class="between">
                          <strong>{{ chosen.name }}</strong><span class="pill info">{{ scope(chosen) }}</span>
                        </div>
                        <small>{{ chosen.kind }} · V{{ chosen.version }} · {{ chosen.project?'定样交接':'产品资料' }} · {{ (chosen.size/1048576).toFixed(2) }} MB</small>
                        <div class="between">
                          <button
                            v-if="writable"
                            class="link"
                            :disabled="busy"
                            @click="open('SCOPE',chosen)"
                          >
                            <AssetIcon name="layers" />适用范围
                          </button>
                          <button
                            class="low"
                            :disabled="busy"
                            @click="download([chosen])"
                          >
                            <AssetIcon name="download" />下载原文件
                          </button>
                        </div>
                      </div>
                    </section>
                    <div
                      class="pictures"
                      :class="{dense:shown.length>6}"
                    >
                      <button
                        v-for="f in shown"
                        :key="f.id"
                        class="tile"
                        :aria-pressed="chosen.id===f.id"
                        :title="f.name"
                        @click="focusId=f.id"
                      >
                        <span class="art"><AssetArtwork
                          :product="product.id"
                          :asset="f"
                        /></span>
                        <span class="tn"><span class="clip">{{ roles(f)[0]||f.kind+' · '+f.name }}</span><AssetIcon
                          v-if="f.all||f.skus.length>1"
                          name="layers"
                        /></span>
                        <span
                          v-if="chosen.id===f.id"
                          class="tick"
                        >✓</span>
                      </button>
                    </div>
                  </div>
                  <div class="under">
                    <small>{{ roles(chosen).length?'已用于'+roles(chosen).join('、'):'可为当前款单独指定用途' }}</small>
                    <div
                      v-if="writable&&chosen.media.startsWith('image/')"
                      class="line"
                    >
                      <button
                        v-if="erp!==chosen.id"
                        class="btnx"
                        :disabled="busy"
                        @click="role='erp'"
                      >
                        <AssetIcon name="gallery" />设为 ERP 识别图
                      </button>
                      <select
                        v-model="site"
                        v-single-select
                        aria-label="主图适用站点"
                        :disabled="busy"
                      >
                        <option
                          v-for="s in sites"
                          :key="s"
                          :value="s"
                        >
                          {{ marketName(s) }}
                        </option>
                      </select>
                      <button
                        v-if="listing?.mainId===chosen.id"
                        class="lightx"
                        @click="choose('amz')"
                      >
                        查看{{ marketName(site) }}素材 ↗
                      </button>
                      <button
                        v-else
                        class="btnx"
                        :disabled="busy"
                        @click="role='market'"
                      >
                        <AssetIcon name="amz" />设为{{ marketName(site) }}主图
                      </button>
                    </div>
                  </div>
                </template>
                <div
                  v-else
                  class="empty"
                >
                  <span
                    v-if="currentCover"
                    class="thumb"
                  ><AuthenticatedCatalogImage
                    :image-id="current.imageAssetId"
                    :image-url="current.imageUrl"
                    :alt="current.variantName"
                  /></span>
                  <AssetIcon
                    v-else
                    name="gallery"
                  />
                  <h3>{{ filter?'当前筛选无结果':currentCover?'当前 ERP 识别图':'本款还没有图片' }}</h3>
                  <small>{{ filter?'切换资料类型查看其他文件。':'可添加产品图、场景图、尺寸图和上架视频。' }}</small>
                </div>
                <div
                  v-if="!erp&&currentCover&&writable"
                  class="notice between"
                >
                  <span class="line"><span
                    v-if="chosen"
                    class="thumb"
                  ><AuthenticatedCatalogImage
                    :image-id="current.imageAssetId"
                    :image-url="current.imageUrl"
                    :alt="current.variantName"
                  /></span>当前 ERP 识别图尚未加入产品图库</span>
                  <button
                    class="link"
                    :disabled="busy"
                    @click="copyCover"
                  >
                    将当前识别图复制到本款图库
                  </button>
                </div>
              </template>
              <template v-else>
                <div class="between">
                  <label class="check"><input
                    v-model="version"
                    type="checkbox"
                    @change="selected=[];filter=''"
                  >显示历史版</label>
                  <div class="line">
                    <button
                      class="link"
                      @click="selected=shown.filter(mayDownload).map(f=>f.id)"
                    >
                      全选
                    </button>
                    <button
                      v-if="selected.length"
                      class="low"
                      @click="selected=[]"
                    >
                      取消全选
                    </button>
                    <button
                      class="btnx"
                      :disabled="busy||!selectedFiles.length"
                      @click="download(selectedFiles)"
                    >
                      <AssetIcon name="download" />下载所选 {{ selectedFiles.length }}
                    </button>
                  </div>
                </div>
                <div v-if="shown.length">
                  <div
                    v-for="f in shown"
                    :key="f.id"
                    class="item"
                  >
                    <input
                      v-model="selected"
                      type="checkbox"
                      :value="f.id"
                      :disabled="!mayDownload(f)"
                      :aria-label="'选择 '+f.name"
                    >
                    <button
                      class="thumb"
                      :aria-label="'预览 '+f.name"
                      @click="preview=f"
                    >
                      <AssetArtwork
                        :asset="f"
                        :product="product.id"
                      />
                    </button>
                    <div class="fill">
                      <h3>{{ f.kind }} <span :class="['pill',f.historical?'':'ok']">V{{ f.version }}{{ f.historical?' · 历史':'' }}</span></h3>
                      <small>{{ f.name }} · {{ scope(f) }}</small><small v-if="f.note">{{ f.note }} {{ f.approvedBy?' · '+f.approvedBy+' 启用':'' }}</small>
                    </div>
                    <span
                      v-if="nextDraft(f)"
                      class="pill warn"
                    >新版待确认</span>
                    <button
                      class="link"
                      @click="preview=f"
                    >
                      <AssetIcon name="log" />查看版本
                    </button>
                    <button
                      v-if="writable&&!f.historical"
                      class="btnx"
                      :disabled="busy"
                      @click="nextDraft(f)?preview=nextDraft(f):open('REVISE',f)"
                    >
                      {{ nextDraft(f)?'核对新版':'更新' }}
                    </button>
                  </div>
                </div>
                <div
                  v-else
                  class="notice"
                >
                  本款暂无对应生产文件，可以从「补充资料」添加。
                </div>
                <details
                  v-if="detail.description||overviews.length"
                  open
                  class="details"
                >
                  <summary>定样生产要求 · 图纸 V{{ detail.designVersion }}</summary>
                  <p class="tall">
                    {{ detail.description }}
                  </p>
                  <div
                    v-for="r in overviews"
                    :key="r.id"
                    class="receipt"
                  >
                    <dt>{{ r.name }}</dt><dd>{{ r.value }} {{ r.required?' · 必须核对':'' }}</dd>
                  </div>
                </details>
                <details class="details">
                  <summary>SKU 说明书</summary>
                  <SkuDocumentsPanel
                    :key="sku"
                    :product-id="product.id"
                    :variant-id="sku"
                    kind="MANUAL"
                    :readonly="!writable"
                    @busy="busy=$event"
                  />
                </details>
                <div class="notice">
                  已下发的打样单保留当时的版本。更新共用资料前，请核对受影响的款式。
                </div>
              </template>
            </template>
            <template v-else-if="tab==='amz'">
              <div
                v-if="canImportListing"
                class="notice between"
              >
                <small>{{ marketName(site) }} · {{ dirty?'已有未保存的修改，请先保存或放弃。':'本款交接时未带入上架资料，可从开发项目补带本站草稿。' }}</small>
                <button
                  class="btnx"
                  :disabled="busy||dirty"
                  @click="importListing"
                >
                  从开发资料带入草稿
                </button>
              </div>
              <ListingEditor
                :key="sku"
                :project-id="'sku:'+product.id"
                :style-id="sku"
                :revision="lib.revision"
                :site="site"
                :context="[product.productName,current.variantName,current.specification,current.material,detail.description,JSON.stringify(detail.specifications)].filter(Boolean).join(' · ').slice(0,12000)"
                :list="detail.listings||{}"
                :history="Object.fromEntries(Object.entries(detail.listingHistory||{}).map(([k,v])=>[k,[...v].reverse()]))"
                :media="listingMedia"
                :busy="busy"
                :writable="writable"
                :can-finalize="writable"
                @site="site=$event"
                @media="choose('gallery')"
                @save="saveListing"
                @dirty="dirty=$event"
              />
            </template>
            <template v-else>
              <div class="between">
                <h3>操作记录</h3><label class="check"><input
                  v-model="showAll"
                  type="checkbox"
                >查看整个父体 · 最近 200 条</label>
              </div>
              <div
                v-if="eventList.length"
                class="timeline"
              >
                <div
                  v-for="event in eventList"
                  :key="event.revision"
                  class="event"
                >
                  <small>{{ skuLabel(event.skuId) }} · {{ event.actor }} {{ beijingDateTime(event.time) }}</small>{{ event.detail }}
                </div>
              </div>
              <div
                v-else
                class="notice"
              >
                暂无资料变更记录。
              </div>
            </template>
          </template>
        </div>
      </div>
    </div>
    <LibraryEdit
      v-if="modal"
      :product="product"
      :sku="sku"
      :file="modal.file"
      :mode="modal.mode"
      :production="tab==='docs'"
      :save="command"
      @close="modal=undefined"
    />
    <AccessDialog
      v-if="role&&chosen&&current"
      :title="'更换'+roleName"
      wide
      :busy="busy"
      @close="role=undefined"
    >
      <div class="jg-vault col">
        <div class="between">
          <h3>{{ current.variantName }} <span class="pill info">{{ current.skuCode }}</span></h3>
          <select
            v-if="role==='market'"
            v-model="site"
            v-single-select
            aria-label="更换主图站点"
            :disabled="busy"
          >
            <option
              v-for="s in sites"
              :key="s"
              :value="s"
            >
              {{ marketLabel(s) }}
            </option>
          </select>
        </div>
        <div class="twocol">
          <div class="col tight">
            <strong>当前{{ roleName }}</strong>
            <div class="art full">
              <AssetArtwork
                v-if="prior"
                :asset="prior"
                :product="product.id"
              />
              <AuthenticatedCatalogImage
                v-else-if="role==='erp'&&currentCover"
                :image-id="current.imageAssetId"
                :image-url="current.imageUrl"
                :alt="current.variantName"
              />
              <small v-else>尚未设置</small>
            </div><small>{{ prior?.name }}</small>
          </div>
          <div class="col tight">
            <strong>更换后</strong><div class="art full">
              <AssetArtwork
                :asset="chosen"
                :product="product.id"
              />
            </div><small>{{ chosen.name }}</small>
          </div>
        </div>
        <div
          v-if="role==='market'&&['设计图','尺寸图','实拍','包装资料'].includes(chosen.kind)"
          class="note warn"
        >
          这张图是内部资料。请先确认是否适合作为本站点主图。
        </div>
        <div class="note info">
          {{ role==='erp'?'仅更新此 SKU 的 ERP 识别图。各站点主图、已归档实拍和交接记录保持不变。':'仅更新此 SKU 的'+marketName(site)+'草稿，保留现有文案和其他素材。ERP 识别图和其他站点保持不变。不会向亚马逊发布。' }}
        </div>
        <div
          v-if="role==='market'&&listing?.complete"
          class="note warn"
        >
          本站点当前已定稿。更换后会保存原版本，并转为草稿待重新核对。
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
            @click="role=undefined"
          >
            取消
          </button>
          <button
            class="pri"
            :disabled="busy||prior?.id===chosen.id"
            @click="changeRole"
          >
            确认更换{{ roleName }}
          </button>
        </div>
      </template>
    </AccessDialog>
    <AccessDialog
      v-if="batch"
      ref="batchDialog"
      title="图库排序与下载"
      wide
      :busy="busy"
      :dirty="moved"
      @close="batch=false"
    >
      <div class="jg-vault col">
        <div class="between">
          <div class="line">
            <button
              class="link"
              @click="selected=[...order]"
            >
              全选
            </button>
            <button
              class="low"
              @click="selected=[]"
            >
              取消全选
            </button>
          </div><small v-if="writable">拖动图片排序，或选中一张后使用左移、右移。</small>
        </div>
        <div class="batch">
          <button
            v-for="(f,i) in arranged"
            :key="f.id"
            class="tile"
            :draggable="writable&&!busy"
            :aria-pressed="selected.includes(f.id)"
            :disabled="busy"
            @dragstart="drag=f.id"
            @dragover.prevent
            @drop.prevent="move(order.indexOf(drag),i);drag=''"
            @dragend="drag=''"
            @click="toggleSelection(f.id)"
          >
            <span class="art"><AssetArtwork
              :asset="f"
              :product="product.id"
            /></span>
            <span class="tn"><span
              class="clip"
              :title="f.name"
            >{{ i+1 }} {{ f.name }}</span></span><span
              v-if="selected.includes(f.id)"
              class="tick"
            >✓</span>
          </button>
        </div>
        <small>仅调整本款图库顺序，ERP 识别图与站点主图保持不变。</small>
        <p
          v-if="error"
          role="alert"
          class="note danger"
        >
          {{ error }}
        </p>
        <p
          v-else-if="notice"
          role="status"
          class="notice"
        >
          {{ notice }}
        </p>
      </div>
      <template #footer>
        <div class="jg-vault between">
          <div
            v-if="writable"
            class="line"
          >
            <button
              class="btnx"
              :disabled="busy||position<1"
              @click="move(position,position-1)"
            >
              ← 左移
            </button>
            <button
              class="btnx"
              :disabled="busy||position<0||position===order.length-1"
              @click="move(position,position+1)"
            >
              右移 →
            </button>
          </div>
          <div class="line">
            <button
              class="low"
              :disabled="busy"
              @click="batchDialog?.requestClose()"
            >
              关闭
            </button>
            <button
              class="btnx"
              :disabled="busy||!selected.length"
              @click="download(arranged.filter(f=>selected.includes(f.id)))"
            >
              <AssetIcon name="download" />下载所选 {{ selected.length }}
            </button>
            <button
              v-if="writable"
              class="pri"
              :disabled="busy||!moved"
              @click="saveOrder"
            >
              保存顺序
            </button>
          </div>
        </div>
      </template>
    </AccessDialog>
    <AccessDialog
      v-if="preview"
      :title="preview.name"
      wide
      :busy="busy"
      @close="preview=undefined"
    >
      <div class="jg-vault col">
        <div class="between">
          <strong>{{ preview.kind }} · V{{ preview.version }} <span :class="['pill',preview.draft?'warn':preview.historical?'':'ok']">{{ preview.draft?'等待确认':preview.historical?'历史版本':'当前正式版' }}</span></strong>
          <small>{{ (preview.size/1048576).toFixed(2) }} MB · {{ preview.at?beijingDateTime(preview.at):'' }}</small>
        </div>
        <div :class="tab==='docs'?'handLayout':'col'">
          <div class="col tight">
            <div class="art frame">
              <AssetArtwork
                :product="product.id"
                :asset="preview"
                full
              />
            </div><p
              v-if="preview.note"
              class="tall"
            >
              {{ preview.note }}
            </p>
          </div>
          <div
            v-if="tab==='docs'"
            class="col"
          >
            <div class="between">
              <h3>版本记录</h3><span class="pill info">{{ scope(preview) }}</span>
            </div>
            <button
              v-for="v in previewGroup"
              :key="v.id"
              :class="v.id===preview.id?'lightx':'btnx'"
              :aria-pressed="v.id===preview.id"
              :disabled="busy"
              @click="preview=v"
            >
              <span class="fill">V{{ v.version }} {{ v.draft?'核对新版草稿':v.historical?'历史版本':'当前正式版' }}</span>{{ v.id===preview.id?'✓':'›' }}
            </button>
            <div class="notice">
              <b>适用款式</b><p>{{ affected(preview) }}</p>
            </div>
            <div
              v-if="preview.draft"
              class="note warn"
            >
              启用后以上款式将同步使用新版。已交接的记录和已下发图纸保持原版本。
            </div>
            <small v-if="preview.approvedBy">{{ preview.approvedBy }} 确认启用</small>
          </div>
          <small v-else>适用款式 {{ affected(preview) }}</small>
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
            v-if="writable&&!preview.historical&&!preview.draft&&!nextDraft(preview)"
            class="link"
            :disabled="busy"
            @click="showModal('SCOPE',preview)"
          >
            适用范围
          </button>
          <button
            v-if="mayDownload(preview)"
            class="btnx"
            :disabled="busy"
            @click="download([preview])"
          >
            <AssetIcon name="download" />{{ tab==='docs'?'下载此版':'下载原文件' }}
          </button>
          <template v-if="writable&&tab==='docs'">
            <template v-if="preview.draft">
              <button
                class="btnx"
                :disabled="busy"
                @click="revision('DISCARD',preview)"
              >
                舍弃草稿
              </button>
              <button
                class="pri"
                :disabled="busy"
                @click="revision('ACTIVATE',preview)"
              >
                确认启用 V{{ preview.version }}
              </button>
            </template>
            <button
              v-else-if="!preview.historical&&!nextDraft(preview)"
              class="pri"
              :disabled="busy"
              @click="showModal('REVISE',preview)"
            >
              更新资料
            </button>
          </template>
          <button
            v-if="tab==='gallery'&&writable&&preview.media.startsWith('image/')&&erp!==preview.id"
            class="pri"
            :disabled="busy"
            @click="focusId=preview.id;preview=undefined;role='erp'"
          >
            设为 ERP 识别图
          </button>
        </div>
      </template>
    </AccessDialog>
  </section>
</template>
<style scoped>
.jg-vault{--action:#365bd6;--solid:#3459d8;--over:#eff3ff}
.library-work{display:grid;gap:12px;align-items:start}
.library-rail,.library-main{min-width:0}
.library-rail{display:flex;align-items:center;gap:10px}
.library-rail h3,.library-sample{flex:none}
.jg-vault .library-rail .skus{flex:1;min-width:0;gap:6px;padding-block:8px;scrollbar-width:thin}
.jg-vault .library-rail .skus button{max-width:200px;gap:8px}
.jg-vault .library-rail .skus .col{gap:1px}
.jg-vault .library-rail .thumb{width:36px;height:36px}
.jg-vault .library-source{padding:9px 11px;background:#f7f9fc;border-radius:8px}
.jg-vault .library-sample{display:flex;gap:6px;align-items:center;justify-content:center;color:var(--action);white-space:nowrap}
@container(min-width:860px){
 .library-work{grid-template-columns:clamp(175px,21cqw,232px) minmax(0,1fr);padding-top:12px;gap:14px}
 .library-rail{position:sticky;top:12px;flex-direction:column;align-items:stretch;border:1px solid var(--line);border-radius:12px;padding:10px}
 .jg-vault .library-rail .skus{flex:none;flex-direction:column;align-items:stretch;padding:0 2px;max-height:clamp(175px,calc(100dvh - 398px),650px);overflow:auto}
 .jg-vault .library-rail .skus h3{padding:3px 6px 6px;position:sticky;top:0;background:white;z-index:1}
 .jg-vault .library-rail .skus button{max-width:none;width:100%;border-color:transparent;padding:8px}
 .jg-vault .library-rail .skus button[aria-pressed=true]{border-color:#adc1f5}
 .jg-vault .library-rail .skus button:hover{background:var(--over)}
 .jg-vault .library-main .gal{grid-template-columns:minmax(0,1.13fr) minmax(0,1fr)}
}
@container(max-width:535px){
 .library-rail{flex-wrap:wrap;gap:0}
 .jg-vault .library-rail .skus{flex-basis:100%}
}
.library-pane{flex:1;overflow:auto;min-height:0;padding:0 15px 18px;overscroll-behavior:contain;scrollbar-width:thin;scrollbar-gutter:stable;scroll-padding-top:128px}
.jg-vault .library-pin{position:sticky;top:0;z-index:2;background:#fff;padding-bottom:13px;gap:0}
.library-pin .note,.library-pin .notice{margin-top:8px;padding:3px 10px}
.jg-vault .under select{min-height:32px;padding-block:5px}
.jg-vault .art.frame img{height:100%;object-fit:contain}
.jg-vault .batch .tile :deep(img){pointer-events:none}
</style>
