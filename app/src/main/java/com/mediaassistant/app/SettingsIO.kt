package com.mediaassistant.app

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject

@Volatile var domains=blockedDomains
@Composable fun MainActivity.Documents(report:String?=null){
    val scope=rememberCoroutineScope()
    val save=rememberLauncherForActivityResult(CreateDocument(if(report!=null)"text/plain" else "application/json")){uri->
        if(uri!=null){
            val data=report?:JSONObject(prefs.all.filter{portable(it.key,it.value.toString())}).toString(2)
            scope.launch{
                runCatching{withContext(Dispatchers.IO){
                    checkNotNull(contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use{it.write(data)}
                }}.onFailure{fail(t("Save failed","保存失败"))}
            }
        }
    }
    fun read(uri:Uri?,rules:Boolean){
        if(uri==null||uri.scheme!="content")return
        scope.launch{
            runCatching{
                val text=withContext(Dispatchers.IO){
                    checkNotNull(contentResolver.openInputStream(uri)).bufferedReader().use{
                        val buffer=CharArray(65537)
                        var n=0
                        while(n<buffer.size){
                            val count=it.read(buffer,n,buffer.size-n)
                            if(count<0)break
                            n+=count
                        }
                        require(n<=65536)
                        String(buffer,0,n)
                    }
                }
                if(rules){
                    val custom=parseDomains(text.lineSequence())
                    require(custom.isNotEmpty())
                    put("hosts",custom.joinToString("\n"));domains=blockedDomains+custom
                }else{
                    val obj=JSONObject(text)
                    val valid=obj.keys().asSequence().filter{portable(it,obj.optString(it))}.toList()
                    require(valid.isNotEmpty())
                    if("noPip" in valid && "noMusicPip" !in valid)put("noMusicPip",obj.optString("noPip"))
                    valid.forEach{put(it,obj.optString(it))}
                }
                note(t("Imported","已导入"))
            }.onFailure{fail(t("Invalid or unreadable file","文件无效或无法读取"))}
        }
    }
    if(report!=null){
        Button({save.launch("media-diagnostics.txt")}){Text(t("Save report","保存报告"))}
    }else{
        val load=rememberLauncherForActivityResult(OpenDocument()){read(it,false)}
        val rules=rememberLauncherForActivityResult(OpenDocument()){read(it,true)}
        Heading(t("Local files","本地文件"))
        Tools{
            TextButton({save.launch("preferences.json")}){Text(t("Export settings","导出设置"))}
            TextButton({load.launch(arrayOf("application/json","text/plain"))}){Text(t("Import settings","导入设置"))}
        }
        Text(t("Custom block list • one domain per line, up to 1,000 lines / 64K characters.","自定义过滤列表 • 每行一个域名，最多 1000 行 / 64K 字符。"))
        Tools{
            TextButton({rules.launch(arrayOf("text/plain"))}){Text(t("Replace list","更换列表"))}
            TextButton({put("hosts","");domains=blockedDomains}){Text(t("Use defaults","恢复默认"))}
        }
    }
}
@Composable fun MainActivity.Modes(){
    Heading(t("Open library links in","收藏链接打开方式"))
    Tools{
        listOf("web" to names()[1],"player" to names()[2],"external" to t("External","外部")).forEach{(key,title)->
            FilterChip(get("mode","web")==key,{put("mode",key)},{Text(title)})
        }
    }
    Text(t("Use Player for direct media only. External apps receive the selected URL.","播放器仅适用于媒体直链。外部应用会收到所选链接。"))
}
fun MainActivity.openSaved(u:String,play:Boolean){
    if(youtubeUrl(u)){browse(u);return}
    when(engine(if(play)"player" else get("mode"),u)){
        "player"->{source=if(host(u)!="")u else "";playQueue(listOf(u))}
        "external"->external(u)
        "web"->browse(u)
    }
}
@Composable fun MainActivity.Summary(){
    revision
    val stage by Playback.stage.collectAsState()
    val status=listOf("filter" to t("Hosts","域名"),"accel" to t("Speed","加速"),"mute" to t("Mute","静音"),"skip" to t("Skip","跳过")).joinToString("  "){(key,label)->
        val configured=on(key)&&(key=="filter"||!on("noJS"))&&runCatching{android.webkit.WebView.getCurrentWebViewPackage()!=null}.getOrDefault(false)
        label+if(configured)" ✓" else " –"
    }
    ElevatedCard{
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(14.dp)){
            Heading(t("Web rules requested • per-site exceptions","网页规则设置 • 网站例外优先"))
            Text(status)
            Text(t("Background & screen off • native","后台和息屏 • 原生")+"  $stage")
            Text(t("Black / floating","黑屏 / 悬浮窗")+"  "+Shade.mode.ifEmpty{if(allowed())t("Off","关闭") else t("Permission needed","需要权限")})
        }
    }
}
