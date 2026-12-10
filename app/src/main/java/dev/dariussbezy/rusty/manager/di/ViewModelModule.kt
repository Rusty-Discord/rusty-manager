package dev.dariussbezy.rusty.manager.di

import dev.dariussbezy.rusty.manager.ui.viewmodel.home.HomeViewModel
import dev.dariussbezy.rusty.manager.ui.viewmodel.installer.InstallerViewModel
import dev.dariussbezy.rusty.manager.ui.viewmodel.installer.LogViewerViewModel
import dev.dariussbezy.rusty.manager.ui.viewmodel.libraries.LibrariesViewModel
import dev.dariussbezy.rusty.manager.ui.viewmodel.settings.AdvancedSettingsViewModel
import org.koin.core.module.dsl.factoryOf
import org.koin.dsl.module

val viewModelModule = module {
    factoryOf(::InstallerViewModel)
    factoryOf(::AdvancedSettingsViewModel)
    factoryOf(::HomeViewModel)
    factoryOf(::LogViewerViewModel)
    factoryOf(::LibrariesViewModel)
}