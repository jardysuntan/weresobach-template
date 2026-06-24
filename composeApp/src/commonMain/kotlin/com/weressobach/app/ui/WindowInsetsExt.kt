package com.weressobach.app.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable

// The root Box in App.kt applies Modifier.imePadding() — the single source of
// keyboard avoidance for the whole app. Screens that ALSO use
// WindowInsets.safeDrawing (which includes the IME inset) would double-pad.
// Use this helper instead: same status-bar / nav-bar / cutout coverage, but
// the IME is excluded so the root imePadding stays the only padding for the
// keyboard.
//
// NOTE: On iOS, the SwiftUI host MUST also opt out of keyboard avoidance with
// `.ignoresSafeArea(.keyboard, edges: .bottom)` (see iosApp/ContentView.swift)
// — otherwise SwiftUI shrinks the ComposeView for the keyboard AND Compose's
// imePadding inside also pads, producing the same double-padding bug.
val WindowInsets.Companion.safeDrawingNoIme: WindowInsets
    @Composable get() = safeDrawing.exclude(ime)
