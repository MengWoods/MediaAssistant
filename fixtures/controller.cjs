const assert=require('node:assert/strict')
global.window=global
global.addEventListener=()=>{}
global.location={hostname:'example.org'}
let nodes=[],notify
global.document={querySelectorAll:()=>nodes,getElementById:()=>null}
global.MutationObserver=class{ constructor(fn){notify=fn} observe(){} disconnect(){} }
require('../app/src/main/assets/detection.js')
require('../app/src/main/assets/media.js')
function movie(){
 let rate=1
 return {get playbackRate(){return rate},set playbackRate(v){if(v>4)throw Error();rate=v},muted:false,addEventListener(e,fn){this[e]=fn}}
}
;(async()=>{
 let m=movie(),b=movie()
 nodes=[m,b]
 const opts={rate:4,mute:true,skip:true}
 ma.install(1.5,opts)
 assert.equal(ma.rates(),'1.5× / 1.5×')
 let clicks=0
 global.maDetect=v=>v.ad
 async function scan(){notify();await Promise.resolve()}
 const reused={click(){clicks++}}
 for(let i=0;i<3;i++){
  m.ad={button:reused}
  await scan();await scan()
  m.muted=false;m.volumechange();assert(m.muted)
  assert.equal(m.playbackRate,4);assert(m.muted);assert(!b.muted)
  m.ad=null;await scan()
  assert.equal(m.playbackRate,1.5);assert(!m.muted)
 }
 assert.equal(clicks,3)
 const realNow=Date.now
 let now=1000
 Date.now=()=>now
 m.ad={button:reused}
 await scan()
 now+=299
 await scan()
 assert.equal(clicks,4)
 now++
 await scan()
 assert.equal(clicks,5)
 Date.now=realNow
 m.ad=null;await scan()
 m.ad={};await scan();nodes=[b];await scan()
 assert(!m.muted);assert.equal(m.playbackRate,1.5)
 b.ad={};await scan();b.playbackRate=2;b.muted=false;b.error()
 assert.equal(b.playbackRate,2);assert(!b.muted)
 b.loadedmetadata();assert(b.muted);b.error();assert(!b.muted)
 ma.speed(16);assert.equal(b.playbackRate,1.5)
 ma.reset();assert.equal(b.playbackRate,1)
 Object.assign(b,{paused:false,currentTime:4,duration:12,
  pause(){this.paused=true},play(){this.paused=false;return Promise.resolve()}})
 ma.control('pause');assert(b.paused)
 ma.control('toggle');assert(!b.paused)
 ma.control('forward');assert.equal(b.currentTime,12)
 ma.control('back');ma.control('back');assert.equal(b.currentTime,0)
 let track=0
 document.querySelector=selector=>({getAttribute:()=>null,click(){track+=selector.includes('next-button')?1:-1}})
 ma.control('next');assert.equal(track,1)
 ma.control('previous');assert.equal(track,0)
 console.log('PASS controller scenarios')
})().catch(e=>{console.error(e);process.exit(1)})
