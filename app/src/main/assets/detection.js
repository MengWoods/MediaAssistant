window.maDetect=(m)=>{
 if(!/^(www\.|m\.|music\.)?youtube\.com$/.test(location.hostname))return null
 const root=m.closest('.html5-video-player.ad-showing')
 if(!root || root.querySelectorAll('video').length!==1 || !m.matches('video.html5-main-video'))return null
 const visible=e=>e&&e.getClientRects().length&&getComputedStyle(e).visibility==='visible'&&Number(getComputedStyle(e).opacity)>0
 if(![...root.querySelectorAll('.ytp-ad-text,.ytp-ad-preview-container,.ytp-ad-duration-remaining,.ytp-ad-badge,.ytp-ad-simple-ad-badge,.ytp-ad-preview-text')].some(visible))return null
 const button=root.querySelector('button.ytp-ad-skip-button-modern,button.ytp-skip-ad-button,button.ytp-ad-skip-button,button.ytp-ad-skip-button-slot')
 const hit=b=>{const r=b.getBoundingClientRect();return b.contains(document.elementFromPoint(r.left+r.width/2,r.top+r.height/2))}
 return {button:visible(button)&&hit(button)&&!button.disabled&&button.getAttribute('aria-disabled')!=='true'&&getComputedStyle(button).pointerEvents!=='none'?button:null}
}
