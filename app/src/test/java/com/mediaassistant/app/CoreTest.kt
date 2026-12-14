package com.mediaassistant.app

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun httpsOnly(){
        listOf("javascript:alert(1)","content://a","file:///tmp/x","http://example.org","https://u:p@a.org","intent://a","https://example.org\\@bad.com").forEach{assertNull(address(it))}
        assertEquals("https://example.org/a",address("example.org/a"))
        assertEquals("https://duckduckgo.com/?q=two+words",address("two words"))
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
}
