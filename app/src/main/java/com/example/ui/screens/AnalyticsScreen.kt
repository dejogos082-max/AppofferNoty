package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.ConversionFunnelCanvas
import com.example.core.designsystem.EfficiencyRadialGauge
import com.example.core.designsystem.LumeLottieLoadingIndicator
import com.example.core.designsystem.PerformanceTracker
import com.example.core.designsystem.RollingNumericText
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import com.example.data.model.UiState
import com.example.ui.components.CategoryPerformanceChart
import com.example.ui.components.DailyPerformanceChart
import com.example.ui.components.PlatformBreakdownChart
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.util.Formatters
import com.example.viewmodel.AnalyticsDashboardModel

@Composable
fun AnalyticsScreen(
    isSignedIn: Boolean,
    dashboardState: UiState<AnalyticsDashboardModel>,
    selectedRangeDays: Int,
    onSelectRangeDays: (Int) -> Unit,
    onAuthSuccess: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .testTag("analytics_screen")
    ) {
        val useTwoColumns = maxWidth >= 760.dp
        val perf by PerformanceTracker.snapshot.collectAsStateWithLifecycle()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TELEMETRIA DE AFILIADOS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Painel de Performance",
                        style = MaterialTheme.typography.headlineLarge
                    )
                }
            }

            if (!isSignedIn) {
                item {
                    GuestSignInCard(
                        title = "Acompanhe seus cliques, conversões e comissões",
                        subtitle = "Entre com sua conta Google para registrar cliques em links afiliados e visualizar gráficos interativos calculados no motor C++ NDK.",
                        highlights = listOf(
                            "Gráficos Bezier interativos por toque com média móvel C++",
                            "Medidor radial de eficiência e comparativo por plataforma",
                            "Cálculo em tempo real de taxa de conversão, EPC e comissão"
                        ),
                        onAuthSuccess = onAuthSuccess
                    )
                }
                return@LazyColumn
            }

            // Date Range Filter
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 30, 90).forEach { days ->
                        FilterChip(
                            selected = selectedRangeDays == days,
                            onClick = { onSelectRangeDays(days) },
                            label = { Text("Últimos ${days}d", style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.testTag("analytics_range_${days}d")
                        )
                    }
                }
            }

            when (dashboardState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            LumeLottieLoadingIndicator(
                                size = 72.dp,
                                label = "Calculando telemetria C++ NDK…"
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = dashboardState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    val data = dashboardState.data
                    val summary = data.nativeSummary
                    val engineDesc = if (summary.usingNativeCxx) {
                        "Motor Analítico C++17 (NDK/JNI) ativo — média móvel nativa"
                    } else {
                        "Engine LumeMetrics ativo (módulo C++17 NDK pronto para compilação)"
                    }

                    if (useTwoColumns) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(
                                    modifier = Modifier.weight(0.44f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    EfficiencyRadialGauge(
                                        score = summary.efficiencyScore.toFloat(),
                                        conversionRateLabel = Formatters.formatPercent(summary.conversionRatePercent),
                                        engineLabel = "$engineDesc • ${perf.nativeCallsCount} cálculos",
                                        scoreTextStyle = MaterialTheme.typography.displayMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily
                                        )
                                    )
                                    AnalyticsKpiGrid(data = data)
                                    ConversionFunnelCard(data = data)
                                }
                                Column(
                                    modifier = Modifier.weight(0.56f),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    DailyPerformanceChart(series = data.dailySeries)
                                    PlatformBreakdownChart(items = data.platformBreakdown)
                                    CategoryPerformanceChart(items = data.categoryBreakdown)
                                }
                            }
                        }
                    } else {
                        item {
                            EfficiencyRadialGauge(
                                score = summary.efficiencyScore.toFloat(),
                                conversionRateLabel = Formatters.formatPercent(summary.conversionRatePercent),
                                engineLabel = "$engineDesc • ${perf.nativeCallsCount} cálculos",
                                scoreTextStyle = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                )
                            )
                        }
                        item { AnalyticsKpiGrid(data = data) }
                        item { ConversionFunnelCard(data = data) }
                        item { DailyPerformanceChart(series = data.dailySeries) }
                        item { PlatformBreakdownChart(items = data.platformBreakdown) }
                        item { CategoryPerformanceChart(items = data.categoryBreakdown) }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
internal fun AnalyticsKpiGrid(
    data: AnalyticsDashboardModel
) {
    val summary = data.nativeSummary
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditorialKpiCard(
                label = "CLIQUES TOTAIS",
                value = data.totalClicks.toString(),
                sublabel = "Índice ${summary.efficiencyScore.toInt()}/100",
                accentPrimary = true,
                modifier = Modifier.weight(1f)
            )
            EditorialKpiCard(
                label = "CONVERSÕES",
                value = data.totalConversions.toString(),
                sublabel = "Taxa ${Formatters.formatPercent(summary.conversionRatePercent)}",
                accentPrimary = false,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EditorialKpiCard(
                label = "COMISSÃO EST.",
                value = Formatters.formatBrl(summary.totalEstimatedCommission),
                sublabel = "Ticket ${Formatters.formatBrl(summary.averageOrderValue)}",
                accentPrimary = false,
                modifier = Modifier.weight(1f)
            )
            EditorialKpiCard(
                label = "EPC (GANHO/CLIQUE)",
                value = Formatters.formatBrl(summary.epc),
                sublabel = "Período ${data.rangeDays} dias",
                accentPrimary = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EditorialKpiCard(
    label: String,
    value: String,
    sublabel: String,
    accentPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RollingNumericText(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = if (accentPrimary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun ConversionFunnelCard(
    data: AnalyticsDashboardModel
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("conversion_funnel_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "FUNIL DE CONVERSÃO",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Cliques → Pedidos → Conversões",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            ConversionFunnelCanvas(funnel = data.funnel)
        }
    }
}
