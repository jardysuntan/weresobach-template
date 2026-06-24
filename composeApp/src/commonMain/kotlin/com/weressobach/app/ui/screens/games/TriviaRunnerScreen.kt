package com.weressobach.app.ui.screens.games

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.contests.ContestResultsRepository
import com.weressobach.app.feature.trivia.TriviaLocalStore
import com.weressobach.app.feature.trivia.TriviaRepository
import com.weressobach.app.feature.trivia.buildTriviaSkeleton
import com.weressobach.app.feature.trivia.computeLeaderboard
import com.weressobach.app.feature.trivia.isAnswerCorrect
import com.weressobach.app.feature.trivia.kahootScore
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.TRIVIA_CHOICE_COUNT
import com.weressobach.app.model.TriviaAnswer
import com.weressobach.app.model.TriviaChoice
import com.weressobach.app.model.TriviaPhase
import com.weressobach.app.model.TriviaQuestion
import com.weressobach.app.model.TriviaQuestionBank
import com.weressobach.app.model.TriviaSession
import com.weressobach.app.platform.currentTimeMillis
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.safeDrawingNoIme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Kahoot-style trivia host screen. The host's phone drives the game:
 *   - Lobby: pick players, edit question bank, press Start
 *   - For each question: 3-sec intro → live question (timer ticks down,
 *     answer counts update as guests tap) → reveal (correct + per-option
 *     splits) → leaderboard between Qs
 *   - Final podium + Finalize-and-award (writes contest_results)
 *
 * Question bank lives in PlatformPreferences (host-private). Session phase +
 * answer rows live in Supabase so each guest plays on their own phone.
 *
 * Kahoot scoring formula (see TriviaScoring.kt):
 *   correct ? round(1000 * (1 - (responseTime/timeLimit)/2)) : 0
 *   double-points: × 2
 *   streak bonus: +100 per consecutive correct, capped at +500
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TriviaRunnerScreen(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onBack: () -> Unit,
) {
    val store = remember { TriviaLocalStore(AppDependencies.preferences) }
    val triviaRepo = remember { TriviaRepository() }
    val resultsRepo = remember(repository) { ContestResultsRepository(repository) }
    val scope = rememberCoroutineScope()
    val hostGuestId = remember { repository.getOrCreateGuestId() }

    var bank by remember(contest.id) { mutableStateOf(store.load(contest.id)) }
    var session by remember(contest.id) { mutableStateOf<TriviaSession?>(null) }
    var answers by remember(contest.id) { mutableStateOf<List<TriviaAnswer>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmFinalize by remember { mutableStateOf(false) }

    fun nameOf(guestId: String): String =
        config.guests.firstOrNull { it.id == guestId }?.name ?: "—"

    fun updateBank(next: TriviaQuestionBank) {
        bank = next
        store.save(next)
        // Mirror prompts + choices to the session so every player's phone
        // shows the question without needing line-of-sight to the host's
        // screen. CorrectIdx is stripped before broadcast. Fire-and-forget
        // — failures just mean the players miss this edit; they'll get the
        // next snapshot when the host advances the phase.
        val sid = session?.id
        if (sid != null) {
            scope.launch { triviaRepo.setQuestionsPublic(sid, next) }
        }
    }

    // ── Load existing session on entry; poll every 800ms for answers + phase
    LaunchedEffect(contest.id) {
        triviaRepo.fetchSession(contest.id).onSuccess { session = it }
    }
    LaunchedEffect(session?.id) {
        val sid = session?.id ?: return@LaunchedEffect
        while (true) {
            triviaRepo.fetchAnswers(sid).onSuccess { answers = it }
            // Refresh session itself so the lobby's joined-player checkmarks
            // light up as guests open the trivia screen.
            triviaRepo.fetchSession(contest.id).onSuccess { fresh ->
                if (fresh != null) session = fresh
            }
            // Auto-advance from intro/question when the phase deadline passes.
            val s = session
            if (s != null) {
                val deadline = s.phaseDeadline
                val now = currentTimeMillis()
                if (deadline != null && now >= deadline) {
                    autoAdvance(s, bank, answers, triviaRepo, onAdvanced = { session = it })
                }
            }
            delay(800)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Trivia",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (bank != null) {
                IconButton(onClick = { editorOpen = true }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit questions")
                }
                IconButton(onClick = { confirmReset = true }) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset")
                }
            }
        }

        error?.let { msg ->
            AppCard {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { error = null }) { Text("Dismiss") }
                }
            }
        }

        val b = bank
        val s = session
        when {
            b == null -> {
                TriviaSetupPanel(
                    config = config,
                    onStart = { selected ->
                        if (selected.isEmpty()) {
                            error = "Pick at least 1 player."
                        } else {
                            updateBank(buildTriviaSkeleton(contest.id, selected))
                            editorOpen = true
                        }
                    },
                )
            }
            s == null || s.phase == TriviaPhase.LOBBY -> {
                TriviaLobbyPanel(
                    bank = b,
                    session = s,
                    nameOf = ::nameOf,
                    busy = busy,
                    onEdit = { editorOpen = true },
                    onOpenLobby = {
                        if (b.questions.all { it.prompt.isBlank() }) {
                            error = "Add at least one question (tap the edit icon)."
                            return@TriviaLobbyPanel
                        }
                        scope.launch {
                            busy = true
                            val tripId = repository.getCurrentTripId()
                            if (tripId == null) {
                                error = "No active trip."; busy = false; return@launch
                            }
                            // Create the session in LOBBY phase and stay
                            // there — players join via TriviaPlayerScreen,
                            // host hits "Start game" once everyone's in.
                            triviaRepo.createSession(tripId, contest.id, hostGuestId)
                                .onSuccess {
                                    session = it
                                    // Broadcast prompts + choices so every
                                    // player's phone shows the question text
                                    // when the host advances.
                                    triviaRepo.setQuestionsPublic(it.id, b)
                                }
                                .onFailure { error = "Couldn't open lobby: ${it.message}" }
                            busy = false
                        }
                    },
                    onStartGame = {
                        val sess = s ?: return@TriviaLobbyPanel
                        scope.launch {
                            busy = true
                            advanceToIntro(sess, 0, triviaRepo) { session = it }
                            busy = false
                        }
                    },
                )
            }
            s.phase == TriviaPhase.INTRO -> {
                TriviaIntroPanel(
                    session = s,
                    question = b.questions.getOrNull(s.currentQuestionIdx),
                    questionNumber = s.currentQuestionIdx + 1,
                    totalQuestions = b.questions.size,
                )
            }
            s.phase == TriviaPhase.QUESTION -> {
                TriviaQuestionPanel(
                    session = s,
                    question = b.questions.getOrNull(s.currentQuestionIdx) ?: return@Column,
                    answers = answers.filter { it.questionIdx == s.currentQuestionIdx },
                    bank = b,
                    onAdvanceEarly = {
                        scope.launch {
                            // Refresh answers one more time before judging so
                            // we don't miss a late tap, then re-judge + reveal.
                            triviaRepo.fetchAnswers(s.id).onSuccess { answers = it }
                            rejudgeAnswers(s, answers, b, s.currentQuestionIdx, triviaRepo)
                            advanceToReveal(s, triviaRepo) { session = it }
                            triviaRepo.fetchAnswers(s.id).onSuccess { answers = it }
                        }
                    },
                )
            }
            s.phase == TriviaPhase.REVEAL -> {
                TriviaRevealPanel(
                    question = b.questions.getOrNull(s.currentQuestionIdx) ?: return@Column,
                    answers = answers.filter { it.questionIdx == s.currentQuestionIdx },
                    bank = b,
                    onNext = {
                        scope.launch { advanceToLeaderboard(s, triviaRepo) { session = it } }
                    },
                )
            }
            s.phase == TriviaPhase.LEADERBOARD -> {
                TriviaLeaderboardPanel(
                    bank = b,
                    answers = answers,
                    nameOf = ::nameOf,
                    questionNumber = s.currentQuestionIdx + 1,
                    totalQuestions = b.questions.size,
                    isLastQuestion = s.currentQuestionIdx >= b.questions.size - 1,
                    onNext = {
                        scope.launch {
                            val nextIdx = s.currentQuestionIdx + 1
                            if (nextIdx >= b.questions.size) {
                                advanceToFinal(s, triviaRepo) { session = it }
                            } else {
                                advanceToIntro(s, nextIdx, triviaRepo) { session = it }
                            }
                        }
                    },
                )
            }
            s.phase == TriviaPhase.FINAL -> {
                TriviaFinalPanel(
                    bank = b,
                    answers = answers,
                    nameOf = ::nameOf,
                    finalized = s.finalized,
                    onFinalize = { confirmFinalize = true },
                )
            }
        }
    }

    // ── Dialogs ──────────────────────────────────────────────────────────────

    if (editorOpen && bank != null) {
        TriviaEditorDialog(
            initial = bank!!,
            onDismiss = { editorOpen = false },
            onSave = { updated ->
                updateBank(updated)
                editorOpen = false
            },
        )
    }

    if (confirmReset && bank != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset trivia?") },
            text = { Text("Wipes the question bank and the live session (including any answers already in). Final placements stay until you re-finalize.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch {
                        val s = session
                        if (s != null) triviaRepo.deleteSession(s.id)
                        store.clear(contest.id)
                        bank = null
                        session = null
                        answers = emptyList()
                    }
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmFinalize) {
        val b2 = bank
        val board = if (b2 != null)
            computeLeaderboard(answers, b2.questions, b2.playerIds)
        else emptyList()
        AlertDialog(
            onDismissRequest = { confirmFinalize = false },
            title = { Text("Finalize trivia?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Awards top ${contest.topNAwarded} via the trip's point ladder.")
                    Spacer(Modifier.height(4.dp))
                    board.take(contest.topNAwarded).forEachIndexed { idx, p ->
                        val medal = when (idx) { 0 -> "1st"; 1 -> "2nd"; 2 -> "3rd"; else -> "${idx + 1}th" }
                        Text("$medal — ${nameOf(p.guestId)} · ${p.totalPoints} pts")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !busy && board.isNotEmpty(),
                    onClick = {
                        confirmFinalize = false
                        val tripId = repository.getCurrentTripId() ?: return@TextButton
                        val s = session ?: return@TextButton
                        val placements = board.take(contest.topNAwarded)
                            .mapIndexed { i, p -> (i + 1) to p.guestId }
                        val ladder = contest.pointLadder ?: config.pointLadder
                        scope.launch {
                            busy = true
                            val r = resultsRepo.awardSolo(tripId, contest, placements, ladder)
                            busy = false
                            r.onSuccess {
                                triviaRepo.updateSession(s.id, finalized = true)
                                session = s.copy(finalized = true)
                            }.onFailure {
                                error = "Award failed: ${it.message ?: "unknown"}"
                            }
                        }
                    },
                ) { Text("Finalize") }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinalize = false }) { Text("Cancel") }
            },
        )
    }
}

// ── Phase advance helpers ────────────────────────────────────────────────────

private const val INTRO_MS = 3000L

private suspend fun advanceToIntro(
    s: TriviaSession,
    questionIdx: Int,
    repo: TriviaRepository,
    onUpdated: (TriviaSession) -> Unit,
) {
    val deadline = currentTimeMillis() + INTRO_MS
    repo.updateSession(
        sessionId = s.id,
        phase = TriviaPhase.INTRO,
        currentQuestionIdx = questionIdx,
        phaseDeadline = deadline,
        clearQuestionStartedAt = true,
    )
    onUpdated(
        s.copy(
            phase = TriviaPhase.INTRO,
            currentQuestionIdx = questionIdx,
            phaseDeadline = deadline,
            questionStartedAt = null,
        )
    )
}

private suspend fun advanceToQuestion(
    s: TriviaSession,
    timeLimitSec: Int,
    repo: TriviaRepository,
    onUpdated: (TriviaSession) -> Unit,
) {
    val now = currentTimeMillis()
    val deadline = now + timeLimitSec * 1000L
    repo.updateSession(
        sessionId = s.id,
        phase = TriviaPhase.QUESTION,
        phaseDeadline = deadline,
        questionStartedAt = now,
    )
    onUpdated(
        s.copy(
            phase = TriviaPhase.QUESTION,
            phaseDeadline = deadline,
            questionStartedAt = now,
        )
    )
}

private suspend fun advanceToReveal(
    s: TriviaSession,
    repo: TriviaRepository,
    onUpdated: (TriviaSession) -> Unit,
) {
    repo.updateSession(
        sessionId = s.id,
        phase = TriviaPhase.REVEAL,
        clearDeadline = true,
    )
    onUpdated(s.copy(phase = TriviaPhase.REVEAL, phaseDeadline = null))
}

/**
 * Host re-judges every answer for the current Q using the local question
 * bank (which holds the correct index that's never sent to Supabase). Each
 * row is PATCHed with the real `isCorrect` + `points` so players see real
 * scores on their phones.
 */
private suspend fun rejudgeAnswers(
    session: TriviaSession,
    answers: List<TriviaAnswer>,
    bank: TriviaQuestionBank,
    questionIdx: Int,
    repo: TriviaRepository,
) {
    val q = bank.questions.getOrNull(questionIdx) ?: return
    val startedAt = session.questionStartedAt ?: return
    val rows = answers.filter { it.questionIdx == questionIdx }
    for (row in rows) {
        val correct = isAnswerCorrect(q, row.choiceIdx)
        val responseMs = (row.answeredAt - startedAt).coerceAtLeast(0L)
        val points = if (correct) kahootScore(
            isCorrect = true,
            responseTimeMs = responseMs,
            timeLimitSec = q.timeLimitSec,
            doublePoints = q.doublePoints,
        ) else 0
        repo.rejudgeAnswer(row.id, correct, points)
    }
}

private suspend fun advanceToLeaderboard(
    s: TriviaSession,
    repo: TriviaRepository,
    onUpdated: (TriviaSession) -> Unit,
) {
    repo.updateSession(
        sessionId = s.id,
        phase = TriviaPhase.LEADERBOARD,
        clearDeadline = true,
    )
    onUpdated(s.copy(phase = TriviaPhase.LEADERBOARD, phaseDeadline = null))
}

private suspend fun advanceToFinal(
    s: TriviaSession,
    repo: TriviaRepository,
    onUpdated: (TriviaSession) -> Unit,
) {
    repo.updateSession(
        sessionId = s.id,
        phase = TriviaPhase.FINAL,
        currentQuestionIdx = -1,
        clearDeadline = true,
    )
    onUpdated(
        s.copy(phase = TriviaPhase.FINAL, currentQuestionIdx = -1, phaseDeadline = null)
    )
}

/** Called from the poll loop when a phase deadline passes. */
private suspend fun autoAdvance(
    s: TriviaSession,
    bank: TriviaQuestionBank?,
    answers: List<TriviaAnswer>,
    repo: TriviaRepository,
    onAdvanced: (TriviaSession) -> Unit,
) {
    when (s.phase) {
        TriviaPhase.INTRO -> {
            val q = bank?.questions?.getOrNull(s.currentQuestionIdx) ?: return
            advanceToQuestion(s, q.timeLimitSec, repo, onAdvanced)
        }
        TriviaPhase.QUESTION -> {
            // Auto-reveal when timer hits zero OR when every player has
            // answered this Q (matches Kahoot's "everyone in" early-cut).
            val playerIds = bank?.playerIds.orEmpty()
            val answered = answers.filter { it.questionIdx == s.currentQuestionIdx }
                .map { it.guestId }.toSet()
            val everyoneIn = playerIds.isNotEmpty() && playerIds.all { it in answered }
            val deadline = s.phaseDeadline
            val expired = deadline != null && currentTimeMillis() >= deadline
            if (everyoneIn || expired) {
                if (bank != null) {
                    rejudgeAnswers(s, answers, bank, s.currentQuestionIdx, repo)
                }
                advanceToReveal(s, repo, onAdvanced)
            }
        }
    }
}

// ── Sub-panels ───────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TriviaSetupPanel(
    config: AppConfig,
    onStart: (List<String>) -> Unit,
) {
    val selected = remember { mutableStateOf(setOf<String>()) }
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pick players", fontWeight = FontWeight.SemiBold)
            Text(
                "Everyone here will play on their own phone. Kahoot-style: 4 colored answer tiles, faster = more points.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                config.guests.forEach { g ->
                    val isSel = g.id in selected.value
                    FilterChip(
                        selected = isSel,
                        onClick = {
                            selected.value = if (isSel) selected.value - g.id else selected.value + g.id
                        },
                        label = { Text(g.name) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { selected.value = config.guests.map { it.id }.toSet() },
                    modifier = Modifier.weight(1f),
                ) { Text("Select all") }
                Button(
                    onClick = {
                        val ordered = config.guests.map { it.id }.filter { it in selected.value }
                        onStart(ordered)
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Next (${selected.value.size})") }
            }
        }
    }
}

@Composable
private fun TriviaLobbyPanel(
    bank: TriviaQuestionBank,
    session: TriviaSession?,
    nameOf: (String) -> String,
    busy: Boolean,
    onEdit: () -> Unit,
    onOpenLobby: () -> Unit,
    onStartGame: () -> Unit,
) {
    val lobbyOpen = session != null
    val joined = session?.joinedPlayerIds.orEmpty().toSet()
    // Render every invited player AND every guest who has actually joined,
    // even if the host didn't pre-pick them. People who tap the live banner
    // get registered in joinedPlayerIds — if we only iterated bank.playerIds
    // here, the host wouldn't see them. The host can then approve them by
    // simply leaving them in (start anyway) or remove via "Edit questions".
    val invited = bank.playerIds
    val joinedNotInvited = joined.filter { it !in invited }
    val allIds = invited + joinedNotInvited
    val readyCount = invited.count { it in joined } + joinedNotInvited.size
    val totalCount = invited.size + joinedNotInvited.size

    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Lobby", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
            Text(
                "${bank.questions.count { it.prompt.isNotBlank() }} / ${bank.questions.size} questions filled · " +
                    if (lobbyOpen) "$readyCount of $totalCount joined"
                    else "$totalCount invited",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                allIds.forEach { gid ->
                    val isJoined = gid in joined
                    val isExtra = gid in joinedNotInvited
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isJoined) Icons.Filled.Check else Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = if (isJoined) TriviaCorrectGreen
                                   else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            nameOf(gid),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isJoined) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (isExtra) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "joined via banner",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary,
                            )
                        } else if (!isJoined && lobbyOpen) {
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "waiting…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit questions")
                }
                Button(
                    onClick = if (lobbyOpen) onStartGame else onOpenLobby,
                    enabled = !busy,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(when {
                        busy -> "Working…"
                        !lobbyOpen -> "Open lobby"
                        readyCount == totalCount -> "Start game"
                        readyCount == 0 -> "Start anyway"
                        else -> "Start game ($readyCount/$totalCount)"
                    })
                }
            }
            Text(
                if (lobbyOpen)
                    "Players join from their Games tab — banner pops up automatically. Check marks appear here as they open the trivia screen."
                else
                    "Tap \"Open lobby\" to create the session. Players will see a banner on their Games tab.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TriviaIntroPanel(
    session: TriviaSession,
    question: TriviaQuestion?,
    questionNumber: Int,
    totalQuestions: Int,
) {
    AppCard {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Question $questionNumber of $totalQuestions",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Get ready!",
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
            )
            if (question != null) {
                Text(
                    question.prompt.ifBlank { "(blank question)" },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (question.doublePoints) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Double points",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
            // Tiny countdown bar (3s)
            val deadline = session.phaseDeadline
            if (deadline != null) {
                CountdownBar(deadline = deadline, fullDurationMs = INTRO_MS)
            }
        }
    }
}

@Composable
private fun TriviaQuestionPanel(
    session: TriviaSession,
    question: TriviaQuestion,
    answers: List<TriviaAnswer>,
    bank: TriviaQuestionBank,
    onAdvanceEarly: () -> Unit,
) {
    val playersAnswered = answers.map { it.guestId }.toSet().size
    val totalPlayers = bank.playerIds.size

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Q${session.currentQuestionIdx + 1} of ${bank.questions.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    question.prompt.ifBlank { "(blank question)" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                val deadline = session.phaseDeadline
                if (deadline != null) {
                    CountdownBar(
                        deadline = deadline,
                        fullDurationMs = question.timeLimitSec * 1000L,
                    )
                }
                Text(
                    "$playersAnswered / $totalPlayers answered",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        // Tiles preview — host sees the 4 choices but no "correct" hint
        ChoiceGrid(
            question = question,
            choiceState = { idx ->
                ChoiceTileState(
                    text = "${kahootChoiceLabel(idx)}  ${question.choices.getOrNull(idx)?.text ?: ""}",
                    showCorrect = false,
                    isCorrect = false,
                    isDimmed = false,
                    isSelected = false,
                )
            },
            onTap = null,
        )
        OutlinedButton(
            onClick = onAdvanceEarly,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Skip to reveal") }
    }
}

@Composable
private fun TriviaRevealPanel(
    question: TriviaQuestion,
    answers: List<TriviaAnswer>,
    bank: TriviaQuestionBank,
    onNext: () -> Unit,
) {
    val countByChoice = (0 until TRIVIA_CHOICE_COUNT).associateWith { idx ->
        answers.count { it.choiceIdx == idx }
    }
    val totalAnswered = answers.size
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    question.prompt.ifBlank { "(blank question)" },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Correct: ${kahootChoiceLabel(question.correctIdx)}  " +
                            (question.choices.getOrNull(question.correctIdx)?.text ?: ""),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.SemiBold,
                )
                val correctCount = countByChoice[question.correctIdx] ?: 0
                Text(
                    "$correctCount / ${bank.playerIds.size} got it · $totalAnswered total answered",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        ChoiceGrid(
            question = question,
            choiceState = { idx ->
                val isCorrect = idx == question.correctIdx
                val cnt = countByChoice[idx] ?: 0
                ChoiceTileState(
                    text = "${kahootChoiceLabel(idx)}  ${question.choices.getOrNull(idx)?.text ?: ""}  ·  $cnt",
                    showCorrect = true,
                    isCorrect = isCorrect,
                    isDimmed = !isCorrect,
                    isSelected = false,
                )
            },
            onTap = null,
        )
        Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
            Text("Show leaderboard")
        }
    }
}

@Composable
private fun TriviaLeaderboardPanel(
    bank: TriviaQuestionBank,
    answers: List<TriviaAnswer>,
    nameOf: (String) -> String,
    questionNumber: Int,
    totalQuestions: Int,
    isLastQuestion: Boolean,
    onNext: () -> Unit,
) {
    val board = computeLeaderboard(answers, bank.questions, bank.playerIds)
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "After Q$questionNumber of $totalQuestions",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Leaderboard", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            board.forEachIndexed { idx, row ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${idx + 1}.",
                        modifier = Modifier.width(28.dp),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        nameOf(row.guestId),
                        modifier = Modifier.weight(1f),
                    )
                    if (row.streak >= 2) {
                        Icon(
                            Icons.Filled.Bolt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            "x${row.streak}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        "${row.totalPoints}",
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) {
                Text(if (isLastQuestion) "Reveal podium" else "Next question")
            }
        }
    }
}

@Composable
private fun TriviaFinalPanel(
    bank: TriviaQuestionBank,
    answers: List<TriviaAnswer>,
    nameOf: (String) -> String,
    finalized: Boolean,
    onFinalize: () -> Unit,
) {
    val board = computeLeaderboard(answers, bank.questions, bank.playerIds)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Final podium", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                board.take(3).forEachIndexed { idx, row ->
                    val medal = when (idx) { 0 -> "1st"; 1 -> "2nd"; else -> "3rd" }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = when (idx) {
                                0 -> Color(0xFFFFD700) // gold
                                1 -> Color(0xFFC0C0C0) // silver
                                else -> Color(0xFFCD7F32) // bronze
                            },
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(medal, fontWeight = FontWeight.Bold, modifier = Modifier.width(48.dp))
                        Text(nameOf(row.guestId), modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${row.totalPoints} pts",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                if (board.size > 3) {
                    Spacer(Modifier.height(4.dp))
                    board.drop(3).forEachIndexed { idx, row ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${idx + 4}.",
                                modifier = Modifier.width(36.dp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(nameOf(row.guestId), modifier = Modifier.weight(1f))
                            Text(
                                "${row.totalPoints}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (finalized) {
            Text(
                "✓ Finalized — placements awarded.",
                color = MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.SemiBold,
            )
        } else {
            Button(onClick = onFinalize, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Finalize & award")
            }
        }
    }
}

// ── Choice tile helpers (signature Kahoot colors) ────────────────────────────

/** Kahoot's tile colors: red triangle, blue diamond, yellow circle, green square. */
internal val KAHOOT_TILE_COLORS = listOf(
    Color(0xFFE21B3C), // red    (triangle)
    Color(0xFF1368CE), // blue   (diamond)
    Color(0xFFFFA602), // yellow (circle)
    Color(0xFF26890C), // green  (square)
)

/** Filled-button color for "this is the correct answer" in the editor. */
internal val TriviaCorrectGreen = Color(0xFF2E7D32)

/** Short label per Kahoot tile — visible to host + player when reading prompts. */
internal fun kahootChoiceLabel(idx: Int): String = when (idx) {
    0 -> "▲"  // triangle (red)
    1 -> "◆"  // diamond  (blue)
    2 -> "●"  // circle   (yellow)
    3 -> "■"  // square   (green)
    else -> "?"
}

internal data class ChoiceTileState(
    val text: String,
    val showCorrect: Boolean,
    val isCorrect: Boolean,
    val isDimmed: Boolean,
    val isSelected: Boolean,
)

@Composable
internal fun ChoiceGrid(
    question: TriviaQuestion,
    choiceState: (Int) -> ChoiceTileState,
    onTap: ((Int) -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceTile(idx = 0, state = choiceState(0), onTap = onTap, modifier = Modifier.weight(1f))
            ChoiceTile(idx = 1, state = choiceState(1), onTap = onTap, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceTile(idx = 2, state = choiceState(2), onTap = onTap, modifier = Modifier.weight(1f))
            ChoiceTile(idx = 3, state = choiceState(3), onTap = onTap, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ChoiceTile(
    idx: Int,
    state: ChoiceTileState,
    onTap: ((Int) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val baseColor = KAHOOT_TILE_COLORS[idx]
    val color = when {
        state.showCorrect && state.isCorrect -> baseColor
        state.isDimmed -> baseColor.copy(alpha = 0.35f)
        else -> baseColor
    }
    Box(
        modifier = modifier
            .height(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .then(
                if (onTap != null) Modifier.clickable { onTap(idx) }
                else Modifier
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = state.text,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.showCorrect) {
                Icon(
                    imageVector = if (state.isCorrect) Icons.Filled.Check else Icons.Filled.Close,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun CountdownBar(deadline: Long, fullDurationMs: Long) {
    var now by remember { mutableStateOf(currentTimeMillis()) }
    LaunchedEffect(deadline) {
        while (now < deadline) {
            now = currentTimeMillis()
            delay(100)
        }
    }
    val remaining = (deadline - now).coerceAtLeast(0L)
    val progress = if (fullDurationMs > 0)
        (remaining.toFloat() / fullDurationMs.toFloat()).coerceIn(0f, 1f)
    else 0f
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        )
        Text(
            "${(remaining / 1000.0).let { kotlin.math.ceil(it).toInt() }}s",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ── Editor dialog ────────────────────────────────────────────────────────────

@Composable
private fun TriviaEditorDialog(
    initial: TriviaQuestionBank,
    onDismiss: () -> Unit,
    onSave: (TriviaQuestionBank) -> Unit,
) {
    var working by remember(initial) { mutableStateOf(initial) }

    fun updateQ(qid: String, transform: (TriviaQuestion) -> TriviaQuestion) {
        working = working.copy(
            questions = working.questions.map { if (it.id == qid) transform(it) else it }
        )
    }

    fun addQuestion() {
        val nextIdx = working.questions.size + 1
        val newQ = TriviaQuestion(
            id = "tq_${nextIdx}_${(0..999999).random()}",
            prompt = "",
            choices = (0 until TRIVIA_CHOICE_COUNT).map { TriviaChoice(it, "") },
            correctIdx = 0,
            timeLimitSec = 20,
        )
        working = working.copy(questions = working.questions + newQ)
    }

    fun deleteQuestion(qid: String) {
        working = working.copy(questions = working.questions.filter { it.id != qid })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Question bank (${working.questions.size})") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                working.questions.forEachIndexed { idx, q ->
                    QuestionEditor(
                        index = idx,
                        question = q,
                        canDelete = working.questions.size > 1,
                        onChange = { transform -> updateQ(q.id, transform) },
                        onDelete = { deleteQuestion(q.id) },
                    )
                }
                OutlinedButton(
                    onClick = { addQuestion() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add question")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(working) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun QuestionEditor(
    index: Int,
    question: TriviaQuestion,
    canDelete: Boolean,
    onChange: ((TriviaQuestion) -> TriviaQuestion) -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Q${index + 1}",
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            if (canDelete) {
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        OutlinedTextField(
            value = question.prompt,
            onValueChange = { v -> onChange { it.copy(prompt = v) } },
            label = { Text("Question") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 1, maxLines = 3,
            trailingIcon = {
                ClearTrailingIcon(question.prompt) {
                    onChange { it.copy(prompt = "") }
                }
            },
        )
        question.choices.forEachIndexed { cIdx, c ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(KAHOOT_TILE_COLORS[cIdx]),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        kahootChoiceLabel(cIdx),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                OutlinedTextField(
                    value = c.text,
                    onValueChange = { v ->
                        onChange {
                            it.copy(choices = it.choices.map { ch ->
                                if (ch.idx == cIdx) ch.copy(text = v) else ch
                            })
                        }
                    },
                    label = { Text("Answer ${cIdx + 1}") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    trailingIcon = {
                        ClearTrailingIcon(c.text) {
                            onChange {
                                it.copy(choices = it.choices.map { ch ->
                                    if (ch.idx == cIdx) ch.copy(text = "") else ch
                                })
                            }
                        }
                    },
                )
                val isCorrect = question.correctIdx == cIdx
                // Single check-icon button. Selected (green-filled) means
                // "this is the correct answer." Tapping any answer's check
                // moves the correct mark there — only one answer can be
                // correct at a time, mirroring Kahoot's UX.
                FilledIconToggleButton(
                    checked = isCorrect,
                    onCheckedChange = { onChange { it.copy(correctIdx = cIdx) } },
                    colors = IconButtonDefaults.filledIconToggleButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        checkedContainerColor = TriviaCorrectGreen,
                        checkedContentColor = Color.White,
                    ),
                ) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = if (isCorrect) "Correct answer" else "Mark as correct",
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = question.timeLimitSec.toString(),
                onValueChange = { v ->
                    val n = v.filter { it.isDigit() }.take(3).toIntOrNull() ?: 0
                    onChange { it.copy(timeLimitSec = n.coerceIn(5, 240)) }
                },
                label = { Text("Time (s)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    ClearTrailingIcon(question.timeLimitSec.toString()) {
                        onChange { it.copy(timeLimitSec = 5) }
                    }
                },
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text("Double pts", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium)
                AppSwitch(
                    checked = question.doublePoints,
                    onCheckedChange = { v -> onChange { it.copy(doublePoints = v) } },
                )
            }
        }
    }
}
