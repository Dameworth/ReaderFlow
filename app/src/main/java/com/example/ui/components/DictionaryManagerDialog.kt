package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.InstalledDictionary
import com.example.ui.theme.AppIcons
import com.example.ui.theme.NewsreaderFontFamily
import java.util.Locale

/**
 * Dialog allowing users to import offline StarDict dictionaries (folders or `.zip`/`.tar.gz`
 * archives), toggle or remove them, and clear cached online dictionary lookups.
 */
@Composable
fun DictionaryManagerDialog(
    dictionaries: List<InstalledDictionary>,
    cachedWordCount: Int,
    isImporting: Boolean,
    statusMessage: String?,
    onImportFolderClick: () -> Unit,
    onImportArchiveClick: () -> Unit,
    onToggleEnabled: (id: String, enabled: Boolean) -> Unit,
    onRemoveDictionary: (id: String) -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dictionary_manager_title),
                fontFamily = NewsreaderFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.dictionary_manager_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onImportFolderClick,
                        enabled = !isImporting,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dictionary_import_folder_button")
                    ) {
                        Icon(AppIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Folder", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onImportArchiveClick,
                        enabled = !isImporting,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("dictionary_import_archive_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Archive", maxLines = 1)
                    }
                }

                if (isImporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Importing StarDict dictionary…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (!statusMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                if (dictionaries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dictionary_empty_offline),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .testTag("dictionary_installed_list"),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(items = dictionaries, key = { it.id }) { dict ->
                            val sizeMb = String.format(Locale.US, "%.1f MB", dict.sizeBytes / (1024.0 * 1024.0))
                            val formatLabel = if (dict.isDictZip) "dictzip" else "dict"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = dict.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            if (dict.wordCount > 0) append("${dict.wordCount} entries · ")
                                            append("$sizeMb · $formatLabel")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = dict.enabled,
                                    onCheckedChange = { onToggleEnabled(dict.id, it) },
                                    modifier = Modifier.testTag("dictionary_toggle_${dict.id}")
                                )
                                IconButton(
                                    onClick = { onRemoveDictionary(dict.id) },
                                    modifier = Modifier.testTag("dictionary_remove_${dict.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Remove ${dict.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (cachedWordCount > 0) {
                    Spacer(Modifier.height(2.dp))
                    TextButton(
                        onClick = onClearCache,
                        modifier = Modifier.testTag("dictionary_clear_cache_button")
                    ) {
                        Text("Clear cached definitions ($cachedWordCount)")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dictionary_manager_close")
            ) {
                Text(stringResource(R.string.settings_close))
            }
        },
        modifier = Modifier.testTag("dictionary_manager_dialog")
    )
}
