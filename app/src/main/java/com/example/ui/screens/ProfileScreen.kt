package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.local.AppPreferences
import com.example.data.model.DefaultCategorySpecs
import com.example.data.model.OfferCategory
import com.example.data.model.UserProfile
import com.example.ui.components.SmartProfileAvatarImage
import com.example.ui.components.categoryIconFor
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import com.example.ui.theme.accentPreviewColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    isSignedIn: Boolean,
    userProfile: UserProfile?,
    userEmail: String,
    userDisplayName: String,
    userPhotoUrl: String?,
    appPreferences: AppPreferences,
    isAdminUnlocked: Boolean,
    notificationsPermitted: Boolean,
    onAuthSuccess: () -> Unit,
    onSetThemeMode: (LumeThemeMode) -> Unit,
    onSetAccentPreset: (LumeAccentPreset) -> Unit,
    onUpdateAlertPreferences: (Boolean, Boolean, Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    availableCategories: List<OfferCategory> = DefaultCategorySpecs,
    selectedInterestCategories: Set<String> = emptySet(),
    onToggleInterestCategory: (String) -> Unit = {},
    isUploadingProfilePhoto: Boolean = false,
    onUploadProfilePhoto: (Uri) -> Unit = {}
) {
    val flashEnabled = userProfile?.flashAlertsEnabled ?: true
    val orderEnabled = userProfile?.orderAlertsEnabled ?: true
    val promoEnabled = userProfile?.promoAlertsEnabled ?: true
    val effectivePhotoUri = userProfile?.photoUrl?.takeIf { it.isNotBlank() } ?: userPhotoUrl

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onUploadProfilePhoto(uri)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Perfil",
                style = MaterialTheme.typography.headlineLarge
            )
        }

        // User Profile Card or Optional Guest Sign-In Card
        item {
            if (!isSignedIn) {
                GuestSignInCard(
                    title = "Sua conta",
                    subtitle = "Entre para salvar favoritos, alertas e pedidos.",
                    highlights = emptyList(),
                    onAuthSuccess = onAuthSuccess
                )
            } else {
                FrostedGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .testTag("profile_avatar_picker_button")
                                .clickable(enabled = !isUploadingProfilePhoto) {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                SmartProfileAvatarImage(
                                    photoUri = effectivePhotoUri,
                                    contentDescription = "Alterar foto de perfil",
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (isUploadingProfilePhoto) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.White.copy(alpha = 0.72f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    }
                                }
                            }
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp),
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(1.5.dp, Color.White)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.CameraAlt,
                                        contentDescription = "Escolher foto de perfil",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = userProfile?.displayName?.ifBlank { userDisplayName } ?: userDisplayName,
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = userProfile?.segmentEnum()?.displayName ?: "Novo",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Personalized Feed Interest Categories (Dynamic + Cloud-Synced)
        item {
            FrostedGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_interests_card"),
                shape = MaterialTheme.shapes.medium,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Interesses",
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableCategories.forEach { cat ->
                            val selected = selectedInterestCategories.contains(cat.name)
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleInterestCategory(cat.name) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = categoryIconFor(cat.iconKey, cat.name),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(cat.name) },
                                modifier = Modifier.testTag("interest_chip_${cat.name}")
                            )
                        }
                    }
                }
            }
        }

        // Exclusive White Studio Theme Finishes (3 selectable options)
        item {
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Tema Branco", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = appPreferences.themeMode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LumeThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = appPreferences.themeMode == mode,
                                onClick = { onSetThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("theme_mode_${mode.name}")
                            )
                        }
                    }

                    if (appPreferences.themeMode.supportsAccentCustomization) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Cor de destaque", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Personaliza botões, abas e detalhes mantendo o fundo branco limpo",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("accent_preset_grid")
                        ) {
                            LumeAccentPreset.entries.forEach { preset ->
                            val swatch = accentPreviewColor(preset)
                            val isWhitePreset = preset == LumeAccentPreset.WHITE
                            val selected = appPreferences.accentPreset == preset
                            val activeBorderColor = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                            }
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
                                    )
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = activeBorderColor,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable { onSetAccentPreset(preset) }
                                    .padding(horizontal = 11.dp, vertical = 9.dp)
                                    .testTag("accent_preset_${preset.name}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (isWhitePreset) 1.25.dp else 0.75.dp,
                                            color = if (isWhitePreset) {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                                            } else {
                                                Color.White.copy(alpha = 0.35f)
                                            },
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selecionado",
                                            tint = if (isWhitePreset || preset == LumeAccentPreset.GOLD) {
                                                Color(0xFF141418)
                                            } else {
                                                Color.White
                                            },
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        }
                    } else {
                        Text(
                            text = "Modo monocromático neutro ativo. Selecione \"Branco + Cor\" ou \"Gelo Claro\" para personalizar a cor de destaque.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Consumer Notification Preferences
        item {
            FrostedGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.NotificationsActive, null, tint = MaterialTheme.colorScheme.primary)
                        Text("Notificações", style = MaterialTheme.typography.titleMedium)
                    }

                    if (!notificationsPermitted) {
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Permitir notificações")
                        }
                    }

                    AlertToggleRow(
                        title = "Ofertas relâmpago",
                        subtitle = "Descontos por tempo limitado",
                        checked = flashEnabled,
                        onCheckedChange = { onUpdateAlertPreferences(it, orderEnabled, promoEnabled) }
                    )
                    AlertToggleRow(
                        title = "Pedidos",
                        subtitle = "Atualizações de status",
                        checked = orderEnabled,
                        onCheckedChange = { onUpdateAlertPreferences(flashEnabled, it, promoEnabled) }
                    )
                    AlertToggleRow(
                        title = "Promoções",
                        subtitle = "Ofertas dos seus interesses",
                        checked = promoEnabled,
                        onCheckedChange = { onUpdateAlertPreferences(flashEnabled, orderEnabled, it) }
                    )
                }
            }
        }

        // Sign Out (only when signed in)
        if (isSignedIn) {
            item {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(
                        text = "Sair da conta",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // Discrete Footer Admin Access Link (only entry point in the entire app)
        item {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(999.dp))
                        .clickable(onClick = onOpenAdminPanel)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("open_admin_panel_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Acesso administrativo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isAdminUnlocked) "Painel administrativo" else "Acesso administrativo",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.58f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AlertToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
