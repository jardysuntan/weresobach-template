package com.weressobach.app.platform

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.weressobach.app.model.Venue

@Composable
actual fun PlatformWebView(url: String, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = false
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                loadUrl(url)
            }
        },
        modifier = modifier
    )
}

@Composable
actual fun PlatformWebViewHtml(html: String, modifier: Modifier) {
    AndroidView(
        factory = { context ->
            WebView(context).apply {
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): Boolean = false
                }
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                loadDataWithBaseURL("https://localhost/", html, "text/html", "UTF-8", null)
            }
        },
        modifier = modifier
    )
}

@Composable
actual fun PlatformMapView(venues: List<Venue>, modifier: Modifier) {
    // Android WebView's loadDataWithBaseURL doesn't resolve height:100% properly.
    // Inject a script to set the map height from window.innerHeight before Leaflet inits.
    val html = buildLeafletHtml(venues).replace(
        "<div id=\"map\"></div>",
        "<div id=\"map\"></div><script>document.getElementById('map').style.height=window.innerHeight+'px';</script>"
    )
    PlatformWebViewHtml(html = html, modifier = modifier)
}
