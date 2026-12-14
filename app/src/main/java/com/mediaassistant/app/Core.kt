package com.mediaassistant.app

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

val speeds=listOf(0.25,0.5,0.75,1.0,1.25,1.5,1.75,2.0,3.0,4.0,8.0,16.0)
fun host(url:String)=runCatching {
    val u=URI(url)
    require(u.scheme.equals("https",true)&&u.rawUserInfo==null&&u.port in -1..65535)
    u.host.lowercase(Locale.ROOT).trimEnd('.')
}.getOrDefault("")
fun address(text:String):String? {
    val s=text.trim()
    if(s.isEmpty()||s.length>8192||s.contains('\\'))return null
    if(host(s)!="")return s
    if("://" in s||Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:").containsMatchIn(s))return null
    return if('.' in s&&host("https://$s")!="")"https://$s"
    else "https://duckduckgo.com/?q="+URLEncoder.encode(s,"UTF-8")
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

val flagKeys="light oled hideSites noJS noLog filter skip mute accel dim single large fade hide audio".split(" ")
fun portable(key:String,value:String)=when(key){
    "start"->value in listOf("0","1","2","3","4")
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
