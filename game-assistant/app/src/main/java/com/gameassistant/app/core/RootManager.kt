package com.gameassistant.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.DataOutputStream
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class RootResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String
) {
    val isSuccess: Boolean get() = exitCode == 0
}

object RootManager {
    @Volatile
    private var cachedRootStatus: Boolean? = null

    fun isRootCached(): Boolean = cachedRootStatus == true

    suspend fun checkRoot(forceRefresh: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        if (!forceRefresh && cachedRootStatus != null) {
            return@withContext cachedRootStatus!!
        }
        val res = exec("id")
        val rooted = res.isSuccess && res.stdout.contains("uid=0")
        cachedRootStatus = rooted
        rooted
    }

    suspend fun exec(vararg commands: String, timeoutSec: Long = 8): RootResult =
        withContext(Dispatchers.IO) {
            var process: Process? = null
            try {
                process = ProcessBuilder("su").start()
                DataOutputStream(process.outputStream).use { os ->
                    for (cmd in commands) {
                        os.writeBytes(cmd)
                        os.writeBytes("\n")
                    }
                    os.writeBytes("exit\n")
                    os.flush()
                }

                val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
                if (!finished) {
                    process.destroyForcibly()
                    return@withContext RootResult(-1, "", "Command timed out")
                }

                val stdout = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText() }
                val stderr = BufferedReader(InputStreamReader(process.errorStream)).use { it.readText() }
                RootResult(process.exitValue(), stdout.trim(), stderr.trim())
            } catch (e: Exception) {
                RootResult(-1, "", e.message ?: "su not available")
            } finally {
                runCatching { process?.destroy() }
            }
        }

    suspend fun writeSysfs(path: String, value: String): Boolean {
        val escaped = value.replace("'", "'\\''")
        val res = exec("if [ -w '$path' ] || [ -e '$path' ]; then echo '$escaped' > '$path'; fi")
        return res.isSuccess
    }
}
