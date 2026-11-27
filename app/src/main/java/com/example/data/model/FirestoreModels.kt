package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val telegramHandle: String? = null,
    val bio: String? = null,
    val purpose: String? = null,
    val planSlug: String = "free",
    val accountStatus: String = "active",
    val profileCompleted: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> {
        val raw = mapOf(
            "userId" to userId,
            "displayName" to displayName,
            "email" to email,
            "telegramHandle" to telegramHandle,
            "bio" to bio,
            "purpose" to purpose,
            "planSlug" to planSlug,
            "accountStatus" to accountStatus,
            "profileCompleted" to profileCompleted,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class BotRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val runtime: String = "javascript",
    val executionMode: String = "local_android",
    val entryFile: String = "",
    val fileName: String = "",
    val fileExtension: String = ".js",
    val fileSizeBytes: Long = 0L,
    val sha256Checksum: String = "",
    val scriptContent: String? = null,
    val dependencies: List<String> = emptyList(),
    val envVars: Map<String, String> = emptyMap(),
    val status: String = "validated",
    val autoRestart: Boolean = true,
    val monitoringPaused: Boolean = false,
    val cpuPercent: Double = 0.0,
    val ramMb: Double = 0.0,
    val uptimeSeconds: Long = 0L,
    val restartCount: Long = 0L,
    val version: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> {
        val raw = mapOf(
            "userId" to userId,
            "name" to name,
            "runtime" to runtime,
            "executionMode" to executionMode,
            "entryFile" to entryFile,
            "fileName" to fileName,
            "fileExtension" to fileExtension,
            "fileSizeBytes" to fileSizeBytes,
            "sha256Checksum" to sha256Checksum,
            "scriptContent" to scriptContent,
            "dependencies" to dependencies,
            "envVars" to envVars,
            "status" to status,
            "autoRestart" to autoRestart,
            "monitoringPaused" to monitoringPaused,
            "cpuPercent" to cpuPercent,
            "ramMb" to ramMb,
            "uptimeSeconds" to uptimeSeconds,
            "restartCount" to restartCount,
            "version" to version,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class BotLogEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val botId: String = "",
    val botName: String = "",
    val stream: String = "stdout",
    val severity: String = "INFO",
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "botId" to botId,
        "botName" to botName,
        "stream" to stream,
        "severity" to severity,
        "message" to message.take(2000),
        "createdAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val severity: String = "info",
    val unread: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "userId" to userId,
        "title" to title.take(120),
        "body" to body.take(500),
        "severity" to severity,
        "unread" to unread,
        "createdAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class SupportTicket(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val subject: String = "",
    val status: String = "open",
    val unreadByUser: Boolean = false,
    val unreadByAdmin: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SupportMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderRole: String = "user",
    val body: String = "",
    val attachmentName: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Announcement(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val severity: String = "info",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

data class HostingPlan(
    val slug: String,
    val name: String,
    val monthlyPriceCents: Int,
    val description: String,
    val maxBots: Int,
    val maxCpuPercent: Int,
    val maxRamMb: Int,
    val maxStorageMb: Int,
    val features: List<String>,
)

object PlanCatalog {
    val plans = listOf(
        HostingPlan(
            slug = "free",
            name = "Starter Free",
            monthlyPriceCents = 0,
            description = "On-device Rhino JS hosting & Firebase cloud sync for personal bots.",
            maxBots = 3,
            maxCpuPercent = 40,
            maxRamMb = 256,
            maxStorageMb = 100,
            features = listOf("Up to 3 Bots", "On-Device Rhino JS Runtime", "Firebase Real-Time Log Sync"),
        ),
        HostingPlan(
            slug = "pro",
            name = "Developer Pro",
            monthlyPriceCents = 900,
            description = "Expanded quotas, custom manifests, and priority support.",
            maxBots = 15,
            maxCpuPercent = 80,
            maxRamMb = 512,
            maxStorageMb = 1024,
            features = listOf("Up to 15 Bots", "512 MB RAM Quota", "Priority Developer Support"),
        ),
        HostingPlan(
            slug = "premium",
            name = "Scale Premium",
            monthlyPriceCents = 2400,
            description = "High-throughput bot clusters and extended telemetry retention.",
            maxBots = 50,
            maxCpuPercent = 100,
            maxRamMb = 2048,
            maxStorageMb = 5120,
            features = listOf("Up to 50 Bots", "2 GB RAM Quota", "Full Telemetry & Alerts"),
        ),
    )

    fun forSlug(slug: String): HostingPlan =
        plans.firstOrNull { it.slug == slug } ?: plans.first()
}

data class InspectedBotPackage(
    val fileName: String,
    val extension: String,
    val runtime: String,
    val entryFile: String,
    val fileSizeBytes: Long,
    val sha256Checksum: String,
    val scriptContent: String?,
    val detectedDependencies: List<String>,
    val hasDependencyManifest: Boolean,
    val warnings: List<String>,
)

object BotPackageInspector {
    private const val MAX_FILE_BYTES = 10L * 1024L * 1024L
    private const val MAX_ZIP_FILES = 200
    private const val MAX_UNCOMPRESSED_BYTES = 50L * 1024L * 1024L

    fun inspect(fileName: String, bytes: ByteArray, requestedRuntime: String?): InspectedBotPackage {
        val cleanName = fileName.substringAfterLast('/').substringAfterLast('\\').ifBlank { "bot.js" }
        val ext = "." + cleanName.substringAfterLast('.', "").lowercase()
        require(ext in setOf(".py", ".js", ".zip")) {
            "Unsupported file extension '$ext'. Allowed formats: .py, .js, .zip."
        }
        require(bytes.isNotEmpty() && bytes.size <= MAX_FILE_BYTES) {
            "File size must be between 1 byte and 10 MB."
        }

        val sha256 = MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

        val warnings = mutableListOf<String>()
        var detectedRuntime = requestedRuntime?.takeIf { it in setOf("python", "javascript") }
            ?: if (ext == ".py") "python" else "javascript"
        var entryFile = cleanName
        var scriptContent: String? = null
        val detectedDeps = mutableListOf<String>()
        var hasManifest = false

        if (ext == ".zip") {
            var count = 0
            var totalUncompressed = 0L
            var hasPy = false
            var hasJs = false
            var firstPyEntry: String? = null
            var firstJsEntry: String? = null

            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    count++
                    require(count <= MAX_ZIP_FILES) { "ZIP archive exceeds maximum entry count ($MAX_ZIP_FILES)." }
                    val name = entry.name
                    require(!name.startsWith("/") && !name.contains("..")) {
                        "Unsafe ZIP path traversal detected: $name"
                    }
                    if (!entry.isDirectory) {
                        val contentBytes = zis.readBytes()
                        totalUncompressed += contentBytes.size
                        require(totalUncompressed <= MAX_UNCOMPRESSED_BYTES) {
                            "Archive exceeds decompression bomb protection limit (50 MB)."
                        }
                        val lower = name.lowercase()
                        if (lower.endsWith("requirements.txt")) {
                            hasManifest = true
                            detectedRuntime = "python"
                            String(contentBytes, Charsets.UTF_8).lines().forEach { line ->
                                val pkg = line.trim().substringBefore('#').trim()
                                if (pkg.isNotEmpty()) detectedDeps.add(pkg)
                            }
                        } else if (lower.endsWith("package.json")) {
                            hasManifest = true
                            detectedRuntime = "javascript"
                            val jsonText = String(contentBytes, Charsets.UTF_8)
                            Regex("\"dependencies\"\\s*:\\s*\\{([^}]*)\\}").find(jsonText)?.let { m ->
                                Regex("\"([^\"]+)\"\\s*:\\s*\"([^\"]+)\"").findAll(m.groupValues[1]).forEach { dep ->
                                    detectedDeps.add("${dep.groupValues[1]}@${dep.groupValues[2]}")
                                }
                            }
                        } else if (lower.endsWith(".py")) {
                            hasPy = true
                            if (firstPyEntry == null || lower.endsWith("main.py") || lower.endsWith("bot.py")) {
                                firstPyEntry = name
                                if (contentBytes.size <= 150_000) {
                                    scriptContent = String(contentBytes, Charsets.UTF_8)
                                }
                            }
                        } else if (lower.endsWith(".js")) {
                            hasJs = true
                            if (firstJsEntry == null || lower.endsWith("index.js") || lower.endsWith("bot.js")) {
                                firstJsEntry = name
                                if (contentBytes.size <= 150_000) {
                                    scriptContent = String(contentBytes, Charsets.UTF_8)
                                }
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            if (hasJs && !hasPy) detectedRuntime = "javascript"
            else if (hasPy && !hasJs) detectedRuntime = "python"
            entryFile = if (detectedRuntime == "python") firstPyEntry ?: "main.py" else firstJsEntry ?: "index.js"
        } else {
            val text = String(bytes, Charsets.UTF_8)
            scriptContent = text.take(180_000)
            detectedRuntime = if (ext == ".py") "python" else "javascript"
            scanCodeSafety(text, warnings)
        }

        return InspectedBotPackage(
            fileName = cleanName,
            extension = ext,
            runtime = detectedRuntime,
            entryFile = entryFile.take(120),
            fileSizeBytes = bytes.size.toLong(),
            sha256Checksum = sha256,
            scriptContent = scriptContent,
            detectedDependencies = detectedDeps.distinct().take(50),
            hasDependencyManifest = hasManifest,
            warnings = warnings,
        )
    }

    private fun scanCodeSafety(source: String, warnings: MutableList<String>) {
        val patterns = listOf(
            "child_process" to "Uses child_process spawning",
            "subprocess" to "Uses Python subprocess module",
            "os.system" to "Uses os.system shell invocation",
            "eval(" to "Uses dynamic eval()",
        )
        patterns.forEach { (needle, msg) ->
            if (source.contains(needle)) warnings.add(msg)
        }
    }
}
