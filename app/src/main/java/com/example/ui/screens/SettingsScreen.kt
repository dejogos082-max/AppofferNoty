package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.AppCheckDiagnostics
import com.example.AppCheckTokenTestResult
import com.example.clearCustomAppCheckDebugToken
import com.example.core.designsystem.FrostedGlassCard
import com.example.data.local.AppPreferences
import com.example.data.local.NotificationFrequency
import com.example.data.model.UserProfile
import com.example.domain.mcp.McpEndpointTestResult
import com.example.domain.mcp.McpLocalMirrorStatus
import com.example.domain.mcp.MkOpenMcpServer
import com.example.ensureAndReadDeviceDebugSecret
import com.example.readAppCheckDiagnostics
import com.example.saveCustomAppCheckDebugToken
import com.example.setPreferPlayIntegrityOnDevice
import com.example.verifyAppCheckTokenLive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    appPreferences: AppPreferences,
    userProfile: UserProfile?,
    notificationsPermitted: Boolean,
    defaultWorkerBaseUrl: String,
    mcpMirrorStatus: McpLocalMirrorStatus,
    mcpTestResult: McpEndpointTestResult?,
    isTestingMcp: Boolean,
    onBack: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSetNotificationsMasterEnabled: (Boolean) -> Unit,
    onSetNotificationFrequency: (NotificationFrequency) -> Unit,
    onSetQuietHours: (Boolean, Int, Int) -> Unit,
    onSetPriceDropAlertsEnabled: (Boolean) -> Unit,
    onUpdateAlertPreferences: (Boolean, Boolean, Boolean) -> Unit,
    onSetPrivacyIdConsent: (Boolean) -> Unit,
    onRegeneratePrivacyId: () -> Unit,
    onSetPublicMcpUrl: (String) -> Unit,
    onToggleLocalMcpMirror: (Boolean) -> Unit,
    onTestMcpEndpoint: (String) -> Unit,
    onSetRealtimeBackdropBlurEnabled: (Boolean) -> Unit = {},
    onShowMessage: (String) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val flashEnabled = userProfile?.flashAlertsEnabled ?: true
    val orderEnabled = userProfile?.orderAlertsEnabled ?: true
    val promoEnabled = userProfile?.promoAlertsEnabled ?: true

    val resolvedDefaultMcpUrl = remember(appPreferences.publicMcpServerUrl, defaultWorkerBaseUrl) {
        when {
            appPreferences.publicMcpServerUrl.isNotBlank() ->
                MkOpenMcpServer.sanitizeMcpEndpointUrl(appPreferences.publicMcpServerUrl)
            defaultWorkerBaseUrl.isNotBlank() ->
                MkOpenMcpServer.sanitizeMcpEndpointUrl(defaultWorkerBaseUrl)
            else -> MkOpenMcpServer.DEFAULT_PUBLIC_MCP_PLACEHOLDER
        }
    }

    var mcpUrlInput by rememberSaveable(resolvedDefaultMcpUrl) { mutableStateOf(resolvedDefaultMcpUrl) }
    var showMcpToolsList by rememberSaveable { mutableStateOf(false) }

    // Firebase App Check diagnostics & live test state
    var appCheckDiag by remember { mutableStateOf(readAppCheckDiagnostics(context)) }
    var deviceDebugUuid by remember { mutableStateOf("") }
    var customDebugTokenInput by rememberSaveable { mutableStateOf("") }
    var isTestingAppCheck by remember { mutableStateOf(false) }
    var appCheckTestResult by remember { mutableStateOf<AppCheckTokenTestResult?>(null) }

    LaunchedEffect(Unit) {
        deviceDebugUuid = ensureAndReadDeviceDebugSecret(context)
        appCheckDiag = readAppCheckDiagnostics(context)
    }

    fun copyToClipboard(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        onShowMessage("$label copiado!")
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Configurações",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Desempenho, Notificações, Privacidade, MCP e App Check",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Voltar ao perfil"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 0. DESEMPENHO & FLUIDEZ VISUAL (MODO FLUIDO GPU vs BLUR TOTAL)
            item(key = "section_performance_visual") {
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_performance_card"),
                    shape = MaterialTheme.shapes.large,
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Filled.Speed,
                            title = "Desempenho & Vidro Fosco",
                            subtitle = "Alterne entre 60+ FPS no Modo Fluido GPU ou Blur Total em tempo real"
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = !appPreferences.realtimeBackdropBlurEnabled,
                                onClick = {
                                    onSetRealtimeBackdropBlurEnabled(false)
                                    onShowMessage("Modo Fluido GPU ativado (60+ FPS)")
                                },
                                label = { Text("Modo Fluido GPU (Recomendado)") },
                                modifier = Modifier.testTag("settings_perf_fluid_chip")
                            )
                            FilterChip(
                                selected = appPreferences.realtimeBackdropBlurEnabled,
                                onClick = {
                                    onSetRealtimeBackdropBlurEnabled(true)
                                    onShowMessage("Blur Total em tempo real ativado na barra inferior")
                                },
                                label = { Text("Blur Total em Tempo Real") },
                                modifier = Modifier.testTag("settings_perf_blur_chip")
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = if (!appPreferences.realtimeBackdropBlurEnabled) {
                                    "Modo Fluido GPU ativo: mantém o visual translúcido da barra flutuante sem regravar a tela inteira a cada frame, garantindo rolagem e animações em 60–120 FPS."
                                } else {
                                    "Blur Total ativo: aplica desfoque dinâmico otimizado em tempo real atrás da barra inferior (pode consumir mais GPU em aparelhos intermediários)."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }

            // 1. NOTIFICAÇÕES, FREQUÊNCIA E HORÁRIO SILENCIOSO
            item(key = "section_notifications") {
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_notifications_card"),
                    shape = MaterialTheme.shapes.large,
                    accentColor = MaterialTheme.colorScheme.primary
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Filled.NotificationsActive,
                            title = "Notificações & Frequência",
                            subtitle = "Controle ritmo, silêncio noturno e tipos de alerta"
                        )

                        if (!notificationsPermitted) {
                            Button(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("settings_request_notif_permission_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Permitir notificações no Android")
                            }
                        }

                        SettingsSwitchRow(
                            title = "Notificações ativas",
                            subtitle = "Chave geral para todos os avisos do aplicativo",
                            checked = appPreferences.notificationsMasterEnabled,
                            onCheckedChange = onSetNotificationsMasterEnabled,
                            testTag = "settings_notif_master_switch"
                        )

                        if (appPreferences.notificationsMasterEnabled) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "Frequência de envio",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    NotificationFrequency.entries.forEach { freq ->
                                        FilterChip(
                                            selected = appPreferences.notificationFrequency == freq,
                                            onClick = { onSetNotificationFrequency(freq) },
                                            label = { Text(freq.label) },
                                            modifier = Modifier.testTag("settings_freq_${freq.name.lowercase()}")
                                        )
                                    }
                                }
                                Text(
                                    text = appPreferences.notificationFrequency.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            // Quiet Hours
                            SettingsSwitchRow(
                                title = "Horário silencioso",
                                subtitle = if (appPreferences.quietHoursEnabled) {
                                    "Pausa alertas das ${formatHour(appPreferences.quietStartHour)} às ${formatHour(appPreferences.quietEndHour)}"
                                } else {
                                    "Silencie alertas durante a noite ou horários ocupados"
                                },
                                checked = appPreferences.quietHoursEnabled,
                                onCheckedChange = { enabled ->
                                    onSetQuietHours(enabled, appPreferences.quietStartHour, appPreferences.quietEndHour)
                                },
                                testTag = "settings_quiet_hours_switch"
                            )

                            if (appPreferences.quietHoursEnabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    QuietHourSelectorTile(
                                        label = "Início",
                                        hour = appPreferences.quietStartHour,
                                        onNextHour = {
                                            val next = (appPreferences.quietStartHour + 1) % 24
                                            onSetQuietHours(true, next, appPreferences.quietEndHour)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_quiet_start_btn")
                                    )
                                    QuietHourSelectorTile(
                                        label = "Fim",
                                        hour = appPreferences.quietEndHour,
                                        onNextHour = {
                                            val next = (appPreferences.quietEndHour + 1) % 24
                                            onSetQuietHours(true, appPreferences.quietStartHour, next)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("settings_quiet_end_btn")
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                            Text(
                                text = "Tipos de alerta",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )

                            SettingsSwitchRow(
                                title = "Ofertas relâmpago",
                                subtitle = "Descontos express com estoque limitado",
                                checked = flashEnabled,
                                onCheckedChange = { onUpdateAlertPreferences(it, orderEnabled, promoEnabled) },
                                testTag = "settings_alert_flash_switch"
                            )
                            SettingsSwitchRow(
                                title = "Quedas de preço",
                                subtitle = "Quando um produto monitorado atingir seu preço-alvo",
                                checked = appPreferences.priceDropAlertsEnabled,
                                onCheckedChange = onSetPriceDropAlertsEnabled,
                                testTag = "settings_alert_pricedrop_switch"
                            )
                            SettingsSwitchRow(
                                title = "Status de pedidos",
                                subtitle = "Atualizações e entregas dos seus pedidos",
                                checked = orderEnabled,
                                onCheckedChange = { onUpdateAlertPreferences(flashEnabled, it, promoEnabled) },
                                testTag = "settings_alert_orders_switch"
                            )
                            SettingsSwitchRow(
                                title = "Novas promoções e campanhas",
                                subtitle = "Destaques das suas categorias de interesse",
                                checked = promoEnabled,
                                onCheckedChange = { onUpdateAlertPreferences(flashEnabled, orderEnabled, it) },
                                testTag = "settings_alert_promos_switch"
                            )
                        }
                    }
                }
            }

            // 2. PRIVACIDADE E PERMISSÃO DE COLETA DE ID DE PRIVACIDADE
            item(key = "section_privacy") {
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_privacy_card"),
                    shape = MaterialTheme.shapes.large,
                    accentColor = Color(0xFF06B6D4)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Filled.PrivacyTip,
                            title = "Privacidade & ID de Privacidade",
                            subtitle = "Consentimento explícito (opt-in) e controle total"
                        )

                        SettingsSwitchRow(
                            title = "Permitir coleta de ID de Privacidade",
                            subtitle = "Gera um identificador anônimo revogável para melhorar a relevância das ofertas e estabilidade do app. Desativado por padrão.",
                            checked = appPreferences.privacyIdConsentGranted,
                            onCheckedChange = { granted ->
                                onSetPrivacyIdConsent(granted)
                                onShowMessage(
                                    if (granted) "ID de Privacidade ativado com consentimento."
                                    else "Coleta revogada e ID de Privacidade removido."
                                )
                            },
                            testTag = "settings_privacy_id_switch"
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ID atual",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = appPreferences.maskedPrivacyId(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (appPreferences.privacyIdConsentGranted && appPreferences.privacyAnonymousId.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            onRegeneratePrivacyId()
                                            onShowMessage("Novo ID anônimo gerado.")
                                        },
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("settings_privacy_regenerate_btn"),
                                        contentPadding = PaddingValues(horizontal = 12.dp)
                                    ) {
                                        Icon(Icons.Filled.Refresh, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Redefinir", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. CONEXÃO MCP LIVRE NA INTERNET PARA IAs E BOTS
            item(key = "section_mcp") {
                val effectiveMcpUrl = MkOpenMcpServer.sanitizeMcpEndpointUrl(mcpUrlInput)
                    .ifBlank { resolvedDefaultMcpUrl }

                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_mcp_card"),
                    shape = MaterialTheme.shapes.large,
                    accentColor = Color(0xFF7C3AED)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Filled.Hub,
                            title = "Conexão MCP Livre (IAs & Bots)",
                            subtitle = "Servidor MCP HTTP aberto na internet — sem login ou chave"
                        )

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFF7C3AED).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFF7C3AED).copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Qualquer agente de IA ou bot (Claude, ChatGPT, Cursor, n8n, LangChain, Python/Node) pode se conectar livremente via HTTP JSON-RPC 2.0 (CORS *) para consultar catálogo, novas promoções, ofertas relâmpago, categorias e histórico de preços.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }

                        OutlinedTextField(
                            value = mcpUrlInput,
                            onValueChange = { mcpUrlInput = it },
                            label = { Text("Endpoint Público MCP (Internet)") },
                            placeholder = { Text(MkOpenMcpServer.DEFAULT_PUBLIC_MCP_PLACEHOLDER) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_mcp_url_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val clean = MkOpenMcpServer.sanitizeMcpEndpointUrl(mcpUrlInput)
                                    if (clean.isNotBlank()) {
                                        mcpUrlInput = clean
                                        onSetPublicMcpUrl(clean)
                                        onShowMessage("Endpoint MCP público salvo!")
                                    } else {
                                        onShowMessage("Informe uma URL começando com https:// ou http://")
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_mcp_save_url_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Salvar URL")
                            }

                            OutlinedButton(
                                onClick = { onTestMcpEndpoint(effectiveMcpUrl) },
                                enabled = !isTestingMcp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_mcp_test_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isTestingMcp) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Testar MCP")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { copyToClipboard("URL MCP", effectiveMcpUrl) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("settings_mcp_copy_url_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copiar URL", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = {
                                    copyToClipboard(
                                        "Configuração JSON MCP",
                                        MkOpenMcpServer.buildMcpClientConfigJson(effectiveMcpUrl)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("settings_mcp_copy_json_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Code, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copiar JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        if (mcpTestResult != null) {
                            StatusResultBanner(
                                isSuccess = mcpTestResult.success,
                                message = mcpTestResult.message
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                        // Optional Embedded Local MCP Mirror for instant Wi-Fi/LAN AI testing
                        SettingsSwitchRow(
                            title = "Espelho MCP local no aparelho (porta 8787)",
                            subtitle = if (mcpMirrorStatus.isRunning && mcpMirrorStatus.localUrl.isNotBlank()) {
                                "Ativo em ${mcpMirrorStatus.localUrl} (${mcpMirrorStatus.servedRequestsCount} req)"
                            } else {
                                "Opcional: expõe o mesmo protocolo MCP na rede Wi-Fi local"
                            },
                            checked = appPreferences.localMcpMirrorEnabled || mcpMirrorStatus.isRunning,
                            onCheckedChange = onToggleLocalMcpMirror,
                            testTag = "settings_mcp_local_mirror_switch"
                        )

                        if (mcpMirrorStatus.isRunning && mcpMirrorStatus.localUrl.isNotBlank()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { copyToClipboard("URL MCP Local", mcpMirrorStatus.localUrl) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Copiar Local", style = MaterialTheme.typography.labelMedium)
                                }
                                OutlinedButton(
                                    onClick = { onTestMcpEndpoint(mcpMirrorStatus.localUrl) },
                                    enabled = !isTestingMcp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("Testar Local", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }

                        // Expandable 7 Open MCP Tools Catalog
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showMcpToolsList = !showMcpToolsList }
                                .testTag("settings_mcp_tools_toggle")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "7 ferramentas MCP disponíveis",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = if (showMcpToolsList) "Ocultar" else "Ver todas",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (showMcpToolsList) {
                                    MkOpenMcpServer.EXPOSED_TOOL_SUMMARIES.forEach { (toolName, desc) ->
                                        Column(modifier = Modifier.padding(top = 4.dp)) {
                                            Text(
                                                text = toolName,
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = Color(0xFF7C3AED)
                                            )
                                            Text(
                                                text = desc,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. FIREBASE APP CHECK (PLAY INTEGRITY + TOKEN DEBUG)
            item(key = "section_appcheck") {
                FrostedGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_appcheck_card"),
                    shape = MaterialTheme.shapes.large,
                    accentColor = Color(0xFF2563EB)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSectionHeader(
                            icon = Icons.Filled.VerifiedUser,
                            title = "Firebase App Check",
                            subtitle = "Play Integrity no celular + gerenciador de Token Debug"
                        )

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Provedor ativo: ${appCheckDiag.activeProviderName}",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "Dispositivo: ${if (appCheckDiag.isPhysicalDevice) "Celular físico" else "Emulador"} • Build: ${if (appCheckDiag.isDebugBuild) "Debug APK" else "Release"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        SettingsSwitchRow(
                            title = "Play Integrity automático no celular",
                            subtitle = "Recomendado ao instalar o APK no celular para evitar erro 'App Check token invalid'",
                            checked = appCheckDiag.preferPlayIntegrityOnDevice,
                            onCheckedChange = { enabled ->
                                setPreferPlayIntegrityOnDevice(context, enabled)
                                appCheckDiag = readAppCheckDiagnostics(context)
                                onShowMessage(
                                    if (enabled) "Play Integrity ativado para celular físico."
                                    else "Modo Debug Provider selecionado."
                                )
                            },
                            testTag = "settings_appcheck_playintegrity_switch"
                        )

                        if (deviceDebugUuid.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Token Debug deste aparelho",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = deviceDebugUuid,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { copyToClipboard("Token Debug App Check", deviceDebugUuid) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("settings_appcheck_copy_uuid_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copiar token debug"
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = customDebugTokenInput,
                            onValueChange = { customDebugTokenInput = it },
                            label = { Text("Token Debug cadastrado no Firebase Console") },
                            placeholder = { Text("Opcional: cole aqui um token debug registrado") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_appcheck_token_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val saved = saveCustomAppCheckDebugToken(context, customDebugTokenInput)
                                    if (saved) {
                                        deviceDebugUuid = ensureAndReadDeviceDebugSecret(context)
                                        appCheckDiag = readAppCheckDiagnostics(context)
                                        customDebugTokenInput = ""
                                        onShowMessage("Token Debug salvo e ativado!")
                                    } else {
                                        onShowMessage("Cole um token debug válido (mínimo 8 caracteres).")
                                    }
                                },
                                enabled = customDebugTokenInput.trim().length >= 8,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_appcheck_save_token_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Salvar Token")
                            }

                            OutlinedButton(
                                onClick = {
                                    isTestingAppCheck = true
                                    scope.launch {
                                        val res = verifyAppCheckTokenLive(forceRefresh = true)
                                        appCheckTestResult = res
                                        appCheckDiag = readAppCheckDiagnostics(context)
                                        isTestingAppCheck = false
                                    }
                                },
                                enabled = !isTestingAppCheck,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("settings_appcheck_test_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isTestingAppCheck) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Filled.Shield, null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Testar Token")
                            }
                        }

                        if (appCheckDiag.hasCustomDebugToken) {
                            OutlinedButton(
                                onClick = {
                                    clearCustomAppCheckDebugToken(context)
                                    appCheckDiag = readAppCheckDiagnostics(context)
                                    onShowMessage("Token Debug removido; provedor automático restaurado.")
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("settings_appcheck_clear_token_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Remover Token Debug e voltar ao automático")
                            }
                        }

                        val testRes = appCheckTestResult
                        if (testRes != null) {
                            when (testRes) {
                                is AppCheckTokenTestResult.Valid -> StatusResultBanner(
                                    isSuccess = true,
                                    message = "App Check válido! Token ativo (${testRes.tokenPreview})."
                                )
                                is AppCheckTokenTestResult.Invalid -> StatusResultBanner(
                                    isSuccess = false,
                                    message = "App Check recusado: ${testRes.message}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun QuietHourSelectorTile(
    label: String,
    hour: Int,
    onNextHour: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onNextHour)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bedtime,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(text = label, style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = formatHour(hour),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun StatusResultBanner(
    isSuccess: Boolean,
    message: String
) {
    val bg = if (isSuccess) Color(0xFF10B981).copy(alpha = 0.14f) else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
    val fg = if (isSuccess) Color(0xFF047857) else MaterialTheme.colorScheme.onErrorContainer
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = fg,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun formatHour(hour: Int): String = "${hour.coerceIn(0, 23).toString().padStart(2, '0')}h00"
