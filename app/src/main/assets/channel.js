(()=>{
 const url=new URL(location.href)
 const path=url.pathname
 if(path==='/watch'||path.startsWith('/shorts/')){
  const id=url.searchParams.get('v')||path.split('/')[2]
  const data=document.querySelector('#movie_player')?.getVideoData?.()
  if(data?.video_id===id && data?.channel_id)return data.channel_id
  const details=window.ytInitialPlayerResponse?.videoDetails
  if(details?.videoId===id && details?.channelId)return details.channelId
  const owner=document.querySelector('ytm-slim-owner-renderer a[href*="/channel/"],#owner a[href*="/channel/"]')
  return owner?.href.match(/\/channel\/(UC[\w-]{22})/)?.[1]||''
 }
 if(!/^\/(?:@|user\/|c\/)/.test(path))return ''
 const key=p=>decodeURIComponent(p.split('/').slice(0,p.startsWith('/@')?2:3).join('/')).toLowerCase()
 // A single-page navigation can leave the initial document's metadata behind.
 for(const data of [document.querySelector('ytd-browse[page-subtype="channels"]')?.data,window.ytInitialData]){
  const meta=data?.metadata?.channelMetadataRenderer
  for(const link of [meta?.vanityChannelUrl,...(meta?.ownerUrls||[])]){
   if(link && key(new URL(link,url).pathname)===key(path))return meta.externalId
  }
 }
 return ''
})()
