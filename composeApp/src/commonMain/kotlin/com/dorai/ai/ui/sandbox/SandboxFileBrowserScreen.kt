package com.dorai.ai.ui.sandbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dorai.ai.PlatformBackHandler
import com.dorai.ai.SandboxFileEntry
import com.dorai.ai.formatFileSize
import com.dorai.ai.ui.DangerAlert
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.doraiAdaptiveCardBorder
import com.dorai.ai.ui.doraiAdaptiveCardColors
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.a11y_file
import dorai.composeapp.generated.resources.a11y_folder
import dorai.composeapp.generated.resources.a11y_navigate_back
import dorai.composeapp.generated.resources.action_retry
import dorai.composeapp.generated.resources.find_replace_toggle_hide
import dorai.composeapp.generated.resources.find_replace_toggle_show
import dorai.composeapp.generated.resources.sandbox_files_action_delete
import dorai.composeapp.generated.resources.sandbox_files_action_import
import dorai.composeapp.generated.resources.sandbox_files_action_more
import dorai.composeapp.generated.resources.sandbox_files_action_open_as_text
import dorai.composeapp.generated.resources.sandbox_files_action_open_external
import dorai.composeapp.generated.resources.sandbox_files_action_rename
import dorai.composeapp.generated.resources.sandbox_files_delete_confirm
import dorai.composeapp.generated.resources.sandbox_files_delete_message_directory
import dorai.composeapp.generated.resources.sandbox_files_delete_message_file
import dorai.composeapp.generated.resources.sandbox_files_delete_title
import dorai.composeapp.generated.resources.sandbox_files_dialog_cancel
import dorai.composeapp.generated.resources.sandbox_files_dialog_cancel_rename
import dorai.composeapp.generated.resources.sandbox_files_editor_binary_warning
import dorai.composeapp.generated.resources.sandbox_files_editor_force_open_as_text
import dorai.composeapp.generated.resources.sandbox_files_editor_open_externally
import dorai.composeapp.generated.resources.sandbox_files_editor_read_only
import dorai.composeapp.generated.resources.sandbox_files_editor_save
import dorai.composeapp.generated.resources.sandbox_files_editor_too_large
import dorai.composeapp.generated.resources.sandbox_files_editor_unreadable
import dorai.composeapp.generated.resources.sandbox_files_empty_directory
import dorai.composeapp.generated.resources.sandbox_files_rename_confirm
import dorai.composeapp.generated.resources.sandbox_files_rename_label
import dorai.composeapp.generated.resources.sandbox_files_rename_title
import dorai.composeapp.generated.resources.workspace_editor_undo
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val DEFAULT_INITIAL_PATH = "/root"
private const val DEFAULT_ROOT_PATH = "/"

/** The chat sandbox's home: listed as an entry at "/", and protected there like a root. */
private const val SANDBOX_HOME_PATH = "/root"

/**
 * File browser over any [FileBrowserSource]-backed environment.
 *
 * [initialPath] is where it opens; [rootPath] is the highest directory the user
 * can reach from there — breadcrumbs stop at it, and it cannot be renamed or
 * deleted from its own row. Both surfaces browse the whole tree today and only
 * differ in where they start.
 */
@Composable
fun SandboxFilesContent(
    modifier: Modifier = Modifier,
    initialPath: String = DEFAULT_INITIAL_PATH,
    rootPath: String = DEFAULT_ROOT_PATH,
    viewModel: SandboxFileBrowserViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    // System back closes the open editor before leaving the file browser.
    PlatformBackHandler(enabled = state.editor != null) {
        viewModel.closeEditor()
    }

    // Re-list whenever the browser becomes visible — on sub-tab entry and when the
    // app returns to the foreground — so files the agent touched meanwhile show up.
    LifecycleResumeEffect(initialPath) {
        viewModel.start(initialPath)
        onPauseOrDispose { }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.snackbarMessage) {
        val resource = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(getString(resource))
        viewModel.consumeSnackbar()
    }

    // Paparazzi renders this without an Activity behind it, so the launcher — which
    // registers an activity-result contract — can only be created for the real app.
    val importLauncher = if (!LocalInspectionMode.current) {
        rememberFilePickerLauncher(type = FileKitType.File()) { file ->
            if (file != null) viewModel.importFile(file)
        }
    } else {
        null
    }

    Box(modifier = modifier.imePadding()) {
        Column(Modifier.fillMaxSize()) {
            PathBar(
                currentPath = state.currentPath,
                rootPath = rootPath,
                editor = state.editor,
                importing = state.importing,
                onNavigateTo = viewModel::navigateTo,
                onCloseEditor = if (state.editor != null) ({ viewModel.closeEditor() }) else null,
                // Import targets the directory on screen, so it is offered only while
                // the listing is what's visible.
                onImport = if (state.editor == null && importLauncher != null) {
                    { importLauncher.launch() }
                } else {
                    null
                },
            )
            val editor = state.editor
            if (editor == null) {
                FileList(
                    state = state,
                    rootPath = rootPath,
                    onRetry = viewModel::retry,
                    onOpen = viewModel::openEntry,
                    onOpenExternal = viewModel::openInExternalApp,
                    onOpenAsText = viewModel::openInEditor,
                    onRename = viewModel::requestRename,
                    onDelete = viewModel::requestDelete,
                )
            } else {
                EditorBody(
                    editor = editor,
                    canUndo = state.canUndoEditor,
                    onChange = viewModel::updateEditorContent,
                    onUndo = viewModel::undoEditor,
                    onOpenExternal = viewModel::openInExternalApp,
                    onLoadAsText = viewModel::loadAsText,
                    onSave = viewModel::save,
                )
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        ) { Snackbar(snackbarData = it) }
    }

    state.pendingDelete?.let { entry ->
        DeleteConfirmDialog(
            entry = entry,
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }

    state.renaming?.let { rename ->
        RenameDialog(
            state = rename,
            onValueChange = viewModel::updateRenameInput,
            onConfirm = viewModel::confirmRename,
            onDismiss = viewModel::cancelRename,
        )
    }
}

@Composable
private fun PathBar(
    currentPath: String,
    rootPath: String,
    editor: EditorState?,
    importing: Boolean,
    onNavigateTo: (String) -> Unit,
    onCloseEditor: (() -> Unit)?,
    onImport: (() -> Unit)?,
) {
    val editorPath = when (editor) {
        is EditorState.Loaded -> editor.path
        is EditorState.Binary -> editor.path
        is EditorState.TooLarge -> editor.path
        is EditorState.Unreadable -> editor.path
        else -> null
    }
    val editorFileName = remember(editorPath) { editorPath?.substringAfterLast('/') }

    val segments = remember(currentPath, rootPath) { breadcrumbs(currentPath, rootPath) }
    val breadcrumbScroll = rememberScrollState()
    // Deep paths open scrolled to the end so the current folder / open file is visible.
    LaunchedEffect(segments, editorFileName) {
        withFrameNanos { }
        breadcrumbScroll.animateScrollTo(breadcrumbScroll.maxValue)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = com.dorai.ai.ui.workspace.WorkspaceSpacing.sm)
            .clip(com.dorai.ai.ui.DoraiShapes.input)
            .background(LocalDesignColorTokens.current.surfaceElevated)
            .border(androidx.compose.foundation.BorderStroke(1.dp, LocalDesignColorTokens.current.borderSubtle), com.dorai.ai.ui.DoraiShapes.input),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onCloseEditor != null) {
                IconButton(
                    onClick = onCloseEditor,
                    modifier = Modifier.handCursor().defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(Res.string.a11y_navigate_back),
                    )
                }
            }
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(breadcrumbScroll),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                segments.forEachIndexed { index, (label, target) ->
                    if (index > 0) Separator()
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(com.dorai.ai.ui.DoraiShapes.sm)
                            .doraiHoverSurface(
                                shape = com.dorai.ai.ui.DoraiShapes.sm,
                                interactionSource = remember { MutableInteractionSource() },
                            )
                            .clickable(role = Role.Button) { onNavigateTo(target) }
                            .handCursor()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = com.dorai.ai.ui.DoraiTypography.bodyMedium,
                            color = LocalDesignColorTokens.current.primary,
                        )
                    }
                }
                if (editorFileName != null) {
                    Separator()
                    Text(
                        text = editorFileName,
                        style = com.dorai.ai.ui.DoraiTypography.bodyMedium,
                        color = LocalDesignColorTokens.current.textPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    )
                }
            }
            if (onImport != null) {
                if (importing) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(horizontal = 12.dp).size(20.dp),
                        strokeWidth = 2.dp,
                    )
                } else {
                    IconButton(
                        onClick = onImport,
                        modifier = Modifier.handCursor().defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FileUpload,
                            contentDescription = stringResource(Res.string.sandbox_files_action_import),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Label/target pairs from [rootPath] down to [currentPath]. The root is always the
 * first crumb and nothing above it is offered — the breadcrumbs are the only way
 * up, so this is what keeps a project-scoped browser inside its project.
 */
internal fun breadcrumbs(currentPath: String, rootPath: String): List<Pair<String, String>> {
    val root = rootPath.trimEnd('/')
    val rootLabel = root.substringAfterLast('/').ifEmpty { "/" }
    val crumbs = mutableListOf(rootLabel to root.ifEmpty { "/" })
    if (!currentPath.startsWith(root)) return crumbs
    var built = root
    for (part in currentPath.removePrefix(root).split("/").filter { it.isNotEmpty() }) {
        built = "$built/$part"
        crumbs += part to built
    }
    return crumbs
}

@Composable
private fun Separator() {
    Text(
        text = "›",
        style = DoraiTypography.bodyMedium,
        color = LocalDesignColorTokens.current.textSecondary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun FileList(
    state: FileBrowserUiState,
    rootPath: String,
    onRetry: () -> Unit,
    onOpen: (SandboxFileEntry) -> Unit,
    onOpenExternal: (String) -> Unit,
    onOpenAsText: (String) -> Unit,
    onRename: (SandboxFileEntry) -> Unit,
    onDelete: (SandboxFileEntry) -> Unit,
) {
    if (state.loading && state.entries.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val errorRes = state.error
    if (errorRes != null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(errorRes),
                color = LocalDesignColorTokens.current.error,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.action_retry))
            }
        }
        return
    }
    if (state.entries.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(Res.string.sandbox_files_empty_directory),
                color = LocalDesignColorTokens.current.textSecondary,
                style = DoraiTypography.bodyMedium,
            )
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = com.dorai.ai.ui.workspace.WorkspaceSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(com.dorai.ai.ui.workspace.WorkspaceSpacing.sm),
        contentPadding = PaddingValues(vertical = com.dorai.ai.ui.workspace.WorkspaceSpacing.sm),
    ) {
        items(state.entries, key = { it.path }) { entry ->
            FileRow(
                entry = entry,
                rootPath = rootPath,
                onClick = { onOpen(entry) },
                onOpenExternal = { onOpenExternal(entry.path) },
                onOpenAsText = { onOpenAsText(entry.path) },
                onRename = { onRename(entry) },
                onDelete = { onDelete(entry) },
            )
        }
    }
}

@Composable
private fun FileRow(
    entry: SandboxFileEntry,
    rootPath: String,
    onClick: () -> Unit,
    onOpenExternal: () -> Unit,
    onOpenAsText: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(com.dorai.ai.ui.DoraiShapes.card)
            .background(LocalDesignColorTokens.current.surfaceElevated)
            .border(androidx.compose.foundation.BorderStroke(1.dp, LocalDesignColorTokens.current.borderSubtle), com.dorai.ai.ui.DoraiShapes.input),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .doraiHoverSurface(
                        shape = com.dorai.ai.ui.DoraiShapes.sm,
                        interactionSource = remember { MutableInteractionSource() },
                    )
                    .clickable(onClick = onClick, role = Role.Button)
                    .handCursor()
                    .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (entry.isDirectory) Icons.Filled.Folder else Icons.AutoMirrored.Filled.InsertDriveFile,
                    contentDescription = stringResource(
                        if (entry.isDirectory) Res.string.a11y_folder else Res.string.a11y_file,
                    ),
                    tint = if (entry.isDirectory) LocalDesignColorTokens.current.primary else LocalDesignColorTokens.current.textTertiary,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.name,
                        style = com.dorai.ai.ui.DoraiTypography.bodyLarge,
                        color = LocalDesignColorTokens.current.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!entry.isDirectory) {
                        Text(
                            text = formatFileSize(entry.sizeBytes),
                            style = com.dorai.ai.ui.DoraiTypography.bodySmall,
                            color = LocalDesignColorTokens.current.textTertiary,
                        )
                    }
                }
            }
            // A root is structure, not content — no rename/delete for the tree's own top.
            if (entry.path != rootPath && entry.path != SANDBOX_HOME_PATH) {
                FileRowMenu(
                    isDirectory = entry.isDirectory,
                    onOpenExternal = onOpenExternal,
                    onOpenAsText = onOpenAsText,
                    onRename = onRename,
                    onDelete = onDelete,
                )
            }
        }
    }
}

@Composable
private fun FileRowMenu(
    isDirectory: Boolean,
    onOpenExternal: () -> Unit,
    onOpenAsText: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.handCursor().defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).padding(end = 4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(Res.string.sandbox_files_action_more),
                tint = LocalDesignColorTokens.current.textSecondary,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = com.dorai.ai.ui.DoraiShapes.card,
        ) {
            if (!isDirectory) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.sandbox_files_action_open_external)) },
                    onClick = {
                        expanded = false
                        onOpenExternal()
                    },
                    modifier = Modifier.handCursor(),
                )
                // The counterpart: whatever the name says, read it here. Offered on
                // every file, since only the bytes can settle whether it is text.
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.sandbox_files_action_open_as_text)) },
                    onClick = {
                        expanded = false
                        onOpenAsText()
                    },
                    modifier = Modifier.handCursor(),
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.sandbox_files_action_rename)) },
                onClick = {
                    expanded = false
                    onRename()
                },
                modifier = Modifier.handCursor(),
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.sandbox_files_action_delete)) },
                onClick = {
                    expanded = false
                    onDelete()
                },
                modifier = Modifier.handCursor(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorBody(
    editor: EditorState,
    canUndo: Boolean,
    onChange: (String) -> Unit,
    onUndo: () -> Unit,
    onOpenExternal: (String) -> Unit,
    onLoadAsText: (String) -> Unit,
    onSave: () -> Unit,
) {
    when (editor) {
        EditorState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        // Only a non-UTF-8 file can be forced open: the decode is what failed, and a
        // read-only lossy view is still useful. A too-large file has no such escape —
        // a truncated buffer could not be edited without destroying the tail.
        is EditorState.Binary -> UnopenableFile(
            message = stringResource(Res.string.sandbox_files_editor_binary_warning),
            path = editor.path,
            onOpenExternal = onOpenExternal,
            onLoadAsText = onLoadAsText,
        )

        is EditorState.TooLarge -> UnopenableFile(
            message = stringResource(
                Res.string.sandbox_files_editor_too_large,
                formatFileSize(editor.sizeBytes),
            ),
            path = editor.path,
            onOpenExternal = onOpenExternal,
            onLoadAsText = null,
        )

        is EditorState.Unreadable -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(Res.string.sandbox_files_editor_unreadable),
                color = LocalDesignColorTokens.current.error,
            )
        }

        is EditorState.Loaded -> {
            // Find/Replace is scoped to this buffer; the panel only ever reports
            // matches and hands replacements back through onChange, so Save and
            // dirty tracking keep owning persistence (Plan 3, Phase 5).
            var findOpen by remember(editor.original) { mutableStateOf(false) }
            var replacement by remember(editor.original) { mutableStateOf("") }
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                if (editor.readOnly) {
                    Text(
                        stringResource(Res.string.sandbox_files_editor_read_only),
                        style = DoraiTypography.bodySmall,
                        color = LocalDesignColorTokens.current.textSecondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                if (findOpen && !editor.readOnly) {
                    FindReplacePanel(
                        text = editor.current,
                        replacement = replacement,
                        onReplacementChange = { replacement = it },
                        onReplaceAll = { query, newValue ->
                            if (query.isNotEmpty()) {
                                onChange(editor.current.replace(query, newValue))
                            }
                        },
                        onClose = { findOpen = false },
                    )
                }
                OutlinedTextField(
                    value = editor.current,
                    onValueChange = onChange,
                    readOnly = editor.readOnly,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, color = LocalDesignColorTokens.current.textPrimary),
                    shape = com.dorai.ai.ui.DoraiShapes.card,
                    colors = com.dorai.ai.ui.outlineTextFieldColors(),
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (!editor.readOnly) {
                        TextButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.handCursor(),
                        ) {
                            Text(stringResource(Res.string.workspace_editor_undo))
                        }
                        TextButton(
                            onClick = { findOpen = !findOpen },
                            modifier = Modifier.handCursor(),
                        ) {
                            Text(
                                if (findOpen) {
                                    stringResource(Res.string.find_replace_toggle_hide)
                                } else {
                                    stringResource(Res.string.find_replace_toggle_show)
                                },
                            )
                        }
                    }
                    TextButton(
                        onClick = { onOpenExternal(editor.path) },
                        modifier = Modifier.handCursor(),
                    ) {
                        Text(stringResource(Res.string.sandbox_files_editor_open_externally))
                    }
                    if (!editor.readOnly) {
                        TextButton(
                            onClick = onSave,
                            enabled = editor.dirty,
                            modifier = Modifier.handCursor(),
                        ) {
                            Text(stringResource(Res.string.sandbox_files_editor_save))
                        }
                    }
                }
            }
        }
    }
}

/**
 * The editor's fallback surface. [onLoadAsText] is null when there is no safe way to
 * show the bytes, which drops the button rather than offering one that cannot work.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnopenableFile(
    message: String,
    path: String,
    onOpenExternal: (String) -> Unit,
    onLoadAsText: ((String) -> Unit)?,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.weight(1f))
        Text(
            message,
            style = DoraiTypography.bodyMedium,
            color = LocalDesignColorTokens.current.textSecondary,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { onOpenExternal(path) }, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_editor_open_externally))
            }
            if (onLoadAsText != null) {
                TextButton(onClick = { onLoadAsText(path) }, modifier = Modifier.handCursor()) {
                    Text(stringResource(Res.string.sandbox_files_editor_force_open_as_text))
                }
            }
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun DeleteConfirmDialog(
    entry: SandboxFileEntry,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sandbox_files_delete_title, entry.name)) },
        text = {
            val messageRes = if (entry.isDirectory) {
                Res.string.sandbox_files_delete_message_directory
            } else {
                Res.string.sandbox_files_delete_message_file
            }
            Text(stringResource(messageRes))
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_dialog_cancel))
            }
        },
    )
}

@Composable
private fun RenameDialog(
    state: RenameState,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.sandbox_files_rename_title)) },
        text = {
            OutlinedTextField(
                value = state.input,
                onValueChange = onValueChange,
                singleLine = true,
                label = { Text(stringResource(Res.string.sandbox_files_rename_label)) },
                isError = state.error != null,
                supportingText = state.error?.let { res -> { Text(stringResource(res)) } },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onConfirm() }),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_rename_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.handCursor()) {
                Text(stringResource(Res.string.sandbox_files_dialog_cancel_rename))
            }
        },
    )
}
