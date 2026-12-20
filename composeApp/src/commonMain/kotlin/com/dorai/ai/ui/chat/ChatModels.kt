package com.dorai.ai.ui.chat

import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import com.dorai.ai.data.Attachment
import com.dorai.ai.ui.components.v2.DynamicUiModel
import com.dorai.ai.ui.components.v2.ToolExecutionModel
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.logo
import org.jetbrains.compose.resources.DrawableResource

data class ChatMessageItem(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val modelName: String? = null,
    val isModelLocal: Boolean = false,
    /** Provider identity icon for the who-row; null falls back to the app logo. */
    val serviceIcon: DrawableResource? = null,
    /** Wall-clock span of the agent turn, when the history carries per-entry timestamps. */
    val agentWorkedDurationMs: Long? = null,
    val toolExecutions: List<ToolExecutionModel> = emptyList(),
    val dynamicUi: DynamicUiModel? = null,
    val attachments: List<Attachment> = emptyList(),
    val reasoningSegments: List<String> = emptyList(),
    val planItems: List<String> = emptyList(),
    val isThinking: Boolean = false,
    val isSpeaking: Boolean = false,
    val fallbackServiceName: String? = null,
    val sentAt: Long? = null,
)

data class ChatConversationSummary(
    val id: String,
    val title: String,
    val preview: String = "",
    val isToday: Boolean = true,
    val isPinned: Boolean = false,
)
