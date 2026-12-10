package dev.dariussbezy.rusty.manager.installer.step

import android.content.res.Resources
import android.os.Build
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.domain.manager.PathManager
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.domain.manager.RustyTarget
import dev.dariussbezy.rusty.manager.installer.step.download.DownloadLoaderStep
import dev.dariussbezy.rusty.manager.installer.step.download.DownloadSplitStep
import dev.dariussbezy.rusty.manager.installer.step.installing.InstallStep
import dev.dariussbezy.rusty.manager.installer.step.patching.PatchStep
import dev.dariussbezy.rusty.manager.installer.util.LogEntry
import dev.dariussbezy.rusty.manager.installer.util.Logger
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.delay
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.Locale

/**
 * Runs all installation steps in order
 *
 * Credit to rushii (github.com/rushiiMachine)
 *
 * @param target The Rusty release to install, with the Discord build it was checked against
 */
@Stable
class StepRunner(
    private val target: RustyTarget
): KoinComponent {

    private val preferenceManager: PreferenceManager by inject()
    private val paths: PathManager by inject()
    private val debugInfo = """
            ${BuildConfig.MOD_NAME} Manager v${BuildConfig.VERSION_NAME}
            Built from commit ${BuildConfig.GIT_COMMIT} on ${BuildConfig.GIT_BRANCH} ${if (BuildConfig.GIT_LOCAL_CHANGES || BuildConfig.GIT_LOCAL_COMMITS) "(Changes Present)" else ""}
            
            Running Android ${Build.VERSION.RELEASE}, API level ${Build.VERSION.SDK_INT}
            Supported ABIs: ${Build.SUPPORTED_ABIS.joinToString()}
            Device: ${Build.MANUFACTURER} - ${Build.MODEL} (${Build.DEVICE})
            ${if(Build.VERSION.SDK_INT > Build.VERSION_CODES.S) "SOC: ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}\n" else "\n\n"} 
            Patcher built from ${BuildConfig.PATCHER_REF}
            Installing ${BuildConfig.MOD_NAME} ${target.loaderVersion} on Discord ${target.discord.versionName} (${target.discord.versionCode})
            
            
        """.trimIndent()

    /**
     * Logger associated with this runner
     */
    val logger = Logger("StepRunner").also { logger ->
        debugInfo.split("\n").forEach {
            logger.logs += LogEntry(it, LogEntry.Level.INFO) // Add debug information to logs but don't print to logcat
        }
    }

    private val discordDir = paths.discordDownloads(target.discord.versionCode.toString())

    private val patchedDir = paths.patchedDir.also { it.deleteRecursively() }

    var currentStep by mutableStateOf<Step?>(null)
        private set

    /**
     * Whether or not the patching/installation process has completed.
     * Note that this does not mean all steps were finished successfully
     */
    var completed by mutableStateOf<Boolean>(false)
        private set

    /**
     * Whether or not a download step failed, this is only for errors related to network conditions and not cancellations
     */
    var downloadErrored by mutableStateOf<Boolean>(false)

    /**
     * List of steps to go through for this install
     *
     * ORDER MATTERS
     */
    val steps: ImmutableList<Step> = buildList {
        // Downloading
        for (split in wantedSplits(target)) add(DownloadSplitStep(target.discord, split, discordDir))
        add(DownloadLoaderStep(target, paths.loaderDir))

        // Patching
        val patch = PatchStep(patchedDir)
        add(patch)

        // Installing
        add(InstallStep(patch.output))
    }.toImmutableList()

    /**
     * Get a step that has already been successfully executed.
     * This is used to retrieve previously executed dependency steps from a later step.
     */
    inline fun <reified T : Step> getCompletedStep(): T {
        val step = steps.asSequence()
            .filterIsInstance<T>()
            .filter { it.status == StepStatus.SUCCESSFUL }
            .firstOrNull()

        if (step == null) {
            throw IllegalArgumentException("No completed step ${T::class.simpleName} exists in container")
        }

        return step
    }

    /**
     * Run all the [steps] in order
     */
    suspend fun runAll(): Throwable? {
        for ((index, step) in steps.withIndex()) {
            if (completed) return null // Failsafe in case runner is incorrectly marked as not completed too early

            currentStep = step
            val error = step.runCatching(this)
            if (error != null) {
                logger.e("Failed on ${step::class.simpleName}", error)

                completed = true
                return error
            }

            // Add delay for human psychology and
            // better group visibility in UI (the active group can change way too fast)
            val groupEnds = steps.getOrNull(index + 1)?.group != step.group
            if (groupEnds && !preferenceManager.isDeveloper) {
                val groupMs = steps.filter { it.group == step.group }.sumOf { it.durationMs }
                if (groupMs < 1000) delay(1000L - groupMs)
            }
        }

        completed = true
        return null
    }

    private companion object {
        /**
         * The splits this phone needs, as Rusty's own updater picked them: the base, the ABI split, the
         * nearest density, and the phone's language plus English, as far as the build has them.
         */
        fun wantedSplits(target: RustyTarget): List<String> {
            val splits = target.discord.splits
            val names = mutableListOf(RustyManager.BASE_SPLIT, RustyManager.ABI_SPLIT)

            val dpi = Resources.getSystem().displayMetrics.densityDpi
            DownloadSplitStep.DENSITIES
                .filterKeys { "config.$it" in splits }
                .minWithOrNull(compareBy<Map.Entry<String, Int>> { kotlin.math.abs(it.value - dpi) }.thenByDescending { it.value })
                ?.let { names += "config.${it.key}" }

            val language = Locale.getDefault().language.ifEmpty { "en" }
            // Android names some language splits by their legacy codes.
            val legacy = when (language) {
                "he" -> "iw"
                "id" -> "in"
                "yi" -> "ji"
                else -> language
            }
            for (code in listOf(language, legacy, "en")) {
                val name = "config.$code"
                if (name in splits && name !in names) names += name
            }
            return names
        }
    }
}
