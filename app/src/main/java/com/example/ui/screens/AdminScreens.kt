package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.ConsoleCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelehostTopBar
import com.example.ui.theme.EmeraldRunning
import com.example.ui.viewmodel.CommunityAndAdminViewModel

@Composable
fun AdminPanelScreen(
    viewModel: CommunityAndAdminViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.adminState.collectAsStateWithLifecycle()
    val users by viewModel.adminUsers.collectAsStateWithLifecycle()
    val tickets by viewModel.adminTickets.collectAsStateWithLifecycle()
    val selectedMessages by viewModel.selectedAdminMessages.collectAsStateWithLifecycle()
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf("Support") }
    var annTitle by remember { mutableStateOf("") }
    var annBody by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TelehostTopBar(title = "TELEHOST Admin", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        if (!state.isAdmin) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Administrator privileges required.", color = MaterialTheme.colorScheme.error)
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf("Support", "Users", "Announcements").forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab) },
                    )
                }
            }

            state.statusMessage?.let {
                Text(it, color = EmeraldRunning, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (selectedTab) {
                    "Support" -> {
                        if (tickets.isEmpty()) {
                            item { Text("No support tickets yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else {
                            items(tickets, key = { it.id }) { ticket ->
                                val isSelected = state.selectedTicketId == ticket.id
                                ConsoleCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.selectAdminTicket(if (isSelected) null else ticket.id) },
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${ticket.subject} (${ticket.userName})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                        StatusPill(status = if (ticket.unreadByAdmin) "warning" else ticket.status)
                                    }
                                    if (isSelected) {
                                        Spacer(Modifier.height(8.dp))
                                        selectedMessages.forEach { m ->
                                            Text("[${m.senderRole}] ${m.body}", style = MaterialTheme.typography.bodyMedium)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            OutlinedTextField(
                                                value = replyText,
                                                onValueChange = { replyText = it },
                                                placeholder = { Text("Admin reply...") },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Button(
                                                onClick = {
                                                    if (replyText.isNotBlank()) {
                                                        viewModel.adminReplySupport(ticket.id, replyText)
                                                        replyText = ""
                                                    }
                                                },
                                            ) { Text("Reply") }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Users" -> {
                        items(users, key = { it.userId }) { u ->
                            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleMedium)
                                        Text(u.email ?: u.userId, style = MaterialTheme.typography.labelSmall)
                                        Text("Plan: ${u.planSlug}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    StatusPill(status = u.accountStatus)
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { viewModel.adminToggleUserStatus(u.userId, u.accountStatus) }) {
                                    Text(if (u.accountStatus == "suspended") "Restore Active" else "Suspend Account")
                                }
                            }
                        }
                    }

                    "Announcements" -> {
                        item {
                            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                                Text("Publish Announcement", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(value = annTitle, onValueChange = { annTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(value = annBody, onValueChange = { annBody = it }, label = { Text("Message") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        viewModel.adminPostAnnouncement(annTitle, annBody, "info")
                                        annTitle = ""
                                        annBody = ""
                                    },
                                    enabled = annTitle.isNotBlank() && annBody.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("Publish") }
                            }
                        }
                        items(announcements, key = { it.id }) { ann ->
                            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text(ann.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { viewModel.adminDeleteAnnouncement(ann.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete announcement")
                                    }
                                }
                                Text(ann.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}
