package com.mediaassistant.app

import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.*
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SmokeTest {
    @Test fun htmlRate(){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            val result=java.util.concurrent.atomic.AtomicReference<String>()
            scenario.onActivity{a->
                a.page=1
                a.newTab()
                val tab=a.current!!
                tab.web.settings.javaScriptEnabled=true
                tab.web.loadDataWithBaseURL("https://fixture.invalid/","<video></video><audio></audio>","text/html","UTF-8",null)
            }
            repeat(40){
                if(result.get()!="[2,2]"){
                    SystemClock.sleep(150)
                    scenario.onActivity{a->
                        a.current!!.web.evaluateJavascript("window.ma?.speed(2);Array.from(document.querySelectorAll('audio,video'),m=>m.playbackRate)"){result.set(it)}
                    }
                }
            }
            Assert.assertEquals("[2,2]",result.get())
        }
    }
    @Test fun localAudioSurvivesActivityStop(){
        val inst=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val target=inst.targetContext
        val file=java.io.File(target.cacheDir,"media-tests/test.wav")
        file.parentFile!!.mkdirs()
        inst.context.assets.open("test.wav").use{input->file.outputStream().use{input.copyTo(it)}}
        val uri=androidx.core.content.FileProvider.getUriForFile(target,"com.mediaassistant.app.testfiles",file)
        try{
            ActivityScenario.launch(MainActivity::class.java).use{scenario->
                scenario.onActivity{it.playQueue(listOf(uri.toString()))}
                repeat(30){if(Playback.stage.value!=Stage.PLAYING)SystemClock.sleep(100)}
                Assert.assertEquals(Stage.PLAYING,Playback.stage.value)
                scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                SystemClock.sleep(750)
                inst.runOnMainSync{
                    Assert.assertTrue(Playback.instance!!.position>0)
                    Playback.instance!!.pause(false)
                    Assert.assertEquals(Stage.PAUSED,Playback.stage.value)
                }
            }
        }finally{
            target.stopService(Intent(target,Playback::class.java))
            file.delete()
        }
    }
    @Test fun recreation(){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            scenario.onActivity{it.page=4;it.put("test-value","persist")}
            scenario.recreate()
            scenario.onActivity{
                Assert.assertEquals(4,it.page)
                Assert.assertEquals("persist",it.get("test-value"))
                it.prefs.edit().remove("test-value").apply()
            }
        }
    }
    @Test fun browserNavigation(){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            lateinit var video:android.webkit.WebView
            val inst=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            scenario.onActivity{
                it.selectPage(1)
                video=it.current!!.web
                Assert.assertFalse(video.settings.allowFileAccess)
            }
            inst.waitForIdleSync()
            for(page in listOf(6,0,3,4,1)){
                scenario.onActivity{it.selectPage(page)}
                inst.waitForIdleSync()
                scenario.onActivity{
                    Assert.assertTrue(video.isAttachedToWindow)
                    Assert.assertEquals(2,it.tabs.size)
                    if(page==1)Assert.assertSame(video,it.current!!.web)
                }
            }
        }
    }
    @Test fun overlayLifecycle(){
        ActivityScenario.launch(MainActivity::class.java).use{scenario->
            var granted=false
            scenario.onActivity{granted=it.allowed()}
            Assume.assumeTrue("Needs overlay and notification grants",granted)
            try{
                scenario.onActivity{it.showShade("black")}
                SystemClock.sleep(1200)
                scenario.onActivity{Assert.assertEquals("black",Shade.mode)}
            }finally{
                scenario.onActivity{it.stopService(Intent(it,Shade::class.java))}
            }
            SystemClock.sleep(500)
            scenario.onActivity{Assert.assertEquals("",Shade.mode)}
        }
    }
}
