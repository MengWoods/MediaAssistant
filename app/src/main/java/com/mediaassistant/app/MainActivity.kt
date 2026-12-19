package com.mediaassistant.app

import android.os.*
import android.content.*
import android.widget.Toast
import androidx.activity.*
import androidx.activity.compose.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import java.util.Locale

class MainActivity : ComponentActivity() {
    var mini by mutableStateOf(false)
    val webPage get()=page==1 || page==6
    val playingTab get()=current?.takeIf{it.playing && !it.dead} ?: tabs.firstOrNull{!it.dead && it.playing}
    private fun autoPictureEnabled(tab:Tab?) = tab!=null && !on(if(tab.destination==6)"noMusicPip" else "noPip")
    private var pipTab by mutableStateOf<Tab?>(null)
    private fun pictureParams(tab:Tab?,auto:Boolean):android.app.PictureInPictureParams{
        val builder=android.app.PictureInPictureParams.Builder()
            .setAspectRatio(android.util.Rational(16,9))
        val bounds=android.graphics.Rect()
        if(tab!=null && tab==current && (full ?: tab.web).getGlobalVisibleRect(bounds)){
            builder.setSourceRectHint(bounds)
        }
        if(Build.VERSION.SDK_INT>=31)builder.setAutoEnterEnabled(auto)
        return builder.build()
    }
    fun picture(target:Tab?=current){
        val tab=target ?: return
        if(tab.dead || isInPictureInPictureMode)return
        val params=pictureParams(tab,false)
        pipTab=tab
        if(!runCatching{enterPictureInPictureMode(params)}.getOrDefault(false)){
            pipTab=null
            note(t("Picture-in-picture unavailable","画中画不可用，请检查系统权限"))
        }
    }
    override fun onUserLeaveHint(){
        super.onUserLeaveHint()
        if(Build.VERSION.SDK_INT<31 && autoPictureEnabled(playingTab) && Shade.mode!="black") picture(playingTab)
    }
    override fun onPictureInPictureModeChanged(active:Boolean,c:android.content.res.Configuration){
        super.onPictureInPictureModeChanged(active,c)
        if(active && pipTab==null)pipTab=playingTab ?: current
        mini=active
        pipTab?.takeUnless{it.dead}?.let { tab ->
            tab.web.evaluateJavascript("window.ma?.compact($active, "+(active && tab.playing)+")",null)
        }
        if(!active)pipTab=null
    }
    val tabs=mutableStateListOf<Tab>()
    val current get()=tabs.firstOrNull{it.destination==page}
    var source by mutableStateOf("")
    var section by mutableStateOf("stars")
    var full by mutableStateOf<android.view.View?>(null)
    var callback:android.webkit.WebChromeClient.CustomViewCallback?=null
    fun exitFull(){
        if(full!=null)current?.preservePlayback()
        full=null
        val old=callback;callback=null;old?.onCustomViewHidden()
    }
    override fun onKeyDown(keyCode:Int,event:android.view.KeyEvent):Boolean{
        if(webPage && event.action==android.view.KeyEvent.ACTION_DOWN && event.isAltPressed){
            val tab=current
            if(tab!=null && !tab.dead){
                val key=event.keyCode
                if(key==android.view.KeyEvent.KEYCODE_0){
                    tab.rate(1.0);return true
                }
                if(key==android.view.KeyEvent.KEYCODE_DPAD_UP||key==android.view.KeyEvent.KEYCODE_DPAD_DOWN){
                    val old=get("speed:"+host(tab.url)).toDoubleOrNull()?:1.0
                    val step=if(key==android.view.KeyEvent.KEYCODE_DPAD_UP)1 else -1
                    tab.rate(speeds[(speeds.indexOf(old)+step).coerceIn(0,speeds.lastIndex)])
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode,event)
    }
    fun clearLocal(){
        tabs.forEach{if(!it.dead)it.web.clearCache(true);it.close()}
        reading?.destroy();reading=null
        tabs.clear();source=""
        val retained=entries("stars").toSet()+Playback.instance?.queue.orEmpty()
        contentResolver.persistedUriPermissions.filterNot{it.uri.toString() in retained}.forEach{
            runCatching{contentResolver.releasePersistableUriPermission(it.uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)}
        }
        val edit=prefs.edit().remove("history").remove("plays")
        prefs.all.keys.filter{it.startsWith("title:")||it.startsWith("resume:")||it.startsWith("speed:")||it.startsWith("allow:")}.forEach{edit.remove(it)}
        edit.apply();revision++
        runCatching{
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            android.webkit.WebStorage.getInstance().deleteAllData()
        }.onFailure{fail(t("WebView cleanup unavailable","无法清理浏览器"))}
    }
    private val sleepHandler=Handler(Looper.getMainLooper())
    private var deadline by mutableLongStateOf(0L)
    private val expire=Runnable {
        deadline=0L
        stopService(Intent(this,Shade::class.java))
        stopService(Intent(this,Playback::class.java))
        finishAndRemoveTask()
    }
    private fun mediaBusy()=playingTab!=null || Playback.stage.value in listOf(Stage.PLAYING,Stage.PREPARING)
    private val idleExpiry=Runnable {
        if(!mediaBusy() && deadline==0L)expire.run()
    }
    private val updateVideoTimer:()->Unit={
        sleepHandler.removeCallbacks(idleExpiry)
        if(!mediaBusy() && deadline==0L){
            val ended=Shade.endedAt
            val delay=if(ended>0)(get("videoIdle","15").toLongOrNull()?:15L)*60000L else defaultSleep()
            val elapsed=if(ended>0)SystemClock.elapsedRealtime()-ended else 0L
            if(delay>0)sleepHandler.postDelayed(idleExpiry,(delay-elapsed).coerceAtLeast(0L))
        }
    }
    override fun onUserInteraction(){
        super.onUserInteraction()
        Shade.interact()
    }
    internal fun scheduleSleep(delay:Long){
        sleepHandler.removeCallbacks(expire)
        deadline=if(delay==0L)0L else SystemClock.elapsedRealtime()+delay
        updateVideoTimer()
        if(delay>0)sleepHandler.postDelayed(expire,delay)
    }
    @Composable fun SleepTimer(){
        var now by remember(deadline){mutableLongStateOf(SystemClock.elapsedRealtime())}
        LaunchedEffect(deadline){
            while(deadline>0){
                now=SystemClock.elapsedRealtime()
                kotlinx.coroutines.delay(1000)
            }
        }
        Heading(t("Sleep timer • stop playback and close app","睡眠定时 • 停止播放并退出"))
        var custom by remember { mutableStateOf(false) }
        if(custom){
            var input by remember { mutableStateOf("") }
            val delayMs=customSleepDelay(input)
            AlertDialog(
                onDismissRequest={custom=false},
                title={Text(t("Sleep timer","睡眠定时"))},
                text={
                    OutlinedTextField(input,{input=it},singleLine=true,
                        label={Text(t("Minutes (1–1440)","分钟（1–1440）"))},
                        isError=input.isNotEmpty() && delayMs==null,
                        keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType=androidx.compose.ui.text.input.KeyboardType.Number))
                },
                confirmButton={TextButton({
                    delayMs?.let { scheduleSleep(it); custom=false }
                },enabled=delayMs!=null){Text(t("Start","开始"))}},
                dismissButton={TextButton({custom=false}){Text(t("Cancel","取消"))}}
            )
        }
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth()){
            for(m in listOf(15,30,60))OutlinedButton({scheduleSleep(m*60_000L)}){Text(t("$m min","${m}分钟"))}
            TextButton({custom=true}){Text(t("Custom","自定义"))}
        }
        if(deadline>0){
            val left=(deadline-now+59999).coerceAtLeast(0)/60000
            TextButton({scheduleSleep(0)}){Text(t("$left min left • Cancel","剩余 $left 分钟 • 取消"))}
        }
    }
    private fun clearWebCache(){
        runCatching{
            val existing=tabs.firstOrNull{!it.dead}?.web
            val web=existing ?: android.webkit.WebView(this)
            try{web.clearCache(true)}finally{if(existing==null)web.destroy()}
        }.onSuccess{note(t("Web cache cleared","网页缓存已清除"))}
         .onFailure{fail(t("Could not clear cache","无法清除缓存"))}
    }
    var reading:android.webkit.WebView?=null
    override fun onDestroy(){
        if(Shade.timerChanged===updateVideoTimer)Shade.timerChanged=null
        sleepHandler.removeCallbacks(idleExpiry)
        reading?.destroy();sleepHandler.removeCallbacks(expire);exitFull();tabs.forEach{it.close()};super.onDestroy()}
    private val notifications=registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()){
        note(if(it)t("Tap again to start","再次点击启动") else t("Notifications required for safe exit","需要通知权限以安全退出"))
    }
    fun activate(mode:String){
        runCatching {
            when {
                !android.provider.Settings.canDrawOverlays(this)->startActivity(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,android.net.Uri.parse("package:$packageName")))
                Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED->{
                    if(on("asked")&&!shouldShowRequestPermissionRationale("android.permission.POST_NOTIFICATIONS")){
                        startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,packageName))
                    }else{
                        put("asked","1")
                        notifications.launch("android.permission.POST_NOTIFICATIONS")
                    }
                }
                !allowed()->startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,packageName))
                !showShade(mode)->fail(t("Overlay unavailable","无法使用悬浮窗"))
            }
        }.onFailure{fail(t("Check system permissions","检查系统权限"))}
    }
    @Composable fun ShadeButtons(){
        Text(t("Hold until the ring fills. ","长按按钮至圆环转满确认。")+
            if(on("single"))t("Tap to exit.","单击退出。") else t("Triple tap to exit.","连续三击退出。"))
        Row(Modifier.horizontalScroll(rememberScrollState())){
            Button({activate("black")}){Text(t("Black screen","黑屏"))}
            TextButton({activate("panel")}){Text(t("Float","悬浮窗"))}
            if(Shade.mode!="")TextButton({stopService(Intent(this@MainActivity,Shade::class.java))}){Text(t("Exit","退出"))}
        }
    }
    val prefs by lazy { getSharedPreferences("local", MODE_PRIVATE) }
    var revision by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var error by mutableStateOf("")
    fun get(key:String, fallback:String=""):String {
        revision
        return try { prefs.getString(key,fallback) ?: fallback } catch (_:ClassCastException) { fallback }
    }
    fun put(key:String,value:String) {
        prefs.edit().putString(key,value).apply()
        revision++
        if(key=="plays" || key=="stars"){
            val keep=(entries("plays")+entries("stars")).mapNotNull(::videoLink).toSet()
            val edit=prefs.edit()
            prefs.all.keys.filter{it.startsWith("title:") && it.removePrefix("title:") !in keep}.forEach{edit.remove(it)}
            edit.apply()
        }
        if(key=="videoIdle")updateVideoTimer()
        if(key in listOf("hideShorts","autoVideo","stopMusic"))tabs.forEach{it.install()}
    }
    fun on(key:String) = get(key,if(key=="hideShorts")"1" else "0")=="1"
    fun t(en:String,zh:String)=if(get("lang",Locale.getDefault().language)=="zh") zh else en
    fun note(s:String) = Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
    fun fail(s:String){ error=s; note(s) }
    override fun onResume(){ super.onResume(); revision++ }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        Shade.timerChanged=updateVideoTimer
        updateVideoTimer()
        state?.getLong("sleepDeadline")?.takeIf{it>0}?.let{
            scheduleSleep((it-SystemClock.elapsedRealtime()).coerceAtLeast(1L))
        }

        if(!prefs.contains("controlsV2")){
            val edit=prefs.edit().putBoolean("controlsV2",true).putString("single","0").putString("hide","0")
            for(k in listOf("filter","skip","accel"))if(!prefs.contains(k))edit.putString(k,"1")
            edit.apply()
        }
        if(!prefs.contains("rateV3")){
            val edit=prefs.edit().putBoolean("rateV3",true)
            if(get("adRate") in listOf("","4"))edit.putString("adRate","16")
            edit.apply()
        }
        if(!prefs.contains("noMusicPip"))put("noMusicPip",get("noPip","0"))
        if(!prefs.contains("mute"))put("mute","1")
        domains=blockedDomains+entries("hosts")
        enableEdgeToEdge()
        page=state?.getInt("page")?.takeIf{it in 0..7}
            ?: get("start").toIntOrNull()?.takeIf{it in destinations || it==2 || it==3} ?: 0
        selectPage(page)
        setContent {
            val teal=Color(0xFF006B60)
            val black=on("oled")
            val scheme=if(on("light")&&!black) lightColorScheme(primary=teal,primaryContainer=Color(0xFFAFF6E3),onPrimaryContainer=Color(0xFF00382F))
                else darkColorScheme(primary=Color(0xFF79DAC6),onPrimary=Color(0xFF00382F),primaryContainer=Color(0xFF124C46),onPrimaryContainer=Color(0xFFAFF6E3),background=if(black) Color.Black else Color(0xFF111817))
            MaterialTheme(colorScheme=scheme){ Shell() }
        }
    }
    override fun onSaveInstanceState(out:Bundle){ out.putInt("page",page); out.putLong("sleepDeadline",deadline); super.onSaveInstanceState(out) }
    val destinations=listOf(0,1,6,7,4)
    fun names()=listOf(t("Home","主页"),"YouTube",t("Local & direct media","本地文件与媒体直链"),t("Library","收藏"),t("Settings","设置"),t("Diagnostics","诊断"),"YT Music",t("Web","网页"))
    fun selectPage(destination:Int){
        page=destination
        if(page==7 && reading==null)reading=runCatching{createReadingView()}.getOrNull()
        if(webPage && current==null)newTab()
    }
    @Composable fun Shell(){
        WebControls()
        val nativeStage by Playback.stage.collectAsState()
        LaunchedEffect(nativeStage){if(nativeStage==Stage.PLAYING)revision++}
        LaunchedEffect(playingTab,nativeStage,Shade.mode,get("videoIdle"),get("sleepHours")){
            if(mediaBusy())Shade.cancelEnd()
            updateVideoTimer()
        }
        for(tab in tabs)key(tab){
            LaunchedEffect(tab){
                while(!tab.dead){
                    if(Shade.mode=="black" || lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)){
                        tab.web.evaluateJavascript("((ended)=>Array.from(document.querySelectorAll('video,audio')).some(v=>!v.paused&&!v.ended)?1:ended?2:0)(window.ma?.takeVideoEnd())"){
                            if(it=="1" && tab.destination==1 && !on("noLog")){
                                videoLink(tab.url)?.let { link ->
                                    if(tab.lastVideo!=link){
                                        record("plays",link)
                                        saveTitle(tab,link)
                                        tab.lastVideo=link
                                    }
                                }
                            }else tab.lastVideo=""
                            tab.playing=it=="1"
                            if(tab.playing)Shade.cancelEnd()
                            if(it=="2" && tab.destination==1)Shade.videoEnded()
                        }
                    }
                    kotlinx.coroutines.delay(500)
                }
            }
        }
        val dark=Shade.mode=="black"
        val autoPip=autoPictureEnabled(playingTab) && !dark
        LaunchedEffect(autoPip,mini,playingTab,current,full){
            if(mini)return@LaunchedEffect
            if(Build.VERSION.SDK_INT>=31 && packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)){
                runCatching{
                    setPictureInPictureParams(pictureParams(playingTab,autoPip))
                }
            }
        }
        LaunchedEffect(dark,mini,full){
            val bars=androidx.core.view.WindowCompat.getInsetsController(window,window.decorView)
            val types=androidx.core.view.WindowInsetsCompat.Type.systemBars()
            if(dark || mini || full!=null){
                bars.systemBarsBehavior=androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(types)
            }else bars.show(types)
        }
        val names=names()
        BackHandler(page!=0){page=0}
        val sideMenus=androidx.compose.ui.platform.LocalConfiguration.current.orientation==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE && webPage && current?.dead==false
        Scaffold(topBar={
            if(!mini && full==null && !webPage && page!=7){
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=12.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    BlackButton()
                    Text(if(page==0)"Media Assistant" else names[page],style=MaterialTheme.typography.titleLarge)
                }
            }
        },bottomBar={
            if(!mini && full==null && !sideMenus)NavigationBar {
                destinations.forEachIndexed { index,i ->
                    val s=names[i]
                    NavigationBarItem(page==i,{selectPage(i)},icon={DestinationIcon(index)},label={Text(s,maxLines=1)})
                }
            }
        }) { pad ->
            Box(Modifier.padding(if(mini || full!=null)PaddingValues(0.dp) else pad).fillMaxSize().imePadding(),contentAlignment=Alignment.TopCenter){
                // Keep the AndroidView attached across navigation, fullscreen and PiP.
                val visible=if(mini)pipTab else current
                for(tab in tabs)key(tab){
                    Browser(tab,tab==visible,sideMenus && tab==visible && !mini)
                }
                if(!webPage && !mini)Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit){awaitPointerEventScope{while(true)awaitPointerEvent() }},contentAlignment=Alignment.TopCenter){
                  key(page){
                    if(page==7)ReadingPage() else if(page==3)Library() else
                    Column(Modifier.widthIn(max=760.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                        when(page){
                            0->Home()
                            2->Player()
                            4->Options()
                            5->SelectionContainerReport()
                        }
                    }
                  }
                }
                full?.let{v->
                    BackHandler{exitFull()}
                    androidx.compose.ui.viewinterop.AndroidView({v},Modifier.fillMaxSize().zIndex(2f))

                }
            }
        }
    }
    @Composable fun Home(){
        Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
            Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(t("Listen in the dark","黑屏聆听"),style=MaterialTheme.typography.headlineSmall)
                ShadeButtons()
            }
        }
        for((key,label) in listOf("plays" to t("Recently played","最近播放"),"stars" to t("Bookmarks","最近收藏"))){
            val links=entries(key).take(4)
            Row(verticalAlignment=Alignment.CenterVertically){
                Heading(label)
                Spacer(Modifier.weight(1f))
                TextButton({section=key;page=3}){Text(t("See all","查看全部"))}
            }
            if(links.isEmpty())Text(t("No entries yet","暂无记录"))
            for(link in links){
                TextButton({openSaved(link,key=="plays")},Modifier.fillMaxWidth()){
                    val title=videoLink(link)?.let{get("title:$it")}.orEmpty()
                    Text(title.ifBlank{android.net.Uri.decode(link.substringAfter("://"))},Modifier.weight(1f),maxLines=2)
                }
            }
        }
        SleepTimer()
        Summary()
        destinations.drop(1).forEach { i -> OutlinedButton({selectPage(i)},Modifier.fillMaxWidth()){Text(names()[i])} }
    }
    @Composable fun Toggle(label:String,key:String,inverted:Boolean=false){
        Row(Modifier.fillMaxWidth().clickable{put(key,if(on(key))"0" else "1")},verticalAlignment=Alignment.CenterVertically){
            Text(label,Modifier.weight(1f))
            Switch(on(key) xor inverted,{put(key,if(it xor inverted)"1" else "0")})
        }
    }
    @Composable fun Heading(s:String)=Text(s,style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.primary)
    private fun defaultSleep()=(get("sleepHours","1").toLongOrNull()?.takeIf{it in 0L..12L}?:1L)*3600000L
    @Composable fun Options(){
        Heading(t("Playback","播放"))
        Toggle(t("Autoplay next video","视频自动连播"),"autoVideo")
        Toggle(t("Autoplay next song","音乐自动连播"),"stopMusic",true)
        Text(t("Close after video ends under black overlay","黑屏下视频播完后自动关闭"))
        Tools{for(minutes in listOf(0,5,10,15,30,60)){
            FilterChip(get("videoIdle","15")==minutes.toString(),{put("videoIdle",minutes.toString())},
                {Text(if(minutes==0)t("Off","关闭") else "$minutes"+t(" min"," 分钟"))})
        }}
        Heading(t("Default search engine","默认搜索引擎"))
        Tools{engines.keys.forEach{engine->
            FilterChip(get("engine","DuckDuckGo")==engine,{put("engine",engine)},{Text(engine)})
        }}
        Heading(t("Auto-close after inactivity while playback is stopped","停止播放且无操作后自动关闭"))
        Tools{for(hours in 0..12){
            FilterChip(get("sleepHours","1")==hours.toString(),{
                put("sleepHours",hours.toString())
                updateVideoTimer()
            },{Text(if(hours==0)t("Off","关闭") else "$hours"+t(" h"," 小时"))})
        }}
        TextButton({put("lang",t("zh","en"))}){Text("English / 简体中文")}
        OutlinedButton({section="stars";page=3}){Text(t("Library & history","收藏与历史"))}
        OutlinedButton({page=2}){Text(names()[2])}
        SleepTimer()
        Heading(t("Appearance","外观"))
        Row { listOf(t("Light","浅色"),t("Dark","深色"),"AMOLED").forEachIndexed{i,s->
            TextButton({put("light",if(i==0)"1" else "0");put("oled",if(i==2)"1" else "0")}){Text(s)}
        } }
        Heading(t("Landscape width • YouTube & Music","横屏页面宽度 · YouTube 与音乐"))
        WidthControl()
        Toggle(t("Hide Shorts","隐藏 Shorts 短视频"),"hideShorts")
        Heading(t("Automatic picture-in-picture","自动画中画"))
        Toggle("YouTube","noPip",inverted=true)
        Toggle("YouTube Music","noMusicPip",inverted=true)
        Text(t("Open a video window when leaving the app during playback. Manual PiP stays available.","播放时离开应用会自动打开小窗。关闭后仍可手动打开画中画。"))
        Heading(t("Browser and privacy","浏览器和隐私"))
        Toggle(t("Disable JavaScript","禁用 JavaScript"),"noJS")
        LaunchedEffect(on("noJS")){tabs.filterNot{it.dead}.forEach{it.web.settings.javaScriptEnabled=!on("noJS")}}
        Toggle(t("Stop recording history (cookies remain)","不记录历史（保留 Cookie）"),"noLog")
        TextButton({clearWebCache()}){Text(t("Clear YouTube & Music web cache • keep sign-ins","清除网页缓存，保留登录状态"))}
        TextButton({clearLocal()}){Text(t("Close tabs and clear history, storage and cookies","关闭标签并清除历史、存储和 Cookie"))}
        Heading(t("Web ad management • experimental","网页广告管理 • 实验性"))
        Toggle(t("Block known ad hosts and frames","过滤广告域名和框架"),"filter")
        Toggle(t("Click visible skip buttons","点击可见跳过按钮"),"skip")
        Toggle(t("Mute detected ads","静音已识别广告"),"mute")
        Toggle(t("Accelerate detected ads","加速已识别广告"),"accel")
        Tools{ listOf("2","4","8","16").forEach{r->FilterChip(get("adRate","16")==r,{put("adRate",r)},{Text("$r×")})} }
        Text(t("Reload tabs to apply. Detection limited to compatible YouTube layouts. Reset disables rules for this site.","刷新生效。仅识别部分 YouTube 布局。重置会停用该网站规则。"))
        Heading(t("Black screen","黑屏"))
        Toggle(t("Dim overlay window","降低亮度"),"dim")
        Toggle(t("Also exit on single tap","单击退出"),"single")
        Heading(t("Floating controls","悬浮控制"))
        Toggle(t("Larger controls","大按钮"),"large")
        Toggle(t("Translucent expanded menu","展开菜单半透明"),"fade")
        Toggle(t("Dismiss bubble after 1 minute","一分钟后关闭悬浮窗"),"hide")
        Heading(t("Start page","启动页面"))
        Row(Modifier.horizontalScroll(rememberScrollState())){destinations.forEach{i->
            val s=names()[i]
            FilterChip(get("start","0")=="$i",{put("start","$i")},{Text(s)})
        }}
        Modes();Documents()
        OutlinedButton({page=5}){Text(names()[5])}
    }
    @Composable fun SelectionContainerReport(){
        revision
        val stage by Playback.stage.collectAsState()
        val report="""Media Assistant 1.5.1 • Android ${Build.VERSION.RELEASE}
WebView ${runCatching{android.webkit.WebView.getCurrentWebViewPackage()?.versionName}.getOrNull() ?: "—"}
Tabs ${tabs.size} • JS ${!on("noJS")}
HTML 0.25–4× • 8/16× experimental
Rules v1 • ${domains.size} hosts • ${hits.get()} blocked
MediaPlayer / MediaSession • $stage
Playback service ${Playback.instance!=null}
Overlay permission ${android.provider.Settings.canDrawOverlays(this)}
Notifications ${getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()}
Overlay service ${Shade.mode.ifBlank{"off"}}
$error"""
        androidx.compose.foundation.text.selection.SelectionContainer{Text(report)}
        Documents(report)
        Text(t("Background web playback varies. System bars can remain visible over black. No guaranteed ad removal.","网页后台播放因网站而异。黑屏时系统栏可能仍可见。无法保证去广告。"))
        TextButton({
            stopService(Intent(this@MainActivity,Shade::class.java))
            stopService(Intent(this@MainActivity,Playback::class.java))
            listOf("filter","mute","skip","accel","dim","single").forEach{put(it,"0")}
            tabs.filterNot{it.dead}.forEach{it.web.evaluateJavascript("window.ma?.reset()",null)}
        }){Text(t("Stop services and reset experiments","停止服务并重置实验功能"))}
        Heading(t("Open source licenses","开源许可"))
        Text("AndroidX • Compose • Kotlin • kotlinx.coroutines • JetBrains annotations • Guava ListenableFuture\nApache License 2.0")
        var show by remember{mutableStateOf(false)}
        TextButton({show=!show}){Text(t("License text","许可文本"))}
        if(show)Text(remember{assets.open("apache.txt").bufferedReader().use{it.readText()}})
    }
}
