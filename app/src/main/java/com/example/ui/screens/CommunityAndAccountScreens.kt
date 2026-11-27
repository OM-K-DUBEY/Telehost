package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.signOutGoogleAndFirebase
import com.example.data.model.PlanCatalog
import com.example.ui.components.ConsoleCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TelehostTopBar
import com.example.ui.theme.EmeraldRunning
import com.example.ui.theme.ThemePreference
import com.example.ui.viewmodel.AuthAndDashboardViewModel
import com.example.ui.viewmodel.CommunityAndAdminViewModel
import com.example.ui.viewmodel.DashboardUiState

@Composable
fun DeveloperInfoScreen(
    viewModel: CommunityAndAdminViewModel,
    onBack: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    val announcements by viewModel.announcements.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val devName = stringResource(R.string.developer_name)
    val telegramUrl = stringResource(R.string.developer_telegram_url)
    val contactLabel = stringResource(R.string.contact_on_telegram)

    Scaffold(
        topBar = { TelehostTopBar(title = "About Developer", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_dev_avatar),
                            contentDescription = "Developer profile avatar",
                            modifier = Modifier.size(72.dp).clip(CircleShape),
                            contentScale = ContentScale.Crop,
                        )
                        Column {
                            Text(devName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("developer_name_text"))
                            Text("@$devName", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text("TELEHOST v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Designed and built by $devName — Android engineer & Telegram automation builder focused on fast, secure bot management powered by Firebase Cloud Firestore and on-device Rhino JS execution.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(telegramUrl)))
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("contact_on_telegram_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(contactLabel)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onOpenPrivacy) { Text("Privacy Policy") }
                        TextButton(onClick = onOpenTerms) { Text("Terms & Conditions") }
                    }
                }
            }

            item { Text("Platform Announcements", style = MaterialTheme.typography.titleMedium) }
            if (announcements.isEmpty()) {
                item {
                    ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No announcements published.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(announcements, key = { it.id }) { ann ->
                    ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(ann.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            StatusPill(status = ann.severity)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(ann.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackSupportScreen(
    authVm: AuthAndDashboardViewModel,
    viewModel: CommunityAndAdminViewModel,
    onBack: () -> Unit,
    onOpenAdminPanel: () -> Unit,
) {
    val actionState by viewModel.communityAction.collectAsStateWithLifecycle()
    val adminState by viewModel.adminState.collectAsStateWithLifecycle()
    val tickets by viewModel.userTickets.collectAsStateWithLifecycle()
    val selectedMessages by viewModel.selectedUserMessages.collectAsStateWithLifecycle()
    val profile by authVm.userProfile.collectAsStateWithLifecycle()

    var subject by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<Uri?>(null) }
    var replyText by remember { mutableStateOf("") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachmentUri = uri
    }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) attachmentUri = uri
    }

    Scaffold(
        topBar = {
            TelehostTopBar(
                title = "Feedback & Support",
                onBack = onBack,
                actions = {
                    if (adminState.isAdmin) {
                        IconButton(
                            onClick = onOpenAdminPanel,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("feedback_admin_entry"),
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = "Admin Console",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Submit Support Ticket", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("feedback_subject_input"),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Message Body") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("feedback_body_input"),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Screenshot")
                        }
                        OutlinedButton(
                            onClick = { docPicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Attach File")
                        }
                    }
                    attachmentUri?.let {
                        Spacer(Modifier.height(6.dp))
                        Text("Attached: ${it.lastPathSegment}", style = MaterialTheme.typography.labelSmall, color = EmeraldRunning)
                    }
                    actionState.error?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = MaterialTheme.colorScheme.error)
                    }
                    actionState.actionMessage?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, color = EmeraldRunning)
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            viewModel.submitSupportTicket(
                                userName = profile?.displayName ?: "TELEHOST User",
                                subject = subject,
                                body = body,
                                attachmentUri = attachmentUri,
                            ) {
                                subject = ""
                                body = ""
                                attachmentUri = null
                            }
                        },
                        enabled = !actionState.isLoading && subject.trim().length >= 3 && body.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("feedback_submit_btn"),
                    ) {
                        Text("Send Support Ticket")
                    }
                }
            }

            item { Text("Your Support Tickets", style = MaterialTheme.typography.titleMedium) }
            if (tickets.isEmpty()) {
                item {
                    ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                        Text("No tickets yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                items(tickets, key = { it.id }) { ticket ->
                    val isSelected = actionState.selectedTicketId == ticket.id
                    ConsoleCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.selectUserTicket(if (isSelected) null else ticket.id) },
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(ticket.subject, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            StatusPill(status = if (ticket.unreadByUser) "unread" else ticket.status)
                        }
                        if (isSelected) {
                            Spacer(Modifier.height(8.dp))
                            selectedMessages.forEach { msg ->
                                val prefix = if (msg.senderRole == "admin") "Admin" else "You"
                                Text(
                                    "[$prefix] ${msg.body}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (msg.senderRole == "admin") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                msg.attachmentName?.let { att ->
                                    Text("Attachment: $att", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                            if (ticket.status != "closed") {
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = replyText,
                                        onValueChange = { replyText = it },
                                        placeholder = { Text("Reply...") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            if (replyText.isNotBlank()) {
                                                viewModel.replySupport(ticket.id, replyText)
                                                replyText = ""
                                            }
                                        },
                                    ) { Text("Send") }
                                }
                            }
                        } else {
                            Spacer(Modifier.height(4.dp))
                            Text("Tap to view messages", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    viewModel: AuthAndDashboardViewModel,
    onBack: () -> Unit,
    onEditProfile: () -> Unit,
    onOpenSubscriptions: () -> Unit,
) {
    val user by viewModel.userProfile.collectAsStateWithLifecycle()
    val dashState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    Scaffold(
        topBar = {
            TelehostTopBar(
                title = "Profile",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onEditProfile) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit profile")
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text(user?.displayName ?: "TELEHOST Developer", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(4.dp))
                Text(user?.email ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                user?.telegramHandle?.takeIf { it.isNotBlank() }?.let { handle ->
                    Spacer(Modifier.height(4.dp))
                    Text("Telegram: $handle", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                user?.purpose?.takeIf { it.isNotBlank() }?.let { purpose ->
                    Spacer(Modifier.height(4.dp))
                    Text("Purpose: $purpose", style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(Modifier.height(8.dp))
                StatusPill(status = user?.accountStatus ?: "active")
            }

            val plan = PlanCatalog.forSlug(user?.planSlug ?: "free")
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("Plan & Quotas", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text("Active Plan: ${plan.name}", style = MaterialTheme.typography.bodyMedium)
                Text("Max Bots: ${plan.maxBots} • Storage: ${plan.maxStorageMb} MB • RAM/bot: ${plan.maxRamMb} MB", style = MaterialTheme.typography.labelSmall)
                if (dashState is DashboardUiState.Success) {
                    val d = (dashState as DashboardUiState.Success).data
                    Text("Current Bots: ${d.totalBots} (${d.runningBots} running)", style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick = onOpenSubscriptions, modifier = Modifier.fillMaxWidth()) {
                    Text("Manage Plan")
                }
            }

            OutlinedButton(
                onClick = { signOutGoogleAndFirebase(credentialManager, scope) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("profile_logout_btn"),
            ) {
                Text("Sign Out")
            }
        }
    }
}

@Composable
fun SubscriptionPlansScreen(
    viewModel: CommunityAndAdminViewModel,
    onBack: () -> Unit,
) {
    val actionState by viewModel.communityAction.collectAsStateWithLifecycle()
    val currentSlug by viewModel.currentPlanSlug.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TelehostTopBar(title = "Hosting Plans", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            actionState.checkoutMessage?.let { msg ->
                item {
                    ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                        Text(msg, style = MaterialTheme.typography.bodyMedium, color = EmeraldRunning)
                    }
                }
            }
            actionState.error?.let { err ->
                item {
                    Text(err, color = MaterialTheme.colorScheme.error)
                }
            }

            items(actionState.plans, key = { it.slug }) { plan ->
                val priceText = if (plan.monthlyPriceCents == 0) "Free" else "$${plan.monthlyPriceCents / 100}/month"
                val isCurrent = currentSlug == plan.slug
                ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(plan.name, style = MaterialTheme.typography.titleLarge)
                        Text(priceText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(plan.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    plan.features.forEach { f ->
                        Text("• $f", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.selectPlan(plan.slug) },
                        enabled = !actionState.isLoading && !isCurrent,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(if (isCurrent) "Current Plan" else "Switch to ${plan.name}")
                    }
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    viewModel: AuthAndDashboardViewModel,
    onBack: () -> Unit,
) {
    val itemsList by viewModel.notifications.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TelehostTopBar(title = "Notifications", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        if (itemsList.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No notifications yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(itemsList, key = { it.id }) { notif ->
                    ConsoleCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (notif.unread) viewModel.markNotificationRead(notif.id) },
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(notif.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            StatusPill(status = if (notif.unread) "warning" else notif.severity)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(notif.body, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    viewModel: AuthAndDashboardViewModel,
    onBack: () -> Unit,
    onOpenDeveloper: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenTerms: () -> Unit,
) {
    val themePref by viewModel.themePreference.collectAsStateWithLifecycle()
    val bufferLimit by viewModel.logBufferLimit.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TelehostTopBar(title = "Settings", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { pref ->
                        FilterChip(
                            selected = themePref == pref,
                            onClick = { viewModel.setTheme(pref) },
                            label = { Text(pref.name) },
                        )
                    }
                }
            }

            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("Terminal Log Buffer", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(200, 500, 1000).forEach { limit ->
                        FilterChip(
                            selected = bufferLimit == limit,
                            onClick = { viewModel.setLogBufferLimit(limit) },
                            label = { Text("$limit lines") },
                        )
                    }
                }
            }

            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("About & Legal", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = onOpenDeveloper,
                    modifier = Modifier.fillMaxWidth().testTag("settings_developer_info_btn"),
                ) { Text("About Developer (Hackerwibes)") }
                TextButton(onClick = onOpenPrivacy, modifier = Modifier.fillMaxWidth()) { Text("Privacy Policy") }
                TextButton(onClick = onOpenTerms, modifier = Modifier.fillMaxWidth()) { Text("Terms & Conditions") }
            }
        }
    }
}

@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TelehostTopBar(title = "Privacy Policy", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("TELEHOST Privacy Policy", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Authentication: TELEHOST uses Firebase Authentication with Google Sign-In via Android Credential Manager. No passwords or raw Telegram login credentials are stored by the app.\n\n" +
                        "2. Cloud Sync: Bot metadata, dependency manifests, environment key-value configurations, support tickets, and telemetry logs are stored privately per user in Firebase Cloud Firestore under strict owner-only security rules.\n\n" +
                        "3. On-Device Execution: Local JavaScript bots execute directly on your device inside Mozilla Rhino without sending your Telegram bot token to third-party servers.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
fun TermsConditionsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = { TelehostTopBar(title = "Terms & Conditions", onBack = onBack) },
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ConsoleCard(modifier = Modifier.fillMaxWidth()) {
                Text("TELEHOST Terms & Acceptable Use", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(
                    "1. Acceptable Bots: Only lawful Telegram automation bots are permitted. Spam flooding, credential harvesting, and malicious payloads are strictly prohibited.\n\n" +
                        "2. Local & Cloud Limits: Local JavaScript execution operates under Android Foreground Service battery and OS scheduling limits. Firestore records are subject to workspace quota limits.\n\n" +
                        "3. Developer Contact: Reach Hackerwibes via Telegram for support or inquiries.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
