package com.example.feature.updates

import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.GlassTextField
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.UserAvatar
import com.example.core.media.ImageCompressionHelper
import com.example.data.model.PublicProfile
import com.example.data.model.StatusUpdate
import com.example.data.model.TimeFormatters
import com.example.data.model.UiState
import com.example.data.repository.UpdatesRepository
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.WallpaperPresets
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class UpdatesViewModel(
    private val currentUserId: String,
    private val repository: UpdatesRepository
) : ViewModel() {

    private val _posting = MutableStateFlow(false)
    val posting: StateFlow<Boolean> = _posting.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val updatesState: StateFlow<UiState<List<StatusUpdate>>> = repository.observeActiveUpdates(currentUserId)
        .map<List<StatusUpdate>, UiState<List<StatusUpdate>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            Log.w(TAG, "Error observing updates", root)
            emit(
                UiState.Error(
                    com.example.core.firebase.friendlyUserMessage(
                        root,
                        "Couldn't load updates right now. Please check your internet connection."
                    )
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun postUpdate(
        author: PublicProfile,
        body: String,
        imageData: String?,
        backgroundStyle: String,
        audienceUids: List<String>,
        onSuccess: () -> Unit
    ) {
        if (_posting.value) return
        _posting.value = true
        viewModelScope.launch {
            val res = repository.postStatusUpdate(author, body, imageData, backgroundStyle, audienceUids)
            _posting.value = false
            res.onSuccess { onSuccess() }
                .onFailure {
                    _errorMessage.value = com.example.core.firebase.friendlyUserMessage(
                        it,
                        "Couldn't post your update. Please check your internet."
                    )
                }
        }
    }

    fun markViewed(updateId: String) {
        viewModelScope.launch {
            repository.markUpdateViewed(updateId)
        }
    }

    fun deleteUpdate(updateId: String) {
        viewModelScope.launch {
            repository.deleteStatusUpdate(updateId)
                .onFailure {
                    _errorMessage.value = com.example.core.firebase.friendlyUserMessage(
                        it,
                        "Couldn't delete update. Please try again."
                    )
                }
        }
    }

    private companion object {
        const val TAG = "UpdatesVM"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdatesScreen(
    currentUserId: String,
    myProfile: PublicProfile?,
    contactProfiles: List<PublicProfile>,
    updatesState: UiState<List<StatusUpdate>>,
    posting: Boolean,
    onPostUpdate: (body: String, imageData: String?, bgStyle: String, audienceUids: List<String>, onDone: () -> Unit) -> Unit,
    onMarkViewed: (String) -> Unit,
    onDeleteUpdate: (String) -> Unit,
    contentBottomPadding: PaddingValues = PaddingValues(bottom = 110.dp)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showComposer by remember { mutableStateOf(false) }
    var viewingUpdate by remember { mutableStateOf<StatusUpdate?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Updates",
                    style = MaterialTheme.typography.headlineMedium,
                    color = NovaTheme.colors.textPrimary
                )
                Text(
                    text = "Visible to selected contacts for 24 hours",
                    style = MaterialTheme.typography.labelMedium,
                    color = NovaTheme.colors.textMuted
                )
            }
            RoundIconButton(
                icon = Icons.Outlined.Add,
                contentDescription = "New 24-hour update",
                onClick = { showComposer = true },
                tag = "updates_create_button"
            )
        }

        when (updatesState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = NovaTheme.colors.accentPeachLink)
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    ErrorBanner(message = updatesState.message)
                }
            }
            is UiState.Success -> {
                val updates = updatesState.data
                if (updates.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 110.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        EmptyStateCard(
                            icon = Icons.Outlined.RadioButtonChecked,
                            title = "No active updates",
                            subtitle = "Share a text note or photo update that automatically disappears after 24 hours.",
                            actionLabel = "Share an update",
                            onAction = { showComposer = true }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("updates_list"),
                        contentPadding = PaddingValues(
                            horizontal = 20.dp,
                            vertical = 8.dp
                        ).let {
                            PaddingValues(
                                start = 20.dp,
                                end = 20.dp,
                                top = 8.dp,
                                bottom = contentBottomPadding.calculateBottomPadding()
                            )
                        },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(updates, key = { it.id }) { update ->
                            val isMine = update.authorId == currentUserId
                            val viewedByMe = currentUserId in update.viewedByUids
                            GlassSurface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewingUpdate = update },
                                cornerRadius = 18.dp,
                                borderColor = if (!viewedByMe && !isMine) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorder
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(54.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = 2.dp,
                                                color = if (!viewedByMe && !isMine) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorderStrong,
                                                shape = CircleShape
                                            )
                                            .padding(3.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        UserAvatar(
                                            name = update.authorName,
                                            gradientKey = update.authorGradient,
                                            size = 46.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isMine) "My update" else update.authorName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = NovaTheme.colors.textPrimary
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = update.body.ifBlank { "Photo update" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NovaTheme.colors.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = TimeFormatters.relativeTime(update.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NovaTheme.colors.textMuted
                                        )
                                        if (isMine) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Outlined.Visibility,
                                                    contentDescription = "Views",
                                                    tint = NovaTheme.colors.accentPeachLink,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "${(update.viewedByUids.size - 1).coerceAtLeast(0)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = NovaTheme.colors.accentPeachLink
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
    }

    // Create 24-Hour Update Sheet
    if (showComposer) {
        var text by remember { mutableStateOf("") }
        var selectedBg by remember { mutableStateOf("mocha_dusk") }
        var pickedImageData by remember { mutableStateOf<String?>(null) }

        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri != null) {
                scope.launch {
                    pickedImageData = ImageCompressionHelper.compressUriToDataUri(context, uri)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showComposer = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = NovaTheme.colors.blackCard
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text("New 24-hour update", style = MaterialTheme.typography.titleLarge, color = NovaTheme.colors.textPrimary)
                Spacer(modifier = Modifier.height(14.dp))
                GlassTextField(
                    label = "What's happening?",
                    value = text,
                    onValueChange = { text = it.take(500) },
                    placeholder = "Share a moment with your contacts...",
                    singleLine = false,
                    tag = "update_body_input"
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Background presets
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WallpaperPresets.entries.take(5).forEach { (key, stops) ->
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(stops))
                                .border(
                                    width = if (selectedBg == key) 2.dp else 1.dp,
                                    color = if (selectedBg == key) NovaTheme.colors.accentOrange else NovaTheme.colors.glassBorder,
                                    shape = CircleShape
                                )
                                .clickable { selectedBg = key }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            photoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = "Attach photo",
                            tint = NovaTheme.colors.accentPeachLink,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (pickedImageData != null) "Photo ready" else "Add photo",
                            color = NovaTheme.colors.accentPeachLink
                        )
                    }
                }
                Spacer(modifier = Modifier.height(18.dp))
                PrimaryButton(
                    text = "Share for 24 hours",
                    loading = posting,
                    enabled = text.isNotBlank() || pickedImageData != null,
                    onClick = {
                        val audience = contactProfiles.map { it.userId }.distinct()
                        onPostUpdate(text, pickedImageData, selectedBg, audience) {
                            showComposer = false
                        }
                    },
                    tag = "update_publish_button"
                )
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Full-screen Update Viewer Dialog
    viewingUpdate?.let { update ->
        LaunchedEffect(update.id) {
            if (currentUserId !in update.viewedByUids) {
                onMarkViewed(update.id)
            }
        }
        val bgColors = WallpaperPresets[update.backgroundStyle] ?: WallpaperPresets.getValue("mocha_dusk")
        val bmp = remember(update.imageData) {
            if (update.imageData.isNotBlank()) {
                try {
                    val b64 = update.imageData.substringAfter("base64,", update.imageData)
                    val bytes = Base64.decode(b64, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            } else null
        }

        Dialog(
            onDismissRequest = { viewingUpdate = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(bgColors))
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Update photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.35f))
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatar(update.authorName, update.authorGradient, size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = update.authorName,
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTheme.colors.textPrimary
                            )
                            Text(
                                text = TimeFormatters.relativeTime(update.createdAt),
                                style = MaterialTheme.typography.labelSmall,
                                color = NovaTheme.colors.textSecondary
                            )
                        }
                        if (update.authorId == currentUserId) {
                            RoundIconButton(
                                icon = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete update",
                                onClick = {
                                    onDeleteUpdate(update.id)
                                    viewingUpdate = null
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        RoundIconButton(
                            icon = Icons.Outlined.Close,
                            contentDescription = "Close update",
                            onClick = { viewingUpdate = null }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (update.body.isNotBlank()) {
                            GlassSurface(cornerRadius = 22.dp) {
                                Text(
                                    text = update.body,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = NovaTheme.colors.textPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(24.dp)
                                )
                            }
                        }
                    }

                    if (update.authorId == currentUserId) {
                        val otherViewers = update.viewedByUids.filter { it != currentUserId }
                        GlassSurface(
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            cornerRadius = 20.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Visibility,
                                    contentDescription = null,
                                    tint = NovaTheme.colors.accentPeachLink,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Viewed by ${otherViewers.size} contact${if (otherViewers.size == 1) "" else "s"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NovaTheme.colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
