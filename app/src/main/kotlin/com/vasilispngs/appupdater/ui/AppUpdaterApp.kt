package com.vasilispngs.appupdater.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import android.os.Environment
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.Failure
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.SelfUpdate
import com.vasilispngs.appupdater.data.ThemeMode
import com.vasilispngs.appupdater.installer.InstallEvent
import com.vasilispngs.appupdater.installer.PackageFile
import com.vasilispngs.appupdater.installer.allFilesSettings
import com.vasilispngs.appupdater.installer.hasSystemFilePicker
import com.vasilispngs.appupdater.ui.components.ThemeDialog
import com.vasilispngs.appupdater.ui.components.isTelevision
import com.vasilispngs.appupdater.updates.ScanProblem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer
import java.io.File

private const val PLAY_STORE_PACKAGE = "com.android.vending"
private const val PLAY_LISTING_URL = "https://play.google.com/store/apps/details?id="
private const val NOTIFICATION_ASKED_MARKER = "notification-permission-asked"

@Serializable
internal sealed interface Screen : NavKey {
    @Serializable
    data object Updates : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object Packages : Screen

    @Serializable
    data object IgnoredApps : Screen
}

@Composable
fun AppUpdaterApp(
    viewModel: AppUpdaterViewModel,
    themeMode: ThemeMode,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkSelfUpdate() }
    ReportDrawnWhen { uiState.loaded }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val bundlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::installBundle)
    }
    val activity = LocalActivity.current
    var pendingPlay by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var pendingPlayAll by rememberSaveable { mutableStateOf(false) }
    var pendingSelfUpdate by rememberSaveable { mutableStateOf(false) }
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pendingPlay.forEach(viewModel::updateFromPlay)
        if (pendingPlayAll) viewModel.updateAllFromPlay()
        if (pendingSelfUpdate) viewModel.updateApp()
        pendingPlay = emptyList()
        pendingPlayAll = false
        pendingSelfUpdate = false
    }
    val runAfterNotifications: (onAsk: () -> Unit, onReady: () -> Unit) -> Unit = { onAsk, onReady ->
        if (!needsNotificationCheck(context, activity)) {
            onReady()
        } else {
            scope.launch {
                val ask = withContext(Dispatchers.IO) { consumeNotificationPrompt(context) }
                if (ask) {
                    onAsk()
                    notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    onReady()
                }
            }
        }
    }
    val resources = LocalResources.current
    val noBrowser = stringResource(R.string.no_browser)
    val toolbarColor = MaterialTheme.colorScheme.surface.toArgb()
    val television = isTelevision()
    val systemPicker = remember(context) { context.hasSystemFilePicker() }
    val allFilesSettings = remember(context) { context.allFilesSettings() }
    var allFiles by remember { mutableStateOf(Environment.isExternalStorageManager()) }
    var transientMessage by remember { mutableStateOf<String?>(null) }
    var ignoredNotice by remember { mutableStateOf<Pair<String, String>?>(null) }
    val updateFromPlay: (AppUpdateInfo) -> Unit = { update ->
        if (update.playUpdate?.paid == true) {
            val listing = PLAY_LISTING_URL + update.packageName
            if (!openUrl(context, listing, PLAY_STORE_PACKAGE) && !openUrl(context, listing)) transientMessage = noBrowser
        } else {
            runAfterNotifications(
                { pendingPlay = (pendingPlay + update.packageName).distinct() },
                { viewModel.updateFromPlay(update) }
            )
        }
    }
    val updateAllFromPlay = {
        runAfterNotifications(
            { pendingPlayAll = true },
            viewModel::updateAllFromPlay
        )
    }
    val updateApp = {
        runAfterNotifications(
            { pendingSelfUpdate = true },
            viewModel::updateApp
        )
    }
    val onPickBundle: ((() -> Unit) -> Unit)? = if (systemPicker) {
        { onUnavailable ->
            try {
                bundlePicker.launch(arrayOf("*/*"))
            } catch (_: ActivityNotFoundException) {
                onUnavailable()
            }
        }
    } else {
        null
    }
    val onPackagesResume = {
        val granted = Environment.isExternalStorageManager()
        allFiles = granted
        if (granted) viewModel.loadPackages()
    }

    transientMessage?.let { message ->
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(message)
            transientMessage = null
        }
    }

    ignoredNotice?.let { (packageName, appName) ->
        LaunchedEffect(packageName) {
            val result = snackbarHostState.showSnackbar(
                message = resources.getString(R.string.ignored_app_message, appName),
                actionLabel = resources.getString(R.string.undo)
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.unignorePackage(packageName)
            ignoredNotice = null
        }
    }

    uiState.messages.firstOrNull()?.let { message ->
        LaunchedEffect(message.id) {
            snackbarHostState.showSnackbar(message.event.text(resources))
            viewModel.messageShown(message.id)
        }
    }

    uiState.confirmation?.let { confirmation ->
        SideEffect(confirmation) {
            viewModel.confirmationShown(confirmation)
            if (runCatching { context.startActivity(confirmation) }.isFailure) {
                viewModel.confirmationFailed(confirmation)
            }
        }
    }

    AppUpdaterApp(
        uiState = uiState,
        themeMode = themeMode,
        snackbarHostState = snackbarHostState,
        onRefresh = viewModel::refresh,
        onPickBundle = onPickBundle,
        onApkMirror = { url ->
            val opened = if (television) {
                openUrl(context, url)
            } else {
                openCustomTab(context, url, themeMode, toolbarColor) || openUrl(context, url)
            }
            if (!opened) transientMessage = noBrowser
        },
        onPlay = updateFromPlay,
        onPlayAll = updateAllFromPlay,
        onCancelPlay = viewModel::cancelPlayUpdate,
        onCancelAllPlay = viewModel::cancelAllPlayUpdates,
        onIgnore = { packageName, appName ->
            viewModel.ignorePackage(packageName)
            ignoredNotice = packageName to appName
        },
        onUnignore = viewModel::unignorePackage,
        onIncludeDisabledAppsChange = viewModel::setIncludeDisabledApps,
        onThemeChange = viewModel::setThemeMode,
        selfUpdate = selfUpdate,
        onUpdateApp = updateApp,
        hasMessage = uiState.messages.isNotEmpty() || transientMessage != null || ignoredNotice != null,
        packages = packages,
        allFiles = allFiles,
        onAllFiles = allFilesSettings?.let { intent -> { val _ = runCatching { context.startActivity(intent) } } },
        onPackagesResume = onPackagesResume,
        onLoadPackages = viewModel::loadPackages,
        storageChanges = viewModel.storageChanges,
        onInstallPackage = viewModel::installBundle,
        modifier = modifier
    )
}

@Composable
internal fun AppUpdaterApp(
    uiState: AppUpdaterUiState,
    themeMode: ThemeMode,
    snackbarHostState: SnackbarHostState,
    onRefresh: () -> Unit,
    onPickBundle: ((() -> Unit) -> Unit)?,
    onApkMirror: (String) -> Unit,
    onPlay: (AppUpdateInfo) -> Unit,
    onIncludeDisabledAppsChange: (Boolean) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    selfUpdate: SelfUpdate,
    onUpdateApp: () -> Unit,
    modifier: Modifier = Modifier,
    onPlayAll: () -> Unit = {},
    onCancelPlay: (String) -> Unit = {},
    onCancelAllPlay: () -> Unit = {},
    onIgnore: (String, String) -> Unit = { _, _ -> },
    onUnignore: (String) -> Unit = {},
    hasMessage: Boolean = false,
    packages: List<PackageFile>? = emptyList(),
    allFiles: Boolean = true,
    onAllFiles: (() -> Unit)? = null,
    onPackagesResume: () -> Unit = {},
    onLoadPackages: () -> Unit = {},
    storageChanges: Flow<Unit> = emptyFlow(),
    onInstallPackage: (Uri) -> Unit = {},
    television: Boolean = isTelevision()
) {
    val backStack = rememberSerializable(serializer = serializer()) { NavBackStack<Screen>(Screen.Updates) }
    val updatesListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val packagesListState = rememberLazyListState()
    val ignoredListState = rememberLazyListState()
    val updatesBarState = rememberTopAppBarState()
    val settingsBarState = rememberTopAppBarState()
    val packagesBarState = rememberTopAppBarState()
    val ignoredBarState = rememberTopAppBarState()
    val updatesFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val packagesFocus = remember { FocusRequester() }
    val ignoredFocus = remember { FocusRequester() }
    val updatesTopBarFocus = remember { FocusRequester() }
    val ignoredBackFocus = remember { FocusRequester() }
    val snackbarFocus = remember { FocusRequester() }
    var themeDialog by rememberSaveable { mutableStateOf(false) }
    val resources = LocalResources.current

    LaunchedEffect(selfUpdate, hasMessage) {
        if (hasMessage || selfUpdate == SelfUpdate.Idle) return@LaunchedEffect
        val result = when (selfUpdate) {
            SelfUpdate.Available -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_available),
                actionLabel = resources.getString(R.string.self_update_action),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Downloading -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_downloading),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Installing -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_installing),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Failed -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_failed),
                actionLabel = resources.getString(R.string.try_again),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Idle -> return@LaunchedEffect
        }
        if (result == SnackbarResult.ActionPerformed) onUpdateApp()
    }

    val updates = remember(uiState.installedApps, uiState.updates) {
        val installedByPackage = uiState.installedApps.associateBy(InstalledApp::packageName)
        uiState.updates.mapNotNull { update ->
            installedByPackage[update.packageName]?.let { it to update }
        }
    }
    val ignoredApps = remember(uiState.installedApps, uiState.ignoredPackages) {
        uiState.installedApps.filter { it.packageName in uiState.ignoredPackages }
    }

    val goBack: () -> Unit = {
        if (backStack.size > 1) {
            val _ = backStack.removeLastOrNull()
        }
    }
    val pop: (Screen) -> Unit = { screen ->
        if (backStack.lastOrNull() == screen) goBack()
    }
    val openSettings: () -> Unit = {
        if (backStack.last() != Screen.Settings) backStack.add(Screen.Settings)
    }
    val openPackages: () -> Unit = {
        if (backStack.last() != Screen.Packages) backStack.add(Screen.Packages)
    }
    val openIgnoredApps: () -> Unit = {
        if (backStack.last() != Screen.IgnoredApps) backStack.add(Screen.IgnoredApps)
    }
    val selectTvTab: (Screen) -> Unit = { screen ->
        if (backStack.last() != screen) {
            backStack.subList(1, backStack.size).clear()
            if (screen != Screen.Updates) backStack.add(screen)
        }
    }
    val pickBundle: () -> Unit = {
        if (onPickBundle != null) onPickBundle(openPackages) else openPackages()
    }

    if (television) {
        TvAppUpdaterShell(
            backStack = backStack,
            updatesListState = updatesListState,
            packagesListState = packagesListState,
            settingsListState = settingsListState,
            ignoredListState = ignoredListState,
            updatesFocus = updatesFocus,
            packagesFocus = packagesFocus,
            settingsFocus = settingsFocus,
            ignoredFocus = ignoredFocus,
            ignoredBackFocus = ignoredBackFocus,
            snackbarFocus = snackbarFocus,
            uiState = uiState,
            updates = updates,
            ignoredApps = ignoredApps,
            packages = packages,
            allFiles = allFiles,
            onAllFiles = onAllFiles,
            storageChanges = storageChanges,
            themeMode = themeMode,
            snackbarHostState = snackbarHostState,
            onSelectTab = selectTvTab,
            onOpenIgnoredApps = openIgnoredApps,
            onBack = goBack,
            onRefresh = onRefresh,
            onApkMirror = onApkMirror,
            onPlay = onPlay,
            onPlayAll = onPlayAll,
            onCancelPlay = onCancelPlay,
            onCancelAllPlay = onCancelAllPlay,
            onIgnore = onIgnore,
            onUnignore = onUnignore,
            onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
            onTheme = { themeDialog = true },
            onPackagesResume = onPackagesResume,
            onLoadPackages = onLoadPackages,
            onInstallPackage = { uri ->
                selectTvTab(Screen.Updates)
                onInstallPackage(uri)
            },
            modifier = modifier
        )
    } else {
        MobileAppUpdaterShell(
            backStack = backStack,
            updatesListState = updatesListState,
            packagesListState = packagesListState,
            settingsListState = settingsListState,
            ignoredListState = ignoredListState,
            updatesBarState = updatesBarState,
            packagesBarState = packagesBarState,
            settingsBarState = settingsBarState,
            ignoredBarState = ignoredBarState,
            updatesFocus = updatesFocus,
            packagesFocus = packagesFocus,
            settingsFocus = settingsFocus,
            ignoredFocus = ignoredFocus,
            updatesTopBarFocus = updatesTopBarFocus,
            ignoredBackFocus = ignoredBackFocus,
            snackbarFocus = snackbarFocus,
            uiState = uiState,
            updates = updates,
            ignoredApps = ignoredApps,
            packages = packages,
            allFiles = allFiles,
            onAllFiles = onAllFiles,
            storageChanges = storageChanges,
            themeMode = themeMode,
            snackbarHostState = snackbarHostState,
            onOpenSettings = openSettings,
            onOpenIgnoredApps = openIgnoredApps,
            onPickBundle = pickBundle,
            onPop = pop,
            onBack = goBack,
            onRefresh = onRefresh,
            onApkMirror = onApkMirror,
            onPlay = onPlay,
            onPlayAll = onPlayAll,
            onCancelPlay = onCancelPlay,
            onCancelAllPlay = onCancelAllPlay,
            onIgnore = onIgnore,
            onUnignore = onUnignore,
            onIncludeDisabledAppsChange = onIncludeDisabledAppsChange,
            onTheme = { themeDialog = true },
            onPackagesResume = onPackagesResume,
            onLoadPackages = onLoadPackages,
            onInstallPackage = onInstallPackage,
            modifier = modifier
        )
    }

    if (themeDialog) {
        ThemeDialog(
            current = themeMode,
            television = television,
            onDismiss = { themeDialog = false },
            onSelect = onThemeChange
        )
    }
}

internal fun InstallEvent.text(resources: Resources): String = when (this) {
    is InstallEvent.Installed -> resources.getString(R.string.app_installed, appName)
    is InstallEvent.Finished -> resources.getString(R.string.update_installed, appName)
    is InstallEvent.FinishedFromPlay -> resources.getString(
        R.string.update_installed_play,
        appName,
        displayVersion(versionName, resources.getString(R.string.version_number))
    )
    is InstallEvent.Failed -> failure.text(resources)
}

internal fun InstallEvent.FinishedFromPlay.latestOnPlay(resources: Resources): String =
    resources.getString(R.string.latest_on_play, displayVersion(versionName, resources.getString(R.string.version_number)))

private fun Failure.text(resources: Resources): String = when (this) {
    Failure.Blocked -> resources.getString(R.string.install_failed_blocked)
    Failure.Conflict -> resources.getString(R.string.install_failed_conflict)
    Failure.Incompatible -> resources.getString(R.string.install_failed_incompatible)
    Failure.Invalid -> resources.getString(R.string.install_failed_invalid)
    Failure.Storage -> resources.getString(R.string.install_failed_storage)
    Failure.NotInstalled -> resources.getString(R.string.install_failed)
    Failure.BadFile -> resources.getString(R.string.install_failed_file)
    is Failure.MissingLibrary -> resources.getString(R.string.install_failed_library, library)
    Failure.NotOffered -> resources.getString(R.string.play_not_offered)
    Failure.PlayUnavailable -> resources.getString(R.string.play_unavailable)
    Failure.PlayUnreachable -> resources.getString(R.string.play_unreachable)
    Failure.Unverified -> resources.getString(R.string.play_unverified)
}

internal fun ScanProblem.text(resources: Resources): String = when (this) {
    ScanProblem.Offline -> resources.getString(R.string.check_offline)
    ScanProblem.ApkMirror -> resources.getString(R.string.apkmirror_failed)
    ScanProblem.ApkMirrorPartial -> resources.getString(R.string.apkmirror_partial)
    is ScanProblem.Play -> failure.text(resources)
    is ScanProblem.PlayUnchecked -> resources.getQuantityString(R.plurals.play_unchecked, apps.size, apps.joinToString())
}

internal fun displayVersion(name: String, numberFormat: String): String {
    val version = if (name.length > 1 && name[0].lowercaseChar() == 'v' && name[1].isDigit()) name.substring(1) else name
    return if (version.firstOrNull()?.isDigit() == true) numberFormat.format(version) else version
}

private fun needsNotificationCheck(context: Context, activity: Activity?): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false

private fun consumeNotificationPrompt(context: Context): Boolean {
    val marker = File(context.noBackupFilesDir, NOTIFICATION_ASKED_MARKER)
    if (marker.exists()) return false
    val _ = runCatching {
        marker.parentFile?.mkdirs()
        marker.createNewFile()
    }
    return true
}

private fun openUrl(context: Context, url: String, packageName: String? = null): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(packageName))
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun openCustomTab(context: Context, url: String, themeMode: ThemeMode, toolbarColor: Int): Boolean = try {
    val colorScheme = when (themeMode) {
        ThemeMode.System -> CustomTabsIntent.COLOR_SCHEME_SYSTEM
        ThemeMode.Light -> CustomTabsIntent.COLOR_SCHEME_LIGHT
        ThemeMode.Dark -> CustomTabsIntent.COLOR_SCHEME_DARK
    }
    val colors = CustomTabColorSchemeParams.Builder()
        .setToolbarColor(toolbarColor)
        .build()
    CustomTabsIntent.Builder()
        .setColorScheme(colorScheme)
        .setDefaultColorSchemeParams(colors)
        .setShowTitle(true)
        .build()
        .launchUrl(context, url.toUri())
    true
} catch (_: ActivityNotFoundException) {
    false
}
