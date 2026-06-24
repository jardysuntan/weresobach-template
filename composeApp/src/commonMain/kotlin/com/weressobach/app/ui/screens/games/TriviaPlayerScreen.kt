package com.weressobach.app.ui.screens.games

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.trivia.TriviaRepository
import com.weressobach.app.feature.trivia.computeLeaderboard
import com.weressobach.app.feature.trivia.isAnswerCorrect
import com.weressobach.app.feature.trivia.kahootScore
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.TRIVIA_CHOICE_COUNT
import com.weressobach.app.model.TriviaAnswer
import com.weressobach.app.model.TriviaPhase
import com.weressobach.app.model.TriviaSession
import com.weressobach.app.platform.currentTimeMillis
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.safeDrawingNoIme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Player view for Kahoot-style trivia. Guests open this from the Games tab
 * once the host has pressed Start. The phone polls `trivia_sessions` every
 * 600ms; when the phase is QUESTION the four colored tiles light up and a
 * tap POSTs to `trivia_answers`.
 *
 * The player never sees the question prompt or the correct index until the
 * host reveals — that matches Kahoot's "phone is just a buzzer" design, and
 * also keeps the data leak surface area minimal (we only send the choice
 * count, time limit, and double-points flag with the broadcast — the actual
 * prompt + correct answer stay on the host's phone).
 *
 * Open question: right now we DO show prompt text on the player screen so
 * players who don't have line-of-sight to the host's phone can still play.
 * Set [SHOW_PROMPT_ON_PLAYER] = false for a stricter Kahoot replica.
 */
@Composable
fun TriviaPlayerScreen(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onBack: () -> Unit,
) {
    val triviaRepo = remember { TriviaRepository() }
    val myGuestId = remember { repository.getOrCreateGuestId() }
    val scope = rememberCoroutineScope()

    var session by remember(contest.id) { mutableStateOf<TriviaSession?>(null) }
    var answers by remember(contest.id) { mutableStateOf<List<TriviaAnswer>>(emptyList()) }
    var myAnswerLocally by remember(contest.id) { mutableStateOf<MyAnswerSnapshot?>(null) }

    // Lightweight question metadata we get from the session row. Since we
    // don't sync the question bank itself, we cap player UI to what we know:
    // the choice count is always 4. Time-limit + prompt would need to be
    // broadcast separately; for v1 we assume host shares phone for prompts
    // and timer comes from phaseDeadline - questionStartedAt.
    LaunchedEffect(contest.id) {
        while (true) {
            triviaRepo.fetchSession(contest.id).onSuccess { fresh ->
                // Reset local "I answered" snapshot when the host advances Q.
                val prev = session
                if (prev != null && fresh != null &&
                    fresh.currentQuestionIdx != prev.currentQuestionIdx
                ) {
                    myAnswerLocally = null
                }
                session = fresh
            }
            delay(600)
        }
    }
    LaunchedEffect(session?.id, session?.currentQuestionIdx) {
        val sid = session?.id ?: return@LaunchedEffect
        while (true) {
            triviaRepo.fetchAnswers(sid).onSuccess { answers = it }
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
        }

        val s = session
        // Re-derive each poll so adopting a different guest id flips the
        // "you're in" branch immediately.
        val myCurrentGuestId = remember(session) { repository.getOrCreateGuestId() }
        val myCurrentName = config.guests.firstOrNull { it.id == myCurrentGuestId }?.name.orEmpty()
        when {
            s == null -> WaitingCard("Waiting for the host to set up trivia…")
            s.phase == TriviaPhase.LOBBY -> {
                LobbyJoinCard(
                    guests = config.guests,
                    myCurrentGuestId = myCurrentGuestId,
                    hasJoined = myCurrentGuestId in s.joinedPlayerIds,
                    joinedPlayerIds = s.joinedPlayerIds,
                    onJoinAs = { guestId, typedName ->
                        scope.launch {
                            // 1. Adopt the picked guest's id as this device's
                            // identity so future answers + score attribution
                            // hit the right row.
                            if (guestId != null && guestId != myCurrentGuestId) {
                                repository.setGuestId(guestId)
                            }
                            // 2. Optionally rename the guest if the joiner
                            // edited the prefilled name (or typed a new one).
                            val effectiveId = guestId ?: repository.getOrCreateGuestId()
                            val trimmed = typedName?.trim().orEmpty()
                            if (trimmed.isNotEmpty()) {
                                val currentName = config.guests.firstOrNull { it.id == effectiveId }?.name.orEmpty()
                                if (trimmed != currentName) {
                                    triviaRepo.setGuestName(effectiveId, trimmed)
                                }
                            }
                            // 3. Register on the session.
                            triviaRepo.joinSession(s.id, effectiveId)
                            triviaRepo.fetchSession(contest.id).onSuccess { session = it }
                        }
                    },
                )
            }
            s.phase == TriviaPhase.INTRO -> {
                val publicQ = s.questionsPublic.firstOrNull { it.idx == s.currentQuestionIdx }
                AppCard {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Q${s.currentQuestionIdx + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Get ready!",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold)
                        if (publicQ?.prompt?.isNotBlank() == true) {
                            Text(
                                publicQ.prompt,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            s.phase == TriviaPhase.QUESTION -> {
                val myAnswer = myAnswerLocally
                if (myAnswer != null && myAnswer.questionIdx == s.currentQuestionIdx) {
                    LockedInCard(myAnswer)
                } else {
                    PlayerQuestionPanel(
                        session = s,
                        onPick = { choiceIdx ->
                            val q = s.questionStartedAt ?: currentTimeMillis()
                            val now = currentTimeMillis()
                            val responseMs = (now - q).coerceAtLeast(0L)
                            // Player can't know correctness — host's editor
                            // stays private. So we POST as un-judged (server
                            // can recompute, but for v1 the host's UI just
                            // sees the choiceIdx and decides correctness at
                            // reveal time). Compute optimistic correctness +
                            // points to nothing here — set isCorrect=false /
                            // points=0 and let host recompute on reveal.
                            //
                            // Wait — that's wrong: we need correctness pinned
                            // at answer time so leaderboards work. The host
                            // would need to recompute via the local bank.
                            //
                            // Best practical option: store choiceIdx +
                            // responseMs on the row, leave isCorrect / points
                            // as 0/false, and have the host overwrite them on
                            // reveal. But that requires update-by-host. For
                            // now we just submit with isCorrect=false and let
                            // the host's local computeLeaderboard call ignore
                            // the stored points and recompute from local bank.
                            scope.launch {
                                triviaRepo.submitAnswer(
                                    sessionId = s.id,
                                    contestId = contest.id,
                                    questionIdx = s.currentQuestionIdx,
                                    guestId = myGuestId,
                                    choiceIdx = choiceIdx,
                                    answeredAt = now,
                                    isCorrect = false,  // host re-judges
                                    points = 0,
                                )
                            }
                            myAnswerLocally = MyAnswerSnapshot(
                                questionIdx = s.currentQuestionIdx,
                                choiceIdx = choiceIdx,
                                responseTimeMs = responseMs,
                            )
                        },
                    )
                }
            }
            s.phase == TriviaPhase.REVEAL -> {
                PlayerRevealCard(
                    session = s,
                    myAnswerLocal = myAnswerLocally,
                    answers = answers,
                    myGuestId = myCurrentGuestId,
                    nameOf = { gid -> config.guests.firstOrNull { it.id == gid }?.name ?: "—" },
                )
            }
            s.phase == TriviaPhase.LEADERBOARD -> {
                PlayerLeaderboardCard(
                    answers = answers,
                    playerIds = answers.map { it.guestId }.distinct(),
                    myGuestId = myGuestId,
                    nameOf = { gid -> config.guests.firstOrNull { it.id == gid }?.name ?: "—" },
                )
            }
            s.phase == TriviaPhase.FINAL -> {
                PlayerFinalCard(
                    answers = answers,
                    playerIds = answers.map { it.guestId }.distinct(),
                    myGuestId = myGuestId,
                    nameOf = { gid -> config.guests.firstOrNull { it.id == gid }?.name ?: "—" },
                )
            }
        }
    }
}

private data class MyAnswerSnapshot(
    val questionIdx: Int,
    val choiceIdx: Int,
    val responseTimeMs: Long,
)

@Composable
private fun WaitingCard(message: String) {
    AppCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Trivia", style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PlayerQuestionPanel(
    session: TriviaSession,
    onPick: (Int) -> Unit,
) {
    // Pull the public question for this index (broadcast by the host on
    // lobby open + every edit, see migration 016). When missing — e.g.
    // the player joined an older session pre-migration — fall back to the
    // generic "Pick your answer" prompt.
    val publicQ = session.questionsPublic.firstOrNull { it.idx == session.currentQuestionIdx }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Q${session.currentQuestionIdx + 1}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    publicQ?.prompt?.takeIf { it.isNotBlank() } ?: "Pick your answer",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (publicQ?.doublePoints == true) {
                    Text(
                        "⚡ Double points",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                val deadline = session.phaseDeadline
                val started = session.questionStartedAt
                if (deadline != null && started != null) {
                    val full = (deadline - started).coerceAtLeast(1L)
                    CountdownBarPlayer(deadline = deadline, fullDurationMs = full)
                }
            }
        }
        ColorTileGrid(
            onTap = onPick,
            choiceTexts = publicQ?.choices.orEmpty(),
        )
    }
}

@Composable
private fun LockedInCard(myAnswer: MyAnswerSnapshot) {
    AppCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(KAHOOT_TILE_COLORS[myAnswer.choiceIdx]),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        kahootChoiceLabel(myAnswer.choiceIdx),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Locked in!", fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Answered in ${myAnswer.responseTimeMs / 1000.0}s",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text(
                "Wait for everyone else to finish.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun PlayerRevealCard(
    session: TriviaSession,
    myAnswerLocal: MyAnswerSnapshot?,
    answers: List<TriviaAnswer>,
    myGuestId: String,
    nameOf: (String) -> String,
) {
    val questionIdx = session.currentQuestionIdx
    val publicQ = session.questionsPublic.firstOrNull { it.idx == questionIdx }
    val correctIdx = publicQ?.correctIdx
    val correctText = correctIdx?.let { publicQ.choices.getOrNull(it) }

    // The player's authoritative answer comes from the polled answers list
    // (host re-judges and writes `isCorrect` at reveal time). Fall back to
    // the local snapshot for choice/timing if the row hasn't synced yet.
    val myAnswerRow = answers.firstOrNull {
        it.guestId == myGuestId && it.questionIdx == questionIdx
    }
    val didAnswer = myAnswerRow != null ||
        (myAnswerLocal != null && myAnswerLocal.questionIdx == questionIdx)
    val isCorrect = when {
        myAnswerRow != null -> myAnswerRow.isCorrect
        myAnswerLocal != null && correctIdx != null ->
            myAnswerLocal.questionIdx == questionIdx && myAnswerLocal.choiceIdx == correctIdx
        else -> false
    }
    val myChoiceIdx = myAnswerRow?.choiceIdx ?: myAnswerLocal?.choiceIdx

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Q${questionIdx + 1} reveal",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    !didAnswer -> Text(
                        "You didn't answer this one.",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    )
                    isCorrect -> Text(
                        "✅ You got it right!",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TriviaCorrectGreen,
                    )
                    else -> Text(
                        "❌ You got it wrong",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                if (correctIdx != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(KAHOOT_TILE_COLORS[correctIdx]),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                kahootChoiceLabel(correctIdx),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Correct answer",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                correctText?.takeIf { it.isNotBlank() }
                                    ?: kahootChoiceLabel(correctIdx),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                if (myChoiceIdx != null && myChoiceIdx != correctIdx) {
                    val yourText = publicQ?.choices?.getOrNull(myChoiceIdx)
                    Text(
                        "Your pick: ${kahootChoiceLabel(myChoiceIdx)}" +
                            (yourText?.takeIf { it.isNotBlank() }?.let { " — $it" } ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = KAHOOT_TILE_COLORS[myChoiceIdx],
                    )
                }
            }
        }
        // Mini standings inline so guests see the leaderboard right after
        // each question without depending on the host advancing the phase.
        PlayerLeaderboardCard(
            answers = answers,
            playerIds = answers.map { it.guestId }.distinct(),
            myGuestId = myGuestId,
            nameOf = nameOf,
        )
    }
}

@Composable
private fun PlayerLeaderboardCard(
    answers: List<TriviaAnswer>,
    playerIds: List<String>,
    myGuestId: String,
    nameOf: (String) -> String,
) {
    // Player can only sum the stored `points` field — those are authoritative
    // once the host writes them on reveal. Until then we just sort by
    // correct-count as a rough preview.
    val byPlayer = answers.groupBy { it.guestId }
    val rows = playerIds.map { gid ->
        val rs = byPlayer[gid].orEmpty()
        gid to rs.sumOf { it.points }
    }.sortedByDescending { it.second }

    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Leaderboard", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            rows.forEachIndexed { idx, (gid, pts) ->
                val isMe = gid == myGuestId
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${idx + 1}.", modifier = Modifier.width(28.dp),
                        fontWeight = FontWeight.SemiBold)
                    Text(
                        if (isMe) "${nameOf(gid)} (you)" else nameOf(gid),
                        modifier = Modifier.weight(1f),
                        fontWeight = if (isMe) FontWeight.Bold else FontWeight.Normal,
                        color = if (isMe) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                    )
                    Text("$pts", fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            Text(
                "Your scoreboard updates as the host reveals each question.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PlayerFinalCard(
    answers: List<TriviaAnswer>,
    playerIds: List<String>,
    myGuestId: String,
    nameOf: (String) -> String,
) {
    val byPlayer = answers.groupBy { it.guestId }
    val rows = playerIds.map { gid ->
        val rs = byPlayer[gid].orEmpty()
        gid to rs.sumOf { it.points }
    }.sortedByDescending { it.second }
    val myPlace = rows.indexOfFirst { it.first == myGuestId }
    val myPts = rows.firstOrNull { it.first == myGuestId }?.second ?: 0

    AppCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Final results", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            if (myPlace >= 0) {
                Text(
                    "You finished ${ordinal(myPlace + 1)} with $myPts pts",
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.height(4.dp))
            rows.take(5).forEachIndexed { idx, (gid, pts) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (idx < 3) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            tint = when (idx) {
                                0 -> Color(0xFFFFD700)
                                1 -> Color(0xFFC0C0C0)
                                else -> Color(0xFFCD7F32)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    } else {
                        Text("${idx + 1}.", modifier = Modifier.width(28.dp))
                    }
                    Text(nameOf(gid), modifier = Modifier.weight(1f),
                        fontWeight = if (gid == myGuestId) FontWeight.Bold else FontWeight.Normal)
                    Text("$pts", fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private fun ordinal(n: Int): String {
    val s = n.toString()
    return when {
        n % 100 in 11..13 -> "${s}th"
        n % 10 == 1 -> "${s}st"
        n % 10 == 2 -> "${s}nd"
        n % 10 == 3 -> "${s}rd"
        else -> "${s}th"
    }
}

@Composable
private fun ColorTileGrid(onTap: (Int) -> Unit, choiceTexts: List<String> = emptyList()) {
    fun textFor(idx: Int) = choiceTexts.getOrNull(idx)?.takeIf { it.isNotBlank() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigColorTile(0, onTap, textFor(0), Modifier.weight(1f))
            BigColorTile(1, onTap, textFor(1), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigColorTile(2, onTap, textFor(2), Modifier.weight(1f))
            BigColorTile(3, onTap, textFor(3), Modifier.weight(1f))
        }
    }
}

@Composable
private fun BigColorTile(
    idx: Int,
    onTap: (Int) -> Unit,
    answerText: String?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .height(140.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(KAHOOT_TILE_COLORS[idx])
            .clickable { onTap(idx) }
            .padding(12.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            kahootChoiceLabel(idx),
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = if (answerText.isNullOrBlank())
                MaterialTheme.typography.displaySmall
            else MaterialTheme.typography.titleLarge,
        )
        if (!answerText.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                answerText,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 3,
            )
        }
    }
}

/**
 * Lobby card for the joiner. Two states:
 *
 * Pre-join — pick which trip guest you're playing as (most common on shared
 * phones), or expand "Not on the list?" to type a new name. Already-joined
 * guests are greyed out so you don't accidentally double-claim.
 *
 * Post-join — confirmation state ("you're in · N joined") while everyone
 * waits for the host to Start.
 */
@Composable
private fun LobbyJoinCard(
    guests: List<com.weressobach.app.model.User>,
    myCurrentGuestId: String,
    hasJoined: Boolean,
    joinedPlayerIds: List<String>,
    onJoinAs: (guestId: String?, typedName: String?) -> Unit,
) {
    if (hasJoined) {
        AppCard {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    "You're in!",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                val joinedCount = joinedPlayerIds.size
                Text(
                    "$joinedCount player${if (joinedCount == 1) "" else "s"} joined · waiting for the host to start.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    // Default selection: the device's current identity, if it's in the crew
    // — otherwise null, forcing the joiner to make a real choice.
    var selectedId by remember { mutableStateOf(
        guests.firstOrNull { it.id == myCurrentGuestId }?.id
    ) }
    var showTypeNewName by remember { mutableStateOf(false) }
    var typedName by remember { mutableStateOf("") }
    val sorted = remember(guests) { guests.sortedBy { it.name.lowercase() } }

    AppCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Who are you playing as?",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Tap your name — the host's scoreboard will use it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            sorted.forEach { g ->
                val alreadyJoined = g.id in joinedPlayerIds
                val isPicked = !showTypeNewName && selectedId == g.id
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isPicked) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        )
                        .clickable(enabled = !alreadyJoined) {
                            selectedId = g.id
                            showTypeNewName = false
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        g.name.ifBlank { "(unnamed)" },
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (alreadyJoined)
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    if (alreadyJoined) {
                        Text(
                            "joined",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    } else if (isPicked) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // Fallback for joiners who aren't in the crew yet — taps create
            // a new guest row via the existing name-PATCH path.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (showTypeNewName) MaterialTheme.colorScheme.tertiaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
                    )
                    .clickable {
                        showTypeNewName = true
                        selectedId = null
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (showTypeNewName) "Type your name below ↓" else "Not on the list? Type a name",
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showTypeNewName) {
                OutlinedTextField(
                    value = typedName,
                    onValueChange = { typedName = it },
                    label = { Text("Your name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(typedName) { typedName = "" } },
                )
            }

            val canJoin = (selectedId != null && !showTypeNewName) ||
                (showTypeNewName && typedName.trim().isNotEmpty())
            Button(
                onClick = {
                    if (showTypeNewName) onJoinAs(null, typedName)
                    else onJoinAs(selectedId, null)
                },
                enabled = canJoin,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Join lobby")
            }
        }
    }
}

@Composable
private fun CountdownBarPlayer(deadline: Long, fullDurationMs: Long) {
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
