package com.mediaassistant.app

import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.viewinterop.AndroidView

@Composable fun DestinationIcon(index:Int){
    if(index==3)Icon(painterResource(R.drawable.globe),null)
    else Text(listOf("⌂","▶","♫","","⚙")[index],style=MaterialTheme.typography.titleLarge)
}

@Composable fun MainActivity.BlackButton(){
    IconButton({activate("black")}){
        Icon(painterResource(R.drawable.moon),t("Black screen","黑屏聆听"))
    }
}

fun MainActivity.pageWidth()=get("pageWidth").toIntOrNull()?.coerceIn(320,1600)
    ?: if(on("largeLandscape"))1600 else 480

@Composable fun MainActivity.WidthControl(){
    var width by remember(pageWidth()){mutableFloatStateOf(pageWidth().toFloat())}
    Row(verticalAlignment=Alignment.CenterVertically){
        Text(t("Width","宽度")+" ${width.toInt()} dp")
        Slider(width,{width=it},Modifier.weight(1f),valueRange=320f..1600f,
            onValueChangeFinished={put("pageWidth",width.toInt().toString())})
    }
}

private fun MainActivity.searchHome()=engines[get("engine")] ?: engines.getValue("DuckDuckGo")

fun MainActivity.createReadingView():WebView =
    WebView(this).apply {
        settings.allowFileAccess=false
        settings.allowContentAccess=false
        settings.javaScriptEnabled=!on("noJS")
        settings.domStorageEnabled=true
        settings.mediaPlaybackRequiresUserGesture=true
        webViewClient=object:WebViewClient(){
            override fun shouldOverrideUrlLoading(view:WebView,request:WebResourceRequest)=
                host(request.url.toString()).isEmpty()
            override fun onRenderProcessGone(view:WebView,detail:RenderProcessGoneDetail):Boolean{
                reading=null
                if(page==7){page=0}
                (view.parent as? android.view.ViewGroup)?.removeView(view)
                view.destroy()
                return true
            }
        }
        loadUrl(searchHome())
    }

@Composable fun MainActivity.ReadingPage(){
    val web=reading
    if(web==null){Text(t("WebView unavailable","浏览器不可用"));return}
    var input by remember{mutableStateOf(web.url.orEmpty())}
    var editing by remember{mutableStateOf(false)}
    val focus=LocalFocusManager.current
    var canBack by remember(web){mutableStateOf(web.canGoBack())}
    fun go(){
        val url=address(input,get("engine"))
        if(url==null){note(t("Use HTTPS","请输入 HTTPS 网址"));return}
        focus.clearFocus()
        web.loadUrl(url)
    }
    DisposableEffect(web){
        web.settings.javaScriptEnabled=!on("noJS")
        web.webChromeClient=object:WebChromeClient(){
            override fun onProgressChanged(view:WebView,progress:Int){
                canBack=view.canGoBack()
                if(progress==100 && !editing)view.url?.let{input=it}
            }
        }
        web.onResume()
        onDispose{if(reading===web){web.webChromeClient=null;web.onPause()}}
    }
    BackHandler{if(web.canGoBack())web.goBack() else page=0}
    Column(Modifier.fillMaxSize()){
        Row(verticalAlignment=Alignment.CenterVertically){
            IconButton({focus.clearFocus();web.loadUrl(searchHome())}){
                Icon(painterResource(R.drawable.web_home),t("Home","首页"))
            }
            IconButton({focus.clearFocus();web.goBack()},enabled=canBack){
                Icon(painterResource(R.drawable.web_back),t("Back","后退"))
            }
            IconButton({focus.clearFocus();web.reload()}){
                Icon(painterResource(R.drawable.web_refresh),t("Refresh","刷新"))
            }
            Spacer(Modifier.weight(1f))
            BlackButton()
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            OutlinedTextField(input,{input=it},Modifier.weight(1f).onFocusChanged{editing=it.isFocused},singleLine=true,
                placeholder={Text(t("Search or URL","搜索或输入网址"))},
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Go),
                keyboardActions=KeyboardActions(onGo={go()}))
            IconButton({go()}){Icon(painterResource(R.drawable.web_go),t("Go","前往"))}
        }
        AndroidView({web},Modifier.fillMaxSize())
    }
}
