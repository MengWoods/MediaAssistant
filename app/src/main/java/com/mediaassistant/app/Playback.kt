package com.mediaassistant.app

import android.app.*
import android.content.*
import android.media.*
import android.media.session.*
import android.media.session.PlaybackState as PS
import android.net.Uri
import android.os.*
import android.view.SurfaceHolder
import androidx.compose.runtime.*
import kotlinx.coroutines.flow.MutableStateFlow

enum class Stage { IDLE, PREPARING, PLAYING, PAUSED, FAILED }
class Playback:Service(){
    companion object {
        val stage=MutableStateFlow(Stage.IDLE)
        var instance by mutableStateOf<Playback?>(null)
    }
    private val audio by lazy{getSystemService(AudioManager::class.java)}
    private val attributes=AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val session by lazy{MediaSession(this,"Media Assistant")}
    private val prefs by lazy{getSharedPreferences("local",MODE_PRIVATE)}
    private val handler=Handler(Looper.getMainLooper())
    private var resumeFocus=false
    private val focus by lazy{AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes).setWillPauseWhenDucked(true).setOnAudioFocusChangeListener{change->
            if(change==AudioManager.AUDIOFOCUS_GAIN){
                if(resumeFocus) play()
            }else if(stage.value==Stage.PLAYING){
                pause(change!=AudioManager.AUDIOFOCUS_LOSS)
            }else if(change==AudioManager.AUDIOFOCUS_LOSS)resumeFocus=false
        }.build()}
    private val noisy=object:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){pause(false)}}
    private var player:MediaPlayer?=null
    private var display:SurfaceHolder?=null
    private var index=0
    var queue by mutableStateOf(listOf<String>())
    var rate by mutableFloatStateOf(1f)
    var repeat by mutableStateOf(false)
    var shuffle by mutableStateOf(false)
    var timer by mutableIntStateOf(0)
    var ratio by mutableFloatStateOf(16f/9)
    val ready get()=stage.value==Stage.PLAYING||stage.value==Stage.PAUSED
    val current get()=queue.getOrNull(index).orEmpty()
    val duration get()=if(ready)runCatching{player?.duration?:0}.getOrDefault(0) else 0
    val position get()=if(ready)runCatching{player?.currentPosition?:0}.getOrDefault(0) else 0
    private val key get()="resume:"+java.security.MessageDigest.getInstance("SHA-256").digest(current.toByteArray()).joinToString(""){"%02x".format(it)}
    private fun save(){if(ready&&duration>0)prefs.edit().putInt(key,position).apply()}
    private val checkpoint=object:Runnable{
        override fun run(){save();if(stage.value==Stage.PLAYING)handler.postDelayed(this,30000)}
    }
    private val timeout=Runnable{if(stage.value==Stage.PREPARING)fail()}
    private val sleep=Runnable{stopSelf()}
    fun sleep(minutes:Int){
        timer=minutes;handler.removeCallbacks(sleep)
        if(minutes>0)handler.postDelayed(sleep,minutes*60000L)
    }
    override fun onBind(i:Intent)=null
    override fun onCreate(){
        super.onCreate()
        instance=this
        session.setCallback(object:MediaSession.Callback(){
            override fun onPlay(){play()}
            override fun onPause(){pause(false)}
            override fun onStop(){stopSelf()}
            override fun onSeekTo(pos:Long){seek(pos.coerceIn(0,Int.MAX_VALUE.toLong()).toInt())}
            override fun onSkipToNext(){skip(1)}
            override fun onSkipToPrevious(){skip(-1)}
        })
        if(Build.VERSION.SDK_INT>=33)registerReceiver(noisy,IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),RECEIVER_NOT_EXPORTED)
        else registerReceiver(noisy,IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
    }
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
        when(i?.action){
            "start"->{
                save()
                queue=i.getStringArrayListExtra("queue").orEmpty().filter{host(it)!=""||Uri.parse(it).scheme=="content"}
                if(queue.isEmpty())stopSelf() else load(0)
            }
            "toggle"->if(stage.value==Stage.PLAYING)pause(false) else if(ready)play() else if(player==null)stopSelf()
            "next"->if(queue.isNotEmpty())skip(1) else stopSelf()
            else->stopSelf()
        }
        return START_NOT_STICKY
    }
    private fun notifyState(){
        val playing=stage.value==Stage.PLAYING
        val code=if(playing)PS.STATE_PLAYING else if(ready)PS.STATE_PAUSED else PS.STATE_BUFFERING
        session.setPlaybackState(PS.Builder().setState(code,position.toLong(),if(playing)rate else 0f)
            .setActions(PS.ACTION_PLAY or PS.ACTION_PAUSE or PS.ACTION_PLAY_PAUSE or PS.ACTION_STOP or PS.ACTION_SEEK_TO or PS.ACTION_SKIP_TO_NEXT or PS.ACTION_SKIP_TO_PREVIOUS).build())
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,"Media Assistant • ${index+1}/${queue.size}")
            .putLong(MediaMetadata.METADATA_KEY_DURATION,duration.toLong()).build())
        fun action(s:String)=PendingIntent.getService(this,4,Intent(this,Playback::class.java).setAction(s),immutable)
        val n=builder("playback","Playback").setContentTitle("Media Assistant")
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0,1,2))
            .addAction(if(playing)android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,if(playing)"Pause" else "Play",action("toggle"))
            .addAction(android.R.drawable.ic_media_next,"Next",action("next"))
            .addAction(android.R.drawable.ic_delete,"Stop",action("stop")).build()
        startForeground(23,n)
    }
    private fun fail(){
        stage.value=Stage.FAILED
        stopSelf()
    }
    private fun load(next:Int){
        index=next;resumeFocus=false
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout,45000)
        player?.release()
        stage.value=Stage.PREPARING
        runCatching{
            notifyState()
            session.isActive=true
            val mp=MediaPlayer();player=mp
            mp.setAudioAttributes(attributes)
            mp.setWakeMode(this,PowerManager.PARTIAL_WAKE_LOCK)
            mp.setDisplay(display)
            mp.setOnVideoSizeChangedListener{_,w,h->if(w>0&&h>0)ratio=w.toFloat()/h}
            mp.setOnErrorListener{m,_,_->if(m===player)fail();true}
            mp.setOnPreparedListener{m->
                if(m===player){
                    handler.removeCallbacks(timeout)
                    stage.value=Stage.PAUSED
                    val pos=prefs.getInt(key,0)
                    if(pos>0&&pos<duration-1000)seek(pos)
                    play()
                }
            }
            mp.setOnCompletionListener{m->
                if(m===player&&ready){
                    prefs.edit().remove(key).apply()
                    stage.value=Stage.IDLE
                    val video=m.videoWidth>0 || m.videoHeight>0
                    val auto=if(video)prefs.getString("autoVideo","0")=="1" else prefs.getString("stopMusic","0")!="1"
                    val next=auto && (index<queue.lastIndex || (shuffle && queue.size>1))
                    if(video && !repeat && !next)Shade.videoEnded()
                    when{
                        repeat->load(index)
                        !next->stopSelf()
                        shuffle&&queue.size>1->skip(1)
                        index<queue.lastIndex->load(index+1)
                        else->stopSelf()
                    }
                }
            }
            mp.setDataSource(this,Uri.parse(current))
            mp.prepareAsync()
        }.onFailure{fail()}
    }
    fun select(i:Int){
        if(i in queue.indices){save();load(i)}
    }
    fun skip(step:Int){
        if(queue.isEmpty())return
        save()
        load(nextIndex(index,queue.size,if(shuffle&&queue.size>1)(1 until queue.size).random() else step))
    }
    fun play(){
        if(!ready)return
        resumeFocus=false
        runCatching{
            if(audio.requestAudioFocus(focus)!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){fail();return}
            player?.start()
            if(prefs.getString("noLog","")!="1" && (current.startsWith("content:") || current==safeHistory(current)) && current.length in 1..8192 && !current.contains(10.toChar())){
                val history=prefs.getString("plays","").orEmpty().lines().filter{it.isNotBlank()}
                prefs.edit().putString("plays",recent(history,current).joinToString("\n")).apply()
            }
            Shade.cancelEnd()
            stage.value=Stage.PLAYING
            speed(rate)
            handler.removeCallbacks(checkpoint);handler.postDelayed(checkpoint,30000)
        }.onFailure{fail()}
    }
    fun speed(s:Float){
        if(stage.value!=Stage.PLAYING)return
        runCatching{player?.playbackParams=PlaybackParams().setSpeed(s)}
        rate=runCatching{player?.playbackParams?.speed?:1f}.getOrDefault(1f)
        notifyState()
    }
    fun pause(transient:Boolean){
        resumeFocus=transient
        if(stage.value!=Stage.PLAYING)return
        runCatching{
            player?.pause();save()
            stage.value=Stage.PAUSED
            if(!transient)audio.abandonAudioFocusRequest(focus)
            notifyState()
        }.onFailure{fail()}
    }
    fun seek(ms:Int){
        if(ready&&duration>0)runCatching{player?.seekTo(ms.coerceIn(0,duration))}
    }
    fun surface(h:SurfaceHolder?){display=h;runCatching{player?.setDisplay(h)}}
    override fun onDestroy(){
        save();handler.removeCallbacksAndMessages(null)
        audio.abandonAudioFocusRequest(focus)
        player?.release();player=null
        session.release();unregisterReceiver(noisy)
        if(stage.value!=Stage.FAILED)stage.value=Stage.IDLE
        instance=null;super.onDestroy()
    }
}
