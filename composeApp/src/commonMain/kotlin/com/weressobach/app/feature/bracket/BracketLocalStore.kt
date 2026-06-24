package com.weressobach.app.feature.bracket

import com.weressobach.app.data.PlatformPreferences
import com.weressobach.app.model.BracketMatch
import com.weressobach.app.model.BracketRound
import com.weressobach.app.model.BracketState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Per-contest bracket persistence. Local-only — bracket is run by the host
 * phone; final placements get written to Supabase via the existing contest
 * results pipeline.
 */
class BracketLocalStore(private val prefs: PlatformPreferences) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private fun key(contestId: String) = "bracket_$contestId"

    fun load(contestId: String): BracketState? {
        val raw = prefs.getString(key(contestId)) ?: return null
        return try {
            json.decodeFromString(BracketState.serializer(), raw)
        } catch (_: Exception) {
            null
        }
    }

    fun save(state: BracketState) {
        prefs.putString(key(state.contestId), json.encodeToString(state))
    }

    fun clear(contestId: String) {
        prefs.putString(key(contestId), "")
    }
}

/**
 * Build a single-elimination bracket from a flat seed list.
 * Pads to the next power of two with byes — round-1 byes auto-advance.
 */
fun buildBracket(contestId: String, seedPlayerIds: List<String>): BracketState {
    if (seedPlayerIds.size < 2) {
        return BracketState(contestId = contestId, players = seedPlayerIds, rounds = emptyList())
    }
    val padded = seedPlayerIds.toMutableList()
    val target = nextPowerOfTwo(padded.size)
    while (padded.size < target) padded.add("")  // empty string = bye

    val firstRoundMatches = mutableListOf<BracketMatch>()
    var i = 0
    var matchIdx = 0
    while (i < padded.size) {
        val a = padded[i].takeIf { it.isNotBlank() }
        val b = padded[i + 1].takeIf { it.isNotBlank() }
        // Auto-advance when one slot is a bye.
        val winner = when {
            a != null && b == null -> a
            a == null && b != null -> b
            else -> null
        }
        firstRoundMatches.add(BracketMatch(matchIndex = matchIdx, playerA = a, playerB = b, winnerId = winner))
        matchIdx += 1
        i += 2
    }

    val rounds = mutableListOf(BracketRound(roundIndex = 0, matches = firstRoundMatches))
    // Build subsequent rounds as empty placeholders so the UI can show the
    // skeleton; winners get filled in as earlier matches resolve.
    var currentMatchCount = firstRoundMatches.size
    var roundIdx = 1
    while (currentMatchCount > 1) {
        val nextCount = currentMatchCount / 2
        val nextMatches = (0 until nextCount).map { idx ->
            BracketMatch(matchIndex = idx)
        }
        rounds.add(BracketRound(roundIndex = roundIdx, matches = nextMatches))
        currentMatchCount = nextCount
        roundIdx += 1
    }
    val withCascade = cascadeWinners(rounds)
    return BracketState(contestId = contestId, players = seedPlayerIds, rounds = withCascade)
}

/**
 * Push winners forward into the next round whenever a match has a winnerId,
 * then auto-advance any player whose opposing source-match is structurally
 * empty (i.e. fed by all-bye padding). Idempotent — used after every
 * winner-pick to materialize the next match-up.
 *
 * Bye propagation: in a bracket like 5-of-8 the last round-0 match has two
 * bye slots and produces no winner. The downstream slot it would feed must
 * be treated as "decided as empty", letting the other semifinalist walk
 * into the next round without a phantom opponent.
 */
fun cascadeWinners(rounds: List<BracketRound>): List<BracketRound> {
    val mutable = rounds.map { r -> r.copy(matches = r.matches.toMutableList()) }.toMutableList()
    for (rIdx in 0 until mutable.size - 1) {
        val current = mutable[rIdx].matches
        val next = mutable[rIdx + 1].matches.toMutableList()
        for (mIdx in current.indices) {
            val winner = current[mIdx].winnerId
            val targetIdx = mIdx / 2
            if (targetIdx >= next.size) continue
            val target = next[targetIdx]
            // First half of pair → playerA slot, second half → playerB slot.
            val updated = if (mIdx % 2 == 0) target.copy(playerA = winner)
                          else target.copy(playerB = winner)
            // If the winner changed mid-bracket and the next match was already
            // decided, clear that downstream winner so we don't carry stale state.
            val cleared = if (
                (mIdx % 2 == 0 && updated.playerA != target.playerA) ||
                (mIdx % 2 == 1 && updated.playerB != target.playerB)
            ) updated.copy(winnerId = null) else updated
            next[targetIdx] = cleared
        }

        // Auto-advance when one source slot is structurally empty (an
        // all-bye match cascading forward leaves the opposing slot null
        // forever; without this the bye-side player has no path out).
        for (mIdx in next.indices) {
            val match = next[mIdx]
            if (match.winnerId != null) continue
            val srcA = current.getOrNull(mIdx * 2)
            val srcB = current.getOrNull(mIdx * 2 + 1)
            val srcAEmpty = srcA != null && srcA.isStructurallyEmpty()
            val srcBEmpty = srcB != null && srcB.isStructurallyEmpty()
            next[mIdx] = when {
                srcBEmpty && match.playerA != null -> match.copy(winnerId = match.playerA)
                srcAEmpty && match.playerB != null -> match.copy(winnerId = match.playerB)
                else -> match
            }
        }
        mutable[rIdx + 1] = mutable[rIdx + 1].copy(matches = next)
    }
    return mutable
}

/** A match is "structurally empty" when both player slots are null and no
 *  winner was ever recorded — i.e. it was created by bye-padding and will
 *  never produce a real result. */
private fun BracketMatch.isStructurallyEmpty(): Boolean =
    playerA == null && playerB == null && winnerId == null

private fun nextPowerOfTwo(n: Int): Int {
    var p = 1
    while (p < n) p *= 2
    return p
}
