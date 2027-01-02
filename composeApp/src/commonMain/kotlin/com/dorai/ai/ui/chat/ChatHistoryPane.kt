package com.dorai.ai.ui.chat

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.adaptive.LocalDoraiWindowWidthClass
import com.dorai.ai.ui.chat.ChatSpacing
import com.dorai.ai.ui.components.LogoAnimation
import com.dorai.ai.ui.components.v2.DoraiModalSheet
import com.dorai.ai.ui.handCursor
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_clear_cd
import dorai.composeapp.generated.resources.chat_close_cd
import dorai.composeapp.generated.resources.chat_conversation_more_actions
import dorai.composeapp.generated.resources.chat_delete_cd
import dorai.composeapp.generated.resources.chat_no_chats_found
import dorai.composeapp.generated.resources.chat_older
import dorai.composeapp.generated.resources.chat_pin_toggle_cd
import dorai.composeapp.generated.resources.chat_pinned_cd
import dorai.composeapp.generated.resources.chat_rename_cd
import dorai.composeapp.generated.resources.chat_rename_hint
import dorai.composeapp.generated.resources.chat_rename_title
import dorai.composeapp.generated.resources.chat_search_placeholder
import dorai.composeapp.generated.resources.chat_today
import dorai.composeapp.generated.resources.chat_untitled
import dorai.composeapp.generated.resources.nav_brand_title
import dorai.composeapp.generated.resources.new_chat_content_description
import dorai.composeapp.generated.resources.settings_memories_edit_cancel
import dorai.composeapp.generated.resources.settings_memories_edit_save
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ChatHistoryPane(
    conversations: List<ChatConversationSummary>,
    onOpenConversation: (String) -> Unit,
    onNewChat: () -> Unit,
    onTogglePin: ((String) -> Unit)? = null,
    onDelete: ((String) -> Unit)? = null,
    onCloseDrawer: (() -> Unit)? = null,
    activeConversationId: String? = null,
    onRename: ((String, String) -> Unit)? = null,
    /** True when the pane should pull keyboard focus into the search box (opening drawer). */
    autoFocusSearch: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = LocalDoraiColors.current
    val widthClass = LocalDoraiWindowWidthClass.current
    var searchQuery by remember { mutableStateOf("") }
    // Focus the search box when the pane is meant to grab attention (chat drawer opening
    // on a compact screen). The persistent list pane on expanded windows stays passive.
    val searchFocus = remember { FocusRequester() }
    LaunchedEffect(autoFocusSearch) {
        if (autoFocusSearch) {
            runCatching { searchFocus.requestFocus() }
        }
    }
    var renamingConv by remember { mutableStateOf<ChatConversationSummary?>(null) }

    val filtered = remember(conversations, searchQuery) {
        conversations
            .filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                    it.preview.contains(searchQuery, ignoreCase = true)
            }
            .sortedByDescending { it.isPinned }
            // Near-identical rows (same cleaned title + preview, e.g. repeated
            // first-prompt titles) collapse to the first occurrence so the list
            // stays scannable; pinned rows sort first and therefore win.
            .distinctBy {
                stripMarkdownForPreview(it.title).lowercase() + "|" +
                    stripMarkdownForPreview(it.preview).lowercase()
            }
    }

    val todayConvs = remember(filtered) { filtered.filter { it.isToday } }
    val earlierConvs = remember(filtered) { filtered.filter { !it.isToday } }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surface)
            .padding(ChatSpacing.md),
    ) {
        if (widthClass.isCompact && onCloseDrawer != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = ChatSpacing.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LogoAnimation(
                        size = 26.dp,
                        animate = true,
                    )
                    Spacer(modifier = Modifier.width(ChatSpacing.sm))
                    Text(
                        text = stringResource(Res.string.nav_brand_title),
                        color = colors.text,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                IconButton(
                    onClick = onCloseDrawer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(Res.string.chat_close_cd),
                        tint = colors.muted,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Full-width + New Chat button matching prototype: <button class="btn primary wide" data-act="newchat">
        Button(
            onClick = onNewChat,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary,
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(Res.string.new_chat_content_description),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Spacer(modifier = Modifier.height(ChatSpacing.sm))

        // Search box: <label class="sbox"><svg>search</svg><input placeholder="Search chats"></label>
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(Res.string.chat_search_placeholder), fontSize = 13.sp, color = colors.muted) },
            leadingIcon = {
                Icon(
                    Icons.Default.Search,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(Res.string.chat_clear_cd),
                            tint = colors.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                null
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surface2,
                unfocusedContainerColor = colors.surface2,
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.line,
                focusedTextColor = colors.text,
                unfocusedTextColor = colors.text,
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .focusRequester(searchFocus)
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            singleLine = true,
        )

        Spacer(modifier = Modifier.height(ChatSpacing.sm))

        // Conversation items with Today and Earlier grouping
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(ChatSpacing.xs),
        ) {
            if (filtered.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.chat_no_chats_found),
                        color = colors.muted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = ChatSpacing.md, horizontal = 4.dp),
                    )
                }
            } else {
                if (todayConvs.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(Res.string.chat_today),
                            color = colors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                    items(todayConvs, key = { it.id }) { conv ->
                        ConversationItemRow(
                            conv = conv,
                            isActive = conv.id == activeConversationId,
                            onOpen = { onOpenConversation(conv.id) },
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                            onRenameRequest = onRename?.let { { renamingConv = conv } },
                        )
                    }
                }

                if (earlierConvs.isNotEmpty()) {
                    item {
                        Text(
                            text = stringResource(Res.string.chat_older),
                            color = colors.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        )
                    }
                    items(earlierConvs, key = { it.id }) { conv ->
                        ConversationItemRow(
                            conv = conv,
                            isActive = conv.id == activeConversationId,
                            onOpen = { onOpenConversation(conv.id) },
                            onTogglePin = onTogglePin,
                            onDelete = onDelete,
                            onRenameRequest = onRename?.let { { renamingConv = conv } },
                        )
                    }
                }
            }
        }
    }

    if (renamingConv != null && onRename != null) {
        val conv = renamingConv!!
        var newTitle by remember(conv.id) { mutableStateOf(conv.title) }
        DoraiModalSheet(onDismissRequest = { renamingConv = null }) {
            val sheetColors = LocalDoraiColors.current
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(ChatSpacing.lg),
            ) {
                Text(
                    text = stringResource(Res.string.chat_rename_title),
                    color = sheetColors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(modifier = Modifier.height(ChatSpacing.md))
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    placeholder = { Text(stringResource(Res.string.chat_rename_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = sheetColors.surface2,
                        unfocusedContainerColor = sheetColors.surface2,
                        focusedTextColor = sheetColors.text,
                        unfocusedTextColor = sheetColors.text,
                    ),
                )
                Spacer(modifier = Modifier.height(ChatSpacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = { renamingConv = null },
                        modifier = Modifier.defaultMinSize(minHeight = ChatSpacing.minTouchTarget),
                    ) {
                        Text(stringResource(Res.string.settings_memories_edit_cancel))
                    }
                    Button(
                        onClick = {
                            val trimmed = newTitle.trim()
                            if (trimmed.isNotBlank()) {
                                onRename(conv.id, trimmed)
                            }
                            renamingConv = null
                        },
                        enabled = newTitle.trim().isNotBlank(),
                        modifier = Modifier.defaultMinSize(minHeight = ChatSpacing.minTouchTarget),
                    ) {
                        Text(stringResource(Res.string.settings_memories_edit_save))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationItemRow(
    conv: ChatConversationSummary,
    isActive: Boolean,
    onOpen: () -> Unit,
    onTogglePin: ((String) -> Unit)?,
    onDelete: ((String) -> Unit)?,
    onRenameRequest: (() -> Unit)? = null,
) {
    val colors = LocalDoraiColors.current
    val itemShape = RoundedCornerShape(10.dp)
    val hoverSource = remember { MutableInteractionSource() }
    val displayTitle = stripMarkdownForPreview(conv.title).ifBlank {
        stripMarkdownForPreview(conv.preview).ifBlank { stringResource(Res.string.chat_untitled) }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(itemShape)
            .background(if (isActive) colors.primary else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (isActive) colors.primary else Color.Transparent,
                shape = itemShape,
            )
            .doraiHoverSurface(
                shape = itemShape,
                interactionSource = hoverSource,
                hoverColor = if (isActive) Color.Transparent else colors.surface2,
            )
            .handCursor()
            .selectable(
                selected = isActive,
                role = Role.Button,
                onClick = onOpen,
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayTitle,
                    color = if (isActive) colors.onPrimary else colors.text,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (conv.isPinned) {
                    Spacer(modifier = Modifier.width(ChatSpacing.xs))
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = stringResource(Res.string.chat_pinned_cd),
                        tint = colors.primary,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            if (conv.preview.isNotBlank()) {
                Text(
                    text = stripMarkdownForPreview(conv.preview),
                    color = colors.muted,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (onRenameRequest != null || onTogglePin != null || onDelete != null) {
            var menuExpanded by remember { mutableStateOf(false) }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = stringResource(Res.string.chat_conversation_more_actions),
                        tint = colors.muted.copy(alpha = 0.75f),
                        modifier = Modifier.size(18.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (onRenameRequest != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.chat_rename_cd)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onRenameRequest()
                            },
                        )
                    }
                    if (onTogglePin != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.chat_pin_toggle_cd)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PushPin,
                                    contentDescription = null,
                                    tint = if (conv.isPinned) colors.primary else colors.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onTogglePin(conv.id)
                            },
                        )
                    }
                    if (onDelete != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.chat_delete_cd)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete(conv.id)
                            },
                        )
                    }
                }
            }
        }
    }
}
