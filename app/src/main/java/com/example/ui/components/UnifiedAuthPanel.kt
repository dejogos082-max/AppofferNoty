package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.ErrorOutline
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import com.example.core.designsystem.LumeMotionTokens
import com.example.core.designsystem.frontMkElasticPress
import com.example.core.designsystem.rememberReducedMotionEnabled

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

/**
 * Pure JVM-testable password strength evaluator used by the animated sign-up meter.
 */
object FrontMkAuthPasswordStrength {
    data class Result(
        val level: Int,
        val progress: Float,
        val label: String
    )

    fun evaluate(password: String): Result {
        if (password.isEmpty()) return Result(0, 0f, "")
        var points = 0
        if (password.length >= 6) points++
        if (password.length >= 10) points++
        if (password.any { it.isDigit() } && password.any { it.isLetter() }) points++
        if (password.any { it.isUpperCase() } || password.any { !it.isLetterOrDigit() }) points++

        return when {
            password.length < 6 || points <= 1 -> Result(1, 0.28f, "Fraca")
            points == 2 -> Result(2, 0.58f, "Média")
            points == 3 -> Result(3, 0.82f, "Boa")
            else -> Result(4, 1.0f, "Forte")
        }
    }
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
    useGlassContainer: Boolean = true,
    onBusyChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val reducedMotion = rememberReducedMotionEnabled()

    var mode by rememberSaveable { mutableStateOf(AuthPanelMode.SIGN_IN) }
    var displayName by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    var activeAction by remember { mutableStateOf(ActiveAuthAction.NONE) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var errorPulseCounter by remember { mutableIntStateOf(0) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    val isBusy = activeAction != ActiveAuthAction.NONE
    val isDarkTheme = darkEditorial || MaterialTheme.colorScheme.background.luminance() < 0.5f

    // Subtle damped horizontal shake when a new error message appears
    val errorShakeOffset = remember { Animatable(0f) }
    LaunchedEffect(errorPulseCounter) {
        if (errorPulseCounter > 0 && !reducedMotion) {
            val sequence = listOf(-8f, 8f, -5f, 5f, -2f, 0f)
            sequence.forEach { target ->
                errorShakeOffset.animateTo(target, animationSpec = tween(durationMillis = 42))
            }
        } else {
            errorShakeOffset.snapTo(0f)
        }
    }

    fun showError(msg: String) {
        errorMessage = msg
        errorPulseCounter++
    }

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
                    showError(msg)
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
                    showError(msg)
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
            focusedContainerColor = Color(0xFF1D1C21),
            unfocusedContainerColor = Color(0xFF161519)
        )
    } else {
        OutlinedTextFieldDefaults.colors(
            focusedBorderColor = effectiveAccent,
            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f),
            focusedLabelColor = effectiveAccent,
            focusedLeadingIconColor = effectiveAccent,
            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = effectiveAccent,
            focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkTheme) 0.72f else 0.92f),
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = if (isDarkTheme) 0.56f else 0.74f)
        )
    }

    val segmentedBg = if (darkEditorial) {
        Color(0xFF1A191F)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = if (isDarkTheme) 0.72f else 0.65f)
    }
    val segmentedBorder = if (darkEditorial) {
        Color(0xFF33303B)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }
    val dividerColor = if (darkEditorial) {
        Color(0xFF323036)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
    }
    val subtleTextColor = if (darkEditorial) {
        Color(0xFFB5AFA6)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    val glassSurfaceColor = if (darkEditorial) {
        Color(0xE614141A)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (isDarkTheme) 0.84f else 0.88f)
    }
    val glassBorderColor = if (darkEditorial) {
        effectiveAccent.copy(alpha = 0.28f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkTheme) 0.55f else 0.75f)
    }
    val glassRimTint = if (isDarkTheme) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.52f)
    val glassAccentWash = effectiveAccent.copy(alpha = if (isDarkTheme) 0.11f else 0.07f)

    val panelContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = LumeMotionTokens.defaultSpatial()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Sliding Spring Segmented Control: Entrar | Criar conta
            SlidingAuthModeToggle(
                mode = mode,
                enabled = !isBusy,
                darkEditorial = darkEditorial,
                trackBg = segmentedBg,
                trackBorder = segmentedBorder,
                activeBg = effectiveAccent,
                activeFg = effectiveOnAccent,
                testTagPrefix = testTagPrefix,
                onSelectMode = { next ->
                    if (mode != next) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        mode = next
                        errorMessage = null
                        infoMessage = null
                    }
                }
            )

            // Full Name (Sign-Up only) with fluid spring entrance
            AnimatedVisibility(
                visible = mode == AuthPanelMode.SIGN_UP,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    expandVertically(LumeMotionTokens.defaultSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) +
                    shrinkVertically(LumeMotionTokens.fastSpatial())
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
                    shape = RoundedCornerShape(14.dp),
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
                shape = RoundedCornerShape(14.dp),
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
                shape = RoundedCornerShape(14.dp),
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

            // Live animated password strength bar (Sign-Up only)
            AnimatedVisibility(
                visible = mode == AuthPanelMode.SIGN_UP && password.isNotEmpty(),
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    expandVertically(LumeMotionTokens.fastSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) +
                    shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                PasswordStrengthIndicatorBar(
                    password = password,
                    subtleTextColor = subtleTextColor
                )
            }

            // Confirm password (Sign-Up only)
            AnimatedVisibility(
                visible = mode == AuthPanelMode.SIGN_UP,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    expandVertically(LumeMotionTokens.defaultSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) +
                    shrinkVertically(LumeMotionTokens.fastSpatial())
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
                    shape = RoundedCornerShape(14.dp),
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
            AnimatedVisibility(
                visible = mode == AuthPanelMode.SIGN_IN,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) + expandVertically(LumeMotionTokens.fastSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) + shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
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
                                    showError(msg)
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

            // Animated Error feedback banner with damped horizontal shake
            AnimatedVisibility(
                visible = errorMessage != null,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    expandVertically(LumeMotionTokens.fastSpatial()) +
                    scaleIn(initialScale = 0.96f, animationSpec = LumeMotionTokens.fastSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) +
                    shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (darkEditorial) Color(0x38DC2626) else MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(
                        1.dp,
                        if (darkEditorial) Color(0xFFEF4444) else MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationX = errorShakeOffset.value }
                        .testTag("${testTagPrefix}auth_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = if (darkEditorial) Color(0xFFFCA5A5) else MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Text(
                            text = errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (darkEditorial) Color(0xFFFECACA) else MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Animated Info / password reset confirmation banner
            AnimatedVisibility(
                visible = infoMessage != null,
                enter = fadeIn(LumeMotionTokens.gentleEffects()) +
                    expandVertically(LumeMotionTokens.fastSpatial()),
                exit = fadeOut(LumeMotionTokens.gentleEffects()) +
                    shrinkVertically(LumeMotionTokens.fastSpatial())
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (darkEditorial) Color(0x3316A34A) else MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(
                        1.dp,
                        if (darkEditorial) Color(0xFF22C55E) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("${testTagPrefix}auth_info_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (darkEditorial) Color(0xFF4ADE80) else MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Text(
                            text = infoMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (darkEditorial) Color(0xFFDCFCE7) else MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Primary CTA: Email Sign-In / Sign-Up with elastic spring press & smooth label morph
            val primaryButtonInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    submitEmailForm()
                },
                enabled = !isBusy,
                interactionSource = primaryButtonInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .frontMkElasticPress(interactionSource = primaryButtonInteraction, pressedScale = 0.968f)
                    .testTag("${testTagPrefix}auth_email_submit_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = effectiveAccent,
                    contentColor = effectiveOnAccent,
                    disabledContainerColor = effectiveAccent.copy(alpha = 0.50f),
                    disabledContentColor = effectiveOnAccent.copy(alpha = 0.72f)
                )
            ) {
                val isEmailLoading = activeAction == ActiveAuthAction.EMAIL || activeAction == ActiveAuthAction.RESET
                AnimatedContent(
                    targetState = Pair(isEmailLoading, mode),
                    transitionSpec = {
                        (fadeIn(LumeMotionTokens.gentleEffects()) + scaleIn(initialScale = 0.96f)) togetherWith
                            fadeOut(LumeMotionTokens.gentleEffects())
                    },
                    label = "auth_primary_cta_content"
                ) { (loading, currentMode) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (loading) {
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
                                    if (currentMode == AuthPanelMode.SIGN_IN) R.string.auth_sign_in_cta
                                    else R.string.auth_sign_up_cta
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = effectiveOnAccent
                            )
                        }
                    }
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

            // Secondary CTA: Google Sign-In with frosted glass styling & elastic press
            val googleButtonInteraction = remember { MutableInteractionSource() }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                            showError(msg)
                        },
                        onAuthCancelled = { cancelMsg ->
                            setAction(ActiveAuthAction.NONE)
                            showError(cancelMsg)
                        }
                    )
                },
                enabled = !isBusy,
                interactionSource = googleButtonInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .frontMkElasticPress(interactionSource = googleButtonInteraction, pressedScale = 0.972f)
                    .testTag("${testTagPrefix}google_sign_in_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (darkEditorial) Color(0xFF423F47) else MaterialTheme.colorScheme.outlineVariant
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (darkEditorial) {
                        Color(0xFF1D1C22)
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkTheme) 0.72f else 0.94f)
                    },
                    contentColor = if (darkEditorial) Color(0xFFF7F4EE) else MaterialTheme.colorScheme.onSurface
                )
            ) {
                AnimatedContent(
                    targetState = activeAction == ActiveAuthAction.GOOGLE,
                    transitionSpec = {
                        fadeIn(LumeMotionTokens.gentleEffects()) togetherWith fadeOut(LumeMotionTokens.gentleEffects())
                    },
                    label = "auth_google_cta_content"
                ) { loadingGoogle ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (loadingGoogle) {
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
                                    .size(26.dp)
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
        }
    }

    if (useGlassContainer) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = glassSurfaceColor,
            border = BorderStroke(1.dp, glassBorderColor),
            shadowElevation = if (isDarkTheme) 0.dp else 4.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawWithCache {
                        val rimBrush = Brush.verticalGradient(
                            colors = listOf(glassRimTint, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.24f
                        )
                        val accentOrb = Brush.radialGradient(
                            colors = listOf(glassAccentWash, Color.Transparent),
                            center = Offset(size.width * 0.88f, size.height * 0.08f),
                            radius = size.maxDimension * 0.65f
                        )
                        onDrawBehind {
                            drawRect(brush = accentOrb)
                            drawRect(brush = rimBrush)
                        }
                    }
                    .padding(16.dp)
            ) {
                panelContent()
            }
        }
    } else {
        Box(modifier = modifier.fillMaxWidth()) {
            panelContent()
        }
    }
}

@Composable
private fun SlidingAuthModeToggle(
    mode: AuthPanelMode,
    enabled: Boolean,
    darkEditorial: Boolean,
    trackBg: Color,
    trackBorder: Color,
    activeBg: Color,
    activeFg: Color,
    testTagPrefix: String,
    onSelectMode: (AuthPanelMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(15.dp),
        color = trackBg,
        border = BorderStroke(1.dp, trackBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            val pillWidth = maxWidth / 2f
            val indicatorOffset by animateDpAsState(
                targetValue = if (mode == AuthPanelMode.SIGN_IN) 0.dp else pillWidth,
                animationSpec = LumeMotionTokens.expressiveSpatial(),
                label = "auth_mode_pill_offset"
            )

            // Sliding spring active capsule indicator
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = activeBg,
                shadowElevation = 2.dp,
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(pillWidth)
                    .fillMaxHeight()
            ) {}

            Row(modifier = Modifier.fillMaxSize()) {
                AuthModeTabLabel(
                    label = stringResource(R.string.auth_tab_sign_in),
                    selected = mode == AuthPanelMode.SIGN_IN,
                    enabled = enabled,
                    darkEditorial = darkEditorial,
                    activeFg = activeFg,
                    testTag = "${testTagPrefix}auth_mode_login_tab",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onSelectMode(AuthPanelMode.SIGN_IN) }
                )
                AuthModeTabLabel(
                    label = stringResource(R.string.auth_tab_sign_up),
                    selected = mode == AuthPanelMode.SIGN_UP,
                    enabled = enabled,
                    darkEditorial = darkEditorial,
                    activeFg = activeFg,
                    testTag = "${testTagPrefix}auth_mode_signup_tab",
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onClick = { onSelectMode(AuthPanelMode.SIGN_UP) }
                )
            }
        }
    }
}

@Composable
private fun AuthModeTabLabel(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    darkEditorial: Boolean,
    activeFg: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val textColor by animateColorAsState(
        targetValue = when {
            selected -> activeFg
            darkEditorial -> Color(0xFFC8C2B8)
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "auth_tab_text_color"
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(11.dp))
            .clickable(
                enabled = enabled,
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = textColor
        )
    }
}

@Composable
private fun PasswordStrengthIndicatorBar(
    password: String,
    subtleTextColor: Color
) {
    val result = remember(password) { FrontMkAuthPasswordStrength.evaluate(password) }
    val animatedProgress by animateFloatAsState(
        targetValue = result.progress,
        animationSpec = LumeMotionTokens.defaultSpatial(),
        label = "auth_password_strength_progress"
    )
    val targetBarColor = when (result.level) {
        1 -> MaterialTheme.colorScheme.error
        2 -> MaterialTheme.colorScheme.tertiary
        3 -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }
    val barColor by animateColorAsState(
        targetValue = targetBarColor,
        animationSpec = LumeMotionTokens.gentleEffects(),
        label = "auth_password_strength_color"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Segurança da senha",
                style = MaterialTheme.typography.labelSmall,
                color = subtleTextColor
            )
            Text(
                text = result.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = barColor
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}
