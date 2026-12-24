@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.dorai.ai.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterHorizontally
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dorai.ai.data.EmailAccount
import com.dorai.ai.data.EmailSyncState
import com.dorai.ai.data.HeartbeatLogEntry
import com.dorai.ai.data.ServiceEntry
import com.dorai.ai.data.SmsSyncState
import com.dorai.ai.ui.AccentPrimary
import com.dorai.ai.ui.DangerAlert
import com.dorai.ai.ui.DoraiOutlinedTextField
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.SurfaceRaised
import com.dorai.ai.ui.components.DoraiRangeSlider
import com.dorai.ai.ui.components.DoraiSlider
import com.dorai.ai.ui.components.RefreshIconButton
import com.dorai.ai.ui.components.SettingsListItem
import com.dorai.ai.ui.components.v2.ActionButton
import com.dorai.ai.ui.components.v2.ActionButtonVariant
import com.dorai.ai.ui.components.v2.ErrorLogItem
import com.dorai.ai.ui.components.v2.StatusChip
import com.dorai.ai.ui.components.v2.StatusType
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.a11y_permission_required
import dorai.composeapp.generated.resources.chat_action_copied
import dorai.composeapp.generated.resources.duration_unit_hours
import dorai.composeapp.generated.resources.duration_unit_minutes
import dorai.composeapp.generated.resources.settings_datetime_format
import dorai.composeapp.generated.resources.time_format_hm
import dorai.composeapp.generated.resources.cron_daily_at
import dorai.composeapp.generated.resources.cron_day_friday
import dorai.composeapp.generated.resources.cron_day_monday
import dorai.composeapp.generated.resources.cron_day_saturday
import dorai.composeapp.generated.resources.cron_day_sunday
import dorai.composeapp.generated.resources.cron_day_thursday
import dorai.composeapp.generated.resources.cron_day_tuesday
import dorai.composeapp.generated.resources.cron_day_wednesday
import dorai.composeapp.generated.resources.cron_monthly_on_day
import dorai.composeapp.generated.resources.cron_weekly_at
import dorai.composeapp.generated.resources.error_hint_model_not_found
import dorai.composeapp.generated.resources.error_hint_timeout
import dorai.composeapp.generated.resources.execution_log_status_fail
import dorai.composeapp.generated.resources.execution_log_status_ok
import dorai.composeapp.generated.resources.relative_time_days
import dorai.composeapp.generated.resources.relative_time_hours
import dorai.composeapp.generated.resources.relative_time_just_now
import dorai.composeapp.generated.resources.relative_time_minutes
import dorai.composeapp.generated.resources.settings_chars_used
import dorai.composeapp.generated.resources.settings_email
import dorai.composeapp.generated.resources.settings_email_connect
import dorai.composeapp.generated.resources.settings_email_description
import dorai.composeapp.generated.resources.settings_email_empty
import dorai.composeapp.generated.resources.settings_email_last_poll
import dorai.composeapp.generated.resources.settings_email_poll_failed
import dorai.composeapp.generated.resources.settings_email_poll_interval
import dorai.composeapp.generated.resources.settings_email_poll_never
import dorai.composeapp.generated.resources.settings_email_queued
import dorai.composeapp.generated.resources.settings_email_refresh
import dorai.composeapp.generated.resources.settings_email_remove
import dorai.composeapp.generated.resources.settings_heartbeat
import dorai.composeapp.generated.resources.settings_heartbeat_active_hours
import dorai.composeapp.generated.resources.settings_heartbeat_default_prompt
import dorai.composeapp.generated.resources.settings_heartbeat_description
import dorai.composeapp.generated.resources.settings_heartbeat_error_failed
import dorai.composeapp.generated.resources.settings_heartbeat_error_no_service
import dorai.composeapp.generated.resources.settings_heartbeat_error_not_found
import dorai.composeapp.generated.resources.settings_heartbeat_error_timeout
import dorai.composeapp.generated.resources.settings_heartbeat_error_unknown
import dorai.composeapp.generated.resources.settings_heartbeat_interval
import dorai.composeapp.generated.resources.settings_heartbeat_model
import dorai.composeapp.generated.resources.settings_heartbeat_model_default
import dorai.composeapp.generated.resources.settings_heartbeat_prompt_label
import dorai.composeapp.generated.resources.settings_heartbeat_recent
import dorai.composeapp.generated.resources.settings_heartbeat_refresh
import dorai.composeapp.generated.resources.settings_heartbeat_reset_confirm
import dorai.composeapp.generated.resources.settings_notifications_access_button
import dorai.composeapp.generated.resources.settings_notifications_access_required
import dorai.composeapp.generated.resources.settings_notifications_clear_queue
import dorai.composeapp.generated.resources.settings_notifications_clear_confirm_action
import dorai.composeapp.generated.resources.settings_notifications_clear_confirm_message
import dorai.composeapp.generated.resources.settings_notifications_clear_confirm_title
import dorai.composeapp.generated.resources.settings_notifications_description
import dorai.composeapp.generated.resources.settings_notifications_label
import dorai.composeapp.generated.resources.settings_notifications_listener_bound
import dorai.composeapp.generated.resources.settings_notifications_listener_disconnected
import dorai.composeapp.generated.resources.settings_notifications_manage_apps
import dorai.composeapp.generated.resources.settings_notifications_queued
import dorai.composeapp.generated.resources.settings_sms_description
import dorai.composeapp.generated.resources.settings_sms_last_poll
import dorai.composeapp.generated.resources.settings_sms_permission_button
import dorai.composeapp.generated.resources.settings_sms_permission_required
import dorai.composeapp.generated.resources.settings_sms_poll_failed
import dorai.composeapp.generated.resources.settings_sms_poll_interval
import dorai.composeapp.generated.resources.settings_sms_queued
import dorai.composeapp.generated.resources.settings_sms_read_label
import dorai.composeapp.generated.resources.settings_sms_refresh
import dorai.composeapp.generated.resources.settings_sms_send_description
import dorai.composeapp.generated.resources.settings_sms_send_label
import dorai.composeapp.generated.resources.settings_sms_send_permission_required
import dorai.composeapp.generated.resources.settings_soul_reset
import dorai.composeapp.generated.resources.settings_soul_reset_cancel
import dorai.composeapp.generated.resources.settings_soul_save
import dorai.composeapp.generated.resources.status_invalid_api_key
import dorai.composeapp.generated.resources.status_quota_exhausted
import dorai.composeapp.generated.resources.status_rate_limited
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.Instant
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import kotlin.math.roundToInt
import kotlin.time.Clock

@Composable
internal fun HeartbeatSection(
    isHeartbeatEnabled: Boolean,
    heartbeatIntervalMinutes: Int,
    activeHoursStart: Int,
    activeHoursEnd: Int,
    heartbeatPrompt: String,
    heartbeatLog: ImmutableList<HeartbeatLogEntry>,
    heartbeatServiceEntries: ImmutableList<ServiceEntry>,
    heartbeatSelectedInstanceId: String?,
    isRefreshing: Boolean,
    onToggleHeartbeat: (Boolean) -> Unit,
    onChangeInterval: (Int) -> Unit,
    onChangeActiveHours: (Int, Int) -> Unit,
    onSaveHeartbeatPrompt: (String) -> Unit,
    onChangeHeartbeatService: (String?) -> Unit,
    onRefresh: () -> Unit,
) {
    val defaultPrompt = stringResource(Res.string.settings_heartbeat_default_prompt)
    val displayText = heartbeatPrompt.ifEmpty { defaultPrompt }
    var editedText by remember(displayText) { mutableStateOf(displayText) }
    val hasChanges = editedText != displayText
    val maxChars = 4000

    var showResetDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_heartbeat),
            description = stringResource(Res.string.settings_heartbeat_description, heartbeatIntervalMinutes),
            checked = isHeartbeatEnabled,
            onCheckedChange = onToggleHeartbeat,
            actions = {
                if (heartbeatPrompt.isNotEmpty()) {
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
            },
        )

        if (isHeartbeatEnabled) {
            Spacer(Modifier.height(12.dp))

            val minutesUnit = stringResource(Res.string.duration_unit_minutes)
            val hoursUnit = stringResource(Res.string.duration_unit_hours)
            PresetSlider(
                currentValue = heartbeatIntervalMinutes,
                presets = persistentListOf(5, 10, 15, 30, 45, 60, 120, 240),
                fallbackIndex = 2,
                label = { stringResource(Res.string.settings_heartbeat_interval) },
                formatValue = { minutes ->
                    if (minutes < 60) "$minutes$minutesUnit" else "${minutes / 60}$hoursUnit"
                },
                onValueChanged = onChangeInterval,
            )

            Spacer(Modifier.height(12.dp))

            var activeStart by remember(activeHoursStart) { mutableStateOf(activeHoursStart.toFloat()) }
            var activeEnd by remember(activeHoursEnd) { mutableStateOf(activeHoursEnd.toFloat()) }
            val startHour = activeStart.roundToInt() % 24
            val endHour = activeEnd.roundToInt() % 24
            val startDisplay = stringResource(Res.string.time_format_hm, startHour.toString().padStart(2, '0'), "00")
            val endDisplay = stringResource(Res.string.time_format_hm, endHour.toString().padStart(2, '0'), "00")

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.settings_heartbeat_active_hours),
                    modifier = Modifier.weight(1f),
                    style = DoraiTypography.labelMedium,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "$startDisplay – $endDisplay",
                    style = DoraiTypography.labelLarge,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
            }
            DoraiRangeSlider(
                value = activeStart..activeEnd,
                onValueChange = { range ->
                    activeStart = range.start
                    activeEnd = range.endInclusive
                },
                onValueChangeFinished = {
                    onChangeActiveHours(activeStart.roundToInt(), activeEnd.roundToInt())
                },
                valueRange = 0f..24f,
                steps = 23,
            )

            if (heartbeatServiceEntries.size > 1) {
                Spacer(Modifier.height(12.dp))

                Text(
                    text = stringResource(Res.string.settings_heartbeat_model),
                    style = DoraiTypography.labelMedium,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
                Spacer(Modifier.height(4.dp))

                var modelExpanded by remember { mutableStateOf(false) }
                val selectedEntry = heartbeatServiceEntries.find { it.instanceId == heartbeatSelectedInstanceId }

                Box {
                    OutlinedButton(
                        onClick = { modelExpanded = true },
                        modifier = Modifier.handCursor(),
                    ) {
                        if (selectedEntry != null) {
                            Icon(
                                imageVector = vectorResource(selectedEntry.icon),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${selectedEntry.serviceName} · ${selectedEntry.modelId}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Text(stringResource(Res.string.settings_heartbeat_model_default))
                        }
                    }

                    DropdownMenu(
                        expanded = modelExpanded,
                        onDismissRequest = { modelExpanded = false },
                        shape = DoraiShapes.card,
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(Res.string.settings_heartbeat_model_default),
                                    style = DoraiTypography.bodyMedium,
                                    color = if (heartbeatSelectedInstanceId == null) {
                                        LocalDesignColorTokens.current.textPrimary
                                    } else {
                                        LocalDesignColorTokens.current.textSecondary
                                    },
                                )
                            },
                            onClick = {
                                modelExpanded = false
                                onChangeHeartbeatService(null)
                            },
                            modifier = Modifier
                                .handCursor()
                                .then(
                                    if (heartbeatSelectedInstanceId == null) {
                                        Modifier
                                            .padding(horizontal = 4.dp)
                                            .background(
                                                color = SurfaceRaised,
                                                shape = DoraiShapes.row,
                                            )
                                    } else {
                                        Modifier
                                    },
                                ),
                        )
                        heartbeatServiceEntries.forEach { entry ->
                            val isSelected = entry.instanceId == heartbeatSelectedInstanceId
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        imageVector = vectorResource(entry.icon),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (isSelected) {
                                            LocalDesignColorTokens.current.textPrimary
                                        } else {
                                            LocalDesignColorTokens.current.textSecondary
                                        },
                                    )
                                },
                                text = {
                                    Column {
                                        Text(
                                            text = entry.serviceName,
                                            style = DoraiTypography.bodyMedium,
                                            color = if (isSelected) {
                                                LocalDesignColorTokens.current.textPrimary
                                            } else {
                                                LocalDesignColorTokens.current.textSecondary
                                            },
                                        )
                                        Text(
                                            text = entry.modelId,
                                            style = DoraiTypography.bodySmall,
                                            color = if (isSelected) {
                                                LocalDesignColorTokens.current.textPrimary.copy(alpha = 0.7f)
                                            } else {
                                                LocalDesignColorTokens.current.textSecondary
                                            },
                                        )
                                    }
                                },
                                onClick = {
                                    modelExpanded = false
                                    onChangeHeartbeatService(entry.instanceId)
                                },
                                modifier = Modifier
                                    .handCursor()
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .padding(horizontal = 4.dp)
                                                .background(
                                                    color = SurfaceRaised,
                                                    shape = DoraiShapes.row,
                                                )
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            DoraiOutlinedTextField(
                modifier = Modifier.fillMaxWidth(),
                value = editedText,
                onValueChange = { if (it.length <= maxChars) editedText = it },
                minLines = 8,
                maxLines = 8,
                label = {
                    Text(
                        stringResource(Res.string.settings_heartbeat_prompt_label),
                        color = LocalDesignColorTokens.current.textPrimary,
                    )
                },
            )

            // F10: labeled counter — the bare numbers did not say what was being counted.
            Text(
                text = stringResource(
                    Res.string.settings_chars_used,
                    editedText.length,
                    maxChars,
                ),
                style = DoraiTypography.bodySmall,
                color = LocalDesignColorTokens.current.textSecondary,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.End,
            )

            if (hasChanges) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSaveHeartbeatPrompt(editedText.trim()) },
                    modifier = Modifier.align(CenterHorizontally).handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_soul_save))
                }
            }

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.settings_heartbeat_recent),
                    style = DoraiTypography.labelMedium,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
                RefreshIconButton(
                    onClick = onRefresh,
                    isRefreshing = isRefreshing,
                    description = stringResource(Res.string.settings_heartbeat_refresh),
                )
            }
            if (heartbeatLog.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val dedupedLog = remember(heartbeatLog) {
                        heartbeatLog.filterIndexed { index, entry ->
                            index == 0 || heartbeatLog[index - 1].let { prev ->
                                prev.success != entry.success || prev.error != entry.error
                            }
                        }
                    }
                    for (entry in dedupedLog) {
                        if (entry.success) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(LocalDesignColorTokens.current.surfaceCard)
                                    .border(1.dp, LocalDesignColorTokens.current.borderSubtle, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    StatusChip(
                                        text = stringResource(Res.string.execution_log_status_ok),
                                        type = StatusType.SUCCESS,
                                    )
                                    Text(
                                        text = stringResource(Res.string.settings_heartbeat),
                                        style = DoraiTypography.bodySmall,
                                        color = LocalDesignColorTokens.current.textPrimary,
                                    )
                                }
                                Text(
                                    text = formatHeartbeatTime(entry.timestampEpochMs),
                                    style = DoraiTypography.labelSmall,
                                    color = LocalDesignColorTokens.current.textSecondary,
                                )
                            }
                        } else {
                            val rawError = entry.error ?: stringResource(Res.string.settings_heartbeat_error_unknown)
                            val isNoServiceError = rawError.contains("No configured service", ignoreCase = true)
                            val hintText = when {
                                isNoServiceError -> null
                                rawError.contains("404") -> stringResource(Res.string.error_hint_model_not_found)
                                rawError.contains("timeout", ignoreCase = true) -> stringResource(Res.string.error_hint_timeout)
                                else -> null
                            }
                            val shortMessage = when {
                                isNoServiceError -> stringResource(Res.string.settings_heartbeat_error_no_service)

                                rawError.contains("QuotaExhausted", ignoreCase = true) ||
                                    rawError.contains("quota", ignoreCase = true) -> stringResource(Res.string.status_quota_exhausted)

                                rawError.contains("RateLimit", ignoreCase = true) ||
                                    rawError.contains("429") -> stringResource(Res.string.status_rate_limited)

                                rawError.contains("401") ||
                                    rawError.contains("InvalidKey", ignoreCase = true) -> stringResource(Res.string.status_invalid_api_key)

                                rawError.contains("404") -> stringResource(Res.string.settings_heartbeat_error_not_found)

                                rawError.contains("timeout", ignoreCase = true) -> stringResource(Res.string.settings_heartbeat_error_timeout)

                                else -> rawError.lineSequence().firstOrNull()
                                    ?.substringAfter("Exception: ")
                                    ?.take(80)
                                    ?: stringResource(Res.string.settings_heartbeat_error_failed)
                            }
                            ErrorLogItem(
                                title = stringResource(Res.string.settings_heartbeat),
                                timeText = formatHeartbeatTime(entry.timestampEpochMs),
                                shortMessage = shortMessage,
                                detailsText = if (isNoServiceError) shortMessage else rawError,
                                hintText = hintText,
                                onRetry = onRefresh,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            title = { Text(stringResource(Res.string.settings_soul_reset)) },
            text = { Text(stringResource(Res.string.settings_heartbeat_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetDialog = false
                        onSaveHeartbeatPrompt("")
                        editedText = defaultPrompt
                    },
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_soul_reset))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.handCursor(),
                ) {
                    Text(stringResource(Res.string.settings_soul_reset_cancel))
                }
            },
        )
    }
}

@Composable
internal fun EmailSection(
    isEmailEnabled: Boolean,
    emailAccounts: ImmutableList<EmailAccount>,
    pollIntervalMinutes: Int,
    pendingCount: Int,
    syncStates: ImmutableMap<String, EmailSyncState>,
    refreshingAccountIds: ImmutableSet<String>,
    onToggleEmail: (Boolean) -> Unit,
    onRemoveAccount: (String) -> Unit,
    onChangePollInterval: (Int) -> Unit,
    onRefreshAccount: (String) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_email),
            description = stringResource(Res.string.settings_email_description),
            checked = isEmailEnabled,
            onCheckedChange = onToggleEmail,
        )

        if (isEmailEnabled) {
            Spacer(Modifier.height(12.dp))

            if (emailAccounts.isEmpty()) {
                // F13/F23: an enabled-but-unconfigured section is no longer a dead end.
                // Offer an explicit action that copies the exact chat command, so the
                // toggle's ON state has a clear, actionable next step.
                val clipboard = LocalClipboardManager.current
                var copied by remember { mutableStateOf(false) }
                LaunchedEffect(copied) {
                    if (copied) {
                        delay(2000)
                        copied = false
                    }
                }
                Text(
                    text = stringResource(Res.string.settings_email_empty),
                    style = DoraiTypography.bodySmall,
                    color = LocalDesignColorTokens.current.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                ActionButton(
                    text = stringResource(
                        if (copied) Res.string.chat_action_copied else Res.string.settings_email_connect,
                    ),
                    onClick = {
                        clipboard.setText(AnnotatedString("connect my email"))
                        copied = true
                    },
                    variant = ActionButtonVariant.OUTLINED,
                )
            } else {
                if (pendingCount > 0) {
                    Text(
                        text = stringResource(Res.string.settings_email_queued, pendingCount),
                        style = DoraiTypography.labelMedium,
                        color = AccentPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                val neverLabel = stringResource(Res.string.settings_email_poll_never)
                val pollMinutesUnit = stringResource(Res.string.duration_unit_minutes)
                PresetSlider(
                    currentValue = pollIntervalMinutes,
                    presets = persistentListOf(0, 5, 15, 30, 60),
                    fallbackIndex = 0,
                    label = { minutes -> stringResource(Res.string.settings_email_poll_interval, minutes) },
                    formatValue = { minutes -> if (minutes == 0) neverLabel else "$minutes$pollMinutesUnit" },
                    onValueChanged = onChangePollInterval,
                )

                Spacer(Modifier.height(12.dp))

                val nowMs = remember(syncStates) { Clock.System.now().toEpochMilliseconds() }
                for (account in emailAccounts) {
                    SettingsListItem(
                        title = account.email,
                        subtitle = "${account.imapHost}:${account.imapPort}",
                        onDelete = { onRemoveAccount(account.id) },
                        deleteContentDescription = stringResource(Res.string.settings_email_remove),
                        onRefresh = { onRefreshAccount(account.id) },
                        refreshContentDescription = stringResource(Res.string.settings_email_refresh),
                        isRefreshing = account.id in refreshingAccountIds,
                    )
                    val sync = syncStates[account.id]
                    if (sync != null) {
                        val failed = sync.lastError != null && sync.lastAttemptEpochMs > 0
                        val timestampMs = if (failed) sync.lastAttemptEpochMs else sync.lastSyncEpochMs
                        if (timestampMs > 0) {
                            val relative = formatPollRelative(nowMs - timestampMs)
                            val text = if (failed) {
                                stringResource(Res.string.settings_email_poll_failed, relative)
                            } else {
                                stringResource(Res.string.settings_email_last_poll, relative)
                            }
                            Text(
                                text = text,
                                style = DoraiTypography.labelSmall,
                                color = if (failed) DangerAlert else LocalDesignColorTokens.current.textSecondary,
                                modifier = Modifier.padding(start = 12.dp, top = 4.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
internal fun SmsSection(
    isSmsEnabled: Boolean,
    permissionGranted: Boolean,
    pollIntervalMinutes: Int,
    pendingCount: Int,
    syncState: SmsSyncState,
    isRefreshing: Boolean,
    isSmsSendEnabled: Boolean,
    sendPermissionGranted: Boolean,
    onToggleSms: (Boolean) -> Unit,
    onChangePollInterval: (Int) -> Unit,
    onRefresh: () -> Unit,
    onToggleSmsSend: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_sms_read_label),
            description = stringResource(Res.string.settings_sms_description),
            checked = isSmsEnabled,
            onCheckedChange = onToggleSms,
        )

        if (isSmsEnabled) {
            Spacer(Modifier.height(12.dp))

            if (!permissionGranted) {
                PermissionRequiredRow(
                    message = stringResource(Res.string.settings_sms_permission_required),
                    buttonLabel = stringResource(Res.string.settings_sms_permission_button),
                    onGrant = { onToggleSms(true) },
                )
            } else {
                if (pendingCount > 0) {
                    Text(
                        text = stringResource(Res.string.settings_sms_queued, pendingCount),
                        style = DoraiTypography.labelMedium,
                        color = AccentPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                val neverLabel = stringResource(Res.string.settings_email_poll_never)
                val pollMinutesUnit = stringResource(Res.string.duration_unit_minutes)
                PresetSlider(
                    currentValue = pollIntervalMinutes,
                    presets = persistentListOf(0, 5, 15, 30, 60),
                    fallbackIndex = 0,
                    label = { minutes -> stringResource(Res.string.settings_sms_poll_interval, minutes) },
                    formatValue = { minutes -> if (minutes == 0) neverLabel else "$minutes$pollMinutesUnit" },
                    onValueChanged = onChangePollInterval,
                )

                Spacer(Modifier.height(8.dp))

                val nowMs = remember(syncState) { Clock.System.now().toEpochMilliseconds() }
                val failed = syncState.lastError != null && syncState.lastAttemptEpochMs > 0
                val timestampMs = if (failed) syncState.lastAttemptEpochMs else syncState.lastSyncEpochMs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (timestampMs > 0) {
                        val relative = formatPollRelative(nowMs - timestampMs)
                        val text = if (failed) {
                            stringResource(Res.string.settings_sms_poll_failed, relative)
                        } else {
                            stringResource(Res.string.settings_sms_last_poll, relative)
                        }
                        Text(
                            text = text,
                            style = DoraiTypography.labelSmall,
                            color = if (failed) DangerAlert else LocalDesignColorTokens.current.textSecondary,
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    RefreshIconButton(
                        onClick = onRefresh,
                        isRefreshing = isRefreshing,
                        description = stringResource(Res.string.settings_sms_refresh),
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        ToggleableHeadline(
            title = stringResource(Res.string.settings_sms_send_label),
            description = stringResource(Res.string.settings_sms_send_description),
            checked = isSmsSendEnabled,
            onCheckedChange = onToggleSmsSend,
        )

        if (isSmsSendEnabled && !sendPermissionGranted) {
            Spacer(Modifier.height(8.dp))
            PermissionRequiredRow(
                message = stringResource(Res.string.settings_sms_send_permission_required),
                buttonLabel = stringResource(Res.string.settings_sms_permission_button),
                onGrant = { onToggleSmsSend(true) },
            )
        }
    }
}

@Composable
private fun PermissionRequiredRow(
    message: String,
    buttonLabel: String,
    onGrant: () -> Unit,
) {
    val tokens = LocalDesignColorTokens.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.warning.copy(alpha = 0.08f))
            .border(1.dp, tokens.warning.copy(alpha = 0.35f), shape)
            .padding(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Default.WarningAmber,
                contentDescription = stringResource(Res.string.a11y_permission_required),
                tint = tokens.warning,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = DoraiTypography.bodySmall,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(8.dp))
        ActionButton(
            text = buttonLabel,
            onClick = onGrant,
            variant = ActionButtonVariant.OUTLINED,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

@Composable
internal fun NotificationsSection(
    isEnabled: Boolean,
    accessGranted: Boolean,
    listenerBound: Boolean,
    pendingCount: Int,
    onToggle: (Boolean) -> Unit,
    onOpenAccessSettings: () -> Unit,
    onClearPending: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleableHeadline(
            title = stringResource(Res.string.settings_notifications_label),
            description = stringResource(Res.string.settings_notifications_description),
            checked = isEnabled,
            onCheckedChange = onToggle,
        )

        if (isEnabled) {
            Spacer(Modifier.height(12.dp))

            if (!accessGranted) {
                PermissionRequiredRow(
                    message = stringResource(Res.string.settings_notifications_access_required),
                    buttonLabel = stringResource(Res.string.settings_notifications_access_button),
                    onGrant = onOpenAccessSettings,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (listenerBound) {
                                Res.string.settings_notifications_listener_bound
                            } else {
                                Res.string.settings_notifications_listener_disconnected
                            },
                        ),
                        style = DoraiTypography.labelSmall,
                        color = if (listenerBound) {
                            LocalDesignColorTokens.current.textSecondary
                        } else {
                            DangerAlert
                        },
                    )
                    OutlinedButton(onClick = onOpenAccessSettings) {
                        Text(stringResource(Res.string.settings_notifications_manage_apps))
                    }
                }

                if (pendingCount > 0) {
                    var showClearConfirm by remember { mutableStateOf(false) }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.settings_notifications_queued, pendingCount),
                            style = DoraiTypography.labelMedium,
                            color = AccentPrimary,
                        )
                        TextButton(
                            onClick = { showClearConfirm = true },
                            modifier = Modifier.handCursor(),
                        ) {
                            Text(stringResource(Res.string.settings_notifications_clear_queue))
                        }
                    }
                    if (showClearConfirm) {
                        SettingsConfirmationDialog(
                            title = stringResource(Res.string.settings_notifications_clear_confirm_title),
                            message = stringResource(Res.string.settings_notifications_clear_confirm_message),
                            confirmLabel = stringResource(Res.string.settings_notifications_clear_confirm_action),
                            onConfirm = {
                                showClearConfirm = false
                                onClearPending()
                            },
                            onDismiss = { showClearConfirm = false },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun formatPollRelative(diffMs: Long): String {
    val clamped = diffMs.coerceAtLeast(0L)
    val minutes = clamped / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L ->
            pluralStringResource(Res.plurals.relative_time_just_now, 1, 1)

        minutes < 60L ->
            pluralStringResource(Res.plurals.relative_time_minutes, minutes.toInt(), minutes)

        hours < 24L ->
            pluralStringResource(Res.plurals.relative_time_hours, hours.toInt(), hours)

        else ->
            pluralStringResource(Res.plurals.relative_time_days, days.toInt(), days)
    }
}

@Composable
private fun formatHeartbeatTime(epochMs: Long): String {
    if (epochMs <= 0L) return "—"
    val instant = kotlinx.datetime.Instant.fromEpochMilliseconds(epochMs)
    val local = instant.toLocalDateTime(TimeZone.currentSystemDefault())
    return stringResource(
        Res.string.settings_datetime_format,
        local.day.toString(),
        local.monthNumber.toString(),
        local.year.toString(),
        local.hour.toString().padStart(2, '0'),
        local.minute.toString().padStart(2, '0'),
    )
}

@Composable
internal fun describeCron(cron: String): String {
    val parts = cron.trim().split("\\s+".toRegex())
    if (parts.size != 5) return cron

    val (minute, hour, dayOfMonth, month, dayOfWeek) = parts
    val isEveryDay = dayOfMonth == "*" && month == "*" && dayOfWeek == "*"
    val isEveryWeekday = dayOfMonth == "*" && month == "*" && dayOfWeek != "*"
    val isEveryMonth = dayOfMonth != "*" && month == "*" && dayOfWeek == "*"

    val timeStr = formatCronTime(hour, minute) ?: return cron

    return when {
        isEveryDay ->
            stringResource(Res.string.cron_daily_at, timeStr)

        isEveryWeekday -> {
            val days = dayOfWeek.split(",").mapNotNull { dayName(it.trim()) }
            if (days.isNotEmpty()) {
                stringResource(Res.string.cron_weekly_at, days.joinToString(", "), timeStr)
            } else {
                cron
            }
        }

        isEveryMonth ->
            stringResource(Res.string.cron_monthly_on_day, dayOfMonth, timeStr)

        else -> cron
    }
}

private fun formatCronTime(hour: String, minute: String): String? {
    val h = hour.toIntOrNull() ?: return null
    val m = minute.toIntOrNull() ?: return null
    return "$h:${m.toString().padStart(2, '0')}"
}

@Composable
private fun dayName(day: String): String? = when (day) {
    "0", "7" -> stringResource(Res.string.cron_day_sunday)
    "1" -> stringResource(Res.string.cron_day_monday)
    "2" -> stringResource(Res.string.cron_day_tuesday)
    "3" -> stringResource(Res.string.cron_day_wednesday)
    "4" -> stringResource(Res.string.cron_day_thursday)
    "5" -> stringResource(Res.string.cron_day_friday)
    "6" -> stringResource(Res.string.cron_day_saturday)
    "MON" -> stringResource(Res.string.cron_day_monday)
    "TUE" -> stringResource(Res.string.cron_day_tuesday)
    "WED" -> stringResource(Res.string.cron_day_wednesday)
    "THU" -> stringResource(Res.string.cron_day_thursday)
    "FRI" -> stringResource(Res.string.cron_day_friday)
    "SAT" -> stringResource(Res.string.cron_day_saturday)
    "SUN" -> stringResource(Res.string.cron_day_sunday)
    else -> null
}

@Composable
private fun PresetSlider(
    currentValue: Int,
    presets: ImmutableList<Int>,
    fallbackIndex: Int,
    label: @Composable (Int) -> String,
    formatValue: @Composable (Int) -> String,
    onValueChanged: (Int) -> Unit,
) {
    if (presets.isEmpty()) return
    val initialPos = presets.indexOf(currentValue).takeIf { it >= 0 }?.toFloat() ?: fallbackIndex.coerceIn(0, presets.lastIndex).toFloat()
    var sliderValue by remember(currentValue) { mutableStateOf(initialPos) }
    val safeIndex = sliderValue.roundToInt().coerceIn(0, presets.lastIndex)
    val currentPreset = presets[safeIndex]

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label(currentPreset),
            modifier = Modifier.weight(1f),
            style = DoraiTypography.labelMedium,
            color = LocalDesignColorTokens.current.textPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatValue(currentPreset),
            style = DoraiTypography.labelLarge,
            color = LocalDesignColorTokens.current.textPrimary,
        )
    }
    DoraiSlider(
        value = sliderValue,
        onValueChange = { sliderValue = it },
        onValueChangeFinished = {
            onValueChanged(presets[sliderValue.roundToInt().coerceIn(0, presets.lastIndex)])
        },
        valueRange = 0f..(presets.size - 1).toFloat(),
        steps = presets.size - 2,
    )
}
