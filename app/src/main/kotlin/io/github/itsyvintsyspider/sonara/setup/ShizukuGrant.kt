package io.github.itsyvintsyspider.sonara.setup

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import io.github.itsyvintsyspider.sonara.BuildConfig
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuState { NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, DENIED, READY }

object ShizukuGrant {
    private const val REQUEST_CODE = 1

    fun state(context: Context): ShizukuState = when {
        runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> runCatching {
            when {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> ShizukuState.READY
                Shizuku.shouldShowRequestPermissionRationale() -> ShizukuState.DENIED
                else -> ShizukuState.NEEDS_PERMISSION
            }
        }.getOrDefault(ShizukuState.NOT_RUNNING)
        isInstalled(context) -> ShizukuState.NOT_RUNNING
        else -> ShizukuState.NOT_INSTALLED
    }

    /** Asks for Shizuku access if needed, then grants DUMP. Returns null on success, else a message. */
    suspend fun grant(context: Context): String? {
        when (state(context)) {
            ShizukuState.NOT_INSTALLED -> return "Shizuku is not installed."
            ShizukuState.NOT_RUNNING -> return "Shizuku is not running."
            ShizukuState.DENIED -> return "Access was denied. Allow Sonara in the Shizuku app."
            ShizukuState.NEEDS_PERMISSION ->
                if (!requestPermission()) return "Access was denied. Allow Sonara in the Shizuku app."
            ShizukuState.READY -> Unit
        }
        return try {
            withTimeoutOrNull(15_000) { runGrant(context) } ?: "Shizuku did not respond."
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            "Shizuku failed: ${e.message}"
        }.ifEmpty { null }
    }

    private fun isInstalled(context: Context) = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
    }.isSuccess

    private suspend fun requestPermission(): Boolean = suspendCancellableCoroutine { continuation ->
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                Shizuku.removeRequestPermissionResultListener(this)
                if (continuation.isActive) continuation.resume(grantResult == PackageManager.PERMISSION_GRANTED)
            }
        }
        continuation.invokeOnCancellation { Shizuku.removeRequestPermissionResultListener(listener) }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.requestPermission(REQUEST_CODE)
    }

    private suspend fun runGrant(context: Context): String {
        val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, GrantService::class.java.name))
            .daemon(false)
            .processNameSuffix("grant")
            .version(BuildConfig.VERSION_CODE)
        var connection: ServiceConnection? = null
        try {
            val binder = suspendCancellableCoroutine { continuation ->
                val created = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName?, service: IBinder) {
                        if (continuation.isActive) continuation.resume(service)
                    }

                    override fun onServiceDisconnected(name: ComponentName?) = Unit
                }
                connection = created
                Shizuku.bindUserService(args, created)
            }
            return withContext(Dispatchers.IO) { IGrantService.Stub.asInterface(binder).grantDump() }
        } finally {
            connection?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
        }
    }
}
