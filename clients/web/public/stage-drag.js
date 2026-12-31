export function bindStageDrag(pet,play,tap){
  const stage=pet.parentElement
  const limit=()=>Math.max(0,stage.clientWidth/2-pet.clientWidth*.26)
  const clamp=value=>Math.max(-1,Math.min(1,value))
  let ratio=0,press=null,moved=false
  try{ratio=clamp(Number(localStorage.getItem('stage-position'))||0)}catch{}
  const layout=()=>{pet.style.marginLeft=ratio*limit()+'px'}
  new ResizeObserver(layout).observe(stage)

  pet.onpointerdown=e=>{
    if(press||!e.isPrimary||e.button!==0)return
    press={id:e.pointerId,x:e.clientX,y:e.clientY,offset:ratio*limit()}
    moved=false
    pet.setPointerCapture(e.pointerId)
  }
  function track(e){
    if(press?.id!==e.pointerId)return
    const dx=e.clientX-press.x
    if(!moved){
      if(Math.hypot(dx,e.clientY-press.y)<8)return
      moved=true
      play('被拎起悬空')
    }
    const max=limit()
    if(max>0)ratio=clamp((press.offset+dx)/max)
    layout()
  }
  pet.onpointermove=track
  function finish(e){
    if(press?.id!==e.pointerId)return
    if(e.type==='pointerup')track(e)
    press=null
    if(moved){
      play('原地蹲下')
      try{localStorage.setItem('stage-position',String(ratio))}catch{}
    }
    if(e.type!=='pointerup')moved=true
  }
  pet.onpointerup=pet.onpointercancel=pet.onlostpointercapture=finish
  pet.onclick=e=>{if(!moved||!e.detail)tap()}
}
