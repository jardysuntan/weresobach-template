package com.weressobach.app.platform

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import com.weressobach.app.model.Venue
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.toJsString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@JsFun("(url) => window.open(url, '_blank')")
private external fun jsWindowOpen(url: JsString): JsAny?

@JsFun("""(id, html) => {
    let container = document.getElementById(id);
    if (container) {
        container.innerHTML = '';
        const iframe = document.createElement('iframe');
        iframe.style.width = '100%';
        iframe.style.height = '100%';
        iframe.style.border = 'none';
        iframe.style.borderRadius = '12px';
        iframe.srcdoc = html;
        container.appendChild(iframe);
    }
}""")
private external fun jsLoadHtml(id: JsString, html: JsString): JsAny?

@JsFun("""(containerId, venuesJson) => {
    var container = document.getElementById(containerId);
    if (!container) return;
    container.innerHTML = '';

    var mapDiv = document.createElement('div');
    mapDiv.id = containerId + '-map';
    mapDiv.style.width = '100%';
    mapDiv.style.height = '100%';
    container.appendChild(mapDiv);

    var venues = JSON.parse(venuesJson);
    var wc = venues.filter(function(v) { return v.latitude != null && v.longitude != null; });
    if (wc.length === 0) {
        mapDiv.innerHTML = '<p style="text-align:center;padding:20px;color:#888;font-family:sans-serif;">No venues with coordinates</p>';
        return;
    }

    function initMap() {
        var cLat = 0, cLng = 0;
        wc.forEach(function(v) { cLat += v.latitude; cLng += v.longitude; });
        cLat /= wc.length;
        cLng /= wc.length;

        var map = L.map(containerId + '-map', { zoomControl: true, attributionControl: true })
                   .setView([cLat, cLng], 12);
        L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
            attribution: '\u00a9 OSM', maxZoom: 19, crossOrigin: true
        }).addTo(map);

        var colors = {golf_course:'#2e7d32',hotel:'#1565c0',restaurant:'#e65100',dayclub:'#f9a825',nightclub:'#7b1fa2'};
        var labels = {golf_course:'Golf',hotel:'Hotel',restaurant:'Dinner',dayclub:'Dayclub',nightclub:'Club'};
        var bounds = [];

        wc.forEach(function(v) {
            var c = colors[v.type] || '#757575';
            var i = (v.name || '?').charAt(0).toUpperCase();
            var label = labels[v.type] || '';
            var badge = '';
            if (v.selected) badge = '<br><span style="background:#00897b;color:#fff;padding:1px 6px;border-radius:4px;font-size:10px;">Selected</span>';
            else if (v.shortlisted) badge = '<br><span style="background:#f9a825;color:#333;padding:1px 6px;border-radius:4px;font-size:10px;">Shortlisted</span>';
            var n = (v.name || '').replace(/</g, '\u0026lt;').replace(/>/g, '\u0026gt;');
            var a = (v.address || '').replace(/</g, '\u0026lt;').replace(/>/g, '\u0026gt;');

            L.marker([v.latitude, v.longitude], {
                icon: L.divIcon({
                    className: '',
                    html: '<div style="background:'+c+';width:28px;height:28px;border-radius:50%;display:flex;align-items:center;justify-content:center;color:#fff;font-size:13px;font-weight:700;box-shadow:0 2px 6px rgba(0,0,0,0.35);border:2px solid #fff;">'+i+'</div>',
                    iconSize: [28, 28],
                    iconAnchor: [14, 14],
                    popupAnchor: [0, -16]
                })
            }).addTo(map)
              .bindPopup('<div style="font-family:-apple-system,sans-serif;"><b style="font-size:13px;">'+n+'</b><br><span style="font-size:11px;color:#888;">'+label+'</span><br><span style="font-size:11px;color:#666;">'+a+'</span>'+badge+'</div>', {closeButton:false});

            bounds.push([v.latitude, v.longitude]);
        });

        if (bounds.length > 0) {
            map.fitBounds(bounds, {padding:[30,30], maxZoom:14});
        }
        new ResizeObserver(function() { map.invalidateSize(); }).observe(container);
    }

    if (window.L && document.querySelector('link[href*="leaflet"]')) {
        setTimeout(initMap, 200);
    } else {
        var cssReady = false, jsReady = false;
        function tryInit() { if (cssReady && jsReady) setTimeout(initMap, 100); }
        if (!document.querySelector('link[href*="leaflet"]')) {
            var link = document.createElement('link');
            link.rel = 'stylesheet';
            link.href = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.css';
            link.onload = function() { cssReady = true; tryInit(); };
            document.head.appendChild(link);
        } else { cssReady = true; }
        if (!window.L) {
            var s = document.createElement('script');
            s.src = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.js';
            s.onload = function() { jsReady = true; tryInit(); };
            document.head.appendChild(s);
        } else { jsReady = true; tryInit(); }
    }
}""")
private external fun jsCreateMap(containerId: JsString, venuesJson: JsString): JsAny?

@JsFun("""(id) => {
    let container = document.getElementById(id);
    if (!container) {
        container = document.createElement('div');
        container.id = id;
        container.style.position = 'fixed';
        container.style.zIndex = '10000';
        container.style.overflow = 'hidden';
        container.style.borderRadius = '12px';
        container.style.pointerEvents = 'auto';
        document.body.appendChild(container);
    }
    return container;
}""")
private external fun jsEnsureContainer(id: JsString): JsAny?

@JsFun("""(id, top, left, width, height) => {
    var container = document.getElementById(id);
    if (container) {
        container.style.top = top + 'px';
        container.style.left = left + 'px';
        container.style.width = width + 'px';
        container.style.height = height + 'px';
    }
}""")
private external fun jsPositionContainer(id: JsString, top: Float, left: Float, width: Float, height: Float): JsAny?

@JsFun("""(id) => {
    const container = document.getElementById(id);
    if (container) container.remove();
}""")
private external fun jsRemoveContainer(id: JsString): JsAny?

@JsFun("() => window.devicePixelRatio || 1.0")
private external fun jsDevicePixelRatio(): Double

private var webViewCounter = 0

@Composable
actual fun PlatformWebView(url: String, modifier: Modifier) {
    LaunchedEffect(url) {
        jsWindowOpen(url.toJsString())
    }
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Opened in a new browser tab",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
actual fun PlatformWebViewHtml(html: String, modifier: Modifier) {
    val containerId = remember { "webview-container-${webViewCounter++}" }

    LaunchedEffect(html, containerId) {
        jsEnsureContainer(containerId.toJsString())
        jsLoadHtml(containerId.toJsString(), html.toJsString())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                val dpr = jsDevicePixelRatio().toFloat()
                jsPositionContainer(
                    containerId.toJsString(),
                    position.y / dpr,
                    position.x / dpr,
                    size.width.toFloat() / dpr,
                    size.height.toFloat() / dpr
                )
            }
    ) {
        DisposableEffect(containerId) {
            onDispose {
                jsRemoveContainer(containerId.toJsString())
            }
        }
    }
}

@Composable
actual fun PlatformMapView(venues: List<Venue>, modifier: Modifier) {
    val containerId = remember { "map-container-${webViewCounter++}" }
    val venuesJson = remember(venues) {
        Json.encodeToString(venues)
    }

    LaunchedEffect(venuesJson, containerId) {
        jsEnsureContainer(containerId.toJsString())
        jsCreateMap(containerId.toJsString(), venuesJson.toJsString())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                val dpr = jsDevicePixelRatio().toFloat()
                jsPositionContainer(
                    containerId.toJsString(),
                    position.y / dpr,
                    position.x / dpr,
                    size.width.toFloat() / dpr,
                    size.height.toFloat() / dpr
                )
            }
    ) {
        DisposableEffect(containerId) {
            onDispose {
                jsRemoveContainer(containerId.toJsString())
            }
        }
    }
}
