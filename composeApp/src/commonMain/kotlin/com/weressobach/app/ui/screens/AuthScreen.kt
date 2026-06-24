package com.weressobach.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardOptions
import com.weressobach.app.data.AuthRepository
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

private enum class AuthMode { SignIn, SignUp }

@Composable
fun AuthScreen(
    authRepository: AuthRepository,
    onAuthenticated: () -> Unit,
    onJoinAsGuest: () -> Unit,
    // Optional: shown when the screen is reached mid-session (e.g. Settings
    // > Sign In on a single-trip-locked build) so the user can back out
    // without authenticating. When null, no back affordance is rendered.
    onBack: (() -> Unit)? = null,
) {
    var mode by remember { mutableStateOf(AuthMode.SignIn) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showSignIn by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var resetInFlight by remember { mutableStateOf(false) }
    var resetStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val dismissInteraction = remember { MutableInteractionSource() }

    fun submit() {
        val trimmedEmail = email.trim()
        when {
            trimmedEmail.isBlank() -> errorMessage = "Email is required"
            password.isBlank() -> errorMessage = "Password is required"
            password.length < 6 -> errorMessage = "Password must be at least 6 characters"
            else -> {
                loading = true
                errorMessage = null
                focusManager.clearFocus()
                scope.launch {
                    val result = if (mode == AuthMode.SignIn) {
                        authRepository.signIn(trimmedEmail, password)
                    } else {
                        authRepository.signUp(trimmedEmail, password)
                    }
                    loading = false
                    result.onSuccess { onAuthenticated() }
                    result.onFailure { err ->
                        errorMessage = err.message ?: "Something went wrong"
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = dismissInteraction,
                indication = null,
            ) { focusManager.clearFocus() }
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (onBack != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                    )
                }
            }
        } else {
            Spacer(Modifier.height(48.dp))
        }

        Text(
            text = "We're so Bach",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = "Group trips, one app",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(32.dp))

        // Primary CTA: Join a trip (no account needed)
        Button(
            onClick = onJoinAsGuest,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text("Join a Trip", style = MaterialTheme.typography.titleMedium)
        }

        Text(
            text = "No account needed — just enter an invite code",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(8.dp))

        // Divider
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // Secondary: Sign in / Sign up (for hosts)
        if (!showSignIn) {
            TextButton(onClick = { showSignIn = true }) {
                Text("Host a trip? Sign in or create an account")
            }
        } else {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TabRow(
                        selectedTabIndex = mode.ordinal,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Tab(
                            selected = mode == AuthMode.SignIn,
                            onClick = {
                                mode = AuthMode.SignIn
                                errorMessage = null
                            },
                            text = { Text("Sign In") },
                        )
                        Tab(
                            selected = mode == AuthMode.SignUp,
                            onClick = {
                                mode = AuthMode.SignUp
                                errorMessage = null
                            },
                            text = { Text("Sign Up") },
                        )
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            errorMessage = null
                        },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = { ClearTrailingIcon(email) { email = ""; errorMessage = null } },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(androidx.compose.ui.focus.FocusDirection.Down) }
                        ),
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            errorMessage = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        visualTransformation = PasswordVisualTransformation(),
                        trailingIcon = { ClearTrailingIcon(password) { password = ""; errorMessage = null } },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submit() }
                        ),
                    )

                    Button(
                        onClick = { submit() },
                        enabled = !loading,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (mode == AuthMode.SignIn) "Sign In" else "Sign Up")
                    }

                    if (errorMessage != null) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (mode == AuthMode.SignIn) {
                        TextButton(
                            onClick = {
                                resetEmail = email.trim()
                                resetStatus = null
                                showResetDialog = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Forgot password?")
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { if (!resetInFlight) showResetDialog = false },
            title = { Text("Reset your password") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Enter your email and we'll send a reset link. " +
                                "Open the email on this device, tap the link, and follow the steps to pick a new password."
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            resetStatus = null
                        },
                        label = { Text("Email") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = { ClearTrailingIcon(resetEmail) { resetEmail = ""; resetStatus = null } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                    resetStatus?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = resetEmail.trim()
                        if (trimmed.isBlank()) {
                            resetStatus = "Email is required"
                            return@TextButton
                        }
                        resetInFlight = true
                        resetStatus = null
                        scope.launch {
                            val res = authRepository.sendPasswordReset(trimmed)
                            resetInFlight = false
                            res.onSuccess {
                                resetStatus = "If an account exists for $trimmed, a reset email is on the way. " +
                                        "Check your inbox (and spam)."
                            }
                            res.onFailure { err ->
                                resetStatus = err.message ?: "Something went wrong"
                            }
                        }
                    },
                    enabled = !resetInFlight,
                ) {
                    if (resetInFlight) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Send reset email")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    enabled = !resetInFlight,
                ) { Text("Close") }
            },
        )
    }
}
