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
