;(()=>{
if(window.ma)return
const youtube=/^(www\.|m\.)?youtube\.com$/.test(location.hostname)
if(youtube){
 const style=document.createElement('style')
 style.textContent=`@media(orientation:portrait){
 ytm-watch #player-container-id,ytm-watch .player-container,#player-container-id{
 width:100vw!important;max-width:none!important;margin-inline:0!important;padding-inline:0!important;left:0!important}
 #player-container-id video.html5-main-video{width:100%!important;left:0!important;object-fit:contain!important}
 }`
 document.head?.appendChild(style)
}
const media=()=>[...document.querySelectorAll('video,audio')]
let compactMode=false,preferred,config={},timer
const saved=new Map(),seen=new WeakSet(),clicked=new WeakSet(),failed=new WeakSet()
function apply(m,s){try{if(s!=null)m.playbackRate=s}catch{}}
function restore(m){
 const old=saved.get(m)
 if(!old)return
 saved.delete(m)
 if(old.button)clicked.delete(old.button)
 if(m.playbackRate===old.applied)apply(m,old.rate)
 if(old.mutedByUs&&m.muted)m.muted=old.muted
}
function scan(){
 const all=media()
 if(compactMode){
  const next=all.find(v=>v.tagName==='VIDEO'&&!v.paused&&!v.ended)
  if(next&&!next.hasAttribute('data-ma-playing'))window.ma.compact(true)
 }
 for(const m of saved.keys())if(!all.includes(m))restore(m)
 for(const m of all){
  if(!seen.has(m)){
   seen.add(m)
   apply(m,preferred)
   m.addEventListener('playing',()=>{if(compactMode)scan()})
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
   saved.get(m).button=ad.button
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
   if(youtube)style.textContent+='ytm-promoted-sparkles-web-renderer,ytm-ad-slot-renderer,ytd-ad-slot-renderer,ytd-promoted-sparkles-web-renderer,ytd-display-ad-renderer{display:none!important}'
   document.head?.appendChild(style)
  }
  scan()
  observer.observe(document,{subtree:true,childList:true,attributes:true,attributeFilter:['class','disabled','aria-disabled','hidden']})
 },
 speed(s){preferred=s;media().forEach(m=>{apply(m,s);const old=saved.get(m);if(old)old.applied=null})},
 reset(){this.install(1);this.speed(1)},
 compact(active){
  compactMode=active
  document.getElementById('maPip')?.remove()
  document.querySelectorAll('[data-ma-playing]').forEach(v=>v.removeAttribute('data-ma-playing'))
  if(!active)return
  const video=media().find(v=>v.tagName==='VIDEO'&&!v.paused&&!v.ended)||document.querySelector('video')
  if(!video)return
  video.setAttribute('data-ma-playing','')
  const style=document.createElement('style')
  style.id='maPip'
  style.textContent=`body *{visibility:hidden!important}
    *:has(video){transform:none!important;contain:none!important;overflow:visible!important}
    body video[data-ma-playing]{
     position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;
     visibility:visible!important;object-fit:contain!important;background:black!important;z-index:2147483647!important}`
  document.head?.appendChild(style)
 },
 rates(){return media().map(m=>m.playbackRate+'×').join(' / ')||'—'},
 toggle(){const m=media().find(v=>!v.paused)||media()[0];if(m)m.paused?m.play().catch(()=>{}):m.pause()}
}
})()
