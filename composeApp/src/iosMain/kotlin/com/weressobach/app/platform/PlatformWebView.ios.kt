package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.interop.UIKitView
import com.weressobach.app.model.Venue
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.WebKit.WKWebView

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Composable
actual fun PlatformWebView(url: String, modifier: Modifier) {
    UIKitView(
        factory = {
            val webView = WKWebView()
            val nsUrl = NSURL(string = url)
            if (nsUrl != null) {
                webView.loadRequest(NSURLRequest(uRL = nsUrl))
            }
            webView
        },
        modifier = modifier
    )
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Composable
actual fun PlatformWebViewHtml(html: String, modifier: Modifier) {
    UIKitView(
        factory = {
            val webView = WKWebView()
            // Use https base URL so external CDN resources (Leaflet JS/CSS) can load
            webView.loadHTMLString(html, baseURL = NSURL(string = "https://localhost"))
            webView
        },
        modifier = modifier
    )
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
@Composable
actual fun PlatformMapView(venues: List<Venue>, modifier: Modifier) {
    PlatformWebViewHtml(html = buildLeafletHtml(venues), modifier = modifier)
}
