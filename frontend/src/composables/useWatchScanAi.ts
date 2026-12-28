import {computed,onBeforeUnmount,reactive,ref,watch,type Ref} from 'vue'
import {apiRequest} from '@/api/client'
import {chosen,message,scanPath,type Family,type History,type Task} from './watchScan'

const url=scanPath+'/ai'
export function useWatchScanAi(items:Ref<Family[]>,canWrite:()=>boolean,visible:()=>boolean){
  const tasks=reactive<Record<string,Task>>({})
  const rows=ref<Family[]>([]),picked=ref<Family[]>([])
  const sheet=ref<'history'|'batch'|''>(''),reused=ref<string[]>([]),selecting=ref(false)
  const selection=reactive<Record<string,string>>({})
  const page=ref(1),total=ref(0),pending=ref(0),busy=ref(false),error=ref(''),expanded=ref('')
  const reading=ref(false)
  const newCount=computed(()=>picked.value.filter(f=>!tasks[f.key]).length)
  const readyCount=computed(()=>picked.value.filter(f=>tasks[f.key]?.answer).length)
  const active=computed(()=>rows.value.flatMap(f=>tasks[f.key]?[tasks[f.key]!]:[]))
  const returned=computed(()=>active.value.filter(t=>t.answer).length)
  const includes=(f:Family)=>picked.value.some(x=>x.key===f.key)
  const all=computed(()=>items.value.length>0&&items.value.every(includes))
  let seq=0,tick:ReturnType<typeof setTimeout>|undefined,destroyed=false
  function resetSelection(){
    picked.value=[];selecting.value=false;error.value=''
  }
  function expand(key:string){expanded.value=expanded.value===key?'':key}
  function selectVariant(key:string,id:string){selection[key]=id}
  function choose(f:Family){
    error.value=''
    if(includes(f)){picked.value=picked.value.filter(x=>x.key!==f.key);return}
    if(picked.value.length>=10){error.value='开发机每批最多领取 10 款，请先提交已选款。';return}
    picked.value.push(f)
    selection[f.key]=chosen(f).product.asin
  }
  function chooseAll(){
    if(all.value){picked.value=picked.value.filter(f=>!items.value.some(x=>x.key===f.key));return}
    for(const f of items.value)if(!includes(f))choose(f)
  }
  function later(){
    clearTimeout(tick)
    if(!destroyed&&pending.value&&visible()&&canWrite())tick=setTimeout(()=>{if(!document.hidden)void refresh();else later()},6000)
  }
  async function refresh(){
    if(!canWrite()||destroyed||busy.value||!visible())return
    const ticket=++seq
    const history=sheet.value==='history'
    reading.value=history&&!rows.value.length
    const keys=[...new Set([...items.value,...picked.value,...rows.value].map(f=>f.key))]
    try{
      const params=history||!keys.length?'page='+page.value:'keys='+keys.join(',')
      const data=await apiRequest<History>(url+'?'+params)
      if(ticket!==seq||destroyed)return
      if(!history)for(const key of keys)if(!data.tasks.some(t=>t.key===key))delete tasks[key]
      if(history){
        rows.value=data.families
        if(data.total>0&&page.value>Math.ceil(data.total/10)){page.value--;await refresh();return}
      }
      for(const t of data.tasks){
        tasks[t.key]=t
        if(history&&!selection[t.key])selection[t.key]=t.asin
      }
      total.value=data.total;pending.value=data.pending
      if(error.value.startsWith('AI 记录'))error.value=''
    }catch(e){if(ticket===seq)error.value='AI 记录读取失败，'+message(e)}
    finally{if(ticket===seq){reading.value=false;later()}}
  }
  async function submit(groups:Family[],batch:boolean){
    if(!groups.length||busy.value||!canWrite())return
    busy.value=true;error.value='';seq++
    const reuse=groups.filter(g=>tasks[g.key]?.answer).map(g=>g.key)
    const ids=groups.map(g=>({key:g.key,asin:chosen(g,selection[g.key]).product.asin}))
    try{
      const fresh=ids.filter(x=>!tasks[x.key])
      if(fresh.length){
        const result=await apiRequest<Task[]>(url,{method:'POST',body:JSON.stringify(fresh)})
        for(const t of result)tasks[t.key]=t
      }
      if(groups.some(g=>!tasks[g.key]))throw new Error('部分任务未提交，请核对记录后重试')
      if(batch){
        rows.value=groups.slice();reused.value=reuse;sheet.value='batch';expanded.value=''
        resetSelection()
      }
    }catch(e){error.value=message(e)}
    finally{busy.value=false;void refresh()}
  }
  async function history(n=1){
    if(busy.value)return
    resetSelection();page.value=n;sheet.value='history';expanded.value='';rows.value=[];reused.value=[]
    await refresh()
  }
  function back(){
    seq++;sheet.value='';rows.value=[];expanded.value='';error.value='';page.value=1
    void refresh()
  }
  async function cancel(task:Task){
    if(busy.value)return
    busy.value=true;seq++;error.value=''
    try{
      await apiRequest(url+'/'+task.id,{method:'DELETE'})
      delete tasks[task.key];rows.value=rows.value.filter(f=>f.key!==task.key)
    }catch(e){error.value=message(e)}
    finally{busy.value=false;void refresh()}
  }
  watch([items,visible,canWrite],()=>{if(visible())void refresh();else clearTimeout(tick)})
  function focus(){if(!document.hidden&&pending.value)void refresh()}
  document.addEventListener('visibilitychange',focus)
  onBeforeUnmount(()=>{seq++;destroyed=true;clearTimeout(tick);document.removeEventListener('visibilitychange',focus)})
  return reactive({tasks,rows,picked,sheet,selecting,reused,expanded,selection,newCount,readyCount,active,returned,reading,
    page,total,pending,busy,error,expand,selectVariant,includes,all,choose,chooseAll,resetSelection,refresh,submit,history,back,cancel})
}
