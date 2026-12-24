package com.dorai.ai.ui.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dorai.ai.ui.AccentPrimary
import com.dorai.ai.ui.DoraiTypography
import com.dorai.ai.ui.handCursor
import com.dorai.ai.ui.rememberCopyToClipboard
import com.dorai.ai.ui.theme.LocalDesignColorTokens
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.a11y_copy_code
import dorai.composeapp.generated.resources.a11y_run
import dorai.composeapp.generated.resources.chat_action_copied
import dorai.composeapp.generated.resources.code_block_show_less
import dorai.composeapp.generated.resources.code_block_show_more
import dorai.composeapp.generated.resources.markdown_code_label
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

private const val COLLAPSED_LINE_COUNT = 16

@Composable
internal fun CodeFenceBlock(
    language: String?,
    code: String,
    modifier: Modifier = Modifier,
    onRunInSandbox: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val highlightColors = remember(colorScheme) { codeHighlightColors(colorScheme) }
    // Collapse long blocks: only the first COLLAPSED_LINE_COUNT lines render until expanded.
    // Stream-aware: the code fence grows token by token. If `expanded` were keyed on `code`,
    // the button would reset on every chunk and become unusable while the model is still
    // writing — keep expansion stable across streaming re-emissions.
    var expanded by remember { mutableStateOf(false) }
    val allLines = remember(code) { code.lines() }
    val isLong = allLines.size > COLLAPSED_LINE_COUNT
    val visibleCode = remember(allLines, expanded) {
        if (!isLong || expanded) code else allLines.take(COLLAPSED_LINE_COUNT).joinToString("\n")
    }
    val highlighted = remember(visibleCode, language, highlightColors) {
        highlightCode(visibleCode, language, highlightColors)
    }
    val copyToClipboard = rememberCopyToClipboard()
    var isCopied by remember { mutableStateOf(false) }
    val tokens = LocalDesignColorTokens.current

    LaunchedEffect(isCopied) {
        if (isCopied) {
            delay(2000)
            isCopied = false
        }
    }

    val blockShape = RoundedCornerShape(10.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .clip(blockShape)
            .background(tokens.surfaceRaised, blockShape)
            .border(androidx.compose.foundation.BorderStroke(1.dp, tokens.borderSoft), blockShape),
    ) {
        Column {
            // Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tokens.cardSurface)
                    .border(androidx.compose.foundation.BorderStroke(1.dp, tokens.borderSoft))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                // Left side: Terminal icon + language badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Terminal,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = tokens.textMuted,
                    )
                    Text(
                        text = (
                            language?.takeIf { it.isNotBlank() }
                                ?: stringResource(Res.string.markdown_code_label)
                            ).lowercase(),
                        style = DoraiTypography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = tokens.textMuted,
                    )
                }

                // Right side: Run and Copy buttons
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onRunInSandbox != null) {
                        TextButton(
                            onClick = onRunInSandbox,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .padding(horizontal = 6.dp)
                                .handCursor(),
                            colors = ButtonDefaults.textButtonColors(
                                containerColor = AccentPrimary.copy(alpha = 0.15f),
                                contentColor = AccentPrimary,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(Res.string.a11y_run),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                stringResource(Res.string.a11y_run),
                                style = DoraiTypography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = AccentPrimary,
                            )
                        }
                    }
                    // Copy button with "Copied!" checkmark feedback
                    if (isCopied) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = stringResource(Res.string.chat_action_copied),
                                modifier = Modifier.size(14.dp),
                                tint = AccentPrimary,
                            )
                            Text(
                                text = stringResource(Res.string.chat_action_copied),
                                style = DoraiTypography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = AccentPrimary,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                copyToClipboard(code)
                                isCopied = true
                            },
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp).handCursor(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = stringResource(Res.string.a11y_copy_code),
                                modifier = Modifier.size(14.dp),
                                tint = tokens.textMuted,
                            )
                        }
                    }
                }
            }

            // Code Body with Line Numbers & Monospace Font
            val lines = remember(visibleCode) { visibleCode.lines() }
            val scrollState = rememberScrollState()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(scrollState)
                    .padding(start = 12.dp, top = 12.dp, end = 20.dp, bottom = 12.dp),
            ) {
                // Line numbers column
                Column(
                    modifier = Modifier.padding(end = 14.dp),
                    horizontalAlignment = Alignment.End,
                ) {
                    for (i in 1..lines.size) {
                        Text(
                            text = "$i",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            color = tokens.textMuted,
                            textAlign = TextAlign.End,
                            softWrap = false,
                        )
                    }
                }
                // Highlighted Code text
                Text(
                    text = highlighted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = tokens.textPrimary,
                    softWrap = false,
                )
            }

            // Collapse / expand toggle for long blocks
            if (isLong) {
                HorizontalDivider(color = tokens.borderSoft)
                TextButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .handCursor(),
                    colors = ButtonDefaults.textButtonColors(contentColor = AccentPrimary),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (expanded) {
                            stringResource(Res.string.code_block_show_less)
                        } else {
                            stringResource(Res.string.code_block_show_more, allLines.size - COLLAPSED_LINE_COUNT)
                        },
                        style = DoraiTypography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
        }
    }
}
