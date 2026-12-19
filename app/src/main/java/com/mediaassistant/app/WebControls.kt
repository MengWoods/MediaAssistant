package com.mediaassistant.app

import android.media.session.MediaSession
import android.media.session.PlaybackState as PS
import androidx.compose.runtime.*

internal var webTarget:Tab?=null
    private set

internal fun controlMedia(action:String){
    val tab=webTarget
    if(tab!=null && !tab.dead){
        tab.web.evaluateJavascript("window.ma?.control('$action')",null)
        return
    }
    val local=Playback.instance ?: return
    when(action){
        "toggle"->if(Playback.stage.value==Stage.PLAYING)local.pause(false) else local.play()
        "previous"->local.skip(-1)
        "next"->local.skip(1)
        "back"->local.seek((local.position-10000).coerceAtLeast(0))
        "forward"->local.seek(local.position+10000)
    }
}

@Composable
fun MainActivity.WebControls(){
    val stage by Playback.stage.collectAsState()
    var last by remember{mutableStateOf<Tab?>(null)}
    val active=playingTab
    LaunchedEffect(active){if(active!=null)last=active}
    val target=if(stage==Stage.PLAYING)null else active ?: last?.takeIf{it in tabs && !it.dead}
    if(target==null)return
    val session=remember(target){MediaSession(this,"Web playback")}
    DisposableEffect(session){
        webTarget=target
        session.setCallback(object:MediaSession.Callback(){
            override fun onPlay()=controlMedia("play")
            override fun onPause()=controlMedia("pause")
            override fun onSkipToPrevious()=controlMedia("previous")
            override fun onSkipToNext()=controlMedia("next")
            override fun onRewind()=controlMedia("back")
            override fun onFastForward()=controlMedia("forward")
        })
        onDispose{
            if(webTarget===target)webTarget=null
            session.release()
        }
    }
    LaunchedEffect(session,target.playing){
        val state=if(target.playing)PS.STATE_PLAYING else PS.STATE_PAUSED
        session.setPlaybackState(PS.Builder()
            .setActions(PS.ACTION_PLAY or PS.ACTION_PAUSE or PS.ACTION_PLAY_PAUSE or
                PS.ACTION_SKIP_TO_NEXT or PS.ACTION_SKIP_TO_PREVIOUS or PS.ACTION_FAST_FORWARD or PS.ACTION_REWIND)
            .setState(state,PS.PLAYBACK_POSITION_UNKNOWN,if(target.playing)1f else 0f).build())
        session.isActive=true
    }
}
