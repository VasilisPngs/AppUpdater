@file:OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3ExpressiveApi::class)

package com.vasilispngs.appupdater.ui

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonColors
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemColors
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.LocalTextStyle
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.RadioButton
import androidx.tv.material3.RadioButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchColors
import androidx.tv.material3.SwitchDefaults
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.TabRowDefaults
import androidx.tv.material3.Text
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.appLabel
import com.vasilispngs.appupdater.data.installer.PackageFile
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.InstallState
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.NumberFormat

private val TvSidebarWidth = 220.dp
private val TvSidebarHorizontalPadding = 6.dp
private val TvPaneGap = 32.dp
private val TvListHorizontalPadding = 16.dp
private val TvItemSpacing = 12.dp
private val TvSectionSpacing = 20.dp
private val TvMaxPaneWidth = 640.dp
private val TvBrandIconSize = 20.dp
private val TvMinTouchTarget = 48.dp
private val TvRefreshIndicatorSize = 24.dp
private val TvDialogMinWidth = 320.dp
private val TvDialogMaxWidth = 440.dp
private val TvDialogPadding = 24.dp
private val TvCardScale = ListItemDefaults.scale(focusedScale = 1.025f)
private val TvButtonScale = ButtonDefaults.scale(focusedScale = 1.05f)
private val TvOutlinedButtonScale = OutlinedButtonDefaults.scale(focusedScale = 1.05f)
private val TvIconButtonScale = IconButtonDefaults.scale(focusedScale = 1.05f)

private enum class TvTopTab(@StringRes val labelRes: Int, val screen: Screen) {
    Updates(R.string.updates, Screen.Updates),
    Packages(R.string.install_bundle, Screen.Packages),
    Settings(R.string.settings, Screen.Settings)
}

@Composable
internal fun TvAppUpdaterScreen(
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
    uiState: AppUpdaterUiState,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    ignoredApps: List<InstalledApp>,
    packages: List<PackageFile>?,
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    storageChanges: Flow<Unit>,
    themeMode: ThemeMode,
    snackbarHostState: SnackbarHostState,
    snackbarFocus: FocusRequester,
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
    val activeTab = when (current) {
        Screen.Updates -> TvTopTab.Updates
        Screen.Packages -> TvTopTab.Packages
        Screen.Settings, Screen.IgnoredApps -> TvTopTab.Settings
    }
    val resources = LocalResources.current
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val spatial = motion.defaultSpatialSpec<IntOffset>()
    val density = LocalDensity.current
    val updatesRefreshFocus = remember { FocusRequester() }
    val packagesRefreshFocus = remember { FocusRequester() }
    val tabFocus = remember { List(TvTopTab.entries.size) { FocusRequester() } }
    var focusTarget by remember { mutableStateOf<Screen?>(Screen.Updates) }
    var snackbarHeight by remember { mutableIntStateOf(0) }
    val notice = uiState.problems.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text(resources) }
    val snackbarAction = snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null
    val hasUpdatesList = updates.isNotEmpty() || (uiState.loaded && notice != null)
    val hasPackagesList = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())
    val activeUpFocus = when (current) {
        Screen.Updates -> if (hasUpdatesList) updatesFocus else updatesRefreshFocus
        Screen.Packages -> when {
            hasPackagesList -> packagesFocus
            allFiles -> packagesRefreshFocus
            else -> tabFocus[TvTopTab.Packages.ordinal]
        }
        Screen.Settings -> settingsFocus
        Screen.IgnoredApps -> if (ignoredApps.isNotEmpty()) ignoredFocus else ignoredBackFocus
    }
    val topBarDownFocus = snackbarFocus.takeIf {
        current is Screen.Packages && !allFiles && onAllFiles == null && snackbarAction
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = RectangleShape,
        colors = SurfaceDefaults.colors(
            containerColor = TvMaterialTheme.colorScheme.surface,
            contentColor = TvMaterialTheme.colorScheme.onSurface
        )
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val wide = maxWidth >= 600.dp
            val horizontalOverscan = if (wide) TvOverscanHorizontal else TvListHorizontalPadding
            val sidebarWidth = if (wide) TvSidebarWidth else (maxWidth * 0.34f).coerceAtMost(TvSidebarWidth)
            val paneGap = if (wide) TvPaneGap else TvItemSpacing
            val bottomPadding = TvListHorizontalPadding + with(density) { snackbarHeight.toDp() }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalOverscan, vertical = TvOverscanVertical)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (current !is Screen.IgnoredApps) {
                        TvTopBar(
                            activeTab = activeTab,
                            tabFocus = tabFocus,
                            downFocus = topBarDownFocus,
                            showBrand = wide,
                            onFocusTab = { tab ->
                                if (tab != activeTab) {
                                    focusTarget = null
                                    onSelectTab(tab.screen)
                                }
                            },
                            onClickTab = { tab ->
                                onSelectTab(tab.screen)
                                focusTarget = tab.screen
                            }
                        )

                        Spacer(modifier = Modifier.height(TvSectionSpacing))
                    }

                    val paneContent: @Composable (Screen) -> Unit = { screen ->
                        when (screen) {
                            Screen.Updates -> TvUpdatesPane(
                                listState = updatesListState,
                                focus = updatesFocus,
                                refreshFocus = updatesRefreshFocus,
                                snackbarFocus = snackbarFocus,
                                snackbarAction = snackbarAction,
                                focusContent = focusTarget == Screen.Updates,
                                onFocusConsumed = { if (focusTarget == Screen.Updates) focusTarget = null },
                                wide = wide,
                                sidebarWidth = sidebarWidth,
                                paneGap = paneGap,
                                bottomPadding = bottomPadding,
                                loaded = uiState.loaded,
                                loading = uiState.scanning && !uiState.loaded,
                                refreshing = uiState.scanning && uiState.loaded,
                                notice = notice,
                                updates = updates,
                                installs = uiState.installs,
                                playInstalls = uiState.playInstalls,
                                onRefresh = onRefresh,
                                onApkMirror = onApkMirror,
                                onPlay = onPlay,
                                onPlayAll = onPlayAll,
                                onCancelPlay = onCancelPlay,
                                onCancelAllPlay = onCancelAllPlay,
                                onIgnore = onIgnore
                            )

                            Screen.Packages -> TvPackagesPane(
                                listState = packagesListState,
                                focus = packagesFocus,
                                refreshFocus = packagesRefreshFocus,
                                snackbarFocus = snackbarFocus,
                                snackbarAction = snackbarAction,
                                focusContent = focusTarget == Screen.Packages,
                                onFocusConsumed = { if (focusTarget == Screen.Packages) focusTarget = null },
                                sidebarWidth = sidebarWidth,
                                paneGap = paneGap,
                                bottomPadding = bottomPadding,
                                allFiles = allFiles,
                                onAllFiles = onAllFiles,
                                packages = packages,
                                storageChanges = storageChanges,
                                onResume = onPackagesResume,
                                onRefresh = onLoadPackages,
                                onSelect = { uri ->
                                    focusTarget = Screen.Updates
                                    onInstallPackage(uri)
                                }
                            )

                            Screen.Settings -> TvSettingsPane(
                                listState = settingsListState,
                                focus = settingsFocus,
                                snackbarFocus = snackbarFocus,
                                snackbarAction = snackbarAction,
                                focusContent = focusTarget == Screen.Settings,
                                onFocusConsumed = { if (focusTarget == Screen.Settings) focusTarget = null },
                                bottomPadding = bottomPadding,
                                themeMode = themeMode,
                                includeDisabledApps = uiState.includeDisabledApps,
                                ignoredAppsCount = ignoredApps.size,
                                onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
                                onIgnoredApps = {
                                    onOpenIgnoredApps()
                                    focusTarget = Screen.IgnoredApps
                                },
                                onTheme = onTheme
                            )

                            Screen.IgnoredApps -> TvIgnoredAppsPane(
                                listState = ignoredListState,
                                focus = ignoredFocus,
                                backFocus = ignoredBackFocus,
                                snackbarFocus = snackbarFocus,
                                snackbarAction = snackbarAction,
                                focusContent = focusTarget == Screen.IgnoredApps,
                                onFocusConsumed = { if (focusTarget == Screen.IgnoredApps) focusTarget = null },
                                showBrand = wide,
                                bottomPadding = bottomPadding,
                                ignoredApps = ignoredApps,
                                onBack = {
                                    onBack()
                                    focusTarget = backStack.lastOrNull()
                                },
                                onUnignore = onUnignore
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        TvPivotScroll {
                            NavDisplay(
                                backStack = backStack,
                                modifier = Modifier.fillMaxSize(),
                                onBack = {
                                    onBack()
                                    focusTarget = backStack.lastOrNull()
                                },
                                transitionSpec = { tvTabTransition(initialState.key, targetState.key, spatial, fade) },
                                popTransitionSpec = { tvTabTransition(initialState.key, targetState.key, spatial, fade) },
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
                        upFocus = activeUpFocus
                    )
                }
            }
        }
    }
}

private fun tvTabIndex(sceneKey: Any): Int? =
    TvTopTab.entries.indexOfFirst { it.screen.toString() == sceneKey }.takeIf { it >= 0 }

private fun tvTabTransition(
    fromKey: Any,
    toKey: Any,
    spatial: FiniteAnimationSpec<IntOffset>,
    fade: FiniteAnimationSpec<Float>
): ContentTransform {
    val from = tvTabIndex(fromKey)
    val to = tvTabIndex(toKey)
    if (from != null && to != null && from != to) {
        val direction = if (to > from) 1 else -1
        return (slideInHorizontally(spatial) { it / 12 * direction } + fadeIn(fade)) togetherWith
            (slideOutHorizontally(spatial) { -it / 12 * direction } + fadeOut(fade))
    }
    return fadeIn(fade) togetherWith fadeOut(fade)
}

@Composable
private fun TvPivotScroll(
    parentFraction: Float = 0.35f,
    childFraction: Float = 0.5f,
    content: @Composable () -> Unit
) {
    val spec = remember(parentFraction, childFraction) {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                val initialTarget = (parentFraction * containerSize - childFraction * size).coerceAtLeast(0f)
                val target = if (size <= containerSize && (containerSize - initialTarget) < size) {
                    containerSize - size
                } else {
                    initialTarget
                }
                return offset - target
            }
        }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

@Composable
private fun TvTopBar(
    activeTab: TvTopTab,
    tabFocus: List<FocusRequester>,
    downFocus: FocusRequester?,
    showBrand: Boolean,
    onFocusTab: (TvTopTab) -> Unit,
    onClickTab: (TvTopTab) -> Unit
) {
    val tabColors = TabDefaults.pillIndicatorTabColors(
        contentColor = TvMaterialTheme.colorScheme.onSurfaceVariant,
        inactiveContentColor = TvMaterialTheme.colorScheme.onSurfaceVariant,
        selectedContentColor = TvMaterialTheme.colorScheme.onSecondaryContainer,
        focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
        focusedSelectedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TabRow(
            selectedTabIndex = activeTab.ordinal,
            modifier = Modifier
                .focusProperties {
                    onEnter = { tabFocus[activeTab.ordinal].requestFocusSafely() }
                }
                .focusGroup(),
            indicator = { tabPositions, doesTabRowHaveFocus ->
                TabRowDefaults.PillIndicator(
                    currentTabPosition = tabPositions[activeTab.ordinal],
                    doesTabRowHaveFocus = doesTabRowHaveFocus,
                    activeColor = TvMaterialTheme.colorScheme.inverseSurface,
                    inactiveColor = TvMaterialTheme.colorScheme.secondaryContainer
                )
            }
        ) {
            TvTopTab.entries.forEach { tab ->
                Tab(
                    selected = tab == activeTab,
                    onFocus = { onFocusTab(tab) },
                    onClick = { onClickTab(tab) },
                    colors = tabColors,
                    modifier = Modifier
                        .heightIn(min = TvMinTouchTarget)
                        .focusRequester(tabFocus[tab.ordinal])
                        .then(
                            if (tab == activeTab && downFocus != null) {
                                Modifier.focusProperties { down = downFocus }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = TvMaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
        }

        if (showBrand) {
            Spacer(modifier = Modifier.weight(1f))
            TvBrandBadge()
        }
    }
}

@Composable
private fun TvBrandBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painter = painterResource(R.drawable.ic_updates),
            contentDescription = null,
            tint = TvMaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(TvBrandIconSize)
        )
        Spacer(modifier = Modifier.width(SmallSpacing))
        Text(
            text = stringResource(R.string.app_name),
            style = TvMaterialTheme.typography.titleMedium,
            color = TvMaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TvUpdatesPane(
    listState: LazyListState,
    focus: FocusRequester,
    refreshFocus: FocusRequester,
    snackbarFocus: FocusRequester,
    snackbarAction: Boolean,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    wide: Boolean,
    sidebarWidth: Dp,
    paneGap: Dp,
    bottomPadding: Dp,
    loaded: Boolean,
    loading: Boolean,
    refreshing: Boolean,
    notice: String?,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    installs: Map<String, InstallState>,
    playInstalls: Map<String, PlayInstall>,
    onRefresh: () -> Unit,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onPlayAll: () -> Unit,
    onCancelPlay: (String) -> Unit,
    onCancelAllPlay: () -> Unit,
    onIgnore: (String, String) -> Unit
) {
    val context = LocalContext.current
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    val cards = remember { CardFocus() }
    val playAllFocus = remember { FocusRequester() }
    val playAllState = remember { object { var focused = false } }
    val installList = remember(installs) { installs.entries.toList() }
    val freePlayUpdates = remember(updates) { updates.map { it.second }.filter { it.playUpdate?.paid == false } }
    val idleFreePlay = remember(freePlayUpdates, playInstalls) { freePlayUpdates.filter { it.packageName !in playInstalls } }
    val showPlayAll = freePlayUpdates.size >= 2
    val allActive = idleFreePlay.isEmpty()
    val playAllWasFocused = playAllState.focused
    val showNotice = notice != null && updates.isNotEmpty()
    val hasFocusableList = updates.isNotEmpty() || (loaded && notice != null)

    val previous = cards.keys
    val lost = cards.focused?.takeIf { key -> updates.none { it.first.packageName == key } }

    LaunchedEffect(focusContent, loaded, hasFocusableList) {
        if (!focusContent || !loaded) return@LaunchedEffect
        val firstKey = updates.firstOrNull()?.first?.packageName
        val focusedFirst = if (firstKey != null) {
            val entry = cards.entries[firstKey] ?: run { withFrameNanos { }; cards.entries[firstKey] }
            entry?.tryFocus() == true
        } else {
            false
        }
        if (!focusedFirst) {
            val target = if (hasFocusableList) focus else refreshFocus
            if (!target.tryFocus()) refreshFocus.requestFocusSafely()
        }
        onFocusConsumed()
    }

    LaunchedEffect(allActive) {
        if (showPlayAll && playAllWasFocused) playAllFocus.requestFocusSafely()
    }

    LaunchedEffect(showPlayAll) {
        if (!showPlayAll && playAllWasFocused) {
            val first = updates.firstOrNull()?.first?.packageName?.let(cards.entries::get)
            if (first?.tryFocus() != true) {
                refreshFocus.requestFocusSafely()
            }
        }
    }

    LaunchedEffect(cards, updates) {
        val keys = updates.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.tryFocus() != true) {
            refreshFocus.requestFocusSafely()
        }
    }

    Row(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .width(sidebarWidth)
                .fillMaxHeight()
                .padding(horizontal = TvSidebarHorizontalPadding)
                .focusRestorer(),
            verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
        ) {
            if (showPlayAll) {
                val playAllModifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TvMinTouchTarget)
                    .focusRequester(playAllFocus)
                    .onFocusChanged { playAllState.focused = it.isFocused }
                if (!allActive) {
                    Button(
                        onClick = onPlayAll,
                        modifier = playAllModifier,
                        colors = tvPrimaryButtonColors(),
                        scale = TvButtonScale,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_source_play),
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                        Text(text = stringResource(R.string.update_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                } else {
                    OutlinedButton(
                        onClick = onCancelAllPlay,
                        modifier = playAllModifier,
                        colors = tvOutlinedButtonColors(),
                        scale = TvOutlinedButtonScale,
                        border = tvOutlinedButtonBorder(),
                        contentPadding = OutlinedButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = null,
                            modifier = Modifier.size(OutlinedButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(OutlinedButtonDefaults.IconSpacing))
                        Text(text = stringResource(R.string.cancel_all), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Button(
                onClick = { if (!loading && !refreshing) onRefresh() },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TvMinTouchTarget)
                    .focusRequester(refreshFocus)
                    .focusProperties { if (snackbarAction) down = snackbarFocus },
                colors = tvActionButtonColors(),
                scale = TvButtonScale,
                contentPadding = ButtonDefaults.ButtonWithIconContentPadding
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_refresh),
                    contentDescription = null,
                    modifier = Modifier.size(ButtonDefaults.IconSize)
                )
                Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                Text(text = stringResource(R.string.refresh), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Spacer(modifier = Modifier.width(paneGap))

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopStart
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = TvMaxPaneWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                Row(
                    modifier = Modifier.padding(start = TvListHorizontalPadding, bottom = TvItemSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
                ) {
                    Text(
                        text = stringResource(R.string.updates),
                        style = TvMaterialTheme.typography.headlineMedium,
                        modifier = Modifier.semantics { heading() }
                    )
                    AnimatedVisibility(
                        visible = refreshing,
                        enter = fadeIn(fade),
                        exit = fadeOut(fade)
                    ) {
                        LoadingIndicator(modifier = Modifier.size(TvRefreshIndicatorSize))
                    }
                }

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val emptyMinHeight = (maxHeight - SmallSpacing - bottomPadding).coerceAtLeast(0.dp)
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = canScroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focus)
                            .focusRestorer(),
                        contentPadding = PaddingValues(
                            start = TvListHorizontalPadding,
                            top = SmallSpacing,
                            end = TvListHorizontalPadding,
                            bottom = bottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
                    ) {
                        if (showNotice) {
                            item(key = "notice") {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(fade, placement, fade),
                                    shape = TvMaterialTheme.shapes.medium,
                                    colors = SurfaceDefaults.colors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                        contentColor = TvMaterialTheme.colorScheme.onSurface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(TvItemSpacing),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_warning),
                                            contentDescription = null,
                                            tint = TvMaterialTheme.colorScheme.error
                                        )
                                        Text(
                                            text = notice,
                                            style = TvMaterialTheme.typography.bodyMedium,
                                            color = TvMaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        itemsIndexed(installList, key = { _, install -> install.key }) { _, (_, state) ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(fade, placement, fade),
                                shape = TvMaterialTheme.shapes.medium,
                                colors = SurfaceDefaults.colors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    contentColor = TvMaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(SmallSpacing)
                                ) {
                                    Text(
                                        text = state.appName,
                                        style = TvMaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                                }
                            }
                        }

                        if (updates.isEmpty() && loaded) {
                            item(key = "empty") {
                                if (notice == null) {
                                    TvEmptyState(
                                        symbol = R.drawable.ic_up_to_date,
                                        title = stringResource(R.string.all_up_to_date),
                                        modifier = Modifier
                                            .heightIn(min = emptyMinHeight)
                                            .animateItem(fade, placement, fade)
                                    )
                                } else {
                                    TvEmptyState(
                                        symbol = R.drawable.ic_warning_large,
                                        title = stringResource(R.string.check_failed),
                                        message = notice,
                                        modifier = Modifier
                                            .heightIn(min = emptyMinHeight)
                                            .animateItem(fade, placement, fade)
                                    ) {
                                        Button(
                                            onClick = { if (!refreshing) onRefresh() },
                                            modifier = Modifier
                                                .heightIn(min = TvMinTouchTarget)
                                                .focusProperties { if (snackbarAction) down = snackbarFocus },
                                            colors = tvPrimaryButtonColors(),
                                            scale = TvButtonScale
                                        ) {
                                            Text(text = stringResource(R.string.try_again))
                                        }
                                    }
                                }
                            }
                        }

                        itemsIndexed(updates, key = { _, (app, _) -> app.packageName }) { index, (app, update) ->
                            TvUpdateCard(
                                app = app,
                                update = update,
                                install = playInstalls[app.packageName],
                                cards = cards,
                                context = context,
                                iconSizePx = iconSizePx,
                                motion = motion,
                                wide = wide,
                                downFocus = snackbarFocus.takeIf { index == updates.lastIndex && snackbarAction },
                                onApkMirror = onApkMirror,
                                onPlay = onPlay,
                                onCancelPlay = onCancelPlay,
                                onIgnore = onIgnore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(fade, placement, fade)
                            )
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = loading,
                        enter = fadeIn(fade),
                        exit = fadeOut(fade),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        LoadingIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun TvUpdateCard(
    app: InstalledApp,
    update: AppUpdateInfo,
    install: PlayInstall?,
    cards: CardFocus,
    context: Context,
    iconSizePx: Int,
    motion: MotionScheme,
    wide: Boolean,
    downFocus: FocusRequester?,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onCancelPlay: (String) -> Unit,
    onIgnore: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val packageName = app.packageName
    val playFocus = remember { FocusRequester() }
    val apkMirrorFocus = remember { FocusRequester() }
    val active = install != null
    val entry = when {
        active || update.playUpdate != null -> playFocus
        update.apkMirrorUrl != null -> apkMirrorFocus
        else -> null
    }
    val wasFocused = cards.focused == packageName

    LaunchedEffect(active) {
        if (wasFocused) entry?.requestFocusSafely()
    }

    DisposableEffect(cards, packageName, entry) {
        if (entry != null) cards.entries[packageName] = entry
        onDispose { cards.entries.remove(packageName) }
    }

    val iconBitmap by produceState(AppIconCache.peek(packageName, iconSizePx), packageName, iconSizePx) {
        val cached = AppIconCache.peek(packageName, iconSizePx)
        value = cached ?: withContext(Dispatchers.IO) {
            AppIconCache.load(context, packageName, iconSizePx)
        }
    }

    val bothSources = update.playUpdate != null && update.apkMirrorUrl != null
    val contentStart = if (wide) AppIconSize + 16.dp else 0.dp
    val downModifier = if (downFocus != null) {
        Modifier.focusProperties { down = downFocus }
    } else {
        Modifier
    }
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

    Surface(
        modifier = modifier
            .then(BringWholeCardIntoViewElement)
            .onFocusChanged {
                if (it.hasFocus) {
                    cards.focused = packageName
                } else if (cards.focused == packageName) {
                    cards.focused = null
                }
            },
        shape = TvMaterialTheme.shapes.medium,
        colors = SurfaceDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = TvMaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.Top
            ) {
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

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(VersionSpacing)
                ) {
                    Text(
                        text = update.appName,
                        style = TvMaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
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
                        },
                        style = TvMaterialTheme.typography.bodyMedium,
                        color = TvMaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val playUpdate = update.playUpdate
                    if (playUpdate != null && update.apkMirrorUrl != null) {
                        Text(
                            text = stringResource(
                                R.string.version_source,
                                stringResource(R.string.source_play),
                                displayVersion(playUpdate.name, versionFormat),
                                playUpdate.code
                            ),
                            style = TvMaterialTheme.typography.bodyMedium,
                            color = TvMaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.version_source,
                                stringResource(R.string.source_apkmirror),
                                displayVersion(update.newVersionName, versionFormat),
                                update.newVersionCode
                            ),
                            style = TvMaterialTheme.typography.bodyMedium,
                            color = TvMaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text(
                            text = stringResource(
                                R.string.version_latest,
                                displayVersion(update.newVersionName, versionFormat),
                                update.newVersionCode
                            ),
                            style = TvMaterialTheme.typography.bodyMedium,
                            color = TvMaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = contentStart)
                )
            }

            Row(
                modifier = Modifier.padding(start = contentStart),
                horizontalArrangement = Arrangement.spacedBy(TvItemSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (install != null) {
                    OutlinedButton(
                        onClick = { onCancelPlay(packageName) },
                        modifier = Modifier
                            .heightIn(min = TvMinTouchTarget)
                            .focusRequester(playFocus)
                            .then(downModifier),
                        colors = tvOutlinedButtonColors(),
                        scale = TvOutlinedButtonScale,
                        border = tvOutlinedButtonBorder(),
                        contentPadding = OutlinedButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = update.appName,
                            modifier = Modifier.size(OutlinedButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(OutlinedButtonDefaults.IconSpacing))
                        Text(
                            text = cancelLabel,
                            style = LocalTextStyle.current.copy(fontFeatureSettings = TABULAR_FIGURES),
                            maxLines = 1
                        )
                    }
                } else if (update.playUpdate != null) {
                    TvSourceButton(
                        text = playText,
                        icon = R.drawable.ic_source_play,
                        source = playSource,
                        onClick = { onPlay(update) },
                        modifier = Modifier
                            .focusRequester(playFocus)
                            .then(downModifier)
                    )
                }
                update.apkMirrorUrl?.let { url ->
                    TvSourceButton(
                        text = apkMirrorText,
                        icon = R.drawable.ic_source_apkmirror,
                        source = apkMirrorSource,
                        enabled = install == null,
                        onClick = { onApkMirror(url) },
                        modifier = Modifier
                            .focusRequester(apkMirrorFocus)
                            .then(downModifier)
                    )
                }
                IconButton(
                    onClick = { onIgnore(packageName, update.appName) },
                    enabled = install == null,
                    modifier = Modifier
                        .size(TvMinTouchTarget)
                        .then(downModifier),
                    colors = tvIconButtonColors(),
                    scale = TvIconButtonScale
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_visibility_off),
                        contentDescription = stringResource(R.string.ignore_app, update.appName)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSourceButton(
    text: String,
    @DrawableRes icon: Int,
    source: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = TvMinTouchTarget),
        colors = tvActionButtonColors(),
        scale = TvButtonScale,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = source,
            modifier = Modifier.size(ButtonDefaults.IconSize)
        )
        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
        Text(text = text, maxLines = 1)
    }
}

@Composable
private fun TvPackagesPane(
    listState: LazyListState,
    focus: FocusRequester,
    refreshFocus: FocusRequester,
    snackbarFocus: FocusRequester,
    snackbarAction: Boolean,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    sidebarWidth: Dp,
    paneGap: Dp,
    bottomPadding: Dp,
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
        if (allFiles) storageChanges.collect { onRefresh() }
    }
    val context = LocalContext.current
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    val loading = allFiles && packages == null
    val hasFocusableList = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())

    LaunchedEffect(focusContent, allFiles, packages) {
        if (!focusContent || loading) return@LaunchedEffect
        val target = when {
            hasFocusableList -> focus
            allFiles -> refreshFocus
            else -> null
        }
        target?.requestFocusSafely()
        onFocusConsumed()
    }

    Row(modifier = Modifier.fillMaxSize()) {
        if (allFiles) {
            Column(
                modifier = Modifier
                    .width(sidebarWidth)
                    .fillMaxHeight()
                    .padding(horizontal = TvSidebarHorizontalPadding)
                    .focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                Button(
                    onClick = { if (!loading) onRefresh() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TvMinTouchTarget)
                        .focusRequester(refreshFocus)
                        .focusProperties { if (snackbarAction) down = snackbarFocus },
                    colors = tvActionButtonColors(),
                    scale = TvButtonScale,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.refresh), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(modifier = Modifier.width(paneGap))
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            contentAlignment = Alignment.TopStart
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = TvMaxPaneWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {
                Text(
                    text = stringResource(R.string.install_bundle),
                    style = TvMaterialTheme.typography.headlineMedium,
                    modifier = Modifier
                        .padding(start = TvListHorizontalPadding, bottom = TvItemSpacing)
                        .semantics { heading() }
                )

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val emptyMinHeight = (maxHeight - SmallSpacing - bottomPadding).coerceAtLeast(0.dp)
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = canScroll,
                        modifier = Modifier
                            .fillMaxSize()
                            .focusRequester(focus)
                            .focusRestorer(),
                        contentPadding = PaddingValues(
                            start = TvListHorizontalPadding,
                            top = SmallSpacing,
                            end = TvListHorizontalPadding,
                            bottom = bottomPadding
                        ),
                        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
                    ) {
                        if (!allFiles) {
                            item(key = "all-files") {
                                TvAllFilesCard(
                                    onClick = onAllFiles,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusProperties { if (snackbarAction) down = snackbarFocus }
                                        .animateItem(fade, placement, fade)
                                )
                            }
                        } else if (packages != null && packages.isEmpty()) {
                            item(key = "empty") {
                                TvEmptyState(
                                    symbol = R.drawable.ic_apk_install_large,
                                    title = stringResource(R.string.no_packages),
                                    message = stringResource(R.string.no_packages_note),
                                    modifier = Modifier
                                        .heightIn(min = emptyMinHeight)
                                        .animateItem(fade, placement, fade)
                                )
                            }
                        } else if (!packages.isNullOrEmpty()) {
                            itemsIndexed(packages, key = { _, file -> file.uri.toString() }) { index, file ->
                                val size = remember(context, file.size) { Formatter.formatShortFileSize(context, file.size) }
                                val isLast = index == packages.lastIndex
                                ListItem(
                                    selected = false,
                                    onClick = { onSelect(file.uri) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(
                                            if (isLast) {
                                                Modifier.focusProperties { if (snackbarAction) down = snackbarFocus }
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .animateItem(fade, placement, fade),
                                    leadingContent = {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_apk_install),
                                            contentDescription = null
                                        )
                                    },
                                    headlineContent = {
                                        Text(text = file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    },
                                    supportingContent = {
                                        Text(text = stringResource(R.string.package_meta, file.location, size))
                                    },
                                    colors = tvCardColors(),
                                    scale = TvCardScale,
                                    shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                                )
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = loading,
                        enter = fadeIn(fade),
                        exit = fadeOut(fade),
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        LoadingIndicator()
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAllFilesCard(onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val description = if (onClick != null) {
        stringResource(R.string.all_files_access_description)
    } else {
        stringResource(
            R.string.all_files_access_description_adb,
            stringResource(R.string.all_files_access_command, LocalContext.current.packageName)
        )
    }
    if (onClick != null) {
        val interactionSource = remember { MutableInteractionSource() }
        val focused by interactionSource.collectIsFocusedAsState()
        ListItem(
            selected = false,
            onClick = onClick,
            interactionSource = interactionSource,
            modifier = modifier,
            leadingContent = {
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    tint = if (focused) LocalContentColor.current else TvMaterialTheme.colorScheme.error
                )
            },
            headlineContent = { Text(text = stringResource(R.string.all_files_access)) },
            supportingContent = { Text(text = description) },
            colors = tvCardColors(),
            scale = TvCardScale,
            shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
        )
    } else {
        Surface(
            modifier = modifier,
            shape = TvMaterialTheme.shapes.medium,
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = TvMaterialTheme.colorScheme.onSurface
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    tint = TvMaterialTheme.colorScheme.error
                )
                Column(verticalArrangement = Arrangement.spacedBy(VersionSpacing)) {
                    Text(
                        text = stringResource(R.string.all_files_access),
                        style = TvMaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = description,
                        style = TvMaterialTheme.typography.bodyMedium,
                        color = TvMaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSettingsPane(
    listState: LazyListState,
    focus: FocusRequester,
    snackbarFocus: FocusRequester,
    snackbarAction: Boolean,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    bottomPadding: Dp,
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
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }

    LaunchedEffect(focusContent) {
        if (focusContent) {
            focus.requestFocusSafely()
            onFocusConsumed()
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopStart
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = TvMaxPaneWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            Text(
                text = stringResource(R.string.settings),
                style = TvMaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(start = TvListHorizontalPadding, bottom = TvItemSpacing)
                    .semantics { heading() }
            )

            LazyColumn(
                state = listState,
                userScrollEnabled = canScroll,
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(focus)
                    .focusRestorer(),
                contentPadding = PaddingValues(
                    start = TvListHorizontalPadding,
                    top = SmallSpacing,
                    end = TvListHorizontalPadding,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                item(key = "updates-header") {
                    TvSectionHeader(
                        text = stringResource(R.string.updates),
                        modifier = Modifier.animateItem(fade, placement, fade)
                    )
                }

                item(key = "disabled-apps") {
                    val interactionSource = remember { MutableInteractionSource() }
                    val focused by interactionSource.collectIsFocusedAsState()
                    ListItem(
                        selected = false,
                        onClick = { onIncludeDisabledAppsChange(!includeDisabledApps) },
                        interactionSource = interactionSource,
                        modifier = Modifier
                            .fillMaxWidth()
                            .semantics {
                                role = Role.Switch
                                toggleableState = ToggleableState(includeDisabledApps)
                            }
                            .animateItem(fade, placement, fade),
                        headlineContent = { Text(text = stringResource(R.string.disabled_apps)) },
                        supportingContent = { Text(text = stringResource(R.string.disabled_apps_description)) },
                        trailingContent = {
                            Switch(
                                checked = includeDisabledApps,
                                onCheckedChange = null,
                                colors = tvSwitchColors(focused = focused),
                                thumbContent = { TvSwitchThumb(checked = includeDisabledApps) }
                            )
                        },
                        colors = tvCardColors(),
                        scale = TvCardScale,
                        shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                    )
                }

                item(key = "ignored-apps") {
                    ListItem(
                        selected = false,
                        onClick = onIgnoredApps,
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateItem(fade, placement, fade),
                        headlineContent = { Text(text = stringResource(R.string.ignored_apps)) },
                        trailingContent = {
                            Text(
                                text = if (ignoredAppsCount == 0) {
                                    stringResource(R.string.ignored_apps_none)
                                } else {
                                    pluralStringResource(R.plurals.ignored_apps_count, ignoredAppsCount, ignoredAppsCount)
                                }
                            )
                        },
                        colors = tvCardColors(),
                        scale = TvCardScale,
                        shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                    )
                }

                item(key = "appearance-header") {
                    TvSectionHeader(
                        text = stringResource(R.string.appearance),
                        modifier = Modifier
                            .padding(top = SmallSpacing)
                            .animateItem(fade, placement, fade)
                    )
                }

                item(key = "theme") {
                    ListItem(
                        selected = false,
                        onClick = onTheme,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusProperties { if (snackbarAction) down = snackbarFocus }
                            .animateItem(fade, placement, fade),
                        headlineContent = { Text(text = stringResource(R.string.theme)) },
                        trailingContent = { Text(text = stringResource(themeMode.labelRes)) },
                        colors = tvCardColors(),
                        scale = TvCardScale,
                        shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                    )
                }
            }
        }
    }
}

@Composable
private fun TvIgnoredAppsPane(
    listState: LazyListState,
    focus: FocusRequester,
    backFocus: FocusRequester,
    snackbarFocus: FocusRequester,
    snackbarAction: Boolean,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    showBrand: Boolean,
    bottomPadding: Dp,
    ignoredApps: List<InstalledApp>,
    onBack: () -> Unit,
    onUnignore: (String) -> Unit
) {
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    val cards = remember { CardFocus() }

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

    LaunchedEffect(focusContent, labeled.isNotEmpty()) {
        if (!focusContent) return@LaunchedEffect
        val target = if (labeled.isNotEmpty()) focus else backFocus
        if (!target.tryFocus()) backFocus.requestFocusSafely()
        onFocusConsumed()
    }

    LaunchedEffect(cards, labeled) {
        val keys = labeled.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.tryFocus() != true) backFocus.requestFocusSafely()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = TvListHorizontalPadding, top = 2.dp, bottom = TvSectionSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(TvMinTouchTarget)
                    .focusRequester(backFocus)
                    .focusProperties { if (labeled.isEmpty() && snackbarAction) down = snackbarFocus },
                colors = tvIconButtonColors(),
                scale = TvIconButtonScale
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.ignored_apps),
                style = TvMaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            if (showBrand) {
                TvBrandBadge()
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.TopStart
        ) {
            val emptyMinHeight = (maxHeight - SmallSpacing - bottomPadding).coerceAtLeast(0.dp)
            LazyColumn(
                state = listState,
                userScrollEnabled = canScroll,
                modifier = Modifier
                    .then(if (labeled.isNotEmpty()) Modifier.widthIn(max = TvMaxPaneWidth) else Modifier)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .focusRequester(focus)
                    .focusRestorer(),
                contentPadding = PaddingValues(
                    start = TvListHorizontalPadding,
                    top = SmallSpacing,
                    end = TvListHorizontalPadding,
                    bottom = bottomPadding
                ),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                if (labeled.isEmpty()) {
                    item(key = "empty") {
                        TvEmptyState(
                            symbol = R.drawable.ic_visibility_off_large,
                            title = stringResource(R.string.no_ignored_apps),
                            modifier = Modifier
                                .heightIn(min = emptyMinHeight)
                                .animateItem(fade, placement, fade)
                        )
                    }
                } else {
                    itemsIndexed(labeled, key = { _, (app, _) -> app.packageName }) { index, (app, label) ->
                        val packageName = app.packageName
                        val isLast = index == labeled.lastIndex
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
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(BringWholeCardIntoViewElement)
                                .onFocusChanged {
                                    if (it.hasFocus) {
                                        cards.focused = packageName
                                    } else if (cards.focused == packageName) {
                                        cards.focused = null
                                    }
                                }
                                .animateItem(fade, placement, fade),
                            shape = TvMaterialTheme.shapes.medium,
                            colors = SurfaceDefaults.colors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = TvMaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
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
                                Text(
                                    text = label,
                                    style = TvMaterialTheme.typography.titleMedium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { onUnignore(packageName) },
                                    modifier = Modifier
                                        .size(TvMinTouchTarget)
                                        .focusRequester(actionFocus)
                                        .then(
                                            if (isLast) {
                                                Modifier.focusProperties { if (snackbarAction) down = snackbarFocus }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    colors = tvIconButtonColors(),
                                    scale = TvIconButtonScale
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_close),
                                        contentDescription = stringResource(R.string.unignore_app, label)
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

@Composable
private fun TvSnackbarHost(
    hostState: SnackbarHostState,
    actionFocus: FocusRequester,
    upFocus: FocusRequester
) {
    SnackbarHost(hostState = hostState) { data ->
        val actionLabel = data.visuals.actionLabel
        Surface(
            modifier = Modifier.widthIn(max = TvMaxPaneWidth),
            shape = TvMaterialTheme.shapes.medium,
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = TvMaterialTheme.colorScheme.onSurface
            ),
            border = Border(
                border = BorderStroke(1.dp, TvMaterialTheme.colorScheme.borderVariant),
                shape = TvMaterialTheme.shapes.medium
            )
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = TvMinTouchTarget)
                    .padding(
                        start = 16.dp,
                        top = 8.dp,
                        end = if (actionLabel != null) 8.dp else 16.dp,
                        bottom = 8.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(TvItemSpacing),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = data.visuals.message,
                    style = TvMaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (actionLabel != null) {
                    Button(
                        onClick = {
                            upFocus.requestFocusSafely()
                            data.performAction()
                        },
                        modifier = Modifier
                            .heightIn(min = TvMinTouchTarget)
                            .focusRequester(actionFocus)
                            .focusProperties { up = upFocus },
                        colors = tvPrimaryButtonColors(),
                        scale = TvButtonScale
                    ) {
                        Text(text = actionLabel, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
internal fun TvThemeDialog(
    current: ThemeMode,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit
) {
    val focus = remember { FocusRequester() }
    val scrollState = rememberScrollState()

    Dialog(onDismissRequest = onDismiss, properties = dialogProperties()) {
        val windowInfo = LocalWindowInfo.current
        var focusedOnWindow by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { focus.requestFocusSafely() }
        LaunchedEffect(windowInfo.isWindowFocused) {
            if (windowInfo.isWindowFocused && !focusedOnWindow) {
                focusedOnWindow = true
                focus.requestFocusSafely()
            }
        }
        Surface(
            modifier = Modifier.widthIn(min = TvDialogMinWidth, max = TvDialogMaxWidth),
            shape = MaterialTheme.shapes.extraLarge,
            colors = SurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = TvMaterialTheme.colorScheme.onSurface
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(TvDialogPadding),
                verticalArrangement = Arrangement.spacedBy(TvListHorizontalPadding)
            ) {
                Text(
                    text = stringResource(R.string.theme),
                    style = TvMaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(scrollState, enabled = scrollState.canScrollForward || scrollState.canScrollBackward)
                        .padding(vertical = 4.dp)
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(SmallSpacing)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = mode == current
                        val interactionSource = remember { MutableInteractionSource() }
                        val focused by interactionSource.collectIsFocusedAsState()
                        ListItem(
                            selected = selected,
                            onClick = { onSelect(mode) },
                            interactionSource = interactionSource,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (selected) Modifier.focusRequester(focus) else Modifier),
                            leadingContent = {
                                RadioButton(
                                    selected = selected,
                                    onClick = null,
                                    colors = tvRadioButtonColors(focused = focused)
                                )
                            },
                            headlineContent = { Text(text = stringResource(mode.labelRes)) },
                            colors = tvDialogOptionColors(),
                            scale = TvCardScale,
                            shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = TvMinTouchTarget),
                        colors = tvPrimaryButtonColors(),
                        scale = TvButtonScale
                    ) {
                        Text(text = stringResource(R.string.ok))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = TvMaterialTheme.typography.labelLarge,
        color = TvMaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(bottom = VersionSpacing)
            .semantics { heading() }
    )
}

@Composable
private fun TvEmptyState(
    @DrawableRes symbol: Int,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SmallSpacing, Alignment.CenterVertically)
    ) {
        Icon(
            painter = painterResource(symbol),
            contentDescription = null,
            tint = TvMaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(EmptyIconSize)
        )
        Text(
            text = title,
            style = TvMaterialTheme.typography.titleLarge,
            color = TvMaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        if (message != null) {
            Text(
                text = message,
                style = TvMaterialTheme.typography.bodyMedium,
                color = TvMaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
        if (action != null) Box(modifier = Modifier.padding(top = SmallSpacing)) { action() }
    }
}

@Composable
private fun tvCardColors(): ListItemColors = ListItemDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    disabledContentColor = TvMaterialTheme.colorScheme.onSurface
)

@Composable
private fun tvDialogOptionColors(): ListItemColors = ListItemDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    selectedContainerColor = Color.Transparent,
    selectedContentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedSelectedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedSelectedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
)

@Composable
private fun tvPrimaryButtonColors(): ButtonColors = ButtonDefaults.colors(
    containerColor = TvMaterialTheme.colorScheme.secondaryContainer,
    contentColor = TvMaterialTheme.colorScheme.onSecondaryContainer,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    pressedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    pressedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
)

@Composable
private fun tvActionButtonColors(): ButtonColors = ButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    pressedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    pressedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
)

@Composable
private fun tvOutlinedButtonColors(): ButtonColors = OutlinedButtonDefaults.colors(
    containerColor = Color.Transparent,
    contentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    pressedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    pressedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
)

@Composable
private fun tvOutlinedButtonBorder() = OutlinedButtonDefaults.border(
    border = Border(
        border = BorderStroke(1.dp, TvMaterialTheme.colorScheme.border),
        shape = CircleShape
    ),
    focusedBorder = Border.None
)

@Composable
private fun tvIconButtonColors(): ButtonColors = IconButtonDefaults.colors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor = TvMaterialTheme.colorScheme.onSurface,
    focusedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    focusedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface,
    pressedContainerColor = TvMaterialTheme.colorScheme.inverseSurface,
    pressedContentColor = TvMaterialTheme.colorScheme.inverseOnSurface
)

// Explicit colors also bypass tv-material 1.1.0 ColorScheme.defaultRadioButtonColorsCached across theme switches.
@Composable
private fun tvRadioButtonColors(focused: Boolean) = RadioButtonDefaults.colors(
    selectedColor = if (focused) TvMaterialTheme.colorScheme.inverseOnSurface else TvMaterialTheme.colorScheme.primary,
    unselectedColor = if (focused) TvMaterialTheme.colorScheme.inverseOnSurface else TvMaterialTheme.colorScheme.onSurfaceVariant,
    disabledSelectedColor = TvMaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    disabledUnselectedColor = TvMaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
)

// Explicit colors adapt Switch contrast to focused inverseSurface and bypass tv-material 1.1.0's stale cache.
@Composable
private fun tvSwitchColors(focused: Boolean): SwitchColors {
    val scheme = TvMaterialTheme.colorScheme
    val container = MaterialTheme.colorScheme.surfaceContainer
    return if (focused) {
        val trackSurface = scheme.inverseSurface
        val fg = scheme.inverseOnSurface
        SwitchDefaults.colors(
            checkedThumbColor = trackSurface,
            checkedTrackColor = scheme.inversePrimary,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = scheme.inversePrimary,
            uncheckedThumbColor = fg.copy(alpha = 0.72f).compositeOver(trackSurface),
            uncheckedTrackColor = fg.copy(alpha = 0.12f).compositeOver(trackSurface),
            uncheckedBorderColor = fg.copy(alpha = 0.6f).compositeOver(trackSurface),
            uncheckedIconColor = trackSurface,
            disabledCheckedThumbColor = fg.copy(alpha = 0.7f).compositeOver(trackSurface),
            disabledCheckedTrackColor = fg.copy(alpha = 0.24f).compositeOver(trackSurface),
            disabledCheckedBorderColor = Color.Transparent,
            disabledCheckedIconColor = trackSurface,
            disabledUncheckedThumbColor = fg.copy(alpha = 0.38f).compositeOver(trackSurface),
            disabledUncheckedTrackColor = fg.copy(alpha = 0.12f).compositeOver(trackSurface),
            disabledUncheckedBorderColor = fg.copy(alpha = 0.24f).compositeOver(trackSurface),
            disabledUncheckedIconColor = trackSurface
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = scheme.onPrimary,
            checkedTrackColor = scheme.primary,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = scheme.onPrimaryContainer,
            uncheckedThumbColor = scheme.border,
            uncheckedTrackColor = scheme.surfaceVariant,
            uncheckedBorderColor = scheme.border,
            uncheckedIconColor = scheme.surfaceVariant,
            disabledCheckedThumbColor = scheme.onSurface.copy(alpha = 0.72f).compositeOver(container),
            disabledCheckedTrackColor = scheme.onSurface.copy(alpha = 0.22f).compositeOver(container),
            disabledCheckedBorderColor = Color.Transparent,
            disabledCheckedIconColor = container,
            disabledUncheckedThumbColor = scheme.onSurface.copy(alpha = 0.38f).compositeOver(container),
            disabledUncheckedTrackColor = scheme.surfaceVariant.copy(alpha = 0.12f).compositeOver(container),
            disabledUncheckedBorderColor = scheme.onSurface.copy(alpha = 0.12f).compositeOver(container),
            disabledUncheckedIconColor = scheme.surfaceVariant.copy(alpha = 0.38f).compositeOver(container)
        )
    }
}

@Composable
private fun TvSwitchThumb(checked: Boolean) {
    Icon(
        painter = painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close),
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize)
    )
}

// Expands child focus bring-into-view requests to the whole card so TV pivot scrolling never clips card tops.
private class BringWholeCardIntoViewNode : Modifier.Node(), BringIntoViewModifierNode {
    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?
    ) {
        bringIntoView(bounds = null)
    }
}

private object BringWholeCardIntoViewElement : ModifierNodeElement<BringWholeCardIntoViewNode>() {
    override fun create() = BringWholeCardIntoViewNode()
    override fun update(node: BringWholeCardIntoViewNode) {}
    override fun InspectorInfo.inspectableProperties() {
        name = "bringWholeCardIntoView"
    }
    override fun hashCode(): Int = System.identityHashCode(this)
    override fun equals(other: Any?): Boolean = other === this
}

private fun FocusRequester.tryFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)

private fun FocusRequester.requestFocusSafely() {
    val _ = tryFocus()
}
