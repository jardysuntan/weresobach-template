package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.weressobach.app.model.Venue

@Composable
expect fun PlatformWebView(url: String, modifier: Modifier = Modifier)

@Composable
expect fun PlatformWebViewHtml(html: String, modifier: Modifier = Modifier)

@Composable
expect fun PlatformMapView(venues: List<Venue>, modifier: Modifier = Modifier)
