package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.BotHostingForegroundService
import com.example.ui.components.ConsoleCard
import com.example.ui.components.MetricSparkline
import com.example.ui.components.ResourceGaugeBar
import com.example.ui.components.StatusPill
import com.example.ui.components.TelehostTopBar
import com.example.ui.theme.*
import com.example.ui.viewmodel.BotsAndTerminalViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatTimestampShort(seconds: Long?): String {
    if (seconds == null || seconds <= 0L) return "--:--:--"
    val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
    return fmt.format(Date(seconds * 1000L))
}

@Composable
fun LiveTerminalScreen(
    botId: String,
    botName: String,
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
) {
    val termState by viewModel.terminalState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()

    DisposableEffect(botId) {
        viewModel.startTerminalSession(botId)
        onDispose { viewModel.stopTerminalSession() }
    }

    val visibleLogs = remember(termState.logs, termState.severityFilter, termState.searchQuery) {
        termState.logs.filter { log ->
            val sevOk = termState.severityFilter == "ALL" || log.severity.equals(termState.severityFilter, ignoreCase = true)
            val qOk = termState.searchQuery.isBlank() || log.message.contains(termState.searchQuery, ignoreCase = true)
            sevOk && qOk
        }
    }

    LaunchedEffect(visibleLogs.size, termState.autoScroll) {
        if (termState.autoScroll && visibleLogs.isNotEmpty()) {
            listState.animateScrollToItem(visibleLogs.lastIndex)
        }
    }

    Scaffold(
        topBar = {
            TelehostTopBar(
                title = "$botName Terminal",
                onBack = onBack,
                actions = {
                    StatusPill(status = if (termState.isPaused) "paused" else "connected")
                    Spacer(Modifier.width(8.dp))
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 12.dp),
        ) {
            OutlinedTextField(
                value = termState.searchQuery,
                onValueChange = viewModel::setSearchQuery,
                placeholder = { Text("Search stdout / stderr...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("terminal_search_input"),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf("ALL", "INFO", "WARN", "ERROR").forEach { sev ->
                    FilterChip(
                        selected = termState.severityFilter == sev,
                        onClick = { viewModel.setSeverityFilter(sev) },
                        label = { Text(sev) },
                    )
                }
                AssistChip(
                    onClick = viewModel::toggleTerminalPause,
                    label = { Text(if (termState.isPaused) "Resume" else "Pause") },
                )
                AssistChip(
                    onClick = viewModel::toggleAutoScroll,
                    label = { Text(if (termState.autoScroll) "Auto-Scroll: ON" else "Auto-Scroll: OFF") },
                )
                AssistChip(
                    onClick = viewModel::clearVisibleLogs,
                    label = { Text("Clear") },
                )
                AssistChip(
                    onClick = {
                        val exported = visibleLogs.joinToString("\n") {
                            "[${formatTimestampShort(it.createdAt?.seconds)}] [${it.severity}] ${it.message}"
                        }
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "TELEHOST Logs - $botName")
                            putExtra(Intent.EXTRA_TEXT, exported)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Export Logs"))
                    },
                    label = { Text("Export") },
                )
            }

            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color(0xFF04070D), MaterialTheme.shapes.medium)
                    .padding(10.dp),
            ) {
                if (visibleLogs.isEmpty()) {
                    Text(
                        "Listening for Firestore & Rhino JS execution logs...",
                        fontFamily = JetBrainsMonoFamily,
                        color = MutedSteel,
                        style = MaterialTheme.typography.labelSmall,
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(visibleLogs, key = { it.id }) { entry ->
                            val color = when {
                                entry.severity.equals("ERROR", true) || entry.stream == "stderr" -> CoralError
                                entry.severity.equals("WARN", true) -> AmberWarning
                                entry.stream == "system" -> ElectricCyan
                                else -> Color(0xFFE2E8F0)
                            }
                            Text(
                                text = "[${formatTimestampShort(entry.createdAt?.seconds)}] [${entry.severity}] ${entry.message}",
                                fontFamily = JetBrainsMonoFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun MonitoringScreen(
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.botsState.collectAsStateWithLifecycle()

    val totalCpu = state.bots.filter { it.status == "running" }.sumOf { it.cpuPercent }
    val totalRam = state.bots.filter { it.status == "running" }.sumOf { it.ramMb }
    val totalStorageMb = state.bots.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)
    val cpuSamples = remember(state.bots) {
        val base = state.bots.map { it.cpuPercent.toFloat() }
        if (base.size >= 2) base else listOf(0.5f, (totalCpu.toFloat()).coerceAtLeast(1f))
    }

    Scaffold(
        topBar = { TelehostTopBar(title = "System Monitoring", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Cluster Process Overview", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    MetricSparkline(
                        samples = cpuSamples,
                        lineColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().height(72.dp),
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Total CPU: ${"%.2f".format(totalCpu)}%  |  RAM: ${"%.1f".format(totalRam)} MB",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        "Package Storage: ${"%.2f".format(totalStorageMb)} MB  |  Active Bots: ${state.bots.count { it.status == "running" }}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }

            items(state.bots, key = { it.id }) { bot ->
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(bot.name, style = MaterialTheme.typography.titleMedium)
                        StatusPill(status = bot.status)
                    }
                    Spacer(Modifier.height(8.dp))
                    ResourceGaugeBar("CPU", "${"%.1f".format(bot.cpuPercent)}%", (bot.cpuPercent / 100.0).toFloat(), ElectricCyan)
                    Spacer(Modifier.height(8.dp))
                    ResourceGaugeBar("Memory", "${"%.1f".format(bot.ramMb)} MB", (bot.ramMb / 512.0).toFloat(), EmeraldRunning)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Uptime: ${bot.uptimeSeconds}s • Restarts: ${bot.restartCount} • Mode: ${bot.executionMode}",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { viewModel.toggleMonitoring(bot.id) }) {
                        Text(if (bot.monitoringPaused) "Resume Monitoring" else "Pause Monitoring")
                    }
                }
            }
        }
    }
}

@Composable
fun BackgroundHostingScreen(
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val metrics by viewModel.localMetrics.collectAsStateWithLifecycle()
    val localLogs by viewModel.localLogs.collectAsStateWithLifecycle()

    var botName by remember { mutableStateOf("LocalTeleBot") }
    var scriptText by remember { mutableStateOf(BotHostingForegroundService.DEFAULT_HEARTBEAT_JS) }
    var notifGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifGranted = granted
        if (granted) {
            BotHostingForegroundService.start(context, botName, scriptText)
        }
    }

    val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val isIgnoringBattery = remember { mutableStateOf(pm.isIgnoringBatteryOptimizations(context.packageName)) }

    Scaffold(
        topBar = { TelehostTopBar(title = "Android Background Hosting", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Foreground Service Runtime", style = MaterialTheme.typography.titleMedium)
                    StatusPill(status = if (metrics.isRunning) "running" else "stopped")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Active Bot: ${metrics.botName.ifBlank { "None" }} • Uptime: ${metrics.uptimeSeconds}s • JVM Heap: ${"%.1f".format(metrics.ramMb)} MB • CPU Time: ${metrics.cpuMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = botName,
                    onValueChange = { botName = it },
                    label = { Text("Local Bot Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = scriptText,
                    onValueChange = { scriptText = it },
                    label = { Text("JavaScript Bot Script (Mozilla Rhino ES6 + telegramApi())") },
                    minLines = 5,
                    textStyle = LocalTextStyle.current.copy(fontFamily = JetBrainsMonoFamily),
                    modifier = Modifier.fillMaxWidth().testTag("local_js_script_input"),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifGranted) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                BotHostingForegroundService.start(context, botName, scriptText)
                            }
                        },
                        enabled = !metrics.isRunning,
                        modifier = Modifier.weight(1f).testTag("start_local_hosting_btn"),
                    ) { Text("Start Local FGS") }
                    OutlinedButton(
                        onClick = { BotHostingForegroundService.stop(context) },
                        enabled = metrics.isRunning,
                        modifier = Modifier.weight(1f).testTag("stop_local_hosting_btn"),
                    ) { Text("Stop Service") }
                }
            }

            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Local Runtime Output", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = viewModel::clearLocalLogs) { Text("Clear") }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .background(Color(0xFF04070D), MaterialTheme.shapes.small)
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = if (localLogs.isEmpty()) "No local logs yet."
                        else localLogs.joinToString("\n") { "[${it.timestamp}] [${it.severity}] ${it.message}" },
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFE2E8F0),
                    )
                }
            }

            ConsoleCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = AmberWarning.copy(alpha = 0.45f),
            ) {
                Text("Android OS & OEM Battery Limitations", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    "1. Runtime Scope: Google Play policy and Android SELinux/W^X prohibit downloading native CPython or Node.js executables at runtime. TELEHOST executes JavaScript Telegram bots securely on-device via Mozilla Rhino while syncing configurations, manifests, and logs with Firebase Cloud Firestore.\n" +
                        "2. Doze & OEM Killers: Manufacturers (Xiaomi MIUI, Samsung OneUI, Oppo/Realme, Vivo) aggressively terminate background processes. Disable battery optimization for TELEHOST for uninterrupted local hosting.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Battery Optimization Ignored: ${isIgnoringBattery.value}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isIgnoringBattery.value) EmeraldRunning else AmberWarning,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        runCatching { context.startActivity(intent) }.onFailure {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Open Battery Optimization Settings")
                }
            }
        }
    }
}
