package com.dorai.ai.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.theme.engine.doraiHoverSurface
import com.dorai.ai.theme.tokens.DoraiSpacing
import com.dorai.ai.theme.tokens.LocalDoraiColors
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.handCursor
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.chat_mode_select
import dorai.composeapp.generated.resources.mode_ask
import dorai.composeapp.generated.resources.mode_ask_desc
import dorai.composeapp.generated.resources.mode_build
import dorai.composeapp.generated.resources.mode_build_desc
import dorai.composeapp.generated.resources.mode_plan
import dorai.composeapp.generated.resources.mode_plan_desc
import dorai.composeapp.generated.resources.mode_review
import dorai.composeapp.generated.resources.mode_review_desc
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Data-driven Agent Modes for UI v2:
 * - [Ask]: Q&A only, no tools.
 * - [Plan]: Reads files, writes a plan, changes nothing.
 * - [Build]: Edits files and runs commands, asks before risky steps.
 * - [Review]: Code review / read-only comments.
 */
data class AgentMode(
    val id: String,
    val nameRes: StringResource,
    val descRes: StringResource,
    val icon: ImageVector,
)

val DefaultAgentModes = listOf(
    AgentMode("ask", Res.string.mode_ask, Res.string.mode_ask_desc, Icons.AutoMirrored.Filled.HelpOutline),
    AgentMode("plan", Res.string.mode_plan, Res.string.mode_plan_desc, Icons.AutoMirrored.Filled.Rule),
    AgentMode("build", Res.string.mode_build, Res.string.mode_build_desc, Icons.Default.Build),
    AgentMode("review", Res.string.mode_review, Res.string.mode_review_desc, Icons.Default.CheckCircle),
)

/**
 * Agent-mode select dropdown (same interaction shape as the model pill): a
 * full-width field showing the active mode, opening a menu with every mode's
 * icon, name and description; the active mode carries a check. The active
 * mode's description stays visible under the field, as before.
 */
@Composable
fun DoraiModeSelector(
    selectedModeId: String,
    onModeSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    modes: List<AgentMode> = DefaultAgentModes,
) {
    val colors = LocalDoraiColors.current
    val activeMode = modes.firstOrNull { it.id == selectedModeId } ?: modes.first()
    var expanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val modeHover = remember { MutableInteractionSource() }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(shape)
                    .background(colors.surface2)
                    .border(1.dp, colors.line, shape)
                    .doraiHoverSurface(
                        shape = shape,
                        interactionSource = modeHover,
                        hoverColor = colors.surface2.copy(alpha = 0.85f),
                    )
                    .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.chat_mode_select)) {
                        expanded = true
                    }
                    .handCursor()
                    .padding(horizontal = DoraiSpacing.MD, vertical = DoraiSpacing.SM),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(DoraiSpacing.SM),
            ) {
                Icon(
                    imageVector = activeMode.icon,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = stringResource(activeMode.nameRes),
                    color = colors.text,
                    style = DoraiTypography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = Icons.Default.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.muted,
                    modifier = Modifier.size(20.dp),
                )
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.widthIn(min = 220.dp, max = 360.dp),
            ) {
                modes.forEach { mode ->
                    val isSelected = mode.id == activeMode.id
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(
                                    text = stringResource(mode.nameRes),
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                                Text(
                                    text = stringResource(mode.descRes),
                                    style = DoraiTypography.bodySmall,
                                    color = colors.muted,
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = mode.icon,
                                contentDescription = null,
                                tint = if (isSelected) colors.primary else colors.muted,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = colors.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = {
                            expanded = false
                            onModeSelected(mode.id)
                        },
                        modifier = Modifier.handCursor(),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(DoraiSpacing.SM))

        // Mode description — wraps cleanly at 200% font scale and in Bengali
        Text(
            text = stringResource(activeMode.descRes),
            color = colors.muted,
            style = DoraiTypography.bodySmall,
            modifier = Modifier.padding(horizontal = DoraiSpacing.XS),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
