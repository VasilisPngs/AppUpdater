@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.vasilispngs.appupdater.ui

import android.content.Context
import android.net.Uri
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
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
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Switch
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
private val TvPaneGap = 32.dp
private val TvListHorizontalPadding = 16.dp
private val TvItemSpacing = 12.dp
private val TvSectionSpacing = 20.dp
private val TvMaxPaneWidth = 680.dp
private val TvBrandIconSize = 20.dp
private val TvMinTouchTarget = 48.dp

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
    val fade = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val density = LocalDensity.current
    var focusContent by remember { mutableStateOf(true) }
    var snackbarHeight by remember { mutableIntStateOf(0) }
    val notice = uiState.problems.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text(resources) }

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
                    TvTopBar(
                        activeTab = activeTab,
                        showBrand = wide,
                        onFocusTab = { tab ->
                            if (tab != activeTab) onSelectTab(tab.screen)
                        },
                        onClickTab = { tab ->
                            onSelectTab(tab.screen)
                            focusContent = true
                        }
                    )

                    Spacer(modifier = Modifier.size(TvSectionSpacing))

                    NavDisplay(
                        backStack = backStack,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        onBack = {
                            onBack()
                            focusContent = true
                        },
                        transitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                        popTransitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) },
                        predictivePopTransitionSpec = { fadeIn(fade) togetherWith fadeOut(fade) }
                    ) { screen ->
                        NavEntry(screen) {
                            when (screen) {
                                Screen.Updates -> TvUpdatesPane(
                                    listState = updatesListState,
                                    focus = updatesFocus,
                                    focusContent = focusContent,
                                    onFocusConsumed = { focusContent = false },
                                    wide = wide,
                                    sidebarWidth = sidebarWidth,
                                    paneGap = paneGap,
                                    bottomPadding = bottomPadding,
                                    loaded = uiState.loaded,
                                    loading = uiState.scanning && !uiState.loaded,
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
                                    focusContent = focusContent,
                                    onFocusConsumed = { focusContent = false },
                                    wide = wide,
                                    sidebarWidth = sidebarWidth,
                                    paneGap = paneGap,
                                    bottomPadding = bottomPadding,
                                    allFiles = allFiles,
                                    onAllFiles = onAllFiles,
                                    packages = packages,
                                    storageChanges = storageChanges,
                                    onResume = onPackagesResume,
                                    onRefresh = onLoadPackages,
                                    onSelect = onInstallPackage
                                )

                                Screen.Settings -> TvSettingsPane(
                                    listState = settingsListState,
                                    focus = settingsFocus,
                                    focusContent = focusContent,
                                    onFocusConsumed = { focusContent = false },
                                    bottomPadding = bottomPadding,
                                    themeMode = themeMode,
                                    includeDisabledApps = uiState.includeDisabledApps,
                                    ignoredAppsCount = ignoredApps.size,
                                    onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
                                    onIgnoredApps = {
                                        onOpenIgnoredApps()
                                        focusContent = true
                                    },
                                    onTheme = onTheme
                                )

                                Screen.IgnoredApps -> TvIgnoredAppsPane(
                                    listState = ignoredListState,
                                    focus = ignoredFocus,
                                    backFocus = ignoredBackFocus,
                                    focusContent = focusContent,
                                    onFocusConsumed = { focusContent = false },
                                    bottomPadding = bottomPadding,
                                    ignoredApps = ignoredApps,
                                    onBack = {
                                        onBack()
                                        focusContent = true
                                    },
                                    onUnignore = onUnignore
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .onSizeChanged { snackbarHeight = it.height }
                ) {
                    SnackbarHost(hostState = snackbarHostState)
                }
            }
        }
    }
}

@Composable
private fun TvTopBar(
    activeTab: TvTopTab,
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
            modifier = Modifier.focusRestorer(),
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
                    modifier = Modifier.heightIn(min = TvMinTouchTarget)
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
}

@Composable
private fun TvUpdatesPane(
    listState: LazyListState,
    focus: FocusRequester,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    wide: Boolean,
    sidebarWidth: Dp,
    paneGap: Dp,
    bottomPadding: Dp,
    loaded: Boolean,
    loading: Boolean,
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
    val refreshFocus = remember { FocusRequester() }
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
        val target = if (hasFocusableList) focus else refreshFocus
        if (!target.tryFocus()) refreshFocus.requestFocusSafely()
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
                onClick = onRefresh,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TvMinTouchTarget)
                    .focusRequester(refreshFocus),
                colors = tvActionButtonColors(),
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

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Text(
                text = stringResource(R.string.updates),
                style = TvMaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(start = TvListHorizontalPadding, bottom = TvItemSpacing)
                    .semantics { heading() }
            )

            Box(modifier = Modifier.fillMaxSize()) {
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
                                    modifier = Modifier.animateItem(fade, placement, fade)
                                )
                            } else {
                                TvEmptyState(
                                    symbol = R.drawable.ic_warning_large,
                                    title = stringResource(R.string.check_failed),
                                    message = notice,
                                    modifier = Modifier.animateItem(fade, placement, fade)
                                ) {
                                    Button(
                                        onClick = onRefresh,
                                        modifier = Modifier.heightIn(min = TvMinTouchTarget),
                                        colors = tvPrimaryButtonColors()
                                    ) {
                                        Text(text = stringResource(R.string.try_again))
                                    }
                                }
                            }
                        }
                    }

                    itemsIndexed(updates, key = { _, (app, _) -> app.packageName }) { _, (app, update) ->
                        TvUpdateCard(
                            app = app,
                            update = update,
                            install = playInstalls[app.packageName],
                            cards = cards,
                            context = context,
                            iconSizePx = iconSizePx,
                            motion = motion,
                            wide = wide,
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
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onCancelPlay: (String) -> Unit,
    onIgnore: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val packageName = app.packageName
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
        if (wasFocused && (active || update.playUpdate != null)) {
            playFocus.requestFocusSafely()
        }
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
    val inlineActions = wide && !bothSources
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

    val actions = @Composable {
        Row(
            horizontalArrangement = Arrangement.spacedBy(SmallSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (install != null) {
                OutlinedButton(
                    onClick = { onCancelPlay(packageName) },
                    modifier = Modifier
                        .heightIn(min = TvMinTouchTarget)
                        .focusRequester(playFocus),
                    colors = tvOutlinedButtonColors(),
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
                    modifier = Modifier.focusRequester(playFocus)
                )
            }
            update.apkMirrorUrl?.let { url ->
                TvSourceButton(
                    text = apkMirrorText,
                    icon = R.drawable.ic_source_apkmirror,
                    source = apkMirrorSource,
                    enabled = install == null,
                    onClick = { onApkMirror(url) },
                    modifier = Modifier.focusRequester(apkMirrorFocus)
                )
            }
            IconButton(
                onClick = { onIgnore(packageName, update.appName) },
                enabled = install == null,
                modifier = Modifier.size(TvMinTouchTarget),
                colors = tvIconButtonColors()
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_visibility_off),
                    contentDescription = stringResource(R.string.ignore_app, update.appName)
                )
            }
        }
    }

    Surface(
        modifier = modifier.onFocusChanged {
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
                verticalAlignment = Alignment.CenterVertically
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

                if (inlineActions) actions()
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
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!inlineActions) actions()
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
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
    wide: Boolean,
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
    val refreshFocus = remember { FocusRequester() }
    val loading = allFiles && packages == null
    val hasFocusableList = (!allFiles && onAllFiles != null) || !packages.isNullOrEmpty()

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
                    .focusRestorer(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                Button(
                    onClick = onRefresh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TvMinTouchTarget)
                        .focusRequester(refreshFocus),
                    colors = tvActionButtonColors(),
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

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .then(if (!allFiles && wide) Modifier.widthIn(max = TvMaxPaneWidth) else Modifier)
        ) {
            Text(
                text = stringResource(R.string.install_bundle),
                style = TvMaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(start = TvListHorizontalPadding, bottom = TvItemSpacing)
                    .semantics { heading() }
            )

            Box(modifier = Modifier.fillMaxSize()) {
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
                                    .animateItem(fade, placement, fade)
                            )
                        }
                    } else if (packages != null && packages.isEmpty()) {
                        item(key = "empty") {
                            TvEmptyState(
                                symbol = R.drawable.ic_apk_install_large,
                                title = stringResource(R.string.no_packages),
                                message = stringResource(R.string.no_packages_note),
                                modifier = Modifier.animateItem(fade, placement, fade)
                            )
                        }
                    } else if (!packages.isNullOrEmpty()) {
                        itemsIndexed(packages, key = { _, file -> file.uri.toString() }) { _, file ->
                            val size = remember(context, file.size) { Formatter.formatShortFileSize(context, file.size) }
                            ListItem(
                                selected = false,
                                onClick = { onSelect(file.uri) },
                                modifier = Modifier
                                    .fillMaxWidth()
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = TvMaxPaneWidth)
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
                ListItem(
                    selected = false,
                    onClick = { onIncludeDisabledAppsChange(!includeDisabledApps) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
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
                            thumbContent = { TvSwitchThumb(checked = includeDisabledApps) }
                        )
                    },
                    colors = tvCardColors(),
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
                        .animateItem(fade, placement, fade),
                    headlineContent = { Text(text = stringResource(R.string.theme)) },
                    trailingContent = { Text(text = stringResource(themeMode.labelRes)) },
                    colors = tvCardColors(),
                    shape = ListItemDefaults.shape(shape = TvMaterialTheme.shapes.medium)
                )
            }
        }
    }
}

@Composable
private fun TvIgnoredAppsPane(
    listState: LazyListState,
    focus: FocusRequester,
    backFocus: FocusRequester,
    focusContent: Boolean,
    onFocusConsumed: () -> Unit,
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = TvMaxPaneWidth)
    ) {
        Row(
            modifier = Modifier.padding(start = TvListHorizontalPadding, bottom = TvItemSpacing),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(TvMinTouchTarget)
                    .focusRequester(backFocus),
                colors = tvIconButtonColors()
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back)
                )
            }
            Text(
                text = stringResource(R.string.ignored_apps),
                style = TvMaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )
        }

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
            if (labeled.isEmpty()) {
                item(key = "empty") {
                    TvEmptyState(
                        symbol = R.drawable.ic_visibility_off_large,
                        title = stringResource(R.string.no_ignored_apps),
                        modifier = Modifier.animateItem(fade, placement, fade)
                    )
                }
            } else {
                itemsIndexed(labeled, key = { _, (app, _) -> app.packageName }) { _, (app, label) ->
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
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                    .focusRequester(actionFocus),
                                colors = tvIconButtonColors()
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
            .padding(horizontal = 16.dp, vertical = 48.dp),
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

@Composable
private fun TvSwitchThumb(checked: Boolean) {
    Icon(
        painter = painterResource(if (checked) R.drawable.ic_check else R.drawable.ic_close),
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize)
    )
}

private fun FocusRequester.tryFocus(): Boolean = runCatching { requestFocus() }.getOrDefault(false)

private fun FocusRequester.requestFocusSafely() {
    val _ = tryFocus()
}
