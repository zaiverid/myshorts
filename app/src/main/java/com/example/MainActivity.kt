package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.auth.AuthRepository
import com.example.block.BlockRepository
import com.example.chat.ChatRepository
import com.example.comment.CommentRepository
import com.example.data.LocalCacheDatabase
import com.example.data.PreferencesManager
import com.example.firebase.NotificationRepository
import com.example.firebase.UserRepository
import com.example.firebase.VideoRepository
import com.example.model.UiState
import com.example.model.UserProfile
import com.example.model.VideoItem
import com.example.profile.FollowRepository
import com.example.report.ReportRepository
import com.example.report.ReportSubmitResult
import com.example.report.ReportTargetType
import com.example.ui.ChatViewModel
import com.example.ui.FeedViewModel
import com.example.ui.ProfileAndSearchViewModel
import com.example.ui.SessionStatus
import com.example.ui.SessionViewModel
import com.example.ui.UploadViewModel
import com.example.ui.components.BlockConfirmDialog
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OfflineBanner
import com.example.ui.components.ReportDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.BlockedUsersScreen
import com.example.ui.screens.ChatRoomScreen
import com.example.ui.screens.CommentsBottomSheet
import com.example.ui.screens.CommunityGuidelinesScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.HomeFeedScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.MessagesListScreen
import com.example.ui.screens.NewChatScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SingleVideoPlayerScreen
import com.example.ui.screens.SplashCheckingScreen
import com.example.ui.screens.SuspendedAccountScreen
import com.example.ui.screens.UploadScreen
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MyShortsTheme
import com.example.ui.theme.PlayerBlack
import com.example.utils.ChatUtils
import com.example.video.VideoUploader
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data object SearchRoute
@Serializable data object UploadRoute
@Serializable data object MessagesRoute
@Serializable data class ProfileRoute(val userId: String? = null)
@Serializable data object NewChatRoute
@Serializable data class ChatRoomRoute(val otherUserId: String)
@Serializable data object EditProfileRoute
@Serializable data object SettingsRoute
@Serializable data object BlockedUsersRoute
@Serializable data object NotificationsRoute
@Serializable data object GuidelinesRoute
@Serializable data object AboutRoute
@Serializable data class SingleVideoRoute(val videoId: String)

private data class PendingReport(
    val targetType: ReportTargetType,
    val targetId: String,
    val label: String
)

private data class PendingBlock(
    val targetUserId: String,
    val username: String?,
    val avatarUrl: String?
)

class MainActivity : AppCompatActivity() {

    private val pendingDeepLinkVideoId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        extractDeepLink(intent)

        setContent {
            val context = LocalContext.current
            val sessionViewModel: SessionViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        val appCtx = applicationContext
                        SessionViewModel(
                            authRepository = AuthRepository(),
                            userRepository = UserRepository(appCtx),
                            preferencesManager = PreferencesManager(appCtx),
                            uploader = VideoUploader(),
                            appContext = appCtx
                        )
                    }
                }
            )

            val sessionStatus by sessionViewModel.sessionStatus.collectAsStateWithLifecycle()
            val themeMode by sessionViewModel.themeMode.collectAsStateWithLifecycle()
            val isOnline by sessionViewModel.isOnline.collectAsStateWithLifecycle()
            val isSigningIn by sessionViewModel.isSigningIn.collectAsStateWithLifecycle()
            val authError by sessionViewModel.authError.collectAsStateWithLifecycle()
            val notifPrefs by sessionViewModel.notificationPrefs.collectAsStateWithLifecycle()

            LaunchedEffect(Unit) {
                sessionViewModel.tryAutoSignInOnLaunch(context)
            }

            val cancelledMsg = stringResource(R.string.auth_error_cancelled)
            val genericAuthMsg = stringResource(R.string.auth_error_generic)

            MyShortsTheme(themeMode = themeMode) {
                Column(modifier = Modifier.fillMaxSize()) {
                    OfflineBanner(visible = !isOnline)

                    Box(modifier = Modifier.weight(1f)) {
                        when (val status = sessionStatus) {
                            SessionStatus.Checking -> SplashCheckingScreen()

                            SessionStatus.Unauthenticated -> {
                                LoginScreen(
                                    isLoading = isSigningIn,
                                    errorMessage = authError,
                                    onGoogleSignInClick = { activity ->
                                        sessionViewModel.signInWithGoogle(
                                            activity = activity,
                                            cancelledMsg = cancelledMsg,
                                            genericMsg = genericAuthMsg
                                        )
                                    }
                                )
                            }

                            is SessionStatus.NeedsOnboarding -> {
                                OnboardingScreen(
                                    firebaseUser = status.user,
                                    onSubmitOnboarding = { username, bio, avatarUri ->
                                        sessionViewModel.completeOnboarding(username, bio, avatarUri)
                                    },
                                    onSignOutClick = { sessionViewModel.signOut(this@MainActivity) }
                                )
                            }

                            SessionStatus.Suspended -> {
                                SuspendedAccountScreen(
                                    onLogout = { sessionViewModel.signOut(this@MainActivity) }
                                )
                            }

                            is SessionStatus.Ready -> {
                                key(status.userId) {
                                    AuthenticatedAppShell(
                                        currentUserId = status.userId,
                                        sessionViewModel = sessionViewModel,
                                        isOnline = isOnline,
                                        themeMode = themeMode,
                                        notifPrefs = notifPrefs,
                                        deepLinkVideoId = pendingDeepLinkVideoId.value,
                                        onConsumeDeepLink = { pendingDeepLinkVideoId.value = null }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractDeepLink(intent)
    }

    private fun extractDeepLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "myshorts" && data.host == "video") {
            val vid = data.lastPathSegment?.takeIf { it.isNotBlank() }
            if (vid != null) {
                pendingDeepLinkVideoId.value = vid
            }
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    sessionViewModel: SessionViewModel,
    isOnline: Boolean,
    themeMode: com.example.model.ThemeMode,
    notifPrefs: com.example.data.NotificationPreferences,
    deepLinkVideoId: String?,
    onConsumeDeepLink: () -> Unit
) {
    val context = LocalContext.current
    val appCtx = context.applicationContext
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    val db = remember(appCtx) {
        FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
    }
    val localDb = remember(appCtx) { LocalCacheDatabase.getInstance(appCtx) }
    val userRepository = remember(db) { UserRepository(db) }
    val videoRepository = remember(db, localDb) { VideoRepository(db, localDb) }
    val commentRepository = remember(db) { CommentRepository(db) }
    val followRepository = remember(db) { FollowRepository(db) }
    val blockRepository = remember(db) { BlockRepository(db) }
    val reportRepository = remember(db) { ReportRepository(db) }
    val notificationRepository = remember(db) { NotificationRepository(db) }
    val uploader = remember { VideoUploader() }
    val chatRepository = remember(db, blockRepository, followRepository, uploader) {
        ChatRepository(db, blockRepository, followRepository, uploader)
    }

    val feedVm: FeedViewModel = viewModel(
        key = "feed_$currentUserId",
        factory = viewModelFactory {
            initializer {
                FeedViewModel(
                    currentUserId = currentUserId,
                    userRepository = userRepository,
                    videoRepository = videoRepository,
                    commentRepository = commentRepository,
                    followRepository = followRepository,
                    blockRepository = blockRepository,
                    reportRepository = reportRepository,
                    notificationRepository = notificationRepository
                )
            }
        }
    )

    val uploadVm: UploadViewModel = viewModel(
        key = "upload_$currentUserId",
        factory = viewModelFactory {
            initializer {
                UploadViewModel(
                    currentUserId = currentUserId,
                    videoRepository = videoRepository,
                    uploader = uploader
                )
            }
        }
    )

    val chatVm: ChatViewModel = viewModel(
        key = "chat_$currentUserId",
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    currentUserId = currentUserId,
                    chatRepository = chatRepository,
                    userRepository = userRepository,
                    blockRepository = blockRepository
                )
            }
        }
    )

    val profileVm: ProfileAndSearchViewModel = viewModel(
        key = "profile_$currentUserId",
        factory = viewModelFactory {
            initializer {
                ProfileAndSearchViewModel(
                    currentUserId = currentUserId,
                    userRepository = userRepository,
                    videoRepository = videoRepository,
                    followRepository = followRepository,
                    blockRepository = blockRepository,
                    uploader = uploader,
                    localDb = localDb
                )
            }
        }
    )

    // Runtime notification permission (Android 13+) + FCM token sync
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                if (!token.isNullOrBlank()) {
                    scope.launch { userRepository.saveFcmToken(token) }
                }
            }
        }
    }

    // Consume deep links into SingleVideoRoute
    LaunchedEffect(deepLinkVideoId) {
        if (!deepLinkVideoId.isNullOrBlank()) {
            navController.navigate(SingleVideoRoute(deepLinkVideoId))
            onConsumeDeepLink()
        }
    }

    val currentUserProfile by feedVm.currentUserProfile.collectAsStateWithLifecycle()
    val mutuallyBlockedIds by feedVm.mutuallyBlockedIds.collectAsStateWithLifecycle()
    val blockedUsers by feedVm.blockedUsers.collectAsStateWithLifecycle()
    val followingIds by feedVm.followingIds.collectAsStateWithLifecycle()
    val likedVideoIds by feedVm.likedVideoIds.collectAsStateWithLifecycle()
    val savedVideoIds by feedVm.savedVideoIds.collectAsStateWithLifecycle()
    val forYouState by feedVm.forYouFeed.collectAsStateWithLifecycle()
    val followingState by feedVm.followingFeed.collectAsStateWithLifecycle()
    val cachedFeed by feedVm.cachedFeed.collectAsStateWithLifecycle()
    val commentsState by feedVm.commentsState.collectAsStateWithLifecycle()
    val notifications by feedVm.notifications.collectAsStateWithLifecycle()

    val uploadState by uploadVm.state.collectAsStateWithLifecycle()
    val chatsState by chatVm.chatsState.collectAsStateWithLifecycle()
    val messagesState by chatVm.messagesState.collectAsStateWithLifecycle()
    val userSearchResults by chatVm.userSearchResults.collectAsStateWithLifecycle()
    val isSearchingUsers by chatVm.isSearchingUsers.collectAsStateWithLifecycle()

    val recentSearches by profileVm.recentSearches.collectAsStateWithLifecycle()
    val searchVideos by profileVm.searchVideos.collectAsStateWithLifecycle()
    val searchUsers by profileVm.searchUsers.collectAsStateWithLifecycle()
    val isSearching by profileVm.isSearching.collectAsStateWithLifecycle()

    var activeCommentsVideo by remember { mutableStateOf<VideoItem?>(null) }
    var pendingReport by remember { mutableStateOf<PendingReport?>(null) }
    var pendingBlock by remember { mutableStateOf<PendingBlock?>(null) }

    val unreadNotificationsCount = remember(notifications) {
        notifications.count { !it.read }
    }
    val unreadChatsCount = remember(chatsState, currentUserId) {
        val list = (chatsState as? UiState.Success)?.data.orEmpty()
        list.count { currentUserId in it.unreadBy }
    }

    val reportSuccessMsg = stringResource(R.string.report_success)
    val reportRateLimitMsg = stringResource(R.string.report_rate_limit)
    val reportDuplicateMsg = stringResource(R.string.report_duplicate)
    val genericErrorMsg = stringResource(R.string.error_generic)
    val reportVideoLabel = stringResource(R.string.report_target_video)
    val reportUserLabel = stringResource(R.string.report_target_user)
    val reportCommentLabel = stringResource(R.string.report_target_comment)
    val reportMessageLabel = stringResource(R.string.report_target_message)

    fun showToastMessage(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val isHomeTab = currentDest?.hasRoute<HomeRoute>() == true
    val isSearchTab = currentDest?.hasRoute<SearchRoute>() == true
    val isUploadTab = currentDest?.hasRoute<UploadRoute>() == true
    val isMessagesTab = currentDest?.hasRoute<MessagesRoute>() == true
    val isOwnProfileTab = currentDest?.hasRoute<ProfileRoute>() == true &&
        navBackStackEntry?.arguments?.getString("userId").let { it == null || it == currentUserId }

    val showBottomBar = isHomeTab || isSearchTab || isUploadTab || isMessagesTab || isOwnProfileTab

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = if (isHomeTab) PlayerBlack else MaterialTheme.colorScheme.surface,
                    contentColor = if (isHomeTab) Color.White else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.navigationBarsPadding()
                ) {
                    val itemColors = NavigationBarItemDefaults.colors(
                        selectedIconColor = BrandPink,
                        selectedTextColor = BrandPink,
                        unselectedIconColor = if (isHomeTab) Color.White.copy(alpha = 0.72f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = if (isHomeTab) Color.White.copy(alpha = 0.72f)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = BrandPink.copy(alpha = 0.14f)
                    )

                    NavigationBarItem(
                        selected = isHomeTab,
                        onClick = { navigateTopTab(HomeRoute) },
                        icon = {
                            Icon(
                                imageVector = if (isHomeTab) Icons.Filled.Home else Icons.Outlined.Home,
                                contentDescription = stringResource(R.string.nav_home)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_home)) },
                        colors = itemColors,
                        modifier = Modifier.testTag("nav_home")
                    )

                    NavigationBarItem(
                        selected = isSearchTab,
                        onClick = { navigateTopTab(SearchRoute) },
                        icon = {
                            Icon(
                                imageVector = if (isSearchTab) Icons.Filled.Search else Icons.Outlined.Search,
                                contentDescription = stringResource(R.string.nav_search)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_search)) },
                        colors = itemColors,
                        modifier = Modifier.testTag("nav_search")
                    )

                    NavigationBarItem(
                        selected = isUploadTab,
                        onClick = { navigateTopTab(UploadRoute) },
                        icon = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(BrandPink)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.nav_upload),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_upload)) },
                        colors = itemColors,
                        modifier = Modifier.testTag("nav_upload")
                    )

                    NavigationBarItem(
                        selected = isMessagesTab,
                        onClick = { navigateTopTab(MessagesRoute) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (unreadChatsCount > 0) {
                                        Badge(containerColor = BrandPink) {
                                            Text(
                                                text = unreadChatsCount.toString(),
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isMessagesTab) Icons.Filled.ChatBubble else Icons.Outlined.ChatBubbleOutline,
                                    contentDescription = stringResource(R.string.nav_messages)
                                )
                            }
                        },
                        label = { Text(stringResource(R.string.nav_messages)) },
                        colors = itemColors,
                        modifier = Modifier.testTag("nav_messages")
                    )

                    NavigationBarItem(
                        selected = isOwnProfileTab,
                        onClick = { navigateTopTab(ProfileRoute(null)) },
                        icon = {
                            Icon(
                                imageVector = if (isOwnProfileTab) Icons.Filled.Person else Icons.Outlined.PersonOutline,
                                contentDescription = stringResource(R.string.nav_profile)
                            )
                        },
                        label = { Text(stringResource(R.string.nav_profile)) },
                        colors = itemColors,
                        modifier = Modifier.testTag("nav_profile")
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = if (showBottomBar) innerPadding.calculateBottomPadding() else 0.dp)
        ) {
            composable<HomeRoute> {
                HomeFeedScreen(
                    forYouState = forYouState,
                    followingState = followingState,
                    cachedVideos = cachedFeed,
                    isOnline = isOnline,
                    likedVideoIds = likedVideoIds,
                    savedVideoIds = savedVideoIds,
                    unreadNotificationCount = unreadNotificationsCount,
                    onRefresh = { feedVm.loadMoreVideos() },
                    onLoadMore = { feedVm.loadMoreVideos() },
                    onToggleLike = { video, isLiked -> feedVm.toggleLike(video, isLiked) },
                    onToggleSave = { videoId, isSaved -> feedVm.toggleSave(videoId, isSaved) },
                    onOpenComments = { video ->
                        activeCommentsVideo = video
                        feedVm.openComments(video.id)
                    },
                    onReportVideo = { video ->
                        pendingReport = PendingReport(
                            targetType = ReportTargetType.VIDEO,
                            targetId = video.id,
                            label = reportVideoLabel
                        )
                    },
                    onOpenProfile = { uid ->
                        navController.navigate(ProfileRoute(if (uid == currentUserId) null else uid))
                    },
                    onOpenNotifications = { navController.navigate(NotificationsRoute) },
                    onGoToUpload = { navigateTopTab(UploadRoute) },
                    onShowMessage = ::showToastMessage
                )
            }

            composable<SearchRoute> {
                SearchScreen(
                    recentSearches = recentSearches,
                    videoResults = searchVideos,
                    userResults = searchUsers,
                    isSearching = isSearching,
                    onSearch = { q -> profileVm.performSearch(q, mutuallyBlockedIds) },
                    onClearRecent = { profileVm.clearRecentSearches() },
                    onOpenVideo = { video -> navController.navigate(SingleVideoRoute(video.id)) },
                    onOpenUser = { uid ->
                        navController.navigate(ProfileRoute(if (uid == currentUserId) null else uid))
                    }
                )
            }

            composable<UploadRoute> {
                UploadScreen(
                    uploadState = uploadState,
                    currentUserProfile = currentUserProfile,
                    onVideoPicked = { ctx, uri -> uploadVm.onVideoSelected(ctx, uri) },
                    onPublish = { profile, title, desc, sound, vis ->
                        uploadVm.publishVideo(profile, title, desc, sound, vis)
                    },
                    onReset = { uploadVm.reset() },
                    onPublishedSuccess = { navigateTopTab(HomeRoute) },
                    onShowMessage = ::showToastMessage
                )
            }

            composable<MessagesRoute> {
                MessagesListScreen(
                    currentUserId = currentUserId,
                    chatsState = chatsState,
                    onOpenChat = { otherUid -> navController.navigate(ChatRoomRoute(otherUid)) },
                    onNewChatClick = { navController.navigate(NewChatRoute) },
                    onRefresh = {}
                )
            }

            composable<NewChatRoute> {
                NewChatScreen(
                    users = userSearchResults,
                    isSearching = isSearchingUsers,
                    onSearchUsers = { q -> chatVm.searchUsersForChat(q, mutuallyBlockedIds) },
                    onSelectUser = { uid ->
                        navController.popBackStack()
                        navController.navigate(ChatRoomRoute(uid))
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable<ChatRoomRoute> { backStack ->
                val route = backStack.toRoute<ChatRoomRoute>()
                val chatId = remember(currentUserId, route.otherUserId) {
                    ChatUtils.generateChatId(currentUserId, route.otherUserId)
                }
                var otherUserProfile by remember(route.otherUserId) { mutableStateOf<UserProfile?>(null) }

                LaunchedEffect(chatId) {
                    chatVm.openChat(chatId)
                    otherUserProfile = chatVm.loadRecipientProfile(route.otherUserId)
                }
                DisposableEffect(chatId) {
                    onDispose { chatVm.closeChat() }
                }

                ChatRoomScreen(
                    currentUserProfile = currentUserProfile,
                    otherUserProfile = otherUserProfile,
                    messagesState = messagesState,
                    isMutuallyBlocked = route.otherUserId in mutuallyBlockedIds,
                    onMarkRead = { msgs -> chatVm.markRead(chatId, msgs) },
                    onSendText = { text, onRes ->
                        val sender = currentUserProfile
                        val recipient = otherUserProfile
                        if (sender != null && recipient != null) {
                            chatVm.sendText(sender, recipient, text, onRes)
                        }
                    },
                    onSendImage = { uri, onRes ->
                        val sender = currentUserProfile
                        val recipient = otherUserProfile
                        if (sender != null && recipient != null) {
                            chatVm.sendImage(context, sender, recipient, uri, onRes)
                        }
                    },
                    onOpenProfile = { uid ->
                        navController.navigate(ProfileRoute(if (uid == currentUserId) null else uid))
                    },
                    onBlockUser = {
                        pendingBlock = PendingBlock(
                            targetUserId = route.otherUserId,
                            username = otherUserProfile?.username ?: route.otherUserId.take(8),
                            avatarUrl = otherUserProfile?.avatarUrl
                        )
                    },
                    onReportMessage = { msg ->
                        pendingReport = PendingReport(
                            targetType = ReportTargetType.MESSAGE,
                            targetId = msg.id,
                            label = reportMessageLabel
                        )
                    },
                    onReportUser = {
                        pendingReport = PendingReport(
                            targetType = ReportTargetType.USER,
                            targetId = route.otherUserId,
                            label = reportUserLabel
                        )
                    },
                    onShowMessage = ::showToastMessage,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<ProfileRoute> { backStack ->
                val route = backStack.toRoute<ProfileRoute>()
                val targetUid = route.userId ?: currentUserId
                val isOwn = targetUid == currentUserId

                if (isOwn) {
                    val ownVideos by profileVm.observeOwnVideos().collectAsStateWithLifecycle(initialValue = emptyList())
                    var likedVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
                    var savedVideos by remember { mutableStateOf<List<VideoItem>>(emptyList()) }

                    LaunchedEffect(likedVideoIds, mutuallyBlockedIds) {
                        likedVideos = profileVm.loadVideosByIds(likedVideoIds, mutuallyBlockedIds)
                    }
                    LaunchedEffect(savedVideoIds, mutuallyBlockedIds) {
                        savedVideos = profileVm.loadVideosByIds(savedVideoIds, mutuallyBlockedIds)
                    }

                    ProfileScreen(
                        isOwnProfile = true,
                        profile = currentUserProfile,
                        isBlockedOrUnavailable = false,
                        isLoading = currentUserProfile == null,
                        isFollowing = false,
                        userVideos = ownVideos,
                        likedVideos = likedVideos,
                        savedVideos = savedVideos,
                        onBack = null,
                        onEditProfile = { navController.navigate(EditProfileRoute) },
                        onOpenSettings = { navController.navigate(SettingsRoute) },
                        onLogout = { sessionViewModel.signOut(context) },
                        onToggleFollow = {},
                        onMessageClick = {},
                        onBlockUser = {},
                        onReportUser = {},
                        onOpenVideo = { video -> navController.navigate(SingleVideoRoute(video.id)) },
                        onDeleteVideo = { video ->
                            profileVm.deleteOwnVideo(video.id) { res ->
                                if (res.isFailure) showToastMessage(genericErrorMsg)
                            }
                        }
                    )
                } else {
                    var targetProfile by remember(targetUid) { mutableStateOf<UserProfile?>(null) }
                    var targetVideos by remember(targetUid) { mutableStateOf<List<VideoItem>>(emptyList()) }
                    var isBlocked by remember(targetUid) { mutableStateOf(false) }
                    var isLoading by remember(targetUid) { mutableStateOf(true) }

                    LaunchedEffect(targetUid, mutuallyBlockedIds) {
                        isLoading = true
                        val (prof, vids, blocked) = profileVm.loadProfileData(targetUid, mutuallyBlockedIds)
                        targetProfile = prof
                        targetVideos = vids
                        isBlocked = blocked || prof == null || prof.suspended
                        isLoading = false
                    }

                    ProfileScreen(
                        isOwnProfile = false,
                        profile = targetProfile,
                        isBlockedOrUnavailable = isBlocked,
                        isLoading = isLoading,
                        isFollowing = targetUid in followingIds,
                        userVideos = targetVideos,
                        likedVideos = emptyList(),
                        savedVideos = emptyList(),
                        onBack = { navController.popBackStack() },
                        onEditProfile = {},
                        onOpenSettings = {},
                        onLogout = {},
                        onToggleFollow = {
                            val prof = targetProfile ?: return@ProfileScreen
                            val actorName = currentUserProfile?.username ?: "user"
                            val myFollowingCount = currentUserProfile?.followingCount ?: 0L
                            val nowFollowing = targetUid in followingIds
                            profileVm.toggleFollow(
                                targetProfile = prof,
                                actorUsername = actorName,
                                currentlyFollowing = nowFollowing,
                                myFollowingCount = myFollowingCount
                            ) { res ->
                                res.onSuccess { newFollowing ->
                                    targetProfile = prof.copy(
                                        followerCount = (prof.followerCount + if (newFollowing) 1L else -1L).coerceAtLeast(0L)
                                    )
                                }
                            }
                        },
                        onMessageClick = { navController.navigate(ChatRoomRoute(targetUid)) },
                        onBlockUser = {
                            pendingBlock = PendingBlock(
                                targetUserId = targetUid,
                                username = targetProfile?.username ?: targetUid.take(8),
                                avatarUrl = targetProfile?.avatarUrl
                            )
                        },
                        onReportUser = {
                            pendingReport = PendingReport(
                                targetType = ReportTargetType.USER,
                                targetId = targetUid,
                                label = reportUserLabel
                            )
                        },
                        onOpenVideo = { video -> navController.navigate(SingleVideoRoute(video.id)) },
                        onDeleteVideo = {}
                    )
                }
            }

            composable<EditProfileRoute> {
                val prof = currentUserProfile
                if (prof != null) {
                    EditProfileScreen(
                        currentProfile = prof,
                        onSave = { newUsername, displayName, bio, avatarUri, onDone ->
                            profileVm.updateProfile(
                                newUsername = newUsername,
                                oldUsername = prof.username,
                                displayName = displayName,
                                bio = bio,
                                avatarUri = avatarUri,
                                onDone = onDone
                            )
                        },
                        onShowMessage = ::showToastMessage,
                        onBack = { navController.popBackStack() }
                    )
                } else {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrandPink)
                    }
                }
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    currentProfile = currentUserProfile,
                    themeMode = themeMode,
                    notificationPrefs = notifPrefs,
                    onChangeTheme = { mode -> sessionViewModel.setThemeMode(mode) },
                    onUpdateNotifPrefs = { update -> sessionViewModel.updateNotificationPrefs(update) },
                    onUpdatePrivacy = { priv, dmPerm -> feedVm.updatePrivacySettings(priv, dmPerm) },
                    onOpenBlockedUsers = { navController.navigate(BlockedUsersRoute) },
                    onOpenGuidelines = { navController.navigate(GuidelinesRoute) },
                    onOpenAbout = { navController.navigate(AboutRoute) },
                    onShowMessage = ::showToastMessage,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<BlockedUsersRoute> {
                BlockedUsersScreen(
                    blockedUsers = blockedUsers,
                    onUnblockUser = { block ->
                        feedVm.unblockUser(block.blockedId) { res ->
                            if (res.isSuccess) {
                                val name = block.blockedUsername ?: block.blockedId.take(8)
                                showToastMessage(context.getString(R.string.user_unblocked_success, name))
                            }
                        }
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable<NotificationsRoute> {
                NotificationsScreen(
                    notifications = notifications,
                    onMarkAllRead = { feedVm.markNotificationsRead() },
                    onBack = { navController.popBackStack() }
                )
            }

            composable<GuidelinesRoute> {
                CommunityGuidelinesScreen(onBack = { navController.popBackStack() })
            }

            composable<AboutRoute> {
                AboutScreen(onBack = { navController.popBackStack() })
            }

            composable<SingleVideoRoute> { backStack ->
                val route = backStack.toRoute<SingleVideoRoute>()
                var video by remember(route.videoId) { mutableStateOf<VideoItem?>(null) }
                var isLoading by remember(route.videoId) { mutableStateOf(true) }

                LaunchedEffect(route.videoId) {
                    isLoading = true
                    video = videoRepository.getVideoById(route.videoId).getOrNull()
                        ?.takeIf { !it.deleted && it.userId !in mutuallyBlockedIds }
                    isLoading = false
                }

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(PlayerBlack),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = BrandPink)
                        }
                    }

                    video == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                            contentAlignment = Alignment.Center
                        ) {
                            EmptyStateView(
                                imageRes = R.drawable.img_empty_feed,
                                title = stringResource(R.string.profile_unavailable),
                                subtitle = stringResource(R.string.player_error),
                                ctaLabel = stringResource(R.string.back),
                                onCtaClick = { navController.popBackStack() }
                            )
                        }
                    }

                    else -> {
                        val currentVideo = video!!
                        val isLiked = currentVideo.id in likedVideoIds
                        val isSaved = currentVideo.id in savedVideoIds
                        SingleVideoPlayerScreen(
                            video = currentVideo,
                            isLiked = isLiked,
                            isSaved = isSaved,
                            onToggleLike = {
                                feedVm.toggleLike(currentVideo, isLiked)
                                video = currentVideo.copy(
                                    likeCount = (currentVideo.likeCount + if (isLiked) -1L else 1L).coerceAtLeast(0L)
                                )
                            },
                            onToggleSave = { feedVm.toggleSave(currentVideo.id, isSaved) },
                            onOpenComments = {
                                activeCommentsVideo = currentVideo
                                feedVm.openComments(currentVideo.id)
                            },
                            onReport = {
                                pendingReport = PendingReport(
                                    targetType = ReportTargetType.VIDEO,
                                    targetId = currentVideo.id,
                                    label = reportVideoLabel
                                )
                            },
                            onOpenProfile = { uid ->
                                navController.navigate(ProfileRoute(if (uid == currentUserId) null else uid))
                            },
                            onShowMessage = ::showToastMessage,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }

    // Comments Bottom Sheet overlay
    activeCommentsVideo?.let { targetVideo ->
        CommentsBottomSheet(
            video = targetVideo,
            currentUserId = currentUserId,
            commentsState = commentsState,
            onDismiss = {
                activeCommentsVideo = null
                feedVm.closeComments()
            },
            onSendComment = { text, parentId ->
                feedVm.addComment(targetVideo, text, parentId) { res ->
                    if (res.isFailure) showToastMessage(genericErrorMsg)
                }
            },
            onDeleteComment = { commentId ->
                feedVm.deleteComment(targetVideo.id, commentId, targetVideo.commentCount)
                showToastMessage(context.getString(R.string.comments_deleted))
            },
            onReportComment = { comment ->
                pendingReport = PendingReport(
                    targetType = ReportTargetType.COMMENT,
                    targetId = "${targetVideo.id}_${comment.id}",
                    label = reportCommentLabel
                )
            },
            onBlockUser = { comment ->
                pendingBlock = PendingBlock(
                    targetUserId = comment.userId,
                    username = comment.username,
                    avatarUrl = comment.userAvatarUrl
                )
            },
            onOpenProfile = { uid ->
                activeCommentsVideo = null
                feedVm.closeComments()
                navController.navigate(ProfileRoute(if (uid == currentUserId) null else uid))
            }
        )
    }

    // Report Dialog overlay
    pendingReport?.let { req ->
        ReportDialog(
            targetLabel = req.label,
            onDismiss = { pendingReport = null },
            onSubmit = { reason, details ->
                pendingReport = null
                feedVm.submitReport(
                    targetType = req.targetType,
                    targetId = req.targetId,
                    reason = reason,
                    details = details
                ) { result ->
                    when (result) {
                        ReportSubmitResult.Success -> showToastMessage(reportSuccessMsg)
                        ReportSubmitResult.RateLimited -> showToastMessage(reportRateLimitMsg)
                        ReportSubmitResult.Duplicate -> showToastMessage(reportDuplicateMsg)
                        is ReportSubmitResult.Error -> showToastMessage(result.message.ifBlank { genericErrorMsg })
                    }
                }
            }
        )
    }

    // Block User Confirm Dialog overlay
    pendingBlock?.let { req ->
        val displayUsername = req.username ?: req.targetUserId.take(8)
        BlockConfirmDialog(
            username = displayUsername,
            isUnblock = false,
            onDismiss = { pendingBlock = null },
            onConfirm = {
                pendingBlock = null
                feedVm.blockUser(req.targetUserId, req.username, req.avatarUrl) { res ->
                    if (res.isSuccess) {
                        showToastMessage(context.getString(R.string.user_blocked_success, displayUsername))
                    } else {
                        showToastMessage(genericErrorMsg)
                    }
                }
            }
        )
    }
}
