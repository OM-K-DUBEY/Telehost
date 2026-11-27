package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.service.LocalJsBotEngine
import com.example.service.LocalRuntimeLog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches TELEHOST`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TELEHOST", context.getString(R.string.app_name))
    }

    @Test
    fun `developer info resources match Hackerwibes and Telegram link`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Hackerwibes", context.getString(R.string.developer_name))
        assertEquals("https://t.me/Hackerwibes", context.getString(R.string.developer_telegram_url))
        assertEquals("Contact on Telegram", context.getString(R.string.contact_on_telegram))
    }

    @Test
    fun `local js bot engine executes script and captures stdout and stderr`() = runTest {
        val engine = LocalJsBotEngine()
        val captured = mutableListOf<LocalRuntimeLog>()
        engine.executeScript(
            botName = "UnitTestBot",
            scriptSource = """
                console.log("BOOT_OK");
                console.warn("LOW_MEM_WARN");
            """.trimIndent(),
            onLog = { captured.add(it) },
            onMetrics = { _, _ -> },
        )
        assertTrue(captured.any { it.stream == "stdout" && it.message.contains("BOOT_OK") })
        assertTrue(captured.any { it.stream == "stderr" && it.severity == "WARN" && it.message.contains("LOW_MEM_WARN") })
    }
}
