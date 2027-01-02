package com.dorai.ai.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.theme.engine.doraiEdgeStyle
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.engine.doraiSurfaceStyle
import com.dorai.ai.theme.tokens.DoraiSpacing
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiShapes
import com.dorai.ai.ui.adaptive.DoraiWindowWidthClass
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.components.LogoAnimation
import com.dorai.ai.ui.components.v2.ActionButton
import com.dorai.ai.ui.components.v2.ActionButtonVariant
import com.dorai.ai.ui.components.v2.DoraiProviderBadge
import com.dorai.ai.ui.components.v2.DoraiStatusBadge
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.app_updated_recently
import dorai.composeapp.generated.resources.chat_auto_model
import dorai.composeapp.generated.resources.chat_untitled
import dorai.composeapp.generated.resources.home_agent_activity
import dorai.composeapp.generated.resources.home_cancel_sandbox
import dorai.composeapp.generated.resources.home_continue_project
import dorai.composeapp.generated.resources.home_model_label
import dorai.composeapp.generated.resources.home_models
import dorai.composeapp.generated.resources.home_need_approval
import dorai.composeapp.generated.resources.home_new_chat
import dorai.composeapp.generated.resources.home_no_approvals
import dorai.composeapp.generated.resources.home_no_recent_chats
import dorai.composeapp.generated.resources.home_open_project
import dorai.composeapp.generated.resources.home_project_changes
import dorai.composeapp.generated.resources.home_quick_start
import dorai.composeapp.generated.resources.home_recent_chats
import dorai.composeapp.generated.resources.home_review_approvals
import dorai.composeapp.generated.resources.home_running
import dorai.composeapp.generated.resources.home_running_count_plural
import dorai.composeapp.generated.resources.home_sandbox_label
import dorai.composeapp.generated.resources.home_setup_workspace
import dorai.composeapp.generated.resources.home_setup_workspace_desc
import dorai.composeapp.generated.resources.home_start_sandbox
import dorai.composeapp.generated.resources.home_start_setup
import dorai.composeapp.generated.resources.home_starting_sandbox
import dorai.composeapp.generated.resources.home_status
import dorai.composeapp.generated.resources.home_stopped
import dorai.composeapp.generated.resources.home_storage_label
import dorai.composeapp.generated.resources.home_terminal
import dorai.composeapp.generated.resources.home_today_glance
import dorai.composeapp.generated.resources.nav_brand_title
import dorai.composeapp.generated.resources.nav_home
import dorai.composeapp.generated.resources.relative_time_days
import dorai.composeapp.generated.resources.relative_time_hours
import dorai.composeapp.generated.resources.relative_time_just_now
import dorai.composeapp.generated.resources.relative_time_minutes
import dorai.composeapp.generated.resources.workspace_ready_desc
import dorai.composeapp.generated.resources.workspace_ready_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock

data class HomeProjectSummary(
    val name: String,
    val branch: String,
    val changesCount: Int,
)

data class HomeChatSummary(
    val id: String,
    val title: String,
    /**
     * Last-message preview shown under the title. `null` renders the localized
     * "Updated recently" placeholder — recency metadata is a display concern,
     * not conversation data, so it must not be baked in as an English literal.
     */
    val snippet: String? = null,
    /** Epoch millis of the last update; 0 means unknown (placeholder is shown). */
    val updatedAt: Long = 0L,
)

data class HomeUiState(
    val isWorkspaceSetupDone: Boolean = false,
    val activeProject: HomeProjectSummary? = null,
    val runningCount: Int = 0,
    val waitingApprovalCount: Int = 0,
    val currentModelName: String = "",
    val isAutoModel: Boolean = false,
    val isModelLocal: Boolean = false,
    val isSandboxRunning: Boolean = false,
    val isSandboxStarting: Boolean = false,
    val recentChats: List<HomeChatSummary> = emptyList(),
)

/**
 * UI v2 Home / Dashboard screen:
 * "Today at a glance" overview with Continue Project / Setup, Agent Activity,
 * Quick Start actions, System Status, and Recent Chats.
 */
@Composable
fun DoraiHomeScreen(
    state: HomeUiState,
    onNavigateToChat: () -> Unit,
    onNavigateToWorkspace: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenModels: () -> Unit,
    onStartSandbox: () -> Unit,
    onCancelSandbox: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDoraiColors.current
    val widthClass = LocalDoraiWindowWidthClass.current
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Top Bar (brand anchor only on compact; scaffold chrome already shows
        // the logo on tablet/desktop — avoids duplicate brand bar, HOME-002).
        if (widthClass == DoraiWindowWidthClass.Compact) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogoAnimation(
                    size = 28.dp,
                    animate = true,
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(Res.string.nav_brand_title),
                    color = colors.text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )
            }
        }

        // Content
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 1000.dp)
                    .fillMaxWidth()
                    .padding(DoraiSpacing.MD),
                verticalArrangement = Arrangement.spacedBy(DoraiSpacing.MD),
            ) {
                Text(
                    text = stringResource(Res.string.home_today_glance),
                    color = colors.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.semantics { heading() },
                )

                // Responsive 2-column or 1-column grid
                if (widthClass == DoraiWindowWidthClass.Compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(DoraiSpacing.MD)) {
                        ContinueOrSetupCard(state, onNavigateToWorkspace)
                        AgentActivityCard(state, onNavigateToWorkspace, onNavigateToChat)
                        QuickStartCard(onNavigateToChat, onNavigateToWorkspace, onOpenModels)
                        StatusCard(state, onStartSandbox, onCancelSandbox)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(DoraiSpacing.MD)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.MD),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                ContinueOrSetupCard(state, onNavigateToWorkspace)
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                AgentActivityCard(state, onNavigateToWorkspace, onNavigateToChat)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.MD),
                        ) {
                            Box(modifier = Modifier.weight(1f)) {
                                QuickStartCard(onNavigateToChat, onNavigateToWorkspace, onOpenModels)
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                StatusCard(state, onStartSandbox, onCancelSandbox)
                            }
                        }
                    }
                }

                // Recent Chats section
                Text(
                    text = stringResource(Res.string.home_recent_chats),
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = DoraiSpacing.SM).semantics { heading() },
                )

                RecentChatsCard(
                    recentChats = state.recentChats,
                    onOpenConversation = onOpenConversation,
                )
            }
        }
    }
}

@Composable
private fun ContinueOrSetupCard(
    state: HomeUiState,
    onNavigateToWorkspace: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = DoraiShapes.card

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .doraiSurfaceStyle(shape = shape)
            .padding(DoraiSpacing.MD),
    ) {
        if (state.activeProject != null) {
            val proj = state.activeProject
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(DoraiSpacing.MD))
                Column {
                    Text(
                        text = proj.name,
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(
                        text = stringResource(Res.string.home_project_changes, proj.branch, proj.changesCount),
                        color = colors.muted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.height(DoraiSpacing.MD))
            ActionButton(
                text = stringResource(Res.string.home_continue_project),
                onClick = onNavigateToWorkspace,
                variant = ActionButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (state.isWorkspaceSetupDone || state.isSandboxRunning) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(DoraiSpacing.MD))
                Column {
                    Text(
                        text = stringResource(Res.string.workspace_ready_title),
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(Res.string.workspace_ready_desc),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.height(DoraiSpacing.MD))
            ActionButton(
                text = stringResource(Res.string.home_open_project),
                onClick = onNavigateToWorkspace,
                variant = ActionButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Folder,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp),
                )
                Spacer(modifier = Modifier.width(DoraiSpacing.MD))
                Column {
                    Text(
                        text = stringResource(Res.string.home_setup_workspace),
                        color = colors.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = stringResource(Res.string.home_setup_workspace_desc),
                        color = colors.muted,
                        fontSize = 13.sp,
                    )
                }
            }
            Spacer(modifier = Modifier.height(DoraiSpacing.MD))
            ActionButton(
                text = stringResource(Res.string.home_start_setup),
                onClick = onNavigateToWorkspace,
                variant = ActionButtonVariant.PRIMARY,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AgentActivityCard(
    state: HomeUiState,
    onNavigateToWorkspace: () -> Unit,
    onNavigateToChat: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = DoraiShapes.card

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .doraiSurfaceStyle(shape = shape)
            .padding(DoraiSpacing.MD),
    ) {
        Text(
            text = stringResource(Res.string.home_agent_activity),
            color = colors.text,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(DoraiSpacing.SM))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(DoraiSpacing.MD))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.LG),
                verticalArrangement = Arrangement.spacedBy(DoraiSpacing.XS),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${state.runningCount} ",
                        color = colors.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                    )
                    Text(
                        text = pluralStringResource(
                            Res.plurals.home_running_count_plural,
                            state.runningCount,
                        ),
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${state.waitingApprovalCount} ",
                        color = if (state.waitingApprovalCount > 0) colors.warn else colors.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 22.sp,
                    )
                    Text(
                        text = stringResource(Res.string.home_need_approval),
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(DoraiSpacing.MD))

        if (state.waitingApprovalCount > 0) {
            ActionButton(
                text = stringResource(Res.string.home_review_approvals),
                onClick = onNavigateToChat,
                variant = ActionButtonVariant.SECONDARY,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Text(
                text = stringResource(Res.string.home_no_approvals),
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun QuickStartCard(
    onNavigateToChat: () -> Unit,
    onNavigateToWorkspace: () -> Unit,
    onOpenModels: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = DoraiShapes.card

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .doraiSurfaceStyle(shape = shape)
            .padding(DoraiSpacing.MD),
    ) {
        Text(
            text = stringResource(Res.string.home_quick_start),
            color = colors.text,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )

        Spacer(modifier = Modifier.height(DoraiSpacing.SM))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
            verticalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
        ) {
            QuickChip(
                icon = Icons.AutoMirrored.Filled.Chat,
                label = stringResource(Res.string.home_new_chat),
                onClick = onNavigateToChat,
            )
            QuickChip(
                icon = Icons.Default.Folder,
                label = stringResource(Res.string.home_open_project),
                onClick = onNavigateToWorkspace,
            )
            QuickChip(
                icon = Icons.Default.Terminal,
                label = stringResource(Res.string.home_terminal),
                onClick = onNavigateToWorkspace,
            )
            QuickChip(
                icon = Icons.Default.Key,
                label = stringResource(Res.string.home_models),
                onClick = onOpenModels,
            )
        }
    }
}

@Composable
private fun QuickChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val hoverSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(CircleShape)
            .background(colors.surface2)
            .border(1.dp, colors.line, CircleShape)
            .doraiHoverSurface(
                shape = CircleShape,
                interactionSource = hoverSource,
                hoverColor = colors.surface2.copy(alpha = 0.6f),
            )
            .clickable(onClick = onClick, role = Role.Button)
            .handCursor()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = colors.text,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusCard(
    state: HomeUiState,
    onStartSandbox: () -> Unit,
    onCancelSandbox: () -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = DoraiShapes.card

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .doraiSurfaceStyle(shape = shape)
            .padding(DoraiSpacing.MD),
        verticalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
    ) {
        Text(
            text = stringResource(Res.string.home_status),
            color = colors.text,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )

        // Model
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.home_model_label),
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false),
            ) {
                Text(
                    text = if (state.isAutoModel) stringResource(Res.string.chat_auto_model) else state.currentModelName,
                    color = colors.text,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(6.dp))
                if (!state.isAutoModel) {
                    DoraiProviderBadge(isLocal = state.isModelLocal, iconOnly = true)
                }
            }
        }

        // Sandbox
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(Res.string.home_sandbox_label),
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                DoraiStatusBadge(
                    text = if (state.isSandboxRunning) stringResource(Res.string.home_running) else stringResource(Res.string.home_stopped),
                    color = if (state.isSandboxRunning) colors.ok else colors.muted,
                )
                if (!state.isSandboxRunning) {
                    if (state.isSandboxStarting) {
                        // Keep the progress label visible, but give the user a way out: setup can
                        // take minutes on a fresh install and the controller supports cancel.
                        ActionButton(
                            text = stringResource(Res.string.home_starting_sandbox),
                            onClick = onStartSandbox,
                            enabled = false,
                            variant = ActionButtonVariant.OUTLINED,
                        )
                        TextButton(
                            onClick = onCancelSandbox,
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.err),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(stringResource(Res.string.home_cancel_sandbox))
                        }
                    } else {
                        ActionButton(
                            text = stringResource(Res.string.home_start_sandbox),
                            onClick = onStartSandbox,
                            variant = ActionButtonVariant.OUTLINED,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentChatsCard(
    recentChats: List<HomeChatSummary>,
    onOpenConversation: (String) -> Unit,
) {
    val colors = LocalDoraiColors.current
    val shape = DoraiShapes.card

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .doraiSurfaceStyle(shape = shape)
            .padding(DoraiSpacing.SM),
    ) {
        if (recentChats.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(DoraiSpacing.LG),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(Res.string.home_no_recent_chats),
                    color = colors.muted,
                    fontSize = 13.sp,
                )
            }
        } else {
            val uniqueChats = recentChats.distinctBy { it.id }
            val displayChats = uniqueChats.take(3)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(DoraiSpacing.XS),
            ) {
                displayChats.forEach { chat ->
                    val displayTitle = com.dorai.ai.ui.chat.stripMarkdownForPreview(chat.title).ifBlank {
                        chat.snippet?.takeIf { it.isNotBlank() } ?: stringResource(Res.string.chat_untitled)
                    }
                    val rowHover = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(DoraiShapes.sm)
                            .doraiHoverSurface(
                                shape = DoraiShapes.sm,
                                interactionSource = rowHover,
                            )
                            .clickable(role = Role.Button) { onOpenConversation(chat.id) }
                            .handCursor()
                            .padding(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                color = colors.text,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = chat.snippet
                                    ?: formatRelativeUpdated(chat.updatedAt)
                                    ?: stringResource(Res.string.app_updated_recently),
                                color = colors.muted,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Localized relative recency ("5 minutes ago") for a chat row, or null when the
 * timestamp is unknown so the caller can fall back to the generic placeholder.
 */
@Composable
private fun formatRelativeUpdated(updatedAt: Long): String? {
    if (updatedAt <= 0L) return null
    val now = remember { Clock.System.now().toEpochMilliseconds() }
    val minutes = ((now - updatedAt).coerceAtLeast(0L)) / 60_000L
    val hours = minutes / 60L
    val days = hours / 24L
    return when {
        minutes < 1L -> pluralStringResource(Res.plurals.relative_time_just_now, 1, 1)
        minutes < 60L -> pluralStringResource(Res.plurals.relative_time_minutes, minutes.toInt(), minutes)
        hours < 24L -> pluralStringResource(Res.plurals.relative_time_hours, hours.toInt(), hours)
        else -> pluralStringResource(Res.plurals.relative_time_days, days.toInt(), days)
    }
}
