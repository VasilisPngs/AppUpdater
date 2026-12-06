package com.vasilispngs.appupdater.ui

import android.Manifest
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.RadioButton
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Switch
import androidx.tv.material3.Text
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.installer.PackageFile
import com.vasilispngs.appupdater.data.installer.allFilesSettings
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.NumberFormat

private val TvOverscanHorizontal = 48.dp
private val TvOverscanVertical = 27.dp
private val TvDrawerGap = 16.dp
private val TvContentGap = 24.dp
private val TvItemSpacing = 12.dp
private val TvSectionTopSpacing = 16.dp
private val TvCardPadding = 16.dp
private val TvDialogPadding = 24.dp
private val TvDialogMaxWidth = 520.dp
private val TvAppIconSize = 40.dp
private val TvEmptyIconSize = 48.dp
private val TvProgressHeight = 4.dp
private val TvSpinnerSize = 40.dp
private val TvSpinnerStroke = 4.dp
private const val TV_SPINNER_DURATION_MS = 900
private const val TV_SPINNER_SWEEP = 270f
private const val PLAY_STORE_PACKAGE_TV = "com.android.vending"
private const val PLAY_LISTING_URL_TV = "https://play.google.com/store/apps/details?id="
private const val TV_TABULAR_FIGURES = "tnum"

private enum class TvTab(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    @DrawableRes val selectedIconRes: Int
) {
    Updates(R.string.updates, R.drawable.ic_updates, R.drawable.ic_updates_filled),
    Settings(R.string.settings, R.drawable.ic_settings, R.drawable.ic_settings_filled)
}

@Composable
fun TvAppUpdaterScreen(
    viewModel: AppUpdaterViewModel,
    themeMode: ThemeMode,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkSelfUpdate() }
    ReportDrawnWhen { uiState.loaded }

    val context = LocalContext.current
    val activity = LocalActivity.current
    val noBrowser = stringResource(R.string.no_browser)
    val allFilesSettings = remember(context) { context.allFilesSettings() }
    var allFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var pendingPlay by rememberSaveable { mutableStateOf<String?>(null) }
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(TvTab.Updates) }
    var showingPackages by rememberSaveable { mutableStateOf(false) }
    var themeDialog by rememberSaveable { mutableStateOf(false) }

    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        uiState.updates.firstOrNull { it.packageName == pendingPlay }?.let(viewModel::updateFromPlay)
        pendingPlay = null
    }

    val updateFromPlay: (AppUpdateInfo) -> Unit = { update ->
        when {
            update.playUpdate?.paid == true -> {
                val listing = PLAY_LISTING_URL_TV + update.packageName
                if (!openUrl(context, listing, PLAY_STORE_PACKAGE_TV) && !openUrl(context, listing)) transientMessage = noBrowser
            }
            askForNotifications(context, activity) -> {
                pendingPlay = update.packageName
                notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            else -> viewModel.updateFromPlay(update)
        }
    }

    uiState.confirmation?.let { confirmation ->
        SideEffect(confirmation) {
            viewModel.confirmationShown(confirmation)
            val _ = runCatching { context.startActivity(confirmation) }
        }
    }

    val updates = remember(uiState.installedApps, uiState.updates) {
        val installedByPackage = uiState.installedApps.associateBy(InstalledApp::packageName)
        uiState.updates.mapNotNull { update ->
            installedByPackage[update.packageName]?.let { it to update }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.background)
    ) {
        NavigationDrawer(
            drawerContent = {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(
                            start = TvOverscanHorizontal,
                            top = TvOverscanVertical,
                            end = TvDrawerGap,
                            bottom = TvOverscanVertical
                        )
                        .selectableGroup(),
                    verticalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.Start
                ) {
                    TvTab.entries.forEach { tab ->
                        val selected = tab == selectedTab
                        NavigationDrawerItem(
                            selected = selected,
                            onClick = {
                                selectedTab = tab
                                showingPackages = false
                            },
                            leadingContent = {
                                Icon(
                                    painter = painterResource(if (selected) tab.selectedIconRes else tab.iconRes),
                                    contentDescription = null
                                )
                            }
                        ) {
                            Text(text = stringResource(tab.labelRes))
                        }
                    }
                }
            }
        ) {
            when {
                showingPackages -> TvPackagesView(
                    allFiles = allFiles,
                    onAllFiles = allFilesSettings?.let { intent -> { val _ = runCatching { context.startActivity(intent) } } },
                    packages = packages,
                    storageChanges = viewModel.storageChanges,
                    onResume = {
                        val granted = Environment.isExternalStorageManager()
                        allFiles = granted
                        if (granted) viewModel.loadPackages()
                    },
                    onRefresh = viewModel::loadPackages,
                    onBack = { showingPackages = false },
                    onSelect = { uri ->
                        showingPackages = false
                        viewModel.installBundle(uri)
                    }
                )
                selectedTab == TvTab.Updates -> TvUpdatesView(
                    uiState = uiState,
                    updates = updates,
                    selfUpdate = selfUpdate,
                    transientMessage = transientMessage,
                    onDismissTransient = { transientMessage = null },
                    onDismissMessage = viewModel::messageShown,
                    onUpdateApp = viewModel::updateApp,
                    onRefresh = viewModel::refresh,
                    onOpenPackages = { showingPackages = true },
                    onApkMirror = { if (!openUrl(context, it)) transientMessage = noBrowser },
                    onPlay = updateFromPlay
                )
                else -> TvSettingsView(
                    themeMode = themeMode,
                    includeDisabledApps = uiState.includeDisabledApps,
                    onIncludeDisabledAppsChange = viewModel::setIncludeDisabledApps,
                    onTheme = { themeDialog = true }
                )
            }
        }
    }

    if (themeDialog) {
        TvThemeDialog(
            current = themeMode,
            onDismiss = { themeDialog = false },
            onSelect = { mode ->
                themeDialog = false
                viewModel.setThemeMode(mode)
            }
        )
    }
}

@Composable
private fun TvUpdatesView(
    uiState: AppUpdaterUiState,
    updates: List<Pair<InstalledApp, AppUpdateInfo>>,
    selfUpdate: SelfUpdate,
    transientMessage: String?,
    onDismissTransient: () -> Unit,
    onDismissMessage: (Long) -> Unit,
    onUpdateApp: () -> Unit,
    onRefresh: () -> Unit,
    onOpenPackages: () -> Unit,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val iconSizePx = with(LocalDensity.current) { TvAppIconSize.roundToPx() }
    val notice = uiState.problems.takeIf { it.isNotEmpty() }?.joinToString("\n") { it.text(resources) }
    val installList = remember(uiState.installs) { uiState.installs.entries.toList() }
    val loading = uiState.scanning && !uiState.loaded
    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(uiState.loaded) {
        if (uiState.loaded) initialFocus.requestFocus()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvContentGap,
            top = TvOverscanVertical,
            end = TvOverscanHorizontal,
            bottom = TvOverscanVertical
        ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = TvItemSpacing),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.updates),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)) {
                    OutlinedButton(
                        onClick = onRefresh,
                        modifier = if (updates.isEmpty()) Modifier.focusRequester(initialFocus) else Modifier,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_refresh),
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                        Text(text = stringResource(R.string.refresh))
                    }
                    OutlinedButton(
                        onClick = onOpenPackages,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_apk_install),
                            contentDescription = null,
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                        Text(text = stringResource(R.string.install_bundle))
                    }
                }
            }
        }

        if (selfUpdate != SelfUpdate.Idle) {
            item(key = "self-update") {
                val actionable = selfUpdate == SelfUpdate.Available || selfUpdate is SelfUpdate.Failed
                val headline = when (selfUpdate) {
                    SelfUpdate.Available -> stringResource(R.string.self_update_available)
                    SelfUpdate.Downloading -> stringResource(R.string.self_update_downloading)
                    SelfUpdate.Installing -> stringResource(R.string.self_update_installing)
                    is SelfUpdate.Failed -> stringResource(R.string.self_update_failed).withCode(selfUpdate.code, resources)
                    SelfUpdate.Idle -> ""
                }
                val actionLabel = when (selfUpdate) {
                    SelfUpdate.Available -> stringResource(R.string.self_update_install)
                    is SelfUpdate.Failed -> stringResource(R.string.try_again)
                    else -> null
                }
                ListItem(
                    selected = false,
                    onClick = { if (actionable) onUpdateApp() },
                    enabled = actionable,
                    headlineContent = { Text(text = headline) },
                    trailingContent = actionLabel?.let { label ->
                        { Text(text = label, style = MaterialTheme.typography.labelLarge) }
                    }
                )
            }
        }

        transientMessage?.let { message ->
            item(key = "transient") {
                ListItem(
                    selected = false,
                    onClick = onDismissTransient,
                    headlineContent = { Text(text = message) }
                )
            }
        }

        uiState.messages.firstOrNull()?.let { message ->
            item(key = "message-${message.id}") {
                ListItem(
                    selected = false,
                    onClick = { onDismissMessage(message.id) },
                    headlineContent = { Text(text = message.event.text(resources)) }
                )
            }
        }

        if (notice != null && updates.isNotEmpty()) {
            item(key = "notice") {
                ListItem(
                    selected = false,
                    onClick = onRefresh,
                    leadingContent = {
                        Icon(
                            painter = painterResource(R.drawable.ic_warning),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    headlineContent = { Text(text = notice) }
                )
            }
        }

        items(installList, key = { "install-${it.key}" }) { (_, state) ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(
                    modifier = Modifier.padding(TvCardPadding),
                    verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
                ) {
                    Text(text = state.appName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(TvProgressHeight)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        if (loading) {
            item(key = "loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = TvOverscanVertical * 2),
                    contentAlignment = Alignment.Center
                ) {
                    TvProgressSpinner()
                }
            }
        } else if (updates.isEmpty() && uiState.loaded) {
            item(key = "empty") {
                if (notice == null) {
                    TvEmptyState(
                        symbol = R.drawable.ic_up_to_date,
                        title = stringResource(R.string.all_up_to_date),
                        message = stringResource(R.string.all_up_to_date_note),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = TvOverscanVertical * 2)
                    )
                } else {
                    TvEmptyState(
                        symbol = R.drawable.ic_warning,
                        title = stringResource(R.string.check_failed),
                        message = notice,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = TvOverscanVertical * 2)
                    ) {
                        Button(onClick = onRefresh) {
                            Text(text = stringResource(R.string.try_again))
                        }
                    }
                }
            }
        } else {
            items(updates, key = { it.first.packageName }) { (app, update) ->
                TvUpdateCard(
                    app = app,
                    update = update,
                    install = uiState.playInstalls[app.packageName],
                    context = context,
                    iconSizePx = iconSizePx,
                    onApkMirror = onApkMirror,
                    onPlay = onPlay,
                    firstActionModifier = if (app.packageName == updates.first().first.packageName) {
                        Modifier.focusRequester(initialFocus)
                    } else {
                        Modifier
                    }
                )
            }
        }
    }
}

@Composable
private fun TvUpdateCard(
    app: InstalledApp,
    update: AppUpdateInfo,
    install: PlayInstall?,
    context: Context,
    iconSizePx: Int,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    firstActionModifier: Modifier = Modifier
) {
    val iconBitmap by produceState(AppIconCache.peek(app.packageName), app.packageName) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                AppIconCache.load(context, app.packageName, iconSizePx)
            }
        }
    }
    val versionFormat = stringResource(R.string.version_number)
    val percent = remember { NumberFormat.getPercentInstance() }
    val playProgress = install?.progress

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TvCardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(TvDrawerGap)
        ) {
            Box(modifier = Modifier.size(TvAppIconSize), contentAlignment = Alignment.Center) {
                iconBitmap?.let { bitmap ->
                    Image(
                        bitmap = bitmap,
                        contentDescription = null,
                        modifier = Modifier.size(TvAppIconSize),
                        contentScale = ContentScale.Fit
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = update.appName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (app.versionName.isEmpty()) {
                        stringResource(R.string.version_current_code, app.versionCode)
                    } else {
                        stringResource(R.string.version_current, displayVersion(app.versionName, versionFormat), app.versionCode)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.version_latest, displayVersion(update.newVersionName, versionFormat), update.newVersionCode),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (install != null) {
                    val fraction = (playProgress ?: 0f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(TvProgressHeight)
                            .clip(MaterialTheme.shapes.small)
                            .background(MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(if (playProgress == null) 1f else fraction)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(TvItemSpacing)) {
                if (update.playUpdate != null) {
                    Button(
                        onClick = { onPlay(update) },
                        enabled = install == null,
                        modifier = firstActionModifier,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_source_play),
                            contentDescription = stringResource(R.string.source_play),
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                        Text(
                            text = if (playProgress != null) percent.format(playProgress) else stringResource(R.string.update),
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = TV_TABULAR_FIGURES)
                        )
                    }
                }
                update.apkMirrorUrl?.let { url ->
                    OutlinedButton(
                        onClick = { onApkMirror(url) },
                        enabled = install == null,
                        modifier = if (update.playUpdate == null) firstActionModifier else Modifier,
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_source_apkmirror),
                            contentDescription = stringResource(R.string.source_apkmirror),
                            modifier = Modifier.size(ButtonDefaults.IconSize)
                        )
                        Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                        Text(text = stringResource(R.string.update))
                    }
                }
            }
        }
    }
}

@Composable
private fun TvPackagesView(
    allFiles: Boolean,
    onAllFiles: (() -> Unit)?,
    packages: List<PackageFile>?,
    storageChanges: Flow<Unit>,
    onResume: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onSelect: (Uri) -> Unit
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { onResume() }
    LaunchedEffect(allFiles) {
        if (allFiles) {
            storageChanges.collect { onRefresh() }
        }
    }
    val context = LocalContext.current
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(allFiles, packages) {
        if ((!allFiles && onAllFiles != null) || !packages.isNullOrEmpty()) initialFocus.requestFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = TvContentGap,
                top = TvOverscanVertical,
                end = TvOverscanHorizontal,
                bottom = TvOverscanVertical
            ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(TvDrawerGap)
            ) {
                OutlinedButton(
                    onClick = onBack,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.back))
                }
                Text(
                    text = stringResource(R.string.install_bundle),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() }
                )
            }
            if (allFiles) {
                OutlinedButton(
                    onClick = onRefresh,
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_refresh),
                        contentDescription = null,
                        modifier = Modifier.size(ButtonDefaults.IconSize)
                    )
                    Spacer(modifier = Modifier.width(ButtonDefaults.IconSpacing))
                    Text(text = stringResource(R.string.refresh))
                }
            }
        }

        when {
            !allFiles -> ListItem(
                selected = false,
                onClick = { onAllFiles?.invoke() },
                enabled = onAllFiles != null,
                modifier = if (onAllFiles != null) Modifier.focusRequester(initialFocus) else Modifier,
                leadingContent = {
                    Icon(
                        painter = painterResource(R.drawable.ic_warning),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                headlineContent = { Text(text = stringResource(R.string.all_files_access)) },
                supportingContent = {
                    Text(
                        text = stringResource(
                            R.string.all_files_access_description,
                            stringResource(R.string.all_files_access_command, context.packageName)
                        )
                    )
                }
            )
            packages == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                TvProgressSpinner()
            }
            packages.isEmpty() -> TvEmptyState(
                symbol = R.drawable.ic_apk_install,
                title = stringResource(R.string.no_packages),
                message = stringResource(R.string.no_packages_note),
                modifier = Modifier.fillMaxSize()
            )
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                items(packages, key = { it.uri.toString() }) { file ->
                    val size = remember(context, file.size) { Formatter.formatShortFileSize(context, file.size) }
                    ListItem(
                        selected = false,
                        onClick = { onSelect(file.uri) },
                        modifier = if (file == packages.first()) Modifier.focusRequester(initialFocus) else Modifier,
                        leadingContent = { Icon(painter = painterResource(R.drawable.ic_apk_install), contentDescription = null) },
                        headlineContent = { Text(text = file.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(text = stringResource(R.string.package_meta, file.location, size)) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TvSettingsView(
    themeMode: ThemeMode,
    includeDisabledApps: Boolean,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onTheme: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = TvContentGap,
            top = TvOverscanVertical,
            end = TvOverscanHorizontal,
            bottom = TvOverscanVertical
        ),
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
    ) {
        item(key = "title") {
            Text(
                text = stringResource(R.string.settings),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier
                    .padding(bottom = TvItemSpacing)
                    .semantics { heading() }
            )
        }
        item(key = "appearance") {
            Text(
                text = stringResource(R.string.appearance),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = TvSectionTopSpacing)
                    .semantics { heading() }
            )
        }
        item(key = "theme") {
            ListItem(
                selected = false,
                onClick = onTheme,
                modifier = Modifier.focusRequester(firstFocus),
                headlineContent = { Text(text = stringResource(R.string.theme)) },
                supportingContent = { Text(text = stringResource(themeMode.labelRes)) }
            )
        }
        item(key = "updates") {
            Text(
                text = stringResource(R.string.updates),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(top = TvSectionTopSpacing)
                    .semantics { heading() }
            )
        }
        item(key = "disabled-apps") {
            ListItem(
                selected = false,
                onClick = { onIncludeDisabledAppsChange(!includeDisabledApps) },
                modifier = Modifier.semantics { role = Role.Switch },
                headlineContent = { Text(text = stringResource(R.string.disabled_apps)) },
                supportingContent = { Text(text = stringResource(R.string.disabled_apps_description)) },
                trailingContent = { Switch(checked = includeDisabledApps, onCheckedChange = null) }
            )
        }
    }
}

@Composable
private fun TvEmptyState(
    @DrawableRes symbol: Int,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(TvItemSpacing, Alignment.CenterVertically)
    ) {
        Icon(
            painter = painterResource(symbol),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(TvEmptyIconSize)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        action?.invoke()
    }
}

@Composable
private fun TvProgressSpinner(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = TV_SPINNER_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    Canvas(modifier = modifier.size(TvSpinnerSize)) {
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = TV_SPINNER_SWEEP,
            useCenter = false,
            style = Stroke(width = TvSpinnerStroke.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun TvThemeDialog(
    current: ThemeMode,
    onDismiss: () -> Unit,
    onSelect: (ThemeMode) -> Unit
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.widthIn(max = TvDialogMaxWidth),
            shape = MaterialTheme.shapes.extraLarge,
            colors = SurfaceDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(
                modifier = Modifier
                    .padding(TvDialogPadding)
                    .selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(TvItemSpacing)
            ) {
                Text(text = stringResource(R.string.theme), style = MaterialTheme.typography.headlineSmall)
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == current
                    ListItem(
                        selected = selected,
                        onClick = { onSelect(mode) },
                        modifier = (if (selected) Modifier.focusRequester(focus) else Modifier)
                            .semantics { role = Role.RadioButton },
                        leadingContent = { RadioButton(selected = selected, onClick = null) },
                        headlineContent = { Text(text = stringResource(mode.labelRes)) }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text(text = stringResource(R.string.cancel))
                    }
                }
            }
        }
    }
}
