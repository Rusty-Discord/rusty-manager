package dev.dariussbezy.rusty.manager.installer.step.patching

import android.content.Context
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.InstallManager
import dev.dariussbezy.rusty.manager.domain.manager.InstalledApk
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.installer.step.Step
import dev.dariussbezy.rusty.manager.installer.step.StepGroup
import dev.dariussbezy.rusty.manager.installer.step.StepRunner
import dev.dariussbezy.rusty.manager.installer.step.download.DownloadLoaderStep
import dev.dariussbezy.rusty.manager.installer.step.download.DownloadSplitStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.koin.core.component.inject
import java.io.File
import kotlin.coroutines.coroutineContext

/**
 * Merges the Discord splits into one APK with the Rusty loader in it, signed with Rusty's key, using
 * Rusty's own patcher (`crates/patcher` in the Rusty repo), which ships in this app as a native
 * executable.
 *
 * @param workDir Where the carried libraries and the patched APK are written
 */
class PatchStep(
    private val workDir: File,
) : Step() {

    private val context: Context by inject()
    private val preferences: PreferenceManager by inject()
    private val installManager: InstallManager by inject()

    override val group = StepGroup.PATCHING
    override val nameRes = R.string.step_patch

    /** The patched APK, once this step has run. */
    val output: File = workDir.resolve("rusty.apk")

    override suspend fun run(runner: StepRunner) {
        val patcher = File(context.applicationInfo.nativeLibraryDir, PATCHER)
        if (!patcher.exists()) {
            error("This build of ${BuildConfig.MOD_NAME} Manager has no patcher. Install a release build of the manager.")
        }

        val splits = runner.steps.filterIsInstance<DownloadSplitStep>()
        val loader = runner.getCompletedStep<DownloadLoaderStep>().destination
        val abiSplit = splits.first { it.name == RustyManager.ABI_SPLIT }.destination

        val packageName = preferences.packageName.ifBlank { BuildConfig.MODDED_APP_PACKAGE_NAME }
        val args = mutableListOf(patcher.absolutePath, "--merge", "--out", output.absolutePath, "--package", packageName)
        preferences.appName.takeIf { it.isNotBlank() }?.let { args += listOf("--label", it) }
        args += listOf("--loader", loader.absolutePath)

        // An update keeps the extra libraries the installed Rusty carries, as Rusty's own updater did.
        installManager.getInstalled()
        val installed = installManager.current
        if (installed != null && InstalledApk.loaderVersion(installed) != null) {
            val carried = withContext(Dispatchers.IO) {
                InstalledApk.carriedLibraries(installed, abiSplit, workDir.resolve("carried"))
            }
            for ((name, file) in carried) {
                runner.logger.i("Keeping $name from the installed app")
                args += listOf("--lib", "$name=${file.absolutePath}")
            }
        }

        // The base goes first; the patcher reads the rest as its splits.
        args += splits.sortedBy { if (it.name == RustyManager.BASE_SPLIT) 0 else 1 }.map { it.destination.absolutePath }

        workDir.mkdirs()
        output.delete()
        runner.logger.i("Patching with Rusty's patcher (built from ${BuildConfig.PATCHER_REF})")
        runner.logger.d(args.joinToString(" "))

        val exit = runPatcher(args, runner)
        coroutineContext.ensureActive()
        if (exit != 0 || !output.exists() || output.length() == 0L) {
            error("The patcher failed with exit code $exit, see the logs")
        }
        runner.logger.i("Patched APK is ${output.length() / 1_048_576} MB")
    }

    /** Runs the patcher as its own process, so its memory isn't the app's, logging what it prints. */
    private suspend fun runPatcher(args: List<String>, runner: StepRunner): Int = coroutineScope {
        val process = withContext(Dispatchers.IO) {
            ProcessBuilder(args)
                .redirectErrorStream(true)
                .directory(workDir)
                .apply { environment()["TMPDIR"] = context.cacheDir.absolutePath }
                .start()
        }

        // Reading blocks, so it runs apart; killing the process ends it.
        val exit = async(Dispatchers.IO) {
            process.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { runner.logger.i(it) }
            }
            process.waitFor()
        }

        try {
            exit.await()
        } finally {
            // Leaving the installer cancels the step, which must not leave the patcher running.
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private companion object {
        /** Android only extracts native libraries named lib*.so, so the executable ships under this name. */
        const val PATCHER = "librustypatcher.so"
    }
}
