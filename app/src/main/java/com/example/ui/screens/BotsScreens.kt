package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BotRecord
import com.example.data.repository.UploadedBotResult
import com.example.ui.components.ConsoleCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelehostTopBar
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.EmeraldRunning
import com.example.ui.viewmodel.BotsAndTerminalViewModel

@Composable
fun MyBotsScreen(
    viewModel: BotsAndTerminalViewModel,
    onUploadBot: () -> Unit,
    onOpenBotDetails: (String) -> Unit,
    onOpenTerminal: (String, String) -> Unit,
) {
    val state by viewModel.botsState.collectAsStateWithLifecycle()
    val messages by viewModel.mutationMessages.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var filter by remember { mutableStateOf("ALL") }

    val filtered = remember(state.bots, filter) {
        when (filter) {
            "RUNNING" -> state.bots.filter { it.status == "running" }
            "STOPPED" -> state.bots.filter { it.status in listOf("stopped", "validated") }
            "FAILED" -> state.bots.filter { it.status == "failed" }
            "PYTHON" -> state.bots.filter { it.runtime == "python" }
            "JS" -> state.bots.filter { it.runtime == "javascript" }
            else -> state.bots
        }
    }

    Scaffold(
        topBar = { TelehostTopBar(title = "My Bots") },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onUploadBot,
                modifier = Modifier.testTag("my_bots_upload_fab"),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Upload Bot")
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("ALL", "RUNNING", "STOPPED", "FAILED", "PYTHON", "JS").forEach { tag ->
                    FilterChip(
                        selected = filter == tag,
                        onClick = { filter = tag },
                        label = { Text(tag) },
                    )
                }
            }

            (messages.first ?: state.error)?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
            }

            if (state.isLoading && state.bots.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (filtered.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.SmartToy,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No bots match this filter.", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = onUploadBot) { Text("Upload Python or JS Bot") }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(filtered, key = { it.id }) { bot ->
                        BotSummaryCard(
                            bot = bot,
                            onClick = { onOpenBotDetails(bot.id) },
                            onStart = { viewModel.startBot(bot, context.applicationContext) },
                            onStop = { viewModel.stopBot(bot, context.applicationContext) },
                            onTerminal = { onOpenTerminal(bot.id, bot.name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BotSummaryCard(
    bot: BotRecord,
    onClick: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onTerminal: () -> Unit,
) {
    ConsoleCard(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(bot.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${bot.runtime.uppercase()} • ${bot.entryFile} • v${bot.version}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusPill(status = bot.status)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "CPU ${"%.1f".format(bot.cpuPercent)}% • RAM ${"%.1f".format(bot.ramMb)} MB • Restarts ${bot.restartCount}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (bot.status == "running") {
                OutlinedButton(onClick = onStop, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            } else {
                Button(onClick = onStart, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Start")
                }
            }
            OutlinedButton(onClick = onTerminal, modifier = Modifier.minimumInteractiveComponentSize()) {
                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Logs")
            }
        }
    }
}

@Composable
fun UploadBotScreen(
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
    onConfigureDependencies: (UploadedBotResult) -> Unit,
) {
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val messages by viewModel.mutationMessages.collectAsStateWithLifecycle()

    var botName by remember { mutableStateOf("") }
    var selectedRuntime by remember { mutableStateOf("javascript") }
    var executionMode by remember { mutableStateOf("local_android") }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var selectedFileLabel by remember { mutableStateOf("No file selected (.py, .js, .zip)") }
    var confirmed by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            selectedFileLabel = uri.lastPathSegment ?: "Selected package"
            if (selectedFileLabel.endsWith(".js", ignoreCase = true)) selectedRuntime = "javascript"
            else if (selectedFileLabel.endsWith(".py", ignoreCase = true)) {
                selectedRuntime = "python"
                executionMode = "cloud_sync"
            }
        }
    }

    Scaffold(
        topBar = { TelehostTopBar(title = "Upload Bot", onBack = onBack) },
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
                Text("Bot Package Details", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = botName,
                    onValueChange = { botName = it },
                    label = { Text("Bot Name") },
                    placeholder = { Text("MyTelegramAssistant") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("upload_bot_name_input"),
                )
                Spacer(Modifier.height(12.dp))
                Text("Runtime", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedRuntime == "javascript",
                        onClick = { selectedRuntime = "javascript" },
                        label = { Text("JavaScript (.js / .zip)") },
                    )
                    FilterChip(
                        selected = selectedRuntime == "python",
                        onClick = {
                            selectedRuntime = "python"
                            executionMode = "cloud_sync"
                        },
                        label = { Text("Python (.py / .zip)") },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text("Execution Mode", style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = executionMode == "local_android",
                        onClick = { executionMode = "local_android" },
                        label = { Text("Local Android JS") },
                    )
                    FilterChip(
                        selected = executionMode == "cloud_sync",
                        onClick = { executionMode = "cloud_sync" },
                        label = { Text("Firebase Sync") },
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { picker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().testTag("select_bot_file_button"),
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(selectedFileLabel)
                }
            }

            ConsoleCard(
                modifier = Modifier.fillMaxWidth(),
                borderColor = AmberWarning.copy(alpha = 0.5f),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = AmberWarning)
                    Text("Package Validation & Firestore Sync", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Packages are inspected on-device for extension validity, path traversal, decompression bombs, and unsafe APIs, then synced to your Firebase Cloud Firestore workspace.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = confirmed,
                        onCheckedChange = { confirmed = it },
                        modifier = Modifier.testTag("upload_confirm_checkbox"),
                    )
                    Text(
                        "I confirm this bot complies with platform policy and authorize sandboxed execution.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            messages.second?.let {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            messages.first?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                onClick = {
                    val uri = selectedUri ?: return@Button
                    viewModel.uploadBot(botName, selectedRuntime, executionMode, uri, onConfigureDependencies)
                },
                enabled = !isMutating && botName.trim().length >= 2 && selectedUri != null && confirmed,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("upload_submit_button"),
            ) {
                if (isMutating) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                else Text("Validate & Save Bot")
            }
        }
    }
}

@Composable
fun DependencyConfigScreen(
    botId: String,
    runtime: String,
    detectedDepsCsv: String,
    hasManifest: Boolean,
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
    onCompleted: () -> Unit,
) {
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val messages by viewModel.mutationMessages.collectAsStateWithLifecycle()
    val initialList = remember(detectedDepsCsv) {
        detectedDepsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    }
    var packages by remember { mutableStateOf(initialList) }
    var newPkg by remember { mutableStateOf("") }
    var installConfirmed by remember { mutableStateOf(true) }

    val presets = if (runtime == "python") {
        listOf("telethon", "requests", "aiohttp", "python-dotenv", "aiogram", "pyTelegramBotAPI")
    } else {
        listOf("telegraf", "node-telegram-bot-api", "axios", "dotenv", "grammy")
    }

    Scaffold(
        topBar = { TelehostTopBar(title = "Dependencies", onBack = onBack) },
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
                Text(
                    if (hasManifest) "Manifest Detected (${if (runtime == "python") "requirements.txt" else "package.json"})"
                    else "Configure ${runtime.replaceFirstChar { it.uppercase() }} Packages",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Add packages and optional version constraints (e.g. telethon==1.37.0). Saved directly to your bot manifest in Firestore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newPkg,
                        onValueChange = { newPkg = it },
                        label = { Text("Package + optional version") },
                        placeholder = { Text(if (runtime == "python") "telethon>=1.36" else "telegraf@^4.16") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("dep_package_input"),
                    )
                    Button(
                        onClick = {
                            val trimmed = newPkg.trim()
                            if (trimmed.isNotEmpty() && trimmed !in packages) {
                                packages = packages + trimmed
                                newPkg = ""
                            }
                        },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("dep_add_button"),
                    ) {
                        Text("Add")
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Quick Presets", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        AssistChip(
                            onClick = { if (preset !in packages) packages = packages + preset },
                            label = { Text(preset) },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Selected Dependencies (${packages.size})", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                if (packages.isEmpty()) {
                    Text(
                        "No external packages selected (standard library only).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    packages.forEach { dep ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(dep, style = MaterialTheme.typography.labelSmall)
                            IconButton(onClick = { packages = packages - dep }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove $dep")
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = installConfirmed, onCheckedChange = { installConfirmed = it })
                Text("Confirm dependency manifest", style = MaterialTheme.typography.bodyMedium)
            }

            messages.first?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(
                onClick = { viewModel.installDependencies(botId, packages, onCompleted) },
                enabled = !isMutating && installConfirmed,
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("dep_install_button"),
            ) {
                Text("Save Manifest & Continue")
            }
            OutlinedButton(
                onClick = onCompleted,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Skip / Go to Bot Details")
            }
        }
    }
}

@Composable
fun BotDetailsScreen(
    botId: String,
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
    onOpenTerminal: (String, String) -> Unit,
    onOpenConfig: (String) -> Unit,
    onOpenDependencies: (BotRecord) -> Unit,
) {
    val bot by viewModel.observeBot(botId).collectAsStateWithLifecycle()
    val isMutating by viewModel.isMutating.collectAsStateWithLifecycle()
    val messages by viewModel.mutationMessages.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val updatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.updateBotFile(botId, uri)
    }

    Scaffold(
        topBar = {
            TelehostTopBar(
                title = bot?.name ?: "Bot Details",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { onOpenConfig(botId) }) {
                        Icon(Icons.Default.Tune, contentDescription = "Bot Configuration")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val currentBot = bot
        if (currentBot == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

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
                    Column {
                        Text(currentBot.name, style = MaterialTheme.typography.headlineMedium)
                        Text("${currentBot.runtime.uppercase()} • ${currentBot.entryFile}", style = MaterialTheme.typography.labelSmall)
                    }
                    StatusPill(status = currentBot.status)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.startBot(currentBot, context.applicationContext) },
                        enabled = currentBot.status != "running" && !isMutating,
                        modifier = Modifier.weight(1f).testTag("bot_start_btn"),
                    ) { Text("Start") }
                    OutlinedButton(
                        onClick = { viewModel.stopBot(currentBot, context.applicationContext) },
                        enabled = currentBot.status == "running" && !isMutating,
                        modifier = Modifier.weight(1f).testTag("bot_stop_btn"),
                    ) { Text("Stop") }
                    OutlinedButton(
                        onClick = { viewModel.restartBot(currentBot, context.applicationContext) },
                        enabled = !isMutating,
                        modifier = Modifier.weight(1f).testTag("bot_restart_btn"),
                    ) { Text("Restart") }
                }
            }

            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("Runtime Metrics", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Text("Mode: ${currentBot.executionMode}  |  Uptime: ${currentBot.uptimeSeconds}s", style = MaterialTheme.typography.labelSmall)
                Text("CPU: ${"%.1f".format(currentBot.cpuPercent)}%  |  RAM: ${"%.1f".format(currentBot.ramMb)} MB", style = MaterialTheme.typography.labelSmall)
                Text("Restarts: ${currentBot.restartCount}  |  Monitoring: ${if (currentBot.monitoringPaused) "Paused" else "Active"}", style = MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onOpenTerminal(currentBot.id, currentBot.name) },
                    modifier = Modifier.fillMaxWidth().testTag("open_live_terminal_btn"),
                ) {
                    Icon(Icons.Default.Terminal, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open Live Terminal")
                }
            }

            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("Package & Checksum", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Filename: ${currentBot.fileName} (v${currentBot.version})", style = MaterialTheme.typography.bodyMedium)
                Text("Size: ${currentBot.fileSizeBytes} bytes", style = MaterialTheme.typography.labelSmall)
                Text("SHA-256: ${currentBot.sha256Checksum.take(24)}...", style = MaterialTheme.typography.labelSmall, color = EmeraldRunning)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { updatePicker.launch(arrayOf("*/*")) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Update File") }
                    OutlinedButton(
                        onClick = { onOpenDependencies(currentBot) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Dependencies") }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.toggleMonitoring(currentBot.id) },
                        modifier = Modifier.weight(1f),
                    ) { Text(if (currentBot.monitoringPaused) "Resume Monitor" else "Pause Monitor") }
                    OutlinedButton(
                        onClick = { viewModel.deleteBot(currentBot.id, onBack) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f),
                    ) { Text("Delete Bot") }
                }
            }

            messages.first?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            messages.second?.let { Text(it, color = EmeraldRunning) }
        }
    }
}

@Composable
fun BotConfigurationScreen(
    botId: String,
    viewModel: BotsAndTerminalViewModel,
    onBack: () -> Unit,
) {
    val bot by viewModel.observeBot(botId).collectAsStateWithLifecycle()
    val currentBot = bot

    var name by remember(currentBot) { mutableStateOf(currentBot?.name.orEmpty()) }
    var entryFile by remember(currentBot) { mutableStateOf(currentBot?.entryFile.orEmpty()) }
    var autoRestart by remember(currentBot) { mutableStateOf(currentBot?.autoRestart ?: true) }
    var executionMode by remember(currentBot) { mutableStateOf(currentBot?.executionMode ?: "local_android") }
    var envText by remember(currentBot) {
        mutableStateOf(currentBot?.envVars?.entries?.joinToString("\n") { "${it.key}=${it.value}" }.orEmpty())
    }

    Scaffold(
        topBar = { TelehostTopBar(title = "Bot Configuration", onBack = onBack) },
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
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Bot Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = entryFile,
                    onValueChange = { entryFile = it },
                    label = { Text("Entry Script") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Auto-restart on crash", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = autoRestart, onCheckedChange = { autoRestart = it })
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = executionMode == "local_android",
                        onClick = { executionMode = "local_android" },
                        label = { Text("Local Android") },
                    )
                    FilterChip(
                        selected = executionMode == "cloud_sync",
                        onClick = { executionMode = "cloud_sync" },
                        label = { Text("Cloud Sync") },
                    )
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = envText,
                    onValueChange = { envText = it },
                    label = { Text("Environment Variables (KEY=VALUE per line)") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Button(
                onClick = {
                    val envMap = envText.lines()
                        .mapNotNull { line ->
                            val idx = line.indexOf('=')
                            if (idx > 0) line.substring(0, idx).trim() to line.substring(idx + 1).trim() else null
                        }
                        .toMap()
                    viewModel.updateBotConfig(
                        botId = botId,
                        name = name,
                        entryFile = entryFile,
                        executionMode = executionMode,
                        autoRestart = autoRestart,
                        envVars = envMap,
                        onSaved = onBack,
                    )
                },
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_bot_config_btn"),
            ) {
                Text("Save Configuration")
            }
        }
    }
}
