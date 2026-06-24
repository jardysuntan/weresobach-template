# We're so Bach

A group trip-planning app built with **Kotlin Multiplatform** and **Compose Multiplatform**, targeting Android, iOS, and Web from a single codebase.

Features real-time data sync via Supabase, interactive maps, golf scorecards, timed drinking challenges, and more.

> ### ⚠️ Read this first — configuration required
>
> **This is a template. It ships with NO working credentials and will not connect to a backend until you add your own.** Every API key, signing key, and account credential has been intentionally removed.
>
> To run it against your own data you need to:
>
> 1. **Create a Supabase project** at [supabase.com](https://supabase.com). Apply the SQL in [`/supabase/migrations`](supabase/migrations) (these set up the tables **and the Row Level Security policies** — don't skip them, RLS is what protects your data).
> 2. **Fill in your Supabase URL + `anon` public key** in three places — `composeApp/.../data/SupabaseConfig.kt`, `web-auth/index.html`, and `web-viewer/app.js`. The `anon` key is designed to ship in client apps and is safe to commit *as long as RLS is on*. **Never** commit a `service_role` key.
> 3. **(Optional) LLM trip-import** — the "import from a Google Doc" feature talks to a separate extraction bridge. Copy `BridgeConfig.template.kt` → `BridgeConfig.kt` (gitignored) and add your own bridge URL + token. Without it, the rest of the app works fine; only the Doc-import flow is disabled.
> 4. **(Optional) Release builds** — Android signing (`release.keystore`) and the Google Play service account are **not** included. Generate your own keystore to ship.
>
> Nothing here is wired to the original author's backend — you're starting from a clean slate.

## Features

- **Import a trip from a Google Doc** — paste a Doc URL, an LLM extracts guests / venues / events / housings / golf rounds. Golf-course names are resolved to canonical par + stroke-index data via [golfcourseapi.com](https://golfcourseapi.com), so the scorecard works on day one. A pre-commit "Last-mile checks" screen asks for any missing handicaps and surfaces synthetic-default fallbacks before anything writes to the database.
- **Itinerary** — date-grouped events with an interactive Leaflet map showing venue pins
- **Golf** — rounds, tee times, player pairings, and a full 18-hole scorecard with live score syncing. Per-player tee selection (color chips), gross/net toggle, real par + stroke index sourced from the public golfcourseapi.
- **Games** — 16 timed drinking challenges (auto-reveal on a schedule), contests & leaderboards, superlatives voting, anonymous confessions, rock-paper-scissors tournament
- **Housing** — room assignments, check-in/out dates, amenities
- **Crew** — guest profiles with Instagram links, avatars, arrival/departure dates
- **Home** — countdown timer, quick links to upcoming events

## Architecture

```
composeApp/src/
├── commonMain/            # Shared code (UI, models, networking)
│   ├── model/             # 19 data classes (Event, Venue, GolfScore, etc.)
│   ├── data/              # ConfigRepository, SupabaseRealtime, ChallengeScheduler
│   ├── ui/screens/        # 11 screens
│   ├── ui/components/     # Reusable widgets (cards, chips, avatars)
│   ├── ui/theme/          # Material 3 design system
│   ├── platform/          # expect/actual (maps, notifications, camera)
│   └── navigation/        # 6-tab bottom nav
├── androidMain/           # OkHttp, SharedPreferences, native WebView
├── iosMain/               # Darwin HTTP, UserDefaults, WKWebView
└── wasmJsMain/            # localStorage, DOM-based Leaflet maps
```

**State management:** Single `ConfigRepository` exposes `StateFlow<AppConfig>` — screens observe it directly, no ViewModels. Writes use optimistic UI updates with revert on failure.

**Real-time sync:** `SupabaseRealtime` opens a WebSocket listening to 13 Postgres tables. Any change triggers a config refresh across all connected clients.

## Tech Stack

| Layer | Technology |
|-------|-----------|
| UI | Compose Multiplatform (Material 3) |
| Networking | Ktor Client + Supabase REST API |
| Real-time | Supabase Realtime (WebSocket) |
| Serialization | Kotlin Serialization (JSON) |
| Maps | Leaflet.js (WebView on mobile, DOM on web) |
| State | Kotlin Coroutines + StateFlow |
| Storage | SharedPreferences / UserDefaults / localStorage |

## Running

**Android:**
```
./gradlew :composeApp:installDebug
```

**iOS:**
Open `iosApp/iosApp.xcodeproj` in Xcode and run on a simulator.

**Web:**
```
./gradlew :composeApp:wasmJsBrowserRun
```

## Testing approach

The original project was validated by an end-to-end smoke harness that drove the full import pipeline on a real iOS simulator:

```
google doc URL → LLM extract → golfcourseapi lookup
              → ImportCommitter writes to Supabase
              → repoint sim to fresh trip + relaunch
              → cliclick taps + simctl screenshots
              → tesseract OCR → assert canonical text appears
```

The harness used OCR-on-screenshot rather than Playwright/Maestro because Compose iOS paints to a single Skiko canvas — no DOM or accessibility tree to query. There was also a self-fix loop that re-ran the smoke on failure and invoked `claude -p` with a constrained tool allowlist to patch and re-test until green.

> The original test scripts are **not included** in this template — they were tightly coupled to the author's private backend and CI infrastructure (and hardcoded credentials). They're described here as a reference for how you might validate your own build.

## How It Was Built

This app was built entirely through natural language prompts using [discord-claude-app-builder](https://github.com/jardysuntan/discord-claude-app-builder) — a Discord bot that turns chat messages into working KMP apps via Claude.
