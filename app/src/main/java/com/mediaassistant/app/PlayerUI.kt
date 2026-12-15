package com.mediaassistant.app

import android.content.Intent
import android.net.Uri
import android.view.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay

fun MainActivity.playQueue(sources:List<String>){
    if(sources.isEmpty())return
    runCatching{
        val queue=ArrayList(sources.take(40))
        startForegroundService(Intent(this,Playback::class.java).setAction("start").putStringArrayListExtra("queue",queue))
        if(!on("noLog"))queue.filter{it.startsWith("content:")||it==safeHistory(it)}.forEach{record("plays",it)}
        page=2
    }.onFailure{fail(t("Cannot start playback","无法播放"))}
}
@Composable fun MainActivity.Player(){
    val stage by Playback.stage.collectAsState()
    val service=Playback.instance
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){files->
        playQueue(files.filter{it.scheme=="content"}.map{
            runCatching{contentResolver.takePersistableUriPermission(it,Intent.FLAG_GRANT_READ_URI_PERMISSION)}
            it.toString()
        })
    }
    OutlinedTextField(source,{source=it},Modifier.fillMaxWidth(),label={Text(t("Direct HTTPS media URL","HTTPS 媒体直链"))},singleLine=true)
    Tools{
        Button({picker.launch(arrayOf("audio/*","video/*"))}){Text(t("Open files","打开文件"))}
        TextButton({playQueue(listOf(source))},enabled=host(source)!=""){Text(t("Play","播放"))}
        TextButton({browse(source)},enabled=host(source)!=""){Text(t("Browser","浏览器"))}
        TextButton({record("stars",source)},enabled=host(source)!=""){Text("★")}
    }
    if(stage==Stage.FAILED)Text(t("Playback failed. Check source, codec or audio focus. Try a browser for web pages.","播放失败，请检查来源、解码器或音频焦点。网页请用浏览器。"))
    if(service==null)return
    val s=service
    Text("$stage • ${s.rate}×")
    Toggle(t("Audio only • hide video","仅音频 • 隐藏视频"),"audio")
    if(!on("audio"))key(s){
        AndroidView({ctx->SurfaceView(ctx).apply{
            holder.addCallback(object:SurfaceHolder.Callback{
                override fun surfaceCreated(h:SurfaceHolder){s.surface(h)}
                override fun surfaceDestroyed(h:SurfaceHolder){s.surface(null)}
                override fun surfaceChanged(h:SurfaceHolder,f:Int,w:Int,y:Int){}
            })
        }},Modifier.fillMaxWidth().aspectRatio(s.ratio.coerceIn(0.9f,2.4f)))
    }
    var position by remember{mutableIntStateOf(0)}
    var dragging by remember{mutableStateOf(false)}
    LaunchedEffect(s,stage,dragging){
        while(!dragging){position=s.position;if(stage!=Stage.PLAYING)break;delay(1000)}
    }
    val total=s.duration
    if(total>0){
        Text("${position/1000} / ${total/1000} s")
        Slider(position.toFloat(),{dragging=true;position=it.toInt()},valueRange=0f..total.toFloat(),onValueChangeFinished={s.seek(position);dragging=false})
    }
    Tools{
        TextButton({s.skip(-1)}){Text("|◀")}
        Button({if(stage==Stage.PLAYING)s.pause(false) else s.play()},enabled=s.ready){Text(if(stage==Stage.PLAYING)t("Pause","暂停") else t("Play","播放"))}
        TextButton({s.skip(1)}){Text("▶|")}
        TextButton({s.stopSelf()}){Text(t("Stop","停止"))}
    }
    Tools{
        FilterChip(s.repeat,{s.repeat=!s.repeat},{Text(t("Repeat one","单曲循环"))})
        FilterChip(s.shuffle,{s.shuffle=!s.shuffle},{Text(t("Shuffle","随机"))})
        TextButton({s.speed(1f)},enabled=stage==Stage.PLAYING){Text("1×")}
    }
    val steps=speeds.filter{it in 0.5..3.0}.map{it.toFloat()}
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        Text("${s.rate}×")
        Slider(steps.indexOf(s.rate).coerceAtLeast(0).toFloat(),
            {s.speed(steps[kotlin.math.round(it).toInt()])},Modifier.weight(1f),
            enabled=stage==Stage.PLAYING,valueRange=0f..steps.lastIndex.toFloat(),steps=steps.size-2)
    }
    Tools{Text(t("Sleep • min","定时 • 分钟"));listOf(0,15,30,60).forEach{v->FilterChip(v==s.timer,{s.sleep(v)},{Text("$v")})}}
    s.queue.forEachIndexed{i,u->TextButton({s.select(i)}){Text("${i+1}  ${Uri.parse(u).lastPathSegment?:host(u)}",maxLines=1)}}
}
