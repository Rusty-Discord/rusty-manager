package dev.dariussbezy.rusty.manager.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import dev.dariussbezy.rusty.manager.BuildConfig
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.PreferenceManager
import dev.dariussbezy.rusty.manager.ui.components.SegmentedButton
import dev.dariussbezy.rusty.manager.ui.screen.installer.InstallerScreen
import dev.dariussbezy.rusty.manager.ui.screen.settings.SettingsScreen
import dev.dariussbezy.rusty.manager.ui.viewmodel.home.HomeViewModel
import dev.dariussbezy.rusty.manager.ui.widgets.AppIcon
import dev.dariussbezy.rusty.manager.ui.widgets.dialog.BatteryOptimizationDialog
import dev.dariussbezy.rusty.manager.ui.widgets.dialog.StoragePermissionsDialog
import dev.dariussbezy.rusty.manager.ui.widgets.home.CommitList
import dev.dariussbezy.rusty.manager.ui.widgets.home.VersionPickerDialog
import dev.dariussbezy.rusty.manager.ui.widgets.updater.UpdateDialog
import dev.dariussbezy.rusty.manager.utils.DiscordVersion
import dev.dariussbezy.rusty.manager.utils.navigate
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.getScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import org.koin.androidx.compose.get

class HomeScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val prefs: PreferenceManager = get()
        val viewModel: HomeViewModel = getScreenModel()

        val installManager = viewModel.installManager
        val installed = installManager.current
        val target = viewModel.rustyManager.target
        @Suppress("DEPRECATION")
        val installedDiscord = installed?.versionCode?.let { DiscordVersion.fromVersionCode(it.toString()) }
        val targetDiscord = target?.discord?.version
        // Installing a Discord older than the installed one is a downgrade, which Android refuses.
        @Suppress("DEPRECATION")
        val downgrade = installed != null && target != null && target.discord.versionCode < installed.versionCode

        // == Dialogs == //

        StoragePermissionsDialog()
        BatteryOptimizationDialog()

        if (
            viewModel.showUpdateDialog &&
            viewModel.release != null &&
            !BuildConfig.DEBUG
        ) {
            var progress by remember { mutableStateOf<Float?>(null) }

            UpdateDialog(
                release = viewModel.release!!,
                isUpdating = viewModel.isUpdating,
                progress = progress,
                onDismiss = { viewModel.showUpdateDialog = false },
                onConfirm = {
                    viewModel.downloadAndInstallUpdate { newProgress -> progress = newProgress }
                }
            )
        }

        if (viewModel.showVersionPicker) {
            VersionPickerDialog(
                releases = viewModel.rustyManager.releases,
                selectedTag = viewModel.rustyManager.selectedTag,
                onSelect = viewModel::selectVersion,
                onDismiss = { viewModel.showVersionPicker = false }
            )
        }

        // == Screen == //

        Scaffold(
            topBar = { TitleBar() },
        ) { pv ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .padding(pv)
                    .padding(16.dp)
                    .fillMaxWidth()
            ) {
                AppIcon(modifier = Modifier.size(60.dp))

                Text(
                    text = BuildConfig.MOD_NAME,
                    style = MaterialTheme.typography.titleLarge
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val secondary = LocalContentColor.current.copy(alpha = 0.5f)

                    AnimatedVisibility(visible = installed != null) {
                        Text(
                            text = stringResource(
                                R.string.version_current,
                                installManager.loaderVersion ?: stringResource(
                                    if (installManager.loaderLoaded) R.string.msg_not_rusty else R.string.msg_loading
                                ),
                                installedDiscord?.toString() ?: installed?.versionName.orEmpty()
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = secondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    AnimatedVisibility(visible = target != null) {
                        val loader = target?.loaderVersion.orEmpty()
                        Text(
                            text = stringResource(
                                if (viewModel.rustyManager.selectedTag != null) R.string.version_selected else R.string.version_target,
                                if (target?.prerelease == true) stringResource(R.string.version_beta_suffix, loader) else loader,
                                targetDiscord?.toString() ?: target?.discord?.versionName.orEmpty()
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = secondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    AnimatedVisibility(visible = viewModel.rustyManager.releases.isNotEmpty()) {
                        TextButton(onClick = { viewModel.showVersionPicker = true }) {
                            Text(stringResource(R.string.action_choose_version))
                        }
                    }

                    val warning = when {
                        installed != null && !installManager.rustySigned -> stringResource(R.string.msg_other_signer)
                        else -> viewModel.rustyManager.problem
                    }
                    AnimatedVisibility(visible = warning != null) {
                        Text(
                            text = warning.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = {
                        navigator.navigate(InstallerScreen(target!!))
                    },
                    enabled = target != null &&
                        (installed == null || installManager.loaderLoaded) &&
                        (prefs.allowDowngrade || !downgrade),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val label = when {
                        target == null && viewModel.rustyManager.problem != null -> R.string.msg_release_unavailable
                        target == null -> R.string.msg_loading
                        installed == null -> R.string.action_install
                        downgrade -> if (prefs.allowDowngrade) R.string.msg_downgrade else R.string.msg_downgrade_disallowed
                        viewModel.updateAvailable -> R.string.action_update
                        else -> R.string.action_reinstall
                    }

                    Text(
                        text = stringResource(label),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier
                            .basicMarquee()
                            .fillMaxWidth()
                    )
                }

                AnimatedVisibility(visible = viewModel.installManager.current != null) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.clip(RoundedCornerShape(16.dp))
                    ) {
                        SegmentedButton(
                            icon = Icons.Filled.OpenInNew,
                            text = stringResource(R.string.action_launch),
                            onClick = { viewModel.launchMod() }
                        )
                        SegmentedButton(
                            icon = Icons.Filled.Info,
                            text = stringResource(R.string.action_info),
                            onClick = { viewModel.launchModInfo() }
                        )
                        SegmentedButton(
                            icon = Icons.Filled.Delete,
                            text = stringResource(R.string.action_uninstall),
                            onClick = { viewModel.uninstallMod() }
                        )
                    }
                }

                ElevatedCard(
                    modifier = Modifier
                        .fillMaxSize()
                ) {
                    CommitList(
                        commits = viewModel.commits.collectAsLazyPagingItems()
                    )
                }
            }
        }
    }

    @Composable
    @OptIn(ExperimentalMaterial3Api::class)
    private fun TitleBar() {
        TopAppBar(
            title = { Text(stringResource(R.string.title_home)) },
            actions = { Actions() }
        )
    }

    @Composable
    private fun Actions() {
        val navigator = LocalNavigator.currentOrThrow

        IconButton(onClick = { navigator.navigate(SettingsScreen()) }) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.action_open_about)
            )
        }
    }

}