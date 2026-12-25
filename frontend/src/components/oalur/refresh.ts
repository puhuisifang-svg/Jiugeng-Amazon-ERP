import {onMounted,onBeforeUnmount} from 'vue'

// Notify other ERP tabs without transferring any account or product information.
const channelName='jiugeng-oalur-results'
export function announceOalurResults(){
 if(typeof BroadcastChannel==='undefined')return
 const channel=new BroadcastChannel(channelName)
 channel.postMessage('changed')
 channel.close()
}
export function useOalurRefresh(refresh:()=>void){
 let channel:BroadcastChannel|undefined
 const visible=()=>{if(!document.hidden)refresh()}
 onMounted(()=>{
  document.addEventListener('visibilitychange',visible)
  if(typeof BroadcastChannel!=='undefined'){
   channel=new BroadcastChannel(channelName)
   channel.onmessage=visible
  }
 })
 onBeforeUnmount(()=>{document.removeEventListener('visibilitychange',visible);channel?.close()})
}
