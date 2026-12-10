package dev.dariussbezy.rusty.manager.installer.step.installing

import android.content.Context
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.InstallMethod
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.installer.Installer
import dev.dariussbezy.rusty.manager.installer.session.SessionInstaller
import dev.dariussbezy.rusty.manager.installer.shizuku.ShizukuInstaller
import dev.dariussbezy.rusty.manager.installer.shizuku.ShizukuPermissions
import dev.dariussbezy.rusty.manager.installer.step.Step
import dev.dariussbezy.rusty.manager.installer.step.StepGroup
import dev.dariussbezy.rusty.manager.installer.step.StepRunner
import dev.dariussbezy.rusty.manager.utils.isMiui
import dev.dariussbezy.rusty.manager.utils.showToast
import org.koin.core.component.inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Installs the patched APK with the users desired [Installer]
 *
 * @see SessionInstaller
 * @see ShizukuInstaller
 *
 * @param apk The patched APK
 */
class InstallStep(
    private val apk: File
): Step() {

    private val preferences: PreferenceManager by inject()
    private val context: Context by inject()

    override val group = StepGroup.INSTALLING
    override val nameRes = R.string.step_installing

    override suspend fun run(runner: StepRunner) {
        runner.logger.i("Installing ${apk.name}")
        if (!apk.exists()) throw Error("Missing the APK from the patching step; failure likely")

        val installMethod = if (preferences.installMethod == InstallMethod.SHIZUKU && !ShizukuPermissions.waitShizukuPermissions()) {
            // Temporarily use DEFAULT if SHIZUKU permissions are not granted
            withContext(Dispatchers.Main) {
                context.applicationContext.showToast(R.string.msg_shizuku_denied)
            }
            InstallMethod.DEFAULT
        } else {
            preferences.installMethod
        }

        val installer: Installer = when (installMethod) {
            InstallMethod.DEFAULT -> SessionInstaller(context)
            InstallMethod.SHIZUKU -> ShizukuInstaller(context)
        }

        installer.installApks(silent = !isMiui, apk)
    }

}