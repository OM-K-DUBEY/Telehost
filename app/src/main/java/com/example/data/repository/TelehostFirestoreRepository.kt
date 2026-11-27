package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AppNotification
import com.example.data.model.Announcement
import com.example.data.model.BotLogEntry
import com.example.data.model.BotPackageInspector
import com.example.data.model.BotRecord
import com.example.data.model.InspectedBotPackage
import com.example.data.model.PlanCatalog
import com.example.data.model.SupportMessage
import com.example.data.model.SupportTicket
import com.example.data.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class UploadedBotResult(
    val bot: BotRecord,
    val inspection: InspectedBotPackage,
)

class TelehostFirestoreRepository(
    private val db: FirebaseFirestore,
    private val context: Context,
    private val auth: FirebaseAuth,
) {
    private val est = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    private fun requireUid(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google first.")

    private fun usersCollection() = db.collection("users")
    private fun userDoc(uid: String) = usersCollection().document(uid)
    private fun botsCollection(uid: String) = userDoc(uid).collection("bots")
    private fun botLogsCollection(uid: String) = userDoc(uid).collection("bot_logs")
    private fun notificationsCollection(uid: String) = userDoc(uid).collection("notifications")
    private fun supportTicketsCollection() = db.collection("support_tickets")
    private fun announcementsCollection() = db.collection("announcements")

    suspend fun ensureUserProfile(): Result<UserProfile> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = currentUser.uid
        val path = "users/$uid"
        return try {
            val docRef = userDoc(uid)
            val snap = docRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(UserProfile::class.java, est)
                    ?: throw IllegalStateException("Corrupted user profile document.")
                Result.success(existing)
            } else {
                val fallbackName = currentUser.displayName?.trim()?.take(80)?.takeIf { it.isNotEmpty() }
                    ?: currentUser.email?.substringBefore('@')?.take(80)?.takeIf { it.isNotEmpty() }
                    ?: "TELEHOST Developer"
                val newProfile = UserProfile(
                    id = uid,
                    userId = uid,
                    displayName = fallbackName,
                    email = currentUser.email?.take(120),
                    planSlug = "free",
                    accountStatus = "active",
                    profileCompleted = false,
                )
                docRef.set(newProfile.toCreateMap()).await()
                val welcomeNotif = AppNotification(
                    userId = uid,
                    title = "Welcome to TELEHOST",
                    body = "Your Google account is connected to Firebase Cloud Firestore. Upload a .py, .js, or .zip bot package to get started.",
                    severity = "info",
                    unread = true,
                )
                notificationsCollection(uid).document(UUID.randomUUID().toString())
                    .set(welcomeNotif.toCreateMap())
                    .await()
                val created = docRef.get().await().toObject(UserProfile::class.java, est) ?: newProfile
                Result.success(created)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeUserProfile(uid: String): Flow<UserProfile?> =
        userDoc(uid).snapshots().map { snap ->
            if (snap.exists()) snap.toObject(UserProfile::class.java, est) else null
        }

    suspend fun updateProfile(
        displayName: String,
        telegramHandle: String?,
        bio: String?,
        purpose: String?,
    ): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid"
        return try {
            val cleanName = displayName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty." }
            val updates = hashMapOf<String, Any>(
                "displayName" to cleanName,
                "telegramHandle" to (telegramHandle?.trim()?.take(64).orEmpty()),
                "bio" to (bio?.trim()?.take(300).orEmpty()),
                "purpose" to (purpose?.trim()?.take(120).orEmpty()),
                "profileCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun selectPlan(planSlug: String): Result<Unit> {
        val uid = requireUid()
        val validSlug = PlanCatalog.forSlug(planSlug).slug
        val path = "users/$uid"
        return try {
            userDoc(uid).update(
                mapOf(
                    "planSlug" to validSlug,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            createNotificationInternal(
                uid = uid,
                title = "Hosting Plan Updated",
                body = "Active plan switched to ${PlanCatalog.forSlug(validSlug).name}.",
                severity = "info",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeBots(uid: String): Flow<List<BotRecord>> =
        botsCollection(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(BotRecord::class.java, est) }
            }

    fun observeBot(uid: String, botId: String): Flow<BotRecord?> =
        botsCollection(uid).document(botId).snapshots().map { snap ->
            if (snap.exists()) snap.toObject(BotRecord::class.java, est) else null
        }

    suspend fun uploadBotFromUri(
        name: String,
        requestedRuntime: String?,
        executionMode: String,
        uri: Uri,
    ): Result<UploadedBotResult> {
        val uid = requireUid()
        val botId = UUID.randomUUID().toString()
        val path = "users/$uid/bots/$botId"
        return try {
            ensureUserProfile().getOrThrow()
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Bot name must be at least 2 characters." }
            val (fileName, bytes) = readBytesFromUri(uri)
            val inspected = BotPackageInspector.inspect(fileName, bytes, requestedRuntime)
            val safeMode = if (executionMode == "cloud_sync" || executionMode == "cloud") "cloud_sync" else "local_android"

            val bot = BotRecord(
                id = botId,
                userId = uid,
                name = cleanName,
                runtime = inspected.runtime,
                executionMode = safeMode,
                entryFile = inspected.entryFile,
                fileName = inspected.fileName,
                fileExtension = inspected.extension,
                fileSizeBytes = inspected.fileSizeBytes,
                sha256Checksum = inspected.sha256Checksum,
                scriptContent = inspected.scriptContent,
                dependencies = inspected.detectedDependencies,
                envVars = emptyMap(),
                status = "validated",
                autoRestart = true,
                monitoringPaused = false,
                cpuPercent = 0.0,
                ramMb = 0.0,
                uptimeSeconds = 0L,
                restartCount = 0L,
                version = 1L,
            )
            botsCollection(uid).document(botId).set(bot.toCreateMap()).await()
            appendBotLogInternal(
                uid = uid,
                botId = botId,
                botName = cleanName,
                stream = "system",
                severity = if (inspected.warnings.isEmpty()) "INFO" else "WARN",
                message = buildString {
                    append("Package validated & synced to Firestore: ${inspected.fileName} (${inspected.fileSizeBytes} bytes, SHA-256 ${inspected.sha256Checksum.take(12)}...).")
                    if (inspected.warnings.isNotEmpty()) {
                        append(" Warnings: ${inspected.warnings.joinToString("; ")}")
                    }
                },
            )
            createNotificationInternal(
                uid = uid,
                title = "Bot Uploaded: $cleanName",
                body = "${inspected.fileName} (${inspected.runtime}) validated and stored securely.",
                severity = if (inspected.warnings.isEmpty()) "info" else "warning",
            )
            Result.success(UploadedBotResult(bot = bot, inspection = inspected))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBotFileFromUri(botId: String, uri: Uri): Result<BotRecord> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            val docRef = botsCollection(uid).document(botId)
            val existing = docRef.get().await().toObject(BotRecord::class.java, est)
                ?: throw IllegalStateException("Bot not found.")
            val (fileName, bytes) = readBytesFromUri(uri)
            val inspected = BotPackageInspector.inspect(fileName, bytes, existing.runtime)
            val nextVersion = existing.version + 1L
            val updates = hashMapOf<String, Any>(
                "entryFile" to inspected.entryFile,
                "fileName" to inspected.fileName,
                "fileExtension" to inspected.extension,
                "fileSizeBytes" to inspected.fileSizeBytes,
                "sha256Checksum" to inspected.sha256Checksum,
                "dependencies" to inspected.detectedDependencies,
                "version" to nextVersion,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            inspected.scriptContent?.let { updates["scriptContent"] = it }
            docRef.update(updates).await()
            appendBotLogInternal(
                uid = uid,
                botId = botId,
                botName = existing.name,
                stream = "system",
                severity = "INFO",
                message = "Updated source package to ${inspected.fileName} (v$nextVersion).",
            )
            val updated = docRef.get().await().toObject(BotRecord::class.java, est) ?: existing
            Result.success(updated)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun configureDependencies(botId: String, dependencies: List<String>): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            val cleaned = dependencies.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(50)
            val docRef = botsCollection(uid).document(botId)
            val bot = docRef.get().await().toObject(BotRecord::class.java, est)
                ?: throw IllegalStateException("Bot not found.")
            docRef.update(
                mapOf(
                    "dependencies" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            appendBotLogInternal(
                uid = uid,
                botId = botId,
                botName = bot.name,
                stream = "system",
                severity = "INFO",
                message = "Dependency manifest updated (${cleaned.size} packages: ${cleaned.joinToString(", ").ifBlank { "stdlib only" }}).",
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBotConfig(
        botId: String,
        name: String,
        entryFile: String,
        executionMode: String,
        autoRestart: Boolean,
        envVars: Map<String, String>,
    ): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            val cleanName = name.trim().take(80)
            require(cleanName.length >= 2) { "Bot name must be at least 2 characters." }
            val cleanEntry = entryFile.trim().take(120).ifBlank { "index.js" }
            val safeMode = if (executionMode == "cloud_sync" || executionMode == "cloud") "cloud_sync" else "local_android"
            val boundedEnv = envVars.entries
                .filter { it.key.isNotBlank() }
                .take(30)
                .associate { it.key.trim().take(64) to it.value.trim().take(500) }
            botsCollection(uid).document(botId).update(
                mapOf(
                    "name" to cleanName,
                    "entryFile" to cleanEntry,
                    "executionMode" to safeMode,
                    "autoRestart" to autoRestart,
                    "envVars" to boundedEnv,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBotRuntimeStatus(
        botId: String,
        status: String,
        cpuPercent: Double? = null,
        ramMb: Double? = null,
        uptimeSeconds: Long? = null,
        incrementRestart: Boolean = false,
        logMessage: String? = null,
    ): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            val docRef = botsCollection(uid).document(botId)
            val existing = docRef.get().await().toObject(BotRecord::class.java, est)
                ?: throw IllegalStateException("Bot not found.")
            val safeStatus = status.takeIf { it in setOf("validated", "running", "stopped", "failed") } ?: "stopped"
            val updates = hashMapOf<String, Any>(
                "status" to safeStatus,
                "cpuPercent" to (cpuPercent ?: existing.cpuPercent).coerceIn(0.0, 100.0),
                "ramMb" to (ramMb ?: existing.ramMb).coerceIn(0.0, 16384.0),
                "uptimeSeconds" to (uptimeSeconds ?: existing.uptimeSeconds).coerceAtLeast(0L),
                "restartCount" to (if (incrementRestart) existing.restartCount + 1L else existing.restartCount),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.update(updates).await()
            if (!logMessage.isNullOrBlank()) {
                appendBotLogInternal(
                    uid = uid,
                    botId = botId,
                    botName = existing.name,
                    stream = "system",
                    severity = if (safeStatus == "failed") "ERROR" else "INFO",
                    message = logMessage,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleMonitoring(botId: String): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            val docRef = botsCollection(uid).document(botId)
            val existing = docRef.get().await().toObject(BotRecord::class.java, est)
                ?: throw IllegalStateException("Bot not found.")
            docRef.update(
                mapOf(
                    "monitoringPaused" to !existing.monitoringPaused,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBot(botId: String): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/bots/$botId"
        return try {
            botsCollection(uid).document(botId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeRecentLogs(uid: String, limit: Long = 30L): Flow<List<BotLogEntry>> =
        botLogsCollection(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(BotLogEntry::class.java, est) }
            }

    fun observeBotLogs(uid: String, botId: String): Flow<List<BotLogEntry>> =
        botLogsCollection(uid)
            .whereEqualTo("botId", botId)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(BotLogEntry::class.java, est) }
                    .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
            }

    suspend fun appendBotLog(
        botId: String,
        botName: String,
        stream: String,
        severity: String,
        message: String,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/bot_logs"
        return try {
            appendBotLogInternal(uid, botId, botName, stream, severity, message)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    private suspend fun appendBotLogInternal(
        uid: String,
        botId: String,
        botName: String,
        stream: String,
        severity: String,
        message: String,
    ) {
        val safeStream = stream.takeIf { it in setOf("stdout", "stderr", "system") } ?: "stdout"
        val safeSev = severity.uppercase().takeIf { it in setOf("INFO", "WARN", "ERROR") } ?: "INFO"
        val entry = BotLogEntry(
            userId = uid,
            botId = botId,
            botName = botName.trim().ifBlank { "Bot" }.take(80),
            stream = safeStream,
            severity = safeSev,
            message = message.trim().ifBlank { "(empty line)" }.take(2000),
        )
        botLogsCollection(uid).document(UUID.randomUUID().toString())
            .set(entry.toCreateMap())
            .await()
    }

    fun observeNotifications(uid: String): Flow<List<AppNotification>> =
        notificationsCollection(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(50)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(AppNotification::class.java, est) }
            }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = requireUid()
        val path = "users/$uid/notifications/$notificationId"
        return try {
            notificationsCollection(uid).document(notificationId)
                .update("unread", false)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun createNotificationInternal(
        uid: String,
        title: String,
        body: String,
        severity: String = "info",
    ) {
        val safeSeverity = severity.takeIf { it in setOf("info", "warning", "error") } ?: "info"
        val notif = AppNotification(
            userId = uid,
            title = title.trim().ifBlank { "Notification" }.take(120),
            body = body.trim().ifBlank { "-" }.take(500),
            severity = safeSeverity,
            unread = true,
        )
        notificationsCollection(uid).document(UUID.randomUUID().toString())
            .set(notif.toCreateMap())
            .await()
    }

    fun observeUserSupportTickets(uid: String): Flow<List<SupportTicket>> =
        supportTicketsCollection()
            .whereEqualTo("userId", uid)
            .snapshots()
            .map { snap ->
                snap.documents
                    .mapNotNull { it.toObject(SupportTicket::class.java, est) }
                    .sortedByDescending { it.updatedAt?.seconds ?: Long.MAX_VALUE }
            }

    fun observeTicketMessages(uid: String, ticketId: String, isAdminQuery: Boolean = false): Flow<List<SupportMessage>> {
        val base = supportTicketsCollection().document(ticketId).collection("messages")
        val query = if (isAdminQuery) base else base.whereEqualTo("userId", uid)
        return query.snapshots().map { snap ->
            snap.documents
                .mapNotNull { it.toObject(SupportMessage::class.java, est) }
                .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
        }
    }

    suspend fun createSupportTicket(
        userName: String,
        subject: String,
        body: String,
        attachmentUri: Uri?,
    ): Result<String> {
        val uid = requireUid()
        val ticketId = UUID.randomUUID().toString()
        val path = "support_tickets/$ticketId"
        return try {
            val cleanSubject = subject.trim().take(120)
            val cleanBody = body.trim().take(2000)
            require(cleanSubject.length >= 3) { "Subject must be at least 3 characters." }
            require(cleanBody.isNotEmpty()) { "Message body cannot be empty." }
            val cleanName = userName.trim().ifBlank { "TELEHOST User" }.take(80)
            val attachmentName = attachmentUri?.let { resolveDisplayName(it).take(150) }

            val ticketMap = mapOf(
                "userId" to uid,
                "userName" to cleanName,
                "subject" to cleanSubject,
                "status" to "open",
                "unreadByUser" to false,
                "unreadByAdmin" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            supportTicketsCollection().document(ticketId).set(ticketMap).await()

            val msgMap = hashMapOf<String, Any>(
                "userId" to uid,
                "senderRole" to "user",
                "body" to cleanBody,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (!attachmentName.isNullOrBlank()) {
                msgMap["attachmentName"] = attachmentName
            }
            supportTicketsCollection().document(ticketId).collection("messages")
                .document(UUID.randomUUID().toString())
                .set(msgMap)
                .await()

            Result.success(ticketId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun replySupportTicket(
        ticketId: String,
        body: String,
        attachmentUri: Uri? = null,
    ): Result<Unit> {
        val uid = requireUid()
        val path = "support_tickets/$ticketId/messages"
        return try {
            val cleanBody = body.trim().take(2000)
            require(cleanBody.isNotEmpty()) { "Reply cannot be empty." }
            val attachmentName = attachmentUri?.let { resolveDisplayName(it).take(150) }

            val msgMap = hashMapOf<String, Any>(
                "userId" to uid,
                "senderRole" to "user",
                "body" to cleanBody,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            if (!attachmentName.isNullOrBlank()) {
                msgMap["attachmentName"] = attachmentName
            }
            supportTicketsCollection().document(ticketId).collection("messages")
                .document(UUID.randomUUID().toString())
                .set(msgMap)
                .await()

            supportTicketsCollection().document(ticketId).update(
                mapOf(
                    "unreadByUser" to false,
                    "unreadByAdmin" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun markTicketReadByUser(ticketId: String): Result<Unit> {
        val path = "support_tickets/$ticketId"
        return try {
            supportTicketsCollection().document(ticketId).update(
                mapOf(
                    "unreadByUser" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAnnouncements(): Flow<List<Announcement>> =
        announcementsCollection()
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(30)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(Announcement::class.java, est) }
            }

    suspend fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.isEmailVerified && user.email == "p.dileepvashist3686@gmail.com") return true
        return try {
            db.collection("admins").document(user.uid).get().await().exists()
        } catch (_: Exception) {
            false
        }
    }

    fun observeAllUsersForAdmin(): Flow<List<UserProfile>> =
        usersCollection()
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(UserProfile::class.java, est) }
            }

    fun observeAllSupportTicketsForAdmin(): Flow<List<SupportTicket>> =
        supportTicketsCollection()
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { it.toObject(SupportTicket::class.java, est) }
            }

    suspend fun adminReplySupport(ticketId: String, body: String): Result<Unit> {
        val path = "support_tickets/$ticketId"
        return try {
            val cleanBody = body.trim().take(2000)
            require(cleanBody.isNotEmpty()) { "Admin reply cannot be empty." }
            val ticketSnap = supportTicketsCollection().document(ticketId).get().await()
            val ownerId = ticketSnap.getString("userId")
                ?: throw IllegalStateException("Support ticket not found.")

            supportTicketsCollection().document(ticketId).collection("messages")
                .document(UUID.randomUUID().toString())
                .set(
                    mapOf(
                        "userId" to ownerId,
                        "senderRole" to "admin",
                        "body" to cleanBody,
                        "createdAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()

            supportTicketsCollection().document(ticketId).update(
                mapOf(
                    "status" to "answered",
                    "unreadByUser" to true,
                    "unreadByAdmin" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminMarkSupportRead(ticketId: String): Result<Unit> {
        val path = "support_tickets/$ticketId"
        return try {
            supportTicketsCollection().document(ticketId).update(
                mapOf(
                    "unreadByAdmin" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSetUserAccountStatus(targetUid: String, status: String): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            val safeStatus = if (status == "suspended") "suspended" else "active"
            userDoc(targetUid).update(
                mapOf(
                    "accountStatus" to safeStatus,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminPostAnnouncement(title: String, body: String, severity: String): Result<Unit> {
        val id = UUID.randomUUID().toString()
        val path = "announcements/$id"
        return try {
            val cleanTitle = title.trim().take(120)
            val cleanBody = body.trim().take(1000)
            require(cleanTitle.isNotEmpty() && cleanBody.isNotEmpty()) { "Title and message are required." }
            val safeSev = severity.takeIf { it in setOf("info", "warning", "critical") } ?: "info"
            announcementsCollection().document(id).set(
                mapOf(
                    "title" to cleanTitle,
                    "body" to cleanBody,
                    "severity" to safeSev,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteAnnouncement(announcementId: String): Result<Unit> {
        val path = "announcements/$announcementId"
        return try {
            announcementsCollection().document(announcementId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun readBytesFromUri(uri: Uri): Pair<String, ByteArray> {
        val name = resolveDisplayName(uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalStateException("Unable to read selected file.")
        return name to bytes
    }

    private fun resolveDisplayName(uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val value = cursor.getString(idx)
                    if (!value.isNullOrBlank()) return value
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "bot.js" } ?: "bot.js"
    }
}
