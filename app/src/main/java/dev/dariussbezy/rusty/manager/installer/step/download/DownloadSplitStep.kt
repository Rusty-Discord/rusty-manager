package dev.dariussbezy.rusty.manager.installer.step.download

import androidx.compose.runtime.Stable
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.AndroidBuild
import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.installer.step.download.base.DownloadStep
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Downloads one split of the Discord build Rusty checked, and checks it against that build's SHA-256
 *
 * @param name The split's name in `discord.json`, such as `base` or `config.arm64_v8a`
 * @param dir Where this build's splits are kept
 */
@Stable
class DownloadSplitStep(
    private val build: AndroidBuild,
    val name: String,
    dir: File,
) : DownloadStep() {

    private val split = build.splits.getValue(name)

    override val nameRes = when {
        name == RustyManager.BASE_SPLIT -> R.string.step_dl_base
        name == RustyManager.ABI_SPLIT -> R.string.step_dl_lib
        name.removePrefix("config.") in DENSITIES -> R.string.step_dl_res
        else -> R.string.step_dl_lang
    }

    override val urls = buildList {
        add(build.url + name)
        // The same file from the other trackers, in case the one Rusty names is down. The hash
        // check makes any of them safe.
        val path = build.url.substringAfter("/tracker/download/", "")
        if (path.isNotEmpty()) {
            for (mirror in MIRRORS) {
                val url = "$mirror/tracker/download/$path$name"
                if (url != build.url + name) add(url)
            }
        }
    }

    override val destination: File = dir.resolve("$name.apk")

    override suspend fun verify() {
        super.verify()
        check(destination.length() == split.size) {
            "$name is ${destination.length()} bytes, Rusty checked ${split.size}"
        }
        val hash = withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256")
            destination.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
        check(hash.equals(split.sha256, ignoreCase = true)) {
            "$name differs from the build Rusty checked"
        }
    }

    companion object {
        /** Android's density buckets, by split name, and their dpi. */
        val DENSITIES = mapOf(
            "ldpi" to 120, "mdpi" to 160, "tvdpi" to 213, "hdpi" to 240,
            "xhdpi" to 320, "xxhdpi" to 480, "xxxhdpi" to 640,
        )

        private val MIRRORS = listOf("https://tracker.vendetta.rocks", "https://proxy.vd.ushie.dev")
    }
}
