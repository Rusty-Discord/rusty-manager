package dev.dariussbezy.rusty.manager.domain.manager

import android.content.Context
import java.io.File

/**
 * Every path the Manager writes to.
 *
 * Patching files live in internal storage rather than an Android cache dir, which the system
 * wipes when storage runs low, even during an install.
 */
class PathManager(private val context: Context) {

    private val patchingDir = context.filesDir.resolve("patching")

    private val downloadsDir = patchingDir.resolve("downloads")

    /**
     * Discord splits, one directory per version code
     */
    val discordDownloadsDir = downloadsDir.resolve("discord")

    /**
     * Rusty loaders, one file per version
     */
    val loaderDir = downloadsDir.resolve("loader")

    /**
     * Where the patched and signed apk and the libraries carried over from the installed app are written
     */
    val patchedDir = patchingDir.resolve("patched")

    val updateApk = context.filesDir.resolve("update.apk")

    fun discordDownloads(versionCode: String) = discordDownloadsDir.resolve(versionCode)

    /**
     * Also clears the external cache dir, where earlier versions kept downloads
     */
    fun clearCache() {
        for (dir in listOfNotNull(patchingDir, updateApk, context.externalCacheDir)) dir.deleteRecursively()
    }

}
