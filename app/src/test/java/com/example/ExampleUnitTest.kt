package com.example

import com.example.data.model.BotPackageInspector
import com.example.service.LocalJsBotEngine
import com.example.service.LocalRuntimeLog
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExampleUnitTest {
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

    @Test
    fun `bot package inspector extracts zip dependencies and blocks path traversal`() {
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zos ->
            zos.putNextEntry(ZipEntry("requirements.txt"))
            zos.write("telethon==1.37.0\naiohttp>=3.9".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("main.py"))
            zos.write("print('hello')".toByteArray())
            zos.closeEntry()
        }
        val inspected = BotPackageInspector.inspect("bot.zip", zipOut.toByteArray(), null)
        assertEquals("python", inspected.runtime)
        assertEquals("main.py", inspected.entryFile)
        assertTrue(inspected.hasDependencyManifest)
        assertEquals(listOf("telethon==1.37.0", "aiohttp>=3.9"), inspected.detectedDependencies)

        val evilZipOut = ByteArrayOutputStream()
        ZipOutputStream(evilZipOut).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.py"))
            zos.write("print(1)".toByteArray())
            zos.closeEntry()
        }
        assertThrows(IllegalArgumentException::class.java) {
            BotPackageInspector.inspect("evil.zip", evilZipOut.toByteArray(), null)
        }
    }
}
