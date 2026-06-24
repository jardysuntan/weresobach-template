# Maestro E2E flows for WereSoBach

YAML-based UI tests that drive the iOS app through the simulator. Use these
to gate the manual-add-event path (the fallback for when the AI Doc-import
misses an activity).

## One-time setup

The brew cask `maestro` is a different tool (runmaestro.ai). Install the
mobile test framework via the official curl installer or the versioned tap:

```bash
# Recommended — official installer (puts the binary in ~/.maestro/bin)
curl -Ls "https://get.maestro.mobile.dev" | bash
# Then add ~/.maestro/bin to PATH:
echo 'export PATH="$HOME/.maestro/bin:$PATH"' >> ~/.zshrc && exec zsh

# OR — pin a version through brew
brew tap mobile-dev-inc/tap   # already tapped on this machine
brew install mobile-dev-inc/tap/maestro@1.38
```

Then make sure an iOS simulator is booted with the WereSoBach app installed
and at least one trip loaded:

```bash
# 1. Boot a sim
xcrun simctl boot "iPhone 17 Pro Max"
open -a Simulator

# 2. Build + install (from project root)
cd /Users/jaredtanpersonal/Projects/discord-claude-bot-apps/WereSoBach
./gradlew :composeApp:linkDebugFrameworkIosSimulatorArm64
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -destination "generic/platform=iOS Simulator" \
  -derivedDataPath build/ios \
  build
xcrun simctl install booted \
  build/ios/Build/Products/Debug-iphonesimulator/iosApp.app

# 3. Open the app on a trip you can edit (one-time manual setup)
xcrun simctl launch booted com.weressobach.app
```

## Run

```bash
# Single flow
maestro test .maestro/admin_add_event.yaml

# All flows
maestro test .maestro/

# AI flow only — requires the bridge running on localhost:8100
maestro test .maestro/quick_add_ai.yaml
```

## Flow inventory

| File | Path | Bridge required? |
| --- | --- | --- |
| `admin_add_event.yaml` | Settings → Trip Setup → Itinerary → +Add → save | No — pure Supabase write |
| `quick_add_ai.yaml` | Itinerary → sparkle "+" → free text → review | **Yes** — calls `/api/v1/extract` |
| `olympics_award_solo.yaml` | Games → Award Places → assert leaderboard | No |
| `olympics_team_award.yaml` | Games → Manage teams → Award → assert team mode | No |
| `trip_details_edit.yaml` | Settings → Trip Setup → Trip details → save punishment text | No |
| `venues_add.yaml` | Settings → Trip Setup → Venues → +Add nightclub | No |
| `crew_full_edit.yaml` | Settings → Trip Setup → Crew → +Add (full fields) | No |
| `housing_add.yaml` | Settings → Trip Setup → Housing → +Add | No |
| `decisions_add.yaml` | Settings → Trip Setup → Decisions → +Add | No |
| `games_team_contest_create.yaml` | Settings → Trip Setup → Games → +Add team contest | No |

## ⚠️ Known limitation — Compose-iOS accessibility

As of 2026-05-03, the iOS build doesn't push Compose `Text` content to
`UIAccessibility`, so `maestro hierarchy` only sees system status-bar elements.
Every Maestro `tapOn: "<text>"` matcher fails because none of our UI is
accessible.

**Workarounds:**
1. Wait for Compose Multiplatform to enable iOS accessibility by default (it's
   experimental in 1.7.x; we're on 1.6.x).
2. Sprinkle `Modifier.semantics { contentDescription = "..." }` on every key
   button/icon — works but is invasive.
3. Use the existing OCR harness at `tests/ui-smoke/` for full-trip smoke
   tests until then. It bypasses UIA entirely (screenshots + tesseract +
   cliclick coords).

The flows here are still useful as living documentation of the manual happy
paths and will go green the moment accessibility is enabled.

## Why Maestro instead of XCUITest?

The existing `tests/ui-smoke/` harness uses simctl + tesseract OCR + cliclick
to drive the sim. That works for full-trip smoke (it commits to Supabase
between launches), but Maestro is the right tool for narrow flow tests where
we want to assert UI state without the OCR fragility. Both can coexist.

## Notes

- Maestro on iOS uses `text:` matchers against accessibility labels. Compose
  Multiplatform pushes `contentDescription` to UIAccessibility on iOS, so
  icon buttons (e.g. the sparkle "+") are findable by their content desc.
- The `quick_add_ai.yaml` flow fails closed if the bridge isn't running —
  that's intentional. It's the integration test for the AI pipeline.
- After running, screenshots and logs land in `~/.maestro/tests/<runId>/`.
