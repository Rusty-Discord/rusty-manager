package dev.dariussbezy.rusty.manager.installer.step.download.base

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.DownloadManager
import dev.dariussbezy.rusty.manager.domain.manager.DownloadResult
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.installer.step.Step
import dev.dariussbezy.rusty.manager.installer.step.StepGroup
import dev.dariussbezy.rusty.manager.installer.step.StepRunner
import dev.dariussbezy.rusty.manager.installer.step.StepStatus
import dev.dariussbezy.rusty.manager.utils.mainThread
import dev.dariussbezy.rusty.manager.utils.showToast
import kotlinx.coroutines.CancellationException
import org.koin.core.component.inject
import java.io.File
import kotlin.math.roundToInt

/**
 * Specialized step used to download a file to [destination], which later steps read in place.
 *
 * A file already at [destination] that passes [verify] is reused, so an update only downloads
 * what changed.
 */
@Stable
abstract class DownloadStep : Step() {

    protected val preferenceManager: PreferenceManager by inject()

    private val downloadManager: DownloadManager by inject()
    private val context: Context by inject()

    /**
     * Where to download from, in order: later urls are tried when earlier ones fail
     */
    abstract val urls: List<String>

    /**
     * Where to download the file to
     */
    abstract val destination: File

    override val group: StepGroup = StepGroup.DL

    var cached by mutableStateOf(false)
        private set

    private suspend fun download(downloadUrl: String, runner: StepRunner): Boolean {
        val fileName = destination.name
        var lastLoggedPercentage = -1
        val logIncrement = 10

        runner.logger.i("Downloading $fileName from $downloadUrl")

        val result = downloadManager.download(downloadUrl, destination) { newProgress ->
            progress = newProgress

            if (newProgress != null) {
                val currentPercentage = (newProgress * 100f).roundToInt()
                if (currentPercentage > lastLoggedPercentage && (currentPercentage % logIncrement == 0)) {
                    lastLoggedPercentage = currentPercentage
                    runner.logger.d("$fileName download progress: $currentPercentage%")
                }
            }
        }

        return when (result) {
            is DownloadResult.Success -> true

            is DownloadResult.Error -> {
                runner.logger.e("Downloading from $downloadUrl failed: ${result.debugReason}")
                false
            }

            is DownloadResult.Cancelled -> {
                status = StepStatus.UNSUCCESSFUL
                if (destination.delete()) {
                    runner.logger.i("$fileName deleted from cache due to cancellation")
                }
                throw CancellationException("$fileName download cancelled")
            }
        }
    }

    /**
     * Throws unless the file at [destination] is complete and the expected one
     */
    open suspend fun verify() {
        if (!destination.exists())
            error("Downloaded file is missing: ${destination.absolutePath}")

        if (destination.length() <= 0)
            error("Downloaded file is empty: ${destination.absolutePath}")
    }

    override suspend fun run(runner: StepRunner) {
        val fileName = destination.name
        runner.logger.i("Checking if $fileName is cached")
        if (destination.exists()) {
            val valid = runCatching { verify() }
                .onFailure { runner.logger.i("Cached $fileName can't be used: ${it.message}") }
                .isSuccess
            if (valid) {
                runner.logger.i("$fileName is cached")
                cached = true
                return
            }
            destination.delete()
        }

        runner.logger.i("$fileName was not cached, downloading now")

        var downloaded = false
        for (url in urls) {
            if (download(url, runner)) {
                downloaded = true
                break
            }
        }

        if (!downloaded) {
            mainThread {
                context.showToast(R.string.msg_download_failed)
                runner.downloadErrored = true
            }
            throw Error("Failed to download $fileName")
        }

        try {
            runner.logger.i("Verifying downloaded file")
            verify()
            runner.logger.i("$fileName downloaded successfully")
        } catch (t: Throwable) {
            destination.delete()
            mainThread {
                context.showToast(R.string.msg_download_verify_failed)
            }
            throw t
        }
    }
}
