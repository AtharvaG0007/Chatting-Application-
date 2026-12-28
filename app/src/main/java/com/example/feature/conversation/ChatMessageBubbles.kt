package com.example.feature.conversation

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.LooksOne
import androidx.compose.material.icons.outlined.Reply
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.designsystem.UserAvatar
import com.example.data.model.ChatMessage
import com.example.data.model.TimeFormatters
import com.example.ui.theme.NovaTheme
import kotlin.math.roundToInt

private val MentionRegex = Regex("@[a-zA-Z0-9._]+")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageBubbleRow(
    message: ChatMessage,
    isOutgoing: Boolean,
    isGroup: Boolean,
    showSenderName: Boolean,
    showAvatar: Boolean,
    senderAvatarData: String,
    isBookmarked: Boolean,
    isPlayingVoice: Boolean,
    highlightQuery: String,
    deliveryState: MessageDeliveryState = if (message.readByUids.size > 1) MessageDeliveryState.READ else MessageDeliveryState.SENT,
    onRetrySend: (() -> Unit)? = null,
    onLongPress: () -> Unit,
    onSwipeReply: () -> Unit,
    onOpenMedia: (List<String>) -> Unit,
    onOpenViewOnce: (ChatMessage) -> Unit,
    onTogglePlayVoice: (ChatMessage) -> Unit
) {
    var dragOffsetX by remember(message.id) { mutableFloatStateOf(0f) }
    val animatedOffset by animateFloatAsState(targetValue = dragOffsetX, label = "swipeReplyOffset")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(message.id, message.deleted) {
                if (!message.deleted) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (dragOffsetX > 72f) {
                                onSwipeReply()
                            }
                            dragOffsetX = 0f
                        },
                        onDragCancel = { dragOffsetX = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (dragOffsetX + dragAmount).coerceIn(0f, 110f)
                            dragOffsetX = next
                        }
                    )
                }
            }
    ) {
        if (animatedOffset > 16f) {
            Icon(
                imageVector = Icons.Outlined.Reply,
                contentDescription = "Swipe to reply",
                tint = NovaTheme.colors.accentPeachLink.copy(alpha = (animatedOffset / 90f).coerceIn(0f, 1f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
                    .size(20.dp)
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(animatedOffset.roundToInt(), 0) },
            horizontalArrangement = if (isOutgoing) Arrangement.End else Arrangement.Start,
            verticalAlignment = Alignment.Bottom
        ) {
            if (!isOutgoing) {
                if (showAvatar) {
                    UserAvatar(
                        name = message.senderName,
                        gradientKey = message.senderGradient,
                        avatarData = senderAvatarData,
                        size = 32.dp
                    )
                } else {
                    Spacer(modifier = Modifier.width(32.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(
                horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = 290.dp)
            ) {
                when {
                    // 1. Big expressive Sticker message (WhatsApp & Snapchat style)
                    message.messageType == "sticker" && !message.deleted -> {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .combinedClickable(onClick = {}, onLongClick = onLongPress)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(text = message.body, fontSize = 54.sp)
                        }
                    }

                    // 2. View-Once ephemeral photo pill (Snapchat & WhatsApp style)
                    message.messageType == "view_once" && !message.deleted -> {
                        val opened = message.viewOnceOpened
                        val shape = RoundedCornerShape(20.dp)
                        Row(
                            modifier = Modifier
                                .clip(shape)
                                .background(if (isOutgoing) NovaTheme.colors.sentBubble else NovaTheme.colors.receivedBubble)
                                .border(
                                    width = 1.dp,
                                    color = if (!opened) NovaTheme.colors.accentOrange.copy(alpha = 0.65f) else NovaTheme.colors.glassBorder,
                                    shape = shape
                                )
                                .combinedClickable(
                                    onClick = { if (!opened) onOpenViewOnce(message) },
                                    onLongClick = onLongPress
                                )
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (!opened) NovaTheme.colors.accentOrange.copy(alpha = 0.22f)
                                        else NovaTheme.colors.glassFill
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (!opened) Icons.Outlined.LooksOne else Icons.Outlined.VisibilityOff,
                                    contentDescription = "View once photo",
                                    tint = if (!opened) NovaTheme.colors.accentOrange else NovaTheme.colors.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (opened) "Opened" else "Photo • View once",
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        fontStyle = if (opened) FontStyle.Italic else FontStyle.Normal
                                    ),
                                    color = if (opened) NovaTheme.colors.textMuted else NovaTheme.colors.textPrimary
                                )
                                if (!opened && message.body.isNotBlank()) {
                                    Text(
                                        text = message.body,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NovaTheme.colors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    // 3. Voice Note Message Bubble with Waveform & Play/Stop
                    message.messageType == "voice" && !message.deleted -> {
                        val shape = RoundedCornerShape(22.dp)
                        Row(
                            modifier = Modifier
                                .clip(shape)
                                .background(if (isOutgoing) NovaTheme.colors.sentBubble else NovaTheme.colors.receivedBubble)
                                .border(
                                    width = 1.dp,
                                    color = if (isPlayingVoice) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorder,
                                    shape = shape
                                )
                                .combinedClickable(
                                    onClick = { onTogglePlayVoice(message) },
                                    onLongClick = onLongPress
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(NovaTheme.colors.accentOrange),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlayingVoice) "Stop voice note" else "Play voice note",
                                    tint = Color.Black,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            VoiceWaveformBars(active = isPlayingVoice)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = TimeFormatters.formatDuration(message.voiceDurationSec.coerceAtLeast(1L)),
                                style = MaterialTheme.typography.labelMedium,
                                color = NovaTheme.colors.textSecondary
                            )
                        }
                    }

                    else -> {
                        // Multi-photo tilted PhotoStack
                        if (message.mediaItems.size > 1 && !message.deleted) {
                            PhotoStackView(
                                mediaItems = message.mediaItems,
                                onClick = { onOpenMedia(message.mediaItems) },
                                onLongPress = onLongPress
                            )
                            if (message.body.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                            }
                        } else if (message.mediaItems.size == 1 && !message.deleted) {
                            val bmp = rememberDecodedDataUri(message.mediaItems.first())
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(width = 216.dp, height = 186.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(18.dp))
                                        .combinedClickable(
                                            onClick = { onOpenMedia(message.mediaItems) },
                                            onLongClick = onLongPress
                                        )
                                )
                                if (message.body.isNotBlank()) Spacer(modifier = Modifier.height(6.dp))
                            }
                        }

                        if (message.body.isNotBlank() || message.fileName.isNotBlank() || message.deleted) {
                            val bubbleShape = RoundedCornerShape(if (isOutgoing) 22.dp else 18.dp)
                            val isSearchMatch = highlightQuery.isNotBlank() &&
                                message.body.contains(highlightQuery, ignoreCase = true)
                            val bubbleModifier = Modifier
                                .clip(bubbleShape)
                                .background(if (isOutgoing) NovaTheme.colors.sentBubble else NovaTheme.colors.receivedBubble)
                                .border(
                                    width = if (isSearchMatch) 1.5.dp else 1.dp,
                                    color = when {
                                        isSearchMatch -> NovaTheme.colors.accentOrange
                                        isOutgoing -> NovaTheme.colors.glassBorder
                                        else -> NovaTheme.colors.receivedBubbleBorder
                                    },
                                    shape = bubbleShape
                                )
                                .combinedClickable(onClick = {}, onLongClick = onLongPress)
                                .padding(horizontal = 16.dp, vertical = 11.dp)

                            Column(modifier = bubbleModifier) {
                                if (showSenderName && isGroup) {
                                    Text(
                                        text = message.senderName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = NovaTheme.colors.accentPeachLink
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                }

                                if (message.replyToPreview.isNotBlank() && !message.deleted) {
                                    Column(
                                        modifier = Modifier
                                            .padding(bottom = 6.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.White.copy(alpha = 0.08f))
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = message.replyToSender.ifBlank { "Reply" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTheme.colors.accentPeachLink
                                        )
                                        Text(
                                            text = message.replyToPreview,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NovaTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (message.fileName.isNotBlank() && !message.deleted) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(bottom = if (message.body.isNotBlank()) 6.dp else 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Description,
                                            contentDescription = "Document attachment",
                                            tint = NovaTheme.colors.accentPeachLink,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = message.fileName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NovaTheme.colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (message.body.isNotBlank() || message.deleted) {
                                    val displayText = if (message.deleted) "This message was deleted" else message.body
                                    val accentColor = NovaTheme.colors.accentPeachLink
                                    val annotated = remember(displayText, message.deleted, accentColor) {
                                        buildAnnotatedString {
                                            if (message.deleted) {
                                                append(displayText)
                                            } else {
                                                var cursor = 0
                                                MentionRegex.findAll(displayText).forEach { match ->
                                                    if (match.range.first > cursor) {
                                                        append(displayText.substring(cursor, match.range.first))
                                                    }
                                                    withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Medium)) {
                                                        append(match.value)
                                                    }
                                                    cursor = match.range.last + 1
                                                }
                                                if (cursor < displayText.length) {
                                                    append(displayText.substring(cursor))
                                                }
                                            }
                                        }
                                    }
                                    Text(
                                        text = annotated,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontStyle = if (message.deleted) FontStyle.Italic else FontStyle.Normal
                                        ),
                                        color = if (message.deleted) NovaTheme.colors.textMuted else NovaTheme.colors.textPrimary
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .align(Alignment.End)
                                        .padding(top = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (isBookmarked) {
                                        Icon(
                                            imageVector = Icons.Rounded.Bookmark,
                                            contentDescription = "Bookmarked",
                                            tint = NovaTheme.colors.accentPeachLink,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                    if (message.edited && !message.deleted) {
                                        Text(
                                            text = "Edited",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                            color = NovaTheme.colors.textMuted
                                        )
                                    }
                                    if (isOutgoing) {
                                        when (deliveryState) {
                                            MessageDeliveryState.SENDING -> {
                                                Icon(
                                                    imageVector = Icons.Outlined.Schedule,
                                                    contentDescription = "Sending",
                                                    tint = NovaTheme.colors.textMuted,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                            MessageDeliveryState.FAILED -> {
                                                Icon(
                                                    imageVector = Icons.Outlined.ErrorOutline,
                                                    contentDescription = "Failed to send, tap to retry",
                                                    tint = NovaTheme.colors.destructive,
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .then(if (onRetrySend != null) Modifier.clickable { onRetrySend() } else Modifier)
                                                )
                                            }
                                            MessageDeliveryState.READ -> {
                                                Icon(
                                                    imageVector = Icons.Outlined.DoneAll,
                                                    contentDescription = "Read",
                                                    tint = NovaTheme.colors.accentOrange,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                            MessageDeliveryState.SENT -> {
                                                Icon(
                                                    imageVector = Icons.Outlined.Done,
                                                    contentDescription = "Sent",
                                                    tint = NovaTheme.colors.textMuted,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Reaction pills (merges legacy reactions + self-keyed reactionByUid)
                val effectiveReactions = remember(message.reactions, message.reactionByUid) {
                    message.effectiveReactions()
                }
                if (effectiveReactions.isNotEmpty() && !message.deleted) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        effectiveReactions.entries.take(5).forEach { (emoji, uids) ->
                            if (uids.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(NovaTheme.colors.blackCard.copy(alpha = 0.85f))
                                        .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(12.dp))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = emoji, fontSize = 12.sp)
                                    if (uids.size > 1) {
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = uids.size.toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTheme.colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceWaveformBars(active: Boolean) {
    val heights = remember { listOf(8, 16, 22, 12, 24, 18, 10, 20, 15, 22, 12, 9) }
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        heights.forEachIndexed { idx, h ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(h.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (active && idx % 2 == 0) NovaTheme.colors.accentOrange
                        else NovaTheme.colors.textPrimary.copy(alpha = if (active) 0.85f else 0.50f)
                    )
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoStackView(
    mediaItems: List<String>,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val previewItems = mediaItems.take(3)
    Box(
        modifier = Modifier
            .size(width = 216.dp, height = 160.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        contentAlignment = Alignment.Center
    ) {
        val rotations = listOf(-6f, 5f, 0f)
        val xOffsets = listOf((-10).dp, 12.dp, 0.dp)
        val yOffsets = listOf(4.dp, (-2).dp, 0.dp)

        previewItems.forEachIndexed { index, dataUri ->
            val bmp = rememberDecodedDataUri(dataUri, maxDimPx = 384)
            val slot = if (previewItems.size == 2) index + 1 else index
            Box(
                modifier = Modifier
                    .offset(x = xOffsets[slot], y = yOffsets[slot])
                    .rotate(rotations[slot])
                    .size(width = 166.dp, height = 136.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(NovaTheme.colors.blackCard)
                    .border(2.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(18.dp))
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Photo stack item",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (mediaItems.size > 3) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "+${mediaItems.size - 3}",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White
                )
            }
        }
    }
}

@Composable
fun rememberDecodedDataUri(
    dataUri: String,
    maxDimPx: Int = com.example.core.media.BitmapDataUriCache.DEFAULT_MAX_DIM_PX
): ImageBitmap? {
    val state = androidx.compose.runtime.produceState(
        initialValue = com.example.core.media.BitmapDataUriCache.getCachedOrNull(dataUri, maxDimPx),
        key1 = dataUri,
        key2 = maxDimPx
    ) {
        value = com.example.core.media.BitmapDataUriCache.getOrDecodeAsync(dataUri, maxDimPx)
    }
    return state.value
}

fun decodeDataUri(
    dataUri: String,
    maxDimPx: Int = com.example.core.media.BitmapDataUriCache.DEFAULT_MAX_DIM_PX
): ImageBitmap? =
    com.example.core.media.BitmapDataUriCache.getOrDecode(dataUri, maxDimPx)
