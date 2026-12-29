@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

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
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.ScrimDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.isCrossWindowBlurEnabled
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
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
import com.vasilispngs.appupdater.data.appLabel
import com.vasilispngs.appupdater.data.installer.PackageFile
import com.vasilispngs.appupdater.data.installer.allFilesSettings
import com.vasilispngs.appupdater.data.installer.hasSystemFilePicker
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstallEvent
import com.vasilispngs.appupdater.data.model.InstallState
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import com.vasilispngs.appupdater.data.repository.ScanProblem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import kotlin.math.roundToInt
import java.text.NumberFormat

private val ContentMargin = 16.dp
private val CompactMargin = 16.dp
private val WideMargin = 24.dp
private val MaxListWidth = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp
private val SnackbarMargin = 12.dp
internal val SmallSpacing = 8.dp
private val HeaderSpacing = 20.dp
internal val VersionSpacing = 4.dp
private val EmptyPadding = 48.dp
internal val EmptyIconSize = 48.dp
internal val AppIconSize = 40.dp
internal val TvOverscanHorizontal = 48.dp
internal val TvOverscanVertical = 27.dp
internal const val TABULAR_FIGURES = "tnum"
private const val PLAY_STORE_PACKAGE = "com.android.vending"
private const val PLAY_LISTING_URL = "https://play.google.com/store/apps/details?id="
private val DialogBlurRadius = 15.dp
private const val BLURRED_SCRIM_ALPHA = 0.2f
private const val NOTICE_KEY = "notice"
private const val PLAY_ALL_KEY = "play-all"
private const val EMPTY_KEY = "empty"
private const val ALL_FILES_KEY = "all-files"
private const val INSTALL_TYPE = "install"
private const val UPDATE_TYPE = "update"
private const val PACKAGE_TYPE = "package"
private const val IGNORED_TYPE = "ignored"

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

@get:StringRes
internal val ThemeMode.labelRes: Int
    get() = when (this) {
        ThemeMode.System -> R.string.theme_system
        ThemeMode.Light -> R.string.theme_light
        ThemeMode.Dark -> R.string.theme_dark
    }

@Composable
fun AppUpdaterScreen(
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

    AppUpdaterScreen(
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
internal fun AppUpdaterScreen(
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
    val current = backStack.last()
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
    val inputModeManager = LocalInputModeManager.current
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
    val hasUpdatesContent = updates.isNotEmpty() || (uiState.loaded && uiState.problems.isNotEmpty())
    val hasPackagesContent = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())
    val hasIgnoredContent = ignoredApps.isNotEmpty()
    val snackbarAction = snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null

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
        TvAppUpdaterScreen(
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
            uiState = uiState,
            updates = updates,
            ignoredApps = ignoredApps,
            packages = packages,
            allFiles = allFiles,
            onAllFiles = onAllFiles,
            storageChanges = storageChanges,
            themeMode = themeMode,
            snackbarHostState = snackbarHostState,
            snackbarFocus = snackbarFocus,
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
        val windowInfo = currentWindowAdaptiveInfoV2()
        val margin = if (windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)) {
            WideMargin
        } else {
            CompactMargin
        }
        val window = LocalWindow.current
        val navigationBarScrim = WindowInsets.navigationBars.getBottom(LocalDensity.current) > 0
        SideEffect(window, navigationBarScrim) { window?.isNavigationBarContrastEnforced = navigationBarScrim }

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
                                        onClick = { pop(screen) },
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
                                            onClick = pickBundle,
                                            modifier = toUpdates
                                        )
                                        BarAction(
                                            icon = R.drawable.ic_settings,
                                            label = stringResource(R.string.settings),
                                            onClick = openSettings,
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
                        Screen.Updates -> UpdatesView(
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
                        Screen.Settings -> SettingsView(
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
                            onIgnoredApps = openIgnoredApps,
                            onTheme = { themeDialog = true }
                        )
                        Screen.IgnoredApps -> IgnoredAppsView(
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
                        Screen.Packages -> PackagesView(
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
                                pop(Screen.Packages)
                                onInstallPackage(uri)
                            }
                        )
                    }
                }
            }
        }
        val density = LocalDensity.current
        val scrimColor = HorizontalSharedAxisNavigationTransitions.scrimColor
        NavDisplay(
            backStack = backStack,
            modifier = modifier,
            onBack = goBack,
            transitionSpec = { HorizontalSharedAxisNavigationTransitions.forwardTransform() },
            popTransitionSpec = { HorizontalSharedAxisNavigationTransitions.backwardTransform() },
            predictivePopTransformSpec = { backEvent ->
                HorizontalSharedAxisNavigationTransitions.predictiveBackTransform(backEvent, density, scrimColor)
            }
        ) { screen -> NavEntry(screen, content = content) }
    }

    if (themeDialog) {
        if (television) {
            TvThemeDialog(
                current = themeMode,
                onDismiss = { themeDialog = false },
                onSelect = onThemeChange
            )
        } else {
            ThemeDialog(
                current = themeMode,
                onDismiss = { themeDialog = false },
                onSelect = onThemeChange
            )
        }
    }
}

@Composable
private fun UpdatesView(
    listState: LazyListState,
    barState: TopAppBarState,
    nestedScroll: NestedScrollConnection?,
    canScroll: Boolean,
    focus: FocusRequester,
    exitFocus: FocusRequester,
    contentPadding: PaddingValues,
    emptyMinHeight: Dp,
    loaded: Boolean,
    loading: Boolean,
    refreshing: Boolean,
    notice: String?,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    installs: Map<String, InstallState>,
    playInstalls: Map<String, PlayInstall>,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onPlayAll: () -> Unit,
    onCancelPlay: (String) -> Unit,
    onCancelAllPlay: () -> Unit,
    onIgnore: (String, String) -> Unit,
    onRefresh: () -> Unit
) {
    val pullState = rememberPullToRefreshState()
    val motion = MaterialTheme.motionScheme
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = rememberTopReveal(listState, barState)
    val inputModeManager = LocalInputModeManager.current
    val keyboard = inputModeManager.inputMode == InputMode.Keyboard
    val pullEnabled = loaded && !keyboard
    val cards = remember(keyboard) { CardFocus() }
    val playAllFocus = remember { FocusRequester() }
    val playAllState = remember { object { var focused = false } }
    val installList = remember(installs) { installs.entries.toList() }
    val freePlayUpdates = remember(updates) { updates.map { it.second }.filter { it.playUpdate?.paid == false } }
    val idleFreePlay = remember(freePlayUpdates, playInstalls) { freePlayUpdates.filter { it.packageName !in playInstalls } }
    val showPlayAll = freePlayUpdates.size >= 2
    val allActive = idleFreePlay.isEmpty()
    val playAllWasFocused = playAllState.focused
    val showNotice = notice != null && updates.isNotEmpty()
    val headerCount = (if (showNotice) 1 else 0) + installList.size
    val installStart = if (showNotice) 1 else 0
    val playAllColors = MaterialTheme.colorScheme.surfaceContainerHigh.let { container ->
        ListItemDefaults.segmentedColors(containerColor = container, disabledContainerColor = container)
    }

    val previous = cards.keys
    val lost = cards.focused?.takeIf { key -> updates.none { it.first.packageName == key } }

    LaunchedEffect(pullEnabled) {
        if (!pullEnabled && !refreshing && pullState.distanceFraction > 0f) {
            pullState.animateToHidden()
        }
    }

    LaunchedEffect(loaded) {
        if (loaded && inputModeManager.inputMode == InputMode.Keyboard) {
            val target = if (updates.isNotEmpty() || notice != null) focus else exitFocus
            target.requestFocus()
        }
    }

    LaunchedEffect(allActive) {
        if (keyboard && showPlayAll && playAllWasFocused) playAllFocus.requestFocus()
    }

    LaunchedEffect(showPlayAll) {
        if (keyboard && !showPlayAll && playAllWasFocused) {
            val first = updates.firstOrNull()?.first?.packageName?.let(cards.entries::get)
            if (first?.requestFocus() != true) exitFocus.requestFocus()
        }
    }

    LaunchedEffect(cards, updates) {
        if (!keyboard) return@LaunchedEffect
        val keys = updates.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.requestFocus() != true) exitFocus.requestFocus()
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        enabled = pullEnabled,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = refreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding())
            )
        }
    ) {
        LazyColumn(
            state = listState,
            userScrollEnabled = canScroll || pullEnabled,
            modifier = Modifier
                .fillMaxSize()
                .then(if (nestedScroll != null) Modifier.nestedScroll(nestedScroll) else Modifier)
                .focusRequester(focus)
                .focusRestorer(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            if (showNotice) {
                item(key = NOTICE_KEY, contentType = NOTICE_KEY) {
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, headerCount),
                        colors = listItemColors(),
                        modifier = Modifier
                            .then(if (installList.isEmpty()) Modifier.padding(bottom = ContentMargin - ListItemDefaults.SegmentedGap) else Modifier)
                            .animateItem(fade, placement, fade),
                        leadingContent = {
                            Icon(
                                painter = painterResource(R.drawable.ic_warning),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    ) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            itemsIndexed(installList, key = { _, install -> install.key }, contentType = { _, _ -> INSTALL_TYPE }) { index, (_, state) ->
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(installStart + index, headerCount),
                    colors = listItemColors(),
                    modifier = Modifier
                        .then(if (index == installList.lastIndex && (showPlayAll || updates.isNotEmpty())) Modifier.padding(bottom = ContentMargin - ListItemDefaults.SegmentedGap) else Modifier)
                        .animateItem(fade, placement, fade),
                    supportingContent = {
                        LinearWavyProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = SmallSpacing)
                        )
                    }
                ) {
                    Text(text = state.appName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            if (showPlayAll) {
                item(key = PLAY_ALL_KEY, contentType = PLAY_ALL_KEY) {
                    val playAllButtonModifier = reveal.modifier
                        .focusRequester(playAllFocus)
                        .onFocusChanged { playAllState.focused = it.isFocused }
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, 1),
                        colors = playAllColors,
                        modifier = Modifier
                            .padding(bottom = ContentMargin - ListItemDefaults.SegmentedGap)
                            .animateItem(fade, placement, fade),
                        trailingContent = {
                            if (!allActive) {
                                Button(
                                    onClick = onPlayAll,
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = playAllButtonModifier,
                                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight, hasStartIcon = true)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_source_play),
                                        contentDescription = null,
                                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight))
                                    )
                                    Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)))
                                    Text(text = stringResource(R.string.update_all), maxLines = 1)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onCancelAllPlay,
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = playAllButtonModifier,
                                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight, hasStartIcon = true)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = null,
                                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight))
                                    )
                                    Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)))
                                    Text(text = stringResource(R.string.cancel_all), maxLines = 1)
                                }
                            }
                        }
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.play_updates_available, freePlayUpdates.size, freePlayUpdates.size),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (updates.isEmpty() && loaded) {
                item(key = EMPTY_KEY, contentType = EMPTY_KEY) {
                    val emptyModifier = Modifier
                        .then(if (installList.isEmpty()) Modifier.heightIn(min = emptyMinHeight) else Modifier)
                        .animateItem(fade, placement, fade)
                    if (notice == null) {
                        EmptyState(
                            symbol = R.drawable.ic_up_to_date,
                            title = stringResource(R.string.all_up_to_date),
                            modifier = emptyModifier
                        )
                    } else {
                        EmptyState(
                            symbol = R.drawable.ic_warning_large,
                            title = stringResource(R.string.check_failed),
                            message = notice,
                            modifier = emptyModifier
                        ) {
                            Button(
                                onClick = onRefresh,
                                shapes = ButtonDefaults.shapes(),
                                modifier = reveal.modifier
                            ) {
                                Text(text = stringResource(R.string.try_again))
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = updates,
                key = { _, (app, _) -> app.packageName },
                contentType = { _, _ -> UPDATE_TYPE }
            ) { index, (app, update) ->
                UpdateItem(
                    app = app,
                    update = update,
                    shapes = ListItemDefaults.segmentedShapes(index, updates.size),
                    install = playInstalls[app.packageName],
                    cards = cards,
                    context = context,
                    iconSizePx = iconSizePx,
                    motion = motion,
                    onApkMirror = onApkMirror,
                    onPlay = onPlay,
                    onCancelPlay = onCancelPlay,
                    onIgnore = onIgnore,
                    modifier = Modifier
                        .animateItem(fade, placement, fade)
                        .then(if (index == 0 && !showPlayAll) reveal.modifier else Modifier)
                )
            }
        }

        AnimatedVisibility(
            visible = loading,
            enter = fadeIn(motion.defaultEffectsSpec()),
            exit = fadeOut(motion.defaultEffectsSpec()),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(contentPadding)
        ) {
            LoadingIndicator()
        }
    }
}

@Composable
private fun SettingsView(
    listState: LazyListState,
    barState: TopAppBarState,
    nestedScroll: NestedScrollConnection?,
    canScroll: Boolean,
    focus: FocusRequester,
    contentPadding: PaddingValues,
    themeMode: ThemeMode,
    includeDisabledApps: Boolean,
    ignoredAppsCount: Int,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onIgnoredApps: () -> Unit,
    onTheme: () -> Unit
) {
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = rememberTopReveal(listState, barState)
    val inputModeManager = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        if (inputModeManager.inputMode == InputMode.Keyboard) focus.requestFocus()
    }
    LazyColumn(
        state = listState,
        userScrollEnabled = canScroll,
        modifier = Modifier
            .fillMaxSize()
            .then(if (nestedScroll != null) Modifier.nestedScroll(nestedScroll) else Modifier)
            .focusRequester(focus)
            .focusRestorer(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
    ) {
        item(key = "updates") {
            SectionHeader(text = stringResource(R.string.updates), modifier = Modifier.animateItem(fade, placement, fade))
        }

        item(key = "disabled-apps") {
            SegmentedListItem(
                checked = includeDisabledApps,
                onCheckedChange = onIncludeDisabledAppsChange,
                modifier = reveal.modifier
                    .animateItem(fade, placement, fade)
                    .semantics { role = Role.Switch },
                shapes = ListItemDefaults.segmentedShapes(0, 2),
                colors = listItemColors(),
                supportingContent = { Text(text = stringResource(R.string.disabled_apps_description)) },
                trailingContent = {
                    Switch(
                        checked = includeDisabledApps,
                        onCheckedChange = null,
                        thumbContent = { SwitchThumb(checked = includeDisabledApps) }
                    )
                }
            ) {
                Text(text = stringResource(R.string.disabled_apps))
            }
        }

        item(key = "ignored-apps") {
            SegmentedListItem(
                onClick = onIgnoredApps,
                shapes = ListItemDefaults.segmentedShapes(1, 2),
                colors = listItemColors(),
                modifier = Modifier.animateItem(fade, placement, fade),
                supportingContent = {
                    Text(
                        text = if (ignoredAppsCount == 0) {
                            stringResource(R.string.ignored_apps_none)
                        } else {
                            pluralStringResource(R.plurals.ignored_apps_count, ignoredAppsCount, ignoredAppsCount)
                        }
                    )
                }
            ) {
                Text(text = stringResource(R.string.ignored_apps))
            }
        }

        item(key = "appearance") {
            SectionHeader(text = stringResource(R.string.appearance), modifier = Modifier.animateItem(fade, placement, fade))
        }

        item(key = "theme") {
            SegmentedListItem(
                onClick = onTheme,
                shapes = ListItemDefaults.segmentedShapes(0, 1),
                colors = listItemColors(),
                modifier = Modifier.animateItem(fade, placement, fade),
                supportingContent = { Text(text = stringResource(themeMode.labelRes)) }
            ) {
                Text(text = stringResource(R.string.theme))
            }
        }
    }
}

@Composable
private fun IgnoredAppsView(
    listState: LazyListState,
    barState: TopAppBarState,
    nestedScroll: NestedScrollConnection?,
    canScroll: Boolean,
    focus: FocusRequester,
    exitFocus: FocusRequester,
    contentPadding: PaddingValues,
    emptyMinHeight: Dp,
    ignoredApps: List<InstalledApp>,
    onUnignore: (String) -> Unit
) {
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = rememberTopReveal(listState, barState)
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val cards = remember(keyboard) { CardFocus() }

    val labeled by produceState(
        initialValue = ignoredApps.map { it to it.packageName },
        ignoredApps,
        context
    ) {
        value = withContext(Dispatchers.IO) {
            ignoredApps.map { it to context.packageManager.appLabel(it.packageName) }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.second })
        }
    }

    val previous = cards.keys
    val lost = cards.focused?.takeIf { key -> labeled.none { it.first.packageName == key } }

    LaunchedEffect(cards, labeled) {
        if (!keyboard) return@LaunchedEffect
        val keys = labeled.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.requestFocus() != true) exitFocus.requestFocus()
    }

    LaunchedEffect(labeled.isNotEmpty()) {
        if (keyboard && labeled.isNotEmpty()) focus.requestFocus()
    }

    LazyColumn(
        state = listState,
        userScrollEnabled = canScroll,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        modifier = Modifier
            .fillMaxSize()
            .then(if (nestedScroll != null) Modifier.nestedScroll(nestedScroll) else Modifier)
            .focusRequester(focus)
            .focusRestorer()
    ) {
        if (labeled.isEmpty()) {
            item(key = EMPTY_KEY, contentType = EMPTY_KEY) {
                EmptyState(
                    symbol = R.drawable.ic_visibility_off_large,
                    title = stringResource(R.string.no_ignored_apps),
                    modifier = Modifier
                        .heightIn(min = emptyMinHeight)
                        .animateItem(fade, placement, fade)
                )
            }
        } else {
            itemsIndexed(
                items = labeled,
                key = { _, (app, _) -> app.packageName },
                contentType = { _, _ -> IGNORED_TYPE }
            ) { index, (app, label) ->
                val packageName = app.packageName
                val actionFocus = remember { FocusRequester() }
                DisposableEffect(cards, packageName) {
                    cards.entries[packageName] = actionFocus
                    onDispose { cards.entries.remove(packageName) }
                }
                val iconBitmap by produceState(AppIconCache.peek(packageName, iconSizePx), packageName, iconSizePx) {
                    val cached = AppIconCache.peek(packageName, iconSizePx)
                    value = cached ?: withContext(Dispatchers.IO) {
                        AppIconCache.load(context, packageName, iconSizePx)
                    }
                }
                SegmentedListItem(
                    shapes = ListItemDefaults.segmentedShapes(index, labeled.size),
                    colors = listItemColors(),
                    modifier = Modifier
                        .then(if (index == 0) reveal.modifier else Modifier)
                        .onFocusChanged {
                            if (it.hasFocus) {
                                cards.focused = packageName
                            } else if (cards.focused == packageName) {
                                cards.focused = null
                            }
                        }
                        .animateItem(fade, placement, fade),
                    leadingContent = {
                        Box(modifier = Modifier.size(AppIconSize), contentAlignment = Alignment.Center) {
                            CapturedAnimatedVisibility(
                                visible = iconBitmap != null,
                                enter = fadeIn(fade),
                                exit = fadeOut(fade)
                            ) {
                                iconBitmap?.let { bitmap ->
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = null,
                                        modifier = Modifier.size(AppIconSize),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                    },
                    trailingContent = {
                        BarAction(
                            icon = R.drawable.ic_close,
                            label = stringResource(R.string.unignore_app, label),
                            onClick = { onUnignore(packageName) },
                            modifier = Modifier.focusRequester(actionFocus),
                            tooltipPosition = TooltipAnchorPosition.Above
                        )
                    }
                ) {
                    Text(text = label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PackagesView(
    listState: LazyListState,
    barState: TopAppBarState,
    nestedScroll: NestedScrollConnection?,
    canScroll: Boolean,
    focus: FocusRequester,
    contentPadding: PaddingValues,
    emptyMinHeight: Dp,
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    packages: List<PackageFile>?,
    storageChanges: Flow<Unit>,
    onResume: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (Uri) -> Unit
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onResume() }
    LaunchedEffect(allFiles) {
        if (allFiles) {
            storageChanges.collect { onRefresh() }
        }
    }
    val context = LocalContext.current
    val inputModeManager = LocalInputModeManager.current
    val reveal = rememberTopReveal(listState, barState)
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val loading = allFiles && packages == null

    LaunchedEffect(allFiles, packages) {
        if (inputModeManager.inputMode == InputMode.Keyboard && ((!allFiles && onAllFiles != null) || !packages.isNullOrEmpty())) {
            focus.requestFocus()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            userScrollEnabled = canScroll,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier
                .fillMaxSize()
                .then(if (nestedScroll != null) Modifier.nestedScroll(nestedScroll) else Modifier)
                .focusRequester(focus)
                .focusRestorer()
        ) {
            if (!allFiles) {
                item(key = ALL_FILES_KEY, contentType = ALL_FILES_KEY) {
                    AllFilesItem(
                        onClick = onAllFiles,
                        modifier = (if (onAllFiles != null) reveal.modifier else Modifier)
                            .animateItem(fade, placement, fade)
                    )
                }
            } else if (packages != null && packages.isEmpty()) {
                item(key = EMPTY_KEY, contentType = EMPTY_KEY) {
                    EmptyState(
                        symbol = R.drawable.ic_apk_install_large,
                        title = stringResource(R.string.no_packages),
                        message = stringResource(R.string.no_packages_note),
                        modifier = Modifier
                            .heightIn(min = emptyMinHeight)
                            .animateItem(fade, placement, fade)
                    )
                }
            } else if (!packages.isNullOrEmpty()) {
                itemsIndexed(packages, key = { _, file -> file.uri.toString() }, contentType = { _, _ -> PACKAGE_TYPE }) { index, file ->
                    val size = remember(context, file.size) { Formatter.formatShortFileSize(context, file.size) }
                    SegmentedListItem(
                        onClick = { onSelect(file.uri) },
                        shapes = ListItemDefaults.segmentedShapes(index, packages.size),
                        colors = listItemColors(),
                        modifier = (if (index == 0) reveal.modifier else Modifier)
                            .animateItem(fade, placement, fade),
                        leadingContent = {
                            Icon(painter = painterResource(R.drawable.ic_apk_install), contentDescription = null)
                        },
                        supportingContent = {
                            Text(text = stringResource(R.string.package_meta, file.location, size))
                        }
                    ) {
                        Text(text = file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = loading,
            enter = fadeIn(fade),
            exit = fadeOut(fade),
            modifier = Modifier
                .align(Alignment.Center)
                .padding(contentPadding)
        ) {
            LoadingIndicator()
        }
    }
}

@Composable
private fun AllFilesItem(onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val shapes = ListItemDefaults.segmentedShapes(0, 1)
    val leading = @Composable {
        Icon(painter = painterResource(R.drawable.ic_warning), contentDescription = null, tint = MaterialTheme.colorScheme.error)
    }
    val supporting = @Composable {
        Text(
            text = if (onClick != null) {
                stringResource(R.string.all_files_access_description)
            } else {
                stringResource(
                    R.string.all_files_access_description_adb,
                    stringResource(R.string.all_files_access_command, LocalContext.current.packageName)
                )
            }
        )
    }
    val headline = @Composable { Text(text = stringResource(R.string.all_files_access)) }
    if (onClick != null) {
        SegmentedListItem(
            onClick = onClick,
            shapes = shapes,
            colors = listItemColors(),
            modifier = modifier,
            leadingContent = leading,
            supportingContent = supporting,
            content = headline
        )
    } else {
        SegmentedListItem(
            shapes = shapes,
            colors = listItemColors(),
            modifier = modifier,
            leadingContent = leading,
            supportingContent = supporting,
            content = headline
        )
    }
}

@Composable
internal fun isTelevision(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
}

@Composable
private fun BarAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tooltip: String = label,
    tooltipPosition: TooltipAnchorPosition = TooltipAnchorPosition.Below
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(tooltipPosition),
        tooltip = { PlainTooltip { Text(text = tooltip) } },
        state = rememberTooltipState()
    ) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) {
            Icon(painter = painterResource(icon), contentDescription = label)
        }
    }
}

@Composable
private fun listItemColors() = MaterialTheme.colorScheme.surfaceContainer.let { container ->
    ListItemDefaults.segmentedColors(containerColor = container, disabledContainerColor = container)
}

@Composable
private fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = ContentMargin, top = HeaderSpacing, end = ContentMargin, bottom = SmallSpacing)
            .semantics { heading() }
    )
}

@Composable
private fun UpdateItem(
    app: InstalledApp,
    update: AppUpdateInfo,
    shapes: ListItemShapes,
    install: PlayInstall?,
    cards: CardFocus,
    context: Context,
    iconSizePx: Int,
    motion: MotionScheme,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onCancelPlay: (String) -> Unit,
    onIgnore: (String, String) -> Unit,
    modifier: Modifier
) {
    val packageName = app.packageName
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val playFocus = remember { FocusRequester() }
    val apkMirrorFocus = remember { FocusRequester() }
    val entry = when {
        update.playUpdate != null -> playFocus
        update.apkMirrorUrl != null -> apkMirrorFocus
        else -> null
    }
    val active = install != null
    val wasFocused = cards.focused == packageName
    LaunchedEffect(active) {
        if (keyboard && wasFocused && (active || update.playUpdate != null)) playFocus.requestFocus()
    }
    val cardModifier = remember(cards, packageName) {
        Modifier.onFocusChanged {
            if (it.hasFocus) {
                cards.focused = packageName
            } else if (cards.focused == packageName) {
                cards.focused = null
            }
        }
    }
    DisposableEffect(cards, packageName, entry) {
        if (entry != null) cards.entries[packageName] = entry
        onDispose { cards.entries.remove(packageName) }
    }
    val iconBitmap by produceState(AppIconCache.peek(app.packageName, iconSizePx), app.packageName, iconSizePx) {
        val cached = AppIconCache.peek(app.packageName, iconSizePx)
        value = cached ?: withContext(Dispatchers.IO) {
            AppIconCache.load(context, app.packageName, iconSizePx)
        }
    }

    SegmentedListItem(
        shapes = shapes,
        colors = listItemColors(),
        modifier = modifier.then(cardModifier),
        leadingContent = {
            Box(modifier = Modifier.size(AppIconSize), contentAlignment = Alignment.Center) {
                CapturedAnimatedVisibility(
                    visible = iconBitmap != null,
                    enter = fadeIn(motion.defaultEffectsSpec()),
                    exit = fadeOut(motion.defaultEffectsSpec())
                ) {
                    iconBitmap?.let { bitmap ->
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            modifier = Modifier.size(AppIconSize),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        },
        supportingContent = {
            val bothSources = update.playUpdate != null && update.apkMirrorUrl != null
            Column(
                modifier = Modifier.padding(top = SmallSpacing),
                verticalArrangement = Arrangement.spacedBy(SmallSpacing)
            ) {
                CapturedAnimatedVisibility(
                    visible = install != null,
                    enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.fastSpatialSpec()),
                    exit = fadeOut(motion.defaultEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec())
                ) {
                    val progress = install?.progress
                    val animatedProgress by animateFloatAsState(
                        targetValue = progress ?: 0f,
                        animationSpec = WavyProgressIndicatorDefaults.ProgressAnimationSpec,
                        label = "progress"
                    )
                    LinearWavyProgressIndicator(
                        progress = { if (progress == null) Float.NaN else animatedProgress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                val playInteraction = remember { MutableInteractionSource() }
                val apkMirrorInteraction = remember { MutableInteractionSource() }
                val percent = remember { NumberFormat.getPercentInstance() }
                val cancelLabel = install?.progress?.let {
                    stringResource(R.string.cancel_progress, percent.format(it))
                } ?: stringResource(R.string.cancel)
                val playText = stringResource(if (bothSources) R.string.source_play else R.string.update)
                val playSource = if (bothSources) {
                    update.appName
                } else {
                    stringResource(R.string.update_app_source, update.appName, stringResource(R.string.source_play))
                }
                val apkMirrorText = stringResource(if (bothSources) R.string.source_apkmirror else R.string.update)
                val apkMirrorSource = if (bothSources) {
                    update.appName
                } else {
                    stringResource(R.string.update_app_source, update.appName, stringResource(R.string.source_apkmirror))
                }
                ButtonGroup(
                    overflowIndicator = { menuState ->
                        ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (install != null) {
                        customItem(
                            buttonGroupContent = {
                                OutlinedButton(
                                    onClick = { onCancelPlay(packageName) },
                                    shapes = ButtonDefaults.shapes(),
                                    interactionSource = playInteraction,
                                    modifier = Modifier
                                        .focusRequester(playFocus)
                                        .animateWidth(playInteraction),
                                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight, hasStartIcon = true)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = update.appName,
                                        modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight))
                                    )
                                    Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)))
                                    Text(
                                        text = cancelLabel,
                                        style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR_FIGURES),
                                        maxLines = 1
                                    )
                                }
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    leadingIcon = { Icon(painter = painterResource(R.drawable.ic_close), contentDescription = null) },
                                    text = { Text(text = cancelLabel) },
                                    onClick = {
                                        state.dismiss()
                                        onCancelPlay(packageName)
                                    }
                                )
                            }
                        )
                    } else if (update.playUpdate != null) {
                        customItem(
                            buttonGroupContent = {
                                SourceButton(
                                    text = playText,
                                    icon = R.drawable.ic_source_play,
                                    source = playSource,
                                    onClick = { onPlay(update) },
                                    interactionSource = playInteraction,
                                    modifier = Modifier
                                        .focusRequester(playFocus)
                                        .animateWidth(playInteraction)
                                )
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    leadingIcon = { Icon(painter = painterResource(R.drawable.ic_source_play), contentDescription = null) },
                                    text = { Text(text = playText) },
                                    onClick = {
                                        state.dismiss()
                                        onPlay(update)
                                    }
                                )
                            }
                        )
                    }
                    update.apkMirrorUrl?.let { url ->
                        customItem(
                            buttonGroupContent = {
                                SourceButton(
                                    text = apkMirrorText,
                                    icon = R.drawable.ic_source_apkmirror,
                                    source = apkMirrorSource,
                                    enabled = install == null,
                                    onClick = { onApkMirror(url) },
                                    interactionSource = apkMirrorInteraction,
                                    modifier = Modifier
                                        .focusRequester(apkMirrorFocus)
                                        .animateWidth(apkMirrorInteraction)
                                )
                            },
                            menuContent = { state ->
                                DropdownMenuItem(
                                    leadingIcon = { Icon(painter = painterResource(R.drawable.ic_source_apkmirror), contentDescription = null) },
                                    text = { Text(text = apkMirrorText) },
                                    enabled = install == null,
                                    onClick = {
                                        state.dismiss()
                                        onApkMirror(url)
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(VersionSpacing)
            ) {
                Text(
                    text = update.appName,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                CompositionLocalProvider(
                    LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant,
                    LocalTextStyle provides MaterialTheme.typography.bodyMedium
                ) {
                    val versionFormat = stringResource(R.string.version_number)
                    Text(
                        text = if (app.versionName.isEmpty()) {
                            stringResource(R.string.version_current_code, app.versionCode)
                        } else {
                            stringResource(
                                R.string.version_current,
                                displayVersion(app.versionName, versionFormat),
                                app.versionCode
                            )
                        }
                    )
                    val playUpdate = update.playUpdate
                    if (playUpdate != null && update.apkMirrorUrl != null) {
                        Text(
                            text = stringResource(
                                R.string.version_source,
                                stringResource(R.string.source_play),
                                displayVersion(playUpdate.name, versionFormat),
                                playUpdate.code
                            )
                        )
                        Text(
                            text = stringResource(
                                R.string.version_source,
                                stringResource(R.string.source_apkmirror),
                                displayVersion(update.newVersionName, versionFormat),
                                update.newVersionCode
                            )
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.version_latest,
                                displayVersion(update.newVersionName, versionFormat),
                                update.newVersionCode
                            )
                        )
                    }
                }
            }
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
                BarAction(
                    icon = R.drawable.ic_visibility_off,
                    label = stringResource(R.string.ignore_app, update.appName),
                    tooltip = stringResource(R.string.ignore),
                    tooltipPosition = TooltipAnchorPosition.Above,
                    enabled = install == null,
                    onClick = { onIgnore(packageName, update.appName) }
                )
            }
        }
    }
}

@Composable
private fun SourceButton(
    text: String,
    @DrawableRes icon: Int,
    source: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        interactionSource = interactionSource,
        contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MinHeight, hasStartIcon = true)
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = source,
            modifier = Modifier.size(ButtonDefaults.iconSizeFor(ButtonDefaults.MinHeight))
        )
        Spacer(modifier = Modifier.width(ButtonDefaults.iconSpacingFor(ButtonDefaults.MinHeight)))
        Text(text = text, maxLines = 1)
    }
}

@Composable
private fun EmptyState(
    @DrawableRes symbol: Int,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ContentMargin, vertical = EmptyPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SmallSpacing, Alignment.CenterVertically)
    ) {
        Icon(
            painter = painterResource(symbol),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(EmptyIconSize)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (message != null) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (action != null) Box(modifier = Modifier.padding(top = SmallSpacing)) { action() }
    }
}

@Composable
private fun SwitchThumb(checked: Boolean) {
    Icon(
        painter = painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close),
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize)
    )
}

@Composable
private fun ThemeDialog(
    current: ThemeMode,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit
) {
    val parentInput = LocalInputModeManager.current
    val focus = remember { FocusRequester() }
    val scrollState = rememberScrollState()
    val colors = ListItemDefaults.colors(
        containerColor = Color.Transparent,
        selectedContainerColor = Color.Transparent,
        selectedContentColor = MaterialTheme.colorScheme.onSurface,
        selectedLeadingContentColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
    val rowPadding = PaddingValues(
        top = ListItemDefaults.ContentPadding.calculateTopPadding(),
        bottom = ListItemDefaults.ContentPadding.calculateBottomPadding()
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val dialogInput = LocalInputModeManager.current
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) {
                Text(text = stringResource(R.string.ok))
            }
            LaunchedEffect(Unit) {
                if (parentInput.inputMode == InputMode.Keyboard || dialogInput.inputMode == InputMode.Keyboard) {
                    focus.requestFocus()
                }
            }
        },
        title = { Text(text = stringResource(R.string.theme)) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(scrollState, enabled = scrollState.canScrollForward || scrollState.canScrollBackward)
                    .selectableGroup()
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == current
                    ListItem(
                        selected = selected,
                        onClick = { onSelect(mode) },
                        colors = colors,
                        contentPadding = rowPadding,
                        modifier = if (selected) Modifier.focusRequester(focus) else Modifier,
                        leadingContent = { RadioButton(selected = selected, onClick = null) }
                    ) {
                        Text(text = stringResource(mode.labelRes))
                    }
                }
            }
        },
        properties = dialogProperties()
    )
}

@Composable
internal fun dialogProperties() = DialogProperties(
    blurBehindRadius = DialogBlurRadius,
    scrimAlpha = if (LocalWindowInfo.current.isCrossWindowBlurEnabled) BLURRED_SCRIM_ALPHA else ScrimDefaults.color.alpha
)

@Composable
private fun rememberCollapsibleScrollBehavior(
    listState: LazyListState,
    barState: TopAppBarState
): Pair<TopAppBarScrollBehavior?, Boolean> {
    val canScrollState = remember(listState, barState) {
        derivedStateOf {
            listState.canScrollForward || listState.canScrollBackward || barState.heightOffset < 0f
        }
    }
    LaunchedEffect(listState, barState) {
        snapshotFlow {
            if (barState.heightOffset >= 0f || listState.isScrollInProgress ||
                listState.canScrollForward || listState.canScrollBackward
            ) {
                false
            } else {
                val info = listState.layoutInfo
                val visible = info.visibleItemsInfo
                val expandedViewport = info.viewportSize.height - info.beforeContentPadding - info.afterContentPadding + barState.heightOffset
                val contentHeight = if (visible.isEmpty()) 0 else (visible.last().offset + visible.last().size) - visible.first().offset
                visible.size == info.totalItemsCount && contentHeight <= expandedViewport
            }
        }.collect { fitsExpanded ->
            if (fitsExpanded) {
                barState.heightOffset = 0f
                barState.contentOffset = 0f
            }
        }
    }
    val canScrollLambda = remember(canScrollState) { { canScrollState.value } }
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        state = barState,
        canScroll = canScrollLambda
    )
    val canScroll = canScrollState.value
    return behavior.takeIf { canScroll } to canScroll
}

private class TopReveal(scope: CoroutineScope, listState: LazyListState, barState: TopAppBarState) {
    val modifier = Modifier.onFocusEvent { state ->
        if (state.hasFocus) scope.reveal(listState, barState)
    }
}

@Composable
private fun rememberTopReveal(listState: LazyListState, barState: TopAppBarState): TopReveal {
    val scope = rememberCoroutineScope()
    return remember(listState, barState, scope) { TopReveal(scope, listState, barState) }
}

private fun CoroutineScope.reveal(listState: LazyListState, barState: TopAppBarState) {
    if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 && barState.heightOffset == 0f) return
    launch {
        listState.animateScrollToItem(0)
        barState.heightOffset = 0f
        barState.contentOffset = 0f
    }
}

internal class CardFocus {
    var focused: String? = null
    var keys: List<String> = emptyList()
    val entries = HashMap<String, FocusRequester>()
}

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
