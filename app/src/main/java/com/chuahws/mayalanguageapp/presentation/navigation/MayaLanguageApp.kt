package com.chuahws.mayalanguageapp.presentation.navigation


import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.Forum
import com.chuahws.mayalanguageapp.data.repository.FirestoreCommunityRepository
import com.chuahws.mayalanguageapp.presentation.community.CommunityScreen
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.Surface
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.chuahws.mayalanguageapp.R
import com.chuahws.mayalanguageapp.presentation.analytics.AnalyticsScreen
import com.chuahws.mayalanguageapp.presentation.app.AppDataViewModel
import com.chuahws.mayalanguageapp.presentation.auth.AuthViewModel
import com.chuahws.mayalanguageapp.presentation.auth.LoginScreen
import com.chuahws.mayalanguageapp.presentation.auth.RegisterScreen
import com.chuahws.mayalanguageapp.presentation.auth.ResetPasswordScreen
import com.chuahws.mayalanguageapp.presentation.dictionary.GlyphDictionaryHubScreen
import com.chuahws.mayalanguageapp.presentation.history.HistoryScreen
import com.chuahws.mayalanguageapp.presentation.history.ReportsScreen
import com.chuahws.mayalanguageapp.presentation.home.HomeScreen
import com.chuahws.mayalanguageapp.presentation.profile.ProfileScreen
import com.chuahws.mayalanguageapp.presentation.saved.SavedScreen
import com.chuahws.mayalanguageapp.presentation.translation.GlyphRecognitionViewModel
import com.chuahws.mayalanguageapp.presentation.translation.ImageTranslationScreen
import com.chuahws.mayalanguageapp.presentation.translation.TranslationViewModel
import kotlinx.coroutines.launch

private enum class AppPage {
    HOME,
    IMAGE_TRANSLATION,
    DICTIONARY,
    SAVED,
    HISTORY,
    ANALYTICS,
    REPORTS,
    NOTES,
    COMMUNITY,
    PROFILE,
}

private fun AppPage.title(): String = when (this) {
    AppPage.HOME -> "Maya Translate"
    AppPage.IMAGE_TRANSLATION -> "Maya glyph scanner"
    AppPage.DICTIONARY -> "Glyph dictionary"
    AppPage.SAVED -> "Favourites"
    AppPage.HISTORY -> "History"
    AppPage.ANALYTICS -> "My activity"
    AppPage.REPORTS -> "Reports"
    AppPage.PROFILE -> "Profile"
    AppPage.NOTES -> "Research notes"
    AppPage.COMMUNITY -> "Community"
}

private data class DrawerItem(
    val page: AppPage,
    val label: String,
    val icon: ImageVector,
)

private val exploreDrawerItems = listOf(
    DrawerItem(AppPage.IMAGE_TRANSLATION, "Maya glyph scanner", Icons.Rounded.CameraAlt),
    DrawerItem(
        AppPage.DICTIONARY,
        "Glyph dictionary",
        Icons.Rounded.MenuBook,
    ),
    DrawerItem(
        AppPage.SAVED,
        "Favourites",
        Icons.Rounded.Bookmark,
    ),
)

private val researchDrawerItems = listOf(
    DrawerItem(AppPage.NOTES, "Research notes", Icons.Rounded.EditNote),
    DrawerItem(AppPage.COMMUNITY, "Community Q&A", Icons.Rounded.Forum),
    DrawerItem(AppPage.REPORTS, "Reports", Icons.Rounded.Description),
    DrawerItem(
        AppPage.HISTORY,
        "History",
        Icons.Rounded.History,
    ),
    DrawerItem(
        AppPage.ANALYTICS,
        "My activity",
        Icons.Rounded.Analytics,
    ),
)

private val accountDrawerItems = listOf(
    DrawerItem(
        AppPage.PROFILE,
        "Profile",
        Icons.Rounded.Person,
    ),
)

@Composable
fun MayaLanguageApp(
    authViewModel: AuthViewModel,
    appDataViewModel: AppDataViewModel,
    translationViewModel: TranslationViewModel,
    firebaseConfigured: Boolean,
) {
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()

    if (authState.currentUser == null) {
        LaunchedEffect(Unit) {
            appDataViewModel.clearUser()
        }

        AuthFlow(
            authViewModel = authViewModel,
            firebaseConfigured = firebaseConfigured,
        )
    } else {
        val user = requireNotNull(authState.currentUser)

        LaunchedEffect(user.userId) {
            appDataViewModel.loadForUser(user.userId)
        }

        key(user.userId) {
            MainShell(
                userId = user.userId,
                email = user.email,
                firebaseConfigured = firebaseConfigured,
                authViewModel = authViewModel,
                appDataViewModel = appDataViewModel,
                translationViewModel = translationViewModel,
            )
        }
    }
}

@Composable
private fun AuthFlow(
    authViewModel: AuthViewModel,
    firebaseConfigured: Boolean,
) {
    val navController = rememberNavController()
    val state by authViewModel.uiState.collectAsStateWithLifecycle()

    NavHost(
        navController = navController,
        startDestination = "login",
    ) {
        composable("login") {
            LoginScreen(
                state = state,
                firebaseConfigured = firebaseConfigured,
                onEmailChanged = authViewModel::updateEmail,
                onPasswordChanged = authViewModel::updatePassword,
                onLogin = authViewModel::login,
                onRegister = {
                    authViewModel.clearMessage()
                    navController.navigate("register")
                },
                onForgotPassword = {
                    authViewModel.clearMessage()
                    navController.navigate("reset")
                },
            )
        }

        composable("register") {
            LaunchedEffect(
                state.registrationCompleted,
            ) {
                if (state.registrationCompleted) {
                    navController.popBackStack()
                }
            }

            RegisterScreen(
                state = state,
                onDisplayNameChanged =
                    authViewModel::updateDisplayName,
                onEmailChanged = authViewModel::updateEmail,
                onPasswordChanged =
                    authViewModel::updatePassword,
                onConfirmPasswordChanged =
                    authViewModel::updateConfirmPassword,
                onRegister = authViewModel::register,
                onBackToLogin = {
                    authViewModel.clearMessage()
                    navController.popBackStack()
                },
            )
        }

        composable("reset") {
            ResetPasswordScreen(
                state = state,
                onEmailChanged = authViewModel::updateEmail,
                onResetPassword =
                    authViewModel::sendPasswordReset,
                onBackToLogin = {
                    authViewModel.clearMessage()
                    navController.popBackStack()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainShell(
    userId: String,
    email: String,
    firebaseConfigured: Boolean,
    authViewModel: AuthViewModel,
    appDataViewModel: AppDataViewModel,
    translationViewModel: TranslationViewModel,
) {
    val state by appDataViewModel.uiState.collectAsStateWithLifecycle()
    val authState by authViewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed,
    )
    val scope = rememberCoroutineScope()
    val glyphModel: GlyphRecognitionViewModel = viewModel(key = "glyph-photo-$userId")
    val activity = LocalActivity.current
    DisposableEffect(glyphModel, activity) {
        onDispose {
            if (activity?.isChangingConfigurations != true) glyphModel.clear()
        }
    }

    var reportsStartWithActivity by rememberSaveable { mutableStateOf(false) }
    var dictionarySign by rememberSaveable { mutableStateOf<Int?>(null) }
    var dictionaryDrawing by rememberSaveable { mutableStateOf<String?>(null) }
    var currentPage by rememberSaveable { mutableStateOf(AppPage.HOME.name) }
    val page = AppPage.entries.firstOrNull { it.name == currentPage } ?: AppPage.HOME
    var backStack by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var historyScanId by rememberSaveable { mutableStateOf<String?>(null) }
    val screenStateHolder = rememberSaveableStateHolder()

    fun openDrawer() {
        scope.launch { drawerState.open() }
    }

    fun showPage(destination: AppPage) {
        dictionarySign = null
        dictionaryDrawing = null
        historyScanId = null
        currentPage = destination.name
        scope.launch { drawerState.close() }
    }

    fun goTo(destination: AppPage) {
        backStack = arrayListOf()
        if (destination == AppPage.REPORTS) reportsStartWithActivity = false
        showPage(destination)
    }

    fun openRelated(destination: AppPage) {
        if (page == destination) return
        if (backStack.lastOrNull() == destination.name) {
            backStack = ArrayList(backStack.dropLast(1))
        } else {
            backStack = ArrayList(backStack + page.name)
            if (destination == AppPage.REPORTS) reportsStartWithActivity = false
        }
        showPage(destination)
    }

    fun openReference(sign: Int? = null, drawing: String? = null) {
        openRelated(AppPage.DICTIONARY)
        dictionarySign = sign
        dictionaryDrawing = drawing
    }

    LaunchedEffect(state.message) {
        state.message?.let { message ->
            val retryTarget =
                when {
                    message.startsWith(
                        "Could not refresh your data"
                    ) -> "user"

                    message.startsWith(
                        "Could not load the dictionary"
                    ) -> "dictionary"

                    else -> null
                }

            val result =
                snackbarHostState.showSnackbar(
                    message = message,
                    actionLabel =
                        if (retryTarget != null) {
                            "Retry"
                        } else {
                            null
                        },
                )

            appDataViewModel.clearMessage()

            if (
                result ==
                    SnackbarResult.ActionPerformed
            ) {
                when (retryTarget) {
                    "user" ->
                        appDataViewModel.refresh()

                    "dictionary" ->
                        appDataViewModel
                            .loadDictionary(
                                state.dictionaryQuery
                            )
                }
            }
        }
    }

    LaunchedEffect(authState.message) {
        authState.message?.let {
            snackbarHostState.showSnackbar(it)
            authViewModel.clearMessage()
        }
    }

    if (state.profile == null && state.loading) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    LaunchedEffect(
        state.profile?.accountStatus,
    ) {
        if (
            state.profile?.accountStatus ==
                "suspended"
        ) {
            appDataViewModel.clearUser()
            authViewModel.signOut()
        }
    }

    LaunchedEffect(page) {
        if (
            page == AppPage.DICTIONARY &&
            state.dictionaryEntries.isEmpty()
        ) {
            appDataViewModel.loadDictionary()
        }
    }

    BackHandler(
        enabled = drawerState.isOpen,
    ) {
        scope.launch {
            drawerState.close()
        }
    }

    fun navigateBack() {
        val previous = AppPage.entries.firstOrNull { it.name == backStack.lastOrNull() }
        backStack = ArrayList(backStack.dropLast(1))
        showPage(previous ?: AppPage.HOME)
    }

    BackHandler(enabled = drawerState.isClosed && page != AppPage.HOME) { navigateBack() }

    val pageTitle = page.title()
    val previousPage = AppPage.entries.firstOrNull { it.name == backStack.lastOrNull() }
    val backLabel = previousPage?.let { previous ->
        if (previous == AppPage.IMAGE_TRANSLATION) "Back to scan" else "Back to ${previous.title().lowercase()}"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = true,
        drawerContent = {
            ModalDrawerSheet {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(
                            horizontal = 12.dp,
                            vertical = 18.dp,
                        ),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Image(painterResource(R.drawable.maya_translate_logo), null, Modifier.size(42.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Maya Translate", style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Text(state.profile?.displayName?.takeIf(String::isNotBlank) ?: email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }

                    NavigationDrawerItem(
                        selected =
                            page == AppPage.HOME,
                        onClick = {
                            goTo(AppPage.HOME)
                        },
                        icon = {
                            Icon(
                                Icons.Rounded.Home,
                                contentDescription = null,
                            )
                        },
                        label = {
                            Text("Home")
                        },
                    )

                    DrawerSectionLabel("Explore")
                    DrawerItems(exploreDrawerItems, page, ::goTo)
                    DrawerSectionLabel("Research")
                    DrawerItems(researchDrawerItems, page, ::goTo)

                    HorizontalDivider(
                        modifier = Modifier.padding(
                            vertical = 10.dp,
                        ),
                    )

                    DrawerSectionLabel("Account")
                    DrawerItems(
                        items = accountDrawerItems,
                        currentPage = page,
                        onSelect = ::goTo,
                    )
                }
            }
        },
    ) {
        Scaffold(
            snackbarHost = {
                SnackbarHost(snackbarHostState)
            },
            topBar = {
                if (page != AppPage.PROFILE) {
                    Column {
                        TopAppBar(
                            title = { Text(pageTitle, style = MaterialTheme.typography.titleLarge) },
                            navigationIcon = {
                                if (backLabel != null) {
                                    IconButton(onClick = ::navigateBack) {
                                        Icon(Icons.Rounded.ArrowBack, backLabel)
                                    }
                                } else {
                                    IconButton(onClick = ::openDrawer) { Icon(Icons.Rounded.Menu, "Open menu") }
                                }
                            },
                            actions = {
                                if (backLabel != null) {
                                    IconButton(onClick = ::openDrawer) { Icon(Icons.Rounded.Menu, "Open menu") }
                                }
                            },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                navigationIconContentColor = MaterialTheme.colorScheme.primary,
                                actionIconContentColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (
                            state.loading ||
                            state.dictionaryLoading
                        ) {
                            LinearProgressIndicator()
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier.padding(
                    innerPadding
                ),
            ) {
                screenStateHolder.SaveableStateProvider(page.name) {
                    when (page) {
                        AppPage.HOME ->
                            HomeScreen(
                                recentScans = state.history.filter { it.glyphScanRecord }
                                    .sortedByDescending { it.createdAtMillis }.take(3),
                                displayName =
                                    state.profile
                                        ?.displayName
                                        .orEmpty(),
                                onImageTranslation = { openRelated(AppPage.IMAGE_TRANSLATION) },
                                onHistory = { openRelated(AppPage.HISTORY) },
                                onDictionary = { openRelated(AppPage.DICTIONARY) },
                                onProfile = { openRelated(AppPage.PROFILE) },
                                onCommunity = { openRelated(AppPage.COMMUNITY) },
                                onOpenRecentScan = { scan ->
                                    openRelated(AppPage.HISTORY)
                                    historyScanId = scan.translationId
                                },
                            )

                        AppPage.IMAGE_TRANSLATION ->
                            ImageTranslationScreen(
                                viewModel = translationViewModel,
                                onSaveEntry = appDataViewModel::saveEntry,
                                onRecordGlyphScan = appDataViewModel::recordGlyphScan,
                                onToggleGlyphFavorite = appDataViewModel::toggleGlyphFavorite,
                                savedGlyphIds = state.savedVocabulary
                                    .filter { it.glyphScanRecord }
                                    .map { it.savedId }
                                    .toSet(),
                                onOpenHistory = { openRelated(AppPage.HISTORY) },
                                onOpenFavourites = { openRelated(AppPage.SAVED) },
                                onOpenDictionary = { openReference() },
                                onOpenSign = ::openReference,
                                glyphModel = glyphModel,
                            )

                        AppPage.NOTES -> GlyphDictionaryHubScreen(
                            accountId = state.userId ?: "local",
                            notesOnly = true,
                            onOpenDictionary = { openRelated(AppPage.DICTIONARY) },
                        )
                        AppPage.DICTIONARY ->
                            GlyphDictionaryHubScreen(
                                accountId = state.userId ?: "local",
                                requestedSign = dictionarySign,
                                requestedDrawing = dictionaryDrawing,
                                onReferenceOpened = { dictionarySign = null; dictionaryDrawing = null },
                                onBackToScan = if (backLabel != null) ::navigateBack else null,
                                referenceCloseLabel = backLabel ?: "Close",
                                onOpenResearchNotes = { openRelated(AppPage.NOTES) },
                            )

                        AppPage.COMMUNITY -> {
                            val repository = remember(firebaseConfigured) {
                                if (firebaseConfigured) FirestoreCommunityRepository() else null
                            }
                            CommunityScreen(
                                repository = repository,
                                userId = userId,
                                canModerate = state.profile?.role == "admin",
                            )
                        }

                        AppPage.SAVED ->
                            SavedScreen(
                                items =
                                    state
                                        .savedVocabulary,
                                onRemove =
                                    appDataViewModel
                                        ::removeSaved,
                                onOpenScan = { openRelated(AppPage.IMAGE_TRANSLATION) },
                                onOpenReference = ::openReference,
                                onOpenHistory = { openRelated(AppPage.HISTORY) },
                                updatingFavouriteIds = state.updatingFavouriteIds,
                            )

                        AppPage.HISTORY ->
                            HistoryScreen(
                                history = state.history,
                                onDelete = appDataViewModel::deleteHistory,
                                savedGlyphIds = state.savedVocabulary
                                    .filter { it.glyphScanRecord }
                                    .map { it.savedId }
                                    .toSet(),
                                onToggleGlyphFavorite = appDataViewModel::toggleGlyphFavorite,
                                onOpenReports = { openRelated(AppPage.REPORTS) },
                                onOpenScan = { openRelated(AppPage.IMAGE_TRANSLATION) },
                                onOpenReference = ::openReference,
                                requestedScanId = historyScanId,
                                onRequestedScanOpened = { historyScanId = null },
                                onClearHistory = appDataViewModel::clearGlyphHistory,
                                clearing = state.clearingGlyphHistory,
                                deletingIds = state.deletingHistoryIds,
                                updatingFavouriteIds = state.updatingFavouriteIds,
                            )

                        AppPage.REPORTS -> ReportsScreen(
                            history = state.history,
                            loading = state.loading,
                            startWithActivity = reportsStartWithActivity,
                            onModeChanged = { reportsStartWithActivity = it },
                            onOpenScan = { openRelated(AppPage.IMAGE_TRANSLATION) },
                        )

                        AppPage.ANALYTICS ->
                            AnalyticsScreen(
                                history = state.history,
                                saved = state.savedVocabulary,
                                onDelete = appDataViewModel::deleteHistory,
                                onClearActivity = appDataViewModel::clearGlyphHistory,
                                onToggleFavourite = appDataViewModel::toggleGlyphFavorite,
                                onOpenScan = { openRelated(AppPage.IMAGE_TRANSLATION) },
                                onOpenFavourites = { openRelated(AppPage.SAVED) },
                                onOpenReference = ::openReference,
                                loading = state.loading,
                                clearing = state.clearingGlyphHistory,
                                deletingIds = state.deletingHistoryIds,
                                updatingFavouriteIds = state.updatingFavouriteIds,
                                onOpenReports = {
                                    openRelated(AppPage.REPORTS)
                                    reportsStartWithActivity = true
                                },
                            )

                        AppPage.PROFILE ->
                            ProfileScreen(
                                profile = state.profile,
                                email = email,
                                onOpenMenu = ::openDrawer,
                                onUpdateName =
                                    appDataViewModel
                                        ::updateDisplayName,
                                onResetPassword =
                                    authViewModel
                                        ::sendPasswordReset,
                                onSignOut = {
                                    appDataViewModel
                                        .clearUser()
                                    authViewModel
                                        .signOut()
                                },
                            )
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerSectionLabel(
    text: String,
) {
    Text(
        text = text,
        style =
            MaterialTheme.typography.labelMedium,
        color =
            MaterialTheme.colorScheme
                .onSurfaceVariant,
        modifier = Modifier.padding(
            start = 16.dp,
            top = 14.dp,
            end = 16.dp,
            bottom = 4.dp,
        ),
    )
}

@Composable
private fun DrawerItems(
    items: List<DrawerItem>,
    currentPage: AppPage,
    onSelect: (AppPage) -> Unit,
) {
    items.forEach { item ->
        NavigationDrawerItem(
            selected =
                currentPage == item.page,
            onClick = {
                onSelect(item.page)
            },
            icon = {
                Icon(
                    imageVector = item.icon,
                    contentDescription = null,
                )
            },
            label = {
                Text(item.label)
            },
        )
    }
}
