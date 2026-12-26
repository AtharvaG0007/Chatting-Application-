package com.example.navigation

import android.Manifest
import android.app.Application
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.auth.attemptAutoSignIn
import com.example.core.auth.authStateFlow
import com.example.core.auth.performSignOut
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.FloatingNavBar
import com.example.core.designsystem.GlobalThemeBackground
import com.example.core.designsystem.LocalGlobalThemeBackground
import com.example.core.designsystem.MainTab
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.StatusBanner
import com.example.core.designsystem.UserAvatar
import com.example.core.firebase.NetworkMonitor
import com.example.core.firebase.PresenceSessionController
import com.example.core.media.BitmapDataUriCache
import com.example.core.notifications.DiscreetNotificationHelper
import com.example.core.notifications.DiscreetNotificationWatcher
import com.example.core.notifications.InAppNotificationOverlay
import com.example.core.security.LocalPrefsStore
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.ChatRepository
import com.example.data.repository.GameRepository
import com.example.data.repository.ProfileCache
import com.example.data.repository.ProfileRepository
import com.example.data.repository.UpdatesRepository
import com.example.feature.auth.IntroScreen
import com.example.feature.auth.LoginScreen
import com.example.feature.auth.RegisterScreen
import com.example.feature.auth.SplashIntroScreen
import com.example.feature.avatar.SnapAvatarConfig
import com.example.feature.avatar.SnapAvatarStudioSheet
import com.example.feature.calculator.CalculatorAutoLock
import com.example.feature.camera.CameraCaptureScreen
import com.example.feature.camera.CapturedSnapPayload
import com.example.feature.chats.ChatsScreen
import com.example.feature.chats.ChatsViewModel
import com.example.feature.chats.NewChatBottomSheet
import com.example.feature.conversation.ChatRoomScreen
import com.example.feature.conversation.ChatRoomViewModel
import com.example.feature.games.GameArenaRoute
import com.example.feature.games.GamesHubScreen
import com.example.feature.games.GamesViewModel
import com.example.feature.profile.ContactProfileScreen
import com.example.feature.profile.MyProfileScreen
import com.example.feature.updates.UpdatesViewModel
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.NovaChatTheme
import com.example.ui.theme.NovaTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val ROUTE_SPLASH = "splash"
private const val ROUTE_INTRO = "intro"
private const val ROUTE_LOGIN = "login"
private const val ROUTE_REGISTER = "register"

private const val ROUTE_HOME = "home"
private const val ROUTE_CHAT = "chat/{conversationId}"
private const val ROUTE_CONTACT_PROFILE = "contact_profile/{conversationId}"
private const val ROUTE_CAMERA = "camera/{conversationId}"
private const val ROUTE_GAME = "game/{gameId}"
private const val ROUTE_BOT_GAME = "bot_game/{gameType}"

@Composable
fun NovaAppRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localPrefsStore = remember(context) { LocalPrefsStore(context.applicationContext) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by Firebase.auth.authStateFlow()
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val introSeen by localPrefsStore.introSeenFlow
        .collectAsStateWithLifecycle(initialValue = null)

    val appThemeKey by localPrefsStore.appThemeKeyFlow
        .collectAsStateWithLifecycle(initialValue = "mocha")

    val appThemeBg by localPrefsStore.appThemeBackgroundFlow
        .collectAsStateWithLifecycle(initialValue = GlobalThemeBackground())

    var autoSignInChecked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!autoSignInChecked) {
            autoSignInChecked = true
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = {},
                onUnauthenticated = {}
            )
        }
    }

    NovaChatTheme(themePreset = AppThemePreset.fromKey(appThemeKey)) {
        CompositionLocalProvider(LocalGlobalThemeBackground provides appThemeBg) {
            val user = currentUser
            if (user == null) {
                if (introSeen == null) {
                    NovaBackground(variant = BackgroundVariant.Base) {}
                } else {
                    UnauthenticatedNavHost(
                        showSplashFirst = introSeen == false,
                        onMarkIntroSeen = { scope.launch { localPrefsStore.markIntroSeen() } },
                        onSavePendingProfile = { fullName, username ->
                            scope.launch { localPrefsStore.savePendingRegistration(fullName, username) }
                        }
                    )
                }
            } else {
                val uid = user.uid
                key(uid) {
                    AuthenticatedAppHost(
                        currentUserId = uid,
                        appThemeKey = appThemeKey,
                        appThemeBg = appThemeBg,
                        onApplyAppTheme = { key, bgType, bgValue, bgDim ->
                            scope.launch {
                                localPrefsStore.saveAppThemeKey(key)
                                localPrefsStore.saveAppThemeBackground(bgType, bgValue, bgDim)
                            }
                        },
                        onSignOutRequest = { beforeSignOut ->
                            performSignOut(
                                credentialManager = credentialManager,
                                scope = scope,
                                beforeSignOut = {
                                    DiscreetNotificationWatcher.stop()
                                    ProfileCache.clear()
                                    BitmapDataUriCache.clear()
                                    beforeSignOut()
                                }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UnauthenticatedNavHost(
    showSplashFirst: Boolean,
    onMarkIntroSeen: () -> Unit,
    onSavePendingProfile: (String, String) -> Unit
) {
    val navController = rememberNavController()
    val startDestination = remember(showSplashFirst) {
        if (showSplashFirst) ROUTE_SPLASH else ROUTE_INTRO
    }

    NavHost(
        navController = navController,
        startDestination = startDestination
    ) {
        composable(ROUTE_SPLASH) {
            SplashIntroScreen(
                onFinished = {
                    onMarkIntroSeen()
                    navController.navigate(ROUTE_INTRO) {
                        popUpTo(ROUTE_SPLASH) { inclusive = true }
                    }
                }
            )
        }
        composable(ROUTE_INTRO) {
            IntroScreen(
                onGetStarted = { navController.navigate(ROUTE_REGISTER) },
                onAlreadyHaveAccount = { navController.navigate(ROUTE_LOGIN) }
            )
        }
        composable(ROUTE_LOGIN) {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onNavigateToRegister = {
                    navController.navigate(ROUTE_REGISTER) {
                        popUpTo(ROUTE_LOGIN) { inclusive = true }
                    }
                },
                onAuthSuccess = {}
            )
        }
        composable(ROUTE_REGISTER) {
            RegisterScreen(
                onBack = { navController.popBackStack() },
                onNavigateToLogin = {
                    navController.navigate(ROUTE_LOGIN) {
                        popUpTo(ROUTE_REGISTER) { inclusive = true }
                    }
                },
                onSavePendingProfile = onSavePendingProfile,
                onAuthSuccess = {}
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedAppHost(
    currentUserId: String,
    appThemeKey: String,
    appThemeBg: GlobalThemeBackground,
    onApplyAppTheme: (themeKey: String, bgType: String, bgValue: String, bgDim: Float) -> Unit,
    onSignOutRequest: (beforeSignOut: suspend () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            DiscreetNotificationWatcher.startIfSignedIn(context)
        }
    }

    val networkMonitor = remember(context) { NetworkMonitor(context.applicationContext) }
    val appProfileRepo = remember(context) {
        ProfileRepository(
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        )
    }

    LaunchedEffect(currentUserId) {
        DiscreetNotificationHelper.ensureChannel(context)
        DiscreetNotificationWatcher.startIfSignedIn(context)
        DiscreetNotificationWatcher.setAppUnlockedAndVisible(true)
        PresenceSessionController.startForegroundSession(
            userId = currentUserId,
            profileRepository = appProfileRepo,
            networkMonitor = networkMonitor
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DiscreetNotificationHelper.hasNotificationPermission(context)
        ) {
            CalculatorAutoLock.suppressNextAutoLock()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(currentUserId, lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    DiscreetNotificationWatcher.setAppUnlockedAndVisible(true)
                    PresenceSessionController.startForegroundSession(
                        userId = currentUserId,
                        profileRepository = appProfileRepo,
                        networkMonitor = networkMonitor
                    )
                }
                androidx.lifecycle.Lifecycle.Event.ON_STOP -> {
                    DiscreetNotificationWatcher.setAppUnlockedAndVisible(false)
                    PresenceSessionController.stopForegroundSession(releaseOnlineFlag = true)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            DiscreetNotificationWatcher.setAppUnlockedAndVisible(false)
            PresenceSessionController.stopForegroundSession(releaseOnlineFlag = true)
        }
    }

    val chatsViewModel: ChatsViewModel = viewModel(
        key = "chats_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                ChatsViewModel(
                    currentUserId = currentUserId,
                    profileRepository = ProfileRepository(db),
                    chatRepository = ChatRepository(db),
                    localPrefsStore = LocalPrefsStore(app)
                )
            }
        }
    )

    val updatesViewModel: UpdatesViewModel = viewModel(
        key = "updates_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                UpdatesViewModel(
                    currentUserId = currentUserId,
                    repository = UpdatesRepository(db)
                )
            }
        }
    )

    val gamesViewModel: GamesViewModel = viewModel(
        key = "games_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) as Application
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                GamesViewModel(
                    currentUserId = currentUserId,
                    gameRepository = GameRepository(db)
                )
            }
        }
    )

    val chatsState by chatsViewModel.uiState.collectAsStateWithLifecycle()
    val chatsMessage by chatsViewModel.actionMessage.collectAsStateWithLifecycle()
    val gamesHubState by gamesViewModel.hubState.collectAsStateWithLifecycle()
    val gamesNotice by gamesViewModel.notice.collectAsStateWithLifecycle()
    val creatingGame by gamesViewModel.creating.collectAsStateWithLifecycle()
    var lastSnackbarIsError by remember { mutableStateOf(false) }

    LaunchedEffect(chatsMessage) {
        val notice = chatsMessage
        if (notice != null && notice.message.isNotBlank()) {
            lastSnackbarIsError = notice.isError
            snackbarHostState.showSnackbar(notice.message)
            chatsViewModel.clearActionMessage()
        }
    }

    LaunchedEffect(gamesNotice) {
        val notice = gamesNotice
        if (notice != null && notice.message.isNotBlank()) {
            lastSnackbarIsError = notice.isError
            snackbarHostState.showSnackbar(notice.message)
            gamesViewModel.clearNotice()
        }
    }

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.Chats) }
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showQuickAvatarStudio by remember { mutableStateOf(false) }
    var capturedSnapForChat by remember { mutableStateOf<Pair<String, CapturedSnapPayload>?>(null) }
    var pendingSnapToPickRecipient by remember { mutableStateOf<CapturedSnapPayload?>(null) }

    val snapshot = (chatsState as? UiState.Success)?.data
    val inAppBanner by DiscreetNotificationWatcher.inAppBanner.collectAsStateWithLifecycle()

    // Reuse already-fetched profiles for global notification avatars (ZERO extra Firestore reads!)
    LaunchedEffect(snapshot?.profilesById) {
        snapshot?.profilesById?.let { profiles ->
            DiscreetNotificationWatcher.updateProfilesCache(profiles)
        }
    }

    // Mask private previews in the global notification overlay for locked chats
    LaunchedEffect(snapshot?.lockedChatIds) {
        snapshot?.lockedChatIds?.let { locked ->
            DiscreetNotificationWatcher.updateLockedChatIds(locked)
        }
    }

    val myProfile = snapshot?.myProfile ?: PublicProfile(
        id = currentUserId,
        userId = currentUserId,
        displayName = "Nova User"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = ROUTE_HOME
        ) {
            composable(ROUTE_HOME) {
                val bgVariant = if (selectedTab == MainTab.Profile) {
                    BackgroundVariant.Profile
                } else {
                    BackgroundVariant.Chats
                }

                NovaBackground(variant = bgVariant) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 94.dp)
                            ) { data ->
                                StatusBanner(
                                    message = data.visuals.message,
                                    isError = lastSnackbarIsError
                                )
                            }
                        }
                    ) { _ ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            when (selectedTab) {
                                MainTab.Chats -> {
                                    ChatsScreen(
                                        currentUserId = currentUserId,
                                        uiState = chatsState,
                                        onSelectFilter = chatsViewModel::selectFilter,
                                        onSearchQueryChange = chatsViewModel::updateSearchQuery,
                                        onToggleShowArchived = chatsViewModel::toggleShowArchived,
                                        onOpenConversation = { convId ->
                                            navController.navigate("chat/$convId")
                                        },
                                        onOpenCamera = { selectedTab = MainTab.Camera },
                                        onOpenNewChat = { showNewChatSheet = true },
                                        onAcceptFriendRequest = { request ->
                                            chatsViewModel.acceptFriendRequest(request) { convId ->
                                                navController.navigate("chat/$convId")
                                            }
                                        },
                                        onDeclineFriendRequest = chatsViewModel::declineFriendRequest,
                                        onAcceptMessageRequest = { request ->
                                            chatsViewModel.acceptMessageRequest(request) { convId ->
                                                navController.navigate("chat/$convId")
                                            }
                                        },
                                        onDeclineMessageRequest = chatsViewModel::declineMessageRequest,
                                        onBlockMessageRequest = chatsViewModel::blockAndDeclineMessageRequest,
                                        onReportMessageRequest = chatsViewModel::reportMessageRequest,
                                        onTogglePin = chatsViewModel::togglePin,
                                        onToggleMute = chatsViewModel::toggleMute,
                                        onToggleWorkLabel = chatsViewModel::toggleWorkLabel,
                                        onToggleArchive = chatsViewModel::toggleArchive,
                                        onToggleLock = chatsViewModel::setChatLocked,
                                        contentBottomPadding = PaddingValues(bottom = 112.dp)
                                    )
                                }
                                MainTab.Camera -> {
                                    CameraCaptureScreen(
                                        showPostToStoryOption = true,
                                        showCloseButton = false,
                                        bottomInsetDp = 96,
                                        onPhotoConfirmed = { payload ->
                                            if (snapshot?.conversations.isNullOrEmpty()) {
                                                showNewChatSheet = true
                                            } else {
                                                pendingSnapToPickRecipient = payload
                                            }
                                        },
                                        onPostToStory = { dataUri, caption ->
                                            val audience = snapshot?.profilesById?.values?.map { it.userId }.orEmpty()
                                            updatesViewModel.postUpdate(
                                                author = myProfile,
                                                body = caption,
                                                imageData = dataUri,
                                                backgroundStyle = "mocha_dusk",
                                                audienceUids = audience,
                                                onSuccess = {
                                                    selectedTab = MainTab.Chats
                                                    scope.launch {
                                                        lastSnackbarIsError = false
                                                        snackbarHostState.showSnackbar("Posted to 24-hour story")
                                                    }
                                                }
                                            )
                                        },
                                        onCancel = { selectedTab = MainTab.Chats }
                                    )
                                }
                                MainTab.Games -> {
                                    val blockedSet = snapshot?.blockedUsers?.map { it.blockedUid }?.toSet().orEmpty()
                                    val friendProfiles = snapshot?.profilesById?.values
                                        ?.filter { it.userId != currentUserId && it.userId !in blockedSet }
                                        .orEmpty()
                                    GamesHubScreen(
                                        currentUserId = currentUserId,
                                        myProfile = snapshot?.myProfile,
                                        friends = friendProfiles,
                                        hubState = gamesHubState,
                                        creatingInvite = creatingGame,
                                        onPlayBot = { gameType ->
                                            navController.navigate("bot_game/${gameType.key}")
                                        },
                                        onChallengeFriend = { gameType, friend ->
                                            gamesViewModel.sendGameInvite(
                                                gameType = gameType,
                                                hostProfile = myProfile,
                                                friendProfile = friend,
                                                onCreated = { gameId ->
                                                    navController.navigate("game/$gameId")
                                                }
                                            )
                                        },
                                        onOpenMatch = { gameId ->
                                            navController.navigate("game/$gameId")
                                        },
                                        onAcceptInvite = { invite ->
                                            gamesViewModel.acceptInvite(
                                                match = invite,
                                                myAvatarConfig = myProfile.avatarConfig.ifBlank { null },
                                                onAccepted = { gameId ->
                                                    navController.navigate("game/$gameId")
                                                }
                                            )
                                        },
                                        onDeclineInvite = gamesViewModel::declineInvite,
                                        onOpenAvatarStudio = { showQuickAvatarStudio = true },
                                        contentBottomPadding = PaddingValues(bottom = 112.dp)
                                    )
                                }
                                MainTab.Profile -> {
                                    MyProfileScreen(
                                        uiState = chatsState,
                                        onUpdateProfile = { name, uname, bio, grad, avData, disc ->
                                            chatsViewModel.updateMyProfile(name, uname, bio, grad, avData, disc)
                                        },
                                        onUpdatePrivateSettings = chatsViewModel::updatePrivateSettings,
                                        onUnblockUser = chatsViewModel::unblockUser,
                                        onUpdateAvatar = { config, useAsPhoto, renderedDataUri ->
                                            chatsViewModel.updateAvatar(config, useAsPhoto, renderedDataUri)
                                        },
                                        onSignOut = {
                                            onSignOutRequest { chatsViewModel.markOfflineBeforeSignOut() }
                                        },
                                        currentThemeKey = appThemeKey,
                                        currentThemeBg = appThemeBg,
                                        onApplyTheme = { key, bgType, bgValue, bgDim ->
                                            onApplyAppTheme(key, bgType, bgValue, bgDim)
                                            scope.launch {
                                                lastSnackbarIsError = false
                                                snackbarHostState.showSnackbar("Theme & background updated")
                                            }
                                        },
                                        contentBottomPadding = PaddingValues(bottom = 112.dp)
                                    )
                                }
                            }

                            FloatingNavBar(
                                selectedTab = selectedTab,
                                onSelectTab = { selectedTab = it },
                                onPlusClick = { showNewChatSheet = true },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }
                }
            }

            composable(
                route = ROUTE_CHAT,
                arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
            ) { backStackEntry ->
                val conversationId = backStackEntry.arguments?.getString("conversationId") ?: return@composable
                DisposableEffect(conversationId) {
                    DiscreetNotificationWatcher.setActiveConversation(conversationId)
                    onDispose {
                        DiscreetNotificationWatcher.setActiveConversation(null)
                    }
                }
                val roomViewModel: ChatRoomViewModel = viewModel(
                    key = "room_${currentUserId}_$conversationId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) as Application
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            ChatRoomViewModel(
                                conversationId = conversationId,
                                currentUserId = currentUserId,
                                chatRepository = ChatRepository(db),
                                profileRepository = ProfileRepository(db),
                                localPrefsStore = LocalPrefsStore(app),
                                networkMonitor = networkMonitor
                            )
                        }
                    }
                )

                LaunchedEffect(capturedSnapForChat) {
                    val pending = capturedSnapForChat
                    if (pending != null && pending.first == conversationId) {
                        val payload = pending.second
                        roomViewModel.sendCapturedMedia(
                            dataUri = payload.dataUri,
                            caption = payload.caption,
                            viewOnce = payload.viewOnce
                        )
                        capturedSnapForChat = null
                    }
                }

                ChatRoomScreen(
                    currentUserId = currentUserId,
                    viewModel = roomViewModel,
                    globalAppThemeKey = appThemeKey,
                    onBack = { navController.popBackStack() },
                    onOpenDetails = { navController.navigate("contact_profile/$conversationId") },
                    onOpenCamera = { navController.navigate("camera/$conversationId") }
                )
            }

            composable(
                route = ROUTE_CONTACT_PROFILE,
                arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
            ) { backStackEntry ->
                val conversationId = backStackEntry.arguments?.getString("conversationId") ?: return@composable
                val roomViewModel: ChatRoomViewModel = viewModel(
                    key = "room_${currentUserId}_$conversationId",
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY]) as Application
                            val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                            ChatRoomViewModel(
                                conversationId = conversationId,
                                currentUserId = currentUserId,
                                chatRepository = ChatRepository(db),
                                profileRepository = ProfileRepository(db),
                                localPrefsStore = LocalPrefsStore(app)
                            )
                        }
                    }
                )

                ContactProfileScreen(
                    currentUserId = currentUserId,
                    viewModel = roomViewModel,
                    allConversations = snapshot?.conversations.orEmpty(),
                    bookmarks = snapshot?.bookmarks.orEmpty(),
                    allProfiles = snapshot?.profilesById.orEmpty(),
                    globalAppThemeKey = appThemeKey,
                    onBack = { navController.popBackStack() },
                    onLeftGroup = {
                        navController.popBackStack(ROUTE_HOME, inclusive = false)
                    }
                )
            }

            composable(
                route = ROUTE_CAMERA,
                arguments = listOf(navArgument("conversationId") { type = NavType.StringType })
            ) { backStackEntry ->
                val conversationId = backStackEntry.arguments?.getString("conversationId") ?: return@composable
                CameraCaptureScreen(
                    showPostToStoryOption = false,
                    showCloseButton = true,
                    onPhotoConfirmed = { payload ->
                        capturedSnapForChat = conversationId to payload
                        navController.popBackStack()
                    },
                    onCancel = { navController.popBackStack() }
                )
            }

            composable(
                route = ROUTE_GAME,
                arguments = listOf(navArgument("gameId") { type = NavType.StringType })
            ) { backStackEntry ->
                val gameId = backStackEntry.arguments?.getString("gameId") ?: return@composable
                GameArenaRoute(
                    currentUserId = currentUserId,
                    myName = myProfile.displayName,
                    myAvatarEncoded = myProfile.avatarConfig,
                    gamesViewModel = gamesViewModel,
                    onlineGameId = gameId,
                    onBack = { navController.popBackStack() }
                )
            }

            composable(
                route = ROUTE_BOT_GAME,
                arguments = listOf(navArgument("gameType") { type = NavType.StringType })
            ) { backStackEntry ->
                val gameTypeKey = backStackEntry.arguments?.getString("gameType") ?: "tic_tac_toe"
                GameArenaRoute(
                    currentUserId = currentUserId,
                    myName = myProfile.displayName,
                    myAvatarEncoded = myProfile.avatarConfig,
                    gamesViewModel = gamesViewModel,
                    botGameTypeKey = gameTypeKey,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        if (showQuickAvatarStudio) {
            val currentCfg = remember(myProfile.avatarConfig, currentUserId) {
                SnapAvatarConfig.decode(myProfile.avatarConfig, currentUserId)
            }
            SnapAvatarStudioSheet(
                initialConfig = currentCfg,
                initiallyUseAsPhoto = myProfile.avatarData.isBlank(),
                onSaveAvatar = { cfg, useAsPhoto, rendered ->
                    chatsViewModel.updateAvatar(cfg, useAsPhoto, rendered)
                },
                onDismiss = { showQuickAvatarStudio = false }
            )
        }

        // Send Snap to Chat Picker Sheet (when snapping from main Camera tab)
        pendingSnapToPickRecipient?.let { snapPayload ->
            val conversations = snapshot?.conversations.orEmpty()
            val profilesById = snapshot?.profilesById.orEmpty()
            ModalBottomSheet(
                onDismissRequest = { pendingSnapToPickRecipient = null },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = NovaTheme.colors.blackCard
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = if (snapPayload.viewOnce) "Send View-Once snap to..." else "Send snap to...",
                        style = MaterialTheme.typography.titleLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    conversations.take(10).forEach { conv ->
                        val name = conv.displayTitle(currentUserId, profilesById)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val targetId = conv.id
                                    pendingSnapToPickRecipient = null
                                    scope.launch {
                                        val db = FirebaseFirestore.getInstance(
                                            context.applicationContext.getString(R.string.firestore_database_id)
                                        )
                                        ChatRepository(db).sendMessage(
                                            conversation = conv,
                                            senderProfile = myProfile,
                                            body = snapPayload.caption,
                                            mediaItems = listOf(snapPayload.dataUri),
                                            viewOnce = snapPayload.viewOnce
                                        )
                                        selectedTab = MainTab.Chats
                                        navController.navigate("chat/$targetId")
                                    }
                                }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            UserAvatar(
                                name = name,
                                gradientKey = conv.displayGradient(currentUserId, profilesById),
                                avatarData = conv.displayAvatarData(currentUserId, profilesById),
                                size = 42.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.titleSmall,
                                color = NovaTheme.colors.textPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // New Chat / Group Modal Sheet
        if (showNewChatSheet) {
            val blockedUids = snapshot?.blockedUsers?.map { it.blockedUid }?.toSet().orEmpty()
            NewChatBottomSheet(
                currentUserId = currentUserId,
                myProfile = snapshot?.myProfile,
                conversations = snapshot?.conversations.orEmpty(),
                discoverableProfiles = snapshot?.profilesById?.values?.toList().orEmpty(),
                friendRequests = snapshot?.friendRequests.orEmpty(),
                messageRequests = snapshot?.messageRequests.orEmpty(),
                blockedUids = blockedUids,
                onStartDirectChat = { target, onNeedsRequest ->
                    chatsViewModel.startDirectChat(
                        targetProfile = target,
                        onOpenConversation = { convId ->
                            showNewChatSheet = false
                            navController.navigate("chat/$convId")
                        },
                        onNeedsMessageRequest = onNeedsRequest
                    )
                },
                onSendMessageRequest = { target, intro ->
                    chatsViewModel.sendMessageRequest(target, intro) {
                        showNewChatSheet = false
                    }
                },
                onCancelMessageRequest = chatsViewModel::cancelMessageRequest,
                onAcceptMessageRequest = { request ->
                    chatsViewModel.acceptMessageRequest(request) { convId ->
                        showNewChatSheet = false
                        navController.navigate("chat/$convId")
                    }
                },
                onSendFriendRequest = { target ->
                    chatsViewModel.sendFriendRequest(target) { convId ->
                        showNewChatSheet = false
                        navController.navigate("chat/$convId")
                    }
                },
                onAcceptFriendRequest = { request ->
                    chatsViewModel.acceptFriendRequest(request) { convId ->
                        showNewChatSheet = false
                        navController.navigate("chat/$convId")
                    }
                },
                onCancelFriendRequest = chatsViewModel::cancelFriendRequest,
                onCreateGroup = { title, desc, members ->
                    chatsViewModel.createGroup(title, desc, members) { convId ->
                        showNewChatSheet = false
                        navController.navigate("chat/$convId")
                    }
                },
                onDismiss = { showNewChatSheet = false }
            )
        }

        // Global top in-app message & typing notification overlay (works across Games, Profile, Chats, other rooms)
        InAppNotificationOverlay(
            bannerState = inAppBanner,
            onOpenConversation = { convId ->
                navController.navigate("chat/$convId") {
                    launchSingleTop = true
                }
            },
            onDismiss = { id -> DiscreetNotificationWatcher.dismissBanner(id) },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }
}
