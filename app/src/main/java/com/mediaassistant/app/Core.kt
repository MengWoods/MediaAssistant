package com.mediaassistant.app

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

val speeds=listOf(0.25,0.5,0.75,0.9,1.0,1.1,1.2,1.25,1.3,1.4,1.5,1.6,1.7,1.75,1.8,1.9,2.0,2.25,2.5,2.75,3.0,3.5,4.0,8.0,16.0)
fun host(url:String)=runCatching {
    val u=URI(url)
    require(u.scheme.equals("https",true)&&u.rawUserInfo==null&&u.port in -1..65535)
    u.host.lowercase(Locale.ROOT).trimEnd('.')
}.getOrDefault("")
val engines=mapOf("DuckDuckGo" to "https://duckduckgo.com/", "Google" to "https://www.google.com/", "Bing" to "https://www.bing.com/")
fun address(text:String,engine:String="DuckDuckGo"):String? {
    val s=text.trim()
    if(s.isEmpty()||s.length>8192||s.contains('\\'))return null
    if(host(s)!="")return s
    if("://" in s||Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(s))return null
    return if('.' in s&&host("https://$s")!="")"https://$s"
    else (engines[engine]?.let{it+if(engine=="DuckDuckGo")"?q=" else "search?q="} ?: "https://duckduckgo.com/?q=")+URLEncoder.encode(s,"UTF-8")
}
fun safeHistory(url:String)=url.substringBefore('#').substringBefore('?')
fun recent(entries:List<String>,s:String)=(listOf(s)+entries.filter{it!=s}).take(150)
val blockedDomains=setOf("doubleclick.net","googlesyndication.com","adnxs.com","adsrvr.org")
fun blocked(site:String,request:String,domains:Set<String> = blockedDomains):Boolean {
    if(site.isEmpty()||request.isEmpty())return false
    return domains.any { d ->
        (request==d || request.endsWith(".$d")) && site!=d && !site.endsWith(".$d")
    }
}
fun nextIndex(index:Int,size:Int,step:Int)=Math.floorMod(index+step,size)

val flagKeys="light oled hideSites noJS noLog filter skip mute accel dim single large fade hide noPip noMusicPip audio largeLandscape hideShorts autoVideo stopMusic".split(" ")
fun portable(key:String,value:String)=when(key){
    "sleepHours"->value.toIntOrNull()?.let{it in 0..12}==true
    "videoIdle"->value in listOf("0","5","10","15","30","60")
    "engine"->value in engines
    "start"->value in listOf("0","1","2","3","4","6","7")
    "pageWidth"->value.toIntOrNull()?.let{it in 320..1600}==true
    "adRate"->value in listOf("2","4","8","16")
    "lang"->value in listOf("zh","en")
    "mode"->value in listOf("web","external","player")
    else->key in flagKeys && value in listOf("1","0")
}
fun parseDomains(lines:Sequence<String>)=lines.take(1000).map{it.trim().lowercase(Locale.ROOT)}
    .filter{it.length<254 && Regex("([a-z0-9][a-z0-9-]*\\.)+[a-z]{2,}").matches(it)}.toSet()
fun engine(mode:String,url:String)=when{
    url.startsWith("content://")->"player"
    host(url)==""->"reject"
    mode=="player"||mode=="external"->mode
    else->"web"
}

class TapSequence(private val timeout:Long,private val radius:Int){
    private var count=0
    private var last=0L
    private var x=0f
    private var y=0f
    fun reset(){count=0}
    fun tap(time:Long,px:Float,py:Float):Boolean{
        if(time-last !in 40L..timeout || kotlin.math.hypot(px-x,py-y)>radius)reset()
        last=time;x=px;y=py
        if(++count<3)return false
        reset()
        return true
    }
}
fun youtubeUrl(url:String)=host(url) in setOf("youtube.com","m.youtube.com","www.youtube.com","music.youtube.com","consent.youtube.com","youtu.be")

fun channelPath(url:String):String? {
    if(!youtubeUrl(url))return null
    val parts=URI(url).rawPath.trim('/').split('/')
    val first=parts.first()
    return when{
        first.startsWith("@") && first.length>1 -> first
        first in setOf("c","user") && parts.size>1 && parts[1] !in listOf("",".","..")->"$first/${parts[1]}"
        else->null
    }
}

internal fun customSleepDelay(input:String):Long? =
    input.toIntOrNull()?.takeIf { it in 1..1440 }?.times(60_000L)

// Keep the video identifier without tracking or account parameters.
fun videoLink(url:String):String? {
    if(!youtubeUrl(url))return null
    val uri=runCatching{java.net.URI(url)}.getOrNull()?:return null
    val id=when{
        uri.path=="/watch"->uri.rawQuery?.split('&')?.firstOrNull{it.startsWith("v=")}?.drop(2)
        uri.path.startsWith("/shorts/") || uri.path.startsWith("/live/")->uri.path.split('/')[2]
        uri.host=="youtu.be"->uri.path.drop(1)
        else->null
    } ?: return null
    return if(id.matches(Regex("[A-Za-z0-9_-]{11}"))) "https://m.youtube.com/watch?v=$id" else null
}
