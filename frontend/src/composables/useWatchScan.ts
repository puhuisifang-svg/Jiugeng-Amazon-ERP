import {computed,nextTick,onBeforeUnmount,ref,watch} from 'vue'
import {apiRequest} from '@/api/client'
import {session} from '@/state/session'
import type {WatchStoreDto} from '@/api/resources'
import {chosen,forward,has,message,scanPath,type Choice,type Counts,type Family,type Page,type Variant,type View} from './watchScan'

export interface ScanProps{
  stores:WatchStoreDto[];connected:boolean;writable:boolean;fetching:boolean;automatic:boolean;active:boolean;changing:string;storeError:string
  status:(id:string)=>{status?:string|null|undefined;reason?:string|null|undefined}|undefined
  pending:(id:string)=>boolean
}
export function useWatchScan(props:ScanProps){
  const view=ref<View>('UNREAD'),shop=ref(''),q=ref(''),applied=ref(''),days=ref(0),sort=ref('first')
  const filter=ref(false),muted=ref<string[]>([]),categories=ref<string[]>([])
  const storage='watch.scan.muted.'+session.user.value?.id
  try{
    const value=JSON.parse(localStorage.getItem(storage)||'[]')
    if(Array.isArray(value))muted.value=value.filter(s=>typeof s==='string'&&s.length<=20).slice(0,10)
  }catch{/* Preferences are optional in private windows. */}
  const stores=computed(()=>props.stores)
  const store=computed(()=>stores.value.find(s=>s.id===shop.value))
  const issues=computed(()=>stores.value.filter(s=>s.status==='ACTIVE'&&(
    ['PARTIAL','FAILED','UNKNOWN','RETRY'].includes(props.status(s.id)?.status||'')||
    (!props.status(s.id)?.status&&(s.lastIntegrityStatus==='INCOMPLETE'||s.lastRunStatus==='FAILED'||s.lastIntegrityStatus==='FAILED')))))
  const items=ref<Family[]>([]),counts=ref<Record<string,Counts>>({}),total=ref(0),page=ref(1)
  const maxPage=computed(()=>Math.max(1,Math.ceil(total.value/10)))
  const count=(id:string,tab:View=view.value)=>counts.value[id||'all']?.[({UNREAD:'unread',PROCESSED:'processed',ALL:'all',ARCHIVE:'archive'} as const)[tab]]??0
  const busy=ref(false),loading=ref(false),failure=ref(''),notice=ref('')
  const confirm=ref<'page'|'group'|''>(''),scroll=ref<HTMLElement>()
  const detail=ref(''),asin=ref(''),inline=ref(false)
  const current=computed(()=>items.value.find(f=>f.key===detail.value))
  const row=computed(()=>current.value?chosen(current.value,asin.value):undefined)
  const position=computed(()=>items.value.findIndex(f=>f.key===detail.value))
  const unread=computed(()=>items.value.flatMap(f=>f.variants.filter(v=>v.mark.choice==='UNREAD')))
  const unreadGroup=computed(()=>current.value?.variants.filter(v=>v.mark.choice==='UNREAD')??[])
  const undo=ref<Variant[]>([])
  const filtered=computed(()=>!!(applied.value||days.value||muted.value.length||shop.value))
  let serial=0,timer:ReturnType<typeof setTimeout>|undefined,lastTop=0
  async function load(reset=false,refresh=false){
    const ticket=++serial
    if(reset){page.value=1;lastTop=0;scroll.value?.scrollTo(0,0)}
    loading.value=true;failure.value='';confirm.value=''
    const params=new URLSearchParams({store:shop.value,view:view.value,q:applied.value,page:String(page.value),
      days:String(days.value),sort:sort.value,muted:muted.value.join(','),refresh:String(refresh)})
    try{
      const data=await apiRequest<Page>(scanPath+'?'+params)
      if(ticket!==serial)return
      total.value=data.total;counts.value=data.counts;categories.value=data.categories
      if(page.value>maxPage.value){page.value=maxPage.value;await load();return}
      items.value=data.items
      if(detail.value&&!current.value)back()
    }catch(e){
      if(ticket===serial){failure.value=message(e);if(reset){items.value=[];total.value=0}}
    }finally{if(ticket===serial)loading.value=false}
  }
  function back(){
    detail.value='';asin.value='';inline.value=false;confirm.value=''
    void nextTick(()=>{if(scroll.value)scroll.value.scrollTop=lastTop})
  }
  function open(f?:Family){
    if(!f){back();return}
    if(!detail.value)lastTop=scroll.value?.scrollTop??0
    detail.value=f.key;asin.value=chosen(f).product.asin;inline.value=false;confirm.value=''
  }
  function changePage(n:number){
    page.value=n;scroll.value?.scrollTo(0,0);void load()
  }
  async function step(by:number){
    if(busy.value||loading.value||!current.value)return
    const f=items.value[position.value+by]
    if(f){open(f);return}
    if(page.value+by>0&&page.value+by<=maxPage.value){
      page.value+=by;lastTop=0
      await load()
      if(!failure.value)open(by>0?items.value[0]:items.value.at(-1))
    }
  }
  function mute(name:string){
    muted.value=muted.value.includes(name)?muted.value.filter(x=>x!==name):[...muted.value,name]
    if(detail.value)back()
  }
  function clear(){
    shop.value='';days.value=0;muted.value=[];q.value='';applied.value='';filter.value=false
    if(view.value==='ARCHIVE')view.value='UNREAD'
  }
  function search(){clearTimeout(timer);applied.value=q.value.trim()}
  watch(q,()=>{clearTimeout(timer);timer=setTimeout(search,280)})
  watch(muted,()=>{try{localStorage.setItem(storage,JSON.stringify(muted.value))}catch{/* In-memory filters still work. */}})
  watch([shop,view,days,muted,applied,sort],()=>{notice.value='';undo.value=[];void load(true)})
  watch([stores,()=>props.active],()=>{
    if(!props.active)return
    if(shop.value&&!store.value)shop.value=''
    void load(false,true)
  },{immediate:true})
  async function decide(rows:Variant[],choice:Choice,restoring=false){
    if(busy.value||loading.value||!rows.length)return
    const before=position.value,target=detail.value,first=rows[0]!
    const passing=choice==='MONITOR'||choice==='CANDIDATE'
    if(passing&&(rows.length!==1||has(first,choice)))return
    const oldPage=page.value
    busy.value=true;notice.value='';failure.value='';confirm.value=''
    let sent=''
    try{
      if(passing)sent=await forward(first.product,shop.value,choice)
      const updates=rows.map(v=>({asin:v.product.asin,version:v.mark.version+(restoring?1:0),choice:restoring?v.mark.choice:choice}))
      await apiRequest(scanPath+'/decisions',{method:'PUT',body:JSON.stringify(updates)})
      undo.value=restoring||passing?[]:rows.map(v=>({product:v.product,mark:{...v.mark}}))
      notice.value=restoring?'已撤销查看标记':sent?first.product.asin+' · '+sent:rows.length+' 个商品已看过'
      await load()
      if(target&&view.value==='UNREAD'&&!restoring&&!failure.value&&page.value===oldPage){
        const next=items.value.find(f=>f.key===target)??items.value[before]??items.value[0]
        open(next)
      }
    }catch(e){
      const reason=message(e)
      await load()
      failure.value=(sent?sent+'，查看标记未确认。':'')+reason
    }finally{busy.value=false}
  }
  onBeforeUnmount(()=>{serial++;clearTimeout(timer)})
  return {view,shop,q,days,sort,filter,muted,categories,store,issues,items,total,page,maxPage,count,busy,loading,
    failure,notice,confirm,scroll,detail,asin,inline,current,row,position,unread,unreadGroup,undo,filtered,load,back,
    open,step,changePage,mute,clear,search,decide}
}
