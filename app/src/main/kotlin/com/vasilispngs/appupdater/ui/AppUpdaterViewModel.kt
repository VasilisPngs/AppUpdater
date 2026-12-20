package com.vasilispngs.appupdater.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vasilispngs.appupdater.AppUpdaterApplication
import com.vasilispngs.appupdater.data.installer.InstallRepository
import com.vasilispngs.appupdater.data.installer.PackageFile
import com.vasilispngs.appupdater.data.installer.PackageFiles
import com.vasilispngs.appupdater.data.installer.SelfUpdater
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.InstallEvent
import com.vasilispngs.appupdater.data.model.InstallState
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import com.vasilispngs.appupdater.data.preferences.AppPreferences
import com.vasilispngs.appupdater.data.repository.AppUpdateRepository
import com.vasilispngs.appupdater.data.repository.ScanProblem
import com.vasilispngs.appupdater.data.repository.ScanStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class UserMessage(val id: Long, val event: InstallEvent)

data class AppUpdaterUiState(
    val scanning: Boolean = true,
    val loaded: Boolean = false,
    val problems: List<ScanProblem> = emptyList(),
    val installedApps: List<InstalledApp> = emptyList(),
    val updates: List<AppUpdateInfo> = emptyList(),
    val includeDisabledApps: Boolean = false,
    val ignoredPackages: Set<String> = emptySet(),
    val installs: Map<String, InstallState> = emptyMap(),
    val playInstalls: Map<String, PlayInstall> = emptyMap(),
    val messages: List<UserMessage> = emptyList(),
    val confirmation: Intent? = null
)

class AppUpdaterViewModel(
    private val repository: AppUpdateRepository,
    private val installs: InstallRepository,
    private val preferences: AppPreferences,
    private val selfUpdater: SelfUpdater,
    private val packageFiles: PackageFiles
) : ViewModel() {
    private val state = MutableStateFlow(AppUpdaterUiState())
    private val availablePackages = MutableStateFlow<List<PackageFile>?>(null)
    private val installedAppsLock = Mutex()
    private var started = false
    private var nextMessageId = 0L
    private var scanJob: Job? = null
    private var packagesJob: Job? = null

    val uiState: StateFlow<AppUpdaterUiState> =
        combine(state, installs.bundles, installs.play, installs.confirmation) { state, bundles, play, confirmation ->
            state.copy(installs = bundles, playInstalls = play, confirmation = confirmation)
        }
            .onStart { start() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppUpdaterUiState())

    val selfUpdate: StateFlow<SelfUpdate> = selfUpdater.status

    val packages: StateFlow<List<PackageFile>?> = availablePackages.asStateFlow()

    val storageChanges = packageFiles.storageChanges

    val themeMode: StateFlow<ThemeMode?> = preferences.themeMode
        .onStart { preferences.restoreThemeMode() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    private fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            repository.packageChanges.collect { packageName ->
                AppIconCache.evict(packageName)
                val uninstalledIgnored = installedAppsLock.withLock {
                    val app = repository.getInstalledApp(packageName)
                    state.update { current ->
                        val apps = current.installedApps.filterNot { it.packageName == packageName } + listOfNotNull(app)
                        current.copy(installedApps = apps, updates = current.updates.pending(apps))
                    }
                    app == null && packageName in state.value.ignoredPackages
                }
                if (uninstalledIgnored) preferences.unignorePackage(packageName)
            }
        }
        viewModelScope.launch {
            installs.results.collect { event ->
                val message = UserMessage(nextMessageId++, event)
                state.update { it.copy(messages = it.messages + message) }
                if (availablePackages.value != null && (event is InstallEvent.Installed || event is InstallEvent.Finished)) {
                    availablePackages.value = packageFiles.list()
                }
            }
        }
        viewModelScope.launch {
            var previousInclude: Boolean? = null
            var previousIgnored: Set<String>? = null
            combine(preferences.includeDisabledApps, preferences.ignoredPackages, ::Pair).collect { (include, ignored) ->
                val unignoredInstalled = previousIgnored.orEmpty().any { packageName ->
                    packageName !in ignored && state.value.installedApps.any { it.packageName == packageName }
                }
                val shouldScan = previousInclude == null || include != previousInclude || unignoredInstalled
                previousInclude = include
                previousIgnored = ignored
                state.update { current ->
                    current.copy(
                        includeDisabledApps = include,
                        ignoredPackages = ignored,
                        updates = current.updates.filterNot { it.packageName in ignored }
                    )
                }
                if (shouldScan) scanForUpdates()
            }
        }
    }

    fun refresh() {
        selfUpdater.check()
        if (!state.value.scanning) scanForUpdates()
    }

    fun loadPackages() {
        packagesJob?.cancel()
        packagesJob = viewModelScope.launch {
            availablePackages.value = null
            availablePackages.value = packageFiles.list()
        }
    }

    private fun scanForUpdates() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            state.update { it.copy(scanning = true) }
            val apps = refreshInstalledApps()
            val includeDisabledApps = state.value.includeDisabledApps
            val ignored = state.value.ignoredPackages
            val appsToCheck = apps.filter { (includeDisabledApps || it.isEnabled) && it.packageName !in ignored }

            val status = repository.scanForUpdates(appsToCheck)
            state.update { current ->
                when (status) {
                    is ScanStatus.Success -> current.copy(
                        scanning = false,
                        loaded = true,
                        problems = emptyList(),
                        updates = status.updates.pending(current.installedApps).filterNot { it.packageName in current.ignoredPackages }
                    )
                    is ScanStatus.Error -> current.copy(
                        scanning = false,
                        loaded = true,
                        problems = status.problems,
                        updates = status.partialUpdates.pending(current.installedApps).filterNot { it.packageName in current.ignoredPackages }
                    )
                }
            }
        }
    }

    fun installBundle(uri: Uri) = installs.installBundle(uri)

    fun openBundle(uri: Uri) {
        start()
        installs.installBundle(uri) { packageName, versionCode ->
            val current = state.value
            if (current.loaded) {
                current.updates.offersFromApkMirror(packageName, versionCode)
            } else {
                val installed = repository.getInstalledApp(packageName)?.takeIf { it.versionCode < versionCode }
                if (installed == null) {
                    false
                } else {
                    when (val status = repository.scanForUpdates(listOf(installed))) {
                        is ScanStatus.Success -> status.updates
                        is ScanStatus.Error -> status.partialUpdates
                    }.offersFromApkMirror(packageName, versionCode)
                }
            }
        }
    }

    fun updateFromPlay(update: AppUpdateInfo) = installs.updateFromPlay(update)

    fun updateAllFromPlay() {
        state.value.updates
            .filter { it.playUpdate?.paid == false }
            .forEach(installs::updateFromPlay)
    }

    fun cancelPlayUpdate(packageName: String) = installs.cancelPlayUpdate(packageName)

    fun cancelAllPlayUpdates() = installs.cancelAllPlayUpdates()

    fun ignorePackage(packageName: String) {
        viewModelScope.launch { preferences.ignorePackage(packageName) }
    }

    fun unignorePackage(packageName: String) {
        viewModelScope.launch { preferences.unignorePackage(packageName) }
    }

    fun setIncludeDisabledApps(include: Boolean) {
        if (state.value.includeDisabledApps == include) return
        viewModelScope.launch { preferences.setIncludeDisabledApps(include) }
    }

    fun checkSelfUpdate() = selfUpdater.check()

    fun updateApp() = selfUpdater.update()

    fun setThemeMode(mode: ThemeMode) {
        if (themeMode.value == mode) return
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun messageShown(id: Long) {
        state.update { current -> current.copy(messages = current.messages.filterNot { it.id == id }) }
    }

    fun confirmationShown(intent: Intent) = installs.confirmationShown(intent)

    private suspend fun refreshInstalledApps(): List<InstalledApp> = installedAppsLock.withLock {
        val apps = repository.getInstalledApps()
        state.update { current -> current.copy(installedApps = apps, updates = current.updates.pending(apps)) }
        apps
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as AppUpdaterApplication).container
                AppUpdaterViewModel(container.updates, container.installs, container.preferences, container.selfUpdater, container.packages)
            }
        }
    }
}

internal fun List<AppUpdateInfo>.pending(apps: List<InstalledApp>): List<AppUpdateInfo> {
    val versions = apps.associate { it.packageName to it.versionCode }
    return mapNotNull { update ->
        val installed = versions[update.packageName] ?: return@mapNotNull null
        if (update.newVersionCode <= installed) return@mapNotNull null
        val play = update.playUpdate?.takeIf { it.code > installed }
        if (play == null && update.apkMirrorUrl == null) return@mapNotNull null
        if (play == update.playUpdate) update else update.copy(playUpdate = play)
    }
}

internal fun List<AppUpdateInfo>.offersFromApkMirror(packageName: String, versionCode: Long): Boolean =
    any { it.packageName == packageName && it.apkMirrorUrl != null && it.newVersionCode == versionCode }
