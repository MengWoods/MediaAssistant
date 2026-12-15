const assert=require('node:assert/strict')
const script=require('node:fs').readFileSync(__dirname+'/../app/src/main/assets/channel.js','utf8')
const metadata={externalId:'UC'+'a'.repeat(22),vanityChannelUrl:'https://www.youtube.com/@Creator'}
const context={
 URL,window:{ytInitialData:{metadata:{channelMetadataRenderer:metadata}}},
 document:{querySelector(){return null}}
}
const resolve=path=>require('node:vm').runInNewContext(script,{...context,location:{href:'https://m.youtube.com/'+path}})
assert.equal(resolve('@creator/videos'),metadata.externalId)
assert.equal(resolve('@Another'),'')
assert.equal(resolve('feed/subscriptions'),'')
metadata.vanityChannelUrl='https://www.youtube.com/@中文'
assert.equal(resolve('@%E4%B8%AD%E6%96%87/shorts'),metadata.externalId)
context.window.ytInitialPlayerResponse={videoDetails:{videoId:'123',channelId:metadata.externalId}}
assert.equal(resolve('watch?v=123'),metadata.externalId)
assert.equal(resolve('watch?v=456'),'')
console.log('PASS channel handles, stale metadata and watch pages')
