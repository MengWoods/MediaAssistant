const assert=require('node:assert/strict')
global.window=global
global.addEventListener=()=>{}
global.location={hostname:'m.youtube.com'}
global.MutationObserver=class{observe(){} disconnect(){}}
const styles=[]
function video(paused){
 return {tagName:'VIDEO',paused,addEventListener(k,f){if(k==='playing')this.playing=f},hasAttribute(k){return k in this},
  setAttribute(k){this[k]=true},removeAttribute(k){delete this[k]}}
}
const videos=[video(true),video(false)]
global.document={
 head:{appendChild(s){styles.push(s)}},
 createElement(){return {remove(){styles.splice(styles.indexOf(this),1)}}},
 getElementById(id){return styles.find(s=>s.id===id)},
 querySelectorAll(s){return s==='video,audio'?videos:videos.filter(v=>v['data-ma-playing'])}
}
require('../app/src/main/assets/media.js')
ma.install(1,{filter:true})
assert(document.getElementById('maCosmetic').textContent.includes('ytm-ad-slot-renderer'))
// Even stale options from older builds must leave inline and fullscreen sizing to YouTube.
function nativePlayer(){
 for(const style of styles)assert.doesNotMatch(style.textContent,/html5-main-video|player-container|movie_player|object-fit|:fullscreen|--ma-ratio|height:|width:/)
}
nativePlayer()
ma.install(1,{crop:true,nativeVideo:false,hideShorts:true})
assert(document.getElementById('maShorts').textContent.includes('/shorts/'))
nativePlayer()
ma.install(1,{filter:true})
assert(!document.getElementById('maShorts'))
ma.compact(true)
assert(!videos[0]['data-ma-playing'])
assert(videos[1]['data-ma-playing'])
assert(document.getElementById('maPip'))
videos[1].paused=true
videos[0].paused=false
videos[0].playing()
assert(videos[0]['data-ma-playing'])
assert(!videos[1]['data-ma-playing'])
ma.compact(false)
assert(!videos[0]['data-ma-playing'])
assert(!videos[1]['data-ma-playing'])
assert(!document.getElementById('maPip'))
nativePlayer()
ma.reset()
assert(!document.getElementById('maCosmetic'))
console.log('PASS picture-in-picture and filter cleanup')
let resumed=0
videos[0].play=async()=>{resumed++}
videos[0].paused=true
ma.compact(true,true)
setTimeout(()=>{
 assert.equal(resumed,1)
 ma.compact(false)
 console.log('PASS PiP transition resume')
},400)
