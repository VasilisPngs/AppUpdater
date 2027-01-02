package com.vasilispngs.appupdater.ui

import android.net.Uri
import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.installer.PackageFile
import com.vasilispngs.appupdater.ui.components.ContentMargin
import com.vasilispngs.appupdater.ui.components.EmptyState
import com.vasilispngs.appupdater.ui.components.TvMaxPaneWidth
import com.vasilispngs.appupdater.ui.components.listItemColors
import com.vasilispngs.appupdater.ui.components.rememberTopReveal
import com.vasilispngs.appupdater.ui.components.requestFocusSafely
import com.vasilispngs.appupdater.ui.components.tvFocusScale
import kotlinx.coroutines.flow.Flow

private const val ALL_FILES_KEY = "all-files"
private const val EMPTY_KEY = "empty"
private const val PACKAGE_TYPE = "package"

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PackagesScreen(
    listState: LazyListState,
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
    onSelect: (Uri) -> Unit,
    barState: TopAppBarState? = null,
    nestedScroll: NestedScrollConnection? = null,
    television: Boolean = false,
    exitFocus: FocusRequester? = null,
    railFocus: FocusRequester? = null,
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    focusContent: Boolean = false,
    onFocusConsumed: () -> Unit = {}
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onResume() }
    LaunchedEffect(allFiles) {
        if (allFiles) {
            storageChanges.collect { onRefresh() }
        }
    }
    val context = LocalContext.current
    val inputModeManager = LocalInputModeManager.current
    val trackFocus = television || inputModeManager.inputMode == InputMode.Keyboard
    val reveal = barState?.let { rememberTopReveal(listState, it) }
    val motion = MaterialTheme.motionScheme
    val fade = motion.defaultEffectsSpec<Float>()
    val placement = motion.defaultSpatialSpec<IntOffset>()
    val loading = allFiles && packages == null
    val hasFocusableList = (!allFiles && onAllFiles != null) || (allFiles && !packages.isNullOrEmpty())
    val listFocusState = remember { object { var focused = false } }
    var restoreFocus by remember { mutableStateOf(false) }
    val wasListFocused = listFocusState.focused

    if (television) {
        LaunchedEffect(focusContent, allFiles, packages) {
            if (!focusContent || loading) return@LaunchedEffect
            val target = when {
                hasFocusableList -> focus
                allFiles -> exitFocus ?: railFocus
                else -> railFocus
            }
            target?.requestFocusSafely()
            onFocusConsumed()
        }
    } else {
        LaunchedEffect(allFiles, packages) {
            if (inputModeManager.inputMode == InputMode.Keyboard && hasFocusableList) {
                focus.requestFocusSafely()
            }
        }
    }

    LaunchedEffect(loading, hasFocusableList) {
        if (!trackFocus) return@LaunchedEffect
        if (loading) {
            if (wasListFocused) restoreFocus = true
        } else if (restoreFocus || (wasListFocused && !hasFocusableList)) {
            restoreFocus = false
            val target = when {
                hasFocusableList -> focus
                allFiles -> exitFocus ?: railFocus
                else -> railFocus ?: exitFocus
            }
            target?.requestFocusSafely()
        }
    }

    val listContent: @Composable (Dp) -> Unit = { resolvedEmptyMinHeight ->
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
                    .onFocusChanged { listFocusState.focused = it.hasFocus }
            ) {
                if (!allFiles) {
                    item(key = ALL_FILES_KEY, contentType = ALL_FILES_KEY) {
                        AllFilesItem(
                            onClick = onAllFiles,
                            modifier = Modifier
                                .then(if (onAllFiles != null && reveal != null) reveal.modifier else Modifier)
                                .then(
                                    if (onAllFiles != null && (railFocus != null || snackbarFocus != null)) {
                                        Modifier.focusProperties {
                                            if (railFocus != null) start = railFocus
                                            if (snackbarAction && snackbarFocus != null) down = snackbarFocus
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .tvFocusScale(enabled = television && onAllFiles != null)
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
                                .heightIn(min = resolvedEmptyMinHeight)
                                .animateItem(fade, placement, fade)
                        )
                    }
                } else if (!packages.isNullOrEmpty()) {
                    itemsIndexed(packages, key = { _, file -> file.uri.toString() }, contentType = { _, _ -> PACKAGE_TYPE }) { index, file ->
                        val size = remember(context, file.size) { Formatter.formatShortFileSize(context, file.size) }
                        val isLast = index == packages.lastIndex
                        val upRefresh = if (television && index == 0) exitFocus else null
                        SegmentedListItem(
                            onClick = { onSelect(file.uri) },
                            shapes = ListItemDefaults.segmentedShapes(index, packages.size),
                            colors = listItemColors(),
                            modifier = Modifier
                                .then(if (index == 0 && reveal != null) reveal.modifier else Modifier)
                                .then(
                                    if (railFocus != null || upRefresh != null || (isLast && snackbarFocus != null)) {
                                        Modifier.focusProperties {
                                            if (railFocus != null) start = railFocus
                                            if (upRefresh != null) up = upRefresh
                                            if (isLast && snackbarAction && snackbarFocus != null) down = snackbarFocus
                                        }
                                    } else {
                                        Modifier
                                    }
                                )
                                .tvFocusScale(enabled = television)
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

    if (television) {
        Column(
            modifier = Modifier
                .widthIn(max = TvMaxPaneWidth)
                .fillMaxWidth()
                .fillMaxHeight()
        ) {
            Text(
                text = stringResource(R.string.install_bundle),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(start = ContentMargin, bottom = ContentMargin)
                    .semantics { heading() }
            )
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
