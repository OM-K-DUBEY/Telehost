package com.example.service

import android.os.Debug
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.mozilla.javascript.Context as RhinoContext
import org.mozilla.javascript.ScriptableObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class LocalRuntimeLog(
    val timestamp: String,
    val stream: String,
    val severity: String,
    val message: String,
)

data class LocalRuntimeMetrics(
    val isRunning: Boolean = false,
    val botName: String = "",
    val uptimeSeconds: Long = 0,
    val ramMb: Double = 0.0,
    val cpuMs: Long = 0,
    val lastError: String? = null,
)

/**
 * Real embedded JavaScript runtime powered by Mozilla Rhino (pure JVM, Google Play DCL compliant).
 * Executes uploaded or user-authored .js Telegram Bot API polling scripts inside the Android Foreground Service.
 */
class LocalJsBotEngine {

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun nowStamp(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    private fun safeCpuTimeNanos(): Long =
        runCatching { Debug.threadCpuTimeNanos() }.getOrElse { System.nanoTime() }

    suspend fun executeScript(
        botName: String,
        scriptSource: String,
        onLog: (LocalRuntimeLog) -> Unit,
        onMetrics: (ramMb: Double, cpuMs: Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val ctx = RhinoContext.enter()
        ctx.optimizationLevel = -1 // Interpreted mode required on Android ART (no dynamic DEX bytecode emission)
        ctx.languageVersion = RhinoContext.VERSION_ES6
        val startCpuNs = safeCpuTimeNanos()

        try {
            val scope = ctx.initStandardObjects()
            val bridge = JsHostBridge(
                httpClient = httpClient,
                onLog = { stream, sev, msg ->
                    onLog(LocalRuntimeLog(nowStamp(), stream, sev, msg))
                },
                checkActive = {
                    if (Thread.currentThread().isInterrupted) {
                        throw InterruptedException("Local bot stopped")
                    }
                    val rt = Runtime.getRuntime()
                    val usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024.0 * 1024.0)
                    val cpuMs = ((safeCpuTimeNanos() - startCpuNs) / 1_000_000L).coerceAtLeast(0L)
                    onMetrics(usedMb, cpuMs)
                },
            )
            ScriptableObject.putProperty(scope, "telehost", RhinoContext.javaToJS(bridge, scope))

            val prelude = """
                var console = {
                    log: function() { telehost.log("stdout", "INFO", Array.prototype.slice.call(arguments).join(" ")); },
                    warn: function() { telehost.log("stderr", "WARN", Array.prototype.slice.call(arguments).join(" ")); },
                    error: function() { telehost.log("stderr", "ERROR", Array.prototype.slice.call(arguments).join(" ")); }
                };
                function sleep(ms) { telehost.sleep(ms); }
                function httpGet(url) { return String(telehost.httpGet(url)); }
                function httpPost(url, jsonBody) { return String(telehost.httpPost(url, jsonBody)); }
                function telegramApi(token, method, jsonPayload) {
                    return String(telehost.httpPost("https://api.telegram.org/bot" + token + "/" + method, jsonPayload || "{}"));
                }
            """.trimIndent()

            onLog(LocalRuntimeLog(nowStamp(), "system", "INFO", "Starting local Rhino JS engine for '$botName'"))
            ctx.evaluateString(scope, prelude, "telehost_prelude.js", 1, null)
            ctx.evaluateString(scope, scriptSource, "$botName.js", 1, null)
            currentCoroutineContext().ensureActive()
            onLog(LocalRuntimeLog(nowStamp(), "system", "INFO", "Script '$botName' exited cleanly."))
        } catch (e: CancellationException) {
            onLog(LocalRuntimeLog(nowStamp(), "system", "INFO", "Local bot '$botName' stopped."))
            throw e
        } catch (e: InterruptedException) {
            onLog(LocalRuntimeLog(nowStamp(), "system", "INFO", "Local bot '$botName' interrupted."))
        } catch (t: Throwable) {
            onLog(LocalRuntimeLog(nowStamp(), "stderr", "ERROR", "Runtime error: ${t.message ?: t.javaClass.simpleName}"))
            throw t
        } finally {
            RhinoContext.exit()
        }
    }

    class JsHostBridge(
        private val httpClient: OkHttpClient,
        private val onLog: (stream: String, severity: String, message: String) -> Unit,
        private val checkActive: () -> Unit,
    ) {
        fun log(stream: String, severity: String, message: String) {
            onLog(stream, severity, message)
            checkActive()
        }

        fun sleep(ms: Long) {
            checkActive()
            Thread.sleep(ms.coerceIn(10L, 60_000L))
            checkActive()
        }

        fun httpGet(url: String): String {
            checkActive()
            val req = Request.Builder().url(url).get().build()
            httpClient.newCall(req).execute().use { resp ->
                return resp.body?.string().orEmpty()
            }
        }

        fun httpPost(url: String, jsonBody: String): String {
            checkActive()
            val body = jsonBody.toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder().url(url).post(body).build()
            httpClient.newCall(req).execute().use { resp ->
                return resp.body?.string().orEmpty()
            }
        }
    }
}
