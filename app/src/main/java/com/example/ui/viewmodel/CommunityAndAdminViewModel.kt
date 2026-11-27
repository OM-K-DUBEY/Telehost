package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.unwrapFirestoreMessage
import com.example.data.model.Announcement
import com.example.data.model.HostingPlan
import com.example.data.model.PlanCatalog
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.UserProfile
import com.example.data.repository.TelehostFirestoreRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CommunityActionState(
    val isLoading: Boolean = false,
    val plans: List<HostingPlan> = PlanCatalog.plans,
    val selectedTicketId: String? = null,
    val checkoutMessage: String? = null,
    val actionMessage: String? = null,
    val error: String? = null,
)

data class AdminUiState(
    val isAdmin: Boolean = false,
    val isChecking: Boolean = true,
    val isMutating: Boolean = false,
    val selectedTicketId: String? = null,
    val error: String? = null,
    val statusMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityAndAdminViewModel(
    private val repo: TelehostFirestoreRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _communityAction = MutableStateFlow(CommunityActionState())
    val communityAction: StateFlow<CommunityActionState> = _communityAction.asStateFlow()

    private val _selectedUserTicketId = MutableStateFlow<String?>(null)
    private val _selectedAdminTicketId = MutableStateFlow<String?>(null)

    private val _adminState = MutableStateFlow(AdminUiState())
    val adminState: StateFlow<AdminUiState> = _adminState.asStateFlow()

    val announcements: StateFlow<List<Announcement>> = repo.observeAnnouncements()
        .catch { e ->
            if (e is CancellationException) throw e
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentPlanSlug: StateFlow<String> = repo.observeUserProfile(currentUserId)
        .combine(flowOf(Unit)) { profile, _ -> profile?.planSlug ?: "free" }
        .catch { e ->
            if (e is CancellationException) throw e
            emit("free")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "free")

    val userTickets: StateFlow<List<SupportTicket>> = repo.observeUserSupportTickets(currentUserId)
        .catch { e ->
            if (e is CancellationException) throw e
            _communityAction.update { it.copy(error = unwrapFirestoreMessage(e, "Failed to load support tickets.")) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedUserMessages: StateFlow<List<SupportMessage>> = _selectedUserTicketId
        .flatMapLatest { ticketId ->
            if (ticketId == null) flowOf(emptyList())
            else repo.observeTicketMessages(currentUserId, ticketId, isAdminQuery = false)
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminUsers: StateFlow<List<UserProfile>> = _adminState
        .flatMapLatest { state ->
            if (!state.isAdmin) flowOf(emptyList())
            else repo.observeAllUsersForAdmin().catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val adminTickets: StateFlow<List<SupportTicket>> = _adminState
        .flatMapLatest { state ->
            if (!state.isAdmin) flowOf(emptyList())
            else repo.observeAllSupportTicketsForAdmin().catch { e ->
                if (e is CancellationException) throw e
                emit(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val selectedAdminMessages: StateFlow<List<SupportMessage>> = _selectedAdminTicketId
        .flatMapLatest { ticketId ->
            if (ticketId == null || !_adminState.value.isAdmin) flowOf(emptyList())
            else repo.observeTicketMessages(currentUserId, ticketId, isAdminQuery = true)
                .catch { e ->
                    if (e is CancellationException) throw e
                    emit(emptyList())
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshAdminStatus()
    }

    fun refreshAdminStatus() {
        viewModelScope.launch {
            val isAdmin = repo.isCurrentUserAdmin()
            _adminState.update { it.copy(isAdmin = isAdmin, isChecking = false) }
        }
    }

    fun selectUserTicket(ticketId: String?) {
        _selectedUserTicketId.value = ticketId
        _communityAction.update { it.copy(selectedTicketId = ticketId) }
        if (ticketId != null) {
            viewModelScope.launch { repo.markTicketReadByUser(ticketId) }
        }
    }

    fun selectAdminTicket(ticketId: String?) {
        _selectedAdminTicketId.value = ticketId
        _adminState.update { it.copy(selectedTicketId = ticketId) }
        if (ticketId != null) {
            viewModelScope.launch { repo.adminMarkSupportRead(ticketId) }
        }
    }

    fun submitSupportTicket(
        userName: String,
        subject: String,
        body: String,
        attachmentUri: Uri?,
        onDone: () -> Unit,
    ) {
        viewModelScope.launch {
            _communityAction.update { it.copy(isLoading = true, error = null, actionMessage = null) }
            repo.createSupportTicket(userName, subject, body, attachmentUri).fold(
                onSuccess = { newId ->
                    _selectedUserTicketId.value = newId
                    _communityAction.update {
                        it.copy(isLoading = false, selectedTicketId = newId, actionMessage = "Support ticket submitted.")
                    }
                    onDone()
                },
                onFailure = { err ->
                    _communityAction.update {
                        it.copy(isLoading = false, error = unwrapFirestoreMessage(err, "Unable to create ticket."))
                    }
                },
            )
        }
    }

    fun replySupport(ticketId: String, body: String, attachmentUri: Uri? = null) {
        viewModelScope.launch {
            repo.replySupportTicket(ticketId, body, attachmentUri).onFailure { err ->
                _communityAction.update { it.copy(error = unwrapFirestoreMessage(err, "Unable to send reply.")) }
            }
        }
    }

    fun selectPlan(planSlug: String) {
        viewModelScope.launch {
            _communityAction.update { it.copy(isLoading = true, error = null, checkoutMessage = null) }
            repo.selectPlan(planSlug).fold(
                onSuccess = {
                    val planName = PlanCatalog.forSlug(planSlug).name
                    _communityAction.update {
                        it.copy(isLoading = false, checkoutMessage = "Active plan updated to $planName.")
                    }
                },
                onFailure = { err ->
                    _communityAction.update {
                        it.copy(isLoading = false, error = unwrapFirestoreMessage(err, "Unable to update plan."))
                    }
                },
            )
        }
    }

    fun adminReplySupport(ticketId: String, body: String) {
        viewModelScope.launch {
            repo.adminReplySupport(ticketId, body).fold(
                onSuccess = { _adminState.update { it.copy(statusMessage = "Admin reply sent.") } },
                onFailure = { err -> _adminState.update { it.copy(error = unwrapFirestoreMessage(err, "Failed to reply.")) } },
            )
        }
    }

    fun adminToggleUserStatus(targetUid: String, currentStatus: String) {
        viewModelScope.launch {
            val next = if (currentStatus == "suspended") "active" else "suspended"
            repo.adminSetUserAccountStatus(targetUid, next).fold(
                onSuccess = { _adminState.update { it.copy(statusMessage = "User account updated to $next.") } },
                onFailure = { err -> _adminState.update { it.copy(error = unwrapFirestoreMessage(err, "Unable to update account.")) } },
            )
        }
    }

    fun adminPostAnnouncement(title: String, body: String, severity: String) {
        viewModelScope.launch {
            repo.adminPostAnnouncement(title, body, severity).fold(
                onSuccess = { _adminState.update { it.copy(statusMessage = "Announcement published.") } },
                onFailure = { err -> _adminState.update { it.copy(error = unwrapFirestoreMessage(err, "Unable to publish announcement.")) } },
            )
        }
    }

    fun adminDeleteAnnouncement(id: String) {
        viewModelScope.launch {
            repo.adminDeleteAnnouncement(id).onFailure { err ->
                _adminState.update { it.copy(error = unwrapFirestoreMessage(err, "Unable to delete announcement.")) }
            }
        }
    }

    fun clearCommunityMessages() =
        _communityAction.update { it.copy(error = null, actionMessage = null, checkoutMessage = null) }

    fun clearAdminMessages() =
        _adminState.update { it.copy(error = null, statusMessage = null) }
}
