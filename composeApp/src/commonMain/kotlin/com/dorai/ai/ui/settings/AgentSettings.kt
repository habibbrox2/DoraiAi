@file:OptIn(ExperimentalMaterial3Api::class)

package com.dorai.ai.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dorai.ai.data.HeartbeatLogEntry
import com.dorai.ai.data.MemoryEntry
import com.dorai.ai.data.ScheduledTask
import com.dorai.ai.data.TaskStatus
import com.dorai.ai.data.TaskTrigger
import com.dorai.ai.isPlatformMobile
import com.dorai.ai.ui.AccentPrimary
import com.dorai.ai.ui.DangerAlert
import com.dorai.ai.ui.DoraiOutlinedTextField
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.components.SettingsListItem
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.icons.Replay
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.action_delete
import dorai.composeapp.generated.resources.default_soul
import dorai.composeapp.generated.resources.execution_log_status_fail
import dorai.composeapp.generated.resources.execution_log_status_ok
import dorai.composeapp.generated.resources.settings_agent_memory
import dorai.composeapp.generated.resources.settings_agent_notifications
import dorai.composeapp.generated.resources.settings_agent_tasks
import dorai.composeapp.generated.resources.settings_chars_used
import dorai.composeapp.generated.resources.settings_heartbeat_recent
import dorai.composeapp.generated.resources.settings_memories
import dorai.composeapp.generated.resources.settings_memories_all_title
import dorai.composeapp.generated.resources.settings_memories_delete
import dorai.composeapp.generated.resources.settings_memories_delete_confirm
import dorai.composeapp.generated.resources.settings_memories_delete_title
import dorai.composeapp.generated.resources.settings_memories_description
import dorai.composeapp.generated.resources.settings_memories_edit_cancel
import dorai.composeapp.generated.resources.settings_memories_edit_save
import dorai.composeapp.generated.resources.settings_memories_edit_title
import dorai.composeapp.generated.resources.settings_memories_empty
import dorai.composeapp.generated.resources.settings_memories_show_all
import dorai.composeapp.generated.resources.settings_memory_instructions
import dorai.composeapp.generated.resources.settings_memory_instructions_description
import dorai.composeapp.generated.resources.settings_memory_instructions_placeholder
import dorai.composeapp.generated.resources.settings_memory_instructions_save
import dorai.composeapp.generated.resources.settings_scheduled_tasks
import dorai.composeapp.generated.resources.settings_scheduled_tasks_cancel
import dorai.composeapp.generated.resources.settings_scheduled_tasks_delete_confirm
import dorai.composeapp.generated.resources.settings_scheduled_tasks_delete_title
import dorai.composeapp.generated.resources.settings_scheduled_tasks_description
import dorai.composeapp.generated.resources.settings_scheduled_tasks_empty
import dorai.composeapp.generated.resources.settings_soul
import dorai.composeapp.generated.resources.settings_soul_description
import dorai.composeapp.generated.resources.settings_soul_reset
import dorai.composeapp.generated.resources.settings_soul_reset_cancel
import dorai.composeapp.generated.resources.settings_soul_reset_confirm
import dorai.composeapp.generated.resources.settings_soul_save
import dorai.composeapp.generated.resources.settings_task_datetime_format
import dorai.composeapp.generated.resources.settings_task_details_consecutive_failures
import dorai.composeapp.generated.resources.settings_task_details_created
import dorai.composeapp.generated.resources.settings_task_details_last_result
import dorai.composeapp.generated.resources.settings_task_details_next_run
import dorai.composeapp.generated.resources.settings_task_details_no_heartbeat_runs
import dorai.composeapp.generated.resources.settings_task_details_no_runs
import dorai.composeapp.generated.resources.settings_task_details_on_every_heartbeat
import dorai.composeapp.generated.resources.settings_task_details_schedule
import dorai.composeapp.generated.resources.settings_task_details_scheduled_for
import dorai.composeapp.generated.resources.settings_task_details_status
import dorai.composeapp.generated.resources.settings_task_details_trigger
import dorai.composeapp.generated.resources.settings_task_schedule_cron_fallback
import dorai.composeapp.generated.resources.settings_task_status_completed
import dorai.composeapp.generated.resources.settings_task_status_pending
import dorai.composeapp.generated.resources.settings_task_trigger_cron
import dorai.composeapp.generated.resources.settings_task_trigger_heartbeat
import dorai.composeapp.generated.resources.settings_task_trigger_time
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource

@Composable
private fun AgentSectionHeading(text: String) {
    SettingsDetailSectionHeading(text = text)
}

@Composable
internal fun AgentContent(uiState: SettingsUiState, actions: SettingsActions) {
    StaggeredSettingsColumns(
        start = {
            AgentSectionHeading(stringResource(Res.string.settings_agent_memory))
            SettingsCard {
                SoulEditor(
                    soulText = uiState.soulText,
                    onSaveSoul = actions.onSaveSoul,
                )
            }
            AgentSectionHeading(stringResource(Res.string.settings_agent_tasks))
            SettingsCard {
                ScheduledTaskList(
                    tasks = uiState.scheduledTasks,
                    heartbeatLog = uiState.heartbeatLog,
                    onCancelTask = actions.onCancelTask,
                    isSchedulingEnabled = uiState.isSchedulingEnabled,
                    onToggleScheduling = actions.onToggleScheduling,
                )
            }
            SettingsCard {
                MemoryList(
                    memories = uiState.memories,
                    onDeleteMemory = actions.onDeleteMemory,
                    onUpdateMemory = actions.onUpdateMemory,
                    isMemoryEnabled = uiState.isMemoryEnabled,
                    onToggleMemory = actions.onToggleMemory,
                )
            }
            SettingsCard {
                MemoryInstructionsEditor(
                    instructions = uiState.memoryInstructions,
                    onSaveInstructions = actions.onChangeMemoryInstructions,
                )
            }
        },
        end = {
            AgentSectionHeading(stringResource(Res.string.settings_agent_notifications))
            SettingsCard {
                HeartbeatSection(
                    isHeartbeatEnabled = uiState.isHeartbeatEnabled,
                    heartbeatIntervalMinutes = uiState.heartbeatIntervalMinutes,
                    activeHoursStart = uiState.heartbeatActiveHoursStart,
                    activeHoursEnd = uiState.heartbeatActiveHoursEnd,
                    heartbeatPrompt = uiState.heartbeatPrompt,
                    heartbeatLog = uiState.heartbeatLog,
                    heartbeatServiceEntries = uiState.heartbeatServiceEntries,
                    heartbeatSelectedInstanceId = uiState.heartbeatSelectedInstanceId,
                    isRefreshing = uiState.isRefreshingHeartbeat,
                    onToggleHeartbeat = actions.onToggleHeartbeat,
                    onChangeInterval = actions.onChangeHeartbeatInterval,
                    onChangeActiveHours = actions.onChangeHeartbeatActiveHours,
                    onSaveHeartbeatPrompt = actions.onSaveHeartbeatPrompt,
                    onChangeHeartbeatService = actions.onChangeHeartbeatService,
                    onRefresh = actions.onRefreshHeartbeat,
                )
            }
            if (isPlatformMobile) {
                FirebaseAlertsCard(
                    enabled = uiState.isFirebaseAlertsEnabled,
                    onToggleEnabled = actions.onToggleFirebaseAlerts,
                    deviceToken = uiState.fcmDeviceToken,
                    projectId = uiState.firebaseProjectId,
                    apiKey = uiState.firebaseApiKey,
                    onChangeProjectId = actions.onChangeFirebaseProjectId,
                    onChangeApiKey = actions.onChangeFirebaseApiKey,
                    onSendTestAlert = actions.onSendTestAlert,
                    isSending = uiState.isSendingTestAlert,
                    testResult = uiState.testAlertResult,
                )
            }
            if (uiState.showEmailToggle) {
                SettingsCard {
                    EmailSection(
                        isEmailEnabled = uiState.isEmailEnabled,
                        emailAccounts = uiState.emailAccounts,
                        pollIntervalMinutes = uiState.emailPollIntervalMinutes,
                        pendingCount = uiState.emailPendingCount,
                        syncStates = uiState.emailSyncStates,
                        refreshingAccountIds = uiState.refreshingEmailAccountIds,
                        onToggleEmail = actions.onToggleEmail,
                        onRemoveAccount = actions.onRemoveEmailAccount,
                        onChangePollInterval = actions.onChangeEmailPollInterval,
                        onRefreshAccount = actions.onRefreshEmailAccount,
                    )
                }
            }
            if (uiState.showSmsSection) {
                SettingsCard {
                    SmsSection(
                        isSmsEnabled = uiState.isSmsEnabled,
                        permissionGranted = uiState.smsPermissionGranted,
                        pollIntervalMinutes = uiState.smsPollIntervalMinutes,
                        pendingCount = uiState.smsPendingCount,
                        syncState = uiState.smsSyncState,
                        isRefreshing = uiState.isRefreshingSms,
                        isSmsSendEnabled = uiState.isSmsSendEnabled,
                        sendPermissionGranted = uiState.smsSendPermissionGranted,
                        onToggleSms = actions.onToggleSms,
                        onChangePollInterval = actions.onChangeSmsPollInterval,
                        onRefresh = actions.onRefreshSms,
                        onToggleSmsSend = actions.onToggleSmsSend,
                    )
                }
            }
            if (uiState.showNotificationsSection) {
                SettingsCard {
                    NotificationsSection(
                        isEnabled = uiState.isNotificationsEnabled,
                        accessGranted = uiState.notificationListenerAccessGranted,
                        listenerBound = uiState.notificationListenerBound,
                        pendingCount = uiState.notificationPendingCount,
                        onToggle = actions.onToggleNotifications,
                        onOpenAccessSettings = actions.onOpenNotificationListenerSettings,
                        onClearPending = actions.onClearPendingNotifications,
                    )
                }
            }
        },
    )
}

@Composable
private fun SoulEditor(
    soulText: String,
    onSaveSoul: (String) -> Unit,
) {
    val localizedDefault = stringResource(Res.string.default_soul)
    var editedText by remember(soulText) { mutableStateOf(soulText.ifEmpty { localizedDefault }) }
    val hasChanges = editedText != soulText
    val maxChars = 4000

    var showResetDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.settings_soul),
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (soulText.isNotEmpty()) {
                IconButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.handCursor(),
                ) {
                    Icon(
                        imageVector = Icons.Default.Replay,
                        contentDescription = stringResource(Res.string.settings_soul_reset),
                        tint = LocalDesignColorTokens.current.textSecondary,
                    )
                }
            }
        }
        Text(
            text = stringResource(Res.string.settings_soul_description),
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
        )
        Spacer(Modifier.height(12.dp))

        DoraiOutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = editedText,
            onValueChange = { if (it.length <= maxChars) editedText = it },
            minLines = 8,
            maxLines = 8,
            label = {
                Text(
                    stringResource(Res.string.settings_soul),
                    color = LocalDesignColorTokens.current.textPrimary,
                )
            },
        )

        // F10: labeled counter instead of bare numbers.
        Text(
            text = stringResource(Res.string.settings_chars_used, editedText.length, maxChars),
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.End,
        )

        if (hasChanges) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onSaveSoul(editedText.trim()) },
                modifier = Modifier.align(CenterHorizontally).handCursor(),
            ) {
                Text(stringResource(Res.string.settings_soul_save))
            }
        }
    }

    if (showResetDialog) {
        SettingsConfirmationDialog(
            title = stringResource(Res.string.settings_soul_reset),
            message = stringResource(Res.string.settings_soul_reset_confirm),
            confirmLabel = stringResource(Res.string.settings_soul_reset),
            dismissLabel = stringResource(Res.string.settings_soul_reset_cancel),
            onConfirm = {
                showResetDialog = false
                onSaveSoul("")
                editedText = localizedDefault
            },
            onDismiss = { showResetDialog = false },
        )
    }
}

@Composable
private fun MemoryInstructionsEditor(
    instructions: String,
    onSaveInstructions: (String) -> Unit,
) {
    var editedInstructions by remember(instructions) { mutableStateOf(instructions) }
    val hasChanges = editedInstructions != instructions
    val maxChars = 5000

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.settings_memory_instructions),
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = stringResource(Res.string.settings_memory_instructions_description),
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
        )
        Spacer(Modifier.height(12.dp))

        DoraiOutlinedTextField(
            modifier = Modifier.fillMaxWidth(),
            value = editedInstructions,
            onValueChange = { if (it.length <= maxChars) editedInstructions = it },
            minLines = 6,
            maxLines = 8,
            label = {
                Text(
                    stringResource(Res.string.settings_memory_instructions),
                    color = LocalDesignColorTokens.current.textPrimary,
                )
            },
            placeholder = {
                Text(
                    stringResource(Res.string.settings_memory_instructions_placeholder),
                    color = LocalDesignColorTokens.current.textSecondary,
                )
            },
        )

        // F10: labeled counter instead of bare numbers.
        Text(
            text = stringResource(Res.string.settings_chars_used, editedInstructions.length, maxChars),
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.End,
        )

        if (hasChanges) {
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { onSaveInstructions(editedInstructions.trim()) },
                modifier = Modifier.align(CenterHorizontally).handCursor(),
            ) {
                Text(stringResource(Res.string.settings_memory_instructions_save))
            }
        }
    }
}

@Composable
private fun MemoryList(
    memories: ImmutableList<MemoryEntry>,
    onDeleteMemory: (String) -> Unit,
    onUpdateMemory: (String, String) -> Unit,
    isMemoryEnabled: Boolean,
    onToggleMemory: (Boolean) -> Unit,
) {
    var showAllDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryEntry?>(null) }
    var showMemoryDeleteConfirm by remember { mutableStateOf(false) }
    var memoryToDelete by remember { mutableStateOf<String?>(null) }

    val sortedMemories = remember(memories) {
        memories.sortedByDescending { it.updatedAt }.toImmutableList()
    }
    val previewMemories = remember(sortedMemories) { sortedMemories.take(5).toImmutableList() }

    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_memories),
            description = stringResource(Res.string.settings_memories_description),
            checked = isMemoryEnabled,
            onCheckedChange = onToggleMemory,
        )
        Spacer(Modifier.height(12.dp))

        if (isMemoryEnabled) {
            if (sortedMemories.isEmpty()) {
                SettingsEmptyState(
                    message = stringResource(Res.string.settings_memories_empty),
                )
            } else {
                previewMemories.forEach { memory ->
                    SettingsListItem(
                        title = memory.key,
                        subtitle = memory.content,
                        onDelete = {
                            memoryToDelete = memory.key
                            showMemoryDeleteConfirm = true
                        },
                        deleteContentDescription = stringResource(Res.string.settings_memories_delete),
                        subtitleMaxLines = 3,
                        onClick = { editingMemory = memory },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (sortedMemories.size > previewMemories.size) {
                    OutlinedButton(
                        onClick = { showAllDialog = true },
                        modifier = Modifier.align(CenterHorizontally).handCursor(),
                    ) {
                        Text(stringResource(Res.string.settings_memories_show_all, sortedMemories.size))
                    }
                }
            }
        }
    }

    if (showAllDialog) {
        AllMemoriesSheet(
            memories = sortedMemories,
            onDismiss = { showAllDialog = false },
            onDeleteMemory = onDeleteMemory,
            onEditMemory = { editingMemory = it },
        )
    }

    editingMemory?.let { memory ->
        EditMemorySheet(
            memory = memory,
            onDismiss = { editingMemory = null },
            onSave = { newContent ->
                onUpdateMemory(memory.key, newContent)
                editingMemory = null
            },
        )
    }

    if (showMemoryDeleteConfirm) {
        SettingsConfirmationDialog(
            title = stringResource(Res.string.settings_memories_delete_title),
            message = stringResource(Res.string.settings_memories_delete_confirm),
            confirmLabel = stringResource(Res.string.action_delete),
            onConfirm = {
                showMemoryDeleteConfirm = false
                memoryToDelete?.let { onDeleteMemory(it) }
                memoryToDelete = null
            },
            onDismiss = {
                showMemoryDeleteConfirm = false
                memoryToDelete = null
            },
        )
    }
}

@Composable
private fun AllMemoriesSheet(
    memories: ImmutableList<MemoryEntry>,
    onDismiss: () -> Unit,
    onDeleteMemory: (String) -> Unit,
    onEditMemory: (MemoryEntry) -> Unit,
) {
    var showMemoryDeleteConfirm by remember { mutableStateOf(false) }
    var memoryToDelete by remember { mutableStateOf<String?>(null) }
    val deleteContentDescription = stringResource(Res.string.settings_memories_delete)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .settingsSheetKeys(onDismiss)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_memories_all_title),
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(12.dp))
            memories.forEach { memory ->
                SettingsListItem(
                    title = memory.key,
                    subtitle = memory.content,
                    onDelete = {
                        memoryToDelete = memory.key
                        showMemoryDeleteConfirm = true
                    },
                    deleteContentDescription = deleteContentDescription,
                    subtitleMaxLines = 3,
                    onClick = { onEditMemory(memory) },
                )
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(8.dp))
        }

        if (showMemoryDeleteConfirm) {
            SettingsConfirmationDialog(
                title = stringResource(Res.string.settings_memories_delete_title),
                message = stringResource(Res.string.settings_memories_delete_confirm),
                confirmLabel = stringResource(Res.string.action_delete),
                onConfirm = {
                    showMemoryDeleteConfirm = false
                    memoryToDelete?.let { onDeleteMemory(it) }
                    memoryToDelete = null
                },
                onDismiss = {
                    showMemoryDeleteConfirm = false
                    memoryToDelete = null
                },
            )
        }
    }
}

@Composable
private fun EditMemorySheet(
    memory: MemoryEntry,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var content by remember(memory.key) { mutableStateOf(memory.content) }
    val hasChanges = content != memory.content && content.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .settingsSheetKeys(onDismiss)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = stringResource(Res.string.settings_memories_edit_title),
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = memory.key,
                style = DoraiTypography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(8.dp))
            DoraiOutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = content,
                onValueChange = { content = it },
                minLines = 4,
                maxLines = 10,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_memories_edit_cancel))
                }
                Spacer(Modifier.width(8.dp))
                TextButton(
                    onClick = { onSave(content.trim()) },
                    enabled = hasChanges,
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_memories_edit_save))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ScheduledTaskList(
    tasks: ImmutableList<ScheduledTask>,
    heartbeatLog: ImmutableList<HeartbeatLogEntry>,
    onCancelTask: (String) -> Unit,
    isSchedulingEnabled: Boolean,
    onToggleScheduling: (Boolean) -> Unit,
) {
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var showTaskDeleteConfirm by remember { mutableStateOf(false) }
    var taskToDelete by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_scheduled_tasks),
            description = stringResource(Res.string.settings_scheduled_tasks_description),
            checked = isSchedulingEnabled,
            onCheckedChange = onToggleScheduling,
        )
        Spacer(Modifier.height(12.dp))

        val onEveryHeartbeat = stringResource(Res.string.settings_task_details_on_every_heartbeat)
        if (isSchedulingEnabled) {
            if (tasks.isEmpty()) {
                SettingsEmptyState(
                    message = stringResource(Res.string.settings_scheduled_tasks_empty),
                )
            } else {
                tasks.forEach { task ->
                    val statusLabel = taskStatusLabel(task.status)
                    val subtitle = when (task.trigger) {
                        TaskTrigger.HEARTBEAT -> "$statusLabel - $onEveryHeartbeat"

                        TaskTrigger.CRON -> {
                            val cronDesc = task.cron?.let { describeCron(it) }
                                ?: stringResource(Res.string.settings_task_schedule_cron_fallback)
                            "$statusLabel - $cronDesc"
                        }

                        TaskTrigger.TIME -> "$statusLabel - ${formatTaskInstant(task.scheduledAtEpochMs)}"
                    }
                    SettingsListItem(
                        title = task.description,
                        subtitle = subtitle,
                        onClick = { selectedTaskId = task.id },
                        onDelete = {
                            taskToDelete = task.id
                            showTaskDeleteConfirm = true
                        },
                        deleteContentDescription = stringResource(Res.string.settings_scheduled_tasks_cancel),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }

    val selectedTask = selectedTaskId?.let { id -> tasks.firstOrNull { it.id == id } }
    if (selectedTask != null) {
        TaskDetailsSheet(
            task = selectedTask,
            heartbeatLog = heartbeatLog,
            onDismiss = { selectedTaskId = null },
        )
    }

    if (showTaskDeleteConfirm) {
        SettingsConfirmationDialog(
            title = stringResource(Res.string.settings_scheduled_tasks_delete_title),
            message = stringResource(Res.string.settings_scheduled_tasks_delete_confirm),
            confirmLabel = stringResource(Res.string.action_delete),
            onConfirm = {
                showTaskDeleteConfirm = false
                taskToDelete?.let { onCancelTask(it) }
                taskToDelete = null
            },
            onDismiss = {
                showTaskDeleteConfirm = false
                taskToDelete = null
            },
        )
    }
}

@Composable
private fun TaskDetailsSheet(
    task: ScheduledTask,
    heartbeatLog: ImmutableList<HeartbeatLogEntry>,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .settingsSheetKeys(onDismiss)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = task.description,
                style = DoraiTypography.titleMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(12.dp))

            TaskDetailRow(
                label = stringResource(Res.string.settings_task_details_trigger),
                value = taskTriggerLabel(task.trigger),
            )
            TaskDetailRow(
                label = stringResource(Res.string.settings_task_details_status),
                value = taskStatusLabel(task.status),
            )
            when (task.trigger) {
                TaskTrigger.TIME -> TaskDetailRow(
                    label = stringResource(Res.string.settings_task_details_scheduled_for),
                    value = formatTaskInstant(task.scheduledAtEpochMs),
                )

                TaskTrigger.CRON -> {
                    TaskDetailRow(
                        label = stringResource(Res.string.settings_task_details_schedule),
                        value = task.cron?.let { describeCron(it) }
                            ?: stringResource(Res.string.settings_task_schedule_cron_fallback),
                    )
                    TaskDetailRow(
                        label = stringResource(Res.string.settings_task_details_next_run),
                        value = formatTaskInstant(task.scheduledAtEpochMs),
                    )
                }

                TaskTrigger.HEARTBEAT -> TaskDetailRow(
                    label = stringResource(Res.string.settings_task_details_schedule),
                    value = stringResource(Res.string.settings_task_details_on_every_heartbeat),
                )
            }
            TaskDetailRow(
                label = stringResource(Res.string.settings_task_details_created),
                value = formatTaskInstant(task.createdAtEpochMs),
            )
            if (task.consecutiveFailures > 0) {
                TaskDetailRow(
                    label = stringResource(Res.string.settings_task_details_consecutive_failures),
                    value = task.consecutiveFailures.toString(),
                )
            }
            // The scheduler stores its retry/backoff phrasing in `lastResult` ("Failed at ...:
            // ... (retry after 120s backoff)"). Surface it so the user can see what the
            // scheduler is going to do next, not just what already happened.
            task.lastResult?.takeIf { it.isNotBlank() }?.let { result ->
                TaskDetailRow(
                    label = stringResource(Res.string.settings_task_details_last_result),
                    value = result,
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(Res.string.settings_heartbeat_recent),
                style = DoraiTypography.labelMedium,
                color = LocalDesignColorTokens.current.textPrimary,
            )
            Spacer(Modifier.height(4.dp))

            if (task.trigger == TaskTrigger.HEARTBEAT) {
                // Heartbeat additions don't carry their own log — they fire as part of every
                // heartbeat run, so the heartbeat-wide log is the right surface.
                if (heartbeatLog.isEmpty()) {
                    EmptyLogText(stringResource(Res.string.settings_task_details_no_heartbeat_runs))
                } else {
                    heartbeatLog.forEach { entry ->
                        ExecutionLogRow(
                            success = entry.success,
                            timestampEpochMs = entry.timestampEpochMs,
                            message = entry.error,
                        )
                    }
                }
            } else {
                if (task.recentExecutions.isEmpty()) {
                    EmptyLogText(stringResource(Res.string.settings_task_details_no_runs))
                } else {
                    task.recentExecutions.forEach { entry ->
                        ExecutionLogRow(
                            success = entry.success,
                            timestampEpochMs = entry.timestampEpochMs,
                            message = entry.message,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TaskDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
    ) {
        // The label column is sized in dp for a fixed amount of text, so it has to
        // track the font scale; the value needs a weight or it overflows the row.
        Text(
            text = label,
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textSecondary,
            modifier = Modifier.width(140.dp * LocalDensity.current.fontScale),
        )
        Text(
            text = value,
            style = DoraiTypography.bodySmall,
            color = LocalDesignColorTokens.current.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ExecutionLogRow(success: Boolean, timestampEpochMs: Long, message: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = if (success) stringResource(Res.string.execution_log_status_ok) else stringResource(Res.string.execution_log_status_fail),
            style = DoraiTypography.labelSmall,
            color = if (success) AccentPrimary else DangerAlert,
            modifier = Modifier.widthIn(min = 36.dp * LocalDensity.current.fontScale),
        )
        Column {
            Text(
                text = formatTaskInstant(timestampEpochMs),
                style = DoraiTypography.bodySmall,
                color = LocalDesignColorTokens.current.textSecondary,
            )
            if (!message.isNullOrBlank()) {
                Text(
                    text = message,
                    style = DoraiTypography.labelSmall,
                    color = if (success) LocalDesignColorTokens.current.textSecondary else DangerAlert,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun EmptyLogText(text: String) {
    Text(
        text = text,
        style = DoraiTypography.bodySmall,
        color = LocalDesignColorTokens.current.textSecondary,
    )
}

@Composable
private fun taskTriggerLabel(trigger: TaskTrigger): String = stringResource(
    when (trigger) {
        TaskTrigger.TIME -> Res.string.settings_task_trigger_time
        TaskTrigger.CRON -> Res.string.settings_task_trigger_cron
        TaskTrigger.HEARTBEAT -> Res.string.settings_task_trigger_heartbeat
    },
)

@Composable
private fun taskStatusLabel(status: TaskStatus): String = stringResource(
    when (status) {
        TaskStatus.PENDING -> Res.string.settings_task_status_pending
        TaskStatus.COMPLETED -> Res.string.settings_task_status_completed
    },
)

@Composable
private fun formatTaskInstant(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(epochMs)
    val local = instant.toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    return stringResource(
        Res.string.settings_task_datetime_format,
        local.day.toString(),
        local.monthNumber.toString(),
        local.year.toString(),
        local.hour.toString().padStart(2, '0'),
        local.minute.toString().padStart(2, '0'),
    )
}
