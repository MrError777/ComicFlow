package com.example.comicflow.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.comicflow.core.model.BundleAnalysisProposal

@Composable
fun BundleProposalDialog(
    proposal: BundleAnalysisProposal,
    copyDefault: Boolean,
    onUpdateProposal: (BundleAnalysisProposal) -> Unit,
    onDismiss: () -> Unit,
    onConfirmImport: (copyOuterArchive: Boolean) -> Unit
) {
    var copyOuter by remember(proposal.archiveUri) { mutableStateOf(copyDefault) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("ZIP Bundle Detected", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${proposal.chapters.size} chapters • ${proposal.totalPages} indexed pages • ${formatBytesHuman(proposal.totalCompressedSizeBytes)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = proposal.proposedSeriesTitle,
                    onValueChange = { onUpdateProposal(proposal.copy(proposedSeriesTitle = it)) },
                    label = { Text("Series Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Copy bundle to app storage", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (copyOuter) "Self-contained copy" else "Reference via SAF without permanent extraction",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = copyOuter, onCheckedChange = { copyOuter = it })
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(proposal.chapters, key = { _, item -> item.id }) { idx, node ->
                        Surface(
                            tonalElevation = 1.dp,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = node.included,
                                    onCheckedChange = { checked ->
                                        val updated = proposal.chapters.toMutableList()
                                        updated[idx] = node.copy(included = checked)
                                        onUpdateProposal(proposal.copy(chapters = updated))
                                    }
                                )
                                Icon(
                                    imageVector = if (node.isNestedArchive) Icons.Default.Archive else Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = node.proposedTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${node.proposedVolume} • ${if (node.isNestedArchive) "Nested ${node.nestedArchiveFormat?.extension?.uppercase()}" else "${node.imageCount} pages"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (idx > 0) {
                                            val updated = proposal.chapters.toMutableList()
                                            val moved = updated.removeAt(idx)
                                            updated.add(idx - 1, moved)
                                            onUpdateProposal(proposal.copy(chapters = updated))
                                        }
                                    },
                                    enabled = idx > 0
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move chapter up")
                                }
                                IconButton(
                                    onClick = {
                                        if (idx < proposal.chapters.lastIndex) {
                                            val updated = proposal.chapters.toMutableList()
                                            val moved = updated.removeAt(idx)
                                            updated.add(idx + 1, moved)
                                            onUpdateProposal(proposal.copy(chapters = updated))
                                        }
                                    },
                                    enabled = idx < proposal.chapters.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move chapter down")
                                }
                            }
                        }
                    }
                    if (proposal.unclassifiedFiles.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Unclassified files kept visible (${proposal.unclassifiedFiles.size}): ${proposal.unclassifiedFiles.take(3).joinToString()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmImport(copyOuter) },
                enabled = proposal.chapters.any { it.included },
                modifier = Modifier.testTag("confirm_bundle_import_button")
            ) {
                Text("Import (${proposal.chapters.count { it.included }})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
