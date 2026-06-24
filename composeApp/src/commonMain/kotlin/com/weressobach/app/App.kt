package com.weressobach.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.zIndex
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.CircularProgressIndicator
import com.weressobach.app.branding.SingleTripLock
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.model.AuthState
import com.weressobach.app.navigation.AppTab
import com.weressobach.app.platform.rememberHapticFeedback
import com.weressobach.app.model.ParsedTripData
import com.weressobach.app.ui.screens.AuthScreen
import com.weressobach.app.ui.screens.CreateTripChoiceScreen
import com.weressobach.app.ui.screens.CreateTripScreen
import com.weressobach.app.ui.screens.CrewScreen
import com.weressobach.app.ui.screens.DocImportScreen
import com.weressobach.app.ui.screens.GapConfirmationScreen
import com.weressobach.app.ui.screens.ReviewImportScreen
import com.weressobach.app.ui.screens.GolfScreen
import com.weressobach.app.ui.screens.GolfScorecardScreen
import com.weressobach.app.ui.screens.GamesScreen
import com.weressobach.app.ui.screens.HomeScreen
import com.weressobach.app.ui.screens.HousingScreen
import com.weressobach.app.ui.screens.ItineraryScreen
import com.weressobach.app.ui.screens.JoinTripScreen
import com.weressobach.app.ui.screens.SettingsScreen
import com.weressobach.app.ui.screens.TripListScreen
import com.weressobach.app.ui.screens.WebViewScreen
import com.weressobach.app.ui.screens.admin.AdminHubScreen
import com.weressobach.app.ui.screens.admin.CrewEditorScreen
import com.weressobach.app.ui.screens.admin.DecisionsEditorScreen
import com.weressobach.app.ui.screens.admin.EventEditorScreen
import com.weressobach.app.ui.screens.admin.GamesEditorScreen
import com.weressobach.app.ui.screens.admin.GolfEditorScreen
import com.weressobach.app.ui.screens.admin.HousingEditorScreen
import com.weressobach.app.ui.screens.admin.OlympicsBuilderScreen
import com.weressobach.app.ui.screens.admin.TripDetailsEditorScreen
import com.weressobach.app.ui.screens.admin.VenuesEditorScreen
import com.weressobach.app.ui.components.QuickAddSheetHost
import com.weressobach.app.ui.components.QuickAddTarget
import com.weressobach.app.ui.theme.AppTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Edit
import kotlinx.coroutines.launch

private data class WebViewState(val url: String, val title: String)

private const val KEY_USER_ROLE = "user_role"
private const val ROLE_ATTENDEE = "attendee"
private const val ROLE_ORGANIZER = "organizer"
private const val ROLE_VIEWER = "viewer"

private enum class Route {
    Auth,
    TripList,
    CreateTripChoice,
    CreateTripFromDoc,
    CreateTrip,
    JoinTrip,
    TripDetail,
}

private enum class AdminSection { Hub, Crew, Golf, Games, Olympics, Itinerary, TripDetails, Venues, Housing, Decisions }

@Composable
fun App() {
    val repository = remember { AppDependencies.configRepository }
    val preferences = remember { AppDependencies.preferences }
    val authRepository = remember {
        AppDependencies.authRepository.also { it.loadPersistedSession() }
    }
    val authState by authRepository.state.collectAsState()
    val config by repository.config.collectAsState()
    // Reactive so onDeleteTrip recomputes when loadMyTrips() lands —
    // otherwise the creator-gate sees an empty cache and hides the row.
    val myTrips by repository.myTrips.collectAsState()

    // Top-level route (multi-trip)
    var currentTripId by remember { mutableStateOf(repository.getCurrentTripId()) }
    var route by remember {
        mutableStateOf(if (currentTripId != null) Route.TripDetail else Route.Auth)
    }
    // Single-trip build lock (e.g. yangzi branch via SingleTripLock.JOIN_CODE).
    // While true we show a spinner instead of the Auth landing so the locked
    // build never flashes the login/join page during the lookup + auto-join.
    val isSingleTripLocked = SingleTripLock.JOIN_CODE != null
    var lockResolving by remember {
        mutableStateOf(isSingleTripLocked && currentTripId == null)
    }

    // Trip-detail sub-state (carried across tab switches)
    var selectedTab by remember { mutableStateOf(AppTab.Home) }
    var showSettings by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importReviewState by remember {
        mutableStateOf<Triple<ParsedTripData, String, List<String>>?>(null)
    }
    // Doc-first trip-creation flow: extracted ParsedTripData carried from
    // DocImportScreen → CreateTripScreen (prefill) → enterTrip → ReviewImport.
    var pendingDocImport by remember {
        mutableStateOf<Triple<ParsedTripData, String, List<String>>?>(null)
    }
    // When the creator opts into "Add me to the guest list" on CreateTrip,
    // stash their name here. After enterTrip + (any pending) doc commit, a
    // LaunchedEffect dedup-or-adds: if a doc-extracted guest matches by name,
    // skip; else create a new guest row. Cleared after that fires.
    var pendingAddCreatorName by remember { mutableStateOf<String?>(null) }
    // After Review's "Continue", before Commit: shows GapConfirmationScreen
    // for missing handicaps + round defaults. Holds the user-filtered parsed
    // payload that the commit will operate on.
    var pendingGapState by remember { mutableStateOf<ParsedTripData?>(null) }
    var webViewState by remember { mutableStateOf<WebViewState?>(null) }
    var scorecardRoundId by remember { mutableStateOf<String?>(null) }
    var runningBracketContestId by remember { mutableStateOf<String?>(null) }
    var runningJeopardyContestId by remember { mutableStateOf<String?>(null) }
    var runningTriviaContestId by remember { mutableStateOf<String?>(null) }
    // Separate from runningTriviaContestId so we can force the Player view
    // when a non-host joins via the "Trivia is live" banner — even if their
    // local KEY_USER_ROLE happens to be ROLE_ORGANIZER (which used to send
    // them into the host's setup screen, the bug we just fixed).
    var joiningTriviaContestId by remember { mutableStateOf<String?>(null) }
    var userRole by remember { mutableStateOf(preferences.getString(KEY_USER_ROLE)) }
    var adminSection by remember { mutableStateOf<AdminSection?>(null) }
    var quickAddTarget by remember { mutableStateOf<QuickAddTarget?>(null) }

    val haptic = rememberHapticFeedback()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val showSnackbar: (String) -> Unit = { msg ->
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    // One-time: schedule realtime + challenge scheduler + notifications
    LaunchedEffect(Unit) {
        // Ensure anon identity exists
        val guestId = repository.getOrCreateGuestId()
        // If we have a persisted session, try to refresh it so expired JWTs
        // don't break subsequent requests.
        if (authState is AuthState.Authenticated) {
            authRepository.refreshAccessToken()
        }
        // Load current trip if resuming into one, otherwise auto-resolve the
        // single-trip lock (if set), otherwise fall through to the landing.
        val resumingTripId = currentTripId
        val lockCode = SingleTripLock.JOIN_CODE
        if (resumingTripId != null) {
            repository.loadTrip(resumingTripId)
        } else if (lockCode != null) {
            // Locked build: look up the trip by its join code, join as guest,
            // and jump straight into TripDetail. Mirrors enterTrip() inline
            // because the function is declared later in this composable.
            val trip = repository.findTripByJoinCode(lockCode)
            if (trip != null) {
                repository.joinTrip(tripId = trip.id, guestId = guestId)
                currentTripId = trip.id
                repository.setCurrentTripId(trip.id)
                route = Route.TripDetail
                repository.loadTrip(trip.id)
            }
            // Either way, stop blocking the UI on the spinner. On failure
            // we fall through to AuthScreen — that's an explicit degraded
            // state (e.g. no network on first open) the user can retry from.
            lockResolving = false
        }
        // Always populate myTrips when authed — Settings' "Delete Trip" row
        // checks myTrips for the current trip's userId to determine creator.
        // Without this, a user who resumes directly into a trip (or joined
        // via JoinTripScreen) has an empty myTrips cache and the creator
        // gate fails silently.
        if (authState is AuthState.Authenticated) {
            repository.loadMyTrips()
        }
        repository.startRealtime(scope)

        // PWA: when the user re-opens the standalone PWA after
        // backgrounding (iOS suspends JS, killing the WebSocket), the
        // visibilitychange callback refreshes config + restarts realtime
        // so the user doesn't see stale data. No-op on native targets.
        com.weressobach.app.platform.registerForegroundListener {
            scope.launch { repository.onForeground() }
        }
    }

    DisposableEffect(Unit) {
        onDispose { repository.stopRealtime() }
    }

    fun enterTrip(tripId: String) {
        currentTripId = tripId
        repository.setCurrentTripId(tripId)
        selectedTab = AppTab.Home
        showSettings = false
        webViewState = null
        scorecardRoundId = null
        route = Route.TripDetail
        scope.launch { repository.loadTrip(tripId) }
    }

    fun exitToTripList() {
        // Locked builds (e.g. yangzi) have nowhere to exit TO — the whole
        // app is pinned to one trip. Swallow the call so a stray Settings →
        // Leave Trip tap doesn't strand the user on AuthScreen.
        if (isSingleTripLocked) return
        currentTripId = null
        repository.setCurrentTripId(null)
        repository.clearConfig()
        // If authenticated, go to trip list; otherwise back to landing
        route = if (authState is AuthState.Authenticated) Route.TripList else Route.Auth
        if (authState is AuthState.Authenticated) {
            scope.launch { repository.loadMyTrips() }
        }
    }

    fun signOutAndReturnToAuth() {
        if (isSingleTripLocked) {
            // Locked build (e.g. yangzi): there's nowhere to send the user.
            // Stay in TripDetail, drop them to anonymous-guest. The role-sync
            // LaunchedEffect (keyed on isAuthenticated) re-fires after the
            // auth state flips and will re-resolve their role accordingly.
            preferences.remove(KEY_USER_ROLE)
            userRole = null
            scope.launch { authRepository.signOut() }
            return
        }
        currentTripId = null
        repository.setCurrentTripId(null)
        repository.clearConfig()
        // Without this, the next sign-in inherits the previous user's
        // organizer pref and every tab renders with isOrganizer = true.
        preferences.remove(KEY_USER_ROLE)
        userRole = null
        route = Route.Auth
        showSettings = false
        webViewState = null
        scorecardRoundId = null
        scope.launch { authRepository.signOut() }
    }

    val focusManager = LocalFocusManager.current
    AppTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            // imePadding pushes content above the keyboard so text inputs aren't
            // covered on iOS/Android. For this to be single-source-of-truth on
            // iOS, the SwiftUI host MUST set both `.ignoresSafeArea(.container)`
            // AND `.ignoresSafeArea(.keyboard)` — otherwise SwiftUI ALSO shrinks
            // the ComposeView for the keyboard and you get double padding.
            // detectTapGestures without consuming lets a tap on empty
            // background dismiss the keyboard without stealing from
            // scroll/click handlers on children.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { focusManager.clearFocus() })
                    }
            ) {
            when {
                // Loading auth state, OR resolving the single-trip lock
                // (yangzi-style build). Spinner — never flash AuthScreen.
                authState == AuthState.Unknown || lockResolving -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                // Guest flow: Join Trip (no auth needed)
                route == Route.JoinTrip -> {
                    JoinTripScreen(
                        repository = repository,
                        onJoined = { tripId, role ->
                            preferences.putString(KEY_USER_ROLE, role)
                            userRole = role
                            enterTrip(tripId)
                        },
                        onBack = {
                            route = if (authState is AuthState.Authenticated) Route.TripList
                                    else Route.Auth
                        },
                    )
                }
                // Guest or authed: inside a trip
                route == Route.TripDetail -> {
                    TripDetailScaffold(
                        repository = repository,
                        preferences = preferences,
                        config = config,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it; haptic() },
                        showSettings = showSettings,
                        onShowSettings = { showSettings = it },
                        showImport = showImport,
                        onShowImport = { showImport = it },
                        importReviewState = importReviewState,
                        onSetImportReviewState = { importReviewState = it },
                        pendingGapState = pendingGapState,
                        onSetPendingGapState = { pendingGapState = it },
                        webViewState = webViewState,
                        onSetWebViewState = { webViewState = it },
                        scorecardRoundId = scorecardRoundId,
                        onSetScorecardRoundId = { scorecardRoundId = it },
                        runningBracketContestId = runningBracketContestId,
                        onSetRunningBracketContestId = { runningBracketContestId = it },
                        runningJeopardyContestId = runningJeopardyContestId,
                        onSetRunningJeopardyContestId = { runningJeopardyContestId = it },
                        runningTriviaContestId = runningTriviaContestId,
                        onSetRunningTriviaContestId = { runningTriviaContestId = it },
                        joiningTriviaContestId = joiningTriviaContestId,
                        onSetJoiningTriviaContestId = { joiningTriviaContestId = it },
                        pendingAddCreatorName = pendingAddCreatorName,
                        onClearPendingAddCreatorName = { pendingAddCreatorName = null },
                        userRole = userRole,
                        onSetUserRole = { userRole = it },
                        onLeaveTrip = { exitToTripList() },
                        // Sign In affordance only matters when the user is
                        // NOT authed and there's a current trip to return to.
                        // The locked yangzi build's primary use case: trip
                        // creator visits the PWA, gets auto-joined as guest,
                        // needs a way to elevate to organizer.
                        onSignIn = if (authState !is AuthState.Authenticated) {
                            { route = Route.Auth }
                        } else null,
                        onSignOut = if (authState is AuthState.Authenticated) {
                            { signOutAndReturnToAuth() }
                        } else null,
                        onDeleteAccount = if (authState is AuthState.Authenticated) {
                            {
                                val res = authRepository.deleteAccount()
                                if (res.isSuccess) {
                                    currentTripId = null
                                    repository.setCurrentTripId(null)
                                    repository.clearConfig()
                                    route = Route.Auth
                                    showSettings = false
                                    webViewState = null
                                    scorecardRoundId = null
                                }
                                res
                            }
                        } else null,
                        isAuthenticated = authState is AuthState.Authenticated,
                        // Trip-creator gate: only surface "Delete Trip" in
                        // Settings when the signed-in user owns this trip.
                        // Checked against the cached myTrips list (which
                        // get_my_trips populates with the trip's userId).
                        onDeleteTrip = run {
                            val uid = authRepository.currentUserId()
                            val tid = currentTripId
                            val isCreator = uid != null && tid != null &&
                                myTrips.any {
                                    it.id == tid && it.userId == uid
                                }
                            if (isCreator) {
                                suspend {
                                    val res = repository.deleteTrip(tid!!)
                                    if (res.isSuccess) {
                                        exitToTripList()
                                    }
                                    res
                                }
                            } else null
                        },
                        adminSection = adminSection,
                        onSetAdminSection = { adminSection = it },
                        showSnackbar = showSnackbar,
                        quickAddTarget = quickAddTarget,
                        onSetQuickAddTarget = { quickAddTarget = it },
                    )
                }
                // Unauthenticated: show landing page
                authState == AuthState.Unauthenticated || route == Route.Auth -> {
                    AuthScreen(
                        authRepository = authRepository,
                        onAuthenticated = {
                            scope.launch { repository.loadMyTrips() }
                            // If we're inside a trip already (Settings →
                            // Sign In flow, or a single-trip-locked build),
                            // return to that trip — TripList isn't the right
                            // landing because the user wasn't coming from
                            // there.
                            route = if (currentTripId != null) Route.TripDetail
                                    else Route.TripList
                        },
                        onJoinAsGuest = {
                            // In a locked build there's nothing to "join" —
                            // we're already pinned to one trip. Treat it as
                            // a back-out instead of routing into JoinTrip.
                            if (isSingleTripLocked && currentTripId != null) {
                                route = Route.TripDetail
                            } else {
                                route = Route.JoinTrip
                            }
                        },
                        onBack = if (currentTripId != null) {
                            { route = Route.TripDetail }
                        } else null,
                    )
                }
                // Authenticated: trip management
                authState is AuthState.Authenticated -> {
                    when (route) {
                        Route.TripList, Route.Auth -> {
                            TripListScreen(
                                repository = repository,
                                onSelectTrip = { tripId -> enterTrip(tripId) },
                                onCreateTrip = { route = Route.CreateTripChoice },
                                onJoinTrip = { route = Route.JoinTrip },
                                currentUserId = authRepository.currentUserId(),
                                onSignOut = if (authState is AuthState.Authenticated) {
                                    { signOutAndReturnToAuth() }
                                } else null,
                            )
                        }
                        Route.CreateTripChoice -> {
                            CreateTripChoiceScreen(
                                onChooseDoc = { route = Route.CreateTripFromDoc },
                                onChooseManual = {
                                    pendingDocImport = null
                                    route = Route.CreateTrip
                                },
                                onBack = {
                                    pendingDocImport = null
                                    route = Route.TripList
                                },
                            )
                        }
                        Route.CreateTripFromDoc -> {
                            DocImportScreen(
                                bridgeClient = AppDependencies.bridgeClient,
                                onBack = { route = Route.CreateTripChoice },
                                onParsed = { parsed, providerInfo, warnings ->
                                    pendingDocImport = Triple(parsed, providerInfo, warnings)
                                    route = Route.CreateTrip
                                },
                                existing = null,
                            )
                        }
                        Route.CreateTrip -> {
                            CreateTripScreen(
                                repository = repository,
                                prefill = pendingDocImport?.first?.trip_meta,
                                onCreated = { tripId, addMeAsGuest, yourName ->
                                    val pending = pendingDocImport
                                    if (pending != null) {
                                        importReviewState = pending
                                        pendingDocImport = null
                                    }
                                    // Trip creator is the organizer by definition —
                                    // server already records role="organizer" via
                                    // joinTrip(asOrganizer=true). Mirror that locally.
                                    preferences.putString(KEY_USER_ROLE, ROLE_ORGANIZER)
                                    userRole = ROLE_ORGANIZER
                                    if (addMeAsGuest && yourName.isNotBlank()) {
                                        pendingAddCreatorName = yourName
                                    }
                                    showSnackbar(
                                        "Trip created — you're the creator. " +
                                            "Tap the pencil to manage anything."
                                    )
                                    enterTrip(tripId)
                                },
                                onBack = {
                                    pendingDocImport = null
                                    route = Route.CreateTripChoice
                                },
                            )
                        }
                        else -> {} // JoinTrip and TripDetail handled above
                    }
                }
            }

            // Floating snackbar host for transient notifications (e.g.
            // "Trip created"). Rendered LAST inside the Box so it always
            // stacks on top of the routed screens, including the bottom
            // tab bar. zIndex is belt-and-suspenders for the same reason —
            // a child added later in the file shouldn't accidentally
            // cover the toast.
            // Anchored to the TOP center so the tab bar at the bottom
            // stays interactive while a toast is showing. zIndex keeps
            // it above the routed content regardless of source order.
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(androidx.compose.ui.Alignment.TopCenter)
                    .zIndex(10f)
                    .windowInsetsPadding(WindowInsets.safeDrawingNoIme),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.inverseSurface,
                    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                )
            }
            }
        }
    }
}

@Composable
private fun TripDetailScaffold(
    repository: ConfigRepository,
    preferences: com.weressobach.app.data.PlatformPreferences,
    config: com.weressobach.app.model.AppConfig,
    selectedTab: AppTab,
    onSelectTab: (AppTab) -> Unit,
    showSettings: Boolean,
    onShowSettings: (Boolean) -> Unit,
    showImport: Boolean,
    onShowImport: (Boolean) -> Unit,
    importReviewState: Triple<ParsedTripData, String, List<String>>?,
    onSetImportReviewState: (Triple<ParsedTripData, String, List<String>>?) -> Unit,
    pendingGapState: ParsedTripData?,
    onSetPendingGapState: (ParsedTripData?) -> Unit,
    webViewState: WebViewState?,
    onSetWebViewState: (WebViewState?) -> Unit,
    scorecardRoundId: String?,
    onSetScorecardRoundId: (String?) -> Unit,
    runningBracketContestId: String?,
    onSetRunningBracketContestId: (String?) -> Unit,
    runningJeopardyContestId: String?,
    onSetRunningJeopardyContestId: (String?) -> Unit,
    runningTriviaContestId: String?,
    onSetJoiningTriviaContestId: (String?) -> Unit,
    joiningTriviaContestId: String?,
    onSetRunningTriviaContestId: (String?) -> Unit,
    pendingAddCreatorName: String?,
    onClearPendingAddCreatorName: () -> Unit,
    userRole: String?,
    onSetUserRole: (String?) -> Unit,
    onLeaveTrip: () -> Unit,
    onSignIn: (() -> Unit)?,
    onSignOut: (() -> Unit)?,
    onDeleteAccount: (suspend () -> Result<Unit>)?,
    isAuthenticated: Boolean,
    // Non-null only when the signed-in user is the trip's creator. Wired
    // through to SettingsScreen which only renders the Delete Trip row
    // when the callback is non-null.
    onDeleteTrip: (suspend () -> Result<Unit>)? = null,
    adminSection: AdminSection?,
    onSetAdminSection: (AdminSection?) -> Unit,
    showSnackbar: (String) -> Unit,
    quickAddTarget: QuickAddTarget?,
    onSetQuickAddTarget: (QuickAddTarget?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    // Stable per-device guest id — matches `guests.id` for whichever crew
    // row the user adopted (via trivia lobby or creator-add-self). Used by
    // CrewScreen + GolfScorecardScreen to gate "self-edit" rules.
    val currentUserId = remember { repository.getOrCreateGuestId() }
    // Tracks how the current admin editor was reached so its Back button
    // returns to the right place:
    //   true  → entered via the AdminHub (Settings → Trip Setup → …); Back
    //           should pop back to the Hub.
    //   false → entered directly from a tab (FAB or in-screen CTA like
    //           GamesScreen's "Set up Olympics"); Back should return to the
    //           tab, not detour through the Hub.
    var adminEnteredFromHub by remember { mutableStateOf(false) }

    // Sync local userRole pref with the server's truth (trip_members +
    // trips.userId). Auto-promotes attendee→organizer when the server
    // says the user is the creator (or has organizer role on trip_members).
    // Never auto-demotes — only the explicit Settings → Trip role toggle
    // can step a user down.
    //
    // Keyed on (tripId, isAuthenticated) so it re-fires when the user
    // signs in mid-session (e.g. via Settings → Sign In on a single-trip-
    // locked build): fetchMyRoleForTrip needs an auth user id to consult
    // trip_members or trips.userId, so without the auth re-key it would
    // miss the promotion on first sign-in after auto-join.
    val tripIdForRoleSync = repository.getCurrentTripId()
    LaunchedEffect(tripIdForRoleSync, isAuthenticated) {
        val tid = tripIdForRoleSync ?: return@LaunchedEffect
        // Viewers are anonymous and have no server-side trip_members row.
        // Skip the sync entirely so a creator-as-viewer (e.g. testing on the
        // same account) doesn't get silently re-promoted on every app launch.
        if (userRole == ROLE_VIEWER) return@LaunchedEffect

        // Apply the email-allowlist invite FIRST so the fetchMyRoleForTrip
        // below sees an already-promoted trip_members row. Only runs when
        // signed in (anonymous users have no email to match the allowlist).
        if (isAuthenticated) {
            val invitesRepo = com.weressobach.app.feature.organizers
                .OrganizerInvitesRepository(
                    repository,
                    com.weressobach.app.data.AppDependencies.authRepository,
                )
            invitesRepo.applyInviteIfMatching(tid)
        }

        val serverRole = repository.fetchMyRoleForTrip(tid)
        when {
            serverRole == ROLE_ORGANIZER && userRole != ROLE_ORGANIZER -> {
                // Promote: server says you're the creator/organizer.
                preferences.putString(KEY_USER_ROLE, ROLE_ORGANIZER)
                onSetUserRole(ROLE_ORGANIZER)
            }
            userRole == null && serverRole != null -> {
                // First-time sync (fresh install / new device).
                preferences.putString(KEY_USER_ROLE, serverRole)
                onSetUserRole(serverRole)
            }
        }
    }

    // Dedup-or-add the creator into the guest roster after trip creation
    // (only when the toggle was on). Waits for any pending doc import to
    // commit so we don't race with the LLM-extracted guests — if a guest
    // already matches the creator's name (case-insensitive), we skip and
    // let that doc-imported entry stand in for the creator.
    LaunchedEffect(pendingAddCreatorName, importReviewState, pendingGapState, config.guests) {
        val pending = pendingAddCreatorName ?: return@LaunchedEffect
        // Wait until any in-flight doc commit is done.
        if (importReviewState != null || pendingGapState != null) return@LaunchedEffect
        val tid = repository.getCurrentTripId() ?: return@LaunchedEffect
        val target = pending.trim().lowercase()
        val match = config.guests.firstOrNull { it.name.trim().lowercase() == target }
        if (match == null) {
            val crewRepo = com.weressobach.app.feature.crew.CrewRepository(repository)
            crewRepo.addGuest(
                tripId = tid,
                name = pending.trim(),
                nickname = null,
                role = null,
            )
        }
        onClearPendingAddCreatorName()
    }

    when {
        webViewState != null -> {
            WebViewScreen(
                url = webViewState.url,
                title = webViewState.title,
                onBack = { onSetWebViewState(null) }
            )
        }
        runningBracketContestId != null -> {
            val contest = config.contests.firstOrNull { it.id == runningBracketContestId }
            if (contest != null) {
                com.weressobach.app.ui.screens.games.BracketRunnerScreen(
                    repository = repository,
                    config = config,
                    contest = contest,
                    onBack = { onSetRunningBracketContestId(null) },
                    readOnly = userRole != ROLE_ORGANIZER,
                )
            } else onSetRunningBracketContestId(null)
        }
        runningJeopardyContestId != null -> {
            val contest = config.contests.firstOrNull { it.id == runningJeopardyContestId }
            if (contest != null) {
                com.weressobach.app.ui.screens.games.JeopardyRunnerScreen(
                    repository = repository,
                    config = config,
                    contest = contest,
                    onBack = { onSetRunningJeopardyContestId(null) },
                )
            } else onSetRunningJeopardyContestId(null)
        }
        joiningTriviaContestId != null -> {
            // Banner-driven join — always force the Player view. Don't role-
            // gate here: a guest who's flagged ROLE_ORGANIZER locally (e.g.
            // because they created a different trip) shouldn't get dropped
            // into the host's setup flow for someone else's session.
            val contest = config.contests.firstOrNull { it.id == joiningTriviaContestId }
            if (contest != null) {
                com.weressobach.app.ui.screens.games.TriviaPlayerScreen(
                    repository = repository,
                    config = config,
                    contest = contest,
                    onBack = { onSetJoiningTriviaContestId(null) },
                )
            } else onSetJoiningTriviaContestId(null)
        }
        runningTriviaContestId != null -> {
            val contest = config.contests.firstOrNull { it.id == runningTriviaContestId }
            if (contest != null) {
                // Reached via the "Run trivia" admin button — host owns this
                // device's question bank, so route by role.
                if (userRole == ROLE_ORGANIZER) {
                    com.weressobach.app.ui.screens.games.TriviaRunnerScreen(
                        repository = repository,
                        config = config,
                        contest = contest,
                        onBack = { onSetRunningTriviaContestId(null) },
                    )
                } else {
                    com.weressobach.app.ui.screens.games.TriviaPlayerScreen(
                        repository = repository,
                        config = config,
                        contest = contest,
                        onBack = { onSetRunningTriviaContestId(null) },
                    )
                }
            } else onSetRunningTriviaContestId(null)
        }
        scorecardRoundId != null -> {
            val round = config.golfRounds.firstOrNull { it.id == scorecardRoundId }
            if (round != null) {
                val venue = config.venues.firstOrNull { it.id == round.venueId }
                GolfScorecardScreen(
                    config = config,
                    round = round,
                    courseName = venue?.name ?: "TBD",
                    isViewer = userRole == ROLE_VIEWER,
                    isOrganizer = userRole == ROLE_ORGANIZER,
                    currentUserId = currentUserId,
                    onBack = { onSetScorecardRoundId(null) }
                )
            } else {
                onSetScorecardRoundId(null)
            }
        }
        pendingGapState != null -> {
            val gapParsed = pendingGapState
            val tid = repository.getCurrentTripId().orEmpty()
            val commitScope = rememberCoroutineScope()
            GapConfirmationScreen(
                parsed = gapParsed,
                onBack = {
                    // Cancel: drop the pending payload, fall back to Review.
                    onSetPendingGapState(null)
                },
                onCommit = { patched ->
                    commitScope.launch {
                        val report = com.weressobach.app.data.AppDependencies.importCommitter.commit(
                            tripId = tid,
                            guests = patched.guests,
                            venues = patched.venues,
                            events = patched.events,
                            housings = patched.housings,
                            contests = patched.contests,
                            superlatives = patched.superlatives,
                            rpsTournaments = patched.rpsTournaments,
                            golfRounds = patched.golfRounds,
                            golfTees = patched.golfTees,
                        )

                        // Force a reload so the new rows appear immediately
                        // even if realtime hasn't caught up.
                        if (tid.isNotEmpty()) repository.loadTrip(tid)

                        // One-line success message — golf first since that's
                        // the headline outcome.
                        val parts = mutableListOf<String>()
                        if (report.golfRounds.succeeded > 0)
                            parts.add("${report.golfRounds.succeeded} golf round${if (report.golfRounds.succeeded != 1) "s" else ""}")
                        if (report.guests.succeeded > 0) parts.add("${report.guests.succeeded} guests")
                        if (report.events.succeeded > 0) parts.add("${report.events.succeeded} events")
                        if (report.venues.succeeded > 0) parts.add("${report.venues.succeeded} venues")
                        val baseMsg = if (parts.isEmpty()) "Import complete."
                                      else "Imported " + parts.joinToString(", ") + "."
                        val finalMsg = if (report.errors().isNotEmpty())
                            "$baseMsg ${report.errors().size} error(s) — see admin."
                        else baseMsg
                        showSnackbar(finalMsg)

                        // Pop everything back to Home.
                        onSetPendingGapState(null)
                        onSetImportReviewState(null)
                        onSetAdminSection(null)
                        onShowImport(false)
                        onSelectTab(AppTab.Home)
                    }
                },
            )
        }
        importReviewState != null -> {
            val (parsed, providerInfo, warnings) = importReviewState
            ReviewImportScreen(
                parsed = parsed,
                providerInfo = providerInfo,
                warnings = warnings,
                tripId = repository.getCurrentTripId().orEmpty(),
                committer = com.weressobach.app.data.AppDependencies.importCommitter,
                onBack = { onSetImportReviewState(null) },
                onContinueToCommit = { filtered -> onSetPendingGapState(filtered) },
                tripLocation = config.tripMeta.location.takeIf { it.isNotBlank() },
            )
        }
        showImport -> {
            // Seed the extractor with existing guest/venue ids so re-pasting
            // partial info (just IG handles, just an Airbnb blurb) upserts
            // rather than creates duplicates.
            val existing = if (config.guests.isEmpty() && config.venues.isEmpty()) null
            else com.weressobach.app.data.BridgeClient.ExistingContext(
                guests = config.guests.map { it.id to it.name },
                venues = config.venues.map { it.id to it.name },
            )
            DocImportScreen(
                bridgeClient = com.weressobach.app.data.AppDependencies.bridgeClient,
                onBack = { onShowImport(false) },
                onParsed = { parsed, providerInfo, warnings ->
                    onShowImport(false)
                    onSetImportReviewState(Triple(parsed, providerInfo, warnings))
                },
                existing = existing,
                tripLocation = config.tripMeta.location.takeIf { it.isNotBlank() },
            )
        }
        adminSection != null -> {
            // Editors reached via the Hub pop back to it; editors reached
            // directly from a tab (FAB / in-tab CTA) pop back to that tab.
            val onEditorBack: () -> Unit = {
                if (adminEnteredFromHub) onSetAdminSection(AdminSection.Hub)
                else onSetAdminSection(null)
            }
            when (adminSection) {
                AdminSection.Hub -> AdminHubScreen(
                    config = config,
                    onCrewEditor = { onSetAdminSection(AdminSection.Crew) },
                    onGolfEditor = { onSetAdminSection(AdminSection.Golf) },
                    onGamesEditor = { onSetAdminSection(AdminSection.Games) },
                    onOlympicsEditor = { onSetAdminSection(AdminSection.Olympics) },
                    onItineraryEditor = { onSetAdminSection(AdminSection.Itinerary) },
                    onTripDetails = { onSetAdminSection(AdminSection.TripDetails) },
                    onVenuesEditor = { onSetAdminSection(AdminSection.Venues) },
                    onHousingEditor = { onSetAdminSection(AdminSection.Housing) },
                    onAddToTrip = {
                        onSetAdminSection(null)
                        onShowImport(true)
                    },
                    onBack = { onSetAdminSection(null) },
                )
                AdminSection.Crew -> CrewEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Golf -> GolfEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Games -> GamesEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                    onRunBracket = { c -> onSetRunningBracketContestId(c.id) },
                    onRunJeopardy = { c -> onSetRunningJeopardyContestId(c.id) },
                    onRunTrivia = { c -> onSetRunningTriviaContestId(c.id) },
                )
                AdminSection.Olympics -> OlympicsBuilderScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Itinerary -> EventEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.TripDetails -> TripDetailsEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Venues -> VenuesEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Housing -> HousingEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
                AdminSection.Decisions -> DecisionsEditorScreen(
                    repository = repository,
                    config = config,
                    onBack = onEditorBack,
                )
            }
        }
        showSettings -> {
            SettingsScreen(
                repository = repository,
                onBack = { onShowSettings(false) },
                onLeaveTrip = onLeaveTrip,
                onSignIn = onSignIn?.let { signIn ->
                    {
                        onShowSettings(false)
                        signIn()
                    }
                },
                onSignOut = onSignOut,
                onImportTripDoc = if (userRole == ROLE_ORGANIZER) ({
                    onShowSettings(false)
                    onShowImport(true)
                }) else null,
                onTripSetup = if (userRole == ROLE_ORGANIZER) ({
                    onShowSettings(false)
                    adminEnteredFromHub = true
                    onSetAdminSection(AdminSection.Hub)
                }) else null,
                onDeleteAccount = onDeleteAccount,
                onDeleteTrip = onDeleteTrip,
                userRole = userRole,
                onSetUserRole = { newRole ->
                    preferences.putString(KEY_USER_ROLE, newRole)
                    onSetUserRole(newRole)
                },
                isAuthenticated = isAuthenticated,
                // Manage Organizers is gated on the LOCAL userRole pref
                // (not the strict server-creator gate used by Delete Trip).
                // Reason: the auto-promoted invitees + auth-expired creators
                // both end up with userRole == organizer locally without
                // necessarily satisfying the myTrips-creator check. Worst
                // case if the pref is stale: anon RLS allows the write
                // anyway, so there's no real escalation.
                canManageOrganizers = userRole == ROLE_ORGANIZER,
            )
        }
        else -> {
            val isOrganizer = userRole == ROLE_ORGANIZER
            val isViewer = userRole == ROLE_VIEWER
            // Map current tab → quick-add target; null means tab has no quick-add.
            val tabQuickAdd: QuickAddTarget? = when (selectedTab) {
                AppTab.Itinerary -> QuickAddTarget.Event
                AppTab.Crew -> QuickAddTarget.Guest
                AppTab.Games -> QuickAddTarget.Contest
                AppTab.Golf -> QuickAddTarget.GolfRound
                AppTab.Housing -> QuickAddTarget.Housing
                else -> null
            }
            Scaffold(
                // Make sure tab-screen content sits below the Dynamic Island /
                // notch. Default Scaffold only pads for the bottom nav bar —
                // without this, CrewScreen etc. bleed under the status bar.
                contentWindowInsets = WindowInsets.safeDrawingNoIme,
                floatingActionButton = {
                    // Single + FAB — visible only when the organizer is on
                    // a tab that has a quick-add target (Itinerary / Crew /
                    // Games / Golf / Housing). Home tab has no quick-add
                    // and gets no FAB. Replaces the prior edit-mode pencil
                    // toggle + stacked admin pencil; per-row inline edit
                    // pencils + Settings → Trip Setup cover the manage-
                    // existing-items flow.
                    if (isOrganizer && tabQuickAdd != null) {
                        FloatingActionButton(
                            onClick = { onSetQuickAddTarget(tabQuickAdd) },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Quick add")
                        }
                    }
                },
                bottomBar = {
                    Column {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            // Hide the Golf tab when the trip didn't opt in.
                            // The TripMetadata default is true so trips that
                            // existed before migration 012 keep their Golf tab.
                            val visibleTabs = if (config.tripMeta.golfEnabled)
                                AppTab.entries
                            else
                                AppTab.entries.filterNot { it == AppTab.Golf }
                            visibleTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { onSelectTab(tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selectedTab == tab) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer
                                    )
                                )
                            }
                        }
                    }
                }
            ) { contentPadding ->
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val direction = targetState.ordinal.compareTo(initialState.ordinal)
                        if (direction >= 0) {
                            (slideInHorizontally { it / 4 } + fadeIn(tween(280)))
                                .togetherWith(slideOutHorizontally { -it / 4 } + fadeOut(tween(200)))
                        } else {
                            (slideInHorizontally { -it / 4 } + fadeIn(tween(280)))
                                .togetherWith(slideOutHorizontally { it / 4 } + fadeOut(tween(200)))
                        }.using(SizeTransform(clip = false))
                    },
                    label = "TabTransition"
                ) { tab ->
                    when (tab) {
                        AppTab.Home -> HomeScreen(
                            config = config,
                            contentPadding = contentPadding,
                            onSettingsClick = { onShowSettings(true) },
                            onViewItinerary = { onSelectTab(AppTab.Itinerary) },
                            isOrganizer = isOrganizer,
                            isViewer = isViewer,
                            onEditTagline = { newTagline ->
                                val tid = repository.getCurrentTripId()
                                if (tid != null) {
                                    scope.launch {
                                        com.weressobach.app.feature.trip_admin.TripAdminRepository(repository)
                                            .patchTrip(tripId = tid, tagline = newTagline)
                                    }
                                }
                            },
                        )
                        AppTab.Itinerary -> ItineraryScreen(
                            config = config,
                            contentPadding = contentPadding,
                            onSettingsClick = { onShowSettings(true) },
                            onAddActivity = { onShowImport(true) },
                            isViewer = isViewer,
                            isOrganizer = isOrganizer,
                        )
                        AppTab.Golf -> GolfScreen(
                            config = config,
                            contentPadding = contentPadding,
                            isOrganizer = isOrganizer,
                            onOpenHoleByHole = { url, title ->
                                onSetWebViewState(WebViewState(url, title))
                            },
                            onOpenScorecard = { roundId ->
                                onSetScorecardRoundId(roundId)
                            }
                        )
                        AppTab.Games -> GamesScreen(
                            config = config,
                            contentPadding = contentPadding,
                            isOrganizer = isOrganizer,
                            isViewer = isViewer,
                            onRunBracket = { c -> onSetRunningBracketContestId(c.id) },
                            onRunJeopardy = { c -> onSetRunningJeopardyContestId(c.id) },
                            onRunTrivia = { c -> onSetRunningTriviaContestId(c.id) },
                            onJoinTrivia = { c -> onSetJoiningTriviaContestId(c.id) },
                            onOpenOlympicsBuilder = if (isOrganizer) {
                                {
                                    adminEnteredFromHub = false
                                    onSetAdminSection(AdminSection.Olympics)
                                }
                            } else null,
                        )
                        AppTab.Housing -> HousingScreen(
                            config = config,
                            contentPadding = contentPadding,
                            repository = repository,
                            isOrganizer = isOrganizer,
                        )
                        AppTab.Crew -> CrewScreen(
                            config = config,
                            contentPadding = contentPadding,
                            isViewer = isViewer,
                            isOrganizer = isOrganizer,
                            currentUserId = currentUserId,
                        )
                    }
                }
            }
            // Quick-add bottom sheet host (only renders when target != null).
            QuickAddSheetHost(
                target = quickAddTarget,
                config = config,
                repository = repository,
                onDismiss = { onSetQuickAddTarget(null) },
                onSuccess = { msg -> showSnackbar(msg) },
            )
        }
    }
}
