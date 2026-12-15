package com.mediaassistant.app

import android.app.*
import android.content.*
import android.graphics.Color
import android.graphics.PixelFormat
import android.media.AudioManager
import android.os.*
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.*
import android.view.WindowManager.LayoutParams as LP
import android.widget.*
import androidx.compose.runtime.*
import kotlin.math.abs

const val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
fun Context.homeIntent()=Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
fun Context.builder(id:String,label:String):Notification.Builder {
    getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(id,label,NotificationManager.IMPORTANCE_LOW))
    return Notification.Builder(this,id).setSmallIcon(android.R.drawable.ic_media_play)
        .setContentIntent(PendingIntent.getActivity(this,0,homeIntent(),immutable)).setOngoing(true)
}
fun Context.allowed():Boolean {
    val n=getSystemService(NotificationManager::class.java)
    return Settings.canDrawOverlays(this) && n.areNotificationsEnabled() && n.getNotificationChannel("shade")?.importance!=NotificationManager.IMPORTANCE_NONE
}
fun Context.showShade(action:String)=runCatching {
    startForegroundService(Intent(this,Shade::class.java).setAction(action))
}.isSuccess

class ShadeTile:TileService(){
    @android.annotation.SuppressLint("StartActivityAndCollapseDeprecated") // Intent overload only below API 34
    override fun onClick(){
        if(isLocked) return
        if(Shade.mode=="black") showShade("restore")
        else if(!allowed() || !showShade("black")) {
            if(Build.VERSION.SDK_INT>=34) startActivityAndCollapse(PendingIntent.getActivity(this,1,homeIntent(),immutable))
            else startActivityAndCollapse(homeIntent())
        }
    }
}

class Shade:Service(){
    companion object { var mode by mutableStateOf("") }
    private val wm by lazy { getSystemService(WindowManager::class.java) }
    private val p by lazy { getSharedPreferences("local",MODE_PRIVATE) }
    private val handler=Handler(Looper.getMainLooper())
    private var view:View?=null
    private var returnPanel=false
    private val lock=object:BroadcastReceiver(){
        override fun onReceive(c:Context,i:Intent){
            if(i.action==Intent.ACTION_SCREEN_OFF){
                if(!p.getBoolean("panelWanted",false)){stopSelf();return}
                clear()
                mode="waiting"
            } else if(mode=="waiting" && !locked()) showShade("panel")
        }
    }
    override fun onCreate(){
        super.onCreate()
        registerReceiver(lock,IntentFilter(Intent.ACTION_SCREEN_OFF).apply{
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_SCREEN_ON)
        })
    }
    private fun locked()=getSystemService(KeyguardManager::class.java).isKeyguardLocked ||
        !getSystemService(PowerManager::class.java).isInteractive
    override fun onBind(i:Intent)=null
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
        val wanted=p.getBoolean("panelWanted",false)
        val action=when(i?.action){
            null,"restore"->if(wanted)"panel" else "exit"
            else->i.action
        }
        if(action !in listOf("black","panel") || !allowed() || (locked() && !wanted)){
            p.edit().remove("panelWanted").apply()
            stopSelf(); return START_NOT_STICKY
        }
        if(action=="panel") p.edit().putBoolean("panelWanted",true).apply()
        runCatching {
            val exit=PendingIntent.getService(this,0,Intent(this,Shade::class.java).setAction("exit"),immutable)
            val zh=p.getString("lang",java.util.Locale.getDefault().language)=="zh"
            val msg=if(p.getString("single","")=="1"){
                if(zh)"单击退出黑屏" else "Tap to exit black screen"
            }else if(zh)"连续三击退出黑屏" else "Triple tap to exit black screen"
            startForeground(12,builder("shade","Overlay").setContentTitle("Media Assistant")
                .setContentText(if(action=="black")msg else if(zh)"悬浮控制" else "Floating controls")
                .addAction(android.R.drawable.ic_delete,if(zh)"退出" else "Exit",exit).build())
            when {
                locked()->{clear();mode="waiting"}
                action=="black"->black()
                else->panel(false)
            }
        }.onFailure { stopSelf() }
        return if(p.getBoolean("panelWanted",false)) START_STICKY else START_NOT_STICKY
    }
    private fun clear(){
        handler.removeCallbacksAndMessages(null)
        view?.let{runCatching{wm.removeViewImmediate(it)}}
        view=null
    }
    private fun black(){
        returnPanel=p.getBoolean("panelWanted",false)
        clear()
        val params=LP(-1,-1,LP.TYPE_APPLICATION_OVERLAY,LP.FLAG_NOT_FOCUSABLE or LP.FLAG_KEEP_SCREEN_ON or LP.FLAG_LAYOUT_IN_SCREEN or LP.FLAG_LAYOUT_NO_LIMITS,PixelFormat.OPAQUE)
        if(Build.VERSION.SDK_INT>=30){
            params.setFitInsetsTypes(0)
            params.layoutInDisplayCutoutMode=LP.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        if(p.getString("dim","")=="1") params.screenBrightness=0.01f
        val v=View(this)
        v.setBackgroundColor(Color.BLACK)
        fun leave(){
            if(returnPanel) showShade("panel").also{if(!it)stopSelf()} else stopSelf()
        }
        val taps=TapSequence(ViewConfiguration.getDoubleTapTimeout().toLong(),
            ViewConfiguration.get(this).scaledDoubleTapSlop)
        val gestures=GestureDetector(this,object:GestureDetector.SimpleOnGestureListener(){
            override fun onDown(e:MotionEvent)=true
            override fun onSingleTapUp(e:MotionEvent):Boolean{
                if(p.getString("single","")=="1" || taps.tap(e.eventTime,e.x,e.y)) leave()
                return true
            }
        })
        gestures.setOnDoubleTapListener(null)
        v.setOnTouchListener{_,event->
            if(event.pointerCount>1 || event.actionMasked==MotionEvent.ACTION_CANCEL)taps.reset()
            gestures.onTouchEvent(event);true
        }
        wm.addView(v,params); view=v; mode="black"
        handler.postDelayed({leave()},2*60*60*1000L)
    }
    private fun panel(open:Boolean){
        clear()
        val desired=((if(p.getString("large","")=="1")60 else 48)*resources.displayMetrics.density).toInt()
        val side=if(open)minOf(desired,resources.displayMetrics.widthPixels/7) else desired
        val params=LP(-2,-2,LP.TYPE_APPLICATION_OVERLAY,LP.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT)
        params.gravity=Gravity.TOP or Gravity.LEFT
        params.alpha=if(p.getString("fade","")=="1")0.65f else 0.96f
        val box=LinearLayout(this)
        box.setBackgroundColor(Color.rgb(0,68,61))
        fun clamp(x:Int,y:Int){
            val screen=resources.displayMetrics
            params.x=x.coerceIn(0,(screen.widthPixels-side*box.childCount).coerceAtLeast(0))
            params.y=y.coerceIn(0,(screen.heightPixels-side*2).coerceAtLeast(0))
        }
        fun item(symbol:String,label:String,action:()->Unit):TextView {
            val btn=TextView(this)
            btn.text=symbol;btn.contentDescription=label;btn.gravity=Gravity.CENTER;btn.textSize=21f
            btn.setTextColor(Color.WHITE)
            btn.setOnClickListener{runCatching{action()}.onFailure{if(mode=="panel")panel(false)}}
            box.addView(btn,side,side)
            return btn
        }
        val handle=item(if(open)"‹" else "◉","Menu"){panel(!open)}
        var x=0f;var y=0f;var moved=false
        handle.setOnTouchListener{v,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{x=e.rawX-params.x;y=e.rawY-params.y;moved=false}
                MotionEvent.ACTION_MOVE->{
                    if(abs(e.rawX-x-params.x)+abs(e.rawY-y-params.y)>12 || moved){
                        moved=true;clamp((e.rawX-x).toInt(),(e.rawY-y).toInt())
                        runCatching{wm.updateViewLayout(box,params)}
                    }
                }
                MotionEvent.ACTION_UP->if(!moved)v.performClick() else p.edit().putInt("x",params.x).putInt("y",params.y).apply()
            };true
        }
        if(open){
            val audio=getSystemService(AudioManager::class.java)
            item("●","Black"){if(!showShade("black"))stopSelf()}
            item("Ⅱ","Play or pause"){
                for(a in 0..1)audio.dispatchMediaKeyEvent(KeyEvent(a,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            }
            item("−","Quieter"){audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_LOWER,AudioManager.FLAG_SHOW_UI)}
            item("+","Louder"){audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI)}
            item("⌂","Home"){panel(false);startActivity(homeIntent())}
            item("×","Close"){stopSelf()}
            handler.postDelayed({runCatching{panel(false)}.onFailure{stopSelf()}},8000)
        } else if(p.getString("hide","")=="1")handler.postDelayed({stopSelf()},60000)
        clamp(p.getInt("x",0),p.getInt("y",300))
        wm.addView(box,params);view=box;mode="panel"
    }
    override fun onConfigurationChanged(c:android.content.res.Configuration){
        super.onConfigurationChanged(c)
        if(mode=="panel")runCatching{panel(false)}.onFailure{stopSelf()}
    }
    override fun onDestroy(){
        p.edit().remove("panelWanted").apply();clear();mode="";unregisterReceiver(lock);super.onDestroy()
    }
}
