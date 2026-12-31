package com.vasilispngs.appupdater.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.Failure
import com.vasilispngs.appupdater.data.InstallEvent
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.SelfUpdate
import com.vasilispngs.appupdater.data.ThemeMode
import com.vasilispngs.appupdater.installer.PackageFile
import com.vasilispngs.appupdater.installer.allFilesSettings
import com.vasilispngs.appupdater.installer.hasSystemFilePicker
import com.vasilispngs.appupdater.ui.components.BarAction
import com.vasilispngs.appupdater.ui.components.CompactMargin
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.MaxListWidth
import com.vasilispngs.appupdater.ui.components.SharedAxisTransitions
import com.vasilispngs.appupdater.ui.components.SmallSpacing
import com.vasilispngs.appupdater.ui.components.SnackbarMargin
import com.vasilispngs.appupdater.ui.components.TV_BUTTON_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.TV_RAIL_ITEM_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.ThemeDialog
import com.vasilispngs.appupdater.ui.components.TvOverscanHorizontal
import com.vasilispngs.appupdater.ui.components.TvOverscanVertical
import com.vasilispngs.appupdater.ui.components.TvPivotScroll
import com.vasilispngs.appupdater.ui.components.TvSnackbarHost
import com.vasilispngs.appupdater.ui.components.WideMargin
import com.vasilispngs.appupdater.ui.components.isTelevision
import com.vasilispngs.appupdater.ui.components.rememberCollapsibleScrollBehavior
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tvFocusScale
import com.vasilispngs.appupdater.updates.ScanProblem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.math.roundToInt

private const val PLAY_STORE_PACKAGE = "com.android.vending"
private const val PLAY_LISTING_URL = "https://play.google.com/store/apps/details?id="
private val TvBrandIconSize = 20.dp
private val TvRailHeaderStartPadding = 20.dp
private val TvRailExpandedBreakpoint = WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND.dp
private val TvWideBreakpoint = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp

@Serializable
internal sealed interface Screen : NavKey {
    @Serializable
    data object Updates : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object Packages : Screen

    @Serializable
    data object IgnoredApps : Screen
}

private enum class TvDestination(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    val screen: Screen
) {
    Updates(R.string.updates, R.drawable.ic_updates, Screen.Updates),
    Packages(R.string.install_bundle, R.drawable.ic_apk_install, Screen.Packages),
    Settings(R.string.settings, R.drawable.ic_settings, Screen.Settings)
}

@Composable
fun AppUpdaterApp(
    viewModel: AppUpdaterViewModel,
    themeMode: ThemeMode,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkSelfUpdate() }
    ReportDrawnWhen { uiState.loaded }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::installBundle)
    }
    val activity = LocalActivity.current
    var pendingPlay by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPlayAll by rememberSaveable { mutableStateOf(false) }
    var pendingSelfUpdate by rememberSaveable { mutableStateOf(false) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingPlay?.let { packageName ->
            uiState.updates.firstOrNull { it.packageName == packageName }?.let(viewModel::updateFromPlay)
        }
        if (pendingPlayAll) viewModel.updateAllFromPlay()
        if (pendingSelfUpdate) viewModel.updateApp()
        pendingPlay = null
        pendingPlayAll = false
        pendingSelfUpdate = false
    }
    val resources = LocalResources.current
    val noBrowser = stringResource(R.string.no_browser)
    val toolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    val television = isTelevision()
    val systemPicker = remember(context) { context.hasSystemFilePicker() }
    val allFilesSettings = remember(context) { context.allFilesSettings() }
    var allFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var ignoredNotice by remember { mutableStateOf<Pair<String, String>?>(null) }
    val updateFromPlay: (AppUpdateInfo) -> Unit = { update ->
        when {
            update.playUpdate?.paid == true -> {
                val listing = PLAY_LISTING_URL + update.packageName
                if (!openUrl(context, listing, PLAY_STORE_PACKAGE) && !openUrl(context, listing)) transientMessage = noBrowser
            }
            askForNotifications(context, activity) -> {
                pendingPlay = update.packageName
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> viewModel.updateFromPlay(update)
        }
    }
    val updateAllFromPlay = {
        if (askForNotifications(context, activity)) {
            pendingPlayAll = true
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.updateAllFromPlay()
        }
    }
    val updateApp = {
        if (askForNotifications(context, activity)) {
            pendingSelfUpdate = true
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.updateApp()
        }
    }
    val onPickBundle: ((() -> Unit) -> Unit)? = if (systemPicker) {
        { onUnavailable ->
            try {
                bundlePicker.launch(arrayOf("*/*"))
            } catch (_: ActivityNotFoundException) {
                onUnavailable()
            }
        }
    } else {
        null
    }
    val onPackagesResume = {
        val granted = Environment.isExternalStorageManager()
        allFiles = granted
        if (granted) viewModel.loadPackages()
    }

    transientMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            transientMessage = null
        }
    }

    ignoredNotice?.let { (packageName, appName) ->
        LaunchedEffect(packageName) {
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(R.string.ignored_app_message, appName),
                actionLabel = resources.getString(R.string.undo)
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.unignorePackage(packageName)
            ignoredNotice = null
        }
    }

    uiState.messages.firstOrNull()?.let { message ->
        LaunchedEffect(message.id) {
            snackbarHostState.showSnackbar(message.event.text(resources))
            viewModel.messageShown(message.id)
        }
    }

    uiState.confirmation?.let { confirmation ->
        SideEffect(confirmation) {
            viewModel.confirmationShown(confirmation)
            if (runCatching { context.startActivity(confirmation) }.isFailure) {
                viewModel.confirmationFailed(confirmation)
            }
        }
    }

    AppUpdaterApp(
        uiState = uiState,
        themeMode = themeMode,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onPickBundle = onPickBundle,
        onApkMirror = { url ->
            val opened = if (television) {
                openUrl(context, url)
            } else {
                openCustomTab(context, url, themeMode, toolbarColor) || openUrl(context, url)
            }
            if (!opened) transientMessage = noBrowser
        },
        onPlay = updateFromPlay,
        onPlayAll = updateAllFromPlay,
        onCancelPlay = viewModel::cancelPlayUpdate,
        onCancelAllPlay = viewModel::cancelAllPlayUpdates,
        onIgnore = { packageName, appName ->
            viewModel.ignorePackage(packageName)
            ignoredNotice = packageName to appName
        },
        onUnignore = viewModel::unignorePackage,
        onIncludeDisabledAppsChange = viewModel::setIncludeDisabledApps,
        onThemeChange = viewModel::setThemeMode,
        selfUpdate = selfUpdate,
        onUpdateApp = updateApp,
        hasMessage = uiState.messages.isNotEmpty() || transientMessage != null || ignoredNotice != null,
        packages = packages,
        allFiles = allFiles,
        onAllFiles = allFilesSettings?.let { intent -> { val _ = runCatching { context.startActivity(intent) } } },
        onPackagesResume = onPackagesResume,
        onLoadPackages = viewModel::loadPackages,
        storageChanges = viewModel.storageChanges,
        onInstallPackage = viewModel::installBundle,
        modifier = modifier
    )
}

@Composable
internal fun AppUpdaterApp(
    uiState: AppUpdaterUiState,
    themeMode: ThemeMode,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onPickBundle: ((() -> Unit) -> Unit)?,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    selfUpdate: SelfUpdate,
    onUpdateApp: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayAll: () -> Unit = {},
    onCancelPlay: (String) -> Unit = {},
    onCancelAllPlay: () -> Unit = {},
    onIgnore: (String, String) -> Unit = { _, _ -> },
    onUnignore: (String) -> Unit = {},
    hasMessage: Boolean = false,
    packages: List<PackageFile>? = emptyList(),
    allFiles: Boolean = true,
    onAllFiles: (() -> Unit)? = null,
    onPackagesResume: () -> Unit = {},
    onLoadPackages: () -> Unit = {},
    storageChanges: Flow<Unit> = emptyFlow(),
    onInstallPackage: (Uri) -> Unit = {},
    television: Boolean = isTelevision()
) {
    val backStack = rememberSerializable(serializer = serializer()) { NavBackStack<Screen>(Screen.Updates) }
    val updatesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val packagesListState = rememberLazyListState()
    val ignoredListState = rememberLazyListState()
    val updatesBarState = rememberTopAppBarState()
    val settingsBarState = rememberTopAppBarState()
    val packagesBarState = rememberTopAppBarState()
    val ignoredBarState = rememberTopAppBarState()
    val updatesFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val packagesFocus = remember { FocusRequester() }
    val ignoredFocus = remember { FocusRequester() }
    val updatesTopBarFocus = remember { FocusRequester() }
    val ignoredBackFocus = remember { FocusRequester() }
    val snackbarFocus = remember { FocusRequester() }
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current

    LaunchedEffect(selfUpdate, hasMessage) {
        if (hasMessage || selfUpdate == SelfUpdate.Idle) return@LaunchedEffect
        val result = when (selfUpdate) {
            SelfUpdate.Available -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_available),
                actionLabel = resources.getString(R.string.self_update_action),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Downloading -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_downloading),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Installing -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_installing),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Failed -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_failed),
                actionLabel = resources.getString(R.string.try_again),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Idle -> return@LaunchedEffect
        }
        if (result == SnackbarResult.ActionPerformed) onUpdateApp()
    }

    val updates = remember(uiState.installedApps, uiState.updates) {
        val installedByPackage = uiState.installedApps.associateBy(InstalledApp::packageName)
        uiState.updates.mapNotNull { update ->
            installedByPackage[update.packageName]?.let { it to update }
        }
    }
    val ignoredApps = remember(uiState.installedApps, uiState.ignoredPackages) {
        uiState.installedApps.filter { it.packageName in uiState.ignoredPackages }
    }

    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            val _ = backStack.removeLastOrNull()
        }
    }
    val pop: (Screen) -> Unit = { screen ->
        if (backStack.lastOrNull() == screen) goBack()
    }
    val openSettings: () -> Unit = {
        if (backStack.last() != Screen.Settings) backStack.add(Screen.Settings)
    }
    val openPackages: () -> Unit = {
        if (backStack.last() != Screen.Packages) backStack.add(Screen.Packages)
    }
    val openIgnoredApps: () -> Unit = {
        if (backStack.last() != Screen.IgnoredApps) backStack.add(Screen.IgnoredApps)
    }
    val selectTvTab: (Screen) -> Unit = { screen ->
        if (backStack.last() != screen) {
            backStack.subList(1, backStack.size).clear()
            if (screen != Screen.Updates) backStack.add(screen)
        }
    }
    val pickBundle: () -> Unit = {
        if (onPickBundle != null) onPickBundle(openPackages) else openPackages()
    }

    if (television) {
        TvAppUpdaterShell(
            backStack = backStack,
            updatesListState = updatesListState,
            packagesListState = packagesListState,
            settingsListState = settingsListState,
            ignoredListState = ignoredListState,
            updatesFocus = updatesFocus,
            packagesFocus = packagesFocus,
            settingsFocus = settingsFocus,
            ignoredFocus = ignoredFocus,
            ignoredBackFocus = ignoredBackFocus,
            snackbarFocus = snackbarFocus,
            uiState = uiState,
            updates = updates,
            ignoredApps = ignoredApps,
            packages = packages,
            allFiles = allFiles,
            onAllFiles = onAllFiles,
            storageChanges = storageChanges,
            themeMode = themeMode,
            snackbarHostState = snackbarHostState,
            onSelectTab = selectTvTab,
            onOpenIgnoredApps = openIgnoredApps,
            onBack = goBack,
            onRefresh = onRefresh,
            onApkMirror = onApkMirror,
            onPlay = onPlay,
            onPlayAll = onPlayAll,
            onCancelPlay = onCancelPlay,
            onCancelAllPlay = onCancelAllPlay,
            onIgnore = onIgnore,
            onUnignore = onUnignore,
            onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
            onTheme = { themeDialog = true },
            onPackagesResume = onPackagesResume,
            onLoadPackages = onLoadPackages,
            onInstallPackage = { uri ->
                selectTvTab(Screen.Updates)
                onInstallPackage(uri)
            },
            modifier = modifier
        )
    } else {
        MobileAppUpdaterShell(
            backStack = backStack,
            updatesListState = updatesListState,
            packagesListState = packagesListState,
            settingsListState = settingsListState,
            ignoredListState = ignoredListState,
            updatesBarState = updatesBarState,
            packagesBarState = packagesBarState,
            settingsBarState = settingsBarState,
            ignoredBarState = ignoredBarState,
            updatesFocus = updatesFocus,
            packagesFocus = packagesFocus,
            settingsFocus = settingsFocus,
            ignoredFocus = ignoredFocus,
            updatesTopBarFocus = updatesTopBarFocus,
            ignoredBackFocus = ignoredBackFocus,
            snackbarFocus = snackbarFocus,
            uiState = uiState,
            updates = updates,
            ignoredApps = ignoredApps,
            packages = packages,
            allFiles = allFiles,
            onAllFiles = onAllFiles,
            storageChanges = storageChanges,
            themeMode = themeMode,
            snackbarHostState = snackbarHostState,
            onOpenSettings = openSettings,
            onOpenIgnoredApps = openIgnoredApps,
            onPickBundle = pickBundle,
            onPop = pop,
            onBack = goBack,
            onRefresh = onRefresh,
            onApkMirror = onApkMirror,
            onPlay = onPlay,
            onPlayAll = onPlayAll,
            onCancelPlay = onCancelPlay,
            onCancelAllPlay = onCancelAllPlay,
            onIgnore = onIgnore,
            onUnignore = onUnignore,
            onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
            onTheme = { themeDialog = true },
            onPackagesResume = onPackagesResume,
            onLoadPackages = onLoadPackages,
            onInstallPackage = onInstallPackage,
            modifier = modifier
        )
    }

    if (themeDialog) {
        ThemeDialog(
            current = themeMode,
            television = television,
            onDismiss = { themeDialog = false },
            onSelect = onThemeChange
        )
    }
}

@Composable
private fun MobileAppUpdaterShell(
    backStack: NavBackStack<Screen>,
    updatesListState: LazyListState,
    packagesListState: LazyListState,
    settingsListState: LazyListState,
    ignoredListState: LazyListState,
    updatesBarState: TopAppBarState,
    packagesBarState: TopAppBarState,
    settingsBarState: TopAppBarState,
    ignoredBarState: TopAppBarState,
    updatesFocus: FocusRequester,
    packagesFocus: FocusRequester,
    settingsFocus: FocusRequester,
    ignoredFocus: FocusRequester,
    updatesTopBarFocus: FocusRequester,
    ignoredBackFocus: FocusRequester,
    snackbarFocus: FocusRequester,
    uiState: AppUpdaterUiState,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    ignoredApps: List<InstalledApp>,
    packages: List<PackageFile>?,
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    storageChanges: Flow<Unit>,
    themeMode: ThemeMode,
    snackbarHostState: SnackbarHostState,
    onOpenSettings: () -> Unit,
    onOpenIgnoredApps: () -> Unit,
    onPickBundle: () -> Unit,
    onPop: (Screen) -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onPlayAll: () -> Unit,
    onCancelPlay: (String) -> Unit,
    onCancelAllPlay: () -> Unit,
    onIgnore: (String, String) -> Unit,
    onUnignore: (String) -> Unit,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onTheme: () -> Unit,
    onPackagesResume: () -> Unit,
    onLoadPackages: () -> Unit,
    onInstallPackage: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val current = backStack.last()
    val inputModeManager = LocalInputModeManager.current
    val resources = LocalResources.current
    val windowInfo = currentWindowAdaptiveInfoV2()
    val margin = if (windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)) {
        WideMargin
    } else {
        CompactMargin
    }
    val window = LocalWindow.current
    val navigationBarScrim = WindowInsets.navigationBars.getBottom(LocalDensity.current) > 0
    SideEffect(window, navigationBarScrim) { window?.isNavigationBarContrastEnforced = navigationBarScrim }

    val hasUpdatesContent = updates.isNotEmpty() || (uiState.loaded && uiState.problems.isNotEmpty())
    val hasPackagesContent = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())
    val hasIgnoredContent = ignoredApps.isNotEmpty()
    val snackbarAction = snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null

    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val spatial = motion.defaultSpatialSpec<IntOffset>()

    val content: @Composable (Screen) -> Unit = { screen ->
        val listState = when (screen) {
            Screen.Updates -> updatesListState
            Screen.Settings -> settingsListState
            Screen.Packages -> packagesListState
            Screen.IgnoredApps -> ignoredListState
        }
        val barState = when (screen) {
            Screen.Updates -> updatesBarState
            Screen.Settings -> settingsBarState
            Screen.Packages -> packagesBarState
            Screen.IgnoredApps -> ignoredBarState
        }
        val (scrollBehavior, canScroll) = rememberCollapsibleScrollBehavior(listState, barState)
        val contentInsets = ScaffoldDefaults.contentWindowInsets
        var snackbarHeight by remember { mutableIntStateOf(0) }
        BoxWithConstraints {
            val layoutDirection = LocalLayoutDirection.current
            val insets = contentInsets.asPaddingValues()
            val safeWidth = maxWidth - insets.calculateStartPadding(layoutDirection) - insets.calculateEndPadding(layoutDirection)
            val sideMargin = ((safeWidth - MaxListWidth) / 2).coerceAtLeast(margin)
            val barSidePadding = (sideMargin - CompactMargin).coerceAtLeast(0.dp)
            val updatesDown = when {
                hasUpdatesContent -> updatesFocus
                snackbarAction -> snackbarFocus
                else -> FocusRequester.Default
            }
            val packagesDown = when {
                hasPackagesContent -> packagesFocus
                snackbarAction -> snackbarFocus
                else -> FocusRequester.Default
            }
            val ignoredDown = when {
                hasIgnoredContent -> ignoredFocus
                snackbarAction -> snackbarFocus
                else -> FocusRequester.Default
            }
            Scaffold(
                topBar = {
                    MediumFlexibleTopAppBar(
                        title = {
                            val titleRes = when (screen) {
                                Screen.Updates -> R.string.app_name
                                Screen.Settings -> R.string.settings
                                Screen.Packages -> R.string.install_bundle
                                Screen.IgnoredApps -> R.string.ignored_apps
                            }
                            Text(text = stringResource(titleRes), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        navigationIcon = {
                            if (screen != Screen.Updates) {
                                BarAction(
                                    icon = R.drawable.ic_arrow_back,
                                    label = stringResource(R.string.back),
                                    onClick = { onPop(screen) },
                                    modifier = Modifier
                                        .then(if (screen == Screen.IgnoredApps) Modifier.focusRequester(ignoredBackFocus) else Modifier)
                                        .focusProperties {
                                            down = when (screen) {
                                                Screen.Settings -> settingsFocus
                                                Screen.Packages -> packagesDown
                                                Screen.IgnoredApps -> ignoredDown
                                                Screen.Updates -> FocusRequester.Default
                                            }
                                        }
                                )
                            }
                        },
                        actions = {
                            when (screen) {
                                Screen.Updates -> {
                                    val toUpdates = Modifier.focusProperties { down = updatesDown }
                                    if (inputModeManager.inputMode == InputMode.Keyboard) {
                                        BarAction(
                                            icon = R.drawable.ic_refresh,
                                            label = stringResource(R.string.refresh),
                                            onClick = onRefresh,
                                            modifier = toUpdates
                                        )
                                    }
                                    BarAction(
                                        icon = R.drawable.ic_apk_install,
                                        label = stringResource(R.string.install_bundle),
                                        onClick = onPickBundle,
                                        modifier = toUpdates
                                    )
                                    BarAction(
                                        icon = R.drawable.ic_settings,
                                        label = stringResource(R.string.settings),
                                        onClick = onOpenSettings,
                                        modifier = toUpdates.focusRequester(updatesTopBarFocus)
                                    )
                                }
                                Screen.Packages -> if (allFiles) {
                                    BarAction(
                                        icon = R.drawable.ic_refresh,
                                        label = stringResource(R.string.refresh),
                                        onClick = onLoadPackages,
                                        modifier = Modifier.focusProperties { down = packagesDown }
                                    )
                                }
                                Screen.Settings, Screen.IgnoredApps -> Unit
                            }
                        },
                        windowInsets = TopAppBarDefaults.windowInsets
                            .add(WindowInsets(left = barSidePadding, right = barSidePadding)),
                        scrollBehavior = scrollBehavior
                    )
                },
                snackbarHost = {
                    Box(
                        modifier = Modifier
                            .padding(horizontal = (sideMargin - SnackbarMargin).coerceAtLeast(0.dp))
                            .onSizeChanged { snackbarHeight = it.height }
                    ) {
                        if (screen == current) {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.focusRequester(snackbarFocus)
                            )
                        }
                    }
                },
                contentWindowInsets = contentInsets
            ) { padding ->
                val density = LocalDensity.current
                val contentPadding = PaddingValues(
                    start = padding.calculateStartPadding(layoutDirection) + sideMargin,
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(layoutDirection) + sideMargin,
                    bottom = padding.calculateBottomPadding() + margin + with(density) { snackbarHeight.toDp() }
                )
                val emptyMinHeight = with(density) {
                    val topPx = contentPadding.calculateTopPadding().roundToPx()
                    val bottomPx = contentPadding.calculateBottomPadding().roundToPx()
                    (constraints.maxHeight - topPx - bottomPx + barState.heightOffset.roundToInt()).coerceAtLeast(0).toDp()
                }
                when (screen) {
                    Screen.Updates -> UpdatesScreen(
                        listState = updatesListState,
                        barState = updatesBarState,
                        nestedScroll = scrollBehavior?.nestedScrollConnection,
                        canScroll = canScroll,
                        focus = updatesFocus,
                        exitFocus = updatesTopBarFocus,
                        contentPadding = contentPadding,
                        emptyMinHeight = emptyMinHeight,
                        loaded = uiState.loaded,
                        loading = uiState.scanning && !uiState.loaded,
                        refreshing = uiState.scanning && uiState.loaded,
                        notice = uiState.problems.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text(resources) },
                        updates = updates,
                        installs = uiState.installs,
                        playInstalls = uiState.playInstalls,
                        onApkMirror = onApkMirror,
                        onPlay = onPlay,
                        onPlayAll = onPlayAll,
                        onCancelPlay = onCancelPlay,
                        onCancelAllPlay = onCancelAllPlay,
                        onIgnore = onIgnore,
                        onRefresh = onRefresh
                    )
                    Screen.Settings -> SettingsScreen(
                        listState = settingsListState,
                        barState = settingsBarState,
                        nestedScroll = scrollBehavior?.nestedScrollConnection,
                        canScroll = canScroll,
                        focus = settingsFocus,
                        contentPadding = contentPadding,
                        themeMode = themeMode,
                        includeDisabledApps = uiState.includeDisabledApps,
                        ignoredAppsCount = ignoredApps.size,
                        onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
                        onIgnoredApps = onOpenIgnoredApps,
                        onTheme = onTheme
                    )
                    Screen.IgnoredApps -> IgnoredAppsScreen(
                        listState = ignoredListState,
                        barState = ignoredBarState,
                        nestedScroll = scrollBehavior?.nestedScrollConnection,
                        canScroll = canScroll,
                        focus = ignoredFocus,
                        exitFocus = ignoredBackFocus,
                        contentPadding = contentPadding,
                        emptyMinHeight = emptyMinHeight,
                        ignoredApps = ignoredApps,
                        onUnignore = onUnignore
                    )
                    Screen.Packages -> PackagesScreen(
                        listState = packagesListState,
                        barState = packagesBarState,
                        nestedScroll = scrollBehavior?.nestedScrollConnection,
                        canScroll = canScroll,
                        focus = packagesFocus,
                        contentPadding = contentPadding,
                        emptyMinHeight = emptyMinHeight,
                        allFiles = allFiles,
                        onAllFiles = onAllFiles,
                        packages = packages,
                        storageChanges = storageChanges,
                        onResume = onPackagesResume,
                        onRefresh = onLoadPackages,
                        onSelect = { uri ->
                            onPop(Screen.Packages)
                            onInstallPackage(uri)
                        }
                    )
                }
            }
        }
    }

    NavDisplay(
        backStack = backStack,
        modifier = modifier,
        onBack = onBack,
        transitionSpec = { SharedAxisTransitions.forward(spatial, fade) },
        popTransitionSpec = { SharedAxisTransitions.backward(spatial, fade) },
        predictivePopTransitionSpec = { swipeEdge -> SharedAxisTransitions.predictiveBack(swipeEdge, spatial, fade) }
    ) { screen -> NavEntry(screen, contentKey = screen.toString(), content = content) }
}

@Composable
private fun TvAppUpdaterShell(
    backStack: NavBackStack<Screen>,
    updatesListState: LazyListState,
    packagesListState: LazyListState,
    settingsListState: LazyListState,
    ignoredListState: LazyListState,
    updatesFocus: FocusRequester,
    packagesFocus: FocusRequester,
    settingsFocus: FocusRequester,
    ignoredFocus: FocusRequester,
    ignoredBackFocus: FocusRequester,
    snackbarFocus: FocusRequester,
    uiState: AppUpdaterUiState,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    ignoredApps: List<InstalledApp>,
    packages: List<PackageFile>?,
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    storageChanges: Flow<Unit>,
    themeMode: ThemeMode,
    snackbarHostState: SnackbarHostState,
    onSelectTab: (Screen) -> Unit,
    onOpenIgnoredApps: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onPlayAll: () -> Unit,
    onCancelPlay: (String) -> Unit,
    onCancelAllPlay: () -> Unit,
    onIgnore: (String, String) -> Unit,
    onUnignore: (String) -> Unit,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onTheme: () -> Unit,
    onPackagesResume: () -> Unit,
    onLoadPackages: () -> Unit,
    onInstallPackage: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val current = backStack.last()
    val activeDestination = when (current) {
        Screen.Updates -> TvDestination.Updates
        Screen.Packages -> TvDestination.Packages
        Screen.Settings, Screen.IgnoredApps -> TvDestination.Settings
    }
    val resources = LocalResources.current
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val spatial = motion.defaultSpatialSpec<IntOffset>()
    val density = LocalDensity.current
    val railItemFocus = remember { List(TvDestination.entries.size) { FocusRequester() } }
    val activeRailFocus = railItemFocus[activeDestination.ordinal]
    val refreshFocus = remember { FocusRequester() }
    var focusTarget by remember { mutableStateOf<Screen?>(Screen.Updates) }
    var snackbarHeight by remember { mutableIntStateOf(0) }

    val notice = uiState.problems.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text(resources) }
    val snackbarAction = snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null
    val hasUpdatesList = updates.isNotEmpty() || (uiState.loaded && notice != null)
    val hasPackagesList = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())
    val showRefresh = current == Screen.Updates || (current == Screen.Packages && allFiles)
    val hasContentFocus = when (current) {
        Screen.Updates -> hasUpdatesList
        Screen.Packages -> hasPackagesList
        Screen.Settings -> true
        Screen.IgnoredApps -> true
    }
    val activeContentFocus = when (current) {
        Screen.Updates -> updatesFocus
        Screen.Packages -> packagesFocus
        Screen.Settings -> settingsFocus
        Screen.IgnoredApps -> if (ignoredApps.isNotEmpty()) ignoredFocus else ignoredBackFocus
    }
    val activeUpFocus = when {
        hasContentFocus -> activeContentFocus
        showRefresh -> refreshFocus
        else -> activeRailFocus
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wide = maxWidth >= TvWideBreakpoint
            val railExpanded = maxWidth >= TvRailExpandedBreakpoint
            val railState = rememberWideNavigationRailState(
                initialValue = if (railExpanded) WideNavigationRailValue.Expanded else WideNavigationRailValue.Collapsed
            )
            LaunchedEffect(railExpanded) {
                if (railExpanded) railState.expand() else railState.collapse()
            }
            val horizontalOverscan = if (wide) TvOverscanHorizontal else CompactMargin
            val bottomPadding = ContentMargin + with(density) { snackbarHeight.toDp() }
            val contentPadding = PaddingValues(
                start = ContentMargin,
                top = SmallSpacing,
                end = ContentMargin,
                bottom = bottomPadding
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalOverscan, vertical = TvOverscanVertical)
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    WideNavigationRail(
                        state = railState,
                        windowInsets = WindowInsets(0),
                        contentPadding = PaddingValues(0.dp),
                        header = if (railExpanded || showRefresh) {
                            {
                                Column(
                                    modifier = Modifier.padding(
                                        start = TvRailHeaderStartPadding,
                                        top = if (railExpanded) SmallSpacing else 0.dp,
                                        end = TvRailHeaderStartPadding
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(ContentMargin)
                                ) {
                                    if (railExpanded) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(SmallSpacing),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_updates),
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(TvBrandIconSize)
                                            )
                                            Text(
                                                text = stringResource(R.string.app_name),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    if (showRefresh) {
                                        ExtendedFloatingActionButton(
                                            text = { Text(text = stringResource(R.string.refresh), maxLines = 1) },
                                            icon = {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_refresh),
                                                    contentDescription = stringResource(R.string.refresh)
                                                )
                                            },
                                            onClick = {
                                                when (current) {
                                                    Screen.Updates -> if (!uiState.scanning) onRefresh()
                                                    Screen.Packages -> if (packages != null) onLoadPackages()
                                                    Screen.Settings, Screen.IgnoredApps -> Unit
                                                }
                                            },
                                            expanded = railExpanded,
                                            elevation = FloatingActionButtonDefaults.elevation(
                                                defaultElevation = 0.dp,
                                                pressedElevation = 0.dp,
                                                focusedElevation = 0.dp,
                                                hoveredElevation = 0.dp
                                            ),
                                            modifier = Modifier
                                                .focusRequester(refreshFocus)
                                                .focusProperties {
                                                    down = railItemFocus.first()
                                                    end = when {
                                                        hasContentFocus -> activeContentFocus
                                                        snackbarAction -> snackbarFocus
                                                        else -> FocusRequester.Default
                                                    }
                                                }
                                                .tvFocusScale(focusedScale = TV_BUTTON_FOCUS_SCALE)
                                        )
                                    }
                                }
                            }
                        } else {
                            null
                        },
                        modifier = Modifier
                            .fillMaxHeight()
                            .focusProperties {
                                onEnter = { activeRailFocus.requestFocusSafely() }
                            }
                            .focusGroup()
                    ) {
                        TvDestination.entries.forEach { destination ->
                            val selected = destination == activeDestination
                            WideNavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (destination.screen == current) {
                                        if (hasContentFocus) activeContentFocus.requestFocusSafely()
                                    } else {
                                        onSelectTab(destination.screen)
                                        focusTarget = destination.screen
                                    }
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(destination.iconRes),
                                        contentDescription = null
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(destination.labelRes),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                railExpanded = railExpanded,
                                modifier = Modifier
                                    .focusRequester(railItemFocus[destination.ordinal])
                                    .onFocusChanged { state ->
                                        if (state.hasFocus) {
                                            focusTarget = null
                                            if (destination != activeDestination) {
                                                onSelectTab(destination.screen)
                                            }
                                        }
                                    }
                                    .focusProperties {
                                        if (destination.ordinal == 0 && showRefresh) up = refreshFocus
                                        end = when {
                                            hasContentFocus -> activeContentFocus
                                            snackbarAction -> snackbarFocus
                                            else -> FocusRequester.Default
                                        }
                                        if (destination.ordinal == TvDestination.entries.lastIndex && snackbarAction) {
                                            down = snackbarFocus
                                        }
                                    }
                                    .tvFocusScale(focusedScale = TV_RAIL_ITEM_FOCUS_SCALE)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(if (wide) WideMargin else SmallSpacing))

                    val paneContent: @Composable (Screen) -> Unit = { screen ->
                        when (screen) {
                            Screen.Updates -> {
                                val canScroll by remember(updatesListState) {
                                    derivedStateOf { updatesListState.canScrollForward || updatesListState.canScrollBackward }
                                }
                                UpdatesScreen(
                                    listState = updatesListState,
                                    canScroll = canScroll,
                                    focus = updatesFocus,
                                    exitFocus = refreshFocus,
                                    contentPadding = contentPadding,
                                    emptyMinHeight = 0.dp,
                                    loaded = uiState.loaded,
                                    loading = uiState.scanning && !uiState.loaded,
                                    refreshing = uiState.scanning && uiState.loaded,
                                    notice = notice,
                                    updates = updates,
                                    installs = uiState.installs,
                                    playInstalls = uiState.playInstalls,
                                    onApkMirror = onApkMirror,
                                    onPlay = onPlay,
                                    onPlayAll = onPlayAll,
                                    onCancelPlay = onCancelPlay,
                                    onCancelAllPlay = onCancelAllPlay,
                                    onIgnore = onIgnore,
                                    onRefresh = onRefresh,
                                    television = true,
                                    railFocus = activeRailFocus,
                                    snackbarFocus = snackbarFocus,
                                    snackbarAction = snackbarAction,
                                    focusContent = focusTarget == Screen.Updates,
                                    onFocusConsumed = { if (focusTarget == Screen.Updates) focusTarget = null }
                                )
                            }

                            Screen.Packages -> {
                                val canScroll by remember(packagesListState) {
                                    derivedStateOf { packagesListState.canScrollForward || packagesListState.canScrollBackward }
                                }
                                PackagesScreen(
                                    listState = packagesListState,
                                    canScroll = canScroll,
                                    focus = packagesFocus,
                                    contentPadding = contentPadding,
                                    emptyMinHeight = 0.dp,
                                    allFiles = allFiles,
                                    onAllFiles = onAllFiles,
                                    packages = packages,
                                    storageChanges = storageChanges,
                                    onResume = onPackagesResume,
                                    onRefresh = onLoadPackages,
                                    onSelect = { uri ->
                                        focusTarget = Screen.Updates
                                        onInstallPackage(uri)
                                    },
                                    television = true,
                                    exitFocus = refreshFocus,
                                    railFocus = activeRailFocus,
                                    snackbarFocus = snackbarFocus,
                                    snackbarAction = snackbarAction,
                                    focusContent = focusTarget == Screen.Packages,
                                    onFocusConsumed = { if (focusTarget == Screen.Packages) focusTarget = null }
                                )
                            }

                            Screen.Settings -> {
                                val canScroll by remember(settingsListState) {
                                    derivedStateOf { settingsListState.canScrollForward || settingsListState.canScrollBackward }
                                }
                                SettingsScreen(
                                    listState = settingsListState,
                                    canScroll = canScroll,
                                    focus = settingsFocus,
                                    contentPadding = contentPadding,
                                    themeMode = themeMode,
                                    includeDisabledApps = uiState.includeDisabledApps,
                                    ignoredAppsCount = ignoredApps.size,
                                    onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
                                    onIgnoredApps = {
                                        onOpenIgnoredApps()
                                        focusTarget = Screen.IgnoredApps
                                    },
                                    onTheme = onTheme,
                                    television = true,
                                    railFocus = activeRailFocus,
                                    snackbarFocus = snackbarFocus,
                                    snackbarAction = snackbarAction,
                                    focusContent = focusTarget == Screen.Settings,
                                    onFocusConsumed = { if (focusTarget == Screen.Settings) focusTarget = null }
                                )
                            }

                            Screen.IgnoredApps -> {
                                val canScroll by remember(ignoredListState) {
                                    derivedStateOf { ignoredListState.canScrollForward || ignoredListState.canScrollBackward }
                                }
                                IgnoredAppsScreen(
                                    listState = ignoredListState,
                                    canScroll = canScroll,
                                    focus = ignoredFocus,
                                    exitFocus = ignoredBackFocus,
                                    contentPadding = contentPadding,
                                    emptyMinHeight = 0.dp,
                                    ignoredApps = ignoredApps,
                                    onUnignore = onUnignore,
                                    television = true,
                                    onBack = {
                                        onBack()
                                        focusTarget = backStack.lastOrNull()
                                    },
                                    railFocus = activeRailFocus,
                                    snackbarFocus = snackbarFocus,
                                    snackbarAction = snackbarAction,
                                    focusContent = focusTarget == Screen.IgnoredApps,
                                    onFocusConsumed = { if (focusTarget == Screen.IgnoredApps) focusTarget = null }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        TvPivotScroll {
                            NavDisplay(
                                backStack = backStack,
                                modifier = Modifier.fillMaxSize(),
                                onBack = {
                                    onBack()
                                    focusTarget = backStack.lastOrNull()
                                },
                                transitionSpec = {
                                    if (targetState.key == Screen.IgnoredApps.toString()) {
                                        SharedAxisTransitions.forward(spatial, fade)
                                    } else {
                                        SharedAxisTransitions.railDestination(
                                            fromIndex = tvDestinationIndex(initialState.key),
                                            toIndex = tvDestinationIndex(targetState.key),
                                            spatial = spatial,
                                            fade = fade
                                        )
                                    }
                                },
                                popTransitionSpec = {
                                    if (initialState.key == Screen.IgnoredApps.toString()) {
                                        SharedAxisTransitions.backward(spatial, fade)
                                    } else {
                                        SharedAxisTransitions.railDestination(
                                            fromIndex = tvDestinationIndex(initialState.key),
                                            toIndex = tvDestinationIndex(targetState.key),
                                            spatial = spatial,
                                            fade = fade
                                        )
                                    }
                                },
                                predictivePopTransitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }
                            ) { screen -> NavEntry(screen, contentKey = screen.toString(), content = paneContent) }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .onSizeChanged { snackbarHeight = it.height }
                ) {
                    TvSnackbarHost(
                        hostState = snackbarHostState,
                        actionFocus = snackbarFocus,
                        upFocus = activeUpFocus,
                        leftFocus = activeRailFocus
                    )
                }
            }
        }
    }
}

private fun tvDestinationIndex(sceneKey: Any): Int? =
    TvDestination.entries.indexOfFirst { it.screen.toString() == sceneKey }.takeIf { it >= 0 }

internal fun InstallEvent.text(resources: Resources): String = when (this) {
    is InstallEvent.Installed -> resources.getString(R.string.app_installed, appName)
    is InstallEvent.Finished -> resources.getString(R.string.update_installed, appName)
    is InstallEvent.FinishedFromPlay -> resources.getString(
        R.string.update_installed_play,
        appName,
        displayVersion(versionName, resources.getString(R.string.version_number))
    )
    is InstallEvent.Failed -> failure.text(resources)
}

internal fun InstallEvent.FinishedFromPlay.latestOnPlay(resources: Resources): String =
    resources.getString(R.string.latest_on_play, displayVersion(versionName, resources.getString(R.string.version_number)))

private fun Failure.text(resources: Resources): String = when (this) {
    Failure.Blocked -> resources.getString(R.string.install_failed_blocked)
    Failure.Conflict -> resources.getString(R.string.install_failed_conflict)
    Failure.Incompatible -> resources.getString(R.string.install_failed_incompatible)
    Failure.Invalid -> resources.getString(R.string.install_failed_invalid)
    Failure.Storage -> resources.getString(R.string.install_failed_storage)
    Failure.NotInstalled -> resources.getString(R.string.install_failed)
    Failure.BadFile -> resources.getString(R.string.install_failed_file)
    is Failure.MissingLibrary -> resources.getString(R.string.install_failed_library, library)
    Failure.NotOffered -> resources.getString(R.string.play_not_offered)
    Failure.PlayUnavailable -> resources.getString(R.string.play_unavailable)
    Failure.PlayUnreachable -> resources.getString(R.string.play_unreachable)
    Failure.Unverified -> resources.getString(R.string.play_unverified)
}

internal fun ScanProblem.text(resources: Resources): String = when (this) {
    ScanProblem.Offline -> resources.getString(R.string.check_offline)
    ScanProblem.ApkMirror -> resources.getString(R.string.apkmirror_failed)
    ScanProblem.ApkMirrorPartial -> resources.getString(R.string.apkmirror_partial)
    is ScanProblem.Play -> failure.text(resources)
    is ScanProblem.PlayUnchecked -> resources.getQuantityString(R.plurals.play_unchecked, apps.size, apps.joinToString())
}

internal fun displayVersion(name: String, numberFormat: String): String {
    val version = if (name.length > 1 && name[0].lowercaseChar() == 'v' && name[1].isDigit()) name.substring(1) else name
    return if (version.firstOrNull()?.isDigit() == true) numberFormat.format(version) else version
}

private fun askForNotifications(context: Context, activity: Activity?): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false

private fun openUrl(context: Context, url: String, packageName: String? = null): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(packageName))
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun openCustomTab(context: Context, url: String, themeMode: ThemeMode, toolbarColor: Int): Boolean = try {
    val colorScheme = when (themeMode) {
        ThemeMode.System -> CustomTabsIntent.COLOR_SCHEME_SYSTEM
        ThemeMode.Light -> CustomTabsIntent.COLOR_SCHEME_LIGHT
        ThemeMode.Dark -> CustomTabsIntent.COLOR_SCHEME_DARK
    }
    val colors = CustomTabColorSchemeParams.Builder()
        .setToolbarColor(toolbarColor)
        .build()
    CustomTabsIntent.Builder()
        .setColorScheme(colorScheme)
        .setDefaultColorSchemeParams(colors)
        .setShowTitle(true)
        .build()
        .launchUrl(context, url.toUri())
    true
} catch (_: ActivityNotFoundException) {
    false
}
