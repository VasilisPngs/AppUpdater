package com.vasilispngs.appupdater.ui

import android.content.Context
import androidx.annotation.DrawableRes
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.InstallState
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.PlayInstall
import com.vasilispngs.appupdater.ui.components.AppIconSize
import com.vasilispngs.appupdater.ui.components.BarAction
import com.vasilispngs.appupdater.ui.components.CardFocus
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.EmptyState
import com.vasilispngs.appupdater.ui.components.SmallSpacing
import com.vasilispngs.appupdater.ui.components.TABULAR_FIGURES
import com.vasilispngs.appupdater.ui.components.TV_BUTTON_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.TvMaxPaneWidth
import com.vasilispngs.appupdater.ui.components.VersionSpacing
import com.vasilispngs.appupdater.ui.components.bringWholeCardIntoView
import com.vasilispngs.appupdater.ui.components.listItemColors
import com.vasilispngs.appupdater.ui.components.rememberTopReveal
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tryFocus
import com.vasilispngs.appupdater.ui.components.tvFocusScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat

private const val NOTICE_KEY = "notice"
private const val PLAY_ALL_KEY = "play-all"
private const val EMPTY_KEY = "empty"
private const val INSTALL_TYPE = "install"
private const val UPDATE_TYPE = "update"
private val TvRefreshIndicatorSize = 24.dp
private val TvHeadingGap = 12.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UpdatesScreen(
    listState: LazyListState,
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
    onRefresh: () -> Unit,
    barState: TopAppBarState? = null,
    nestedScroll: NestedScrollConnection? = null,
    television: Boolean = false,
    railFocus: FocusRequester? = null,
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    focusContent: Boolean = false,
    onFocusConsumed: () -> Unit = {}
) {
    val motion = MaterialTheme.motionScheme
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = barState?.let { rememberTopReveal(listState, it) }
    val inputModeManager = LocalInputModeManager.current
    val keyboard = inputModeManager.inputMode == InputMode.Keyboard
    val trackCards = television || keyboard
    val cards = remember(trackCards) { CardFocus() }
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
    val headerCount = (if (showNotice) 1 else 0) + installList.size
    val installStart = if (showNotice) 1 else 0
    val playAllColors = MaterialTheme.colorScheme.surfaceContainerHigh.let { container ->
        ListItemDefaults.segmentedColors(containerColor = container, disabledContainerColor = container)
    }

    val previous = cards.keys
    val lost = cards.focused?.takeIf { key -> updates.none { it.first.packageName == key } }

    if (television) {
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
                val target = if (hasFocusableList) focus else exitFocus
                if (!target.tryFocus()) exitFocus.requestFocusSafely()
            }
            onFocusConsumed()
        }
    } else {
        LaunchedEffect(loaded) {
            if (loaded && inputModeManager.inputMode == InputMode.Keyboard) {
                val target = if (updates.isNotEmpty() || notice != null) focus else exitFocus
                target.requestFocusSafely()
            }
        }
    }

    LaunchedEffect(allActive) {
        if (trackCards && showPlayAll && playAllWasFocused) playAllFocus.requestFocusSafely()
    }

    LaunchedEffect(showPlayAll) {
        if (trackCards && !showPlayAll && playAllWasFocused) {
            val first = updates.firstOrNull()?.first?.packageName?.let(cards.entries::get)
            if (first?.tryFocus() != true) exitFocus.requestFocusSafely()
        }
    }

    LaunchedEffect(cards, updates) {
        if (!trackCards) return@LaunchedEffect
        val keys = updates.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.tryFocus() != true) exitFocus.requestFocusSafely()
    }

    val listBody: @Composable (Dp, Boolean) -> Unit = { resolvedEmptyMinHeight, listScrollEnabled ->
        LazyColumn(
            state = listState,
            userScrollEnabled = listScrollEnabled,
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
                    val playAllButtonModifier = Modifier
                        .then(reveal?.modifier ?: Modifier)
                        .focusRequester(playAllFocus)
                        .onFocusChanged { playAllState.focused = it.isFocused }
                        .then(if (railFocus != null) Modifier.focusProperties { start = railFocus } else Modifier)
                        .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(0, 1),
                        colors = playAllColors,
                        modifier = Modifier
                            .bringWholeCardIntoView(enabled = television)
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
                        .then(if (installList.isEmpty()) Modifier.heightIn(min = resolvedEmptyMinHeight) else Modifier)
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
                                onClick = { if (!refreshing) onRefresh() },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier
                                    .then(reveal?.modifier ?: Modifier)
                                    .then(
                                        if (railFocus != null || snackbarFocus != null) {
                                            Modifier.focusProperties {
                                                if (railFocus != null) start = railFocus
                                                if (snackbarAction && snackbarFocus != null) down = snackbarFocus
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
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
                    trackCards = trackCards,
                    television = television,
                    railFocus = railFocus,
                    downFocus = snackbarFocus.takeIf { index == updates.lastIndex && snackbarAction },
                    context = context,
                    iconSizePx = iconSizePx,
                    motion = motion,
                    onApkMirror = onApkMirror,
                    onPlay = onPlay,
                    onCancelPlay = onCancelPlay,
                    onIgnore = onIgnore,
                    modifier = Modifier
                        .bringWholeCardIntoView(enabled = television)
                        .animateItem(fade, placement, fade)
                        .then(if (index == 0 && !showPlayAll && reveal != null) reveal.modifier else Modifier)
                )
            }
        }
    }

    if (television) {
        Column(
            modifier = Modifier
                .widthIn(max = TvMaxPaneWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier.padding(start = ContentMargin, bottom = ContentMargin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TvHeadingGap)
            ) {
                Text(
                    text = stringResource(R.string.updates),
                    style = MaterialTheme.typography.headlineMedium,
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
                val tvEmptyMinHeight = (maxHeight - contentPadding.calculateTopPadding() - contentPadding.calculateBottomPadding())
                    .coerceAtLeast(0.dp)
                listBody(tvEmptyMinHeight, canScroll)
                androidx.compose.animation.AnimatedVisibility(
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
    } else {
        val pullState = rememberPullToRefreshState()
        val pullEnabled = loaded && !keyboard
        val showPullIndicator by remember(pullState) { derivedStateOf { pullState.distanceFraction > 0f } }

        LaunchedEffect(pullEnabled) {
            if (!pullEnabled && !refreshing && pullState.distanceFraction > 0f) {
                pullState.animateToHidden()
            }
        }

        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            state = pullState,
            enabled = pullEnabled,
            indicator = {
                if (refreshing || showPullIndicator) {
                    PullToRefreshDefaults.LoadingIndicator(
                        state = pullState,
                        isRefreshing = refreshing,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = contentPadding.calculateTopPadding())
                    )
                }
            }
        ) {
            listBody(emptyMinHeight, canScroll || pullEnabled)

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
}

@Composable
private fun UpdateItem(
    app: InstalledApp,
    update: AppUpdateInfo,
    shapes: ListItemShapes,
    install: PlayInstall?,
    cards: CardFocus,
    trackCards: Boolean,
    television: Boolean,
    railFocus: FocusRequester?,
    downFocus: FocusRequester?,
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
    val playFocus = remember { FocusRequester() }
    val apkMirrorFocus = remember { FocusRequester() }
    val active = install != null
    val hasPlayAction = active || update.playUpdate != null
    val entry = when {
        hasPlayAction -> playFocus
        update.apkMirrorUrl != null -> apkMirrorFocus
        else -> null
    }
    val wasFocused = cards.focused == packageName
    LaunchedEffect(active) {
        if (trackCards && wasFocused) entry?.requestFocusSafely()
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
    val iconBitmap by produceState(AppIconCache.peek(packageName, iconSizePx), packageName, iconSizePx) {
        val cached = AppIconCache.peek(packageName, iconSizePx)
        value = cached ?: withContext(Dispatchers.IO) {
            AppIconCache.load(context, packageName, iconSizePx)
        }
    }

    val leadingActionFocusModifier = if (railFocus != null || downFocus != null) {
        Modifier.focusProperties {
            if (railFocus != null) start = railFocus
            if (downFocus != null) down = downFocus
        }
    } else {
        Modifier
    }
    val trailingActionFocusModifier = if (downFocus != null) {
        Modifier.focusProperties { down = downFocus }
    } else {
        Modifier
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
                                        .then(leadingActionFocusModifier)
                                        .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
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
                                        .then(leadingActionFocusModifier)
                                        .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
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
                        val apkMirrorFocusModifier = if (hasPlayAction) trailingActionFocusModifier else leadingActionFocusModifier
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
                                        .then(apkMirrorFocusModifier)
                                        .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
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
                    tooltipAbove = true,
                    enabled = install == null,
                    onClick = { onIgnore(packageName, update.appName) },
                    modifier = Modifier.tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE)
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
