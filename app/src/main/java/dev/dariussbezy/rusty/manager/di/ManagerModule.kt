package dev.dariussbezy.rusty.manager.di

import dev.dariussbezy.rusty.manager.domain.manager.RustyManager
import dev.dariussbezy.rusty.manager.domain.manager.DownloadManager
import dev.dariussbezy.rusty.manager.domain.manager.InstallManager
import dev.dariussbezy.rusty.manager.domain.manager.PathManager
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val managerModule = module {
    singleOf(::PathManager)
    singleOf(::DownloadManager)
    singleOf(::PreferenceManager)
    singleOf(::InstallManager)
    singleOf(::RustyManager)
}