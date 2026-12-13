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
 * What a Rusty release offers Android: its loader, and the Discord build its CI checked the loader
 * against (`discord.json`, the file Rusty's own updater read).
 *
 * By default the target is the newest release of the chosen channel: stable releases, plus
 * prereleases when [PreferenceManager.betaBuilds] is on. [select] picks another release instead.
 *
 * The last target that could be read is kept, so installing still works when GitHub can't be
 * reached, from the files already downloaded.
 */
class RustyManager(
    private val context: Context,
    private val repo: RestRepository,
    private val http: HttpClient,
    private val json: Json,
    private val prefs: PreferenceManager,
) {

    private val mutex = Mutex()

    private val cache get() = context.filesDir.resolve("rusty-target.json")

    /** The target [load] read, if it has. */
    var target by mutableStateOf<RustyTarget?>(null)
        private set

    /** Why [load] last failed, if it did. */
    var problem by mutableStateOf<String?>(null)
        private set

    /** Every release with an Android loader, newest first, prereleases included. */
    private var allReleases by mutableStateOf<List<RustyRelease>>(emptyList())

    /** The releases the user can install: betas only with [PreferenceManager.betaBuilds] on. */
    val releases: List<RustyRelease>
        get() = allReleases.filter { prefs.betaBuilds || !it.prerelease }

    /** The release the user picked, or null for the newest one. */
    var selectedTag by mutableStateOf<String?>(null)
        private set

    /** The newest release of the channel, which updates are measured against. */
    val newest: RustyRelease? get() = releases.firstOrNull()

    /**
     * Reads the target: the release in [selectedTag], or the newest one.
     *
     * @param refresh Whether to ask GitHub again rather than reuse what was already read.
     */
    suspend fun load(refresh: Boolean = false): RustyTarget = mutex.withLock {
        val current = target
        val reuse = current != null && !refresh && allReleases.isNotEmpty() &&
            current.tag == (selectedTag ?: newest?.tag)
        if (reuse) return@withLock current!!

        withContext(Dispatchers.IO) {
            runCatching {
                if (refresh || allReleases.isEmpty()) allReleases = fetchReleases()
                // A pick the channel no longer offers (a beta, with betas turned off) falls back to the newest.
                val release = releases.find { it.tag == selectedTag }
                    ?: newest?.also { selectedTag = null }
                    ?: error("Rusty has no release with an Android loader")
                fetchTarget(release)
            }
                .onSuccess { if (selectedTag == null) cache.writeText(json.encodeToString(it)) }
                .recoverCatching { error ->
                    Log.w(TAG, "Can't read the Rusty release", error)
                    cached()?.takeIf { selectedTag == null || it.tag == selectedTag } ?: throw error
                }
        }
            .onSuccess {
                target = it
                problem = null
            }
            .onFailure { problem = it.message ?: it.toString() }
            .getOrThrow()
    }

    /** Makes [tag] the target, or the newest release for null. */
    suspend fun select(tag: String?): RustyTarget {
        selectedTag = tag
        return load()
    }

    /** The newest release of the channel, read again from GitHub, without changing [target]. */
    suspend fun latest(): RustyTarget = withContext(Dispatchers.IO) {
        val release = fetchReleases().firstOrNull { prefs.betaBuilds || !it.prerelease }
            ?: error("Rusty has no release with an Android loader")
        fetchTarget(release)
    }

    private fun cached(): RustyTarget? = runCatching {
        json.decodeFromString<RustyTarget>(cache.readText())
    }.getOrNull()

    private suspend fun fetchReleases(): List<RustyRelease> =
        repo.getReleases(BuildConfig.REPO).dataOrThrow
            .filter { !it.draft }
            .mapNotNull { release ->
                RustyRelease(
                    tag = release.tagName,
                    prerelease = release.prerelease,
                    publishedAt = release.publishedAt,
                    loaderUrl = release.assetOrNull(LOADER_ASSET) ?: return@mapNotNull null,
                    buildsUrl = release.assetOrNull(DISCORD_BUILDS) ?: return@mapNotNull null,
                )
            }

    private suspend fun fetchTarget(release: RustyRelease): RustyTarget {
        val response = http.get(release.buildsUrl)
        check(response.status.isSuccess()) { "Couldn't download $DISCORD_BUILDS: ${response.status}" }
        val discord = json.decodeFromString<Builds>(response.bodyAsText()).android
            ?: error("Rusty ${release.tag} names no Android Discord build")

        check(discord.url.startsWith("https://")) { "$DISCORD_BUILDS: ${discord.url} is not https" }
        for (need in listOf(BASE_SPLIT, ABI_SPLIT)) {
            check(need in discord.splits) { "Discord ${discord.versionName} has no $need split" }
        }

        return RustyTarget(
            tag = release.tag,
            loaderUrl = release.loaderUrl,
            discord = discord,
            prerelease = release.prerelease,
        )
    }

    private fun Release.assetOrNull(name: String) = assets.find { it.name == name }?.browserDownloadUrl

    companion object {
        private const val TAG = "RustyManager"

        /** The only Android loader Rusty releases. */
        const val LOADER_ASSET = "libphoenix-android-arm64.so"
        const val DISCORD_BUILDS = "discord.json"
        const val BASE_SPLIT = "base"
        const val ABI_SPLIT = "config.arm64_v8a"
    }
}

/**
 * A Rusty release that has an Android loader
 *
 * @param prerelease Whether it is a beta
 */
data class RustyRelease(
    val tag: String,
    val prerelease: Boolean,
    val publishedAt: String?,
    val loaderUrl: String,
    val buildsUrl: String,
) {
    val version get() = tag.removePrefix("v")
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
    val prerelease: Boolean = false,
) : java.io.Serializable {
    /** The loader's version, as its `phoenix-version:` marker says it. */
    val loaderVersion get() = tag.removePrefix("v")
}
