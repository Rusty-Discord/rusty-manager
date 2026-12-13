package dev.dariussbezy.rusty.manager.ui.widgets.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.dariussbezy.rusty.manager.R
import dev.dariussbezy.rusty.manager.domain.manager.RustyRelease

/**
 * Lets the user pick which Rusty release to install: the newest (the default, which follows new
 * releases) or a given one.
 *
 * @param selectedTag The release picked now, or null for the newest
 * @param onSelect Called with the picked tag, or null for the newest
 */
@Composable
fun VersionPickerDialog(
    releases: List<RustyRelease>,
    selectedTag: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.title_choose_version)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.msg_version_patcher_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalContentColor.current.copy(alpha = 0.7f)
                )

                if (releases.isEmpty()) {
                    Text(stringResource(R.string.msg_no_releases))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 400.dp)) {
                        item {
                            VersionRow(
                                title = stringResource(R.string.version_newest, releases.first().version),
                                subtitle = null,
                                selected = selectedTag == null,
                                onClick = { onSelect(null) }
                            )
                        }
                        items(releases, key = { it.tag }) { release ->
                            VersionRow(
                                title = release.version,
                                subtitle = buildString {
                                    append(stringResource(if (release.prerelease) R.string.label_beta else R.string.label_stable))
                                    release.publishedAt?.take(10)?.let { append(" · ").append(it) }
                                },
                                selected = selectedTag == release.tag,
                                onClick = { onSelect(release.tag) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_dismiss_nevermind))
            }
        }
    )
}

@Composable
private fun VersionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalContentColor.current.copy(alpha = 0.6f)
                )
            }
        }
    }
}
