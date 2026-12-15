package com.mediaassistant.app

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

internal val videoId=Regex("[A-Za-z0-9_-]{11}")

// Parse only the selected channel grid. Recommendations can belong to other creators.
internal fun channelPage(id:String,html:String):Pair<String,String>{
    val data=JSONTokener(html.substringAfter("var ytInitialData = ","")).nextValue() as JSONObject
    val meta=data.getJSONObject("metadata").getJSONObject("channelMetadataRenderer")
    require(meta.getString("externalId")==id)
    val tabs=data.getJSONObject("contents").getJSONObject("twoColumnBrowseResultsRenderer").getJSONArray("tabs")
    val selected=(0 until tabs.length()).mapNotNull{tabs.optJSONObject(it)?.optJSONObject("tabRenderer")}
        .first{it.optBoolean("selected")}
    val grid=selected.getJSONObject("content").getJSONObject("richGridRenderer").getJSONArray("contents")
    val rows=JSONArray()
    for(i in 0 until grid.length()){
        val card=grid.optJSONObject(i)?.optJSONObject("richItemRenderer")?.optJSONObject("content")
            ?.optJSONObject("lockupViewModel") ?: continue
        val video=card.optString("contentId")
        val title=card.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
            ?.optJSONObject("title")?.optString("content") ?: continue
        if(videoId.matches(video) && title.isNotBlank())rows.put(JSONArray(listOf(video,title.take(250),"")))
        if(rows.length()==15)break
    }
    check(rows.length()>0)
    return meta.getString("title").take(120) to rows.toString()
}
