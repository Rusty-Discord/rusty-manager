package dev.dariussbezy.rusty.manager.domain.manager

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlin.concurrent.thread
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.installer.session.InstallService

class InstallManager(
    private val context: Context,
    private val prefs: PreferenceManager,
) {

    var current by mutableStateOf<PackageInfo?>(null)

    /** The installed Rusty loader's version, or null when [current] has none. */
    var loaderVersion by mutableStateOf<String?>(null)
        private set

    /** Whether [loaderVersion] has been read for [current]. */
    var loaderLoaded by mutableStateOf(false)
        private set

    /** Whether [current] is signed with Rusty's key, so a Rusty APK can update it in place. */
    var rustySigned by mutableStateOf(false)
        private set

    init {
        getInstalled()
    }

    fun getInstalled() {
        val packageName = prefs.packageName.ifBlank { BuildConfig.MODDED_APP_PACKAGE_NAME }
        val info = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else {
                context.packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        current = info
        rustySigned = info?.let { InstalledApk.rustySigned(it) } ?: false
        // Reading the loader means scanning a large library, which stays off the main thread.
        loaderLoaded = false
        thread(name = "InstalledLoader") {
            val version = info?.let { runCatching { InstalledApk.loaderVersion(it) }.getOrNull() }
            if (current === info) {
                loaderVersion = version
                loaderLoaded = true
            }
        }
    }

    fun uninstall() {
        current?.let {
            val callbackIntent = Intent(context, InstallService::class.java).apply {
                action = "rusty.manager.actions.ACTION_UNINSTALL"
            }

            @SuppressLint("UnspecifiedImmutableFlag")
            val contentIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.getService(context, 0, callbackIntent, PendingIntent.FLAG_MUTABLE)
            } else {
                PendingIntent.getService(context, 0, callbackIntent, 0)
            }

            context.packageManager.packageInstaller.uninstall(
                it.packageName,
                contentIntent.intentSender
            )
        }
    }
}