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
    companion object {
        private var currentMode by mutableStateOf("")
        var mode:String
            get()=currentMode
            set(value){
                currentMode=value
                if(value!="black")cancelEnd()
            }
        var endedAt=0L
            private set
        var timerChanged:(()->Unit)?=null
        fun cancelEnd(){
            if(endedAt==0L)return
            endedAt=0L
            timerChanged?.invoke()
        }
        fun videoEnded(){
            if(mode!="black")return
            endedAt=SystemClock.elapsedRealtime()
            timerChanged?.invoke()
        }
    }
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
        cancelEnd()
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
        val v=FrameLayout(this)
        val strip=LinearLayout(this)
        strip.gravity=Gravity.CENTER
        val size=(48*resources.displayMetrics.density).toInt()
        for((label,command) in listOf("⏮" to "previous","−10" to "back","▶Ⅱ" to "toggle","+10" to "forward","⏭" to "next")){
            strip.addView(TextView(this).apply{
                text=label
                gravity=Gravity.CENTER
                setTextColor(Color.rgb(85,85,85))
                setOnLongClickListener{controlMedia(command);true}
            },size,size)
        }
        val controls=LinearLayout(this).apply{
            orientation=LinearLayout.VERTICAL
            gravity=Gravity.CENTER
            addView(strip)
        }
        val zh=p.getString("lang",java.util.Locale.getDefault().language)=="zh"
        val single=p.getString("single","")=="1"
        controls.addView(TextView(this).apply{
            text=if(zh) "长按按钮触发，"+(if(single)"单击亮屏" else "三击亮屏")
                else "Hold a button · "+(if(single)"Tap to return" else "Triple tap to return")
            textSize=12f
            setTextColor(Color.rgb(85,85,85))
        })
        v.addView(controls,FrameLayout.LayoutParams(-2,-2,Gravity.CENTER))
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
    private fun panel(open:Boolean,docked:Boolean=false){
        clear()
        val desired=((if(p.getString("large","")=="1")60 else 48)*resources.displayMetrics.density).toInt()
        val density=resources.displayMetrics.density
        val side=if(open)minOf(desired,resources.displayMetrics.widthPixels/7)
            else ((if(desired>50*density)44 else 34)*density).toInt()
        val width=if(docked)(18*density).toInt() else side
        val right=p.getInt("x",0)+side/2 >= resources.displayMetrics.widthPixels/2
        val params=LP(-2,-2,LP.TYPE_APPLICATION_OVERLAY,LP.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT)
        params.gravity=Gravity.TOP or Gravity.LEFT
        params.alpha=if(!open)0.5f else if(p.getString("fade","")=="1")0.65f else 0.96f
        val box=LinearLayout(this)
        box.setBackgroundColor(Color.rgb(0,68,61))
        fun clamp(x:Int,y:Int){
            val screen=resources.displayMetrics
            params.x=x.coerceIn(0,(screen.widthPixels-width*box.childCount).coerceAtLeast(0))
            params.y=y.coerceIn(0,(screen.heightPixels-side*2).coerceAtLeast(0))
        }
        fun item(symbol:String,label:String,action:()->Unit):TextView {
            val btn=TextView(this)
            btn.text=symbol;btn.contentDescription=label;btn.gravity=Gravity.CENTER;btn.textSize=if(open)21f else 16f
            btn.setTextColor(Color.WHITE)
            btn.setOnClickListener{runCatching{action()}.onFailure{if(mode=="panel")panel(false)}}
            box.addView(btn,width,side)
            return btn
        }
        val symbol=when {
            open -> "‹"
            !docked -> "◉"
            right -> "‹"
            else -> "›"
        }
        val handle=item(symbol,"Menu"){panel(!open)}
        val idle=Runnable{runCatching{panel(false,true)}.onFailure{stopSelf()}}
        val dismiss=Runnable{stopSelf()}
        fun arm(){
            if(!docked)handler.postDelayed(idle,if(open)8000L else 5000L)
            if(!open && p.getString("hide","")=="1")handler.postDelayed(dismiss,if(docked)55000L else 60000L)
        }

        var x=0f;var y=0f;var moved=false
        val drag=View.OnTouchListener{v,e->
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
        }
        for(index in 0 until box.childCount){
            val button=box.getChildAt(index)
            val touch=if(button===handle && !docked)drag else null
            button.setOnTouchListener{v,e->
                when(e.actionMasked){
                    MotionEvent.ACTION_DOWN->{handler.removeCallbacks(idle);handler.removeCallbacks(dismiss)}
                    MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->arm()
                }
                touch?.onTouch(v,e) ?: false
            }
        }
        arm()
        val initialX=if(!docked)p.getInt("x",0) else if(right)resources.displayMetrics.widthPixels else 0
        clamp(initialX,p.getInt("y",300))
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
