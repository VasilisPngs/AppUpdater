package com.vasilispngs.appupdater.ui

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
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
import com.vasilispngs.appupdater.ui.components.CompactMargin
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.SharedAxisTransitions
import com.vasilispngs.appupdater.ui.components.SmallSpacing
import com.vasilispngs.appupdater.ui.components.TV_BUTTON_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.TV_RAIL_ITEM_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.TvOverscanHorizontal
import com.vasilispngs.appupdater.ui.components.TvOverscanVertical
import com.vasilispngs.appupdater.ui.components.TvPivotScroll
import com.vasilispngs.appupdater.ui.components.TvSnackbarHost
import com.vasilispngs.appupdater.ui.components.WideMargin
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tvFocusScale
import kotlinx.coroutines.flow.Flow

private val TvBrandIconSize = 20.dp
private val TvRailHeaderStartPadding = 20.dp
private val TvRailExpandedBreakpoint = WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND.dp
private val TvWideBreakpoint = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp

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
internal fun TvAppUpdaterShell(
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
                                                    down = activeRailFocus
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
                                            showRefresh -> refreshFocus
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
                        startFocus = activeRailFocus
                    )
                }
            }
        }
    }
}

private fun tvDestinationIndex(sceneKey: Any): Int? =
    TvDestination.entries.indexOfFirst { it.screen.toString() == sceneKey }.takeIf { it >= 0 }
