package com.mediaassistant.app

import android.app.DownloadManager
import android.content.*
import android.net.Uri
import android.view.*
import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

fun MainActivity.entries(key:String)=get(key).lines().filter{it.isNotBlank()}
fun MainActivity.record(key:String,url:String){
    if(url.isNotBlank() && url.length<=8192 && '\n' !in url)put(key,recent(entries(key),url).joinToString("\n"))
}
fun MainActivity.external(url:String){
    if(host(url).isBlank())return
    runCatching{ startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        .onFailure{fail(t("No compatible app","没有可用应用"))}
}
class Tab(val a:MainActivity){
    var url by mutableStateOf("")
    var input by mutableStateOf("")
    var status by mutableStateOf("")
    var download by mutableStateOf("")
    var dead by mutableStateOf(false)
    var playing by mutableStateOf(false)
    var desktop by mutableStateOf(false)
    val web=WebView(a)
    private val mobile=web.settings.userAgentString
    @Volatile var site=""
    private val script=a.assets.open("detection.js").bufferedReader().use{it.readText()}+"\n"+a.assets.open("media.js").bufferedReader().use{it.readText()}
    init {
        with(web.settings){
            javaScriptEnabled=!a.on("noJS")
            domStorageEnabled=true
            allowFileAccess=false
            allowContentAccess=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true);builtInZoomControls=true;displayZoomControls=false
            useWideViewPort=true;loadWithOverviewMode=true
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.setDownloadListener{u,_,_,_,_->if(host(u)!="")download=u}
        web.webChromeClient=object:WebChromeClient(){
            override fun onShowCustomView(v:View,c:CustomViewCallback){
                if(a.full!=null)c.onCustomViewHidden() else {a.callback=c;a.full=v}
            }
            override fun onHideCustomView(){a.exitFull()}
        }
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest)=host(r.url.toString()).isEmpty()
            override fun shouldInterceptRequest(v:WebView,r:WebResourceRequest):WebResourceResponse?{
                val top=site
                if(!r.isForMainFrame && a.prefs.getString("filter","")=="1" && a.prefs.getString("allow:$top","")!="1" && blocked(top,host(r.url.toString()),domains)){
                    hits.incrementAndGet()
                    return WebResourceResponse("text/plain","utf-8",java.io.ByteArrayInputStream(byteArrayOf()))
                }
                return null
            }
            override fun onPageStarted(v:WebView,u:String,b:android.graphics.Bitmap?){
                if(host(u)==""){v.stopLoading();return}
                playing=false;site=host(u);url=u;input=u;status="…"
            }
            override fun doUpdateVisitedHistory(v:WebView,u:String,reload:Boolean){
                if(host(u)!=""){
                    url=u;input=u
                    if(!a.on("noLog"))a.record("history",safeHistory(u))
                }
            }
            override fun onPageFinished(v:WebView,u:String){
                if(host(u)!=""&&v.url==u){url=u;input=u;install()}
            }
            override fun onReceivedError(v:WebView,r:WebResourceRequest,e:WebResourceError){
                if(r.isForMainFrame){status=a.t("Load failed • try external","加载失败，请外部打开");a.error=status}
            }
            override fun onRenderProcessGone(v:WebView,d:RenderProcessGoneDetail):Boolean{
                dead=true;a.exitFull();a.error=a.t("Tab crashed","标签页崩溃");return true
            }
        }
    }
    fun install(){
        if(dead||!web.settings.javaScriptEnabled){status="JS off";return}
        val speed=a.get("speed:"+host(url)).toDoubleOrNull()?.takeIf{it in speeds}
        val active=!a.on("allow:"+host(url))
        val rate=if(active && a.on("accel"))a.get("adRate").toIntOrNull()?.takeIf{it in listOf(2,4,8,16)}?:2 else 0
        val cfg="{rate:$rate,mute:${active && a.on("mute")},skip:${active && a.on("skip")},filter:${active && a.on("filter")}}"
        web.evaluateJavascript(script+"\n;window.ma.install(${speed ?: "null"},$cfg)"){report()}
    }
    fun rate(value:Double){
        if(dead||value !in speeds||host(url)=="")return
        a.put("speed:"+host(url),value.toString())
        web.evaluateJavascript("window.ma?.speed($value)"){report()}
    }
    fun report(){
        if(!dead)web.evaluateJavascript("window.ma?.rates()"){s->status=s?.take(64)?.trim('"')?:"—"}
    }
    fun load(u:String){if(!dead&&host(u)!="")web.loadUrl(u)}
    fun toggleLayout(){
        desktop=!desktop
        web.settings.userAgentString=if(desktop)mobile.replace(" Mobile","").replace(Regex("\\(Linux[^)]*\\)"),"(X11; Linux x86_64)") else mobile
        web.reload()
    }
    fun close(){(web.parent as? ViewGroup)?.removeView(web);web.destroy()}
}
fun MainActivity.newTab(url:String=""){
    if(tabs.size>=6){note(t("Six tabs maximum","最多六个标签页"));return}
    runCatching{Tab(this)}.onSuccess{tabs.add(it);current=it;it.load(url)}
        .onFailure{fail(t("WebView unavailable","WebView 不可用"));external(url)}
}
fun MainActivity.browse(url:String){
    page=1
    val tab=current
    if(tab==null||tab.dead)newTab(url) else tab.load(url)
}
@Composable fun Tools(content:@Composable RowScope.()->Unit)=Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,content=content)
@Composable fun MainActivity.Browser(){
    val tab=current
    LaunchedEffect(tab){ if(tab==null)newTab() }
    if(tab==null)return
    fun close(){
        tabs.remove(tab);current=tabs.lastOrNull();tab.close()
        if(current==null)page=0
    }
    if(tab.dead){
        Button({val u=tab.url;close();browse(u)}){Text(t("Reopen tab","重新打开"))}
        return
    }
    val w=tab.web
    DisposableEffect(tab){
        w.onResume()
        onDispose{if(!tab.dead && tab in tabs && tab!=current)w.onPause()}
    }
    val youtube=host(tab.url) in setOf("www.youtube.com","m.youtube.com","youtube.com","music.youtube.com")
    var expanded by remember(tab,youtube){mutableStateOf(!youtube)}
    var speedBar by remember(tab){mutableStateOf(false)}
    fun submit(){address(tab.input)?.let{tab.load(it)}?:note(t("Enter HTTPS URL or search","请输入 HTTPS 网址或搜索"))}
    BackHandler{if(w.canGoBack())w.goBack() else page=0}
    Column(Modifier.fillMaxSize()){
        if(!mini){
            Tools{
                TextButton({expanded=!expanded}){Text(if(expanded)"⌃" else "☰")}
                TextButton({speedBar=!speedBar;tab.report()}){Text(get("speed:"+host(tab.url),"1")+"×")}
                TextButton({picture()}){Text(t("PiP","小窗"))}
                if(youtube)TextButton({subscribe(tab)}){Text(t("+ Channel","＋订阅"))}
                TextButton({section="channels";page=3}){Text(t("Feed","订阅流"))}
            }
            if(speedBar){
                val index=speeds.indexOf(get("speed:"+host(tab.url)).toDoubleOrNull()?:1.0).coerceAtLeast(0)
                Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton({tab.rate(speeds[(index-1).coerceAtLeast(0)])}){Text("−")}
                    Slider(index.toFloat(),{tab.rate(speeds[kotlin.math.round(it).toInt()])},
                        Modifier.weight(1f),valueRange=0f..speeds.lastIndex.toFloat(),steps=speeds.size-2)
                    TextButton({tab.rate(speeds[(index+1).coerceAtMost(speeds.lastIndex)])}){Text("+")}
                    TextButton({tab.rate(1.0)}){Text("1×")}
                }
            }
            if(expanded){
                Row(verticalAlignment=Alignment.CenterVertically){
                    OutlinedTextField(tab.input,{tab.input=it},Modifier.weight(1f),singleLine=true,placeholder={Text(t("Search or enter HTTPS URL","搜索或输入网址"))},
                        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri,imeAction=ImeAction.Go),keyboardActions=KeyboardActions(onGo={submit()}))
                    TextButton({submit()}){Text(t("Go","访问"))}
                }
                Tools{
                    TextButton({if(w.canGoBack())w.goBack()}){Text("←")}
                    TextButton({if(w.canGoForward())w.goForward()}){Text("→")}
                    TextButton({w.reload()}){Text("↻")}
                    TextButton({record("stars",tab.url)}){Text(if(tab.url in entries("stars"))"★" else "☆")}
                    TextButton({newTab()}){Text("+")}
                    tabs.forEachIndexed{i,v->FilterChip(v==tab,{current=v},{Text("${i+1} ${host(v.url).take(16)}")})}
                    TextButton({close()}){Text("×")}
                    TextButton({source=tab.url;page=2}){Text(t("Direct media","媒体直链"))}
                    TextButton({external(tab.url)}){Text(t("External","外部打开"))}
                    TextButton({tab.toggleLayout()}){Text(if(tab.desktop)t("Mobile","手机") else t("Desktop","桌面"))}
                }
                Tools{
                    TextButton({tab.report()}){Text(tab.status.ifBlank{"×?"},maxLines=1)}
                    TextButton({w.evaluateJavascript("window.ma?.toggle()",null)}){Text("▶Ⅱ")}
                    TextButton({
                        put("allow:"+host(tab.url),if(on("allow:"+host(tab.url)))"0" else "1")
                        tab.install()
                    }){Text(if(on("allow:"+host(tab.url)))t("Resume rules","恢复规则") else t("Allow site","网站白名单"))}
                    TextButton({
                        put("speed:"+host(tab.url),"1.0");put("allow:"+host(tab.url),"1")
                        w.evaluateJavascript("window.ma?.reset()"){tab.report()}
                    }){Text(t("Reset","重置"))}
                }
            }
            if(tab.url==""){
                listOf("https://m.youtube.com","https://music.youtube.com","https://www.bilibili.com").forEach{u->
                    TextButton({tab.load(u)}){Text(host(u))}
                }
            }
        }
        key(tab){AndroidView({(w.parent as? ViewGroup)?.removeView(w);w},Modifier.fillMaxWidth().weight(1f))}
    }
    if(tab.download!="")AlertDialog(onDismissRequest={tab.download=""},title={Text(t("Public download","公开下载"))},text={Text(host(tab.download))},confirmButton={
        TextButton({
            runCatching{
                getSystemService(DownloadManager::class.java).enqueue(DownloadManager.Request(Uri.parse(tab.download)).setNotificationVisibility(1))
            }.onFailure{fail(t("Download failed","下载失败"))}
            tab.download=""
        }){Text(t("Download","下载"))}
    },dismissButton={TextButton({tab.download=""}){Text(t("Cancel","取消"))}})
}
@Composable fun MainActivity.Library(){
    var folder by remember{mutableStateOf("")}
    var move by remember{mutableStateOf("")}
    if(move!="")AlertDialog(onDismissRequest={move=""},title={Text(t("Bookmark folder","书签文件夹"))},text={
        OutlinedTextField(folder,{folder=it.replace("\n","").take(40)},singleLine=true,label={Text(t("Name • blank removes folder","名称 • 留空移出文件夹"))})
    },confirmButton={TextButton({
        put("folder:"+move,folder.trim());folder="";move=""
    }){Text(t("Save","保存"))}})
    var filter by remember{mutableStateOf("")}
    var query by remember{mutableStateOf("")}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        Tools{ listOf("channels" to t("Subscriptions","订阅"),"stars" to t("Bookmarks","书签"),"history" to t("History","历史"),"plays" to t("Playback","播放历史")).forEach{(key,title)->
            FilterChip(section==key,{section=key},{Text(title)})
        }}
        if(section=="channels"){Subscriptions();return@Column}
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text(t("Find","搜索"))})
        if(section=="stars"){
            val folders=entries("stars").map{get("folder:"+it)}.distinct().filter{it!=""}
            Tools{
                FilterChip(filter=="",{filter=""},{Text(t("All","全部"))})
                folders.forEach{f->FilterChip(filter==f,{filter=if(filter==f)"" else f},{Text(f)})}
            }
        }
        LazyColumn{
            items(entries(section).filter{it.contains(query,true)&&(section!="stars"||filter==""||filter==get("folder:"+it))}){u->
                Row(verticalAlignment=Alignment.CenterVertically){
                    TextButton({openSaved(u,section=="plays")},Modifier.weight(1f)){Text(u,maxLines=3)}
                    if(section=="stars")TextButton({folder=get("folder:"+u);move=u}){Text(t("Folder","文件夹"))}
                    else TextButton({record("stars",u)}){Text(if(u in entries("stars"))"★" else "☆")}
                    TextButton({
                        if(section=="stars")prefs.edit().remove("folder:"+u).apply()
                        put(section,(entries(section)-u).joinToString("\n"))}){Text("×")}
                }
            }
        }
    }
}

val hits=java.util.concurrent.atomic.AtomicInteger()
