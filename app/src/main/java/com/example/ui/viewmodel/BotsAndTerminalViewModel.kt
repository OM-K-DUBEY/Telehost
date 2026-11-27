package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.local.SessionPreferences
import com.example.data.model.BotLogEntry
import com.example.data.model.BotRecord
import com.example.data.repository.TelehostFirestoreRepository
import com.example.data.repository.UploadedBotResult
import com.example.service.BotHostingForegroundService
import com.example.service.LocalHostingStateHolder
import com.example.service.LocalRuntimeLog
import com.example.service.LocalRuntimeMetrics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BotsUiState(
    val isLoading: Boolean = true,
    val isMutating: Boolean = false,
    val bots: List<BotRecord> = emptyList(),
    val error: String? = null,
    val statusMessage: String? = null,
)

data class TerminalUiState(
    val logs: List<BotLogEntry> = emptyList(),
    val isPaused: Boolean = false,
    val autoScroll: Boolean = true,
    val severityFilter: String = "ALL",
    val searchQuery: String = "",
    val error: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class BotsAndTerminalViewModel(
    private val repo: TelehostFirestoreRepository,
    private val localHostingStateHolder: LocalHostingStateHolder,
    private val prefs: SessionPreferences,
    private val currentUserId: String,
) : ViewModel() {

    private val _mutationState = MutableStateFlow(BotsUiState())
    private val activeBotId = MutableStateFlow<String?>(null)
    private val _terminalControls = MutableStateFlow(TerminalUiState())

    val botsState: StateFlow<BotsUiState> = repo.observeBots(currentUserId)
        .map { bots ->
            BotsUiState(
                isLoading = false,
                isMutating = _mutationState.value.isMutating,
                bots = bots,
                error = _mutationState.value.error,
                statusMessage = _mutationState.value.statusMessage,
            )
        }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(
                BotsUiState(
                    isLoading = false,
                    error = unwrapFirestoreMessage(e, "Failed to sync bots from Firestore."),
                ),
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BotsUiState())

    private val _botsMutationOverlay = MutableStateFlow<Pair<String?, String?>>(null to null)
    val mutationMessages: StateFlow<Pair<String?, String?>> = _botsMutationOverlay.asStateFlow()

    val isMutating: StateFlow<Boolean> = _mutationState.map { it.isMutating }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val localMetrics: StateFlow<LocalRuntimeMetrics> = localHostingStateHolder.metrics
    val localLogs: StateFlow<List<LocalRuntimeLog>> = localHostingStateHolder.logs

    private val _terminalLogs = activeBotId.flatMapLatest { botId ->
        if (botId == null) flowOf(emptyList())
        else repo.observeBotLogs(currentUserId, botId)
            .catch { e ->
                if (e is CancellationException) throw e
                _terminalControls.update { it.copy(error = unwrapFirestoreMessage(e, "Failed to sync bot logs.")) }
                emit(emptyList())
            }
    }

    val terminalState: StateFlow<TerminalUiState> = kotlinx.coroutines.flow.combine(
        _terminalLogs,
        _terminalControls,
    ) { logs, ctrl ->
        if (ctrl.isPaused) ctrl else ctrl.copy(logs = logs)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TerminalUiState())

    private var localLogSyncJob: Job? = null

    fun observeBot(botId: String): StateFlow<BotRecord?> =
        botsState.map { state -> state.bots.firstOrNull { it.id == botId } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun uploadBot(
        name: String,
        runtime: String?,
        executionMode: String,
        uri: Uri,
        onUploaded: (UploadedBotResult) -> Unit,
    ) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isMutating = true, error = null, statusMessage = "Validating & syncing package...") }
            _botsMutationOverlay.value = null to "Validating & syncing package..."
            repo.uploadBotFromUri(name, runtime, executionMode, uri).fold(
                onSuccess = { res ->
                    _mutationState.update { it.copy(isMutating = false, statusMessage = "Bot synced to Firestore.") }
                    _botsMutationOverlay.value = null to "Bot synced to Firestore."
                    onUploaded(res)
                },
                onFailure = { err ->
                    val msg = unwrapFirestoreMessage(err, "Upload validation failed.")
                    _mutationState.update { it.copy(isMutating = false, error = msg, statusMessage = null) }
                    _botsMutationOverlay.value = msg to null
                },
            )
        }
    }

    fun updateBotFile(botId: String, uri: Uri) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isMutating = true, error = null, statusMessage = null) }
            repo.updateBotFileFromUri(botId, uri).fold(
                onSuccess = {
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = null to "Bot package updated & synced."
                },
                onFailure = { err ->
                    val msg = unwrapFirestoreMessage(err, "Unable to update bot package.")
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = msg to null
                },
            )
        }
    }

    fun installDependencies(botId: String, deps: List<String>, onDone: () -> Unit) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isMutating = true) }
            repo.configureDependencies(botId, deps).fold(
                onSuccess = {
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = null to "Dependencies saved."
                    onDone()
                },
                onFailure = { err ->
                    val msg = unwrapFirestoreMessage(err, "Failed to update dependencies.")
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = msg to null
                },
            )
        }
    }

    fun updateBotConfig(
        botId: String,
        name: String,
        entryFile: String,
        executionMode: String,
        autoRestart: Boolean,
        envVars: Map<String, String>,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isMutating = true) }
            repo.updateBotConfig(botId, name, entryFile, executionMode, autoRestart, envVars).fold(
                onSuccess = {
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = null to "Configuration saved."
                    onSaved()
                },
                onFailure = { err ->
                    val msg = unwrapFirestoreMessage(err, "Failed to save configuration.")
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = msg to null
                },
            )
        }
    }

    fun startBot(bot: BotRecord, appContext: Context? = null) {
        viewModelScope.launch {
            val isLocalJs = bot.runtime == "javascript" && bot.executionMode == "local_android" && appContext != null
            if (isLocalJs && appContext != null) {
                val script = bot.scriptContent?.takeIf { it.isNotBlank() }
                    ?: BotHostingForegroundService.DEFAULT_HEARTBEAT_JS
                BotHostingForegroundService.start(appContext, bot.name, script)
                observeLocalRunnerToFirestore(bot)
            }
            repo.updateBotRuntimeStatus(
                botId = bot.id,
                status = "running",
                cpuPercent = if (isLocalJs) 4.2 else 2.5,
                ramMb = if (isLocalJs) 28.0 else 36.0,
                logMessage = if (isLocalJs) "Started local Mozilla Rhino JS runtime." else "Cloud-synced bot marked running.",
            ).onFailure { err ->
                _botsMutationOverlay.value = unwrapFirestoreMessage(err, "Unable to start bot.") to null
            }
        }
    }

    fun stopBot(bot: BotRecord, appContext: Context? = null) {
        viewModelScope.launch {
            if (bot.executionMode == "local_android" && appContext != null &&
                localMetrics.value.isRunning && localMetrics.value.botName == bot.name
            ) {
                BotHostingForegroundService.stop(appContext)
            }
            localLogSyncJob?.cancel()
            repo.updateBotRuntimeStatus(
                botId = bot.id,
                status = "stopped",
                cpuPercent = 0.0,
                ramMb = 0.0,
                logMessage = "Bot stopped by user.",
            ).onFailure { err ->
                _botsMutationOverlay.value = unwrapFirestoreMessage(err, "Unable to stop bot.") to null
            }
        }
    }

    fun restartBot(bot: BotRecord, appContext: Context? = null) {
        viewModelScope.launch {
            val isLocalJs = bot.runtime == "javascript" && bot.executionMode == "local_android" && appContext != null
            if (isLocalJs && appContext != null) {
                val script = bot.scriptContent?.takeIf { it.isNotBlank() }
                    ?: BotHostingForegroundService.DEFAULT_HEARTBEAT_JS
                BotHostingForegroundService.start(appContext, bot.name, script)
                observeLocalRunnerToFirestore(bot)
            }
            repo.updateBotRuntimeStatus(
                botId = bot.id,
                status = "running",
                cpuPercent = 4.0,
                ramMb = 26.0,
                incrementRestart = true,
                logMessage = "Bot restarted.",
            ).onFailure { err ->
                _botsMutationOverlay.value = unwrapFirestoreMessage(err, "Unable to restart bot.") to null
            }
        }
    }

    private fun observeLocalRunnerToFirestore(bot: BotRecord) {
        localLogSyncJob?.cancel()
        var lastCount = localHostingStateHolder.logs.value.size
        localLogSyncJob = viewModelScope.launch {
            localHostingStateHolder.logs.collect { list ->
                if (list.size > lastCount) {
                    val added = list.drop(lastCount)
                    lastCount = list.size
                    added.forEach { entry ->
                        repo.appendBotLog(
                            botId = bot.id,
                            botName = bot.name,
                            stream = entry.stream,
                            severity = entry.severity,
                            message = entry.message,
                        )
                    }
                }
            }
        }
    }

    fun toggleMonitoring(botId: String) {
        viewModelScope.launch {
            repo.toggleMonitoring(botId).onFailure { err ->
                _botsMutationOverlay.value = unwrapFirestoreMessage(err, "Unable to update monitoring state.") to null
            }
        }
    }

    fun deleteBot(botId: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            _mutationState.update { it.copy(isMutating = true) }
            repo.deleteBot(botId).fold(
                onSuccess = {
                    _mutationState.update { it.copy(isMutating = false) }
                    onDeleted()
                },
                onFailure = { err ->
                    _mutationState.update { it.copy(isMutating = false) }
                    _botsMutationOverlay.value = unwrapFirestoreMessage(err, "Unable to delete bot.") to null
                },
            )
        }
    }

    fun startTerminalSession(botId: String) {
        activeBotId.value = botId
    }

    fun stopTerminalSession() {
        activeBotId.value = null
    }

    fun toggleTerminalPause() = _terminalControls.update { it.copy(isPaused = !it.isPaused) }
    fun toggleAutoScroll() = _terminalControls.update { it.copy(autoScroll = !it.autoScroll) }
    fun setSeverityFilter(sev: String) = _terminalControls.update { it.copy(severityFilter = sev) }
    fun setSearchQuery(q: String) = _terminalControls.update { it.copy(searchQuery = q) }
    fun clearVisibleLogs() = _terminalControls.update { it.copy(logs = emptyList()) }
    fun clearLocalLogs() = localHostingStateHolder.clearLogs()
    fun clearMessages() {
        _botsMutationOverlay.value = null to null
        _mutationState.update { it.copy(error = null, statusMessage = null) }
    }
}
