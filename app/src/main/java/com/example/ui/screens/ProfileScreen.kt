package com.example.ui.screens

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
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Lock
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AppPreferences
import com.example.data.model.DefaultOfferCategories
import com.example.data.model.UserProfile
import com.example.ui.theme.CoralEditorialLight
import com.example.ui.theme.CrimsonLight
import com.example.ui.theme.LumeAccentPreset
import com.example.ui.theme.LumeThemeMode
import com.example.ui.theme.TerracottaLight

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
    selectedInterestCategories: Set<String> = emptySet(),
    onToggleInterestCategory: (String) -> Unit = {}
) {
    val flashEnabled = userProfile?.flashAlertsEnabled ?: true
    val orderEnabled = userProfile?.orderAlertsEnabled ?: true
    val promoEnabled = userProfile?.promoAlertsEnabled ?: true

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("profile_screen"),
        contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Perfil & Ajustes",
                style = MaterialTheme.typography.headlineLarge
            )
        }

        // Google User Profile Card or Optional Guest Sign-In Card
        item {
            if (!isSignedIn) {
                GuestSignInCard(
                    title = "Navegando como Visitante",
                    subtitle = "O login Google não é obrigatório para explorar ofertas e personalizar o tema. Entre quando quiser salvar promoções, usar o carrinho ou receber alertas.",
                    highlights = listOf(
                        "Favoritos, carrinho e alertas de preço-alvo sincronizados",
                        "Notificações personalizadas por categoria de interesse",
                        "Acompanhamento de pedidos e histórico em qualquer dispositivo"
                    ),
                    onAuthSuccess = onAuthSuccess
                )
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!userPhotoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = userPhotoUrl,
                                    contentDescription = "Foto de perfil",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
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
                                    text = "PERFIL: ${(userProfile?.segmentEnum()?.displayName ?: "Novo").uppercase()}",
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

        // Personalized Feed Interest Categories
        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_interests_card"),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Interesses do Feed (Para Você)",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Escolha suas categorias favoritas para personalizar as ofertas recomendadas na Vitrine.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DefaultOfferCategories.forEach { cat ->
                            val selected = selectedInterestCategories.contains(cat)
                            FilterChip(
                                selected = selected,
                                onClick = { onToggleInterestCategory(cat) },
                                label = { Text(cat) },
                                modifier = Modifier.testTag("interest_chip_$cat")
                            )
                        }
                    }
                }
            }
        }

        // Customizable Night Mode & Accent
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Modo Noturno Personalizável", style = MaterialTheme.typography.titleMedium)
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

                    Text("Cor de Acento Editorial", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LumeAccentPreset.entries.forEach { preset ->
                            val swatch = when (preset) {
                                LumeAccentPreset.CORAL -> CoralEditorialLight
                                LumeAccentPreset.TERRACOTTA -> TerracottaLight
                                LumeAccentPreset.CRIMSON -> CrimsonLight
                            }
                            val selected = appPreferences.accentPreset == preset
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) swatch else MaterialTheme.colorScheme.outline,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { onSetAccentPreset(preset) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                )
                                Text(preset.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Consumer Notification Preferences
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                        Text("Notificações & Alertas", style = MaterialTheme.typography.titleMedium)
                    }

                    if (!notificationsPermitted) {
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Permitir Notificações no Android")
                        }
                    }

                    AlertToggleRow(
                        title = "Ofertas Relâmpago",
                        subtitle = "Alertas instantâneos de grandes descontos com estoque limitado",
                        checked = flashEnabled,
                        onCheckedChange = { onUpdateAlertPreferences(it, orderEnabled, promoEnabled) }
                    )
                    AlertToggleRow(
                        title = "Atualizações de Pedidos",
                        subtitle = "Notificações em tempo real ao confirmar ou enviar pedidos",
                        checked = orderEnabled,
                        onCheckedChange = { onUpdateAlertPreferences(flashEnabled, it, promoEnabled) }
                    )
                    AlertToggleRow(
                        title = "Promoções Personalizadas",
                        subtitle = "Campanhas exclusivas para o seu grupo de interesses",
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
                        text = "Sair da conta Google",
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
