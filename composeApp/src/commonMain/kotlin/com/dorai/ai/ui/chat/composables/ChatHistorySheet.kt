@file:OptIn(ExperimentalMaterial3Api::class)

package com.dorai.ai.ui.chat.composables

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Alignment.Companion.CenterEnd
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dorai.ai.ui.AccentPrimary
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.SurfaceRaised
import com.dorai.ai.ui.chat.ChatActions
import com.dorai.ai.ui.chat.ConversationSummary
import com.dorai.ai.ui.components.VerticalScrollbarForList
import com.dorai.ai.ui.components.animatedGradientBorder
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_history_delete_content_description
import dorai.composeapp.generated.resources.chat_history_empty
import dorai.composeapp.generated.resources.chat_history_heartbeat_label
import dorai.composeapp.generated.resources.chat_history_title
import dorai.composeapp.generated.resources.ic_history
import dorai.composeapp.generated.resources.month_apr
import dorai.composeapp.generated.resources.month_aug
import dorai.composeapp.generated.resources.month_dec
import dorai.composeapp.generated.resources.month_feb
import dorai.composeapp.generated.resources.month_jan
import dorai.composeapp.generated.resources.month_jul
import dorai.composeapp.generated.resources.month_jun
import dorai.composeapp.generated.resources.month_mar
import dorai.composeapp.generated.resources.month_may
import dorai.composeapp.generated.resources.month_nov
import dorai.composeapp.generated.resources.month_oct
import dorai.composeapp.generated.resources.month_sep
import dorai.composeapp.generated.resources.snackbar_conversation_deleted
import dorai.composeapp.generated.resources.snackbar_undo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

@Composable
internal fun ChatHistorySheet(
    conversations: ImmutableList<ConversationSummary>,
    currentConversationId: String?,
    pendingConversationDeletion: String?,
    actions: ChatActions,
    onDismiss: () -> Unit,
    onConversationSelected: () -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        val snackbarHostState = remember { SnackbarHostState() }
        val deletedMessage = stringResource(Res.string.snackbar_conversation_deleted)
        val undoLabel = stringResource(Res.string.snackbar_undo)
        val monthNames = listOf(
            stringResource(Res.string.month_jan),
            stringResource(Res.string.month_feb),
            stringResource(Res.string.month_mar),
            stringResource(Res.string.month_apr),
            stringResource(Res.string.month_may),
            stringResource(Res.string.month_jun),
            stringResource(Res.string.month_jul),
            stringResource(Res.string.month_aug),
            stringResource(Res.string.month_sep),
            stringResource(Res.string.month_oct),
            stringResource(Res.string.month_nov),
            stringResource(Res.string.month_dec),
        )
        val pendingDeletionState = rememberUpdatedState(pendingConversationDeletion)

        LaunchedEffect(pendingConversationDeletion) {
            if (pendingConversationDeletion == null) return@LaunchedEffect
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = deletedMessage,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            // Only undo the deletion we actually showed; if a newer deletion is
            // already pending, the snackbar action is stale and must be ignored.
            if (result == SnackbarResult.ActionPerformed && pendingDeletionState.value == pendingConversationDeletion) {
                actions.undoDeleteConversation()
            }
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            Column {
                Text(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    text = stringResource(Res.string.chat_history_title),
                    style = DoraiTypography.titleLarge,
                    color = LocalDesignColorTokens.current.textPrimary,
                )
                Spacer(Modifier.height(12.dp))

                if (conversations.isEmpty()) {
                    Text(
                        text = stringResource(Res.string.chat_history_empty),
                        style = DoraiTypography.bodyMedium,
                        color = LocalDesignColorTokens.current.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                    )
                } else {
                    val historyListState = rememberLazyListState()
                    Box {
                        LazyColumn(
                            state = historyListState,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),

                        ) {
                            items(conversations, key = { it.id }) { conversation ->
                                val isActive = conversation.id == currentConversationId
                                val borderModifier = if (conversation.isInteractive) {
                                    Modifier.animatedGradientBorder(
                                        cornerRadius = 12.dp,
                                        backgroundColor = SurfaceRaised,
                                    )
                                } else {
                                    Modifier
                                        .clip(DoraiShapes.row)
                                        .border(
                                            1.dp,
                                            AccentPrimary,
                                            DoraiShapes.row,
                                        )
                                }
                                Row(
                                    modifier = borderModifier
                                        .fillMaxWidth()
                                        .doraiHoverSurface(
                                            shape = DoraiShapes.row,
                                            interactionSource = remember { MutableInteractionSource() },
                                        )
                                        .handCursor()
                                        .clickable(
                                            role = Role.Button,
                                            onClickLabel = conversation.title,
                                        ) {
                                            onConversationSelected()
                                            actions.loadConversation(conversation.id)
                                            onDismiss()
                                        }
                                        .defaultMinSize(minHeight = 48.dp)
                                        .padding(vertical = 8.dp, horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (conversation.isHeartbeat) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(bottom = 4.dp)
                                                    .background(
                                                        color = SurfaceRaised,
                                                        shape = DoraiShapes.xs,
                                                    )
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Icon(
                                                    imageVector = vectorResource(Res.drawable.ic_history),
                                                    contentDescription = null,
                                                    tint = LocalDesignColorTokens.current.textPrimary,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = stringResource(Res.string.chat_history_heartbeat_label),
                                                    style = DoraiTypography.labelSmall,
                                                    color = LocalDesignColorTokens.current.textPrimary,
                                                )
                                            }
                                        }
                                        if (conversation.title.isNotEmpty()) {
                                            Text(
                                                text = conversation.title,
                                                style = DoraiTypography.bodyLarge,
                                                color = if (isActive) {
                                                    AccentPrimary
                                                } else {
                                                    LocalDesignColorTokens.current.textPrimary
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = formatDate(conversation.updatedAt, monthNames),
                                            style = DoraiTypography.bodySmall,
                                            color = LocalDesignColorTokens.current.textSecondary,
                                        )
                                    }
                                    IconButton(
                                        modifier = Modifier.handCursor().defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                                        onClick = { actions.deleteConversation(conversation.id) },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = stringResource(Res.string.chat_history_delete_content_description),
                                            tint = LocalDesignColorTokens.current.textSecondary,
                                        )
                                    }
                                }
                            }
                            item {
                                Spacer(Modifier.height(16.dp))
                            }
                        }
                        VerticalScrollbarForList(
                            listState = historyListState,
                            modifier = Modifier.align(CenterEnd).fillMaxHeight(),
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            ) { data ->
                Snackbar(snackbarData = data)
            }
        }
    }
}

private fun formatDate(epochMillis: Long, monthNames: List<String>): String = try {
    val local = kotlinx.datetime.Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    "${local.day} ${monthNames[local.monthNumber - 1]} ${local.year}"
} catch (_: Exception) {
    ""
}
