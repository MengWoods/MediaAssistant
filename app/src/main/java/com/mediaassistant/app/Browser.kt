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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

fun MainActivity.entries(key:String)=get(key).lines().filter{it.isNotBlank()}
fun MainActivity.record(key:String,url:String){
    if(url.isBlank() || url.length>8192 || '\n' in url)return
    put(key,recent(entries(key),url).joinToString("\n"))
}
fun MainActivity.saveTitle(tab:Tab,url:String){
    val link=videoLink(url)?:return
    val title=tab.web.title?.trim()?.take(160)?:return
    if(title.isNotEmpty() && title!="YouTube")put("title:$link",title)
}
fun MainActivity.external(url:String){
    if(host(url).isBlank())return
    runCatching{ startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        .onFailure{fail(t("No compatible app","没有可用应用"))}
}
class Tab(val a:MainActivity,val destination:Int){
    var url by mutableStateOf("")
    var status by mutableStateOf("")
    var download by mutableStateOf("")
    var dead by mutableStateOf(false)
    var lastVideo=""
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
            if(destination==6 || destination==1)mediaPlaybackRequiresUserGesture=false
            allowFileAccess=false
            allowContentAccess=false
            mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW
            setSupportZoom(true);builtInZoomControls=true;displayZoomControls=false
            useWideViewPort=true;loadWithOverviewMode=true
        }
        if(destination==6)applyLayout(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false)
        web.setDownloadListener{u,_,_,_,_->if(host(u)!="")download=u}
        web.webChromeClient=object:WebChromeClient(){
            override fun onShowCustomView(v:View,c:CustomViewCallback){
                if(a.full!=null)c.onCustomViewHidden() else {preservePlayback();a.callback=c;a.full=v}
            }
            override fun onHideCustomView(){a.exitFull()}
        }
        web.webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest):Boolean{
                val link=r.url.toString()
                if(host(link).isEmpty())return true
                if(!r.isForMainFrame || youtubeUrl(link) || host(link) in setOf("accounts.google.com","consent.google.com"))return false
                if(r.hasGesture() && a.current==this@Tab)a.external(link)
                return true
            }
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
                playing=false;site=host(u);url=u;status="…"
            }
            override fun doUpdateVisitedHistory(v:WebView,u:String,reload:Boolean){
                if(host(u)!=""){
                    url=u
                    if(!a.on("noLog"))a.record("history",safeHistory(u))
                }
            }
            override fun onPageFinished(v:WebView,u:String){
                if(host(u)!=""&&v.url==u){url=u;install()}
            }
            override fun onReceivedError(v:WebView,r:WebResourceRequest,e:WebResourceError){
                if(r.isForMainFrame){status=a.t("Load failed • try external","加载失败，请外部打开");a.error=status}
            }
            override fun onRenderProcessGone(v:WebView,d:RenderProcessGoneDetail):Boolean{
                dead=true;a.exitFull();a.error=a.t("Tab crashed","标签页崩溃");return true
            }
        }
    }
    private var transition=0
    fun preservePlayback(){
        if(dead)return
        val id=++transition
        web.evaluateJavascript("Array.from(document.querySelectorAll('video,audio')).some(v=>!v.paused&&!v.ended)"){active->
            if(active=="true")web.postDelayed({
                if(!dead && transition==id)web.evaluateJavascript("window.ma?.control('play')",null)
            },300)
        }
    }
    fun install(){
        if(dead||!web.settings.javaScriptEnabled){status="JS off";return}
        val speed=a.get("speed:"+host(url)).toDoubleOrNull()?.takeIf{it in speeds}
        val active=!a.on("allow:"+host(url))
        val rate=if(active && a.on("accel"))a.get("adRate").toIntOrNull()?.takeIf{it in listOf(2,4,8,16)}?:16 else 0
        val auto=if(destination==6)!a.on("stopMusic") else a.on("autoVideo")
        val cfg="{queuePolicy:true,music:${destination==6},continueQueue:$auto,hideShorts:${a.on("hideShorts")},rate:$rate,mute:${active && a.on("mute")},skip:${active && a.on("skip")},filter:${active && a.on("filter")}}"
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
        applyLayout(!desktop)
        web.reload()
    }
    private fun applyLayout(enabled:Boolean){
        desktop=enabled
        web.settings.userAgentString=if(desktop)mobile.replace(" Mobile","").replace(Regex("\\(Linux[^)]*\\)"),"(X11; Linux x86_64)") else mobile
    }
    fun close(){(web.parent as? ViewGroup)?.removeView(web);web.destroy()}
}
fun MainActivity.newTab(url:String=if(page==6)"https://music.youtube.com/" else "https://m.youtube.com/"){
    if(current!=null)return
    runCatching{Tab(this,page)}.onSuccess{tabs.add(it);it.load(url)}
        .onFailure{page=0;fail(t("WebView unavailable","WebView 不可用"));external(url)}
}
fun MainActivity.browse(url:String){
    if(url.isNotEmpty() && !youtubeUrl(url)){external(url);return}
    page=if(host(url)=="music.youtube.com")6 else 1
    val tab=current
    if(tab?.dead==true){tabs.remove(tab);tab.close()}
    if(current==null)newTab(url.ifBlank{"https://m.youtube.com/"}) else current?.load(url)
}
@Composable fun Tools(content:@Composable RowScope.()->Unit)=Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,content=content)
@Composable fun MainActivity.Browser(tab:Tab,visible:Boolean,sideMenus:Boolean){
    if(tab.dead){
        if(visible)Button({browse(tab.url)}){Text(t("Reopen tab","重新打开"))}
        return
    }
    val w=tab.web
    var landscape by remember(tab){mutableStateOf(false)}
    if(landscape && current==tab && !mini){
        DisposableEffect(tab){
            val previous=requestedOrientation
            requestedOrientation=android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            onDispose{requestedOrientation=previous}
        }
    }
    var expanded by remember(tab){mutableStateOf(false)}
    var sizing by remember(tab){mutableStateOf(false)}
    var speedBar by remember(tab){mutableStateOf(false)}
    BackHandler(visible && !mini){if(w.canGoBack())w.goBack() else page=0}
    val layer=if(visible)Modifier.zIndex(1f) else Modifier.alpha(0f).clearAndSetSemantics{}
    val controls:@Composable ()->Unit={
        BlackButton()
        IconButton({expanded=!expanded;speedBar=false;sizing=false}){Text(if(expanded)"⌃" else "☰")}
        TextButton({speedBar=!speedBar;expanded=false;sizing=false;tab.report()}){Text(get("speed:"+host(tab.url),"1")+"×")}
        IconButton({record("stars",tab.url);saveTitle(tab,tab.url)}){Text(if(tab.url in entries("stars"))"★" else "☆")}
        IconButton({landscape=!landscape}){
            Icon(androidx.compose.ui.res.painterResource(if(landscape)R.drawable.rotate_portrait else R.drawable.rotate_landscape),
                if(landscape)t("Auto rotate","自动旋转") else t("Landscape","横屏"))
        }
        if(sideMenus)IconButton({sizing=!sizing;expanded=false;speedBar=false}){
            Text("↔",Modifier.semantics{contentDescription=t("Page width","页面宽度")})
        }
        IconButton({picture()}){Icon(androidx.compose.ui.res.painterResource(R.drawable.pip),t("Picture in picture","画中画"))}
    }
    BoxWithConstraints(layer.fillMaxSize(),contentAlignment=Alignment.Center){
        // Narrow the actual viewport so the mobile site measures the same width as the video.
        val viewport=if(sideMenus) minOf(maxWidth-144.dp,pageWidth().dp) else maxWidth
        if(sideMenus){
            Column(Modifier.align(Alignment.TopStart).width(72.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally){controls()}
            Column(Modifier.align(Alignment.CenterEnd).width(72.dp).verticalScroll(rememberScrollState()),
                horizontalAlignment=Alignment.CenterHorizontally){
                destinations.forEachIndexed{index,destination->
                    TextButton({selectPage(destination)},Modifier.semantics{contentDescription=names()[destination]}){
                        DestinationIcon(index)
                    }
                }
            }
        }
        Column(Modifier.width(viewport.coerceAtLeast(1.dp)).fillMaxHeight()){
        if(visible && !mini){
            if(!sideMenus)Tools{controls()}
            if(sideMenus && sizing)WidthControl()
            if(expanded){
                Tools{
                    TextButton({if(w.canGoBack())w.goBack()}){Text("←")}
                    TextButton({if(w.canGoForward())w.goForward()}){Text("→")}
                    TextButton({w.reload()}){Text("↻")}

                    TextButton({w.loadUrl(if(page==6)"https://music.youtube.com/" else "https://m.youtube.com/")}){Text("⌂")}
                    TextButton({tabs.remove(tab);tab.close();page=0}){Text("×")}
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
        }
        key(tab){AndroidView({(w.parent as? ViewGroup)?.removeView(w);w},Modifier.fillMaxWidth().weight(1f))}
    }
    }
    if(visible && !mini && full==null && speedBar){
        SpeedPopup(speeds,get("speed:"+host(tab.url)).toDoubleOrNull()?:1.0,tab::rate){speedBar=false}
    }
    if(visible && !mini && tab.download!="")AlertDialog(onDismissRequest={tab.download=""},title={Text(t("Public download","公开下载"))},text={Text(host(tab.download))},confirmButton={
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
        Tools{ listOf("stars" to t("Bookmarks","书签"),"history" to t("History","历史"),"plays" to t("Playback","播放历史")).forEach{(key,title)->
            FilterChip(section==key,{section=key},{Text(title)})
        }}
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

@Composable
fun SpeedPopup(speeds:List<Double>,speed:Double,select:(Double)->Unit,dismiss:()->Unit){
    var closeAt by remember{mutableLongStateOf(android.os.SystemClock.uptimeMillis()+1500L)}
    fun finish(){closeAt=android.os.SystemClock.uptimeMillis()+1500L}
    LaunchedEffect(closeAt){
        if(closeAt>0){
            kotlinx.coroutines.delay((closeAt-android.os.SystemClock.uptimeMillis()).coerceAtLeast(0L))
            dismiss()
        }
    }
    androidx.compose.ui.window.Popup(Alignment.TopCenter, onDismissRequest={dismiss()},
        properties=androidx.compose.ui.window.PopupProperties(focusable=true,usePlatformDefaultWidth=false)){
        Surface(Modifier.padding(top=54.dp).fillMaxWidth(),shape=MaterialTheme.shapes.large,
            color=MaterialTheme.colorScheme.surface.copy(alpha=.88f)){
            val index=speeds.indexOf(speed).coerceAtLeast(0)
            Row(verticalAlignment=Alignment.CenterVertically){
                Text(" ${speeds[index]}×")
                Slider(index.toFloat(),{closeAt=0L;select(speeds[kotlin.math.round(it).toInt()])},
                    Modifier.weight(1f),valueRange=0f..speeds.lastIndex.toFloat(),steps=speeds.size-2,
                    onValueChangeFinished={finish()})
                TextButton({select(1.0);finish()}){Text("1×")}
            }
        }
    }
}
