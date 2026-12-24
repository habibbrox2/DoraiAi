package com.dorai.ai.ui.chat.composables

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.dorai.ai.ui.handCursor
import dorai.composeapp.generated.resources.Res
import dorai.composeapp.generated.resources.image_viewer_close
import dorai.composeapp.generated.resources.image_viewer_zoom_in
import dorai.composeapp.generated.resources.image_viewer_zoom_out
import dorai.composeapp.generated.resources.image_viewer_zoom_reset
import org.jetbrains.compose.resources.stringResource

/**
 * Fullscreen image overlay. Rendered at the App root (not in a Dialog) so it
 * covers the entire Activity content including status / navigation bar areas.
 * Use via [com.dorai.ai.ui.components.FullScreenImageHost] +
 * [com.dorai.ai.ui.components.LocalShowFullScreenImage].
 */
@Composable
internal fun FullScreenImageViewerOverlay(
    bitmap: ImageBitmap,
    onDismiss: () -> Unit,
    description: String? = null,
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .viewerKeyboard(onDismiss)
            .background(Color.Black.copy(alpha = 0.95f))
            .pointerInput(Unit) {
                // Single-tap on the backdrop dismisses, matching the old Dialog UX.
                detectTapGestures(onTap = { onDismiss() })
            },
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        },
                    )
                },
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.4f))
                .handCursor(),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.image_viewer_close),
                tint = Color.White,
            )
        }
        ViewerZoomControls(
            scale = scale,
            onZoomIn = { scale = (scale * 1.5f).coerceIn(1f, 5f) },
            onZoomOut = {
                scale = (scale / 1.5f).coerceIn(1f, 5f)
                if (scale <= 1f) offset = Offset.Zero
            },
            onReset = {
                scale = 1f
                offset = Offset.Zero
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}

/**
 * Fullscreen viewer for remote images (markdown image previews). Mirrors
 * [FullScreenImageViewerOverlay]'s pinch/pan/double-tap gestures but hosts a Coil-loaded
 * [coil3.compose.AsyncImage] instead of a decoded bitmap, so markdown URLs can be opened
 * without a manual download + decode round-trip.
 */
@Composable
internal fun FullScreenUrlImageViewerOverlay(
    url: String,
    onDismiss: () -> Unit,
    description: String? = null,
) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .viewerKeyboard(onDismiss)
            .background(Color.Black.copy(alpha = 0.95f))
            .pointerInput(Unit) {
                // Single-tap on the backdrop dismisses, matching the bitmap overlay.
                detectTapGestures(onTap = { onDismiss() })
            },
    ) {
        coil3.compose.AsyncImage(
            model = url,
            contentDescription = description,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y,
                )
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        },
                    )
                },
        )
        IconButton(
            onClick = onDismiss,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(8.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.4f))
                .handCursor(),
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(Res.string.image_viewer_close),
                tint = Color.White,
            )
        }
        ViewerZoomControls(
            scale = scale,
            onZoomIn = { scale = (scale * 1.5f).coerceIn(1f, 5f) },
            onZoomOut = {
                scale = (scale / 1.5f).coerceIn(1f, 5f)
                if (scale <= 1f) offset = Offset.Zero
            },
            onReset = {
                scale = 1f
                offset = Offset.Zero
            },
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
        )
    }
}

/** Escape dismisses the viewer on desktop/web; requests focus so key events arrive. */
@Composable
private fun Modifier.viewerKeyboard(onDismiss: () -> Unit): Modifier {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    return this
        .focusRequester(focusRequester)
        .focusable()
        .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                onDismiss()
                true
            } else {
                false
            }
        }
}

@Composable
private fun ViewerZoomControls(
    scale: Float,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ViewerZoomButton("−", stringResource(Res.string.image_viewer_zoom_out), onZoomOut)
        ViewerZoomButton(
            if (scale > 1f) "${((scale * 10).toInt() / 10f)}×" else "1×",
            stringResource(Res.string.image_viewer_zoom_reset),
            onReset,
        )
        ViewerZoomButton("+", stringResource(Res.string.image_viewer_zoom_in), onZoomIn)
    }
}

@Composable
private fun ViewerZoomButton(
    symbol: String,
    description: String,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .handCursor()
            .semantics { contentDescription = description },
    ) {
        Text(symbol, color = Color.White)
    }
}
