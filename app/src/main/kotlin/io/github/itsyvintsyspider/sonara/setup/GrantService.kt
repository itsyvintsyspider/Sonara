package io.github.itsyvintsyspider.sonara.setup

import io.github.itsyvintsyspider.sonara.BuildConfig
import kotlin.system.exitProcess

/** Runs inside Shizuku's shell process. It can do exactly one thing: grant DUMP to Sonara. */
class GrantService : IGrantService.Stub() {
    override fun destroy() = exitProcess(0)

    override fun grantDump(): String {
        val process = ProcessBuilder(
            "pm", "grant", BuildConfig.APPLICATION_ID, "android.permission.DUMP",
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
        val code = process.waitFor()
        return if (code == 0) "" else output.lineSequence().firstOrNull().orEmpty().ifEmpty { "pm exited with $code" }
    }
}
