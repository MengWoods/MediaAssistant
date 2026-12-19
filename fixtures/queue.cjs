const assert=require('node:assert/strict')
const handlers={}
global.window=global
global.location={hostname:'m.youtube.com'}
global.addEventListener=(name,fn)=>{handlers[name]=fn}
global.MutationObserver=class{observe(){} disconnect(){}}
const video={paused:false,ended:false,addEventListener(){},pause(){this.paused=true}}
let advances=0,stops=0,fallback
global.setTimeout=fn=>{fallback=fn}
global.document={
 querySelectorAll:()=>[video],getElementById:()=>null,
 querySelector:()=>({getAttribute:()=>null,click(){advances++}})
}
require('../app/src/main/assets/media.js')
function end(music,continueQueue){
 video.ended=video.paused=false
 ma.install(1,{queuePolicy:true,music,continueQueue})
 video.ended=video.paused=true
 handlers.ended({target:video,stopImmediatePropagation(){stops++}})
}
end(false,false)
assert.equal(stops,1)
assert(ma.takeVideoEnd())
assert(!ma.takeVideoEnd())
video.paused=false
handlers.play({target:video})
assert(video.paused)
handlers.pointerdown()
video.paused=false
handlers.play({target:video})
assert(!video.paused)
end(true,true)
assert(!ma.takeVideoEnd())
fallback()
assert.equal(advances,1)
end(true,true)
video.ended=false
fallback()
assert.equal(advances,1)
end(true,false)
assert.equal(stops,2)
assert(!ma.takeVideoEnd())
end(false,true)
assert.equal(stops,2)
assert(ma.takeVideoEnd())
console.log('PASS autoplay, manual restart, music fallback and video completion')
