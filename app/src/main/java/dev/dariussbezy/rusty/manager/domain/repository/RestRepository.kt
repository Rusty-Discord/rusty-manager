package dev.dariussbezy.rusty.manager.domain.repository

import dev.dariussbezy.rusty.manager.network.service.RestService

class RestRepository(
    private val service: RestService
) {

    suspend fun getLatestRelease(repo: String) = service.getLatestRelease(repo)

    suspend fun getReleases(repo: String) = service.getReleases(repo)

    suspend fun getCommits(repo: String, page: Int = 1) = service.getCommits(repo, page)

}