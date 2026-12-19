package com.mediaassistant.app

import android.os.Looper
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class StartupTest {
    @Test fun readingKeepsMediaTabAndWidth(){
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val activity=controller.get()
            activity.selectPage(1)
            val player=requireNotNull(activity.current)
            activity.put("pageWidth","660")
            activity.selectPage(7)
            val main=shadowOf(Looper.getMainLooper())
            main.idleFor(Duration.ofMillis(300))
            val browser=requireNotNull(activity.reading)
            assertNotSame(player.web,browser)
            assertNull(activity.current)
            activity.selectPage(1)
            main.idleFor(Duration.ofMillis(300))
            assertSame(player,activity.current)
            assertEquals(660,activity.pageWidth())
            activity.selectPage(7)
            main.idleFor(Duration.ofMillis(300))
            assertSame(browser,activity.reading)
        }
    }

    @Test fun musicInheritsLegacyPipPreferenceOnce(){
        val prefs=org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("local",0)
        prefs.edit().putString("noPip","1").commit()
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            assertTrue(controller.get().on("noMusicPip"))
            controller.get().put("noMusicPip","0")
            controller.recreate()
            assertFalse(controller.get().on("noMusicPip"))
            assertTrue(controller.get().on("noPip"))
        }
    }

    @Test fun blackOverlayCompletionTimer(){
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val activity=controller.get()
            val main=shadowOf(Looper.getMainLooper())
            assertTrue(activity.on("hideShorts"))
            assertFalse(activity.on("autoVideo"))
            assertFalse(activity.on("stopMusic"))
            try {
                Shade.mode="black"
                Shade.videoEnded()
                main.idleFor(Duration.ofSeconds(1))
                Shade.mode=""
                main.idleFor(Duration.ofSeconds(1))
                assertEquals(0L,Shade.endedAt)
                Shade.mode="black"
                Shade.videoEnded()
                main.idleFor(Duration.ofMinutes(14))
                assertFalse(activity.isFinishing)
                Shade.interact()
                main.idleFor(Duration.ofMinutes(14))
                assertFalse(activity.isFinishing)
                main.idleFor(Duration.ofSeconds(61))
                assertTrue(activity.isFinishing)
            } finally {
                Shade.mode=""
                Shade.cancelEnd()
            }
        }
    }

    @Test fun sleepCanBeCancelledAndRescheduled(){
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            val activity=controller.get()
            val main=shadowOf(Looper.getMainLooper())
            activity.scheduleSleep(500)
            activity.scheduleSleep(0)
            main.idleFor(Duration.ofMillis(600))
            assertFalse(activity.isFinishing)
            activity.scheduleSleep(500)
            main.idleFor(Duration.ofMillis(600))
            assertTrue(activity.isFinishing)
        }
    }

    @Test fun invalidSavedPageFallsBackWithoutClearingLibrary(){
        val prefs=org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("local",0)
        prefs.edit().putString("start","99").putBoolean("oled",true)
            .putString("stars","https://example.org").commit()
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
            assertEquals(0,controller.get().page)
            assertEquals(listOf("https://example.org"),controller.get().entries("stars"))
        }
    }

    @Test fun launchAndRecreateHome(){
        Robolectric.buildActivity(MainActivity::class.java).use { controller ->
            controller.setup()
            repeat(2){
                shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300))
                val activity=controller.get()
                assertFalse(activity.isFinishing)
                assertEquals(0,activity.page)
                assertTrue(activity.window.decorView.width>0)
                if(it==0)controller.recreate()
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class ServiceTabsTest {
    @get:org.junit.Rule val ui=androidx.compose.ui.test.junit4.createAndroidComposeRule<MainActivity>()

    @Test fun serviceTabsStayAttached(){
        val a=ui.activity
        fun go(page:Int){
            ui.runOnIdle{a.selectPage(page)}
            ui.waitForIdle()
        }
        assertEquals("16",a.get("adRate"))
        go(1)
        val tab=a.current!!
        val youtube=tab.web
        assertTrue(youtube.isAttachedToWindow)
        assertEquals("https://m.youtube.com/",youtube.url)
        go(7)
        val reader=requireNotNull(a.reading)
        assertTrue(reader.isAttachedToWindow)
        assertTrue(youtube.isAttachedToWindow)
        go(1)
        assertSame(youtube,a.current!!.web)
        go(7)
        assertSame(reader,a.reading)
        assertTrue(reader.isAttachedToWindow)
        go(6)
        assertTrue(a.current!!.desktop)
        assertTrue(a.current!!.web.isAttachedToWindow)
        assertEquals("https://music.youtube.com/",a.current!!.web.url)
        go(0)
        assertTrue(youtube.isAttachedToWindow)
        ui.runOnIdle{
            tab.playing=true
            a.onPictureInPictureModeChanged(true,a.resources.configuration)
        }
        ui.runOnIdle{
            assertTrue(a.mini)
            assertTrue(youtube.isAttachedToWindow)
            a.onPictureInPictureModeChanged(false,a.resources.configuration)
        }
        ui.runOnIdle{assertEquals(0,a.page)}

        go(1)
        assertSame(youtube,a.current!!.web)
    }
}
