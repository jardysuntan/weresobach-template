# WereSoBach

Kotlin Multiplatform (Compose Multiplatform) project.

## Package
`com.weressobach.app`

## Targets
- Android (composeApp)
- iOS (iosApp, via Xcode)
- Web/WASM (composeApp wasmJs)

## Build commands
- Android: `./gradlew composeApp:installDebug`
- iOS framework: `./gradlew composeApp:linkDebugFrameworkIosSimulatorArm64`
- Web: `./gradlew composeApp:wasmJsBrowserDistribution`

## Architecture
- Shared UI in `composeApp/src/commonMain/` using Compose Multiplatform
- Platform-specific code in `androidMain/`, `iosMain/`, `wasmJsMain/`
- Use `expect`/`actual` for platform APIs

## iOS Widget Extension
- Location: `iosApp/WidgetExtension/`
- Pure SwiftUI + WidgetKit (NOT Compose — widgets can't use Compose)
- Can `import ComposeApp` to access shared KMP framework for data/logic
- Entry point: `WidgetExtensionBundle.swift`, widget code: `AppWidget.swift`

## UI Rules
- Do NOT use emoji characters (Unicode emoji) in UI text — they render as broken boxes on the Web (WASM) target. Use Material Icons from `androidx.compose.material.icons.Icons` instead.

## Supabase
- Schema and seed data live in `supabase/schema.sql` and `supabase/seed.sql`
- **To run SQL against the live database**, use: `python /Users/jaredtanpersonal/bots/discord-claude-bridge/run_supabase_sql.py "<SQL>"`
- Always update BOTH the local SQL files AND run the SQL against the live database
- For schema changes: edit `schema.sql` AND run `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` via the script
- For data changes: edit `seed.sql` AND run the `UPDATE`/`INSERT` via the script
- **Never tell users to go to the Supabase dashboard or run SQL manually** — do it directly

## Maps (Leaflet.js in WebView)
Maps use Leaflet.js rendered inside `PlatformWebViewHtml` (the expect/actual WebView wrapper).
**NEVER load Leaflet JS/CSS from a CDN** — WebViews on iOS and web block external resource loading.
The Leaflet CSS is inlined in a `<style>` tag and the JS is stored as gzip+base64 in `platform/LeafletBundle.kt`, decoded in-browser.
See `ItineraryScreen.kt` `buildLeafletHtml()` for the working implementation.

## Keyboard / IME insets — required pattern for every screen

There are TWO sides to this — get either wrong and you see a keyboard-height
gap between the focused field and the keyboard.

### iOS side (SwiftUI host)
`iosApp/iosApp/ContentView.swift` MUST opt the ComposeView out of BOTH
`.container` AND `.keyboard` safe areas:
```swift
ComposeView()
    .ignoresSafeArea(.container, edges: .all)
    .ignoresSafeArea(.keyboard, edges: .bottom)
```
Without `.ignoresSafeArea(.keyboard)`, SwiftUI auto-shrinks the ComposeView's
frame by the keyboard inset AND Compose's `Modifier.imePadding()` adds it
again inside → double padding. This was the root cause of the bug we kept
hitting on 2026-05-13.

### Compose side (cross-platform)
The root `Box` in `App.kt` applies `Modifier.imePadding()` exactly once.
That is the **single source of keyboard avoidance** for the whole app.

When adding a NEW screen with text inputs, follow this exactly:

- The screen's root `Column` / `Box` uses
  `.windowInsetsPadding(WindowInsets.safeDrawingNoIme)` (helper in
  `composeApp/.../ui/WindowInsetsExt.kt`). NEVER use
  `WindowInsets.safeDrawing` directly — it includes the IME inset and
  double-pads.
- The screen does **NOT** add its own `.imePadding()`. The root Box already
  handles it.
- If the screen wraps content in a `Scaffold`, pass
  `contentWindowInsets = WindowInsets.safeDrawingNoIme` to the `Scaffold` —
  Scaffold defaults to `safeDrawing` which would double-pad.

The only exceptions are popup-window roots: `ModalBottomSheet` and any
content that renders in its own `Popup`/`Dialog` window (e.g.
`QuickAddSheets`, `PointLadderEditorSheet`, `AddOrEditGameSheet`). These are
outside the root `Box`'s scope and DO need their own `Modifier.imePadding()`.

### Android note
The Compose-side pattern (root imePadding + screen-level `safeDrawingNoIme`)
works identically on Android — `imePadding`, `safeDrawing`, and `WindowInsets`
are common APIs. The SwiftUI-side fix is iOS-only and doesn't apply.
Android's gesture-nav bottom inset is preserved by `safeDrawingNoIme` (which
is `safeDrawing.exclude(ime)`) — when the keyboard is down, the helper
returns the nav-bar inset; when the keyboard is up, ime fully absorbs it.

## Decisions
(Claude will append notes here)

### 2026-05-25 — Pivot to web (PWA) distribution + dual-branch model
After a second Apple 4.3(b) "saturated drinking-game category" rejection,
we paused App Store submission and shifted primary distribution to the
wasmJs build on Cloudflare Pages. The wasmJs `resources/` directory now
ships a PWA manifest + apple-touch-icon + iOS install meta tags so
"Add to Home Screen" gives an app-like launcher.

**Two deployment targets, two git branches:**

| Branch  | Pages project       | URL                              | Purpose                                                                 |
|---------|---------------------|----------------------------------|-------------------------------------------------------------------------|
| `main`  | `weresobach-app`    | https://weresobach-app.pages.dev | Generic multi-trip platform. All reusable features land here.           |
| `yangzi`| `yangzihesobach`    | https://yangzihesobach.pages.dev | Spike build for the Yangzi trip — custom pre-loaded content, story page, theming, possibly one-off UI. |

**Workflow:**
- Yangzi-specific work → commit on `yangzi` → rebuild + `npx wrangler pages deploy composeApp/build/dist/wasmJs/productionExecutable --project-name=yangzihesobach --branch=yangzi`
- Generic improvements → commit on `main` → deploy to `weresobach-app` → periodically `git checkout yangzi && git merge main` to keep the Yangzi build current
- Avoid `if (tripId == "yangzi")` branching in commonMain; isolate one-off
  code in a clearly named subdir/module so the eventual audit-and-lift
  back into `main` is mechanical, not archaeology.

**Spike-then-stabilize intent:** the `yangzi` branch is a learning vehicle,
not a permanent fork. Once the Yangzi trip ships, we audit `git diff main..yangzi`
together: each piece becomes "generalize and merge to main as a configurable
trip-level feature," "keep yangzi-only / retire after the trip," or "scrap."
Drift is the main risk — merge `main → yangzi` regularly to mitigate.

**Build command (both branches):** `./gradlew composeApp:wasmJsBrowserDistribution`
outputs to `composeApp/build/dist/wasmJs/productionExecutable/`.
