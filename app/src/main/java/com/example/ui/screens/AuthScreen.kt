package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassTextField
import com.example.ui.components.LiquidGlassBackdrop
import com.example.ui.components.SumerGramLogoMark
import com.example.ui.theme.SumerTheme
import com.example.ui.viewmodel.AuthUiState

private enum class MinimalAuthMode { LOGIN, REGISTER }

/**
 * Clean, minimal iOS-inspired authentication screens on a plain solid background.
 * Login: SumerGram logo, app name, email, password, login button, create account link.
 * Register: display name, username, email, password, confirm password, create account button, login link.
 */
@Composable
fun AuthScreen(
    state: AuthUiState,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String, String) -> Unit,
    onResetPassword: (String) -> Unit = {},
    onClearFeedback: () -> Unit,
) {
    val glass = SumerTheme.glass
    var mode by remember { mutableStateOf(MinimalAuthMode.LOGIN) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }

    var displayNameError by remember { mutableStateOf<String?>(null) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }

    val errInvalidEmail = stringResource(R.string.auth_error_invalid_email)
    val errIdentifierEmpty = stringResource(R.string.auth_error_identifier_empty)
    val errShortPassword = stringResource(R.string.auth_error_short_password)
    val errPasswordMismatch = stringResource(R.string.auth_error_password_mismatch)
    val errDisplayName = stringResource(R.string.auth_error_display_name)
    val errUsername = stringResource(R.string.auth_error_username)

    LiquidGlassBackdrop(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (mode == MinimalAuthMode.LOGIN) {
                SumerGramLogoMark(size = 76.dp)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = glass.textPrimary,
                )
                Spacer(Modifier.height(32.dp))
            } else {
                Spacer(Modifier.height(8.dp))
            }

            if (!state.keyConfigured) {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 400.dp)
                        .padding(bottom = 16.dp)
                        .testTag("auth_missing_key_banner"),
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = glass.warning,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auth_no_key_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = glass.warning,
                            )
                            Text(
                                text = stringResource(R.string.auth_no_key_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = mode,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "minimal_auth_mode",
                modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp),
            ) { currentMode ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (currentMode == MinimalAuthMode.REGISTER) {
                        GlassTextField(
                            value = displayName,
                            onValueChange = { displayName = it; displayNameError = null },
                            label = stringResource(R.string.auth_display_name),
                            leadingIcon = Icons.Outlined.Person,
                            errorText = displayNameError,
                            testTag = "auth_display_name_input",
                        )
                        GlassTextField(
                            value = username,
                            onValueChange = { username = it.replace(" ", ""); usernameError = null },
                            label = stringResource(R.string.auth_username),
                            leadingIcon = Icons.Outlined.AlternateEmail,
                            errorText = usernameError,
                            testTag = "auth_username_input",
                        )
                    }

                    GlassTextField(
                        value = email,
                        onValueChange = { email = it; emailError = null },
                        label = if (currentMode == MinimalAuthMode.LOGIN) {
                            stringResource(R.string.auth_email_or_username)
                        } else {
                            stringResource(R.string.auth_email)
                        },
                        leadingIcon = if (currentMode == MinimalAuthMode.LOGIN) Icons.Outlined.Person else Icons.Outlined.Email,
                        errorText = emailError,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (currentMode == MinimalAuthMode.LOGIN) KeyboardType.Text else KeyboardType.Email
                        ),
                        testTag = "auth_email_input",
                    )

                    GlassTextField(
                        value = password,
                        onValueChange = { password = it; passwordError = null },
                        label = stringResource(R.string.auth_password),
                        leadingIcon = Icons.Outlined.Lock,
                        errorText = passwordError,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password",
                                    tint = glass.textSecondary,
                                )
                            }
                        },
                        testTag = "auth_password_input",
                    )

                    if (currentMode == MinimalAuthMode.REGISTER) {
                        GlassTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it; confirmError = null },
                            label = stringResource(R.string.auth_confirm_password),
                            leadingIcon = Icons.Outlined.Lock,
                            errorText = confirmError,
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            testTag = "auth_confirm_password_input",
                        )
                    }

                    if (!state.error.isNullOrBlank()) {
                        Text(
                            text = state.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.destructive,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    } else if (!state.infoMessage.isNullOrBlank()) {
                        Text(
                            text = state.infoMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.online,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                        )
                    }

                    Spacer(Modifier.height(4.dp))

                    GlassPrimaryButton(
                        text = if (currentMode == MinimalAuthMode.LOGIN) {
                            stringResource(R.string.auth_login_button)
                        } else {
                            stringResource(R.string.auth_create_account_link)
                        },
                        loading = state.isLoading,
                        onClick = {
                            val cleanIdentifier = email.trim().lowercase()
                            if (currentMode == MinimalAuthMode.LOGIN) {
                                if (cleanIdentifier.isEmpty()) {
                                    emailError = errIdentifierEmpty
                                    return@GlassPrimaryButton
                                }
                                if (password.length < 6) {
                                    passwordError = errShortPassword
                                    return@GlassPrimaryButton
                                }
                                onSignIn(cleanIdentifier, password)
                            } else {
                                if (!cleanIdentifier.contains("@") || !cleanIdentifier.contains(".")) {
                                    emailError = errInvalidEmail
                                    return@GlassPrimaryButton
                                }
                                if (displayName.trim().isEmpty()) {
                                    displayNameError = errDisplayName
                                    return@GlassPrimaryButton
                                }
                                val cleanUser = username.trim().lowercase()
                                if (!Regex("^[a-z0-9_]{3,24}$").matches(cleanUser)) {
                                    usernameError = errUsername
                                    return@GlassPrimaryButton
                                }
                                if (password.length < 6) {
                                    passwordError = errShortPassword
                                    return@GlassPrimaryButton
                                }
                                if (confirmPassword != password) {
                                    confirmError = errPasswordMismatch
                                    return@GlassPrimaryButton
                                }
                                onSignUp(cleanIdentifier, password, cleanUser, displayName.trim())
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        testTag = "auth_submit_button",
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable {
                        onClearFeedback()
                        displayNameError = null
                        usernameError = null
                        emailError = null
                        passwordError = null
                        confirmError = null
                        mode = if (mode == MinimalAuthMode.LOGIN) MinimalAuthMode.REGISTER else MinimalAuthMode.LOGIN
                    }
                    .padding(horizontal = 16.dp)
                    .testTag("auth_switch_mode_link"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (mode == MinimalAuthMode.LOGIN) {
                        stringResource(R.string.auth_create_account_link)
                    } else {
                        stringResource(R.string.auth_have_account_link)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = glass.accent,
                )
            }

            if (mode == MinimalAuthMode.LOGIN) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable {
                            onClearFeedback()
                            showResetDialog = true
                        }
                        .padding(horizontal = 16.dp)
                        .testTag("auth_forgot_password_link"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.auth_forgot_password),
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        var resetEmail by remember { mutableStateOf(email) }
        var resetErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            shape = RoundedCornerShape(24.dp),
            containerColor = glass.glassElevated.copy(alpha = 0.96f),
            title = { Text(stringResource(R.string.auth_reset_title), color = glass.textPrimary) },
            text = {
                GlassTextField(
                    value = resetEmail,
                    onValueChange = { resetEmail = it; resetErr = null },
                    label = stringResource(R.string.auth_email),
                    leadingIcon = Icons.Outlined.Email,
                    errorText = resetErr,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    testTag = "auth_reset_email_input",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = resetEmail.trim().lowercase()
                    if (!clean.contains("@") || !clean.contains(".")) {
                        resetErr = errInvalidEmail
                    } else {
                        onResetPassword(clean)
                        showResetDialog = false
                    }
                }) {
                    Text(stringResource(R.string.action_send), color = glass.accent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(stringResource(R.string.action_cancel), color = glass.textSecondary)
                }
            },
        )
    }
}
