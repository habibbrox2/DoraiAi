package com.dorai.ai.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment.Companion.CenterVertically
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.dorai.ai.formatFileSize
import com.dorai.ai.linux.LinuxDistro
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.DoraiSpacing
import com.dorai.ai.ui.DangerAlert
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.sandbox.SandboxProgressRow
import com.dorai.ai.ui.sandbox.sandboxStatusText
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.settings_sandbox_cancel
import dorai.composeapp.generated.resources.settings_sandbox_description
import dorai.composeapp.generated.resources.settings_sandbox_disk_usage
import dorai.composeapp.generated.resources.settings_sandbox_distro_alpine
import dorai.composeapp.generated.resources.settings_sandbox_distro_alpine_detail
import dorai.composeapp.generated.resources.settings_sandbox_distro_alpine_installed
import dorai.composeapp.generated.resources.settings_sandbox_distro_debian
import dorai.composeapp.generated.resources.settings_sandbox_distro_debian_detail
import dorai.composeapp.generated.resources.settings_sandbox_distro_debian_installed
import dorai.composeapp.generated.resources.settings_sandbox_distro_title
import dorai.composeapp.generated.resources.settings_sandbox_install
import dorai.composeapp.generated.resources.settings_sandbox_install_packages
import dorai.composeapp.generated.resources.settings_sandbox_migrate_action
import dorai.composeapp.generated.resources.settings_sandbox_migrate_detail
import dorai.composeapp.generated.resources.settings_sandbox_migrate_title
import dorai.composeapp.generated.resources.settings_sandbox_uninstall
import dorai.composeapp.generated.resources.settings_sandbox_uninstall_confirm
import dorai.composeapp.generated.resources.settings_sandbox_uninstall_confirm_shared
import org.jetbrains.compose.resources.stringResource

@Composable
fun SandboxSettingsCard(
    sandboxState: SandboxUiState,
    onToggleSandbox: (Boolean) -> Unit,
    onSelectDistro: (LinuxDistro) -> Unit,
    onSetupSandbox: () -> Unit,
    onCancelSandbox: () -> Unit,
    onResetSandbox: () -> Unit,
    onInstallPackages: () -> Unit,
    onMigrateHome: () -> Unit,
) {
    var showResetDialog by remember { mutableStateOf(false) }
    val statusText = sandboxStatusText(sandboxState.sandboxStatusLabel)
    SettingsCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                // The whole header row toggles the sandbox, so the switch is announced
                // with the distro name instead of a bare "Switch, on/off".
                .then(
                    if (sandboxState.sandboxReady) {
                        Modifier.toggleable(
                            value = sandboxState.isSandboxEnabled,
                            role = Role.Switch,
                            onValueChange = onToggleSandbox,
                        )
                    } else {
                        Modifier
                    },
                ),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    // Before install this names what would be installed; after, what is.
                    text = sandboxState.distro.displayName,
                    style = DoraiTypography.titleMedium,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
                if (sandboxState.sandboxReady) {
                    if (sandboxState.sandboxDiskUsageMB > 0) {
                        Text(
                            text = stringResource(Res.string.settings_sandbox_disk_usage, sandboxState.sandboxDiskUsageMB),
                            style = DoraiTypography.bodySmall,
                            color = LocalDesignColorTokens.current.textSecondary,
                        )
                    }
                } else {
                    Spacer(Modifier.height(DoraiSpacing.XS))
                    Text(
                        text = stringResource(Res.string.settings_sandbox_description),
                        style = DoraiTypography.bodySmall,
                        color = LocalDesignColorTokens.current.textSecondary,
                    )
                }
            }
            if (sandboxState.sandboxReady) {
                Switch(
                    checked = sandboxState.isSandboxEnabled,
                    onCheckedChange = null,
                )
            }
        }

        // Offered at any time: each distribution keeps its own install, so this
        // picks which one the shell integration runs in rather than replacing it.
        if (!sandboxState.isWorking) {
            DistroPicker(
                selected = sandboxState.distro,
                installed = sandboxState.installedDistros,
                onSelect = onSelectDistro,
            )
        }

        if (sandboxState.sandboxProgress != null) {
            SandboxProgressRow(sandboxState.sandboxProgress, statusText, onCancelSandbox)
        } else if (sandboxState.isWorking) {
            SandboxProgressRow(null, statusText, onCancelSandbox)
        } else if (sandboxState.hasError) {
            Spacer(Modifier.height(DoraiSpacing.SM))
            Text(
                text = statusText,
                style = DoraiTypography.bodySmall,
                color = DangerAlert,
            )
        }

        // Offered whenever the distribution being left still holds files this one
        // does not, so switching never has to mean abandoning them. It stops
        // being shown once the copy is done, because then there is nothing left.
        val migration = sandboxState.migration
        if (migration != null && sandboxState.sandboxReady && !sandboxState.isWorking) {
            Spacer(Modifier.height(DoraiSpacing.MD))
            Text(
                text = stringResource(
                    Res.string.settings_sandbox_migrate_title,
                    migration.from.displayName,
                ),
                style = DoraiTypography.bodyMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(DoraiSpacing.XS))
            Text(
                text = stringResource(
                    Res.string.settings_sandbox_migrate_detail,
                    migration.fileCount,
                    formatFileSize(migration.bytes),
                ),
                style = DoraiTypography.bodySmall,
                color = LocalDesignColorTokens.current.textSecondary,
            )
            Spacer(Modifier.height(DoraiSpacing.SM))
            // Its own button rather than a third one in the action row below:
            // that row is already two wide on a phone, and this belongs to the
            // sentence above it.
            OutlinedButton(onClick = onMigrateHome, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.settings_sandbox_migrate_action))
            }
        }

        if (!sandboxState.isWorking) {
            Spacer(Modifier.height(DoraiSpacing.MD))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM)) {
                if (!sandboxState.sandboxReady) {
                    Button(onClick = onSetupSandbox, modifier = Modifier.handCursor()) {
                        Text(stringResource(Res.string.settings_sandbox_install))
                    }
                } else {
                    if (!sandboxState.sandboxPackagesInstalled) {
                        OutlinedButton(onClick = onInstallPackages, modifier = Modifier.handCursor()) {
                            Text(stringResource(Res.string.settings_sandbox_install_packages))
                        }
                    }
                    OutlinedButton(onClick = { showResetDialog = true }, modifier = Modifier.handCursor()) {
                        Text(stringResource(Res.string.settings_sandbox_uninstall))
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(Res.string.settings_sandbox_uninstall)) },
            text = {
                // A Debian sandbox is the same install Workspace works in, so
                // uninstalling here takes Workspace's Linux with it.
                val confirm = if (sandboxState.distro == LinuxDistro.DEBIAN) {
                    Res.string.settings_sandbox_uninstall_confirm_shared
                } else {
                    Res.string.settings_sandbox_uninstall_confirm
                }
                Text(stringResource(confirm))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onResetSandbox()
                    },
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_sandbox_uninstall))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_sandbox_cancel))
                }
            },
        )
    }
}

@Composable
internal fun DistroPicker(
    selected: LinuxDistro,
    installed: Set<LinuxDistro>,
    onSelect: (LinuxDistro) -> Unit,
) {
    Spacer(Modifier.height(12.dp))
    Text(
        text = stringResource(Res.string.settings_sandbox_distro_title),
        style = DoraiTypography.labelLarge,
        color = LocalDesignColorTokens.current.textSecondary,
    )
    Column(Modifier.selectableGroup()) {
        DistroOption(
            distro = LinuxDistro.DEBIAN,
            title = stringResource(Res.string.settings_sandbox_distro_debian),
            // An install already on disk is a switch, not a download — the size
            // estimate would be the wrong thing to lead with.
            detail = if (LinuxDistro.DEBIAN in installed) {
                stringResource(Res.string.settings_sandbox_distro_debian_installed)
            } else {
                stringResource(Res.string.settings_sandbox_distro_debian_detail)
            },
            selected = selected == LinuxDistro.DEBIAN,
            onSelect = onSelect,
        )
        DistroOption(
            distro = LinuxDistro.ALPINE,
            title = stringResource(Res.string.settings_sandbox_distro_alpine),
            detail = if (LinuxDistro.ALPINE in installed) {
                stringResource(Res.string.settings_sandbox_distro_alpine_installed)
            } else {
                stringResource(Res.string.settings_sandbox_distro_alpine_detail)
            },
            selected = selected == LinuxDistro.ALPINE,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun DistroOption(
    distro: LinuxDistro,
    title: String,
    detail: String,
    selected: Boolean,
    onSelect: (LinuxDistro) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .doraiHoverSurface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
                interactionSource = remember { MutableInteractionSource() },
            )
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = { onSelect(distro) },
            )
            .handCursor()
            .padding(vertical = 4.dp),
        verticalAlignment = CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = DoraiTypography.bodyMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Text(
                text = detail,
                style = DoraiTypography.bodySmall,
                color = LocalDesignColorTokens.current.textSecondary,
            )
        }
    }
}
