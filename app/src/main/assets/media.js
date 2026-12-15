;(()=>{
if(window.ma)return
const youtube=/^(www\.|m\.)?youtube\.com$/.test(location.hostname)
function hideShorts(){
 const style=document.createElement('style')
 style.id='maShorts'
 style.textContent=`
 ytm-reel-shelf-renderer,ytd-reel-shelf-renderer,ytm-shorts-lockup-view-model,
 ytm-shorts-lockup-view-model-v2,ytd-reel-item-renderer,ytm-reel-item-renderer,
 :is(ytm-rich-item-renderer,ytd-rich-item-renderer,ytm-video-with-context-renderer,
 ytm-compact-video-renderer,ytd-video-renderer,ytd-compact-video-renderer,
 ytd-grid-video-renderer,ytm-pivot-bar-item-renderer,ytd-guide-entry-renderer,
 ytd-mini-guide-entry-renderer,ytd-rich-shelf-renderer):has(a[href^="/shorts/"],a[href="/shorts"]),
 a[href="/shorts"],a[href^="/shorts/"]{display:none!important}`
 document.head?.appendChild(style)
}
const media=()=>[...document.querySelectorAll('video,audio')]
let lastPlaying,compactMode=false,preferred,config={},timer
const saved=new Map(),seen=new WeakSet(),failed=new WeakSet()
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
 if(compactMode){
  const next=all.find(v=>v.tagName==='VIDEO'&&!v.paused&&!v.ended)
  if(next&&!next.hasAttribute('data-ma-playing'))window.ma.compact(true)
 }
 for(const m of saved.keys())if(!all.includes(m))restore(m)
 for(const m of all){
  if(!m.paused&&!m.ended)lastPlaying=m
  if(!seen.has(m)){
   seen.add(m)
   apply(m,preferred)
   m.addEventListener('volumechange',()=>{if(saved.get(m)?.mutedByUs&&!m.muted)scan()})
   m.addEventListener('playing',()=>{lastPlaying=m;if(compactMode)scan()})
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
  }
  const state=saved.get(m)
  if(config.mute&&!m.muted){state.mutedByUs=true;m.muted=true}
  if(config.skip&&ad.button){
   const now=Date.now()
   if(state.button!==ad.button||now-state.lastClick>=300){
    state.button=ad.button;state.lastClick=now
    ad.button.click()
   }
  }
 }
 clearTimeout(timer)
 if(saved.size)timer=setTimeout(scan,config.skip?100:250)
}
let scheduled=false
const observer=new MutationObserver(()=>{
 if(!scheduled){scheduled=true;queueMicrotask(()=>{scheduled=false;scan()})}
})
function stop(){
 observer.disconnect();clearTimeout(timer)
 for(const m of saved.keys())restore(m)
 document.getElementById('maCosmetic')?.remove()
 document.getElementById('maShorts')?.remove()
}
window.addEventListener('pagehide',stop)
window.ma={
 install(s,c={}){
  stop();preferred=s;config=c
  if(youtube&&c.hideShorts)hideShorts()
  if(c.filter){
   const style=document.createElement('style');style.id='maCosmetic'
   style.textContent='ins.adsbygoogle,iframe[id^="google_ads_iframe_"]{display:none!important}'
   if(youtube)style.textContent+='ytm-promoted-sparkles-web-renderer,ytm-ad-slot-renderer,ytd-ad-slot-renderer,ytd-promoted-sparkles-web-renderer,ytd-display-ad-renderer{display:none!important}'
   document.head?.appendChild(style)
  }
  scan()
  observer.observe(document,{subtree:true,childList:true,attributes:true,attributeFilter:['class','disabled','aria-disabled','hidden','aria-hidden']})
 },
 speed(s){preferred=s;media().forEach(m=>{apply(m,s);const old=saved.get(m);if(old)old.applied=null})},
 reset(){this.install(1);this.speed(1)},
 compact(active,resume=false){
  compactMode=active
  document.getElementById('maPip')?.remove()
  document.querySelectorAll('[data-ma-playing]').forEach(v=>v.removeAttribute('data-ma-playing'))
  if(!active)return
  const all=media()
  const current=all.find(v=>!v.paused&&!v.ended)||lastPlaying||all[0]
  if(resume&&current&&!current.ended){
   // Only retry a pause during the transition, never loop against a user pause.
   setTimeout(()=>{
    if(compactMode&&current.paused&&!current.ended&&media().includes(current))current.play().catch(()=>{})
   },350)
  }
  const video=current?.tagName==='VIDEO'?current:null
  if(!video)return
  video.setAttribute('data-ma-playing','')
  const style=document.createElement('style')
  style.id='maPip'
  style.textContent=`html,body{margin:0!important;overflow:hidden!important}
    body *:has(video[data-ma-playing]){
     position:static!important;transform:none!important;contain:none!important;overflow:visible!important;
     clip-path:none!important;opacity:1!important;filter:none!important;isolation:auto!important;
     will-change:auto!important;visibility:visible!important}
    body video[data-ma-playing]{
     position:fixed!important;inset:0!important;width:100vw!important;height:100vh!important;
     opacity:1!important;transform:none!important;max-width:none!important;max-height:none!important;visibility:visible!important;object-fit:contain!important;z-index:2147483647!important}`
  document.head?.appendChild(style)
 },
 rates(){return media().map(m=>m.playbackRate+'×').join(' / ')||'—'},
 toggle(){const m=media().find(v=>!v.paused)||media()[0];if(m)m.paused?m.play().catch(()=>{}):m.pause()}
}
})()
