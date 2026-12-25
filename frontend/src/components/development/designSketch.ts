// Small, declarative geometry only. No executable drawing language, links or external resources.
export const drawingFormat='drawing 字段回传一个 JSON 字符串，不加代码围栏。结构 {"title":"简短图名","shapes":[["rect",80,80,500,260],["line",80,120,580,120],["arrow",660,100,580,120],["text",670,108,"包边待确认"]]}。绘图区 1000×600，原点在左上，坐标为数字。支持 rect(x,y,宽,高)、circle(圆心x,圆心y,半径)、line 或 arrow(起点x,y,终点x,y)、text(左x,基线y,短文字)，每字约18单位。最多180个图元。按产品实际结构绘制主视图和关键细节或剖面，清晰标注工艺与待核对项，禁止虚构尺寸。'
type Shape=['line'|'arrow'|'rect',number,number,number,number]|['circle',number,number,number]|['text',number,number,string]
interface Sketch {title:string;shapes:Shape[]}
const bounded=(n:unknown,max:number)=>typeof n==='number'&&Number.isFinite(n)&&n>=0&&n<=max
function validShape(s:unknown):s is Shape {
 if(!Array.isArray(s)||!bounded(s[1],1000)||!bounded(s[2],600))return false
 const [kind,x,y,a,b]=s
 switch(kind){
  case 'rect':return s.length===5&&bounded(a,1000-x)&&bounded(b,600-y)&&a>0&&b>0
  case 'circle':return s.length===4&&bounded(a,Math.min(x,1000-x,y,600-y))&&a>0
  case 'line':case 'arrow':return s.length===5&&bounded(a,1000)&&bounded(b,600)&&(x!==a||y!==b)
  case 'text':return s.length===4&&typeof a==='string'&&!!a.trim()&&a.length<=64&&y>=12&&x<990
  default:return false
 }
}
export function parseSketch(raw:string):Sketch|undefined{
 if(!raw||raw.length>16000)return
 try{
  const spec=JSON.parse(raw)
  if(typeof spec?.title!=='string'||!spec.title.trim()||spec.title.length>60)return
  const shapes:unknown=spec.shapes
  if(!Array.isArray(shapes)||!shapes.length||shapes.length>180||!shapes.every(validShape)||!shapes.some(s=>s[0]!=='text'))return
  return {title:spec.title,shapes}
 }catch{return}
}
export function sketchPreview(raw:string){
 const sketch=parseSketch(raw)
 if(!sketch)return ''
 const canvas=document.createElement('canvas')
 canvas.width=2128;canvas.height=1464
 const ctx=canvas.getContext('2d')
 if(!ctx)return ''
 ctx.scale(2,2)
 ctx.fillStyle='#fff';ctx.fillRect(0,0,1064,732)
 ctx.fillStyle='#1b3856';ctx.font='600 22px sans-serif';ctx.fillText(sketch.title,32,37,760)
 ctx.fillStyle='#795319';ctx.font='16px sans-serif';ctx.fillText('AI 设计草图 · 待人工核对',837,36,200)
 ctx.fillStyle='#59738b';ctx.fillText('示意图不按实物比例绘制，尺寸及工艺以人工确认的图纸为准。',32,710)
 ctx.strokeStyle='#d5e1ea';ctx.strokeRect(16,56,1032,624);ctx.translate(32,68)
 ctx.lineWidth=2;ctx.lineJoin='round';ctx.lineCap='round';ctx.font='18px sans-serif'
 for(const s of sketch.shapes){
  const [kind,x,y,a,b]=s
  if(kind==='text'){ctx.fillStyle='#1b446e';ctx.fillText(a,x,y,1000-x);continue}
  ctx.strokeStyle=kind==='arrow'?'#217d8b':'#1b3856'
  ctx.beginPath()
  if(kind==='circle')ctx.arc(x,y,a,0,Math.PI*2)
  else if(kind==='rect')ctx.rect(x,y,a,b)
  else{
   ctx.moveTo(x,y);ctx.lineTo(a,b)
   if(kind==='arrow'){
    const angle=Math.atan2(b-y,a-x)
    for(const dir of [-.45,.45]){ctx.moveTo(a,b);ctx.lineTo(a-11*Math.cos(angle+dir),b-11*Math.sin(angle+dir))}
   }
  }
  ctx.stroke()
 }
 return canvas.toDataURL('image/png')
}
