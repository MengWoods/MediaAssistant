package com.mediaassistant.app

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun videoHistoryKeepsOnlyVideoId(){
        val link="https://m.youtube.com/watch?v=abcDEF_1234"
        assertEquals(link,videoLink("https://www.youtube.com/watch?list=foo&v=abcDEF_1234&t=32"))
        assertEquals(link,videoLink("https://youtu.be/abcDEF_1234?si=private"))
        assertNull(videoLink("https://www.youtube.com/watch?v=bad"))
        assertNull(videoLink("https://example.com/watch?v=abcDEF_1234"))
    }
    @Test fun webAndWidthPreferences(){
        assertTrue(portable("start","7"))
        for(width in listOf("320","480","1600"))assertTrue(portable("pageWidth",width))
        for(width in listOf("319","1601","NaN"))assertFalse(portable("pageWidth",width))
    }
    @Test fun customTimer(){
        assertEquals(60_000L,customSleepDelay("1"))
        assertEquals(2_220_000L,customSleepDelay("37"))
        assertEquals(86_400_000L,customSleepDelay("1440"))
        for(value in listOf("","0","-1","1.5","1441","99999999999"))assertNull(customSleepDelay(value))
    }
    @Test fun channelRouting(){
        assertEquals("@creator",channelPath("https://m.youtube.com/@creator/videos?sort=dd"))
        assertEquals("user/name",channelPath("https://www.youtube.com/user/name"))
        assertNull(channelPath("https://youtube.com.example.org/@creator"))
        assertNull(channelPath("https://www.youtube.com/watch?v=abc"))
        assertTrue(portable("start","6"))
    }
    @Test fun httpsOnly(){
        listOf("javascript:alert(1)","content://a","file:///tmp/x","http://example.org","https://u:p@a.org","intent://a","https://example.org\\@bad.com").forEach{assertNull(address(it))}
        assertEquals("https://example.org/a",address("example.org/a"))
        assertEquals("https://duckduckgo.com/?q=two+words",address("two words"))
        assertEquals("https://www.google.com/search?q=two+words",address("two words","Google"))
        assertEquals("https://example.org/a",address("example.org/a","Bing"))
    }
    @Test fun filterBoundary(){
        assertTrue(blocked("news.test","ad.doubleclick.net"))
        assertFalse(blocked("news.test","notdoubleclick.net"))
        assertFalse(blocked("news.test","doubleclick.net.example.org"))
        assertFalse(blocked("doubleclick.net","cdn.doubleclick.net"))
        assertFalse(blocked("","doubleclick.net"))
    }
    @Test fun parseLists(){
        assertEquals(setOf("example.net"),parseDomains(sequenceOf("EXAMPLE.NET","*","not a rule","net","https://a.com")))
    }
    @Test fun settingsAllowlist(){
        assertTrue(portable("videoIdle","15"))
        assertTrue(portable("videoIdle","0"))
        assertFalse(portable("videoIdle","-1"))
        assertTrue(portable("sleepHours","1"))
        assertFalse(portable("sleepHours","13"))
        assertTrue(portable("autoVideo","0"))
        assertTrue(portable("stopMusic","1"))
        assertTrue(portable("dim","1"))
        assertTrue(portable("adRate","16"))
        assertFalse(portable("adRate","17"))
        assertFalse(portable("start","-1"))
        listOf("history","stars","cookie","hosts","plays","resume:key","speed:private").forEach{assertFalse(portable(it,"1"))}
    }
    @Test fun history(){
        assertEquals("https://site.test/a",safeHistory("https://site.test/a?token=secret#x"))
        assertEquals(listOf("b","a"),recent(listOf("a","b"),"b"))
        assertEquals(150,recent((1..200).map{it.toString()},"new").size)
    }
    @Test fun queueWrap(){
        assertEquals(0,nextIndex(2,3,1))
        assertEquals(2,nextIndex(0,3,-1))
        assertEquals(0,nextIndex(0,1,-1))
    }
    @Test fun route(){
        assertEquals("reject",engine("external","javascript:evil()"))
        assertEquals("player",engine("external","content://picker/id"))
        assertEquals("web",engine("unknown","https://example.com"))
        assertEquals("player",engine("player","https://example.com/sample.mp3"))
    }
    @Test fun consecutiveNearbyTaps(){
        val taps=TapSequence(300,60)
        assertFalse(taps.tap(1000,10f,10f))
        assertFalse(taps.tap(1150,10f,10f))
        assertFalse(taps.tap(1600,10f,10f))
        assertFalse(taps.tap(1700,200f,10f))
        assertFalse(taps.tap(1800,202f,10f))
        assertTrue(taps.tap(1950,204f,10f))
        assertFalse(taps.tap(2100,204f,10f))
        taps.reset()
        assertFalse(taps.tap(2200,204f,10f))
        assertFalse(taps.tap(2300,204f,10f))
    }
    @Test fun speedSteps(){
        assertEquals(speeds.sorted().distinct(),speeds)
        assertTrue(speeds.containsAll(listOf(0.25,1.0,1.25,1.75,2.5,4.0,16.0)))
    }
}
