package com.example.feature.chats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.MarkChatUnread
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.UserAvatar
import com.example.data.model.MessageRequest
import com.example.data.model.PublicProfile
import com.example.data.model.TimeFormatters
import com.example.ui.theme.NovaTheme

@Composable
fun MessageRequestsCard(
    requests: List<MessageRequest>,
    profilesById: Map<String, PublicProfile>,
    onAccept: (MessageRequest) -> Unit,
    onDecline: (MessageRequest) -> Unit,
    onBlock: (MessageRequest) -> Unit,
    onReport: (MessageRequest, String) -> Unit
) {
    var reportTarget by remember { mutableStateOf<MessageRequest?>(null) }
    var reportReason by remember { mutableStateOf("") }

    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .testTag("message_requests_card"),
        cornerRadius = 22.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.MarkChatUnread,
                    contentDescription = null,
                    tint = NovaTheme.colors.accentOrange,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Message requests (${requests.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = NovaTheme.colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "Pending",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTheme.colors.accentPeachLink
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            requests.forEach { request ->
                val senderProfile = profilesById[request.senderId]
                val displayName = senderProfile?.displayName?.ifBlank { null }
                    ?: request.senderName.ifBlank { "Nova User" }
                val username = senderProfile?.username?.ifBlank { null }
                    ?: request.senderUsername.ifBlank { "user" }
                val gradient = senderProfile?.avatarGradient?.ifBlank { null }
                    ?: request.senderGradient.ifBlank { "caramel" }
                val avatarData = senderProfile?.avatarData.orEmpty()
                val reqKey = request.id.ifBlank { request.requestId }
                var menuOpen by remember(reqKey) { mutableStateOf(false) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(NovaTheme.colors.blackCard.copy(alpha = 0.55f))
                        .border(1.dp, NovaTheme.colors.glassBorder.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(
                            name = displayName,
                            gradientKey = gradient,
                            avatarData = avatarData,
                            size = 42.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTheme.colors.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@$username • ${TimeFormatters.relativeTime(request.updatedAt ?: request.createdAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTheme.colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.testTag("message_request_more_$reqKey")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = "Request actions",
                                    tint = NovaTheme.colors.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                containerColor = NovaTheme.colors.blackCard
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Block,
                                            contentDescription = null,
                                            tint = NovaTheme.colors.textPrimary
                                        )
                                    },
                                    text = { Text("Block sender", color = NovaTheme.colors.textPrimary) },
                                    onClick = {
                                        menuOpen = false
                                        onBlock(request)
                                    },
                                    modifier = Modifier.testTag("block_message_request_$reqKey")
                                )
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Flag,
                                            contentDescription = null,
                                            tint = NovaTheme.colors.accentOrange
                                        )
                                    },
                                    text = { Text("Report request", color = NovaTheme.colors.textPrimary) },
                                    onClick = {
                                        menuOpen = false
                                        reportReason = ""
                                        reportTarget = request
                                    },
                                    modifier = Modifier.testTag("report_message_request_$reqKey")
                                )
                            }
                        }
                    }

                    if (request.introMessage.isNotBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = request.introMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTheme.colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(NovaTheme.colors.glassFill)
                                .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(50))
                                .testTag("decline_message_request_$reqKey")
                                .clickable { onDecline(request) }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = null,
                                    tint = NovaTheme.colors.textSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Decline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTheme.colors.textSecondary
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .background(NovaTheme.colors.accentOrange)
                                .testTag("accept_message_request_$reqKey")
                                .clickable { onAccept(request) }
                                .padding(horizontal = 18.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Accept",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    reportTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { reportTarget = null },
            containerColor = NovaTheme.colors.blackCard,
            title = {
                Text(
                    text = "Report ${target.senderName.ifBlank { "request" }}",
                    color = NovaTheme.colors.textPrimary
                )
            },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it.take(300) },
                    placeholder = {
                        Text(
                            text = "Optional details (spam, harassment, etc.)",
                            color = NovaTheme.colors.textMuted
                        )
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = NovaTheme.colors.textPrimary,
                        unfocusedTextColor = NovaTheme.colors.textPrimary,
                        focusedBorderColor = NovaTheme.colors.accentOrange,
                        unfocusedBorderColor = NovaTheme.colors.glassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("report_reason_input")
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onReport(target, reportReason.trim())
                        reportTarget = null
                    },
                    modifier = Modifier.testTag("confirm_report_button")
                ) {
                    Text("Submit", color = NovaTheme.colors.accentOrange)
                }
            },
            dismissButton = {
                TextButton(onClick = { reportTarget = null }) {
                    Text("Cancel", color = NovaTheme.colors.textSecondary)
                }
            }
        )
    }
}

@Composable
fun MessageRequestComposerDialog(
    targetProfile: PublicProfile,
    onSend: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var introText by remember(targetProfile.userId) { mutableStateOf("") }
    val normalized = MessageRequestPolicy.normalizeIntroMessage(introText)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NovaTheme.colors.blackCard,
        title = {
            Text(
                text = "Message ${targetProfile.displayName}",
                color = NovaTheme.colors.textPrimary
            )
        },
        text = {
            Column {
                Text(
                    text = "Send a short intro request. They must accept before you can start a direct chat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NovaTheme.colors.textSecondary
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = introText,
                    onValueChange = { introText = it.take(MessageRequestPolicy.MAX_INTRO_LENGTH) },
                    placeholder = {
                        Text("Say hi...", color = NovaTheme.colors.textMuted)
                    },
                    maxLines = 4,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = NovaTheme.colors.textPrimary,
                        unfocusedTextColor = NovaTheme.colors.textPrimary,
                        focusedBorderColor = NovaTheme.colors.accentOrange,
                        unfocusedBorderColor = NovaTheme.colors.glassBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("message_request_intro_input")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${introText.length}/${MessageRequestPolicy.MAX_INTRO_LENGTH}",
                    style = MaterialTheme.typography.labelSmall,
                    color = NovaTheme.colors.textMuted
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = normalized != null,
                onClick = {
                    if (normalized != null) onSend(normalized)
                },
                modifier = Modifier.testTag("send_message_request_confirm")
            ) {
                Text(
                    text = "Send request",
                    color = if (normalized != null) NovaTheme.colors.accentOrange else NovaTheme.colors.textMuted
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = NovaTheme.colors.textSecondary)
            }
        }
    )
}
