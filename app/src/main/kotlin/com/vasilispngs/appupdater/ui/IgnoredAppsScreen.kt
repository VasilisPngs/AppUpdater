package com.vasilispngs.appupdater.ui

import androidx.compose.animation.CapturedAnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.appLabel
import com.vasilispngs.appupdater.ui.components.AppIconSize
import com.vasilispngs.appupdater.ui.components.BarAction
import com.vasilispngs.appupdater.ui.components.CardFocus
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.EmptyState
import com.vasilispngs.appupdater.ui.components.SmallSpacing
import com.vasilispngs.appupdater.ui.components.TV_BUTTON_FOCUS_SCALE
import com.vasilispngs.appupdater.ui.components.TvMaxPaneWidth
import com.vasilispngs.appupdater.ui.components.bringWholeCardIntoView
import com.vasilispngs.appupdater.ui.components.listItemColors
import com.vasilispngs.appupdater.ui.components.rememberTopReveal
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tryFocus
import com.vasilispngs.appupdater.ui.components.tvFocusScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val EMPTY_KEY = "empty"
private const val IGNORED_TYPE = "ignored"

@Composable
internal fun IgnoredAppsScreen(
    listState: LazyListState,
    canScroll: Boolean,
    focus: FocusRequester,
    exitFocus: FocusRequester,
    contentPadding: PaddingValues,
    emptyMinHeight: Dp,
    ignoredApps: List<InstalledApp>,
    onUnignore: (String) -> Unit,
    barState: TopAppBarState? = null,
    nestedScroll: NestedScrollConnection? = null,
    television: Boolean = false,
    onBack: (() -> Unit)? = null,
    railFocus: FocusRequester? = null,
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    focusContent: Boolean = false,
    onFocusConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { AppIconSize.roundToPx() }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = barState?.let { rememberTopReveal(listState, it) }
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val trackCards = television || keyboard
    val cards = remember(trackCards) { CardFocus() }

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

    if (television) {
        LaunchedEffect(focusContent, labeled.isNotEmpty()) {
            if (!focusContent) return@LaunchedEffect
            val target = if (labeled.isNotEmpty()) focus else exitFocus
            if (!target.tryFocus()) exitFocus.requestFocusSafely()
            onFocusConsumed()
        }
    } else {
        LaunchedEffect(labeled.isNotEmpty()) {
            if (keyboard) (if (labeled.isNotEmpty()) focus else exitFocus).requestFocusSafely()
        }
    }

    LaunchedEffect(cards, labeled) {
        if (!trackCards) return@LaunchedEffect
        val keys = labeled.map { it.first.packageName }
        cards.keys = keys
        if (lost == null) return@LaunchedEffect
        val present = keys.toHashSet()
        val index = previous.indexOf(lost)
        val target = previous.subList(index + 1, previous.size).firstOrNull { it in present }
            ?: previous.subList(0, index.coerceAtLeast(0)).lastOrNull { it in present }
        val entry = target?.let(cards.entries::get) ?: target?.let { withFrameNanos { }; cards.entries[it] }
        if (entry?.tryFocus() != true) exitFocus.requestFocusSafely()
    }

    val listContent: @Composable (Dp) -> Unit = { resolvedEmptyMinHeight ->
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
                            .heightIn(min = resolvedEmptyMinHeight)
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
                    SegmentedListItem(
                        shapes = ListItemDefaults.segmentedShapes(index, labeled.size),
                        colors = listItemColors(),
                        modifier = Modifier
                            .then(if (index == 0 && reveal != null) reveal.modifier else Modifier)
                            .bringWholeCardIntoView(enabled = television)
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
                                modifier = Modifier
                                    .focusRequester(actionFocus)
                                    .then(
                                        if (railFocus != null || (isLast && snackbarFocus != null)) {
                                            Modifier.focusProperties {
                                                if (railFocus != null) start = railFocus
                                                if (isLast && snackbarAction && snackbarFocus != null) down = snackbarFocus
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .tvFocusScale(enabled = television, focusedScale = TV_BUTTON_FOCUS_SCALE),
                                tooltipAbove = true
                            )
                        }
                    ) {
                        Text(text = label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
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
                modifier = Modifier.padding(start = SmallSpacing, bottom = ContentMargin),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SmallSpacing)
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        shapes = IconButtonDefaults.shapes(),
                        modifier = Modifier
                            .focusRequester(exitFocus)
                            .focusProperties {
                                if (railFocus != null) start = railFocus
                                if (labeled.isEmpty() && snackbarAction && snackbarFocus != null) down = snackbarFocus
                            }
                            .tvFocusScale(focusedScale = TV_BUTTON_FOCUS_SCALE)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.ignored_apps),
                    style = MaterialTheme.typography.headlineMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
            }
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val tvEmptyMinHeight = (maxHeight - contentPadding.calculateTopPadding() - contentPadding.calculateBottomPadding())
                    .coerceAtLeast(0.dp)
                listContent(tvEmptyMinHeight)
            }
        }
    } else {
        listContent(emptyMinHeight)
    }
}
