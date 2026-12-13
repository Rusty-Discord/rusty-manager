package dev.dariussbezy.rusty.manager.network.service

import dev.dariussbezy.rusty.manager.network.dto.Commit
import dev.dariussbezy.rusty.manager.network.dto.Release
import io.ktor.client.request.parameter
import io.ktor.client.request.url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class RestService(
    private val httpService: HttpService
) {

    suspend fun getLatestRelease(repo: String) = withContext(Dispatchers.IO) {
        httpService.request<Release> {
            url("https://api.github.com/repos/$repo/releases/latest")
        }
    }

    /** Newest first, prereleases included. */
    suspend fun getReleases(repo: String, perPage: Int = 50) = withContext(Dispatchers.IO) {
        httpService.request<List<Release>> {
            url("https://api.github.com/repos/$repo/releases")
            parameter("per_page", perPage)
        }
    }

    suspend fun getCommits(repo: String, page: Int = 1) = withContext(Dispatchers.IO) {
        httpService.request<List<Commit>> {
            url("https://api.github.com/repos/$repo/commits")
            parameter("page", page)
        }
    }

}