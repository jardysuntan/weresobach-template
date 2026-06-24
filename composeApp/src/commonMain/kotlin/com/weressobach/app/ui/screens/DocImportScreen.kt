package com.weressobach.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.BridgeClient
import com.weressobach.app.model.ParsedTripData
import com.weressobach.app.platform.PickedFile
import com.weressobach.app.platform.PlatformFilePicker
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

// MIME types we'll accept. Server-side extraction is needed for pdf/docx; the rest
// decode as text client-side.
private val UPLOAD_MIME_TYPES = listOf(
    "text/plain",
    "text/markdown",
    "text/html",
    "text/csv",
    "application/json",
    "application/pdf",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document", // .docx
    "application/msword", // .doc (legacy; server extraction may refuse)
)

private val CLIENT_DECODE_EXTENSIONS = setOf("txt", "md", "markdown", "html", "htm", "csv", "json")
private val SERVER_EXTRACT_EXTENSIONS = setOf("pdf", "docx", "doc")

private fun fileExtension(name: String): String =
    name.substringAfterLast('.', missingDelimiterValue = "").lowercase()

@Composable
fun DocImportScreen(
    bridgeClient: BridgeClient,
    onBack: () -> Unit,
    onParsed: (parsed: ParsedTripData, provider: String, warnings: List<String>) -> Unit,
    /**
     * When non-null, the LLM is told to reuse these ids instead of minting new
     * ones. Set this when opening from the "Add to trip" entry point so pastes
     * like "Yangzi's ig is @foo" update rather than duplicate.
     */
    existing: BridgeClient.ExistingContext? = null,
    /** Current trip's location, forwarded to the venue-geocoder as a
     *  region hint. Null on the create-trip-from-doc flow (no trip yet). */
    tripLocation: String? = null,
) {
    val isAdditive = existing != null && !existing.isEmpty()
    var docText by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var ingestStatus by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showFilePicker by remember { mutableStateOf(false) }
    var showGDocField by remember { mutableStateOf(false) }
    var gdocUrl by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    // Per-user identifier for the bridge's 5/day extract cap. Prefer the
    // Supabase auth id; fall back to the device's anon guest id so even
    // unauthenticated callers get rate-limited individually.
    val creatorId = remember {
        com.weressobach.app.data.AppDependencies.authRepository.currentUserId()
            ?: com.weressobach.app.data.AppDependencies.configRepository.getOrCreateGuestId()
    }
    val clipboard = LocalClipboardManager.current

    PlatformFilePicker(
        show = showFilePicker,
        mimeTypes = UPLOAD_MIME_TYPES,
        onFilePicked = { picked ->
            showFilePicker = false
            handlePickedFile(picked, bridgeClient, scope,
                onStart = { loading = true; error = null; ingestStatus = it },
                onText = { text, label ->
                    docText = text
                    loading = false
                    ingestStatus = label
                },
                onError = { msg ->
                    loading = false
                    error = msg
                    ingestStatus = null
                },
            )
        },
        onDismiss = { showFilePicker = false },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isAdditive) "Add to trip" else "Import trip doc",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (isAdditive)
                        "Paste anything you want to add to this trip — an Airbnb confirmation, a group of Instagram handles, \"moved dinner to 8pm\", whatever. " +
                            "Existing guests and venues will be matched by name and updated; new stuff gets added."
                    else
                        "Upload a file, fetch a Google Doc, or paste text directly. " +
                            "The LLM will extract guests, venues, events, and housings for you to review " +
                            "before anything is written to the trip.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Source buttons
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedButton(
                        onClick = { showFilePicker = true },
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Upload file")
                    }
                    OutlinedButton(
                        onClick = { showGDocField = !showGDocField },
                        enabled = !loading,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(if (showGDocField) "Hide Google Doc" else "Google Doc URL")
                    }
                }
                Text(
                    ".txt, .md, .csv, .html, .json upload as-is. .pdf and .docx are extracted server-side.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (showGDocField) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clip = clipboard.getText()?.text?.trim().orEmpty()
                                if (clip.isEmpty()) {
                                    error = "Clipboard is empty — copy your Google Doc URL first."
                                } else {
                                    error = null
                                    gdocUrl = clip
                                }
                            },
                            enabled = !loading,
                        ) {
                            Icon(
                                Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                modifier = Modifier.height(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Paste from clipboard")
                        }
                    }
                    OutlinedTextField(
                        value = gdocUrl,
                        onValueChange = { gdocUrl = it },
                        label = { Text("Google Doc URL") },
                        placeholder = { Text("https://docs.google.com/document/d/…") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !loading,
                        trailingIcon = { ClearTrailingIcon(gdocUrl) { gdocUrl = "" } },
                    )
                    Text(
                        "The doc must be shared as \"Anyone with the link → Viewer.\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            val url = gdocUrl.trim()
                            if (url.isEmpty()) {
                                error = "Paste a Google Doc URL first."
                                return@Button
                            }
                            error = null
                            loading = true
                            ingestStatus = "Fetching Google Doc…"
                            scope.launch {
                                val res = bridgeClient.fetchGoogleDocText(url)
                                loading = false
                                res.onSuccess { t ->
                                    docText = t
                                    ingestStatus = "Loaded Google Doc (${t.length} chars)."
                                }
                                res.onFailure { e ->
                                    ingestStatus = null
                                    error = e.message ?: "Couldn't fetch Google Doc."
                                }
                            }
                        },
                        enabled = !loading && gdocUrl.isNotBlank(),
                    ) { Text("Fetch Google Doc") }
                }

                if (ingestStatus != null) {
                    Text(
                        ingestStatus!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                OutlinedTextField(
                    value = docText,
                    onValueChange = { docText = it },
                    label = { Text("Trip document text") },
                    placeholder = { Text("Paste your planning doc, itinerary, notes, etc.") },
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    enabled = !loading,
                    minLines = 14,
                    trailingIcon = { ClearTrailingIcon(docText) { docText = "" } },
                )

                if (error != null) {
                    Text(
                        error ?: "",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = {
                            val text = docText.trim()
                            if (text.isEmpty()) {
                                error = "Upload a file, fetch a Google Doc, or paste text first."
                                return@Button
                            }
                            error = null
                            loading = true
                            ingestStatus = "Extracting with LLM…"
                            scope.launch {
                                when (val r = bridgeClient.extractTripData(
                                    text,
                                    existing,
                                    tripLocation,
                                    creatorId = creatorId,
                                )) {
                                    is BridgeClient.ExtractResult.Success -> {
                                        loading = false
                                        onParsed(r.data, "${r.provider} (${r.model})", r.warnings)
                                    }
                                    is BridgeClient.ExtractResult.Failure -> {
                                        loading = false
                                        ingestStatus = null
                                        error = r.message
                                    }
                                }
                            }
                        },
                        enabled = !loading,
                    ) {
                        Text(if (loading) "Working…" else "Extract with LLM")
                    }
                    if (loading) {
                        Spacer(Modifier.width(4.dp))
                        CircularProgressIndicator(modifier = Modifier.height(20.dp))
                    }
                }
            }
        }
    }
}

private fun handlePickedFile(
    picked: PickedFile,
    bridgeClient: BridgeClient,
    scope: kotlinx.coroutines.CoroutineScope,
    onStart: (String) -> Unit,
    onText: (text: String, label: String) -> Unit,
    onError: (String) -> Unit,
) {
    val ext = fileExtension(picked.fileName)
    when {
        ext in CLIENT_DECODE_EXTENSIONS -> {
            onStart("Reading ${picked.fileName}…")
            // Decode as UTF-8 (covers the common case). If the file has a BOM, strip it.
            val decoded = try {
                val raw = picked.bytes.decodeToString()
                if (raw.isNotEmpty() && raw[0] == '\uFEFF') raw.substring(1) else raw
            } catch (e: Exception) {
                onError("Couldn't read ${picked.fileName}: ${e.message ?: "decode failed"}")
                return
            }
            if (decoded.isBlank()) onError("${picked.fileName} was empty.")
            else onText(decoded, "Loaded ${picked.fileName} (${decoded.length} chars).")
        }
        ext in SERVER_EXTRACT_EXTENSIONS -> {
            onStart("Extracting text from ${picked.fileName}…")
            scope.launch {
                val res = bridgeClient.extractDocText(picked.fileName, picked.bytes, creatorId = null)
                res.onSuccess { t -> onText(t, "Extracted ${picked.fileName} (${t.length} chars).") }
                res.onFailure { e ->
                    onError(e.message ?: "Server extraction failed for ${picked.fileName}.")
                }
            }
        }
        else -> onError(
            "Unsupported file type .$ext. Supported: .txt, .md, .csv, .html, .json, .pdf, .docx"
        )
    }
}
