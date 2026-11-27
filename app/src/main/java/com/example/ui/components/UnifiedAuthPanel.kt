package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.onEmailSignInSubmitted
import com.example.auth.onEmailSignUpSubmitted
import com.example.auth.onGoogleSignInClicked
import com.example.auth.onPasswordResetRequested

private enum class AuthPanelMode {
    SIGN_IN,
    SIGN_UP
}

private enum class ActiveAuthAction {
    NONE,
    EMAIL,
    GOOGLE,
    RESET
}

internal fun resolveAuthContrastForeground(background: Color, preferred: Color): Color {
    fun contrastRatio(a: Color, b: Color): Float {
        val l1 = a.luminance()
        val l2 = b.luminance()
        return (maxOf(l1, l2) + 0.05f) / (minOf(l1, l2) + 0.05f)
    }
    val darkInk = Color(0xFF121216)
    val lightInk = Color(0xFFFFFFFF)
    if (contrastRatio(background, preferred) >= 4.5f) return preferred
    return if (contrastRatio(background, darkInk) >= contrastRatio(background, lightInk)) {
        darkInk
    } else {
        lightInk
    }
}

internal fun resolveEditorialSafeAccent(primary: Color, darkEditorial: Boolean): Color {
    return if (darkEditorial && primary.luminance() < 0.22f) {
        Color(0xFFE6EBF5)
    } else {
        primary
    }
}

@Composable
fun UnifiedAuthPanel(
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier,
    darkEditorial: Boolean = false,
    testTagPrefix: String = "",
    onBusyChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var mode by rememberSaveable { mutableStateOf(AuthPanelMode.SIGN_IN) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    var activeAction by remember { mutableStateOf(ActiveAuthAction.NONE) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val isBusy = activeAction != ActiveAuthAction.NONE

    fun setAction(next: ActiveAuthAction) {
        activeAction = next
        onBusyChange(next != ActiveAuthAction.NONE)
    }

    fun submitEmailForm() {
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null
        setAction(ActiveAuthAction.EMAIL)

        if (mode == AuthPanelMode.SIGN_IN) {
            onEmailSignInSubmitted(
                context = context,
                scope = scope,
                email = email,
                password = password,
                onAuthSuccess = {
                    setAction(ActiveAuthAction.NONE)
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    setAction(ActiveAuthAction.NONE)
                    errorMessage = msg
                }
            )
        } else {
            onEmailSignUpSubmitted(
                context = context,
                scope = scope,
                displayName = displayName,
                email = email,
                password = password,
                confirmPassword = confirmPassword,
                onAuthSuccess = {
                    setAction(ActiveAuthAction.NONE)
                    onAuthSuccess()
                },
                onAuthError = { msg ->
                    setAction(ActiveAuthAction.NONE)
                    errorMessage = msg
                }
            )
        }
    }

    val effectiveAccent = resolveEditorialSafeAccent(
        primary = MaterialTheme.colorScheme.primary,
        darkEditorial = darkEditorial
    )
    val effectiveOnAccent = resolveAuthContrastForeground(
        background = effectiveAccent,
        preferred = MaterialTheme.colorScheme.onPrimary
    )

    val fieldColors = if (darkEditorial) {
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color(0xFFF7F4EE),
            unfocusedTextColor = Color(0xFFF7F4EE),
            focusedBorderColor = effectiveAccent,
            unfocusedBorderColor = Color(0xFF3A3835),
            focusedLabelColor = effectiveAccent,
            unfocusedLabelColor = Color(0xFFB5AFA6),
            focusedLeadingIconColor = effectiveAccent,
            unfocusedLeadingIconColor = Color(0xFF9C968D),
            focusedTrailingIconColor = Color(0xFFE7E2D9),
            unfocusedTrailingIconColor = Color(0xFF9C968D),
            cursorColor = effectiveAccent,
            focusedContainerColor = Color(0xFF1A191C),
            unfocusedContainerColor = Color(0xFF161518)
        )
    } else {
        OutlinedTextFieldDefaults.colors(
            focusedBorderColor = effectiveAccent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedLabelColor = effectiveAccent,
            focusedLeadingIconColor = effectiveAccent,
            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = effectiveAccent
        )
    }

    val segmentedBg = if (darkEditorial) Color(0xFF1C1B1F) else MaterialTheme.colorScheme.surfaceVariant
    val segmentedBorder = if (darkEditorial) Color(0xFF323036) else MaterialTheme.colorScheme.outlineVariant
    val dividerColor = if (darkEditorial) Color(0xFF323036) else MaterialTheme.colorScheme.outlineVariant
    val subtleTextColor = if (darkEditorial) Color(0xFFB5AFA6) else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Segmented toggle: Entrar | Criar conta
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = segmentedBg,
            border = BorderStroke(1.dp, segmentedBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                AuthModePill(
                    label = stringResource(R.string.auth_tab_sign_in),
                    selected = mode == AuthPanelMode.SIGN_IN,
                    enabled = !isBusy,
                    darkEditorial = darkEditorial,
                    activeBg = effectiveAccent,
                    activeFg = effectiveOnAccent,
                    testTag = "${testTagPrefix}auth_mode_login_tab",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        mode = AuthPanelMode.SIGN_IN
                        errorMessage = null
                        infoMessage = null
                    }
                )
                AuthModePill(
                    label = stringResource(R.string.auth_tab_sign_up),
                    selected = mode == AuthPanelMode.SIGN_UP,
                    enabled = !isBusy,
                    darkEditorial = darkEditorial,
                    activeBg = effectiveAccent,
                    activeFg = effectiveOnAccent,
                    testTag = "${testTagPrefix}auth_mode_signup_tab",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        mode = AuthPanelMode.SIGN_UP
                        errorMessage = null
                        infoMessage = null
                    }
                )
            }
        }

        // Full Name (Sign-Up only)
        AnimatedVisibility(
            visible = mode == AuthPanelMode.SIGN_UP,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            OutlinedTextField(
                value = displayName,
                onValueChange = {
                    displayName = it
                    errorMessage = null
                },
                label = { Text(stringResource(R.string.auth_name_label)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null
                    )
                },
                singleLine = true,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}auth_name_input")
            )
        }

        // Email field
        OutlinedTextField(
            value = email,
            onValueChange = {
                email = it
                errorMessage = null
            },
            label = { Text(stringResource(R.string.auth_email_label)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Email,
                    contentDescription = null
                )
            },
            singleLine = true,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}auth_email_input")
        )

        // Password field
        OutlinedTextField(
            value = password,
            onValueChange = {
                password = it
                errorMessage = null
            },
            label = { Text(stringResource(R.string.auth_password_label)) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null
                )
            },
            trailingIcon = {
                IconButton(
                    onClick = { showPassword = !showPassword },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(
                            if (showPassword) R.string.auth_hide_password else R.string.auth_show_password
                        )
                    )
                }
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            singleLine = true,
            enabled = !isBusy,
            shape = RoundedCornerShape(12.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                imeAction = if (mode == AuthPanelMode.SIGN_IN) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { focusManager.moveFocus(FocusDirection.Down) },
                onDone = { if (!isBusy) submitEmailForm() }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${testTagPrefix}auth_password_input")
        )

        // Confirm password (Sign-Up only)
        AnimatedVisibility(
            visible = mode == AuthPanelMode.SIGN_UP,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
                label = { Text(stringResource(R.string.auth_confirm_password_label)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { showConfirmPassword = !showConfirmPassword },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (showConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = stringResource(
                                if (showConfirmPassword) R.string.auth_hide_password else R.string.auth_show_password
                            )
                        )
                    }
                },
                visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                singleLine = true,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(
                    onDone = { if (!isBusy) submitEmailForm() }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}auth_confirm_password_input")
            )
        }

        // Forgot password link (Sign-In only)
        if (mode == AuthPanelMode.SIGN_IN) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = {
                        focusManager.clearFocus()
                        errorMessage = null
                        infoMessage = null
                        setAction(ActiveAuthAction.RESET)
                        onPasswordResetRequested(
                            context = context,
                            scope = scope,
                            email = email,
                            onSuccess = { msg ->
                                setAction(ActiveAuthAction.NONE)
                                infoMessage = msg
                            },
                            onError = { msg ->
                                setAction(ActiveAuthAction.NONE)
                                errorMessage = msg
                            }
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("${testTagPrefix}auth_forgot_password_button")
                ) {
                    Text(
                        text = stringResource(R.string.auth_forgot_password),
                        style = MaterialTheme.typography.labelMedium,
                        color = effectiveAccent
                    )
                }
            }
        }

        // Error feedback banner
        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (darkEditorial) Color(0x33DC2626) else MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(
                    1.dp,
                    if (darkEditorial) Color(0xFFEF4444) else MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}auth_error_banner")
            ) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (darkEditorial) Color(0xFFFECACA) else MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Info / password reset confirmation banner
        if (infoMessage != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (darkEditorial) Color(0x3316A34A) else MaterialTheme.colorScheme.secondaryContainer,
                border = BorderStroke(
                    1.dp,
                    if (darkEditorial) Color(0xFF22C55E) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${testTagPrefix}auth_info_banner")
            ) {
                Text(
                    text = infoMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (darkEditorial) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // Primary CTA: Email Sign-In / Sign-Up
        Button(
            onClick = { submitEmailForm() },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("${testTagPrefix}auth_email_submit_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = effectiveAccent,
                contentColor = effectiveOnAccent,
                disabledContainerColor = effectiveAccent.copy(alpha = 0.50f),
                disabledContentColor = effectiveOnAccent.copy(alpha = 0.72f)
            )
        ) {
            if (activeAction == ActiveAuthAction.EMAIL || activeAction == ActiveAuthAction.RESET) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = effectiveOnAccent,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_loading),
                    style = MaterialTheme.typography.labelLarge,
                    color = effectiveOnAccent
                )
            } else {
                Text(
                    text = stringResource(
                        if (mode == AuthPanelMode.SIGN_IN) R.string.auth_sign_in_cta else R.string.auth_sign_up_cta
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = effectiveOnAccent
                )
            }
        }

        // Divider: "ou continue com"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = dividerColor
            )
            Text(
                text = stringResource(R.string.auth_or_divider),
                style = MaterialTheme.typography.labelSmall,
                color = subtleTextColor
            )
            HorizontalDivider(
                modifier = Modifier.weight(1f),
                color = dividerColor
            )
        }

        // Secondary CTA: Google Sign-In
        OutlinedButton(
            onClick = {
                focusManager.clearFocus()
                errorMessage = null
                infoMessage = null
                setAction(ActiveAuthAction.GOOGLE)
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    scope = scope,
                    onAuthSuccess = {
                        setAction(ActiveAuthAction.NONE)
                        onAuthSuccess()
                    },
                    onAuthError = { msg ->
                        setAction(ActiveAuthAction.NONE)
                        errorMessage = msg
                    },
                    onAuthCancelled = { cancelMsg ->
                        setAction(ActiveAuthAction.NONE)
                        errorMessage = cancelMsg
                    }
                )
            },
            enabled = !isBusy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("${testTagPrefix}google_sign_in_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (darkEditorial) Color(0xFF423F47) else MaterialTheme.colorScheme.outline
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (darkEditorial) Color(0xFF1A191D) else MaterialTheme.colorScheme.surface,
                contentColor = if (darkEditorial) Color(0xFFF7F4EE) else MaterialTheme.colorScheme.onSurface
            )
        ) {
            if (activeAction == ActiveAuthAction.GOOGLE) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = effectiveAccent,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_loading),
                    style = MaterialTheme.typography.labelLarge
                )
            } else {
                val googleBadgeBg = if (darkEditorial) Color(0xFF282730) else MaterialTheme.colorScheme.primaryContainer
                val googleBadgeFg = resolveAuthContrastForeground(googleBadgeBg, effectiveAccent)
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(googleBadgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "G",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = googleBadgeFg
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.auth_google_cta),
                    style = MaterialTheme.typography.titleMedium
                )
            }
        }
    }
}

@Composable
private fun AuthModePill(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    darkEditorial: Boolean,
    activeBg: Color,
    activeFg: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bgColor = when {
        selected -> activeBg
        else -> Color.Transparent
    }
    val textColor = when {
        selected -> activeFg
        darkEditorial -> Color(0xFFC8C2B8)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgColor)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor
        )
    }
}
