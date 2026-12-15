window.maDetect=(m)=>{
 if(!/^(www\.|m\.|music\.)?youtube\.com$/.test(location.hostname))return null
 const root=m.closest('.html5-video-player.ad-showing,.html5-video-player.ad-interrupting')
 if(!root || !m.matches('video.html5-main-video'))return null
 const visible=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility==='visible'&&Number(getComputedStyle(e).opacity)>0
 const videos=[...root.querySelectorAll('video')]
 if(videos.length!==1&&(m.paused||videos.some(v=>v!==m&&v&&!v.paused&&!v.ended)))return null
 const controls='button.ytp-ad-skip-button-modern,button.ytp-skip-ad-button,button.ytp-ad-skip-button,button.ytp-ad-skip-button-slot,.ytp-skip-ad-button__container button,.ytp-ad-skip-button-container button,ytm-skip-ad-button-renderer button,[role="button"].ytp-ad-skip-button-modern'
 const button=[...root.querySelectorAll(controls)].find(b=>{
  if(!visible(b)||b.disabled||b.getAttribute('aria-disabled')==='true'||getComputedStyle(b).pointerEvents==='none')return false
  const r=b.getBoundingClientRect()
  return b.contains(document.elementFromPoint(r.left+r.width/2,r.top+r.height/2))
 })
 const labels='.ytp-ad-text,.ytp-ad-preview-container,.ytp-ad-duration-remaining,.ytp-ad-badge,.ytp-ad-simple-ad-badge,.ytp-ad-preview-text,.ytp-ad-player-overlay,.ytp-ad-timed-pie-countdown-container'
 if(!button&&![...root.querySelectorAll(labels)].some(visible))return null
 return {button:button||null}
}
