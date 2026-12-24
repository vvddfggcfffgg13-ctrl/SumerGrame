package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
 * Minimal iOS 26 Liquid Glass authentication experience.
 * Login shows strictly: logo, email, password, login button, and small Create Account link.
 * Registration shows strictly: display name, username, email, password, confirm password, button, and return link.
 */
@Composable
fun AuthScreen(
    state: AuthUiState,
    onSignIn: (String, String) -> Unit,
    onSignUp: (String, String, String, String) -> Unit,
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

    var displayNameError by remember { mutableStateOf<String?>(null) }
    var usernameError by remember { mutableStateOf<String?>(null) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var passwordError by remember { mutableStateOf<String?>(null) }
    var confirmError by remember { mutableStateOf<String?>(null) }

    val errInvalidEmail = stringResource(R.string.auth_error_invalid_email)
    val errShortPassword = stringResource(R.string.auth_error_short_password)
    val errPasswordMismatch = stringResource(R.string.auth_error_password_mismatch)
    val errDisplayName = stringResource(R.string.auth_error_display_name)
    val errUsername = stringResource(R.string.auth_error_username)

    LiquidGlassBackdrop(contentAlpha = if (glass.isDark) 0.55f else 0.72f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            SumerGramLogoMark(size = if (mode == MinimalAuthMode.LOGIN) 84.dp else 64.dp)

            Spacer(Modifier.height(28.dp))

            GlassCard(
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
                shape = RoundedCornerShape(28.dp),
                elevated = true,
            ) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "minimal_auth_mode",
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
                            label = stringResource(R.string.auth_email),
                            leadingIcon = Icons.Outlined.Email,
                            errorText = emailError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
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
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else if (!state.infoMessage.isNullOrBlank()) {
                            Text(
                                text = state.infoMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.online,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Spacer(Modifier.height(2.dp))

                        GlassPrimaryButton(
                            text = if (currentMode == MinimalAuthMode.LOGIN) {
                                stringResource(R.string.auth_login_button)
                            } else {
                                stringResource(R.string.auth_create_account_link)
                            },
                            loading = state.isLoading,
                            onClick = {
                                val cleanEmail = email.trim().lowercase()
                                if (!cleanEmail.contains("@") || !cleanEmail.contains(".")) {
                                    emailError = errInvalidEmail
                                    return@GlassPrimaryButton
                                }
                                if (currentMode == MinimalAuthMode.LOGIN) {
                                    if (password.length < 6) {
                                        passwordError = errShortPassword
                                        return@GlassPrimaryButton
                                    }
                                    onSignIn(cleanEmail, password)
                                } else {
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
                                    onSignUp(cleanEmail, password, cleanUser, displayName.trim())
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "auth_submit_button",
                        )
                    }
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
        }
    }
}
