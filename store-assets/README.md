# Store Assets — We're so Bach

Everything in this folder is ready to paste into App Store Connect and Google Play Console, or to deploy as static HTML. Anything labelled PLACEHOLDER needs a human to fill it in before submission.

## Files

| File | What it's for |
|---|---|
| `app-store-connect.md` | Every field for the Apple App Store 1.0 submission |
| `play-console.md` | Every field for the Google Play Console 1.0 submission |
| `privacy-policy.html` | Standalone privacy policy — host at `/privacy` |
| `terms-of-service.html` | Standalone TOS — host at `/terms` |
| `support.html` | Public support landing page with FAQ — host at `/support` |

The three HTML files are self-contained (no external CSS, no external fonts, no JS) and will drop onto Cloudflare Pages, GitHub Pages or any static host as-is.

---

## Human-input checklist (before hitting Submit)

### 1. Hosting — do this first, before opening App Store Connect

The store listings reference public URLs that have to exist before review.

- [ ] **Buy/claim the `weressobach.app` domain** (or pick the real final domain) and point it at a static host.
- [ ] **Deploy `privacy-policy.html`** → `https://weressobach.app/privacy`
- [ ] **Deploy `terms-of-service.html`** → `https://weressobach.app/terms`
- [ ] **Deploy `support.html`** → `https://weressobach.app/support` (and ideally also `https://support.weressobach.app`)
- [ ] **Create a marketing landing page** → `https://weressobach.app` (can be as simple as a single screenshot + download buttons)
- [ ] **Create the `jared.e.tan@gmail.com` mailbox** (or forward — Fastmail, Google Workspace, Cloudflare Email Routing all fine) and verify it receives mail.

If any of the URLs above change, update:
- `app-store-connect.md` → Support URL, Marketing URL, Privacy Policy URL
- `play-console.md` → Email, Website, Privacy policy URL
- All three HTML files → `jared.e.tan@gmail.com` references

### 2. Apple App Store Connect

- [ ] **Apple Developer Program membership** is active (US$99/yr) under `jared.e.tan@gmail.com`.
- [ ] Create the app record in App Store Connect with bundle ID `com.weressobach.app`.
- [ ] **Demo account for Apple reviewer** — create a Supabase user (e.g. `apple-review@weressobach.app` / generated password) and pre-join it to a seeded "Reviewer Demo Trip". Paste the creds into the Demo Account block in `app-store-connect.md` before submitting.
- [ ] **Phone number** for App Review Information — paste Jared's real contact phone.
- [ ] **Screenshots** — design task, not in this folder. Required sizes: 6.7" iPhone (1290x2796), 6.1" iPhone (1179x2556), 12.9" iPad (2048x2732). Minimum 2 screenshots per device size for 1.0.
- [ ] **App preview video** — optional, skip for 1.0.
- [ ] **App icon** — 1024x1024 PNG without alpha, design task.
- [ ] **Age rating questionnaire** — answers pre-specified in `app-store-connect.md` § Age Rating. Select them one-by-one in the ASC UI; the combination is designed to land on 17+.
- [ ] **Export Compliance** — answer "Uses encryption" → "Only exempt encryption" → tick the annual self-classification box.
- [ ] **Paste description / keywords / etc.** from `app-store-connect.md`.
- [ ] **Build** — upload a 1.0 TestFlight build from Xcode / Fastlane, wait for processing, attach it to the version.

### 3. Google Play Console

- [ ] **Google Play Developer account** is active (US$25 one-time) under `jared.e.tan@gmail.com`.
- [ ] Create the app in Play Console with package name `com.weressobach.app`.
- [ ] **Demo account for Play reviewer** — same credentials as the Apple reviewer demo account is fine; paste into `play-console.md` § App Access.
- [ ] **Screenshots** — design task. Required: phone (min 2, max 8); optional but recommended: 7" and 10" tablet.
- [ ] **Feature graphic** — 1024x500 PNG/JPG, design task.
- [ ] **App icon** — 512x512 PNG, design task.
- [ ] **Content rating IARC questionnaire** — answers pre-specified in `play-console.md` § Content Rating. Click through and submit.
- [ ] **Data Safety form** — answers pre-specified in `play-console.md` § Data Safety. Re-check carefully, Play audits this.
- [ ] **App Signing** — use Play App Signing with the existing `release.keystore` upload key.
- [ ] **Production release** — upload the signed AAB built with `./gradlew composeApp:bundleRelease`.

### 4. Optional — not strictly required for 1.0

- [ ] Create `privacy@weressobach.app` alias in addition to `support@` (EU/CA privacy requests sometimes expect a dedicated address).
- [ ] Register as a sole-proprietor or LLC so the developer name shown on the store is a business, not just "Jared Tan". Both stores accept individual developer accounts, but a business account is more polished.
- [ ] Add a Google Play Store and Apple App Store badge to the marketing site once both are live.

---

## What NOT to touch

- Age rating questionnaire answers are designed to land on **17+ / Mature 17+ / PEGI 18**. Don't answer "no alcohol" to try to lower the rating — Apple and Google will catch it on review and reject the app, which costs weeks.
- Claims in the description are honest (drawn from the actual shipped screens). Don't add Apple Sign-In, Google Sign-In, push notifications, offline mode, or payments to the copy — none of those are shipped in 1.0.
- Don't mention how the app was built (the discord/Claude pipeline) anywhere in the store listing, support page or privacy policy. It's irrelevant to the user and muddles the product story.

---

## Update log

- **2026-04-19** — initial draft. All HTML dated "Last updated: April 19, 2026". When copy changes, update that date in each HTML file and bump the "What's New" text in `app-store-connect.md` / release notes in `play-console.md`.
