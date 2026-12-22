<script setup lang="ts">
import CustomerProductGroupTable from '@/components/CustomerProductGroupTable.vue'
import CustomerOrderEditor from '@/components/CustomerOrderEditor.vue'
import { ordersApi, type OrderInput } from '@/api/orders'
import { createRequestId } from '@/utils/requestId'
import CustomerInfoCard from '@/components/CustomerInfoCard.vue'
import '@/styles/businessWorkbench.css'
import UnsavedChangesDialog from '@/components/UnsavedChangesDialog.vue'
import CustomerCustomsFields from '@/components/CustomerCustomsFields.vue'
import { blankCustoms, customsInput, type CustomsProfile } from '@/api/customs'
import { vPhone } from '@/directives/phone'
import CustomerEntryEditor from '@/components/CustomerEntryEditor.vue'
import {validChinaPhone,PHONE_MESSAGE} from '@/utils/chinaPhone'
import SingleFileUpload from '@/components/SingleFileUpload.vue'
import AuthenticatedCatalogImage from '@/components/AuthenticatedCatalogImage.vue'
import {catalogApi} from '@/api/catalog'

import { vSingleSelect } from '@/directives/singleSelect'
import CustomerSkuPicker from '@/components/CustomerSkuPicker.vue'
import ListPagination from '@/components/ListPagination.vue'
const listSize = ref(20)
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute } from 'vue-router'
import { customersApi, customerAddresses, type Customer, type CustomerInput, type CustomerProduct, type CustomerProductInput, type CustomerProductGroup, type CustomerStatus, type InvoiceTitle, type CustomerAddress } from '@/api/customers'
import { type SkuListItemDto } from '@/api/domain'
import { session } from '@/state/session'
import AccessDialog from '@/components/AccessDialog.vue'
import SkuDocumentsPanel from '@/components/SkuDocumentsPanel.vue'
import CustomerLabelTemplates from '@/components/CustomerLabelTemplates.vue'
import CatalogDeleteDialog from '@/components/CatalogDeleteDialog.vue'
import SuccessToast from '@/components/SuccessToast.vue'
import TableViewport from '@/components/TableViewport.vue'
import ShipmentProductImage from '@/components/ShipmentProductImage.vue'
import CustomerProductImage from '@/components/CustomerProductImage.vue'

const props = defineProps<{ kind: 'info' | 'products' }>()
const route = useRoute()
const isProduct = computed(() => props.kind === 'products')
const title = computed(() => isProduct.value ? '客户商品' : '客户信息')
const writable = computed(() => session.canAccess(['customers.write']))
const customerRows = ref<Customer[]>([])
const query = ref(''), status = ref<CustomerStatus | ''>(''), page = ref(0), total = ref(0)
const loading = ref(false), saving = ref(false), success = ref(''), error = ref(''), formError = ref('')
const labelProduct = ref<CustomerProduct>()
const labelBusy = ref(false), showLegacyLabels = ref(false)
const templateCustomer = ref<Customer>()
const deleteTarget = ref<CustomerProduct>(), deleting = ref(false), deleteError = ref('')
function requestDelete(item: CustomerProduct) { deleteTarget.value = item; deleteError.value = '' }
async function confirmDelete() {
  if (deleting.value || !deleteTarget.value) return
  deleting.value = true; deleteError.value = ''
  try {
    await customersApi.deleteProduct(deleteTarget.value.id, deleteTarget.value.version)
    selectedProducts.value=selectedProducts.value.filter(id=>id!==deleteTarget.value?.id);deleteTarget.value = undefined; success.value = '客户商品已删除，源产品及 SKU 保留。'; await load(true)
  } catch (e) { deleteError.value = message(e) }
  finally { deleting.value = false }
}
const opened = ref(false), discard = ref(false), editingId = ref<string>()
const dialog = ref<HTMLDialogElement>()
const editingProduct = ref<CustomerProduct>(), initial = ref('')
const blankTitle = (): InvoiceTitle => ({ invoiceTitle: '', taxNumber: '', registeredAddress: '', registeredPhone: '', bankName: '', bankAccount: '' })
const blankExportProfile=()=>({name:'',prefix:'',address:'',phone:'',fax:''})
const exportNameInput=ref<HTMLInputElement>()
const customerNameInput=ref<HTMLInputElement>()
type CustomerSection='basic'|'address'|'invoice'|'export'
const customerSection=ref<CustomerSection>('basic')
const customerSections=computed(()=>[
  {key:'basic',label:'基本资料'},
  {key:'address',label:'收货地址',count:customerForm.addresses?.length??0},
  {key:'invoice',label:'发票抬头',count:customerForm.invoiceTitles?.length??0},
  {key:'export',label:'出口资料'},
] as const)
function showCustomerSection(section:CustomerSection){
  customerSection.value=section
  const body=dialog.value?.querySelector('.business-dialog-fields')
  if(body)body.scrollTop=0
}
const blankCustomer = (): CustomerInput => ({ exportEnabled:false,exportProfile:blankExportProfile(),wechatImageId: '', addresses: [], invoiceTitles: [], name: '', account1688: '', contactPerson: '', phone: '', wechatId: '', invoiceTitle: '', taxNumber: '', registeredAddress: '', registeredPhone: '', bankName: '', bankAccount: '', defaultCustomer: false, address: '', remark: '', status: 'ACTIVE', version: undefined })
const blankProduct = (): CustomerProductInput => ({ customs: blankCustoms(), skuCode: '', customerId: '', productId: '', variantId: '', supplyPrice: '', priceUnit: '件', customerProductCode: '', requirements: '', status: 'ACTIVE', version: undefined })
const customerForm = reactive(blankCustomer()), productForm = reactive(blankProduct())
const entryEditor=ref<{kind:'invoice'|'address';index:number;value:InvoiceTitle|CustomerAddress}>()
const entryDialog=ref<InstanceType<typeof CustomerEntryEditor>>()
function editEntry(kind:'invoice'|'address',index=-1){
  if(saving.value||!writable.value||entryEditor.value)return
  if(index<0&&(kind==='invoice'?customerForm.invoiceTitles?.length??0:customerForm.addresses?.length??0)>=50)return
  const value=kind==='invoice'?(index<0?blankTitle():customerForm.invoiceTitles?.[index]):(index<0?{contactPerson:'',phone:'',address:'',defaultAddress:!customerForm.addresses?.length}:customerForm.addresses?.[index])
  if(value){
    customerSection.value=kind
    entryEditor.value={kind,index,value:{...value}}
  }
}
function applyEntry(value:InvoiceTitle|CustomerAddress){
  if(saving.value||!writable.value||!entryEditor.value)return
  const {kind,index}=entryEditor.value
  if(kind==='invoice'){
    const list=customerForm.invoiceTitles??(customerForm.invoiceTitles=[])
    if(index<0)list.push({...value as InvoiceTitle});else list[index]={...value as InvoiceTitle}
  }else{
    const list=customerForm.addresses??(customerForm.addresses=[]),entry={...value as CustomerAddress}
    if(entry.defaultAddress)list.forEach(a=>a.defaultAddress=false)
    if(index<0)list.push(entry);else list[index]=entry
    if(list.length&&!list.some(a=>a.defaultAddress))list[0]!.defaultAddress=true
  }
  entryEditor.value=undefined;formError.value=''
}
function defaultAddress(index:number){if(!saving.value)customerForm.addresses?.forEach((a,i)=>a.defaultAddress=i===index)}
function validateEntries(){
  const titles=customerForm.invoiceTitles??[]
  for(const [index,entry] of titles.entries()){
    if(Object.values(entry).some(v=>v.trim())&&(!entry.invoiceTitle.trim()||!validChinaPhone(entry.registeredPhone))){
      formError.value=!entry.invoiceTitle.trim()?'请填写开票抬头，或移除不用的信息。':PHONE_MESSAGE;editEntry('invoice',index);return false
    }
  }
  for(const [index,entry] of (customerForm.addresses??[]).entries()){
    if(!entry.address.trim()||!validChinaPhone(entry.phone)){formError.value=!entry.address.trim()?'请填写详细收货地址。':PHONE_MESSAGE;editEntry('address',index);return false}
  }
  return true
}
function removeAddress(index:number) {
  customerForm.addresses?.splice(index,1)
  if(customerForm.addresses?.length && !customerForm.addresses.some(a=>a.defaultAddress)) customerForm.addresses[0]!.defaultAddress=true
}
const wechatPreview=ref<string>()
async function uploadWechat(file:File){if(saving.value)return false;saving.value=true;formError.value='';try{customerForm.wechatImageId=(await catalogApi.uploadImage('CUSTOMER_WECHAT',file)).id}catch(e){formError.value=message(e);return false}finally{saving.value=false}}
const snapshot = () => JSON.stringify(isProduct.value ? {form:productForm,rows:batchProducts.value} : customerForm)
const routeCustomerId = computed(() => typeof route.query.customerId === 'string' ? route.query.customerId : '')
const customerFilter = ref(''), customerOptions = ref<Customer[]>([]), customersLoading = ref(false), customersError = ref('')
const selectedSku = ref<SkuListItemDto>(), skuPickerOpen = ref(false)
const batchProducts=ref<{sku:SkuListItemDto;form:CustomerProductInput}[]>([]), batchSaved=ref(0)
const productTab=ref<'basic'|'customs'>('basic'), customsRow=ref(0)
const productViewport=ref<InstanceType<typeof TableViewport>>()
const appliedProducts=ref<{q:string;status:CustomerStatus|''}>({q:'',status:''})
const productLoadFailed=ref(false)
const productCustomer=computed(()=>customerOptions.value.find(c=>c.id===productForm.customerId))
function removeBatchRow(index:number){
  batchProducts.value.splice(index,1)
  // 删除前面的商品时保留当前报关商品，删除当前商品时选中相邻行。
  if(index<customsRow.value)customsRow.value--
  else if(index===customsRow.value)customsRow.value=Math.min(index,Math.max(0,batchProducts.value.length-1))
}
function focusBatchRow(index:number,field='input'){
  nextTick(()=>{
    const rows=dialog.value?.querySelectorAll<HTMLElement>('.customer-batch-products tbody tr')
    const target=rows?.[index]?.querySelector<HTMLElement>(field)
    target?.focus({preventScroll:true})
    target?.scrollIntoView?.({block:'nearest',inline:'nearest'})
  })
}
watch(productTab,()=>{
  const body=dialog.value?.querySelector('.business-dialog-fields')
  if(body)body.scrollTop=0
},{flush:'post'})
const customsForm=computed<CustomsProfile>({get:()=> (editingId.value?productForm:batchProducts.value[customsRow.value]?.form)?.customs??blankCustoms(),set:value=>{const target=editingId.value?productForm:batchProducts.value[customsRow.value]?.form;if(target)target.customs=value}})
function setProductTab(tab:'basic'|'customs'){productTab.value=tab;if(tab==='customs'){const target=editingId.value?productForm:batchProducts.value[customsRow.value]?.form;if(target&&!target.customs)target.customs=blankCustoms()}}
async function showInvalidProductField(event:Event){
 if(!isProduct.value)return
 const input=event.target as HTMLInputElement, tab=input.closest('.customer-customs-pane')?'customs':'basic'
 if(productTab.value===tab)return
 event.preventDefault();productTab.value=tab;await nextTick();input.focus();input.reportValidity()
}
async function openCustoms(item:CustomerProduct){await open(item);setProductTab('customs')}
function addSkus(rows:SkuListItemDto[]){
  const first=batchProducts.value.length
  for(const sku of rows){
    if(!sku.variant.id||batchProducts.value.some(r=>r.sku.variant.id===sku.variant.id))continue
    batchProducts.value.push({sku,form:{...blankProduct(),productId:sku.productId,variantId:sku.variant.id}})
  }
  skuPickerOpen.value=false
  if(batchProducts.value.length>first){
    formError.value=''
    focusBatchRow(first)
  }
}
const activeCustomers = computed(() => customerOptions.value.filter(item => item.status === 'ACTIVE'))
const currentCustomer = computed(() => customerOptions.value.find(item => item.id === customerFilter.value))
const productGroups=ref<CustomerProductGroup[]>([]), totalChildren=ref(0)
const collapsedGroups=ref(new Set<string>())
const expandedGroups=computed(()=>productGroups.value.map(group=>group.productId).filter(id=>!collapsedGroups.value.has(id)))
const customsProduct=computed(()=>{
  const item=editingProduct.value
  if(item){
    const group=productGroups.value.find(group=>group.productId===item.productId)
    const row=group?.items.find(row=>row.product.id===item.id)
    return { name:item.productName, parent:group?.parentName, productId:item.productId, variantId:item.variantId,
      image:{imageAssetId:row?.imageId,imageUrl:row?.imageUrl}, skuCode:productForm.skuCode }
  }
  const row=batchProducts.value[customsRow.value]
  if(!row)return
  return { name:row.sku.variant.variantName, parent:row.sku.productName, productId:row.sku.productId,
    variantId:row.form.variantId, image:row.sku.variant, skuCode:row.form.skuCode }
})
const selectedProducts=ref<string[]>([]), orderOpening=ref(false), orderSaving=ref(false), orderError=ref(''), orderKey=ref('')
const orderSeed=ref<{customerId:string;products:CustomerProduct[]}>()
const canOrder=computed(()=>session.canAccess(['orders.write']))
const pageExpanded=computed(()=>productGroups.value.length>0 && expandedGroups.value.length===productGroups.value.length)
function togglePageGroups(){
  const collapse=pageExpanded.value
  for(const {productId} of productGroups.value){
    if(collapse)collapsedGroups.value.add(productId)
    else collapsedGroups.value.delete(productId)
  }
}
function toggleGroup(id:string){
  if(!collapsedGroups.value.delete(id))collapsedGroups.value.add(id)
}
function selectProducts(ids:string[],checked:boolean){
  if(!canOrder.value || orderOpening.value || orderSaving.value)return
  const next=checked?[...new Set([...selectedProducts.value,...ids])]:selectedProducts.value.filter(id=>!ids.includes(id))
  if(next.length>100){error.value='每张订单最多选择 100 个商品，请减少勾选后再试。';return}
  selectedProducts.value=next
}
async function batchOrder(){
  if(orderOpening.value || orderSaving.value || !canOrder.value || !selectedProducts.value.length || currentCustomer.value?.status!=='ACTIVE')return
  orderOpening.value=true;error.value='';orderError.value=''
  const customerId=customerFilter.value, sequence=loadSequence
  try{
    const products=await customersApi.orderSelection(customerId,[...selectedProducts.value])
    if(customerFilter.value!==customerId || sequence!==loadSequence)return
    orderKey.value=createRequestId();orderSeed.value={customerId,products}
  }catch(e){if(customerFilter.value===customerId && sequence===loadSequence)error.value=message(e)}finally{orderOpening.value=false}
}
async function saveBatchOrder(input:OrderInput){
  if(orderSaving.value || !orderSeed.value || !canOrder.value)return
  if(input.customerId!==orderSeed.value.customerId){orderError.value='请使用勾选商品所属的客户。';return}
  orderSaving.value=true;orderError.value=''
  try{
    const saved=await ordersApi.save(undefined,input,orderKey.value)
    orderSeed.value=undefined;selectedProducts.value=[];success.value=`客户订单 ${saved.orderNumber} 已创建并确认。`
  }catch(e){orderError.value=message(e)}finally{orderSaving.value=false}
}
let loadSequence = 0, directorySequence = 0
async function loadCustomers() {
  const sequence = ++directorySequence; customersLoading.value = true; customersError.value = ''
  try {
    const all: Customer[] = []
    for (let index = 0; ; index++) {
      const result = await customersApi.list({ page: index, size: 100 })
      if (sequence !== directorySequence) return
      all.push(...result.items)
      if (!result.items.length || all.length >= result.totalCount) break
    }
    customerOptions.value = all
    customerFilter.value = all.some(item => item.id === routeCustomerId.value) ? routeCustomerId.value : (all.find(item => item.defaultCustomer && item.status === 'ACTIVE')?.id ?? '')
    await load()
  } catch (e) { if (sequence === directorySequence) customersError.value = message(e) }
  finally { if (sequence === directorySequence) customersLoading.value = false }
}
function resetProductFilters(){
  query.value='';status.value=''
  appliedProducts.value={q:'',status:''}
  selectedProducts.value=[];collapsedGroups.value.clear();page.value=0
}
function changeCustomer() {
  resetProductFilters()
  productGroups.value=[];total.value=0;totalChildren.value=0
  void load()
}
function pickSku(row: SkuListItemDto) { selectedSku.value = row; productForm.productId = row.productId; productForm.variantId = row.variant.id ?? ''; addSkus([row]); skuPickerOpen.value = false }
function message(exception: unknown) { return exception instanceof Error ? exception.message : '请求失败，请重试。' }
async function load(keepPosition=false):Promise<void> {
  const viewport=productViewport.value?.$el as HTMLElement|undefined
  const previousTop=keepPosition?viewport?.scrollTop:0
  const previousLeft=keepPosition?viewport?.scrollLeft:0
  productLoadFailed.value=false
  const sequence = ++loadSequence; loading.value = true; error.value = ''
  if (isProduct.value && !customerFilter.value) { productGroups.value=[];totalChildren.value=0;total.value = 0; loading.value = false; return }
  try {
    const filters = { ...(isProduct.value?appliedProducts.value:{q:query.value.trim(),status:status.value}), page: page.value, size: listSize.value }
    if(isProduct.value){
      const result=await customersApi.productGroups({...filters,customerId:customerFilter.value})
      if(sequence!==loadSequence)return
      const lastPage=Math.max(0,Math.ceil(result.totalCount/listSize.value)-1)
      if(page.value>lastPage){page.value=lastPage;return load()}
      productGroups.value=result.items
      total.value=result.totalCount;totalChildren.value=result.totalChildCount
      const rows=result.items.flatMap(group=>group.items)
      const unavailable=new Set(rows.filter(row=>row.sourceStatus!=='ACTIVE'||row.product.status!=='ACTIVE'||row.product.customerStatus!=='ACTIVE').map(row=>row.product.id))
      selectedProducts.value=selectedProducts.value.filter(id=>!unavailable.has(id))
    }else{
      const result=await customersApi.list(filters)
      if(sequence!==loadSequence)return
      customerRows.value=result.items;total.value=result.totalCount
    }
  } catch (exception) {
    if (sequence === loadSequence) { productLoadFailed.value=isProduct.value; error.value = message(exception); customerRows.value = []; productGroups.value=[];totalChildren.value=0;total.value = 0 }
  }
  finally {
    if(sequence===loadSequence){
      loading.value=false
      if(keepPosition)nextTick(()=>{
        const area=productViewport.value?.$el as HTMLElement|undefined
        if(area && sequence===loadSequence){area.scrollTop=previousTop??0;area.scrollLeft=previousLeft??0}
      })
    }
  }
}
function search() {
  if(orderOpening.value)return
  if(isProduct.value)appliedProducts.value={q:query.value.trim(),status:status.value}
  selectedProducts.value=[];collapsedGroups.value.clear();page.value=0
  void load()
}
function turnPage(delta: number) { page.value += delta; void load() }
async function open(item?: Customer | CustomerProduct) {
  entryEditor.value=undefined
  customerSection.value='basic'
  productTab.value='basic';customsRow.value=0;editingId.value = item?.id; discard.value = false; formError.value = ''; success.value = ''
  Object.assign(customerForm, blankCustomer()); Object.assign(productForm, blankProduct())
  batchProducts.value=[];batchSaved.value=0;selectedSku.value = undefined; editingProduct.value = undefined; skuPickerOpen.value = false
  if (isProduct.value && !item) productForm.customerId = activeCustomers.value.find(customer => customer.defaultCustomer)?.id ?? ''
  if (item && 'customerId' in item) {
    Object.assign(productForm, { customerId: item.customerId, productId: item.productId, variantId: item.variantId,
      customs: item.customs ? JSON.parse(JSON.stringify(item.customs)) : blankCustoms(), skuCode: item.skuCode, supplyPrice: item.supplyPrice == null ? '' : String(item.supplyPrice), priceUnit: item.priceUnit, customerProductCode: item.customerProductCode,
      requirements: item.requirements, status: item.status, version: item.version })
    editingProduct.value = item
  } else if (item) {
    Object.assign(customerForm, { exportEnabled:item.exportEnabled??false,exportProfile:{...blankExportProfile(),...item.exportProfile},wechatImageId: item.wechatImageId ?? '', addresses: customerAddresses(item), invoiceTitles: item.invoiceTitles?.map(t => ({ ...t })) ?? [{ ...blankTitle(), invoiceTitle: item.invoiceTitle ?? '', taxNumber: item.taxNumber ?? '', registeredAddress: item.registeredAddress ?? '', registeredPhone: item.registeredPhone ?? '', bankName: item.bankName ?? '', bankAccount: item.bankAccount ?? '' }], name: item.name, account1688: item.account1688, contactPerson: item.contactPerson,
      phone: item.phone, wechatId: item.wechatId, invoiceTitle: item.invoiceTitle ?? '', taxNumber: item.taxNumber ?? '', registeredAddress: item.registeredAddress ?? '', registeredPhone: item.registeredPhone ?? '', bankName: item.bankName ?? '', bankAccount: item.bankAccount ?? '', defaultCustomer: item.defaultCustomer ?? false, address: item.address, remark: item.remark, status: item.status, version: item.version })
  }
  if(!isProduct.value)customerForm.invoiceTitles=(customerForm.invoiceTitles??[]).filter(entry=>Object.values(entry).some(value=>value.trim()))
  initial.value = snapshot(); opened.value = true
  await nextTick()
  dialog.value?.showModal()
  if(isProduct.value)dialog.value?.querySelector<HTMLElement>(editingId.value?'.customer-product-basic input':'.customer-sku-selection .single-select-trigger')?.focus()
  else customerNameInput.value?.focus()
}
async function chooseDefault(item: Customer) { await open(item); customerForm.defaultCustomer = true }
function close() { entryEditor.value=undefined;skuPickerOpen.value = false; dialog.value?.close(); opened.value = false; discard.value = false }
async function requestClose() {
  if (saving.value) return
  if(entryEditor.value){entryDialog.value?.requestClose();return}
  if (snapshot() === initial.value) { close(); return }
  discard.value = true
}
function keepEditing() { discard.value = false }
function escape() { if (discard.value) void keepEditing(); else void requestClose() }
function guardNavigation() {
  if(entryEditor.value){entryDialog.value?.requestClose();return false}
  if (!opened.value) return true
  if (saving.value) return false
  if (snapshot() !== initial.value) { void requestClose(); return false }
  close(); return true
}
onBeforeRouteLeave(guardNavigation); onBeforeRouteUpdate(guardNavigation)
async function save() {
  if (saving.value || discard.value || entryEditor.value || !writable.value) return
  formError.value = ''; success.value = ''
  if(!isProduct.value){
    // Bring the first invalid control into view before asking the browser to focus it.
    const fields=dialog.value?.querySelectorAll<HTMLInputElement|HTMLTextAreaElement>('input,textarea')
    const invalid=Array.from(fields??[]).find(field=>field.willValidate&&!field.validity.valid)
    if(invalid){
      showCustomerSection(invalid.closest('.customer-export-section')?'export':'basic')
      await nextTick()
      invalid.focus()
      invalid.reportValidity()
      return
    }
    if(!validateEntries())return
  }
  if (isProduct.value && (!productForm.customerId || (editingId.value ? !productForm.variantId : !batchProducts.value.length))) { setProductTab('basic'); formError.value = '请选择客户及具体 SKU。'; return }
  if (isProduct.value && productForm.supplyPrice !== '' && productForm.supplyPrice != null && !/^\d{1,12}(\.\d{1,2})?$/.test(String(productForm.supplyPrice))) { formError.value = '供货价须为非负金额，最多两位小数。'; return }
  if(isProduct.value && !editingId.value){
    const invalid=batchProducts.value.findIndex(({form})=>!form.priceUnit.trim() || (form.supplyPrice!=='' && form.supplyPrice!=null && !/^\d{1,12}(\.\d{1,2})?$/.test(String(form.supplyPrice))))
    if(invalid>=0){
      const unitMissing=!batchProducts.value[invalid]!.form.priceUnit.trim()
      formError.value=`第 ${invalid+1} 项${unitMissing?'请填写计价单位。':'供货价须为非负金额，最多两位小数。'}`
      setProductTab('basic')
      focusBatchRow(invalid,unitMissing?'input[maxlength="16"]':'input[type="number"]')
      return
    }
  }
  saving.value = true
  try {
    if(isProduct.value && !editingId.value){
      while(batchProducts.value.length){
        const row=batchProducts.value[0]!
        try{
          await customersApi.saveProduct(undefined,{
            ...row.form,
            customs:row.form.customs?customsInput(row.form.customs):null,
            customerId:productForm.customerId,
            supplyPrice:row.form.supplyPrice===''?null:row.form.supplyPrice,
          })
          removeBatchRow(0)
          batchSaved.value++
        }catch(e){
          customsRow.value=0
          setProductTab('basic')
          focusBatchRow(0)
          throw new Error(`已保存 ${batchSaved.value} 项，「${row.sku.variant.variantName}」保存失败。
${message(e)}。请处理剩余商品后重试。`,{cause:e})
        }
      }
    }else if(isProduct.value){
      await customersApi.saveProduct(editingId.value, {
        ...productForm,
        customs:productForm.customs?customsInput(productForm.customs):null,
        supplyPrice:productForm.supplyPrice===''?null:productForm.supplyPrice,
      })
      if(productForm.status==='DISABLED')selectedProducts.value=selectedProducts.value.filter(id=>id!==editingId.value)
    }else{
      const invoiceTitles = (customerForm.invoiceTitles ?? []).filter(t => Object.values(t).some(v => v.trim()))
      if (invoiceTitles.some(t => !t.invoiceTitle.trim())) { formError.value = '请填写每组开票信息的抬头，或移除不用的信息。'; return }
      await customersApi.save(editingId.value, { ...customerForm, ...(invoiceTitles[0] ?? blankTitle()), invoiceTitles, name: customerForm.name.trim() })
    }
    const keepPosition=isProduct.value && !!editingId.value && customerFilter.value===productForm.customerId
    if(isProduct.value && !keepPosition){
      if(customerFilter.value!==productForm.customerId)resetProductFilters()
      customerFilter.value=productForm.customerId
      page.value=0
    }
    close(); success.value = `${title.value}已保存。`; await load(keepPosition)
  } catch (exception) { formError.value = message(exception) }
  finally { saving.value = false }
}
watch(() => [props.kind, routeCustomerId.value], () => {
  customerRows.value = []; total.value = 0
  productGroups.value=[];resetProductFilters();totalChildren.value=0
  success.value = ''; customersLoading.value=false; loadSequence++; directorySequence++; customerFilter.value = ''; if (isProduct.value) void loadCustomers(); else void load()
}, { immediate: true })
watch(()=>[props.kind,route.query.editCustomer,route.query.section],async()=>{
 if(isProduct.value||typeof route.query.editCustomer!=='string'||!writable.value)return
 try{
   await open(await customersApi.get(route.query.editCustomer))
   if(route.query.section==='export'){
     showCustomerSection('export')
     await nextTick()
     const target=exportNameInput.value??dialog.value?.querySelector<HTMLButtonElement>('.customer-export-toggle button')
     target?.focus()
   }
 }
 catch(e){error.value=message(e)}
},{immediate:true})
</script>

<template>
  <section
    class="page-stack customer-management business-workbench"
    :class="{'customer-products-workspace':isProduct}"
  >
    <CustomerOrderEditor
      v-if="orderSeed"
      :seed="orderSeed"
      :busy="orderSaving"
      :error="orderError"
      @close="!orderSaving && (orderSeed=undefined)"
      @save="saveBatchOrder"
    />
    <CustomerLabelTemplates
      v-if="templateCustomer"
      :customer-id="templateCustomer.id"
      :customer-name="templateCustomer.name"
      @close="templateCustomer = undefined"
    />
    <CatalogDeleteDialog
      v-if="deleteTarget"
      title="删除客户商品"
      :name="deleteTarget.customerName + ' · ' + deleteTarget.skuCode + ' · ' + deleteTarget.productName"
      description="删除后不再显示于客户商品列表，也不能用于新建单据；不删除源产品、SKU 或其他客户的商品。"
      notice="历史单据及当时的商品信息保留，已有单据可继续处理。后台保留删除记录，页面暂不提供恢复入口。"
      :busy="deleting"
      :error="deleteError"
      @cancel="!deleting && (deleteTarget = undefined)"
      @confirm="confirmDelete"
    />
    <SuccessToast :message="success" /><SuccessToast
      :message="error"
      tone="error"
    />
    <form
      class="panel operation-form filter-panel supplier-filters filter-bar"
      @submit.prevent="search"
    >
      <label
        v-if="isProduct"
        class="product-customer-filter"
      >当前客户<select
        v-model="customerFilter"
        v-single-select
        aria-label="当前客户"
        :disabled="customersLoading || orderOpening"
        @change="changeCustomer"
      ><option value="">请选择客户</option><option
        v-for="customer in customerOptions"
        :key="customer.id"
        :value="customer.id"
      >{{ customer.name }}{{ customer.defaultCustomer ? '（默认）' : '' }}{{ customer.status === 'DISABLED' ? '（停用）' : '' }}</option></select></label>
      <label :class="{'product-keyword':isProduct}">关键字<input
        v-model="query"
        :type="isProduct?'search':'text'"
        maxlength="128"
        :placeholder="isProduct ? '搜索商品名称、客户 SKU、编码或特殊需求' : '搜索客户名称、1688账号、联系人或手机号'"
      ></label>
      <label :class="{'product-status-filter':isProduct}">状态<select
        v-model="status"
        v-single-select
      ><option value="">全部</option><option value="ACTIVE">启用</option><option value="DISABLED">停用</option></select></label>
      <button
        type="submit"
        :disabled="loading || orderOpening"
      >
        {{ loading ? '查询中…' : '查询' }}
      </button>
      <button
        v-if="isProduct"
        type="button"
        class="filter-reset-button"
        :disabled="orderOpening"
        @click="resetProductFilters();load()"
      >
        重置
      </button>
      <div
        v-if="!isProduct && writable"
        class="material-toolbar business-toolbar customer-directory-create"
      >
        <button
          type="button"
          @click="open()"
        >
          新增客户
        </button>
      </div>
    </form>
    <p
      v-if="isProduct && customersError"
      class="product-directory-error"
      role="alert"
    >
      {{ customersError }} <button
        type="button"
        class="text-action"
        @click="loadCustomers"
      >
        重新加载客户
      </button>
    </p>
    <article
      :class="isProduct ? 'panel table-panel' : 'customer-directory'"
      :aria-busy="loading"
    >
      <div
        v-if="isProduct"
        class="material-toolbar business-toolbar product-actions"
      >
        <button
          v-if="writable"
          type="button"
          :disabled="customersLoading || !!customersError || !activeCustomers.length || orderOpening"
          @click="open()"
        >
          <svg
            aria-hidden="true"
            width="15"
            height="15"
            viewBox="0 0 16 16"
            fill="none"
          ><path
            d="M8 2v12M2 8h12"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linecap="round"
          /></svg>新增客户商品
        </button>
        <button
          type="button"
          class="page-expand"
          :disabled="!productGroups.length || loading || orderOpening"
          @click="togglePageGroups"
        >
          <svg
            aria-hidden="true"
            width="15"
            height="15"
            viewBox="0 0 16 16"
            fill="none"
          ><path
            :d="pageExpanded?'m4 2 4 4 4-4M4 14l4-4 4 4':'m4 6 4-4 4 4m-8 4 4 4 4-4'"
            stroke="currentColor"
            stroke-width="1.5"
            stroke-linecap="round"
            stroke-linejoin="round"
          /></svg>
          {{ pageExpanded?'收起本页':'展开本页' }}
        </button>
        <span
          v-if="currentCustomer?.status==='DISABLED'"
          class="product-customer-disabled"
        >客户已停用，无法下单</span>
        <template v-if="canOrder">
          <span
            class="customer-selection-summary"
            :class="{'has-selection':selectedProducts.length>0}"
            aria-live="polite"
          >
            <template v-if="selectedProducts.length">
              已勾选 <strong>{{ selectedProducts.length }}</strong> 个商品
              <button
                type="button"
                class="clear-product-selection"
                :disabled="orderOpening"
                @click="selectedProducts=[]"
              >清空已选</button>
            </template>
            <template v-else-if="currentCustomer?.status==='ACTIVE'">勾选商品后可批量下单</template>
          </span>
          <button
            type="button"
            class="customer-batch-order"
            :disabled="loading || orderOpening || !selectedProducts.length || currentCustomer?.status!=='ACTIVE'"
            @click="batchOrder"
          >
            {{ orderOpening?'正在准备…':'批量下客户订单' }}
          </button>
        </template>
      </div>
      <p
        v-if="loading || (isProduct && customersLoading)"
        class="data-state"
      >
        正在加载…
      </p>
      <div
        v-else
        class="table-scroll"
      >
        <TableViewport
          v-if="isProduct"
          ref="productViewport"
          aria-label="客户商品列表"
        >
          <CustomerProductGroupTable
            v-if="isProduct"
            :groups="productGroups"
            :selected="selectedProducts"
            :expanded="expandedGroups"
            :selectable="canOrder"
            :writable="writable"
            :deletable="session.canAccess(['customers.delete'])"
            :busy="orderOpening || deleting"
            @select="selectProducts"
            @expand="toggleGroup"
            @edit="open"
            @customs="openCustoms"
            @labels="showLegacyLabels=false;labelProduct=$event"
            @delete="requestDelete"
          />
        </TableViewport>
        <div
          v-else
          class="customer-card-grid"
        >
          <CustomerInfoCard
            v-for="item in customerRows"
            :key="item.id"
            :customer="item"
            :writable="writable"
            @edit="open"
            @default="chooseDefault"
            @templates="templateCustomer=$event"
            @wechat="wechatPreview=$event"
          />
        </div>
      </div>
      <p
        v-if="!loading && !(isProduct ? customersLoading || customersError || productGroups.length : customerRows.length)"
        class="data-state"
      >
        <template v-if="isProduct && productLoadFailed">
          商品加载失败 <button
            type="button"
            class="text-action"
            @click="load()"
          >
            重新加载
          </button>
        </template>
        <template v-else-if="isProduct && !customerFilter">
          请选择客户后查看商品。
        </template>
        <template v-else-if="isProduct && (appliedProducts.q || appliedProducts.status)">
          没有匹配的客户商品。<button
            type="button"
            class="text-action"
            @click="resetProductFilters();load()"
          >
            清除筛选
          </button>
        </template>
        <template v-else-if="isProduct">
          该客户暂无商品。
        </template>
        <template v-else>
          {{ error ? '加载失败，请点击查询重试。' : '暂无符合条件的记录。' }}
        </template>
      </p>
      <ListPagination
        v-model:page-size="listSize"
        :page="page + 1"
        :total="total"
        :disabled="loading || orderOpening"
        @update:page="turnPage($event - 1 - page)"
      >
        <template
          v-if="isProduct"
          #summary
        >
          共 {{ total }} 个父体 · {{ totalChildren }} 个子体
        </template>
      </ListPagination>
    </article>
    <AccessDialog
      v-if="labelProduct"
      :key="labelProduct.id"
      title="商品标签管理"
      dialog-class="customer-product-label-dialog business-dialog business-detail"
      :busy="labelBusy"
      wide
      @close="labelProduct = undefined"
    >
      <div class="customer-label-context">
        <strong>{{ labelProduct.productName }}</strong>
        <span>{{ labelProduct.customerName }}</span>
        <span>客户 SKU {{ labelProduct.skuCode || '未维护' }}</span>
      </div>
      <p class="document-hint">
        标签仅用于当前客户的这件商品，其他客户的同款商品不会共用。
      </p>
      <SkuDocumentsPanel
        :customer-product-id="labelProduct.id"
        :product-id="labelProduct.productId"
        :variant-id="labelProduct.variantId"
        kind="LABEL"
        @busy="labelBusy = $event"
      />
      <template v-if="session.canAccess(['products.read'])">
        <button
          type="button"
          class="secondary-button"
          :disabled="labelBusy"
          @click="showLegacyLabels = !showLegacyLabels"
        >
          {{ showLegacyLabels ? '收起历史 SKU 标签' : '查看历史 SKU 标签（未分配客户）' }}
        </button>
        <section v-if="showLegacyLabels">
          <p class="document-hint">
            历史文件只读保留。确认属于当前客户后，可下载并上传到上方客户商品标签中。
          </p>
          <SkuDocumentsPanel
            :product-id="labelProduct.productId"
            :variant-id="labelProduct.variantId"
            kind="LABEL"
            readonly
          />
        </section>
      </template>
    </AccessDialog>
    <dialog
      v-if="opened"
      ref="dialog"
      class="customer-dialog business-dialog business-native-form"
      :class="{'customer-product-dialog':isProduct,'customer-dialog--batch':isProduct && !editingId,'customer-dialog--customs':isProduct && productTab==='customs','customer-profile-dialog':!isProduct}"
      :aria-label="`${!writable ? '查看' : editingId ? '编辑' : '新增'}${title}`"
      @cancel.prevent="escape"
    >
      <form
        class="panel operation-form operation-dialog__card"
        :novalidate="!isProduct"
        @submit.prevent="save"
        @invalid.capture="showInvalidProductField"
      >
        <header class="business-dialog-heading">
          <h2 class="form-wide">
            {{ !writable ? '查看' : editingId ? '编辑' : '新增' }}{{ title }}
          </h2>
          <span
            v-if="!isProduct && customerSection!=='basic' && customerForm.name"
            class="customer-profile-context"
            :title="customerForm.name"
          >{{ customerForm.name }}</span><button
            class="operation-dialog__close"
            type="button"
            aria-label="关闭表单"
            :disabled="saving"
            @click="requestClose"
          >
            ×
          </button>
        </header>
        <nav
          v-if="!isProduct"
          class="customer-profile-nav"
          aria-label="客户资料分区"
        >
          <button
            v-for="section in customerSections"
            :key="section.key"
            type="button"
            :aria-pressed="customerSection===section.key"
            :disabled="saving"
            @click="showCustomerSection(section.key)"
          >
            {{ section.label }}
            <span v-if="'count' in section">{{ section.count }}</span>
          </button>
        </nav>
        <nav
          v-else
          class="customer-profile-nav product-form-tabs"
          aria-label="客户商品资料"
        >
          <button
            type="button"
            :aria-pressed="productTab==='basic'"
            :disabled="saving"
            @click="setProductTab('basic')"
          >
            基础信息
          </button>
          <button
            type="button"
            :aria-pressed="productTab==='customs'"
            :disabled="saving"
            @click="setProductTab('customs')"
          >
            报关资料
          </button>
        </nav>
        <div class="business-dialog-fields">
          <template v-if="!isProduct">
            <section
              v-show="customerSection==='basic'"
              class="form-wide customer-profile-fields"
              aria-label="基本资料"
            >
              <div class="customer-profile-name">
                <label for="customer-profile-name">客户名称 <span class="required">*</span></label>
                <label class="business-checkbox customer-profile-default">
                  <input
                    v-model="customerForm.defaultCustomer"
                    type="checkbox"
                    :disabled="saving"
                  >设为默认客户<span>新增发货时自动选中</span>
                </label>
                <input
                  id="customer-profile-name"
                  ref="customerNameInput"
                  v-model="customerForm.name"
                  pattern=".*\S.*"
                  title="请填写客户名称"
                  required
                  maxlength="128"
                  :disabled="saving"
                  placeholder="公司或客户名称"
                >
              </div>
              <label>联系人<input
                v-model="customerForm.contactPerson"
                maxlength="64"
                :disabled="saving"
              ></label>
              <label>手机号<input
                v-model="customerForm.phone"
                v-phone="'mobile'"
                type="tel"
                maxlength="32"
                :disabled="saving"
              ></label>
              <label>微信<input
                v-model="customerForm.wechatId"
                maxlength="100"
                :disabled="saving"
              ></label>
              <label>1688账号<input
                v-model="customerForm.account1688"
                maxlength="100"
                :disabled="saving"
                placeholder="客户的1688会员账号"
              ></label>
              <div class="customer-wechat-upload">
                <div class="customer-wechat-heading">
                  <span>上传微信名片</span>
                  <small>PNG、JPG 或 WebP，单张不超过 5 MB，保存客户后关联</small>
                </div>
                <div
                  v-if="customerForm.wechatImageId"
                  class="customer-wechat-preview"
                >
                  <button
                    type="button"
                    class="image-button"
                    @click="wechatPreview=customerForm.wechatImageId || undefined"
                  >
                    <AuthenticatedCatalogImage
                      :image-id="customerForm.wechatImageId"
                      alt="微信名片"
                    />
                  </button><button
                    type="button"
                    class="ui-image-remove"
                    :disabled="saving"
                    @click="customerForm.wechatImageId=''"
                  >
                    移除图片
                  </button>
                </div>
                <SingleFileUpload
                  :key="editingId || 'new'"
                  title="微信名片"
                  compact
                  hint="选择或粘贴后立即上传，保存客户后关联"
                  accept=".png,.jpg,.jpeg,.webp"
                  :max-mb="5"
                  :disabled="saving"
                  :upload="uploadWechat"
                />
              </div>
              <label class="customer-profile-remark">
                <span>备注<small>{{ customerForm.remark?.length??0 }} / 500</small></span>
                <textarea
                  v-model="customerForm.remark"
                  aria-label="客户备注"
                  rows="3"
                  maxlength="500"
                  :disabled="saving"
                  placeholder="填写与客户沟通、收货或开票时的注意事项"
                />
              </label>
              <p class="customer-help">
                默认客户不能直接停用，请先将其他客户设为默认。停用客户后保留既有商品记录，但不可新增或启用该客户的报价。
              </p>
            </section>
            <section
              v-show="customerSection==='address'"
              class="form-wide customer-entry-section"
            >
              <div class="customer-entry-heading">
                <p>新建订单时优先使用默认收货地址。</p><button
                  type="button"
                  class="customer-entry-add"
                  :disabled="saving||(customerForm.addresses?.length??0)>=50"
                  @click="editEntry('address')"
                >
                  添加收货地址
                </button>
              </div>
              <div
                v-if="customerForm.addresses?.length"
                class="customer-entry-cards"
              >
                <article
                  v-for="(entry,index) in customerForm.addresses"
                  :key="index"
                  class="customer-entry-card customer-address-summary"
                  :class="{'is-default':entry.defaultAddress}"
                >
                  <div class="customer-entry-card-heading">
                    <h4>{{ entry.contactPerson||'未填写收货人' }}</h4><span
                      v-if="entry.defaultAddress"
                      class="customer-entry-default-badge"
                    >默认地址</span>
                  </div><p>{{ entry.phone||'未填写联系电话' }}</p><p class="customer-entry-address-text">
                    {{ entry.address||'待补充详细地址' }}
                  </p>
                  <div class="customer-entry-actions">
                    <button
                      type="button"
                      :disabled="saving"
                      class="customer-detail-edit"
                      @click="editEntry('address',index)"
                    >
                      编辑地址
                    </button><button
                      v-if="!entry.defaultAddress"
                      type="button"
                      :disabled="saving"
                      @click="defaultAddress(index)"
                    >
                      设为默认地址
                    </button><button
                      type="button"
                      :disabled="saving"
                      class="customer-entry-remove"
                      @click="removeAddress(index)"
                    >
                      移除地址
                    </button>
                  </div>
                </article>
              </div>
              <p
                v-else
                class="customer-entry-empty"
              >
                暂无收货地址，添加后可在订单中选用。
              </p>
            </section>
            <section
              v-show="customerSection==='invoice'"
              class="form-wide customer-entry-section"
            >
              <div class="customer-entry-heading">
                <p>可添加多个抬头，开票时按需选择。</p><button
                  type="button"
                  class="customer-entry-add"
                  :disabled="saving||(customerForm.invoiceTitles?.length??0)>=50"
                  @click="editEntry('invoice')"
                >
                  添加发票抬头
                </button>
              </div>
              <div
                v-if="customerForm.invoiceTitles?.length"
                class="customer-entry-cards"
              >
                <article
                  v-for="(entry,index) in customerForm.invoiceTitles"
                  :key="index"
                  class="customer-entry-card customer-invoice-summary"
                >
                  <h4>{{ entry.invoiceTitle||'待补充抬头名称' }}</h4><p>税号：{{ entry.taxNumber||'未填写' }}</p><p v-if="entry.bankName">
                    {{ entry.bankName }}
                  </p>
                  <div class="customer-entry-actions">
                    <button
                      type="button"
                      :disabled="saving"
                      class="customer-detail-edit"
                      @click="editEntry('invoice',index)"
                    >
                      编辑抬头
                    </button><button
                      type="button"
                      :disabled="saving"
                      class="customer-entry-remove"
                      @click="customerForm.invoiceTitles?.splice(index,1)"
                    >
                      移除此抬头
                    </button>
                  </div>
                </article>
              </div>
              <p
                v-else
                class="customer-entry-empty"
              >
                暂无发票抬头，需要开票时可添加。
              </p>
            </section>
            <section
              v-show="customerSection==='export'"
              class="form-wide customer-export-section"
            >
              <div class="customer-export-heading">
                <h3>境内发货人信息</h3><label class="customer-export-toggle"><span>是否境外出口</span><button
                  type="button"
                  role="switch"
                  :aria-checked="customerForm.exportEnabled"
                  aria-label="是否境外出口"
                  :class="{'is-on':customerForm.exportEnabled}"
                  :disabled="saving"
                  @click="customerForm.exportEnabled=!customerForm.exportEnabled"
                ><span />{{ customerForm.exportEnabled?'是':'否' }}</button></label>
              </div>
              <p class="customer-export-hint">
                {{ customerForm.exportEnabled?'新建报关单据时可选择该客户作为境内发货人。':'开启境外出口后可维护报关所需的公司资料。关闭后仍保留已填写的资料。' }}
              </p>
              <div
                v-if="customerForm.exportEnabled && customerForm.exportProfile"
                class="customer-export-fields"
              >
                <label><span>公司名称 <span class="required">*</span></span><input
                  ref="exportNameInput"
                  v-model.trim="customerForm.exportProfile.name"
                  required
                  maxlength="300"
                  :disabled="saving"
                  aria-label="出口公司名称"
                ></label>
                <label><span>公司简称 <span class="required">*</span></span><input
                  v-model.trim="customerForm.exportProfile.prefix"
                  required
                  pattern="[A-Za-z]{1,20}"
                  title="请填写 1 至 20 个英文字母"
                  maxlength="20"
                  :disabled="saving"
                  placeholder="例如 XMH，用于生成单据编号"
                ></label>
                <label class="form-wide"><span>公司地址 <span class="required">*</span></span><input
                  v-model.trim="customerForm.exportProfile.address"
                  required
                  maxlength="1000"
                  :disabled="saving"
                ></label>
                <label><span>联系电话 <span class="required">*</span></span><input
                  v-model.trim="customerForm.exportProfile.phone"
                  v-phone
                  required
                  maxlength="100"
                  :disabled="saving"
                ></label>
                <label>传真（选填）<input
                  v-model.trim="customerForm.exportProfile.fax"
                  maxlength="100"
                  :disabled="saving"
                ></label>
              </div>
            </section>
          </template>
          <template v-else>
            <div
              v-if="editingProduct && productTab==='basic'"
              class="product-edit-context"
            >
              <strong>{{ editingProduct.productName }}</strong>
              <span>{{ editingProduct.customerName }}</span>
              <span>客户 SKU {{ editingProduct.skuCode || '未维护' }}</span>
              <small>客户与关联产品已锁定，客户 SKU 编码可修改。</small>
            </div>
            <fieldset
              v-show="productTab==='basic'"
              class="customer-product-basic form-wide"
              :disabled="saving || !writable"
            >
              <template v-if="!editingId">
                <div class="form-wide customer-sku-selection">
                  <label><span>客户 <span class="required">*</span></span><select
                    v-model="productForm.customerId"
                    v-single-select
                    aria-label="选择客户"
                    required
                    :disabled="saving || customersLoading || batchSaved>0"
                  ><option value="">请选择启用客户</option><option
                    v-for="customer in activeCustomers"
                    :key="customer.id"
                    :value="customer.id"
                  >{{ customer.name }}{{ customer.defaultCustomer ? '（默认）' : '' }}</option></select></label>
                  <button
                    type="button"
                    class="primary-button"
                    :disabled="saving"
                    @click="skuPickerOpen = true"
                  >
                    选择产品 SKU（可多选）
                  </button>
                  <span
                    v-if="batchProducts.length"
                    class="batch-counter"
                  >待保存 <strong>{{ batchProducts.length }}</strong> 项</span>
                </div>
                <div
                  v-if="currentCustomer?.status==='ACTIVE' && productForm.customerId!==currentCustomer.id && !batchSaved"
                  class="form-wide product-owner-hint"
                >
                  <span>当前查看的是「{{ currentCustomer.name }}」。{{ productCustomer?'新增商品将保存到「'+productCustomer.name+'」。':'请选择商品所属客户。' }}</span>
                  <button
                    type="button"
                    :disabled="saving"
                    @click="productForm.customerId=currentCustomer.id"
                  >
                    使用当前客户
                  </button>
                </div>
                <div
                  class="form-wide customer-batch-products"
                  :class="{ 'customer-batch-products--empty': !batchProducts.length }"
                >
                  <table
                    v-if="batchProducts.length"
                    class="data-table batch-product-table"
                  >
                    <colgroup><col class="batch-img"><col class="batch-name"><col class="batch-sku"><col class="batch-price"><col class="batch-unit"><col class="batch-code"><col><col class="batch-delete"></colgroup>
                    <thead><tr><th>图片</th><th>商品 / 父体</th><th>客户 SKU 编码</th><th>供货价（元）</th><th>单位 <span class="required">*</span></th><th>客户产品编码</th><th>产品特殊需求</th><th>操作</th></tr></thead><tbody>
                      <tr
                        v-for="(row,index) in batchProducts"
                        :key="row.sku.variant.id"
                      >
                        <td>
                          <ShipmentProductImage
                            :product-id="row.sku.productId"
                            :variant-id="row.sku.variant.id"
                            :alt="row.sku.variant.variantName"
                          />
                        </td>
                        <td class="batch-product-name">
                          <strong><span class="batch-index">{{ index+1 }}.</span> {{ row.sku.variant.variantName }}</strong>
                          <small>父体 {{ row.sku.productName }}</small>
                        </td>
                        <td data-label="客户 SKU 编码">
                          <input
                            v-model.trim="row.form.skuCode"
                            maxlength="64"
                            :disabled="saving"
                            :aria-label="`商品${index+1}SKU编码`"
                            placeholder="该客户使用的 SKU"
                          >
                        </td>
                        <td data-label="供货价（元）">
                          <input
                            v-model="row.form.supplyPrice"
                            type="number"
                            min="0"
                            step="0.01"
                            :disabled="saving"
                            :aria-label="`商品${index+1}供货价`"
                            placeholder="可留空"
                          >
                        </td>
                        <td data-label="单位 *">
                          <input
                            v-model="row.form.priceUnit"
                            required
                            maxlength="16"
                            :disabled="saving"
                            :aria-label="`商品${index+1}计价单位`"
                          >
                        </td>
                        <td data-label="客户产品编码">
                          <input
                            v-model="row.form.customerProductCode"
                            maxlength="128"
                            :disabled="saving"
                            :aria-label="`商品${index+1}客户产品编码`"
                          >
                        </td>
                        <td data-label="产品特殊需求">
                          <textarea
                            v-model="row.form.requirements"
                            rows="2"
                            maxlength="2000"
                            :disabled="saving"
                            :aria-label="`商品${index+1}特殊需求`"
                            placeholder="如包装、贴标要求"
                          />
                        </td>
                        <td>
                          <button
                            type="button"
                            :disabled="saving"
                            class="customer-batch-remove"
                            :aria-label="`移除第 ${index+1} 项商品`"
                            @click="removeBatchRow(index)"
                          >
                            移除
                          </button>
                        </td>
                      </tr>
                    </tbody>
                  </table>
                  <div
                    v-else
                    class="batch-empty"
                  >
                    <svg
                      width="36"
                      height="36"
                      viewBox="0 0 32 32"
                      fill="none"
                      stroke="currentColor"
                      stroke-width="1.5"
                      stroke-linejoin="round"
                      aria-hidden="true"
                    >
                      <path d="m16 3 12 6.5v13L16 29 4 22.5v-13L16 3Zm0 26V16M4 9.5 16 16l12-6.5M10 6l12 6.7V18" />
                    </svg>
                    <strong>选择产品 SKU 后，在这里填写客户报价和需求</strong>
                    <span>可跨页勾选多个商品，供货价未确定时可先留空。</span>
                  </div>
                </div>
              </template>
              <template v-if="editingId">
                <label class="product-identifier">客户 SKU 编码<input
                  v-model.trim="productForm.skuCode"
                  maxlength="64"
                  :disabled="saving"
                  placeholder="该客户使用的 SKU"
                ></label>
                <label class="product-identifier">客户产品编码<input
                  v-model="productForm.customerProductCode"
                  maxlength="128"
                  :disabled="saving"
                  placeholder="客户内部的产品编号"
                ></label>
                <label>供货价（元，可留空）<input
                  v-model="productForm.supplyPrice"
                  type="number"
                  min="0"
                  max="999999999999.99"
                  step="0.01"
                  :disabled="saving"
                  placeholder="0.00"
                ></label>
                <label>计价单位 *<input
                  v-model="productForm.priceUnit"
                  required
                  maxlength="16"
                  :disabled="saving"
                  placeholder="如：件、套、箱"
                ></label>
                <label>状态<select
                  v-model="productForm.status"
                  v-single-select
                  :disabled="saving"
                ><option value="ACTIVE">启用</option><option value="DISABLED">停用</option></select></label>
                <label class="form-wide edit-requirements"><span>产品特殊需求 <small>{{ productForm.requirements?.length || 0 }}/2000</small></span><textarea
                  v-model="productForm.requirements"
                  rows="4"
                  maxlength="2000"
                  :disabled="saving"
                  placeholder="填写包装、颜色、贴标和配件要求，也可注明税费及运费约定"
                /></label>
              </template>
              <p
                v-if="editingId || batchProducts.length"
                class="form-wide customer-help"
              >
                每位客户的同款商品只需添加一次，客户 SKU 和供货价分别维护。
              </p>
            </fieldset>
            <section
              v-show="productTab==='customs'"
              class="form-wide customer-customs-pane"
            >
              <div
                v-if="customsProduct"
                class="customs-product-context"
              >
                <CustomerProductImage
                  :key="customsProduct.variantId"
                  :product-id="customsProduct.productId"
                  :variant-id="customsProduct.variantId"
                  :image="customsProduct.image"
                  :alt="customsProduct.name"
                />
                <div class="customs-product-identity">
                  <div class="customs-product-meta">
                    <strong>{{ productCustomer?.name || editingProduct?.customerName || '当前客户' }}</strong>
                    <span v-if="customsProduct.parent">父体 {{ customsProduct.parent }}</span>
                    <span v-if="customsProduct.skuCode">客户 SKU {{ customsProduct.skuCode }}</span>
                  </div>
                  <label
                    v-if="!editingId"
                    class="customs-current-product"
                  >
                    <span>当前商品 {{ customsRow + 1 }} / {{ batchProducts.length }}</span>
                    <select
                      v-model="customsRow"
                      v-single-select
                      aria-label="当前商品"
                      :disabled="saving"
                      @change="setProductTab('customs')"
                    ><option
                      v-for="(row,index) in batchProducts"
                      :key="row.sku.variant.id"
                      :value="index"
                    >{{ index+1 }}. {{ row.sku.variant.variantName }}{{ row.form.skuCode?' · '+row.form.skuCode:'' }}</option></select>
                  </label>
                  <strong v-else>{{ customsProduct.name }}</strong>
                </div>
              </div>
              <CustomerCustomsFields
                v-if="editingId || batchProducts.length"
                :key="`${productForm.customerId}:${editingId || batchProducts[customsRow]?.sku.variant.id || ''}`"
                v-model="customsForm"
                :exclude-id="editingId || ''"
                :active="productTab === 'customs'"
                :disabled="saving || !writable"
              />
              <p
                v-else
                class="data-state"
              >
                请先在基础信息中选择客户和产品 SKU。
                <button
                  type="button"
                  class="text-action"
                  @click="setProductTab('basic')"
                >
                  返回基础信息
                </button>
              </p>
            </section>
          </template>
        </div>
        <p
          v-if="formError"
          class="customer-profile-error"
          role="alert"
        >
          {{ formError }}
        </p>
        <div class="operation-form__actions ui-dialog-actions">
          <span
            v-if="isProduct && !editingId && batchProducts.length"
            class="product-save-summary"
            :title="productCustomer?.name"
          >
            {{ batchSaved?'已保存 '+batchSaved+' 项，剩余 '+batchProducts.length+' 项':productCustomer?.name || '请选择客户' }}
          </span>
          <button
            type="button"
            class="secondary-button"
            :disabled="saving"
            @click="requestClose"
          >
            {{ writable?'取消':'关闭' }}
          </button><button
            v-if="writable"
            type="submit"
            :disabled="saving"
          >
            {{ saving ? '保存中…' : '保存' }}
          </button>
        </div>
      </form>
    </dialog>
    <CustomerEntryEditor
      v-if="entryEditor"
      ref="entryDialog"
      :kind="entryEditor.kind"
      :value="entryEditor.value"
      :is-new="entryEditor.index<0"
      :busy="saving"
      @apply="applyEntry"
      @close="entryEditor=undefined"
    />
    <UnsavedChangesDialog
      v-if="discard"
      @keep="discard = false"
      @discard="close"
    />

    <CustomerSkuPicker
      v-if="skuPickerOpen"
      :selected-id="productForm.variantId"
      :multiple="!editingId"
      :existing-ids="batchProducts.map(row=>row.sku.variant.id!)"
      @confirm="addSkus"
      @close="skuPickerOpen = false"
      @select="pickSku"
    />
  </section>
  <AccessDialog
    v-if="wechatPreview"
    title="微信名片"
    @close="wechatPreview=undefined"
  >
    <AuthenticatedCatalogImage
      :image-id="wechatPreview"
      variant="original"
      alt="微信名片"
      class="customer-wechat-full"
    />
  </AccessDialog>
</template>

<style scoped>

.customer-title-card { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; min-width: 0; border: 1px solid #dbe1ea; border-radius: 8px; padding: 16px; }
.customer-management { min-width: 0; grid-template-columns: minmax(0, 1fr); }
.customer-management :is(.table-panel, .table-scroll) { min-width: 0; max-width: 100%; }
.data-table { min-width: 1100px; }
.customer-actions { position: sticky; right: 0; min-width: 100px; background: white; z-index: 2; box-shadow: -5px 0 8px -5px #9aa4b5; }
thead .customer-actions { z-index: 5; background: #f8f9fb; }
.customer-action-buttons { display: grid; gap: 8px; }
.customer-long-text { min-width: 180px; max-width: 340px; white-space: pre-wrap; overflow-wrap: anywhere; }
.customer-default-badge { color: #168252; font-weight: 700; }
.customer-price { font-weight: 700; white-space: nowrap; }
small { display: block; margin-top: 6px; color: #68758c; }
.pagination { flex-wrap: wrap; }
.customer-dialog { padding: 0; border: 0; border-radius: 14px; width: min(760px, calc(100vw - 32px)); max-height: calc(100dvh - 40px); overflow: auto; }
.customer-dialog::backdrop { background: #17213b66; }
.customer-dialog .operation-dialog__card { width: 100%; max-height: none; margin: 0; box-sizing: border-box; }
.customer-help { color: #68758c; font-size: 13px; margin: 0; }
.customer-selection { background: #f3f6fc; padding: 12px; border-radius: 6px; }
.customer-picker { border: 1px solid #dbe1ea; border-radius: 8px; min-width: 0; display: grid; gap: 8px; padding: 12px; }
.customer-picker legend { color: #53617a; font-size: 13px; }
.customer-picker-search { display: flex; gap: 8px; }
.customer-picker-search input { flex: 1; min-width: 0; }
.customer-picker-search button { white-space: nowrap; }
.customer-picker-pages { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: 8px; font-size: 12px; }
.customer-picker-pages button { padding: 4px 8px; min-height: 28px; font-size: 12px; }
</style>

<style scoped>
.customer-address-card{grid-template-columns:repeat(2,minmax(0,1fr))}.customer-address-actions{flex-wrap:wrap;display:flex;align-items:center;justify-content:space-between;gap:12px}.customer-address-actions label{display:flex;align-items:center;gap:6px}.customer-address-actions input{width:auto;min-height:0;height:auto}.customer-title-card small{font-weight:400;color:var(--muted)}
@media(max-width:640px){.customer-address-card{grid-template-columns:minmax(0,1fr)}}
</style>

<style scoped>
.customer-wechat-upload{display:grid;gap:8px;min-width:0}.customer-wechat-preview{display:flex;align-items:center;gap:12px}.customer-wechat-preview :deep(img){width:64px;height:64px;object-fit:contain}.customer-wechat-full{max-width:100%;max-height:65vh;object-fit:contain}.customer-wechat-link{display:block;background:transparent;color:#2673c9;padding:4px 0}
</style>

<style scoped>
.customer-dialog:focus{outline:none}
.customer-batch-products .customer-batch-remove{background:#fff1f2!important;color:#b42335!important;border:1px solid #f1ccd1;border-radius:4px;padding:5px 10px;font-size:12px;min-height:28px}
</style>

<style scoped>
#app .customer-profile-dialog { width:min(790px,calc(100vw - 24px)); }
#app .customer-profile-dialog > form { height:min(650px,calc(100dvh - 26px)); }
#app .customer-profile-dialog .business-dialog-heading { padding:12px 20px 6px; border-bottom:0; }
#app .customer-profile-dialog .business-dialog-fields { display:block; padding:18px 20px; overscroll-behavior:contain; }
.customer-profile-dialog .business-dialog-heading h2 { flex:none; }
.customer-profile-context { min-width:0; margin-right:auto; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; color:var(--muted); font-size:13px; }
.customer-profile-nav { display:flex; flex:none; gap:24px; padding:0 20px; border-bottom:1px solid var(--line); }
#app .customer-profile-nav button {
  display:inline-flex; align-items:center; justify-content:center; gap:6px;
  min-height:42px; margin-bottom:-1px; padding:0 2px; background:transparent;
  color:#596980; font-size:13px; border:0; border-bottom:2px solid transparent; border-radius:0;
}
#app .customer-profile-nav button[aria-pressed=true], #app .customer-profile-nav button:hover {
  color:#225ebc; border-color:#2864c5;
}
#app .customer-profile-nav button[aria-pressed=true] { font-weight:600; }
.customer-profile-nav button span { font-size:12px; border-radius:4px; min-width:20px; padding:1px 4px; background:#f0f3f7; }
.customer-profile-nav button[aria-pressed=true] span { background:#edf4ff; }
.customer-profile-fields, .customer-export-fields { display:grid; grid-template-columns:repeat(2,minmax(0,1fr)); gap:14px 18px; }
.customer-profile-fields > :is(div,p,.customer-profile-remark), .customer-export-fields .form-wide { grid-column:1/-1; }
.customer-profile-name { display:grid; grid-template-columns:1fr auto; align-items:center; gap:6px; }
.customer-profile-name > input { grid-column:1/-1; }
#app .customer-profile-name > label { display:flex; align-items:center; min-height:24px; align-self:center; }
#app .customer-profile-fields label, #app .customer-export-section label { color:#45556c; font-weight:500; }
.customer-profile-dialog .required { color:#bd3027; }
.customer-profile-default { cursor:pointer; }
.customer-profile-default input { accent-color:#2769ce; }
.customer-profile-default span, .customer-wechat-heading small, .customer-profile-remark small, .customer-help {
  font-size:12px; color:var(--muted); font-weight:400; margin:0; line-height:1.6;
}
.customer-wechat-heading, .customer-profile-remark>span { display:flex; align-items:center; gap:4px 12px; flex-wrap:wrap; font-size:13px; color:#45556c; }
.customer-profile-remark small { margin-left:auto; font-variant-numeric:tabular-nums; }
#app .customer-profile-remark textarea { padding:8px 10px; min-height:72px; resize:vertical; line-height:1.55; font-size:13px; }
.customer-profile-error { flex:none; margin:0; padding:9px 18px; overflow-wrap:anywhere; color:#ab271c; background:#fff2ef; font-size:13px; }
.customer-export-heading { display:flex; justify-content:space-between; align-items:center; gap:10px; flex-wrap:wrap; }
.customer-export-heading h3 { margin:0; font-size:14px; }
#app .customer-export-heading .customer-export-toggle { display:flex; align-items:center; align-self:center; gap:10px; }
#app .customer-export-toggle button {
  position:relative; display:flex; align-items:center; justify-content:flex-end; padding:0 8px;
  border:0; border-radius:14px; min-height:26px; width:52px; background:#748398; color:white; font-size:12px;
}
#app .customer-export-toggle button.is-on { background:#2864c5; justify-content:flex-start; }
.customer-export-toggle button>span { position:absolute; left:4px; width:18px; height:18px; border-radius:50%; background:white; }
.customer-export-toggle button.is-on>span { left:auto; right:4px; }
.customer-export-hint { margin:12px 0 18px; padding:10px 12px; border-radius:5px; color:#526987; background:#f4f7fb; font-size:13px; line-height:1.6; }
@media(max-width:600px) {
  #app .customer-profile-dialog .business-dialog-fields { padding:14px 12px; }
  .customer-profile-nav { padding:0 10px; gap:4px; justify-content:space-between; }
  #app .customer-profile-nav button { font-size:12px; gap:3px; }
  .customer-profile-nav button span { min-width:14px; padding:1px 3px; }
  .customer-profile-fields, .customer-export-fields { grid-template-columns:minmax(0,1fr); gap:12px; }
  .customer-profile-default span { display:none; }
}
</style>

<style scoped>
#app .business-dialog .customer-address-remove{display:inline-flex;align-items:center;justify-content:center;flex:none;width:auto;min-height:32px;padding:4px 12px;border:1px solid #edcbc7;border-radius:4px;background:#fff;color:#b42318;font-size:13px;line-height:20px;white-space:nowrap;cursor:pointer}#app .business-dialog .customer-address-remove:hover{background:#fff1f0;border-color:#d99b95}#app .business-dialog .customer-address-remove:focus-visible{outline:2px solid #b42318;outline-offset:2px}
</style>

<style scoped>
#app .business-workbench .customer-directory-create { margin-left:auto; padding:0; border:0; }
@media(max-width:640px) {
  #app .customer-management:not(.customer-products-workspace) .filter-panel > label:nth-child(2) { flex:1 1 110px; }
  #app .customer-management:not(.customer-products-workspace) .filter-panel > label:first-child { flex-basis:100%; }
}
.customer-directory{min-width:0}
.customer-card-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(min(100%,340px),1fr));gap:12px;align-items:stretch}
.customer-directory>.data-state{border:1px solid var(--line);border-radius:8px;background:var(--surface,#fff)}
</style>

<style scoped>
.customer-entry-section{min-width:0}
.customer-entry-heading p{margin:0;font-size:13px;line-height:1.6;color:var(--muted)}
.customer-entry-heading .customer-entry-add { margin-left:auto; }
.customer-entry-heading{display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin-bottom:10px}
.customer-entry-cards{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px;align-items:stretch}
.customer-entry-card{display:flex;flex-direction:column;gap:6px;min-width:0;padding:12px;border:1px solid #dfe6ef;border-radius:6px;background:#fafbfd}
.customer-entry-card.is-default{border-color:#bedbc9;background:#fbfdfb}
.customer-entry-card h4{margin:0;font-size:13px;line-height:1.6;overflow-wrap:anywhere}.customer-entry-card p{margin:0;color:#65758c;font-size:12px;line-height:1.6;overflow-wrap:anywhere;white-space:pre-wrap}
.customer-entry-card .customer-entry-address-text{color:var(--ink)}
.customer-entry-card-heading{display:flex;gap:8px;align-items:flex-start;justify-content:space-between}
.customer-entry-default-badge{flex:none;border-radius:4px;background:#eaf5ee;color:#21834a;padding:2px 6px;font-size:12px}
.customer-entry-actions{display:flex;gap:6px;flex-wrap:wrap;align-items:center;margin-top:auto;padding-top:4px}
#app .business-dialog .customer-entry-actions button,#app .business-dialog .customer-entry-add{width:auto;min-height:28px;padding:3px 7px;border:1px solid #d7e2f2;border-radius:4px;background:white;color:#2864c5;font-size:12px;line-height:20px;cursor:pointer}
#app .business-dialog .customer-entry-add{min-height:32px;padding:4px 10px;font-size:13px}
#app .business-dialog .customer-entry-actions .customer-entry-remove{margin-left:auto;border-color:transparent;background:transparent;color:#b42318}
#app .business-dialog .customer-entry-actions button:disabled,#app .business-dialog .customer-entry-add:disabled{opacity:.5;cursor:not-allowed}
.customer-entry-empty{margin:0;padding:12px;border:1px dashed var(--line);border-radius:6px;color:var(--muted);font-size:12px;line-height:1.6}
@media(max-width:560px){.customer-entry-cards{grid-template-columns:minmax(0,1fr)}}
</style>

<style scoped src="../styles/customerProducts.css"></style>
