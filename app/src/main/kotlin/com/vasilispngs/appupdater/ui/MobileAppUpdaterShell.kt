package com.vasilispngs.appupdater.ui

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.ThemeMode
import com.vasilispngs.appupdater.installer.PackageFile
import com.vasilispngs.appupdater.ui.components.BarAction
import com.vasilispngs.appupdater.ui.components.CompactMargin
import com.vasilispngs.appupdater.ui.components.MaxListWidth
import com.vasilispngs.appupdater.ui.components.SharedAxisTransitions
import com.vasilispngs.appupdater.ui.components.SnackbarMargin
import com.vasilispngs.appupdater.ui.components.WideMargin
import com.vasilispngs.appupdater.ui.components.rememberCollapsibleScrollBehavior
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

@Composable
internal fun MobileAppUpdaterShell(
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
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val navigationBars = WindowInsets.navigationBars
    val navigationBarScrim = navigationBars.getBottom(density) > 0 ||
        navigationBars.getLeft(density, layoutDirection) > 0 ||
        navigationBars.getRight(density, layoutDirection) > 0
    SideEffect(window, navigationBarScrim) { window?.isNavigationBarContrastEnforced = navigationBarScrim }
    val packagesBackFocus = remember { FocusRequester() }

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
                                        .then(
                                            when (screen) {
                                                Screen.IgnoredApps -> Modifier.focusRequester(ignoredBackFocus)
                                                Screen.Packages -> Modifier.focusRequester(packagesBackFocus)
                                                Screen.Updates, Screen.Settings -> Modifier
                                            }
                                        )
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
                        exitFocus = packagesBackFocus,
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
