package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.local.SessionPreferences
import com.example.data.model.AppNotification
import com.example.data.model.BotLogEntry
import com.example.data.model.BotRecord
import com.example.data.model.HostingPlan
import com.example.data.model.PlanCatalog
import com.example.data.model.UserProfile
import com.example.data.repository.TelehostFirestoreRepository
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DashboardSummary(
    val user: UserProfile,
    val plan: HostingPlan,
    val totalBots: Int,
    val runningBots: Int,
    val stoppedBots: Int,
    val failedBots: Int,
    val cpuUsagePercent: Double,
    val ramUsageMb: Double,
    val storageUsageMb: Double,
    val hostingUptimeSeconds: Long,
    val recentLogs: List<BotLogEntry>,
    val notifications: List<AppNotification>,
)

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Success(val data: DashboardSummary) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

data class ProfileActionState(
    val isSaving: Boolean = false,
    val error: String? = null,
    val statusMessage: String? = null,
)

class AuthAndDashboardViewModel(
    private val repo: TelehostFirestoreRepository,
    private val prefs: SessionPreferences,
    private val currentUserId: String,
) : ViewModel() {

    private val _actionState = MutableStateFlow(ProfileActionState())
    val actionState: StateFlow<ProfileActionState> = _actionState.asStateFlow()

    val themePreference: StateFlow<ThemePreference> = prefs.themePreferenceFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ThemePreference.DARK,
    )

    val logBufferLimit: StateFlow<Int> = prefs.logBufferLimitFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 500,
    )

    val userProfile: StateFlow<UserProfile?> = repo.observeUserProfile(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _actionState.update { it.copy(error = unwrapFirestoreMessage(e, "Failed to sync profile.")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val notifications: StateFlow<List<AppNotification>> = repo.observeNotifications(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dashboardState: StateFlow<DashboardUiState> = combine(
        repo.observeUserProfile(currentUserId),
        repo.observeBots(currentUserId),
        repo.observeRecentLogs(currentUserId, limit = 15L),
        repo.observeNotifications(currentUserId),
    ) { profile, bots, logs, notifs ->
        if (profile == null) {
            DashboardUiState.Loading
        } else {
            val plan = PlanCatalog.forSlug(profile.planSlug)
            val totalStorageMb = bots.sumOf { it.fileSizeBytes } / (1024.0 * 1024.0)
            val summary = DashboardSummary(
                user = profile,
                plan = plan,
                totalBots = bots.size,
                runningBots = bots.count { it.status == "running" },
                stoppedBots = bots.count { it.status == "stopped" || it.status == "validated" },
                failedBots = bots.count { it.status == "failed" },
                cpuUsagePercent = bots.filter { it.status == "running" }.sumOf { it.cpuPercent },
                ramUsageMb = bots.filter { it.status == "running" }.sumOf { it.ramMb },
                storageUsageMb = totalStorageMb,
                hostingUptimeSeconds = bots.maxOfOrNull { it.uptimeSeconds } ?: 0L,
                recentLogs = logs,
                notifications = notifs,
            )
            DashboardUiState.Success(summary) as DashboardUiState
        }
    }
        .catch { e ->
            if (e is CancellationException) throw e
            emit(DashboardUiState.Error(unwrapFirestoreMessage(e, "Unable to sync dashboard from Firestore.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState.Loading)

    init {
        ensureProfileInitialized()
    }

    fun ensureProfileInitialized() {
        viewModelScope.launch {
            _actionState.update { it.copy(error = null) }
            repo.ensureUserProfile().onFailure { err ->
                _actionState.update { it.copy(error = unwrapFirestoreMessage(err, "Failed to initialize account profile.")) }
            }
        }
    }

    fun setTheme(theme: ThemePreference) {
        viewModelScope.launch { prefs.setThemePreference(theme) }
    }

    fun setLogBufferLimit(limit: Int) {
        viewModelScope.launch { prefs.setLogBufferLimit(limit) }
    }

    fun saveProfile(
        displayName: String,
        telegramHandle: String,
        bio: String,
        purpose: String,
        onSaved: () -> Unit,
    ) {
        viewModelScope.launch {
            _actionState.update { it.copy(isSaving = true, error = null, statusMessage = null) }
            repo.updateProfile(displayName, telegramHandle, bio, purpose).fold(
                onSuccess = {
                    _actionState.update { it.copy(isSaving = false, statusMessage = "Profile saved.") }
                    onSaved()
                },
                onFailure = { err ->
                    _actionState.update { it.copy(isSaving = false, error = unwrapFirestoreMessage(err, "Unable to save profile.")) }
                },
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repo.markNotificationRead(notificationId)
        }
    }

    fun clearMessages() {
        _actionState.update { it.copy(error = null, statusMessage = null) }
    }
}
