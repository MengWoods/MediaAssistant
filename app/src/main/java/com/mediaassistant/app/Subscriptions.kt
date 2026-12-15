package com.mediaassistant.app

import android.util.Xml
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONTokener
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

private val channelId=Regex("UC[A-Za-z0-9_-]{22}")

private data class Upload(val id:String,val title:String,val date:String,val channel:String)

fun MainActivity.subscribe(tab:Tab){
    val pageUrl=tab.web.url ?: tab.url
    if(!youtubeUrl(pageUrl))return
    val direct=android.net.Uri.parse(pageUrl).pathSegments
    fun save(id:String){
        if(!channelId.matches(id)){
            note(t("Open a channel page or video first","请先打开频道主页或视频页"))
            return
        }
        val existing=entries("channels")
        if(id !in existing && existing.size>=150){
            note(t("150 channel limit reached","已达到 150 个频道上限"))
            return
        }
        note(if(id in existing)t("Already in Library","已在收藏中") else t("Channel saved to Library","频道已添加到收藏"))
        record("channels",id)
        section="channels";page=3
    }
    if(direct.firstOrNull()=="channel"){save(direct.getOrNull(1).orEmpty());return}
    val path=channelPath(pageUrl)
    fun samePage()=current==tab && !tab.dead && tab.web.url==pageUrl
    tab.web.evaluateJavascript(assets.open("channel.js").bufferedReader().use{it.readText()}){raw->
        if(!samePage())return@evaluateJavascript
        val id=runCatching{JSONTokener(raw).nextValue() as String}.getOrDefault("")
        if(channelId.matches(id) || path==null)save(id)
        else lifecycleScope.launch{
            note(t("Looking up channel…","正在查询频道…"))
            val resolved=withContext(Dispatchers.IO){
                runCatching{
                    val html=publicPage(path)
                    val data=JSONTokener(html.substringAfter("var ytInitialData = ","")).nextValue() as org.json.JSONObject
                    data.getJSONObject("metadata").getJSONObject("channelMetadataRenderer").getString("externalId")
                }.getOrNull()
            }
            if(samePage()){
                if(resolved!=null && channelId.matches(resolved))save(resolved)
                else note(t("Channel lookup failed. Reload and retry.","无法识别频道，请刷新后重试。"))
            }
        }
    }
}

private fun fetchChannel(id:String):Pair<String,String>{
    require(channelId.matches(id))
    return runCatching{fetchFeed(id)}.getOrElse{channelPage(id,publicPage("channel/$id/videos"))}
}

private fun publicPage(path:String):String{
        val conn=URL("https://www.youtube.com/$path").openConnection() as HttpURLConnection
        conn.connectTimeout=6000;conn.readTimeout=10000;conn.instanceFollowRedirects=false
        conn.setRequestProperty("User-Agent","Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36")
        try{
            check(conn.responseCode==200)
            return conn.inputStream.bufferedReader().use{reader->
                val chunk=CharArray(8192)
                buildString{
                    while(length<4*1024*1024){
                        val n=reader.read(chunk)
                        if(n<0)break
                        append(chunk,0,n)
                    }
                }
            }
        }finally{conn.disconnect()}
}

private fun fetchFeed(id:String):Pair<String,String>{
    require(channelId.matches(id))
    val conn=URL("https://www.youtube.com/feeds/videos.xml?channel_id=$id").openConnection() as HttpURLConnection
    conn.connectTimeout=6000;conn.readTimeout=8000;conn.instanceFollowRedirects=false
    try{
        check(conn.responseCode==200)
        return conn.inputStream.buffered().use{stream->
            val xml=Xml.newPullParser()
            xml.setInput(stream,"UTF-8")
            var name=""
            var video=""
            var title=""
            var date=""
            val rows=JSONArray()
            while(xml.next()!=XmlPullParser.END_DOCUMENT){
                if(xml.eventType==XmlPullParser.START_TAG){
                    when(xml.depth){
                        2->when(xml.name){
                            "title"->name=xml.nextText().take(120)
                            "entry"->{video="";title="";date=""}
                        }
                        3->when(xml.name){
                            "videoId"->video=xml.nextText()
                            "title"->title=xml.nextText().take(250)
                            "published"->date=xml.nextText().take(30)
                        }
                    }
                }else if(xml.eventType==XmlPullParser.END_TAG && xml.name=="entry" && videoId.matches(video)){
                    rows.put(JSONArray(listOf(video,title,date)))
                }
            }
            check(name.isNotBlank() && rows.length()>0)
            name to rows.toString()
        }
    }finally{conn.disconnect()}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun MainActivity.Subscriptions(){
    val ids=entries("channels").filter{channelId.matches(it)}
    var refreshing by remember{mutableStateOf(false)}
    var failures by remember{mutableIntStateOf(0)}
    val scope=rememberCoroutineScope()
    fun refresh(){
        if(refreshing)return
        refreshing=true;failures=0
        scope.launch{
            try{
                ids.chunked(4).forEach{batch->
                    batch.map{id->async(Dispatchers.IO){id to runCatching{fetchChannel(id)}}}.awaitAll().forEach{(id,result)->
                        if(id in entries("channels"))result.onSuccess{(name,rows)->
                            put("title:$id",name);put("uploads:$id",rows)
                        }.onFailure{failures++}
                    }
                }
            }finally{refreshing=false}
        }
    }
    LaunchedEffect(Unit){if(ids.any{get("uploads:$it")==""})refresh()}
    val uploads=remember(ids,revision){
        ids.flatMap{id->
            val rows=JSONArray(get("uploads:$id","[]"))
            List(rows.length()){i->
                val row=rows.getJSONArray(i)
                Upload(row.getString(0),row.getString(1),row.getString(2),get("title:$id"))
            }
        }.sortedByDescending{it.date}
    }
    var manage by remember{mutableStateOf(false)}
    Tools{
        TextButton({refresh()},enabled=!refreshing){Text(t("Refresh","刷新"))}
        TextButton({manage=!manage}){Text(t("Channels","频道")+" · "+ids.size)}
        TextButton({browse("https://m.youtube.com")}){Text("YouTube")}
    }
    if(failures>0)Text(t("$failures unavailable • cache kept","${failures} 个频道刷新失败，保留缓存"))
    PullToRefreshBox(refreshing,{refresh()},Modifier.fillMaxSize()){
        LazyColumn(Modifier.fillMaxSize()){
            if(ids.isEmpty())item{Text(t("Tap + Channel on a YouTube video or channel.","在 YouTube 视频或频道页点击「＋订阅」。"))}
            if(manage || uploads.isEmpty())items(ids){id->
                Row{
                    TextButton({browse("https://m.youtube.com/channel/$id")},Modifier.weight(1f)){Text(get("title:$id",id))}
                    TextButton({
                        prefs.edit().remove("uploads:$id").remove("title:$id").apply()
                        put("channels",(ids-id).joinToString("\n"))
                    }){Text(t("Remove","取消订阅"))}
                }
            }
            items(uploads){v->
                TextButton({browse("https://m.youtube.com/watch?v="+v.id)},Modifier.fillMaxWidth()){
                    Column(Modifier.fillMaxWidth().padding(vertical=4.dp)){
                        Text(v.title,style=MaterialTheme.typography.titleMedium)
                        Text(v.channel+if(v.date.isBlank())"" else "  ·  "+v.date.take(10),style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
