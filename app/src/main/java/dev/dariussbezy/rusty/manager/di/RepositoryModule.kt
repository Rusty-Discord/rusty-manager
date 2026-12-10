package dev.dariussbezy.rusty.manager.di

import dev.dariussbezy.rusty.manager.domain.repository.RestRepository
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module

val repositoryModule = module {
    singleOf(::RestRepository)
}