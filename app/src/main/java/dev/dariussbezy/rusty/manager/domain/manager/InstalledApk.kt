package dev.dariussbezy.rusty.manager.domain.manager

import android.content.pm.PackageInfo
import android.os.Build
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * What the installed app's APK files say about the Rusty in them. Other apps' APKs are readable,
 * so this needs no permission.
 */
object InstalledApk {

    /** SHA-256 of Rusty's signing certificate, `crates/patcher/keys/phoenix.der` in the Rusty repo. */
    private const val RUSTY_CERT_SHA256 = "c282529083ca227da1329df37cf1525fac9e9733945161034605c20b883f8d9f"

    /** The loader's name in the APK (`patcher::LOADER`). */
    const val LOADER = "libplm.so"

    /** The plugin bundle the patcher writes next to the loader (`phoenix_sigs::PLUGIN_BUNDLE`). */
    private const val PLUGIN_BUNDLE = "libplm.plugins.so"

    /** The Frida gadget's files (`patcher::frida::FILES`), which an update leaves out. */
    private val FRIDA = setOf("libfrg.so", "libfrg.config.so", "libfrg.js.so")

    const val LIB_DIR = "lib/arm64-v8a/"

    private const val MARKER = "phoenix-version:"

    /** The installed APK files: the base, then any splits. */
    fun files(info: PackageInfo): List<File> {
        val app = info.applicationInfo ?: return emptyList()
        return (listOf(app.sourceDir) + app.splitSourceDirs.orEmpty()).map(::File)
    }

    /**
     * The installed loader's version, from its `phoenix-version:<version>;` marker, or null when the
     * app has no Rusty loader.
     */
    fun loaderVersion(info: PackageInfo): String? = files(info).firstNotNullOfOrNull { file ->
        runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry(LIB_DIR + LOADER) ?: return@use null
                zip.getInputStream(entry).use(::findMarker)
            }
        }.getOrNull()
    }

    /** Whether the app is signed with Rusty's key, so a Rusty APK can update it in place. */
    fun rustySigned(info: PackageInfo): Boolean {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return false
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return false

        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.any { signature ->
            digest.digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } == RUSTY_CERT_SHA256
        }
    }

    /**
     * Copies the native libraries the installed Rusty carries beside the loader that [abiSplit] lacks,
     * like ShadowHook's probe, into [dir], as Rusty's own Discord updater kept them. The loader and the
     * plugin bundle are made anew, and the Frida gadget stays behind.
     *
     * @return Each library's name and the file it was copied to
     */
    fun carriedLibraries(info: PackageInfo, abiSplit: File, dir: File): List<Pair<String, File>> {
        val shipped = ZipFile(abiSplit).use { zip -> zip.entries().asSequence().map { it.name }.toSet() }
        val carried = mutableListOf<Pair<String, File>>()
        dir.mkdirs()

        for (file in files(info)) {
            ZipFile(file).use { zip ->
                for (entry in zip.entries()) {
                    val name = entry.name.removePrefix(LIB_DIR)
                    if (name == entry.name || name.contains('/') || entry.isDirectory) continue
                    if (name == LOADER || name == PLUGIN_BUNDLE || name in FRIDA || entry.name in shipped) continue
                    if (carried.any { it.first == name }) continue

                    val out = dir.resolve(name)
                    zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
                    carried += name to out
                }
            }
        }
        return carried
    }

    /** The version in a loader file's `phoenix-version:` marker. */
    fun loaderVersion(file: File): String? = file.inputStream().use(::findMarker)

    /** Finds `phoenix-version:<version>;` in [input] without holding the whole library in memory. */
    private fun findMarker(input: InputStream): String? {
        val marker = MARKER.toByteArray()
        val buffer = ByteArray(1 shl 16)
        // Bytes kept from the previous read, so a marker split across reads is still found.
        var carry = ByteArray(0)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) return null
            val chunk = carry + buffer.copyOf(read)
            val at = indexOf(chunk, marker)
            if (at >= 0) {
                val version = StringBuilder()
                var i = at + marker.size
                // Versions are short; read on past this chunk if the marker ends it.
                var bytes = chunk
                while (version.length < 128) {
                    if (i >= bytes.size) {
                        val more = input.read(buffer)
                        if (more < 0) return null
                        bytes = buffer.copyOf(more)
                        i = 0
                    }
                    val c = bytes[i++].toInt().toChar()
                    if (c == ';') return version.toString().takeIf { it.isNotEmpty() }
                    version.append(c)
                }
                return null
            }
            carry = chunk.copyOfRange(maxOf(0, chunk.size - marker.size), chunk.size)
        }
    }

    private fun indexOf(haystack: ByteArray, needle: ByteArray): Int {
        outer@ for (i in 0..haystack.size - needle.size) {
            for (j in needle.indices) if (haystack[i + j] != needle[j]) continue@outer
            return i
        }
        return -1
    }
}

/**
 * Compares Rusty loader versions, `<yyyy.mm.dd.hhmm>-<commit>` with an optional `-pre.<run>`.
 *
 * @return Whether [target] is one to install over [installed]: newer, or the same build time but
 * another commit. A newer installed build, such as a development one, is kept.
 */
fun isNewerLoader(target: String, installed: String?): Boolean {
    if (installed == null) return true
    if (target == installed) return false
    val time = { version: String -> version.substringBefore('-').split('.').map { it.toLongOrNull() ?: 0L } }
    val a = time(target)
    val b = time(installed)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0L }
        val y = b.getOrElse(i) { 0L }
        if (x != y) return x > y
    }
    return true
}
