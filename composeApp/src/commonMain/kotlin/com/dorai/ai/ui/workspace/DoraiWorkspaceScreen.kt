package com.dorai.ai.ui.workspace

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.PlatformBackHandler
import com.dorai.ai.theme.engine.doraiEdgeStyle
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.DoraiSpacing
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.adaptive.DoraiAdaptiveDefaults
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.components.v2.DoraiPillTabs
import com.dorai.ai.ui.components.v2.DoraiStatusBadge
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.settings.SettingsConfirmationDialog
import com.dorai.ai.workspace.WorkspaceAgents
import com.dorai.ai.workspace.WorkspaceTerminalSession
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.home_cancel_sandbox
import dorai.composeapp.generated.resources.workspace_agents_section_subtitle
import dorai.composeapp.generated.resources.workspace_agents_section_title
import dorai.composeapp.generated.resources.workspace_back_content_description
import dorai.composeapp.generated.resources.workspace_changes_count
import dorai.composeapp.generated.resources.workspace_editor_empty
import dorai.composeapp.generated.resources.workspace_files_toggle
import dorai.composeapp.generated.resources.workspace_git_unavailable
import dorai.composeapp.generated.resources.workspace_last_updated
import dorai.composeapp.generated.resources.workspace_new_project
import dorai.composeapp.generated.resources.workspace_open_with
import dorai.composeapp.generated.resources.workspace_project_more_options
import dorai.composeapp.generated.resources.workspace_projects_cancel_rename
import dorai.composeapp.generated.resources.workspace_projects_delete_confirm
import dorai.composeapp.generated.resources.workspace_projects_delete_confirm_btn
import dorai.composeapp.generated.resources.workspace_projects_delete_title
import dorai.composeapp.generated.resources.workspace_projects_empty
import dorai.composeapp.generated.resources.workspace_projects_new_placeholder
import dorai.composeapp.generated.resources.workspace_projects_rename_confirm
import dorai.composeapp.generated.resources.workspace_projects_rename_confirm_btn
import dorai.composeapp.generated.resources.workspace_projects_rename_title
import dorai.composeapp.generated.resources.workspace_ready_desc
import dorai.composeapp.generated.resources.workspace_ready_title
import dorai.composeapp.generated.resources.workspace_sandbox_install_action
import dorai.composeapp.generated.resources.workspace_sandbox_not_installed_title
import dorai.composeapp.generated.resources.workspace_sandbox_not_ready_badge
import dorai.composeapp.generated.resources.workspace_sandbox_ready_badge
import dorai.composeapp.generated.resources.workspace_session_close_content_description
import dorai.composeapp.generated.resources.workspace_session_new_content_description
import dorai.composeapp.generated.resources.workspace_session_shell
import dorai.composeapp.generated.resources.workspace_setup_agents_description
import dorai.composeapp.generated.resources.workspace_setup_agents_title
import dorai.composeapp.generated.resources.workspace_setup_desc
import dorai.composeapp.generated.resources.workspace_setup_failed_desc
import dorai.composeapp.generated.resources.workspace_setup_failed_title
import dorai.composeapp.generated.resources.workspace_setup_install
import dorai.composeapp.generated.resources.workspace_setup_retry
import dorai.composeapp.generated.resources.workspace_setup_step_1
import dorai.composeapp.generated.resources.workspace_setup_step_2
import dorai.composeapp.generated.resources.workspace_setup_step_3
import dorai.composeapp.generated.resources.workspace_step_base_packages
import dorai.composeapp.generated.resources.workspace_step_configure
import dorai.composeapp.generated.resources.workspace_step_download
import dorai.composeapp.generated.resources.workspace_step_extract
import dorai.composeapp.generated.resources.workspace_step_install_agent
import dorai.composeapp.generated.resources.workspace_tab_editor
import dorai.composeapp.generated.resources.workspace_tab_git
import dorai.composeapp.generated.resources.workspace_tab_terminal
import dorai.composeapp.generated.resources.workspace_terminal_unavailable
import dorai.composeapp.generated.resources.workspace_v2_setup_title
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

enum class WorkspaceProjectTab {
    Editor,
    Terminal,
    Git,
}

data class WorkspaceProjectItem(
    val name: String,
    val path: String,
    /** Null when the branch is unknown (project not opened yet / not a repo). */
    val branch: String? = null,
    /** Null when no host-side modification time is available. */
    val lastUpdatedText: String? = null,
    /** Null when the change count is unknown (project not opened yet). */
    val changesCount: Int? = null,
)

/**
 * UI v2 Workspace screen:
 * - Setup state (first-run 3 steps).
 * - Project List / Ready state.
 * - Active Project:
 *   - The file explorer (worktree files list) is shown by default whenever a project opens.
 *   - Compact: file explorer opens as a left slide-in pane (open by default); tabs switch below.
 *   - Medium/Expanded/Large: persistent left file panel (230dp) + center tabs.
 * - All project data shown is real (guest filesystem / git status); unknown values are omitted,
 *   never faked.
 */
@Composable
fun DoraiWorkspaceScreen(
    isSetupCompleted: Boolean,
    activeProject: WorkspaceProjectItem?,
    projects: List<WorkspaceProjectItem>,
    isSandboxReady: Boolean,
    onStartSandbox: () -> Unit,
    onCompleteSetup: () -> Unit,
    onOpenProject: (WorkspaceProjectItem) -> Unit,
    onCloseProject: () -> Unit,
    modifier: Modifier = Modifier,
    terminalContent: (@Composable () -> Unit)? = null,
    editorContent: (@Composable () -> Unit)? = null,
    gitContent: (@Composable () -> Unit)? = null,
    /** Slot rendering the real guest file tree. [openFile] must be called with a file path so the center pane switches to the Editor tab. */
    fileExplorerContent: (@Composable (openFile: (String) -> Unit) -> Unit)? = null,
    onCreateProject: ((String) -> Unit)? = null,
    /** Delete a project by name. */
    onDeleteProject: ((String) -> Unit)? = null,
    /** Rename a project from oldName to newName. */
    onRenameProject: ((String, String) -> Unit)? = null,
    /** The guest Debian's installed coding agents (ids); drives "Open with" and the agents card. Empty hides agent UI. */
    installedAgentIds: Set<String> = emptySet(),
    /** Preference for what a fresh project opens with; null is a plain shell. */
    launchAgentId: String? = null,
    onLaunchAgentSelected: (String?) -> Unit = {},
    /** Installs a missing agent into the guest (deb system must be ready). */
    onInstallAgent: (String) -> Unit = {},
    /** Sessions in the current project, for the session tab strip. */
    sessions: ImmutableList<WorkspaceTerminalSession> = persistentListOf(),
    /** Currently active session id. */
    activeSessionId: String? = null,
    /** Called when a session tab is selected. */
    onSessionSelected: (String) -> Unit = {},
    /** Called when a session tab close button is clicked. */
    onCloseSession: (String) -> Unit = {},
    /** Called when the Git tab is opened, so cached status can be re-read. */
    onGitTabOpened: (() -> Unit)? = null,
    /** Starts another session in the current project. */
    onNewSession: () -> Unit = {},
    /** Embeds the real Linux Sandbox management surface (install/switch/uninstall) — the same card that used to live in Settings → Sandbox. */
    sandboxSlot: (@Composable () -> Unit)? = null,
    isInstalling: Boolean = false,
    installProgress: Float? = null,
    installingStep: com.dorai.ai.workspace.WorkspaceStep? = null,
    selectedAgents: Set<String> = emptySet(),
    onToggleAgent: (String) -> Unit = {},
    setupError: String? = null,
    onCancelSetup: (() -> Unit)? = null,
) {
    val colors = LocalDoraiColors.current
    var showProjectDeleteConfirm by remember { mutableStateOf(false) }
    var projectToDelete by remember { mutableStateOf<WorkspaceProjectItem?>(null) }
    var showProjectRenameConfirm by remember { mutableStateOf(false) }
    var projectToRename by remember { mutableStateOf<WorkspaceProjectItem?>(null) }
    var newProjectName by remember { mutableStateOf("") }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        if (!isSetupCompleted) {
            WorkspaceSetupView(
                onCompleteSetup = onCompleteSetup,
                isInstalling = isInstalling,
                installProgress = installProgress,
                installingStep = installingStep,
                selectedAgents = selectedAgents,
                onToggleAgent = onToggleAgent,
                setupError = setupError,
                onCancelSetup = onCancelSetup,
            )
        } else if (activeProject == null) {
            WorkspaceProjectsView(
                projects = projects,
                isSandboxReady = isSandboxReady,
                onOpenProject = onOpenProject,
                onStartSandbox = onStartSandbox,
                onCreateProject = onCreateProject,
                installedAgentIds = installedAgentIds,
                launchAgentId = launchAgentId,
                onLaunchAgentSelected = onLaunchAgentSelected,
                onInstallAgent = onInstallAgent,
                sandboxSlot = sandboxSlot,
                onRequestRenameProject = { proj ->
                    projectToRename = proj
                    newProjectName = proj.name
                    showProjectRenameConfirm = true
                },
                onRequestDeleteProject = { proj ->
                    projectToDelete = proj
                    showProjectDeleteConfirm = true
                },
            )
        } else {
            ActiveProjectView(
                project = activeProject,
                isSandboxReady = isSandboxReady,
                onCloseProject = onCloseProject,
                onStartSandbox = onStartSandbox,
                terminalContent = terminalContent,
                editorContent = editorContent,
                gitContent = gitContent,
                fileExplorerContent = fileExplorerContent,
                sessions = sessions,
                activeSessionId = activeSessionId,
                onSessionSelected = onSessionSelected,
                onCloseSession = onCloseSession,
                onNewSession = onNewSession,
                onGitTabOpened = onGitTabOpened,
            )
        }
    }

    // Delete confirmation dialog
    if (showProjectDeleteConfirm && projectToDelete != null) {
        SettingsConfirmationDialog(
            title = stringResource(Res.string.workspace_projects_delete_title),
            message = stringResource(Res.string.workspace_projects_delete_confirm, projectToDelete!!.name),
            confirmLabel = stringResource(Res.string.workspace_projects_delete_confirm_btn),
            onConfirm = {
                showProjectDeleteConfirm = false
                projectToDelete?.let { onDeleteProject?.invoke(it.name) }
                projectToDelete = null
            },
            onDismiss = {
                showProjectDeleteConfirm = false
                projectToDelete = null
            },
        )
    }

    // Rename confirmation dialog
    if (showProjectRenameConfirm && projectToRename != null) {
        AlertDialog(
            onDismissRequest = {
                showProjectRenameConfirm = false
                projectToRename = null
                newProjectName = ""
            },
            title = { Text(stringResource(Res.string.workspace_projects_rename_title)) },
            text = {
                Column {
                    Text(stringResource(Res.string.workspace_projects_rename_confirm, projectToRename!!.name))
                    Spacer(modifier = Modifier.height(8.dp))
                    TextField(
                        value = newProjectName,
                        onValueChange = { newProjectName = it },
                        label = { Text(stringResource(Res.string.workspace_projects_new_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = newProjectName.trim()
                        projectToRename?.let { oldName ->
                            if (newName.isNotEmpty() && newName != oldName.name) {
                                onRenameProject?.invoke(oldName.name, newName)
                            }
                        }
                        showProjectRenameConfirm = false
                        projectToRename = null
                        newProjectName = ""
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                ) {
                    Text(stringResource(Res.string.workspace_projects_rename_confirm_btn))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showProjectRenameConfirm = false
                        projectToRename = null
                        newProjectName = ""
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                ) {
                    Text(stringResource(Res.string.workspace_projects_cancel_rename))
                }
            },
        )
    }
}

@Composable
private fun WorkspaceSetupView(
    onCompleteSetup: () -> Unit,
    isInstalling: Boolean = false,
    installProgress: Float? = null,
    installingStep: com.dorai.ai.workspace.WorkspaceStep? = null,
    selectedAgents: Set<String> = emptySet(),
    onToggleAgent: (String) -> Unit = {},
    setupError: String? = null,
    onCancelSetup: (() -> Unit)? = null,
) {
    val colors = LocalDoraiColors.current
    val shape = RoundedCornerShape(16.dp)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(DoraiSpacing.LG),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 560.dp)
                .clip(shape)
                .background(colors.surface)
                .border(1.dp, colors.line, shape)
                .verticalScroll(rememberScrollState())
                .padding(DoraiSpacing.LG),
            verticalArrangement = Arrangement.spacedBy(DoraiSpacing.MD),
        ) {
            Text(
                text = stringResource(Res.string.workspace_v2_setup_title),
                color = colors.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(Res.string.workspace_setup_desc),
                color = colors.muted,
                fontSize = 14.sp,
            )

            Spacer(modifier = Modifier.height(DoraiSpacing.SM))

            if (isInstalling && installingStep != null) {
                com.dorai.ai.workspace.WorkspaceStep.entries.forEach { step ->
                    val label = when (step) {
                        com.dorai.ai.workspace.WorkspaceStep.Download -> stringResource(
                            Res.string.workspace_step_download,
                            ((installProgress ?: 0f) * 100f).toInt().coerceIn(0, 100),
                        )

                        com.dorai.ai.workspace.WorkspaceStep.Extract ->
                            stringResource(Res.string.workspace_step_extract)

                        com.dorai.ai.workspace.WorkspaceStep.Configure ->
                            stringResource(Res.string.workspace_step_configure)

                        com.dorai.ai.workspace.WorkspaceStep.BasePackages ->
                            stringResource(Res.string.workspace_step_base_packages)

                        com.dorai.ai.workspace.WorkspaceStep.Agent ->
                            stringResource(Res.string.workspace_step_install_agent, "agent")
                    }
                    SetupStepRow(
                        number = (step.ordinal + 1).toString(),
                        text = label,
                        isDone = step.ordinal < installingStep.ordinal,
                    )
                }
            } else {
                SetupStepRow(number = "1", text = stringResource(Res.string.workspace_setup_step_1), isDone = false)
                SetupStepRow(number = "2", text = stringResource(Res.string.workspace_setup_step_2), isDone = false)
                SetupStepRow(number = "3", text = stringResource(Res.string.workspace_setup_step_3), isDone = false)
            }

            // Coding-agent selection: these ticked CLIs are installed with Debian.
            Text(
                text = stringResource(Res.string.workspace_setup_agents_title),
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(Res.string.workspace_setup_agents_description),
                color = colors.muted,
                fontSize = 12.5.sp,
            )
            com.dorai.ai.workspace.WorkspaceAgents.all.forEach { agent ->
                val checked = agent.id in selectedAgents
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .toggleable(
                            value = checked,
                            enabled = !isInstalling,
                            role = Role.Checkbox,
                            onValueChange = { onToggleAgent(agent.id) },
                        )
                        .handCursor(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, enabled = !isInstalling)
                    Spacer(Modifier.width(8.dp))
                    Text(agent.title, color = colors.text, fontSize = 14.sp)
                }
            }

            if (isInstalling) {
                if (installProgress != null && installProgress > 0f) {
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { installProgress },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    androidx.compose.material3.LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (!setupError.isNullOrBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.err.copy(alpha = 0.08f))
                        .padding(DoraiSpacing.SM),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.workspace_setup_failed_title),
                        color = colors.err,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(Res.string.workspace_setup_failed_desc),
                        color = colors.text,
                        fontSize = 13.sp,
                    )
                    // Raw shell output stays visible as secondary technical detail.
                    Text(
                        text = setupError,
                        color = colors.muted,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            Spacer(modifier = Modifier.height(DoraiSpacing.MD))

            if (isInstalling && onCancelSetup != null) {
                OutlinedButton(
                    onClick = onCancelSetup,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).handCursor(),
                ) {
                    Text(
                        text = stringResource(Res.string.home_cancel_sandbox),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else {
                Button(
                    onClick = onCompleteSetup,
                    enabled = !isInstalling,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .handCursor()
                        .doraiEdgeStyle(shape = RoundedCornerShape(12.dp), cornerRadius = 12.dp, edgeColor = colors.primary),
                ) {
                    Text(
                        text = stringResource(
                            when {
                                !setupError.isNullOrBlank() -> Res.string.workspace_setup_retry
                                else -> Res.string.workspace_setup_install
                            },
                        ),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupStepRow(number: String, text: String, isDone: Boolean) {
    val colors = LocalDoraiColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (isDone) colors.ok else colors.surface2)
                .border(1.dp, if (isDone) colors.ok else colors.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isDone) {
                Icon(Icons.Default.Check, contentDescription = null, tint = colors.background, modifier = Modifier.size(14.dp))
            } else {
                Text(number, color = colors.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(modifier = Modifier.width(DoraiSpacing.MD))
        Text(text, color = colors.text, fontSize = 14.sp)
    }
}

@Composable
private fun WorkspaceProjectsView(
    projects: List<WorkspaceProjectItem>,
    isSandboxReady: Boolean,
    onOpenProject: (WorkspaceProjectItem) -> Unit,
    onStartSandbox: () -> Unit,
    onCreateProject: ((String) -> Unit)? = null,
    installedAgentIds: Set<String> = emptySet(),
    launchAgentId: String? = null,
    onLaunchAgentSelected: (String?) -> Unit = {},
    onInstallAgent: (String) -> Unit = {},
    sandboxSlot: (@Composable () -> Unit)? = null,
    onRequestRenameProject: (WorkspaceProjectItem) -> Unit = {},
    onRequestDeleteProject: (WorkspaceProjectItem) -> Unit = {},
) {
    val colors = LocalDoraiColors.current
    val scrollState = rememberScrollState()
    var showNewProjectDialog by remember { mutableStateOf(false) }
    val installedAgents = remember(installedAgentIds) {
        WorkspaceAgents.all.filter { it.id in installedAgentIds }
    }
    val missingAgents = remember(installedAgentIds) {
        WorkspaceAgents.all.filterNot { it.id in installedAgentIds }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(DoraiSpacing.MD)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(DoraiSpacing.MD),
    ) {
        // Workspace ready status banner
        val cardShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .background(colors.surface)
                .border(1.dp, colors.line, cardShape)
                .padding(DoraiSpacing.MD),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.workspace_ready_title),
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                DoraiStatusBadge(
                    text = stringResource(if (isSandboxReady) Res.string.workspace_sandbox_ready_badge else Res.string.workspace_sandbox_not_ready_badge),
                    color = if (isSandboxReady) colors.ok else colors.muted,
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.workspace_ready_desc),
                color = colors.muted,
                fontSize = 13.sp,
            )
            Spacer(modifier = Modifier.height(DoraiSpacing.MD))
            Row(horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM)) {
                if (onCreateProject != null) {
                    Button(
                        onClick = { showNewProjectDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(Res.string.workspace_new_project))
                    }
                }
            }

            // Which agent a fresh project opens with — remembered preference, default is a plain shell.
            if (installedAgents.isNotEmpty()) {
                Spacer(modifier = Modifier.height(DoraiSpacing.SM))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.workspace_open_with),
                        color = colors.muted,
                        fontSize = 12.5.sp,
                    )
                    LaunchAgentChip(
                        text = stringResource(Res.string.workspace_session_shell),
                        selected = launchAgentId == null,
                        onClick = { onLaunchAgentSelected(null) },
                    )
                    installedAgents.forEach { agent ->
                        LaunchAgentChip(
                            text = agent.title,
                            selected = launchAgentId == agent.id,
                            onClick = { onLaunchAgentSelected(agent.id) },
                        )
                    }
                }
            }
        }

        // Empty projects state: explain what to do instead of showing blank space.
        if (projects.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(DoraiShapes.card)
                    .background(colors.surface)
                    .border(1.dp, colors.line, DoraiShapes.card)
                    .padding(DoraiSpacing.LG),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(Res.string.workspace_projects_empty),
                    color = colors.muted,
                    fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        // Project Cards
        projects.forEach { proj ->
            val projShape = RoundedCornerShape(14.dp)
            var showProjectMenu by remember { mutableStateOf(false) }
            val projHover = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(projShape)
                    .background(colors.surface)
                    .border(1.dp, colors.line, projShape)
                    .doraiHoverSurface(
                        shape = projShape,
                        interactionSource = projHover,
                    )
                    .handCursor()
                    .clickable(role = Role.Button) { onOpenProject(proj) }
                    .padding(DoraiSpacing.MD),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = proj.name,
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    // Show the badge only when we actually know the count (open project).
                    proj.changesCount?.let { count ->
                        DoraiStatusBadge(
                            text = stringResource(Res.string.workspace_changes_count, count),
                            color = if (count > 0) colors.warn else colors.ok,
                        )
                    }
                    IconButton(
                        onClick = { showProjectMenu = true },
                        modifier = Modifier.handCursor(),
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(Res.string.workspace_project_more_options),
                            tint = colors.muted,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                // Branch (when known) + real guest path.
                val subtitle = listOfNotNull(proj.branch, proj.path).joinToString(" · ")
                Text(
                    text = subtitle,
                    color = colors.muted,
                    fontSize = 12.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                proj.lastUpdatedText?.let { updated ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(Res.string.workspace_last_updated, updated),
                        color = colors.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // Project card overflow menu (rename/delete)
            DropdownMenu(
                expanded = showProjectMenu,
                onDismissRequest = { showProjectMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text(text = stringResource(Res.string.workspace_projects_rename_title)) },
                    onClick = {
                        showProjectMenu = false
                        onRequestRenameProject(proj)
                    },
                )
                DropdownMenuItem(
                    text = { Text(text = stringResource(Res.string.workspace_projects_delete_title)) },
                    onClick = {
                        showProjectMenu = false
                        onRequestDeleteProject(proj)
                    },
                )
            }
        }

        // Coding agents the guest Debian can host (Claude Code, OpenCode, Grok) — install missing ones.
        if (isSandboxReady && missingAgents.isNotEmpty()) {
            val agentsShape = RoundedCornerShape(16.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(agentsShape)
                    .background(colors.surface)
                    .border(1.dp, colors.line, agentsShape)
                    .padding(DoraiSpacing.MD),
            ) {
                Text(
                    text = stringResource(Res.string.workspace_agents_section_title),
                    color = colors.text,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(Res.string.workspace_agents_section_subtitle),
                    color = colors.muted,
                    fontSize = 12.5.sp,
                )
                Spacer(modifier = Modifier.height(DoraiSpacing.SM))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
                ) {
                    missingAgents.forEach { agent ->
                        Button(
                            onClick = { onInstallAgent(agent.id) },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.surface2, contentColor = colors.text),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                        ) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = agent.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // The Linux Sandbox management card — used to live at Settings → Sandbox.
        if (sandboxSlot != null) {
            sandboxSlot()
        }

        if (showNewProjectDialog) {
            CreateProjectDialog(
                projects = projects.map { it.name },
                onDismiss = { showNewProjectDialog = false },
                onCreate = { name ->
                    showNewProjectDialog = false
                    onCreateProject?.invoke(name)
                },
            )
        }
    }
}

@Composable
private fun ActiveProjectView(
    project: WorkspaceProjectItem,
    isSandboxReady: Boolean,
    onCloseProject: () -> Unit,
    onStartSandbox: () -> Unit,
    terminalContent: (@Composable () -> Unit)? = null,
    editorContent: (@Composable () -> Unit)? = null,
    gitContent: (@Composable () -> Unit)? = null,
    fileExplorerContent: (@Composable (openFile: (String) -> Unit) -> Unit)? = null,
    sessions: ImmutableList<WorkspaceTerminalSession> = persistentListOf(),
    activeSessionId: String? = null,
    onSessionSelected: (String) -> Unit = {},
    onCloseSession: (String) -> Unit = {},
    onNewSession: () -> Unit = {},
    onGitTabOpened: (() -> Unit)? = null,
) {
    val colors = LocalDoraiColors.current
    val widthClass = LocalDoraiWindowWidthClass.current
    // The file explorer is closed by default on Compact (user opens via the Files button).
    // On Medium+ it remains a permanent left panel.
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(WorkspaceProjectTab.Editor) }

    // The agent edits files through a shell, so any cached Git answer goes stale at
    // once: re-read status every time the Git tab is opened.
    LaunchedEffect(activeTab) {
        if (activeTab == WorkspaceProjectTab.Git) onGitTabOpened?.invoke()
    }

    // Nested back: close an open file-explorer drawer first; otherwise close the
    // project and return to the project list (instead of exiting the workspace).
    PlatformBackHandler(enabled = true) {
        if (drawerState.isOpen) {
            scope.launch { drawerState.close() }
        } else {
            onCloseProject()
        }
    }

    // The explorer calls this after opening a file: switch the center pane to the
    // Editor tab (and close the drawer on compact).
    val openFileInEditor: (String) -> Unit = {
        activeTab = WorkspaceProjectTab.Editor
        if (widthClass.isCompact) {
            scope.launch { drawerState.close() }
        }
    }
    val showFilesToggle = widthClass.isCompact && fileExplorerContent != null

    // Top bar shared across width classes
    val topBar: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(colors.surface)
                .border(1.dp, colors.line)
                .padding(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCloseProject) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(Res.string.workspace_back_content_description),
                    tint = colors.text,
                )
            }
            Text(
                text = project.name,
                color = colors.text,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            project.branch?.let { branch ->
                Spacer(modifier = Modifier.width(DoraiSpacing.SM))
                DoraiStatusBadge(text = branch, color = colors.info)
            }

            // Session tab strip (shows when there are sessions)
            if (sessions.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    sessions.forEach { session ->
                        val isActive = session.id == activeSessionId
                        val sessionHover = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isActive) colors.primary else colors.surface2)
                                .border(1.dp, if (isActive) colors.primary else colors.line, RoundedCornerShape(8.dp))
                                .doraiHoverSurface(
                                    shape = RoundedCornerShape(8.dp),
                                    interactionSource = sessionHover,
                                    hoverColor = if (isActive) Color.Transparent else colors.surface2.copy(alpha = 0.6f),
                                )
                                .clickable(role = Role.Tab) { onSessionSelected(session.id) }
                                .handCursor()
                                .padding(start = 8.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "#${session.number}",
                                color = if (isActive) colors.onPrimary else colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            IconButton(
                                onClick = { onCloseSession(session.id) },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(Res.string.workspace_session_close_content_description),
                                    tint = if (isActive) colors.onPrimary else colors.muted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    IconButton(onClick = onNewSession, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(Res.string.workspace_session_new_content_description),
                            tint = colors.text,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (showFilesToggle) {
                IconButton(onClick = {
                    scope.launch {
                        if (drawerState.isOpen) drawerState.close() else drawerState.open()
                    }
                }) {
                    Icon(
                        Icons.Default.Folder,
                        contentDescription = stringResource(Res.string.workspace_files_toggle),
                        tint = colors.text,
                    )
                }
            }

            // Center tabs on medium & up
            if (!widthClass.isCompact) {
                DoraiPillTabs(
                    items = listOf(WorkspaceProjectTab.Editor, WorkspaceProjectTab.Terminal, WorkspaceProjectTab.Git),
                    selectedItem = activeTab,
                    onItemSelected = { activeTab = it },
                    labelProvider = { workspaceTabLabel(it) },
                )
            }
        }
    }

    val centerContent: @Composable () -> Unit = {
        when (activeTab) {
            WorkspaceProjectTab.Editor -> if (editorContent != null) editorContent() else EditorTabEmpty()
            WorkspaceProjectTab.Terminal -> if (terminalContent != null) terminalContent() else TerminalTabContent(isSandboxReady, onStartSandbox)
            WorkspaceProjectTab.Git -> if (gitContent != null) gitContent() else GitContentUnavailable()
        }
    }

    if (widthClass.isCompact) {
        // Compact: top bar + (optional) slide-in file explorer, open by default + tabs
        if (fileExplorerContent == null) {
            Column(modifier = Modifier.fillMaxSize()) {
                topBar()
                DoraiPillTabs(
                    items = WorkspaceProjectTab.entries,
                    selectedItem = activeTab,
                    onItemSelected = { activeTab = it },
                    labelProvider = { workspaceTabLabel(it) },
                    modifier = Modifier.padding(DoraiSpacing.SM),
                )
                Box(modifier = Modifier.weight(1f)) {
                    centerContent()
                }
            }
            return
        }
        Column(modifier = Modifier.fillMaxSize()) {
            topBar()
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.85f)
                            .fillMaxHeight()
                            .background(colors.surface)
                            .padding(DoraiSpacing.SM),
                    ) {
                        fileExplorerContent?.invoke(openFileInEditor)
                    }
                },
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    DoraiPillTabs(
                        items = WorkspaceProjectTab.entries,
                        selectedItem = activeTab,
                        onItemSelected = { activeTab = it },
                        labelProvider = { workspaceTabLabel(it) },
                        modifier = Modifier.padding(DoraiSpacing.SM),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        centerContent()
                    }
                }
            }
        }
    } else {
        // Medium/Expanded/Large: permanent left file panel + center + agent rail
        Column(modifier = Modifier.fillMaxSize()) {
            topBar()
            Row(modifier = Modifier.weight(1f)) {
                // Left File Explorer (worktree files list), shown by default on project open
                if (fileExplorerContent != null) {
                    Box(
                        modifier = Modifier
                            .width(DoraiAdaptiveDefaults.FileTreeWidthLarge)
                            .fillMaxHeight()
                            .background(colors.surface)
                            .border(1.dp, colors.line),
                    ) {
                        fileExplorerContent.invoke(openFileInEditor)
                    }
                }

                // Center Pane (Editor / Terminal / Git)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    centerContent()
                }
            }
        }
    }
}

@Composable
private fun EditorTabEmpty() {
    val colors = LocalDoraiColors.current
    Box(
        modifier = Modifier.fillMaxSize().background(colors.codeBackground),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.workspace_editor_empty),
            color = colors.muted,
            fontSize = 13.5.sp,
        )
    }
}

@Composable
private fun GitContentUnavailable() {
    val colors = LocalDoraiColors.current
    Box(
        modifier = Modifier.fillMaxSize().padding(DoraiSpacing.MD),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(Res.string.workspace_git_unavailable),
            color = colors.muted,
            fontSize = 13.sp,
        )
    }
}

@Composable
private fun TerminalTabContent(
    isSandboxReady: Boolean,
    onStartSandbox: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    if (!isSandboxReady) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stringResource(Res.string.workspace_sandbox_not_installed_title),
                    color = colors.muted,
                    fontSize = 15.sp,
                )
                Spacer(modifier = Modifier.height(DoraiSpacing.MD))
                Button(
                    onClick = onStartSandbox,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(Res.string.workspace_sandbox_install_action))
                }
            }
        }
    } else {
        Box(
            modifier = Modifier.fillMaxSize().padding(DoraiSpacing.MD),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.workspace_terminal_unavailable),
                color = colors.muted,
                fontSize = 13.sp,
            )
        }
    }
}

@Composable
private fun LaunchAgentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(shape)
            .background(if (selected) colors.primary else colors.surface2)
            .border(1.dp, if (selected) colors.primary else colors.line, shape)
            .handCursor()
            .clickable(role = androidx.compose.ui.semantics.Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (selected) colors.onPrimary else colors.text,
            fontSize = 12.5.sp,
            lineHeight = 17.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** Localized pill label for [WorkspaceProjectTab] — never show raw enum names to users. */
@Composable
private fun workspaceTabLabel(tab: WorkspaceProjectTab): String = when (tab) {
    WorkspaceProjectTab.Editor -> stringResource(Res.string.workspace_tab_editor)
    WorkspaceProjectTab.Terminal -> stringResource(Res.string.workspace_tab_terminal)
    WorkspaceProjectTab.Git -> stringResource(Res.string.workspace_tab_git)
}
