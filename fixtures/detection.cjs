const assert=require("node:assert/strict")
global.window=global
global.location={hostname:"m.youtube.com"}
global.getComputedStyle=e=>e.style
require("../app/src/main/assets/detection.js")
const label={style:{opacity:1,visibility:"visible"},getClientRects:()=>[{}]}
const button={...label,getAttribute:()=>null,disabled:true}
button.getBoundingClientRect=()=>({left:1,top:2,width:30,height:30})
button.contains=e=>e===button
global.document={elementFromPoint:()=>button}
let count=1,ad=true
const root={querySelectorAll:s=>s==="video"?Array(count).fill(m):s.startsWith("button")?[button]:[label]}
const m={paused:true,closest:s=>ad&&s.includes(".ad-showing")?root:null,matches:s=>s==="video.html5-main-video"}
assert.equal(maDetect(m).button,null)
button.disabled=false
assert.equal(maDetect(m).button,button)
document.elementFromPoint=()=>null
assert.equal(maDetect(m).button,null)
document.elementFromPoint=()=>button
button.disabled=true;label.style.opacity=0
assert.equal(maDetect(m),null)
label.style.opacity=1
count=2
assert.equal(maDetect(m),null)
count=1;ad=false
assert.equal(maDetect(m),null)
ad=true;location.hostname="youtube.com.attacker.test"
assert.equal(maDetect(m),null)
console.log("PASS conservative detection scenarios")
