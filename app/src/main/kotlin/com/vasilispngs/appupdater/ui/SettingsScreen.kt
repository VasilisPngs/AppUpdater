package com.vasilispngs.appupdater.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.ThemeMode
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.SectionHeader
import com.vasilispngs.appupdater.ui.components.SwitchThumb
import com.vasilispngs.appupdater.ui.components.TvMaxPaneWidth
import com.vasilispngs.appupdater.ui.components.labelRes
import com.vasilispngs.appupdater.ui.components.listItemColors
import com.vasilispngs.appupdater.ui.components.rememberTopReveal
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tvFocusScale

@Composable
internal fun SettingsScreen(
    listState: LazyListState,
    canScroll: Boolean,
    focus: FocusRequester,
    contentPadding: PaddingValues,
    themeMode: ThemeMode,
    includeDisabledApps: Boolean,
    ignoredAppsCount: Int,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onIgnoredApps: () -> Unit,
    onTheme: () -> Unit,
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
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val reveal = barState?.let { rememberTopReveal(listState, it) }
    val inputModeManager = LocalInputModeManager.current
    if (television) {
        LaunchedEffect(focusContent) {
            if (focusContent) {
                focus.requestFocusSafely()
                onFocusConsumed()
            }
        }
    } else {
        LaunchedEffect(Unit) {
            if (inputModeManager.inputMode == InputMode.Keyboard) focus.requestFocusSafely()
        }
    }

    val startRailModifier = if (railFocus != null) {
        Modifier.focusProperties { start = railFocus }
    } else {
        Modifier
    }

    val listContent: @Composable (Modifier) -> Unit = { listModifier ->
        LazyColumn(
            state = listState,
            userScrollEnabled = canScroll,
            modifier = listModifier
                .then(if (nestedScroll != null) Modifier.nestedScroll(nestedScroll) else Modifier)
                .focusRequester(focus)
                .focusRestorer(),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            item(key = "updates") {
                SectionHeader(
                    text = stringResource(R.string.updates),
                    modifier = Modifier.animateItem(fade, placement, fade)
                )
            }

            item(key = "disabled-apps") {
                SegmentedListItem(
                    checked = includeDisabledApps,
                    onCheckedChange = onIncludeDisabledAppsChange,
                    modifier = Modifier
                        .then(reveal?.modifier ?: Modifier)
                        .then(startRailModifier)
                        .tvFocusScale(enabled = television)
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
                    modifier = Modifier
                        .then(startRailModifier)
                        .tvFocusScale(enabled = television)
                        .animateItem(fade, placement, fade),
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
                SectionHeader(
                    text = stringResource(R.string.appearance),
                    modifier = Modifier.animateItem(fade, placement, fade)
                )
            }

            item(key = "theme") {
                SegmentedListItem(
                    onClick = onTheme,
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    colors = listItemColors(),
                    modifier = Modifier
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
                        .tvFocusScale(enabled = television)
                        .animateItem(fade, placement, fade),
                    supportingContent = { Text(text = stringResource(themeMode.labelRes)) }
                ) {
                    Text(text = stringResource(R.string.theme))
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
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(start = ContentMargin, bottom = ContentMargin)
                    .semantics { heading() }
            )
            listContent(Modifier.fillMaxSize())
        }
    } else {
        listContent(Modifier.fillMaxSize())
    }
}
