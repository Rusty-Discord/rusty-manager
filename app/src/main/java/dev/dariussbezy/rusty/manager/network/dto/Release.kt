package dev.dariussbezy.rusty.manager.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Release(
    @SerialName("tag_name") val tagName: String,
    @SerialName("name") val versionName: String,
    @SerialName("assets") val assets: List<Asset>,
    /** A beta: GitHub's "pre-release" flag. */
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
)

@Serializable
data class Asset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String
)
