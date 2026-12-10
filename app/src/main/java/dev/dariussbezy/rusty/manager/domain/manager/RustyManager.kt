package dev.dariussbezy.rusty.manager.domain.manager

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.domain.repository.RestRepository
import dev.dariussbezy.rusty.manager.network.dto.Release
import dev.dariussbezy.rusty.manager.network.utils.dataOrThrow
import dev.dariussbezy.rusty.manager.utils.DiscordVersion
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * What the latest Rusty release offers Android: its loader, and the Discord build its CI checked
 * the loader against (`discord.json`, the file Rusty's own updater read).
 *
 * The last target that could be read is kept, so installing still works when GitHub can't be
 * reached, from the files already downloaded.
 */
class RustyManager(
    private val context: Context,
    private val repo: RestRepository,
    private val http: HttpClient,
    private val json: Json,
) {

    private val mutex = Mutex()

    private val cache get() = context.filesDir.resolve("rusty-target.json")

    /** The target [load] read, if it has. */
    var target by mutableStateOf<RustyTarget?>(null)
        private set

    /** Why [load] last failed, if it did. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** @param refresh Whether to ask GitHub again rather than reuse the target already read. */
    suspend fun load(refresh: Boolean = false): RustyTarget = mutex.withLock {
        target?.takeUnless { refresh } ?: withContext(Dispatchers.IO) {
            runCatching { fetch() }
                .onSuccess { cache.writeText(json.encodeToString(it)) }
                .recoverCatching { error ->
                    Log.w(TAG, "Can't read the latest Rusty release", error)
                    cached() ?: throw error
                }
        }
            .onSuccess {
                target = it
                problem = null
            }
            .onFailure { problem = it.message ?: it.toString() }
            .getOrThrow()
    }

    private fun cached(): RustyTarget? = runCatching {
        json.decodeFromString<RustyTarget>(cache.readText())
    }.getOrNull()

    private suspend fun fetch(): RustyTarget {
        val release = repo.getLatestRelease(BuildConfig.REPO).dataOrThrow
        val loader = release.asset(LOADER_ASSET)
        val builds = release.asset(DISCORD_BUILDS)

        val response = http.get(builds)
        check(response.status.isSuccess()) { "Couldn't download $DISCORD_BUILDS: ${response.status}" }
        val discord = json.decodeFromString<Builds>(response.bodyAsText()).android
            ?: error("Rusty ${release.tagName} names no Android Discord build")

        check(discord.url.startsWith("https://")) { "$DISCORD_BUILDS: ${discord.url} is not https" }
        for (need in listOf(BASE_SPLIT, ABI_SPLIT)) {
            check(need in discord.splits) { "Discord ${discord.versionName} has no $need split" }
        }

        return RustyTarget(
            tag = release.tagName,
            loaderUrl = loader,
            discord = discord,
        )
    }

    private fun Release.asset(name: String) = assets.find { it.name == name }?.browserDownloadUrl
        ?: error("Rusty $tagName has no $name")

    companion object {
        private const val TAG = "RustyManager"

        /** The only Android loader Rusty releases. */
        const val LOADER_ASSET = "libphoenix-android-arm64.so"
        const val DISCORD_BUILDS = "discord.json"
        const val BASE_SPLIT = "base"
        const val ABI_SPLIT = "config.arm64_v8a"
    }
}

/** `discord.json`: the Android build Rusty's CI checked, beside desktop builds. */
@Serializable
private data class Builds(val android: AndroidBuild? = null)

/**
 * The Discord build a Rusty release was checked against
 *
 * @param url Where the splits are, each at `url + name`
 */
@Serializable
data class AndroidBuild(
    val versionCode: Int,
    val versionName: String,
    val url: String,
    val splits: Map<String, Split>,
) : java.io.Serializable {
    val version get() = DiscordVersion.fromVersionCode(versionCode.toString())
}

@Serializable
data class Split(val sha256: String, val size: Long) : java.io.Serializable

/**
 * @param tag The release's tag, `v` followed by the loader's version
 * @param loaderUrl Where the release's Android loader is
 */
@Serializable
data class RustyTarget(
    val tag: String,
    val loaderUrl: String,
    val discord: AndroidBuild,
) : java.io.Serializable {
    /** The loader's version, as its `phoenix-version:` marker says it. */
    val loaderVersion get() = tag.removePrefix("v")
}
