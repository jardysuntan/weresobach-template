# Google Play Console Listing — We're so Bach

Copy each field below directly into the Play Console. Character counts have been pre-checked.

---

## App Details

**App Name** (30 char max)
```
We're so Bach
```

**Package Name**
```
com.weressobach.app
```

**Default Language**
```
English (United States) – en-US
```

---

## Store Listing

### Short Description (80 char max)
```
Plan the whole group trip in one place — itinerary, rooms, golf, updates, games.
```
80 / 80 characters.

### Full Description (4000 char max)
```
We're so Bach is the group trip app for people who actually plan the trip. Bachelor weekends, bachelorette getaways, golf buddies trips, annual guys' weekends — if a group of friends is going somewhere together, this is the one place every detail lives.

Create a trip, invite your crew with a join code, and everyone lands on the same itinerary, the same house, the same tee times, and the same group feed of updates. No more screenshots of screenshots in four different threads.

FEATURES

Itinerary with a live map
- Every event grouped by day, with times, locations and notes
- Interactive map with a pin for every venue

Golf
- Track multiple rounds, tee times and foursomes
- Full 18-hole digital scorecard that syncs live across the group

Housing
- Room assignments, check-in and check-out dates, amenities and notes

Crew
- Profiles for every guest — avatars, arrival and departure dates, social handles

Updates feed
- Share photos and updates privately with just the trip

Game night that runs itself
- Sixteen timed group challenges that auto-reveal on a schedule
- Contests and leaderboards
- Superlatives voting
- Anonymous confessions board
- Rock-paper-scissors tournament bracket

Home dashboard
- Countdown to departure
- Quick links to whatever is happening next

HOW IT WORKS

1. Create a trip and get a join code.
2. Share the code with your group. They sign up and tap Join.
3. Everyone sees the same itinerary, housing, golf rounds and updates in real time.

Works on Android, iPhone and the web — everyone in the group can actually participate.

WHAT WE DON'T DO

- No ads
- No third-party trackers
- No selling your data
- No algorithmic feed — you only see what your trip posts

Your trip data is stored on Supabase (hosted in the US) and visible only to members of your trip.

DRINK RESPONSIBLY

We're so Bach includes optional group drinking games and a drink tracker. These features are intended for adults who have chosen to participate. Please drink responsibly, know your limits, and never drink and drive.

SUPPORT

Questions, feature requests, or need to delete your account? Email jared.e.tan@gmail.com.
```
~2,230 characters.

---

## Graphics

Assets required by the Play Console (not included in this folder — design task):

- App icon: 512 x 512 PNG, 32-bit
- Feature graphic: 1024 x 500 PNG/JPG
- Phone screenshots: 2–8, 16:9 or 9:16, min 320 px
- 7-inch tablet screenshots: 2–8 (optional but recommended)
- 10-inch tablet screenshots: 2–8 (optional but recommended)

---

## Categorization

- **App category**: `Lifestyle`
- **Tags**: `Travel & Local`, `Social`, `Sports`
- **Email**: `jared.e.tan@gmail.com` *(PLACEHOLDER — foreman to set real mailbox)*
- **Phone**: *(optional — leave blank)*
- **Website**: `https://weressobach.app` *(PLACEHOLDER)*
- **Privacy policy**: `https://weressobach.app/privacy` *(PLACEHOLDER — use `privacy-policy.html`)*

---

## Content Rating — IARC Questionnaire

Answer the IARC questionnaire as follows. Category chosen: **Social Networking / Communication** (not Games).

| Question | Answer |
|---|---|
| Does the app contain violence? | No |
| Does the app contain sexual content or nudity? | No |
| Does the app contain references to or depictions of **alcohol**, tobacco or drugs? | **Yes — alcohol** |
| Does the app include or encourage the use of alcohol? | **Yes** (includes group drinking challenges and a drink counter as opt-in features) |
| Does the app contain profanity or crude humor? | **Yes, mild** (user-generated content in the Updates feed and Confessions board) |
| Does the app contain horror or fear content? | No |
| Does the app simulate gambling with real money? | No |
| Does the app allow purchases using real currency? | No |
| Does the app share the user's physical location with other users? | No |
| Does the app allow users to interact or exchange content with other users? | **Yes** — trip-scoped only; no public feed; users must know a 6-character join code to enter a trip |
| Does the app allow users to share their personal information with other users? | No (only profile fields the user opts to add — nickname, avatar, Instagram handle) |

Expected IARC outcomes:
- **ESRB**: Mature 17+
- **PEGI**: 18
- **USK**: 16
- **IARC generic**: 18+

This is intentional given the alcohol content. Do not attempt to reduce the rating by hiding the drinking features — Google will catch it on review and reject the app.

---

## Target Audience and Content

- **Target age group**: `18 and older` (only)
- **Appeal to children**: `No`
- **Ads**: `No, my app does not contain ads`

---

## Data Safety — Play Console Form

### Data collection and security

- **Does your app collect or share any of the required user data types?** `Yes`
- **Is all of the user data collected by your app encrypted in transit?** `Yes` (HTTPS to Supabase)
- **Do you provide a way for users to request that their data is deleted?** `Yes` — in-app Settings and by email to `jared.e.tan@gmail.com`

### Data types collected

| Data Type | Collected | Shared | Optional / Required | Purpose | Why |
|---|---|---|---|---|---|
| **Personal info → Email address** | Yes | No | Required | Account management | Needed to sign in and recover the account |
| **Personal info → Name** | Yes | No | Optional | App functionality | User-provided display name on profile |
| **Personal info → User IDs** | Yes | No | Required | Account management | Supabase-issued UUID |
| **Photos and videos → Photos** | Yes | No | Optional | App functionality | Users can attach photos to trip updates |
| **Messages → Other in-app messages** | Yes | No | Optional | App functionality | Trip updates and confessions visible only to trip members |
| **App activity → Other user-generated content** | Yes | No | Optional | App functionality | Golf scores, game submissions, superlatives votes |
| **App info and performance → Crash logs** | Yes | No | Optional | Analytics | Only when the user opts in via the OS crash-sharing dialog |
| **App info and performance → Diagnostics** | No | — | — | — | — |
| **Location (any)** | No | — | — | — | — |
| **Financial info** | No | — | — | — | — |
| **Health and fitness** | No | — | — | — | — |
| **Contacts** | No | — | — | — | — |
| **Web browsing history** | No | — | — | — | — |
| **Device or other IDs** | No | — | — | — | — |

All "Collected" data above is stored in Supabase (US). Nothing is sold or shared with third parties.

---

## App Access

- **All functionality is available without restrictions** → No.
- **All or some functionality is restricted**:
  - Reason: account sign-in is required to see any trip data.
  - Provide reviewer credentials under "Instructions".

**Reviewer Instructions**
```
Sign in with the demo account below. The account is pre-joined to a sample trip called "Reviewer Demo Trip" so all screens are populated.

Email:    PLACEHOLDER — foreman to create a demo Supabase user
Password: PLACEHOLDER

To create your own trip, tap the + button on the trip list. To join a trip, use the "Join with code" button.
```

---

## Ads

- **Does your app contain ads?** `No`

---

## Government Apps

- **Is your app a government app?** `No`

---

## Financial Features

- **Does your app have financial features?** `No`

---

## Release — Production

- Release name: `1.0 (initial release)`
- Release notes (en-US, 500 char max):

```
Welcome to We're so Bach 1.0.
- Multi-trip support
- Itinerary with interactive venue map
- Golf rounds and a live 18-hole scorecard
- Housing, crew and real-time updates
- Sixteen auto-scheduled group games, contests, superlatives, confessions, RPS tournament
- Free on Android, iPhone and web
Questions? jared.e.tan@gmail.com
```
