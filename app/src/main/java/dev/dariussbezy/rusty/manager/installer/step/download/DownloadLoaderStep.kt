package dev.dariussbezy.rusty.manager.installer.step.download

import androidx.compose.runtime.Stable
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.InstalledApk
import dev.dariussbezy.rusty.manager.installer.step.StepRunner
import dev.dariussbezy.rusty.manager.installer.util.Logger
import dev.dariussbezy.rusty.manager.domain.manager.RustyTarget
import dev.dariussbezy.rusty.manager.installer.step.download.base.DownloadStep
import java.io.File

/**
 * Downloads the Rusty loader from the release the target was read from, or uses the custom loader
 * set in the developer settings
 *
 * https://github.com/dariussbezy/Rusty/releases
 */
@Stable
class DownloadLoaderStep(
    private val target: RustyTarget,
    dir: File,
) : DownloadStep() {

    override val nameRes = R.string.step_dl_mod

    override val urls = listOf(target.loaderUrl)

    /** The loader set in the developer settings, read in place instead of the release's. */
    private val customLoader: File? = preferenceManager.customLoader.trim().takeIf { it.isNotEmpty() }?.let(::File)

    override val destination: File = customLoader ?: dir.resolve("libphoenix-${target.loaderVersion}.so")

    override suspend fun verify() {
        super.verify()
        val head = ByteArray(4)
        destination.inputStream().use { it.read(head) }
        check(head.contentEquals(byteArrayOf(0x7f, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))) {
            "The downloaded loader is not a native library"
        }
        val version = InstalledApk.loaderVersion(destination)
        checkNotNull(version) { "The downloaded loader has no Rusty version marker" }
        if (version != target.loaderVersion) {
            logger?.w("Loader version $version differs from release ${target.tag}")
        }
    }

    /** Set by [run], for [verify]'s warnings. */
    private var logger: Logger? = null

    override suspend fun run(runner: StepRunner) {
        logger = runner.logger
        val custom = customLoader ?: return super.run(runner)

        // Never downloaded over or deleted, unlike a cached download that fails to verify.
        runner.logger.i("Using the custom loader at ${custom.absolutePath}")
        check(custom.isFile) { "The custom loader ${custom.absolutePath} is not a readable file" }
        verify()
    }
}
