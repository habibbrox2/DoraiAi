package com.dorai.ai.ui.workspace

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.components.DoraiChip
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import com.dorai.ai.workspace.WorkspaceGitStatus
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.workspace_explorer_clear_search
import dorai.composeapp.generated.resources.workspace_explorer_create_hint
import dorai.composeapp.generated.resources.workspace_explorer_error
import dorai.composeapp.generated.resources.workspace_explorer_filter_all
import dorai.composeapp.generated.resources.workspace_explorer_filter_files
import dorai.composeapp.generated.resources.workspace_explorer_filter_folders
import dorai.composeapp.generated.resources.workspace_explorer_filter_modified
import dorai.composeapp.generated.resources.workspace_explorer_loading
import dorai.composeapp.generated.resources.workspace_explorer_no_files
import dorai.composeapp.generated.resources.workspace_explorer_no_matches
import dorai.composeapp.generated.resources.workspace_explorer_no_project
import dorai.composeapp.generated.resources.workspace_explorer_projects_one
import dorai.composeapp.generated.resources.workspace_explorer_projects_other
import dorai.composeapp.generated.resources.workspace_explorer_refresh
import dorai.composeapp.generated.resources.workspace_explorer_retry
import dorai.composeapp.generated.resources.workspace_explorer_search_placeholder
import dorai.composeapp.generated.resources.workspace_git_status_added
import dorai.composeapp.generated.resources.workspace_git_status_conflicted
import dorai.composeapp.generated.resources.workspace_git_status_deleted
import dorai.composeapp.generated.resources.workspace_git_status_modified
import dorai.composeapp.generated.resources.workspace_git_status_renamed
import dorai.composeapp.generated.resources.workspace_git_status_untracked
import dorai.composeapp.generated.resources.workspace_new_project_content_description
import dorai.composeapp.generated.resources.workspace_projects_create
import org.jetbrains.compose.resources.stringResource

/** Filter chip state for the project explorer. */
enum class ProjectFilter {
    All,
    Files,
    Folders,
    Modified,
}

/** A file entry in the explorer tree. */
@Immutable
data class ProjectFile(
    val path: String,
    val name: String,
    val isDirectory: Boolean,
    val gitStatus: WorkspaceGitStatus? = null,
    val isCurrentFile: Boolean = false,
)

/**
 * Pure in-memory filter for the explorer list. Runs on the already-loaded
 * listing only Ã¢â‚¬â€ no filesystem access, so large directories never block the UI.
 * Exported for tests.
 */
fun filterProjectFiles(
    files: List<ProjectFile>,
    query: String,
    filter: ProjectFilter,
): List<ProjectFile> {
    val trimmed = query.trim()
    return files.filter { file ->
        val matchesQuery = trimmed.isEmpty() ||
            file.name.contains(trimmed, ignoreCase = true) ||
            file.path.contains(trimmed, ignoreCase = true)
        val matchesFilter = when (filter) {
            ProjectFilter.All -> true
            ProjectFilter.Files -> !file.isDirectory
            ProjectFilter.Folders -> file.isDirectory
            ProjectFilter.Modified -> file.gitStatus != null
        }
        matchesQuery && matchesFilter
    }
}

/** Projects & File Explorer drawer content. */
@Composable
fun WorkspaceProjectsExplorer(
    currentProject: String?,
    projects: List<String>,
    files: List<ProjectFile>,
    onOpenProject: (String) -> Unit,
    onCreateProject: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    modifier: Modifier = Modifier,
    isLoading: Boolean = false,
    error: String? = null,
    onRefresh: (() -> Unit)? = null,
) {
    val colorTokens = LocalDesignColorTokens.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(ProjectFilter.All) }

    val modifiedCount = files.count { it.gitStatus != null }
    val visibleFiles = filterProjectFiles(files, searchQuery, selectedFilter)

    Column(
        modifier = modifier.fillMaxHeight(),
    ) {
        // Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬ Project header Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WorkspaceSpacing.sm, vertical = WorkspaceSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(LocalDesignColorTokens.current.surfaceElevated)
                        .clip(RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = LocalDesignColorTokens.current.primary,
                    )
                }
                Column(
                    modifier = Modifier.weight(1f).padding(start = WorkspaceSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = currentProject ?: stringResource(Res.string.workspace_explorer_no_project),
                        style = DoraiTypography.titleMedium,
                        color = colorTokens.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (projects.isEmpty()) {
                            stringResource(Res.string.workspace_explorer_create_hint)
                        } else if (projects.size == 1) {
                            stringResource(Res.string.workspace_explorer_projects_one)
                        } else {
                            stringResource(Res.string.workspace_explorer_projects_other, projects.size)
                        },
                        style = DoraiTypography.labelSmall,
                        color = colorTokens.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { showCreateDialog = true }) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(Res.string.workspace_new_project_content_description),
                        tint = colorTokens.textSecondary,
                    )
                }
            }
        }

        // Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬ File search Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WorkspaceSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(text = stringResource(Res.string.workspace_explorer_search_placeholder), style = DoraiTypography.bodyMedium) },
                leadingIcon = { Icon(imageVector = Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(Res.string.workspace_explorer_clear_search),
                            )
                        }
                    }
                } else {
                    null
                },
                modifier = Modifier.weight(1f),
                singleLine = true,
            )
            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(Res.string.workspace_explorer_refresh),
                        tint = colorTokens.textSecondary,
                    )
                }
            }
        }

        // Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬ Filter chips Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = WorkspaceSpacing.sm, vertical = WorkspaceSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ProjectFilterChip(
                label = stringResource(Res.string.workspace_explorer_filter_all),
                selected = selectedFilter == ProjectFilter.All,
                onClick = { selectedFilter = ProjectFilter.All },
            )
            ProjectFilterChip(
                label = stringResource(Res.string.workspace_explorer_filter_files),
                selected = selectedFilter == ProjectFilter.Files,
                onClick = { selectedFilter = ProjectFilter.Files },
            )
            ProjectFilterChip(
                label = stringResource(Res.string.workspace_explorer_filter_folders),
                selected = selectedFilter == ProjectFilter.Folders,
                onClick = { selectedFilter = ProjectFilter.Folders },
            )
            ProjectFilterChip(
                label = stringResource(Res.string.workspace_explorer_filter_modified, modifiedCount),
                selected = selectedFilter == ProjectFilter.Modified,
                onClick = { selectedFilter = ProjectFilter.Modified },
            )
        }

        // Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬ File tree Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = WorkspaceSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            when {
                isLoading && files.isEmpty() -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = WorkspaceSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(WorkspaceSpacing.sm),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = stringResource(Res.string.workspace_explorer_loading),
                                style = DoraiTypography.bodyMedium,
                                color = colorTokens.textMuted,
                            )
                        }
                    }
                }

                error != null && files.isEmpty() -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = WorkspaceSpacing.lg),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(WorkspaceSpacing.sm),
                        ) {
                            Text(
                                text = stringResource(Res.string.workspace_explorer_error),
                                style = DoraiTypography.bodyMedium,
                                color = colorTokens.error,
                            )
                            if (onRefresh != null) {
                                TextButton(
                                    onClick = onRefresh,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
                                ) {
                                    Text(
                                        text = stringResource(Res.string.workspace_explorer_retry),
                                        style = DoraiTypography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                visibleFiles.isEmpty() -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = WorkspaceSpacing.lg),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = colorTokens.textMuted,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                            Text(
                                text = if (files.isEmpty()) {
                                    stringResource(Res.string.workspace_explorer_no_files)
                                } else {
                                    stringResource(Res.string.workspace_explorer_no_matches)
                                },
                                style = DoraiTypography.bodyMedium,
                                color = colorTokens.textMuted,
                                modifier = Modifier.align(Alignment.CenterHorizontally),
                            )
                        }
                    }
                }

                else -> {
                    items(visibleFiles, key = { it.path }) { file ->
                        ProjectFileRow(
                            file = file,
                            onClick = { onOpenFile(file.path) },
                        )
                    }
                }
            }
        }

        // Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬ Footer Ã¢â€â‚¬Ã¢â€â‚¬Ã¢â€â‚¬
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = WorkspaceSpacing.sm, vertical = WorkspaceSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).handCursor(),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                )
                Text(
                    text = stringResource(Res.string.workspace_projects_create),
                    style = DoraiTypography.labelMedium,
                )
            }
        }

        if (showCreateDialog) {
            CreateProjectDialog(
                projects = projects,
                onDismiss = { showCreateDialog = false },
                onCreate = { name ->
                    showCreateDialog = false
                    onCreateProject(name)
                },
            )
        }
    }
}

/** Filter chip for project explorer. */
@Composable
private fun ProjectFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val colorTokens = LocalDesignColorTokens.current
    DoraiChip(
        selected = selected,
        onClick = onClick,
    ) {
        Text(
            text = label,
            style = DoraiTypography.labelMedium,
            color = if (selected) colorTokens.primary else colorTokens.textPrimary,
        )
    }
}

/** Single file row in the explorer tree. */
@Composable
private fun ProjectFileRow(
    file: ProjectFile,
    onClick: () -> Unit,
) {
    val colorTokens = LocalDesignColorTokens.current
    val bgColor = if (file.isCurrentFile) colorTokens.surfaceRaised else colorTokens.surface
    val fileRowHover = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(DoraiShapes.sm)
            .background(bgColor)
            .doraiHoverSurface(
                shape = DoraiShapes.sm,
                interactionSource = fileRowHover,
                hoverColor = if (file.isCurrentFile) Color.Transparent else colorTokens.surfaceRaised.copy(alpha = 0.6f),
            )
            .clickable(onClick = onClick, role = Role.Button),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Flat list rendered for the currently-opened project Ã¢â‚¬â€ no inter-tree indentation.
        // (An absolute-path depth here pushed every row's content off-screen when the
        // project was nested deep in the guest filesystem.)
        Spacer(modifier = Modifier.width(8.dp))

        // Icon
        Icon(
            imageVector = if (file.isDirectory) Icons.Default.Folder else Icons.Default.FileCopy,
            contentDescription = null,
            tint = if (file.isDirectory) colorTokens.textSecondary else colorTokens.textMuted,
            modifier = Modifier.size(18.dp),
        )

        // Name
        Text(
            text = file.name,
            style = DoraiTypography.bodyMedium,
            color = colorTokens.textPrimary,
            modifier = Modifier.weight(1f).padding(start = WorkspaceSpacing.xs),
        )

        // Git status badge
        file.gitStatus?.let { status ->
            val (badgeColor, badgeText, statusRes) = when (status) {
                WorkspaceGitStatus.Added -> Triple(colorTokens.success, "A", Res.string.workspace_git_status_added)
                WorkspaceGitStatus.Modified -> Triple(colorTokens.warning, "M", Res.string.workspace_git_status_modified)
                WorkspaceGitStatus.Deleted -> Triple(colorTokens.error, "D", Res.string.workspace_git_status_deleted)
                WorkspaceGitStatus.Renamed -> Triple(colorTokens.accent, "R", Res.string.workspace_git_status_renamed)
                WorkspaceGitStatus.Untracked -> Triple(colorTokens.textMuted, "U", Res.string.workspace_git_status_untracked)
                WorkspaceGitStatus.Conflicted -> Triple(colorTokens.error, "!", Res.string.workspace_git_status_conflicted)
            }
            val statusLabel = stringResource(statusRes)
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(badgeColor)
                    .semantics { contentDescription = statusLabel },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    style = DoraiTypography.labelSmall,
                    // Theme background is near-black on dark presets and white on light
                    // presets, so it contrasts against both bright and dark status fills.
                    color = colorTokens.background,
                )
            }
        }
    }
}
