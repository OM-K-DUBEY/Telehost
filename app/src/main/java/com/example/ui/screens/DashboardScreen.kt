package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.ConnectionErrorCard
import com.example.ui.components.ConsoleCard
import com.example.ui.components.ResourceGaugeBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TelehostTopBar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CoralError
import com.example.ui.theme.EmeraldRunning
import com.example.ui.viewmodel.AuthAndDashboardViewModel
import com.example.ui.viewmodel.DashboardSummary
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun DashboardScreen(
    viewModel: AuthAndDashboardViewModel,
    onNavigateUpload: () -> Unit,
    onNavigateBots: () -> Unit,
    onNavigateMonitoring: () -> Unit,
    onNavigateBackgroundHosting: () -> Unit,
    onNavigateSubscriptions: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateSupport: () -> Unit,
    onNavigateDeveloper: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateProfileSetup: () -> Unit,
) {
    val dashState by viewModel.dashboardState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TelehostTopBar(
                title = "TELEHOST",
                actions = {
                    IconButton(
                        onClick = onNavigateNotifications,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dash_notifications_btn"),
                    ) {
                        Icon(Icons.Default.Notifications, contentDescription = "Notifications")
                    }
                    IconButton(
                        onClick = onNavigateSettings,
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dash_settings_btn"),
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateUpload,
                icon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                text = { Text("Deploy Bot") },
                modifier = Modifier.testTag("fab_deploy_bot"),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            when (val state = dashState) {
                is DashboardUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is DashboardUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                            .align(Alignment.TopCenter),
                    ) {
                        ConnectionErrorCard(
                            message = state.message,
                            onRetry = { viewModel.ensureProfileInitialized() },
                        )
                        Spacer(Modifier.height(14.dp))
                        ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Offline Device Tools", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onNavigateBackgroundHosting,
                                modifier = Modifier.fillMaxWidth().testTag("offline_bg_hosting_btn"),
                            ) {
                                Icon(Icons.Default.Memory, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("Open Local Android Hosting Engine")
                            }
                        }
                    }
                }
                is DashboardUiState.Success -> {
                    DashboardContent(
                        data = state.data,
                        onNavigateBots = onNavigateBots,
                        onNavigateMonitoring = onNavigateMonitoring,
                        onNavigateBackgroundHosting = onNavigateBackgroundHosting,
                        onNavigateSubscriptions = onNavigateSubscriptions,
                        onNavigateProfile = onNavigateProfile,
                        onNavigateSupport = onNavigateSupport,
                        onNavigateDeveloper = onNavigateDeveloper,
                        onNavigateProfileSetup = onNavigateProfileSetup,
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardContent(
    data: DashboardSummary,
    onNavigateBots: () -> Unit,
    onNavigateMonitoring: () -> Unit,
    onNavigateBackgroundHosting: () -> Unit,
    onNavigateSubscriptions: () -> Unit,
    onNavigateProfile: () -> Unit,
    onNavigateSupport: () -> Unit,
    onNavigateDeveloper: () -> Unit,
    onNavigateProfileSetup: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.large),
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner),
                    contentDescription = "TELEHOST Cloud Console Banner",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(168.dp),
                    contentScale = ContentScale.Crop,
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.28f), Color.Black.copy(alpha = 0.85f)),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusPill(status = data.user.accountStatus)
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            modifier = Modifier.clickable { onNavigateSubscriptions() },
                        ) {
                            Text(
                                text = data.plan.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Welcome, ${data.user.displayName}",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(4.dp))
                    val subline = buildString {
                        val handle = data.user.telegramHandle?.takeIf { it.isNotBlank() }
                        if (handle != null) append(handle).append(" • ")
                        append(data.user.email ?: "Firebase Cloud Sync")
                    }
                    Text(
                        text = subline,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFCBD5E1),
                    )
                }
            }
        }

        if (!data.user.profileCompleted) {
            item {
                ConsoleCard(
                    modifier = Modifier.fillMaxWidth().clickable { onNavigateProfileSetup() },
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Complete Your Developer Profile", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Add your Telegram @username and bot hosting purpose.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Open profile setup")
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "Total Bots",
                    value = data.totalBots.toString(),
                    icon = Icons.Default.SmartToy,
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).clickable { onNavigateBots() },
                )
                StatTile(
                    title = "Running",
                    value = data.runningBots.toString(),
                    icon = Icons.Default.PlayCircle,
                    accent = EmeraldRunning,
                    modifier = Modifier.weight(1f).clickable { onNavigateBots() },
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    title = "Stopped",
                    value = data.stoppedBots.toString(),
                    icon = Icons.Default.StopCircle,
                    accent = AmberWarning,
                    modifier = Modifier.weight(1f).clickable { onNavigateBots() },
                )
                StatTile(
                    title = "Failed",
                    value = data.failedBots.toString(),
                    icon = Icons.Default.ErrorOutline,
                    accent = CoralError,
                    modifier = Modifier.weight(1f).clickable { onNavigateBots() },
                )
            }
        }

        item {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Hosting Telemetry", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onNavigateMonitoring) { Text("Full Monitor") }
                }
                Spacer(Modifier.height(8.dp))
                ResourceGaugeBar(
                    label = "CPU Usage",
                    valueLabel = "${"%.1f".format(data.cpuUsagePercent)}% / ${data.plan.maxCpuPercent}%",
                    progress = (data.cpuUsagePercent / data.plan.maxCpuPercent.coerceAtLeast(1)).toFloat(),
                    accent = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                ResourceGaugeBar(
                    label = "RAM Usage",
                    valueLabel = "${"%.1f".format(data.ramUsageMb)} MB / ${data.plan.maxRamMb} MB",
                    progress = (data.ramUsageMb / data.plan.maxRamMb.coerceAtLeast(1)).toFloat(),
                    accent = EmeraldRunning,
                )
                Spacer(Modifier.height(10.dp))
                ResourceGaugeBar(
                    label = "Storage",
                    valueLabel = "${"%.2f".format(data.storageUsageMb)} MB / ${data.plan.maxStorageMb} MB",
                    progress = (data.storageUsageMb / data.plan.maxStorageMb.coerceAtLeast(1)).toFloat(),
                    accent = MaterialTheme.colorScheme.tertiary,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Peak Uptime", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${data.hostingUptimeSeconds}s", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickChipButton("Local Hosting", Icons.Default.PhoneAndroid, Modifier.weight(1f), onNavigateBackgroundHosting)
                QuickChipButton("Support", Icons.Default.SupportAgent, Modifier.weight(1f), onNavigateSupport)
                QuickChipButton("Profile", Icons.Default.Person, Modifier.weight(1f), onNavigateProfile)
                QuickChipButton("Developer", Icons.Default.Code, Modifier.weight(1f), onNavigateDeveloper)
            }
        }

        item {
            Text("Recent Bot Activity", style = MaterialTheme.typography.titleMedium)
        }

        if (data.recentLogs.isEmpty()) {
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No recent execution logs yet. Upload a Python or JavaScript bot to begin.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(data.recentLogs.take(5), key = { it.id }) { act ->
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(act.botName, style = MaterialTheme.typography.titleMedium)
                        StatusPill(status = act.severity)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(act.message, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    title: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    ConsoleCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun QuickChipButton(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier.minimumInteractiveComponentSize().clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}
