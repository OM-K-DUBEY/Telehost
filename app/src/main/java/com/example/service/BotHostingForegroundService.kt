package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.TelehostApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
class LocalHostingStateHolder {
    private val _metrics = MutableStateFlow(LocalRuntimeMetrics())
    val metrics: StateFlow<LocalRuntimeMetrics> = _metrics.asStateFlow()

    private val _logs = MutableStateFlow<List<LocalRuntimeLog>>(emptyList())
    val logs: StateFlow<List<LocalRuntimeLog>> = _logs.asStateFlow()

    fun updateMetrics(transform: (LocalRuntimeMetrics) -> LocalRuntimeMetrics) {
        _metrics.update(transform)
    }

    fun appendLog(entry: LocalRuntimeLog) {
        _logs.update { current -> (current + entry).takeLast(300) }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }
}

class BotHostingForegroundService : Service() {

    private val jsEngine: LocalJsBotEngine by lazy {
        (application as TelehostApplication).container.localJsBotEngine
    }
    private val stateHolder: LocalHostingStateHolder by lazy {
        (application as TelehostApplication).container.localHostingStateHolder
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var runnerJob: Job? = null
    private var uptimeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopLocalBot()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START -> {
                val botName = intent.getStringExtra(EXTRA_BOT_NAME) ?: "LocalBot"
                val script = intent.getStringExtra(EXTRA_SCRIPT) ?: DEFAULT_HEARTBEAT_JS
                startForeground(NOTIFICATION_ID, buildNotification(botName, "Running locally on device"))
                startLocalBot(botName, script)
                return START_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun startLocalBot(botName: String, script: String) {
        runnerJob?.cancel()
        uptimeJob?.cancel()
        acquireWakeLock()

        val startTime = System.currentTimeMillis()
        stateHolder.updateMetrics {
            LocalRuntimeMetrics(isRunning = true, botName = botName, uptimeSeconds = 0, lastError = null)
        }

        uptimeJob = serviceScope.launch {
            while (isActive) {
                val sec = (System.currentTimeMillis() - startTime) / 1000L
                stateHolder.updateMetrics { it.copy(uptimeSeconds = sec) }
                updateNotification(botName, "Uptime: ${sec}s • Rhino JS Active")
                delay(2000)
            }
        }

        runnerJob = serviceScope.launch {
            try {
                jsEngine.executeScript(
                    botName = botName,
                    scriptSource = script,
                    onLog = { log -> stateHolder.appendLog(log) },
                    onMetrics = { ramMb, cpuMs ->
                        stateHolder.updateMetrics { it.copy(ramMb = ramMb, cpuMs = cpuMs) }
                    },
                )
            } catch (t: Throwable) {
                stateHolder.updateMetrics { it.copy(lastError = t.message ?: "Execution failed") }
            } finally {
                uptimeJob?.cancel()
                releaseWakeLock()
                stateHolder.updateMetrics { it.copy(isRunning = false) }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun stopLocalBot() {
        runnerJob?.cancel()
        uptimeJob?.cancel()
        releaseWakeLock()
        stateHolder.updateMetrics { it.copy(isRunning = false) }
    }

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "telehost:local_bot_hosting").apply {
                acquire(60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.fgs_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.fgs_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(botName: String, subtitle: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, BotHostingForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("TELEHOST • $botName")
            .setContentText(subtitle)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Stop Hosting", stopIntent)
            .build()
    }

    private fun updateNotification(botName: String, subtitle: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.notify(NOTIFICATION_ID, buildNotification(botName, subtitle))
    }

    override fun onDestroy() {
        stopLocalBot()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "telehost_hosting_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_START = "com.example.action.START_LOCAL_HOSTING"
        const val ACTION_STOP = "com.example.action.STOP_LOCAL_HOSTING"
        const val EXTRA_BOT_NAME = "extra_bot_name"
        const val EXTRA_SCRIPT = "extra_script"

        val DEFAULT_HEARTBEAT_JS = """
            console.log("TELEHOST Local JS Sandbox initialized.");
            for (var i = 1; i <= 30; i++) {
                console.log("Heartbeat tick #" + i + " — local runtime healthy");
                sleep(3000);
            }
        """.trimIndent()

        fun start(context: Context, botName: String, script: String) {
            val intent = Intent(context, BotHostingForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_BOT_NAME, botName)
                putExtra(EXTRA_SCRIPT, script)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BotHostingForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
