package dev.dariussbezy.rusty.manager.updatechecker.worker

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.domain.manager.InstallManager
import dev.dariussbezy.rusty.manager.domain.manager.InstalledApk
import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.domain.manager.isNewerLoader
import dev.dariussbezy.rusty.manager.domain.repository.RestRepository
import dev.dariussbezy.rusty.manager.network.utils.dataOrNull
import dev.dariussbezy.rusty.manager.updatechecker.reciever.UpdateBroadcastReceiver
import dev.dariussbezy.rusty.manager.utils.Intents
import dev.dariussbezy.rusty.manager.utils.isNewerVersion
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Checks GitHub for a newer Rusty for the installed app (betas too, with beta builds on), and a newer Rusty Manager, and notifies
 * about each. Android needs the user to confirm an install, so a tap opens the manager.
 */
class UpdateWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params), KoinComponent {

    private val rustyManager: RustyManager by inject()
    private val installManager: InstallManager by inject()
    private val repo: RestRepository by inject()

    override suspend fun doWork(): Result {
        val manager = repo.getLatestRelease(BuildConfig.MANAGER_REPO).dataOrNull
        if (manager != null && isNewerVersion(manager.tagName, BuildConfig.VERSION_NAME)) {
            notify(Intents.Kinds.MANAGER, manager.tagName.removePrefix("v"))
        }

        installManager.getInstalled()
        val installed = installManager.current ?: return Result.success()
        val target = runCatching { rustyManager.latest() }.getOrNull()
            ?: return Result.retry()
        val loader = runCatching { InstalledApk.loaderVersion(installed) }.getOrNull()
            ?: return Result.success() // Not a Rusty install: nothing to update

        @Suppress("DEPRECATION")
        val newer = isNewerLoader(target.loaderVersion, loader) || target.discord.versionCode > installed.versionCode
        if (newer) notify(Intents.Kinds.RUSTY, target.loaderVersion)

        return Result.success()
    }

    private fun notify(kind: String, version: String) {
        context.sendBroadcast(
            Intent(context, UpdateBroadcastReceiver::class.java).apply {
                putExtra(Intents.Extras.KIND, kind)
                putExtra(Intents.Extras.VERSION, version)
            }
        )
    }

}
