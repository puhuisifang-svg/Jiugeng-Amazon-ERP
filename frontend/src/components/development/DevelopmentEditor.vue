<script setup lang="ts">
import {computed,onMounted,ref} from 'vue'
import {confirmAction} from '@/state/uiConfirmation'
import AccessDialog from '@/components/AccessDialog.vue'
import DatePicker from '@/components/DatePicker.vue'
import {vSingleSelect} from '@/directives/singleSelect'
import {domainApi,type ProductDetailDto} from '@/api/domain'
import {createRequestId} from '@/utils/requestId'
import {type Bundle,type EntryDocument,type SampleResult,type Style,type Requirement} from '@/api/visualDevelopment'
import CodexTasks from './CodexTasks.vue'
import {getProjectHandovers} from '@/api/developmentHandover'
import DevelopmentFilePicker from './DevelopmentFilePicker.vue'
const props=defineProps<{action:string;title:string;bundle:Bundle;employees:{id:string;name:string}[];seed?:EntryDocument|undefined;busy:boolean;uncertain?:boolean;error:string}>(),emit=defineEmits<{close:[];save:[data:object];retry:[]}>()
const d=props.bundle.project.document,current=props.bundle.records.find(e=>e.kind==='DESIGN'&&e.state==='CONFIRMED')
const seed=props.seed??{}
const form=ref({id:String(seed.id??''),title:props.bundle.project.title,ownerId:props.bundle.project.ownerId,goal:d.goal??'',market:d.market||'US',category:d.category||'',endDate:d.endDate||'',sourceUrl:d.sourceUrl||'',asin:d.asin||'',styles:JSON.parse(JSON.stringify(seed.styles??d.styles)) as Style[],requirements:JSON.parse(JSON.stringify(seed.requirements??d.requirements)) as Requirement[],specifications:JSON.parse(JSON.stringify(seed.specifications??d.specifications)) as Requirement[],name:seed.name||'',description:seed.description||'',previewIds:seed.previewIds??[],sourceIds:seed.sourceIds??[],noSourceReason:seed.noSourceReason||'',supplier:seed.supplier||'',status:seed.status||'PENDING',sentDate:seed.sentDate||'',receivedDate:seed.receivedDate||'',results:JSON.parse(JSON.stringify(seed.results??(current?.document.styles??d.styles).map(s=>({styleId:s.id,photoIds:[],conclusion:'PASS',evidence:'',reason:'',final:false})))) as SampleResult[],reuseFrom:String(seed.reuseFrom??''),reason:'',receiverId:'',productId:'',mappings:(current?.document.styles??d.styles).map(s=>({styleId:s.id,skuId:''})),styleIds:[] as string[],evidenceIds:[] as string[],fileId:String(seed.fileId??''),x:Number(seed.x??0.5),y:Number(seed.y??0.5),required:true,reply:'',photoIds:[] as string[]})
const reviewDesign=props.bundle.records.find(e=>e.kind==='DESIGN'&&e.id===seed.designId)??current
const checks=reviewDesign?.document.requirements??[]
for(const result of form.value.results)if(!result.conclusion)result.conclusion=''
for(const result of form.value.results)result.checks=checks.map(r=>result.checks?.find(c=>c.requirementId===r.id)??{requirementId:r.id,result:'',note:''})
const initial=JSON.stringify(form.value),dirty=computed(()=>JSON.stringify(form.value)!==initial),products=ref<ProductDetailDto[]>([]),query=ref(''),productError=ref('')
const filtered=computed(()=>products.value.filter(p=>`${p.productName} ${p.productCode}`.toLowerCase().includes(query.value.toLowerCase()))),product=computed(()=>products.value.find(p=>p.id===form.value.productId))
const specificationsLocked=computed(()=>props.action==='SAVE_PROJECT'&&props.bundle.records.some(e=>e.kind==='DESIGN'&&['CONFIRMED','HISTORICAL','PENDING'].includes(e.state)))
const styleName=(id:string)=>(current?.document.styles??d.styles).find(s=>s.id===id)?.name||'款式'
function addRow(key:'styles'|'requirements'|'specifications'){form.value[key].push({id:createRequestId(),name:'',...(key==='specifications'?{value:''}:{})})}
async function cancel(){if(!props.busy&&!props.uncertain&&(!dirty.value||await confirmAction('放弃未保存的修改？',{unsaved:true,discardLabel:'放弃并关闭'})))emit('close')}
function save(){const f=form.value;let result:object=f;if(props.action==='SAVE_PROJECT')result={title:f.title,ownerId:f.ownerId,goal:f.goal,market:f.market,category:f.category,endDate:f.endDate,sourceUrl:f.sourceUrl,asin:f.asin,styles:f.styles,requirements:f.requirements,specifications:f.specifications};else if(props.action==='SAVE_DESIGN')result={id:f.id,name:f.name,description:f.description,styles:f.styles,requirements:f.requirements,specifications:f.specifications,previewIds:f.previewIds,sourceIds:f.sourceIds,noSourceReason:f.noSourceReason};else if(props.action==='SAVE_SAMPLE')result={id:f.id,supplier:f.supplier,status:f.status,sentDate:f.sentDate,receivedDate:f.receivedDate,results:f.results,reuseFrom:f.reuseFrom,reason:f.reason};else if(props.action==='REVIEW_SAMPLE')result={id:f.id,results:f.results};else if(props.action==='COMPLETE')result={receiverId:f.receiverId,productId:f.productId,mappings:f.mappings};emit('save',result)}
const aiStyle=ref(d.styles[0]?.id||'')
const designFiles=computed(()=>props.bundle.files.filter(f=>form.value.previewIds.includes(f.id)&&(!f.styleId||f.styleId===aiStyle.value)).slice(0,6).map(f=>f.id))
onMounted(async()=>{if(props.action==='COMPLETE')try{
 products.value=(await domainApi.products()).items.filter(p=>p.status==='ACTIVE')
 const rows=await getProjectHandovers(props.bundle.project.id)
 if(rows.length){form.value.productId=rows[0]!.productId;for(const item of form.value.mappings)item.skuId=rows.find(r=>r.styleId===item.styleId)?.skuId||''}
}catch{productError.value='产品或交接记录加载失败，请关闭后重试'}})
</script>
<template>
  <AccessDialog
    :title="title"
    :dirty="dirty"
    :busy="busy||uncertain"
    wide
    dialog-class="dev-editor"
    @close="emit('close')"
  >
    <form
      id="dev-editor-form"
      class="dev-form"
      @submit.prevent="save"
    >
      <p
        v-if="error"
        class="dev-error"
        role="alert"
      >
        {{ error }}
      </p>
      <template v-if="action==='SAVE_PROJECT'">
        <h3 class="dev-form-heading">
          基本信息
        </h3>
        <div class="dev-fields">
          <label>项目名称<input
            v-model.trim="form.title"
            maxlength="300"
            required
          ></label><label>负责人<select
            v-model="form.ownerId"
            v-single-select
            required
          ><option
            v-for="e in employees"
            :key="e.id"
            :value="e.id"
          >{{ e.name }}</option></select></label><label>Amazon 站点<select
            v-model="form.market"
            v-single-select
          ><option
            v-for="s in ['US','CA','MX','UK','DE','FR','IT','ES','JP','AU']"
            :key="s"
          >{{ s }}</option></select></label><label>产品类别<input
            v-model.trim="form.category"
            maxlength="100"
          ></label><label>计划完成<DatePicker v-model="form.endDate" /></label><label>参考 ASIN<input
            v-model.trim="form.asin"
            maxlength="30"
          ></label>
        </div><label>开发目标<textarea
          v-model.trim="form.goal"
          rows="3"
          maxlength="2000"
          placeholder="想做什么产品，解决什么问题"
        /></label><label>参考链接<input
          v-model.trim="form.sourceUrl"
          type="url"
          maxlength="2000"
        ></label>
      </template>
      <template v-if="action==='SAVE_DESIGN'">
        <h3 class="dev-form-heading">
          方案信息
        </h3>
        <div class="dev-fields">
          <label>方案名称<input
            v-model.trim="form.name"
            maxlength="200"
            placeholder="例如：加厚防水款"
          ></label><label>方案说明<input
            v-model.trim="form.description"
            maxlength="2000"
            placeholder="这一版改了什么"
          ></label>
        </div>
        <label v-if="d.styles.length>1">核图款式<select
          v-model="aiStyle"
          v-single-select
        ><option
          v-for="s in d.styles"
          :key="s.id"
          :value="s.id"
        >{{ s.name }}</option></select></label>
        <CodexTasks
          v-if="aiStyle"
          :project-id="bundle.project.id"
          :style-id="aiStyle"
          kind="design"
          :values="{name:form.name,description:form.description,goal:d.goal||'',risk:d.analysis?.risk||'',requirements:JSON.stringify(form.requirements).slice(0,10000),specifications:JSON.stringify(form.specifications).slice(0,10000)}"
          :labels="{name:'方案名称',description:'图纸核查与工厂说明'}"
          :file-ids="designFiles"
          :readonly="busy||!!uncertain"
          @apply="Object.assign(form,$event)"
        />
        <DevelopmentFilePicker
          v-model="form.previewIds"
          :project="bundle.project.id"
          :files="bundle.files"
          images
          label="设计预览图（必选）"
        /><DevelopmentFilePicker
          v-model="form.sourceIds"
          :project="bundle.project.id"
          :files="bundle.files"
          label="设计源稿 / 规格文件"
        /><label v-if="!form.sourceIds.length">无需源稿说明<input
          v-model.trim="form.noSourceReason"
          maxlength="1000"
          placeholder="例如：现货款，按样品及规格生产"
        ></label>
      </template>
      <template v-if="['SAVE_PROJECT','SAVE_DESIGN'].includes(action)">
        <p
          v-if="specificationsLocked"
          class="dev-muted"
        >
          款式与规格已纳入确认方案，调整请新建设计版本。
        </p><template v-else>
          <section
            v-for="group in [{key:'styles' as const,label:'开发款式'},{key:'specifications' as const,label:'规格参数'},{key:'requirements' as const,label:'验收要求'}]"
            :key="group.key"
            class="dev-section"
          >
            <div class="dev-section-head">
              <h3>{{ group.label }}</h3><button
                type="button"
                class="dev-secondary"
                @click="addRow(group.key)"
              >
                ＋ 添加
              </button>
            </div><p
              v-if="!form[group.key].length"
              class="dev-row-hint"
            >
              {{ group.key==='styles'?'按颜色、尺寸或组合添加需要开发的款式。':group.key==='specifications'?'添加尺寸、材质等参数，便于设计与打样核对。':'添加可核对的验收标准。' }}
            </p><div
              v-for="(row,i) in form[group.key]"
              :key="row.id"
              class="dev-inline"
            >
              <input
                v-model.trim="row.name"
                required
                maxlength="120"
                :aria-label="`${group.label}名称`"
                :placeholder="group.key==='styles'?'颜色 / 尺寸 / 组合名称':group.key==='requirements'?'例如：拉链开合顺畅，不漏水':'例如：尺寸'"
              ><input
                v-if="group.key==='specifications'"
                v-model.trim="(row as Requirement).value"
                aria-label="规格值"
                placeholder="例如：50 × 80 cm"
              ><button
                type="button"
                class="dev-danger"
                @click="form[group.key].splice(i,1)"
              >
                移除
              </button>
            </div>
          </section>
        </template>
      </template>
      <template v-if="['SAVE_SAMPLE','REVIEW_SAMPLE'].includes(action)">
        <label v-if="form.reuseFrom&amp;&amp;action==='SAVE_SAMPLE'">复核说明<textarea
          v-model.trim="form.reason"
          required
          maxlength="2000"
          placeholder="说明沿用哪些样品、需按新方案复核什么；本次另存记录，不继承原合格结论"
        /></label>
        <div
          v-if="action==='SAVE_SAMPLE'"
          class="dev-fields"
        >
          <label>打样供应商<input
            v-model.trim="form.supplier"
            required
            maxlength="200"
            placeholder="填写供应商名称"
          ></label><label>打样状态<select
            v-model="form.status"
            v-single-select
          ><option value="PENDING">待寄样</option><option value="SENT">已寄样</option><option value="RECEIVED">已收到</option></select></label><label>寄出日期<DatePicker v-model="form.sentDate" /></label><label>收到日期<DatePicker v-model="form.receivedDate" /></label>
        </div><section
          v-for="result in form.results"
          :key="result.styleId"
          class="dev-section"
        >
          <div class="dev-section-head">
            <h3>{{ styleName(result.styleId) }}</h3><button
              v-if="action==='SAVE_SAMPLE'&&form.results.length>1"
              type="button"
              class="dev-danger"
              @click="form.results=form.results.filter(r=>r!==result)"
            >
              本轮不包含此款
            </button>
          </div><DevelopmentFilePicker
            v-if="action==='REVIEW_SAMPLE'&&seed.factoryOrder"
            :model-value="result.photoIds"
            :project="bundle.project.id"
            :files="bundle.files.filter(f=>result.photoIds.includes(f.id))"
            disabled
            images
            label="工厂回传实拍 · 本轮原图已锁定"
          />
          <DevelopmentFilePicker
            v-else
            v-model="result.photoIds"
            :project="bundle.project.id"
            :files="bundle.files"
            images
            label="样品实拍图"
          /><template v-if="action==='REVIEW_SAMPLE'">
            <div class="dev-fields">
              <label>验收结果<select
                v-model="result.conclusion"
                v-single-select
                required
                @change="result.final=false"
              ><option
                value=""
                disabled
              >选择验收结果</option><option value="PASS">合格</option><option value="FIX">需要改进</option><option value="FAIL">不合格</option></select></label><label class="dev-checkbox"><input
                v-model="result.final"
                type="checkbox"
                :disabled="result.conclusion!=='PASS'"
              >选为此款最终样品</label>
            </div><div
              v-for="check in result.checks"
              :key="check.requirementId"
              class="dev-fields"
            >
              <label>{{ checks.find(r=>r.id===check.requirementId)?.name }}<select
                v-model="check.result"
                v-single-select
                required
              ><option value="">请选择核对结果</option><option value="PASS">符合</option><option value="FAIL">不符合</option></select></label><label>核对说明<input
                v-model.trim="check.note"
                maxlength="500"
                placeholder="实测值或问题说明"
              ></label>
            </div><label>验收说明<textarea
              v-model.trim="result.evidence"
              required
              maxlength="2000"
              placeholder="补充实测情况或验收依据"
            /></label><label v-if="result.conclusion!=='PASS'">问题与改进要求<textarea
              v-model.trim="result.reason"
              required
              maxlength="2000"
            /></label>
          </template>
        </section>
      </template>
      <template v-if="action==='EXEMPT_SAMPLE'">
        <p class="dev-muted">
          仅在确实无需打样时使用，必须保留替代验收依据。
        </p><label
          v-for="s in current?.document.styles??d.styles"
          :key="s.id"
          class="dev-checkbox"
        ><input
          v-model="form.styleIds"
          type="checkbox"
          :value="s.id"
        >{{ s.name }}</label><DevelopmentFilePicker
          v-model="form.evidenceIds"
          :project="bundle.project.id"
          :files="bundle.files"
          label="替代验收依据"
        /><label>免打样原因<textarea
          v-model.trim="form.reason"
          required
          maxlength="2000"
        /></label>
      </template>
      <template v-if="action==='COMPLETE'">
        <p
          v-if="productError"
          role="alert"
        >
          {{ productError }}
        </p><p class="dev-muted">
          确认后冻结交接资料；不会自动创建采购、库存或发布 Amazon 商品。
        </p><label>接收人<select
          v-model="form.receiverId"
          v-single-select
          required
        ><option value="">请选择接收人</option><option
          v-for="e in employees"
          :key="e.id"
          :value="e.id"
        >{{ e.name }}</option></select></label><label>查找产品<input
          v-model="query"
          placeholder="名称 / 编码"
        ></label><label>关联产品<select
          v-model="form.productId"
          v-single-select
          required
          @change="form.mappings.forEach(m=>m.skuId='')"
        ><option value="">请选择已建档产品</option><option
          v-for="p in filtered"
          :key="p.id"
          :value="p.id"
        >{{ p.productName }}</option></select></label><label
          v-for="m in form.mappings"
          :key="m.styleId"
        >{{ styleName(m.styleId) }} → 对应 SKU<select
          v-model="m.skuId"
          v-single-select
          required
        ><option value="">请选择 SKU</option><option
          v-for="v in product?.variants.filter(v=>v.status==='ACTIVE')??[]"
          :key="v.id"
          :value="v.id"
        >{{ v.variantName }} · {{ v.skuCode }}</option></select></label><RouterLink
          to="/products"
          target="_blank"
        >
          前往产品管理建档 ↗
        </RouterLink>
      </template>
      <template v-if="action==='ANNOTATE'">
        <label>问题 / 改进说明<textarea
          v-model.trim="form.description"
          required
          maxlength="2000"
        /></label><label>处理人<select
          v-model="form.ownerId"
          v-single-select
          required
        ><option
          v-for="e in employees"
          :key="e.id"
          :value="e.id"
        >{{ e.name }}</option></select></label><label class="dev-checkbox"><input
          v-model="form.required"
          type="checkbox"
        >交接前必须处理</label>
      </template>
      <template v-if="action==='RESOLVE_ANNOTATION'">
        <label>处理结果<textarea
          v-model.trim="form.reply"
          required
          maxlength="2000"
        /></label><DevelopmentFilePicker
          v-model="form.photoIds"
          :project="bundle.project.id"
          :files="bundle.files"
          images
          label="处理后图片（选填）"
        />
      </template>
      <label v-if="['PAUSE','TERMINATE'].includes(action)">原因<textarea
        v-model.trim="form.reason"
        required
        maxlength="1000"
      /></label>
    </form><template #footer>
      <button
        v-if="uncertain"
        type="button"
        class="dev-secondary"
        :disabled="busy"
        @click="emit('retry')"
      >
        核对原请求结果
      </button>
      <button
        class="dev-secondary"
        :disabled="busy||uncertain"
        @click="cancel"
      >
        取消
      </button><button
        form="dev-editor-form"
        class="dev-primary"
        :disabled="busy||uncertain||((action==='SAVE_PROJECT'||(['SAVE_DESIGN','SAVE_SAMPLE'].includes(action)&&!!form.id))&&!dirty)"
      >
        {{ busy?'保存中…':action==='COMPLETE'?'确认交接':'保存' }}
      </button>
    </template>
  </AccessDialog>
</template>
