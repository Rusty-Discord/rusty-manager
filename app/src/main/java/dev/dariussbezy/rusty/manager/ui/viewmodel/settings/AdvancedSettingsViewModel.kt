package dev.dariussbezy.rusty.manager.ui.viewmodel.settings

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import cafe.adriel.voyager.core.model.ScreenModel
import cafe.adriel.voyager.core.model.screenModelScope
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.InstallMethod
import dev.dariussbezy.rusty.manager.domain.manager.PathManager
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.domain.manager.UpdateCheckerDuration
import dev.dariussbezy.rusty.manager.installer.shizuku.ShizukuPermissions
import dev.dariussbezy.rusty.manager.updatechecker.worker.UpdateWorker
import dev.dariussbezy.rusty.manager.utils.showToast
import kotlinx.coroutines.launch

class AdvancedSettingsViewModel(
    private val context: Context,
    private val prefs: PreferenceManager,
    private val paths: PathManager,
    private val rustyManager: RustyManager,
) : ScreenModel {

    /** Switches between stable releases only and stable plus beta releases, then reads the newest again. */
    fun setBetaBuilds(enabled: Boolean) {
        prefs.betaBuilds = enabled
        screenModelScope.launch {
            // A failure is kept in RustyManager.problem for the home screen to show.
            runCatching { rustyManager.load() }
        }
    }

    fun clearCache() {
        paths.clearCache()
        context.showToast(R.string.msg_cleared_cache)
    }

    fun updateCheckerDuration(updateCheckerDuration: UpdateCheckerDuration) {
        val wm = WorkManager.getInstance(context)
        when (updateCheckerDuration) {
            UpdateCheckerDuration.DISABLED -> wm.cancelUniqueWork("dev.dariussbezy.rusty.manager.UPDATE_CHECK")
            else -> wm.enqueueUniquePeriodicWork(
                "dev.dariussbezy.rusty.manager.UPDATE_CHECK",
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<UpdateWorker>(
                    updateCheckerDuration.time,
                    updateCheckerDuration.unit
                ).build()
            )
        }
    }

    fun setInstallMethod(method: InstallMethod) {
        when (method) {
            InstallMethod.SHIZUKU -> screenModelScope.launch {
                if (ShizukuPermissions.waitShizukuPermissions()) {
                    prefs.installMethod = InstallMethod.SHIZUKU
                } else {
                    context.showToast(R.string.msg_shizuku_denied)
                }
            }

            else -> prefs.installMethod = method
        }
    }

}