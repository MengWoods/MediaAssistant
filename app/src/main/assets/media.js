;(()=>{
if(window.ma)return
const media=()=>[...document.querySelectorAll('video,audio')]
let preferred,config={},timer
const saved=new Map(),seen=new WeakSet(),clicked=new WeakSet(),failed=new WeakSet()
function apply(m,s){try{if(s!=null)m.playbackRate=s}catch{}}
function restore(m){
 const old=saved.get(m)
 if(!old)return
 saved.delete(m)
 if(m.playbackRate===old.applied)apply(m,old.rate)
 if(old.mutedByUs&&m.muted)m.muted=old.muted
}
function scan(){
 const all=media()
 for(const m of saved.keys())if(!all.includes(m))restore(m)
 for(const m of all){
  if(!seen.has(m)){
   seen.add(m)
   apply(m,preferred)
   m.addEventListener('loadedmetadata',()=>{failed.delete(m);restore(m);apply(m,preferred);scan()})
   for(const event of ['error','ended','emptied'])m.addEventListener(event,()=>{failed.add(m);restore(m)})
  }
  let ad
  try{if((config.rate||config.mute||config.skip)&&!failed.has(m))ad=window.maDetect(m)}catch{}
  if(!ad){restore(m);continue}
  if(!saved.has(m)){
   const old={rate:m.playbackRate,muted:m.muted}
   saved.set(m,old)
   if(config.rate){apply(m,config.rate);old.applied=m.playbackRate}
   if(config.mute){m.muted=true;old.mutedByUs=true}
  }
  if(config.skip&&ad.button&&!clicked.has(ad.button)){
   clicked.add(ad.button);ad.button.click()
  }
 }
 clearTimeout(timer)
 if(saved.size)timer=setTimeout(scan,1000)
}
let scheduled=false
const observer=new MutationObserver(()=>{
 if(!scheduled){scheduled=true;queueMicrotask(()=>{scheduled=false;scan()})}
})
function stop(){
 observer.disconnect();clearTimeout(timer)
 for(const m of saved.keys())restore(m)
 document.getElementById('maCosmetic')?.remove()
}
window.addEventListener('pagehide',stop)
window.ma={
 install(s,c={}){
  stop();preferred=s;config=c
  if(c.filter){
   const style=document.createElement('style');style.id='maCosmetic'
   style.textContent='ins.adsbygoogle,iframe[id^="google_ads_iframe_"]{display:none!important}'
   document.head?.appendChild(style)
  }
  scan()
  observer.observe(document,{subtree:true,childList:true,attributes:true,attributeFilter:['class','disabled','aria-disabled','hidden']})
 },
 speed(s){preferred=s;media().forEach(m=>{apply(m,s);const old=saved.get(m);if(old)old.applied=null})},
 reset(){this.install(1);this.speed(1)},
 rates(){return media().map(m=>m.playbackRate+'×').join(' / ')||'—'},
 toggle(){const m=media().find(v=>!v.paused)||media()[0];if(m)m.paused?m.play().catch(()=>{}):m.pause()}
}
})()
