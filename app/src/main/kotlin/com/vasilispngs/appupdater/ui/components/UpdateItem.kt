package com.vasilispngs.appupdater.ui.components

import android.content.Context
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.play.PlayInstall
import com.vasilispngs.appupdater.ui.AppIconCache
import com.vasilispngs.appupdater.ui.displayVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun UpdateItem(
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
    LaunchedEffect(active, entry) {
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
