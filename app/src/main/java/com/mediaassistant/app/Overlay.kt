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
    override fun onClick(){
        if(isLocked) return
        if(Shade.mode=="black") stopService(Intent(this,Shade::class.java))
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
        override fun onReceive(c:Context,i:Intent){stopSelf()}
    }
    override fun onCreate(){
        super.onCreate()
        registerReceiver(lock,IntentFilter(Intent.ACTION_SCREEN_OFF))
    }
    override fun onBind(i:Intent)=null
    override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
        val action=i?.action
        if(action !in listOf("black","panel") || !allowed() || getSystemService(KeyguardManager::class.java).isKeyguardLocked){
            stopSelf(); return START_NOT_STICKY
        }
        runCatching {
            val exit=PendingIntent.getService(this,0,Intent(this,Shade::class.java).setAction("exit"),immutable)
            val zh=p.getString("lang",java.util.Locale.getDefault().language)=="zh"
            val msg=if(zh)"长按退出黑屏" else "Hold to exit black screen"
            startForeground(12,builder("shade","Overlay").setContentTitle("Media Assistant")
                .setContentText(if(action=="black")msg else if(zh)"悬浮控制" else "Floating controls")
                .addAction(android.R.drawable.ic_delete,if(zh)"退出" else "Exit",exit).build())
            if(action=="black") black() else panel(false)
        }.onFailure { stopSelf() }
        return START_NOT_STICKY
    }
    private fun clear(){
        handler.removeCallbacksAndMessages(null)
        view?.let{runCatching{wm.removeViewImmediate(it)}}
        view=null
    }
    private fun black(){
        returnPanel=mode=="panel"
        clear()
        val params=LP(-1,-1,LP.TYPE_APPLICATION_OVERLAY,LP.FLAG_NOT_FOCUSABLE or LP.FLAG_KEEP_SCREEN_ON or LP.FLAG_LAYOUT_IN_SCREEN,PixelFormat.OPAQUE)
        if(p.getString("dim","")=="1") params.screenBrightness=0.01f
        val v=View(this)
        v.setBackgroundColor(Color.BLACK)
        fun leave(){
            if(returnPanel) showShade("panel").also{if(!it)stopSelf()} else stopSelf()
        }
        val gestures=GestureDetector(this,object:GestureDetector.SimpleOnGestureListener(){
            override fun onDown(e:MotionEvent)=true
            override fun onDoubleTap(e:MotionEvent):Boolean{leave();return true}
            override fun onLongPress(e:MotionEvent){leave()}
            override fun onSingleTapConfirmed(e:MotionEvent):Boolean{
                if(p.getString("single","")=="1")leave()
                return true
            }
        })
        v.setOnTouchListener{_,event->gestures.onTouchEvent(event);true}
        wm.addView(v,params); view=v; mode="black"
        handler.postDelayed({stopSelf()},2*60*60*1000L)
    }
    private fun panel(open:Boolean){
        clear()
        val side=((if(p.getString("large","")=="1")60 else 48)*resources.displayMetrics.density).toInt()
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
            btn.setOnClickListener{runCatching{action()}.onFailure{stopSelf()}}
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
            item("−","Quieter"){audio.adjustStreamVolume(3,-1,1)}
            item("+","Louder"){audio.adjustStreamVolume(3,1,1)}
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
        clear();mode="";unregisterReceiver(lock);super.onDestroy()
    }
}
