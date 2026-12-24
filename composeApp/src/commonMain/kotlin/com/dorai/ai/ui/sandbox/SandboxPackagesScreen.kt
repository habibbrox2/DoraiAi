package com.dorai.ai.ui.sandbox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.linux.PackageEntry
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.components.DoraiSearchField
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.DesignTokens
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.action_retry
import dorai.composeapp.generated.resources.sandbox_files_dialog_cancel
import dorai.composeapp.generated.resources.sandbox_packages_action_clear_search
import dorai.composeapp.generated.resources.sandbox_packages_action_install
import dorai.composeapp.generated.resources.sandbox_packages_action_uninstall
import dorai.composeapp.generated.resources.sandbox_packages_action_upgrade
import dorai.composeapp.generated.resources.sandbox_packages_badge_base
import dorai.composeapp.generated.resources.sandbox_packages_empty_installed
import dorai.composeapp.generated.resources.sandbox_packages_empty_results
import dorai.composeapp.generated.resources.sandbox_packages_exit_code
import dorai.composeapp.generated.resources.sandbox_packages_search_hint
import dorai.composeapp.generated.resources.sandbox_packages_uninstall_confirm
import dorai.composeapp.generated.resources.sandbox_packages_uninstall_message
import dorai.composeapp.generated.resources.sandbox_packages_uninstall_title
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

// A fixed slot prevents the row reflowing when the action label toggles between
// Install and Uninstall during a mutation. Both dimensions are sized for the label
// at the default font scale, so they are scaled by fontScale at use time — otherwise
// "Uninstall" is clipped on both axes at the largest accessibility font size.
private val ActionSlotWidth = 96.dp
private val ActionSlotHeight = 36.dp

@Composable
fun SandboxPackagesContent(
    modifier: Modifier = Modifier,
    viewModel: SandboxPackagesViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(Unit) {
        viewModel.start()
        onPauseOrDispose { }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        val text = when {
            msg.arg != null -> getString(msg.resource, msg.arg)

            msg.exitCode != null -> getString(
                msg.resource,
                getString(Res.string.sandbox_packages_exit_code, msg.exitCode),
            )

            else -> getString(msg.resource)
        }
        snackbarHostState.showSnackbar(text)
        viewModel.consumeSnackbar()
    }

    Box(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            DoraiSearchField(
                query = state.searchQuery,
                onQueryChange = viewModel::updateSearchQuery,
                placeholder = stringResource(Res.string.sandbox_packages_search_hint),
                clearContentDescription = stringResource(Res.string.sandbox_packages_action_clear_search),
            )
            UpgradeRow(
                upgrading = state.upgrading,
                onUpgrade = viewModel::upgradePackages,
            )
            val isSearching = state.searchQuery.isNotBlank()
            state.error?.let { errorRes ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(errorRes),
                        color = LocalDesignColorTokens.current.error,
                        style = DoraiTypography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = viewModel::retry, modifier = Modifier.handCursor()) {
                        Text(stringResource(Res.string.action_retry))
                    }
                }
            }
            PackagesList(
                entries = if (isSearching) state.searchResults else state.installed,
                installedNames = state.installedNames,
                mutating = state.mutating,
                protectedPackages = state.protectedPackages,
                isLoading = if (isSearching) state.searching else state.loadingInstalled,
                isSearching = isSearching,
                hasError = state.error != null,
                onInstall = { viewModel.install(it) },
                onUninstall = { viewModel.requestUninstall(it) },
            )
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) { Snackbar(snackbarData = it) }
    }

    state.pendingUninstall?.let { pkg ->
        UninstallConfirmDialog(
            name = pkg.name,
            onConfirm = viewModel::confirmUninstall,
            onDismiss = viewModel::cancelUninstall,
        )
    }
}

@Composable
private fun UpgradeRow(
    upgrading: Boolean,
    onUpgrade: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onUpgrade,
            enabled = !upgrading,
            modifier = Modifier.handCursor(),
        ) {
            if (upgrading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(stringResource(Res.string.sandbox_packages_action_upgrade))
        }
    }
}

@Composable
private fun PackagesList(
    entries: ImmutableList<PackageEntry>,
    installedNames: ImmutableSet<String>,
    mutating: ImmutableSet<String>,
    protectedPackages: ImmutableSet<String>,
    isLoading: Boolean,
    isSearching: Boolean,
    hasError: Boolean,
    onInstall: (PackageEntry) -> Unit,
    onUninstall: (PackageEntry) -> Unit,
) {
    if (isLoading && entries.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (entries.isEmpty()) {
        // A failed load/search is reported by the error banner, not as "none found".
        if (hasError) return
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            val emptyRes = if (isSearching) {
                Res.string.sandbox_packages_empty_results
            } else {
                Res.string.sandbox_packages_empty_installed
            }
            Text(
                text = stringResource(emptyRes),
                color = LocalDesignColorTokens.current.textSecondary,
                style = DoraiTypography.bodyMedium,
            )
        }
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (isLoading) {
            // Keep previous rows visible while a new query/refresh loads, with an
            // explicit progress bar so stale results are never mistaken for current.
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            items(entries, key = { "${it.name}@${it.version}" }) { entry ->
                PackageRow(
                    entry = entry,
                    installed = entry.name in installedNames,
                    mutating = entry.name in mutating,
                    protected = entry.name in protectedPackages,
                    onInstall = onInstall,
                    onUninstall = onUninstall,
                )
            }
        }
    }
}

@Composable
private fun PackageRow(
    entry: PackageEntry,
    installed: Boolean,
    mutating: Boolean,
    protected: Boolean,
    onInstall: (PackageEntry) -> Unit,
    onUninstall: (PackageEntry) -> Unit,
) {
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(DoraiShapes.card)
            .border(BorderStroke(1.dp, LocalDesignColorTokens.current.borderSubtle), DoraiShapes.card),
        colors = ListItemDefaults.colors(
            containerColor = LocalDesignColorTokens.current.surfaceElevated,
            headlineColor = LocalDesignColorTokens.current.textPrimary,
            supportingColor = LocalDesignColorTokens.current.textSecondary,
            leadingIconColor = LocalDesignColorTokens.current.textSecondary,
            trailingIconColor = LocalDesignColorTokens.current.textSecondary,
        ),
        headlineContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (entry.version.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = entry.version,
                        style = DoraiTypography.bodySmall,
                        color = LocalDesignColorTokens.current.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        supportingContent = entry.description?.takeIf { it.isNotEmpty() }?.let {
            {
                Text(
                    text = it,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        leadingContent = {
            Icon(
                imageVector = Icons.Filled.Inventory2,
                contentDescription = null,
                tint = if (installed) LocalDesignColorTokens.current.primary else LocalDesignColorTokens.current.textSecondary,
            )
        },
        trailingContent = {
            val fontScale = LocalDensity.current.fontScale
            Box(
                modifier = Modifier.defaultMinSize(
                    minWidth = ActionSlotWidth * fontScale,
                    minHeight = 48.dp,
                ),
                contentAlignment = Alignment.Center,
            ) {
                if (mutating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else if (installed) {
                    if (!protected) {
                        TextButton(onClick = { onUninstall(entry) }, modifier = Modifier.handCursor()) {
                            Text(stringResource(Res.string.sandbox_packages_action_uninstall))
                        }
                    } else {
                        Text(
                            text = stringResource(Res.string.sandbox_packages_badge_base),
                            style = DoraiTypography.bodySmall,
                            color = LocalDesignColorTokens.current.textSecondary,
                        )
                    }
                } else {
                    TextButton(onClick = { onInstall(entry) }, modifier = Modifier.handCursor()) {
                        Text(stringResource(Res.string.sandbox_packages_action_install))
                    }
                }
            }
        },
    )
}

@Composable
private fun UninstallConfirmDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sandbox_packages_uninstall_title, name)) },
        text = { Text(stringResource(Res.string.sandbox_packages_uninstall_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_packages_uninstall_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_dialog_cancel))
            }
        },
    )
}
