package com.weressobach.app.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * MissingFieldReporter — the single chokepoint for "we wanted to render a
 * label but the underlying field was null/blank."
 *
 * Behaviour:
 *  - **Dev / E2E / smoke-test builds** (set `setMode(Mode.Dev)` from App.kt):
 *    every report is logged loudly AND inserted into the Supabase
 *    `missing_fields` table. The OCR self-fix loop polls that table and
 *    asks Claude to fill the gap on the next iteration.
 *  - **Production builds** (default `Mode.Prod`):
 *    silent for the user; sampled telemetry to Supabase (1-in-N, rate-limited
 *    per session) so we still see frequency without spamming the table.
 *
 * UI sites should call `report(...)` and then render NOTHING for the missing
 * field. Never show "TBD", "Not added yet", or empty string fallbacks.
 *
 * Wiring: best-effort. If `init()` was never called, every report is a no-op
 * apart from a console line — failing safe is more important than failing
 * loud here, since this runs inside Composables on every recomposition.
 */
object MissingFieldReporter {
    enum class Mode { Prod, Dev }

    private var mode: Mode = Mode.Prod
    private var sink: ((MissingField) -> Unit)? = null
    private val seenThisSession = mutableSetOf<String>()
    private var sampleCounter = 0
    private val SAMPLE_RATE = 10  // log 1 in 10 in prod after first occurrence
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    data class MissingField(
        val entity: String,
        val id: String?,
        val field: String,
    )

    /**
     * Wire the reporter from App.kt at startup. `dev = true` for debug builds
     * or when the E2E env flag is set. `sink` is the Supabase insert hook —
     * pass null to skip remote reporting.
     */
    fun init(dev: Boolean, sink: ((MissingField) -> Unit)? = null) {
        mode = if (dev) Mode.Dev else Mode.Prod
        this.sink = sink
    }

    fun report(entity: String, id: String?, field: String) {
        val key = "$entity:$id:$field"
        val firstSeen = seenThisSession.add(key)

        when (mode) {
            Mode.Dev -> {
                if (firstSeen) {
                    println("[MissingField] $entity[$id].$field is blank — report to OCR self-fix loop")
                }
                emit(entity, id, field)
            }
            Mode.Prod -> {
                if (firstSeen) {
                    emit(entity, id, field)
                } else {
                    sampleCounter += 1
                    if (sampleCounter % SAMPLE_RATE == 0) emit(entity, id, field)
                }
            }
        }
    }

    private fun emit(entity: String, id: String?, field: String) {
        val s = sink ?: return
        val record = MissingField(entity = entity, id = id, field = field)
        scope.launch {
            try {
                s(record)
            } catch (_: Throwable) {
                // Swallow — telemetry must never break the UI.
            }
        }
    }
}

/**
 * Helper for the most common UI pattern:
 *   val name = user.name.orMissing("user", user.id, "name")
 *   if (name != null) Text(name)
 *
 * Returns null (instead of empty string) when the field is missing, so the
 * caller can hide the row entirely.
 */
fun String?.orMissing(entity: String, id: String?, field: String): String? {
    val trimmed = this?.takeIf { it.isNotBlank() }
    if (trimmed == null) {
        MissingFieldReporter.report(entity, id, field)
    }
    return trimmed
}
