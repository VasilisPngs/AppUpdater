package com.vasilispngs.appupdater.ui

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vasilispngs.appupdater.AppUpdaterApplication
import com.vasilispngs.appupdater.data.AppPreferences
import com.vasilispngs.appupdater.data.AppUpdateInfo
import com.vasilispngs.appupdater.data.InstalledApp
import com.vasilispngs.appupdater.data.SelfUpdate
import com.vasilispngs.appupdater.data.SelfUpdater
import com.vasilispngs.appupdater.data.ThemeMode
import com.vasilispngs.appupdater.data.mergeScan
import com.vasilispngs.appupdater.data.offersFromApkMirror
import com.vasilispngs.appupdater.data.pending
import com.vasilispngs.appupdater.data.visible
import com.vasilispngs.appupdater.installer.InstallEvent
import com.vasilispngs.appupdater.installer.InstallRepository
import com.vasilispngs.appupdater.installer.InstallState
import com.vasilispngs.appupdater.installer.PackageFile
import com.vasilispngs.appupdater.installer.PackageFiles
import com.vasilispngs.appupdater.play.PlayInstall
import com.vasilispngs.appupdater.updates.AppUpdateRepository
import com.vasilispngs.appupdater.updates.ScanProblem
import com.vasilispngs.appupdater.updates.ScanStatus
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
    private var fullScanJob: Job? = null
    private var packagesJob: Job? = null
    private var rawUpdates: List<AppUpdateInfo> = emptyList()
    private var scannedPackages: Set<String> = emptySet()
    private val pendingAdditional = LinkedHashSet<String>()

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
                    val apps = state.value.installedApps.filterNot { it.packageName == packageName } + listOfNotNull(app)
                    rawUpdates = rawUpdates.pending(apps)
                    if (app == null) scannedPackages = scannedPackages - packageName
                    state.update { current ->
                        current.copy(
                            installedApps = apps,
                            updates = rawUpdates.visible(apps, current.includeDisabledApps, current.ignoredPackages)
                        )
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
                    refreshPackages()
                }
            }
        }
        viewModelScope.launch {
            var previousInclude: Boolean? = null
            var previousIgnored: Set<String>? = null
            combine(preferences.includeDisabledApps, preferences.ignoredPackages, ::Pair).collect { (include, ignored) ->
                val isInitial = previousInclude == null
                val includeEnabled = previousInclude == false && include
                val unignored = previousIgnored.orEmpty() - ignored
                previousInclude = include
                previousIgnored = ignored
                state.update { current ->
                    current.copy(
                        includeDisabledApps = include,
                        ignoredPackages = ignored,
                        updates = rawUpdates.visible(current.installedApps, include, ignored)
                    )
                }
                if (isInitial) {
                    scanForUpdates()
                } else {
                    val installed = state.value.installedApps
                    val missing = buildList {
                        unignored.forEach { packageName ->
                            val app = installed.firstOrNull { it.packageName == packageName }
                            if (app != null && (include || app.isEnabled) && packageName !in scannedPackages) {
                                add(packageName)
                            }
                        }
                        if (includeEnabled) {
                            installed.forEach { app ->
                                if (!app.isEnabled && app.packageName !in ignored && app.packageName !in scannedPackages) {
                                    add(app.packageName)
                                }
                            }
                        }
                    }
                    if (missing.isNotEmpty()) scanAdditional(missing)
                }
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

    private fun refreshPackages() {
        packagesJob?.cancel()
        packagesJob = viewModelScope.launch {
            availablePackages.value = packageFiles.list()
        }
    }

    private fun scanForUpdates() {
        pendingAdditional.clear()
        scanJob?.cancel()
        val job = viewModelScope.launch {
            state.update { it.copy(scanning = true) }
            val apps = refreshInstalledApps()
            val includeDisabledApps = state.value.includeDisabledApps
            val ignored = state.value.ignoredPackages
            val appsToCheck = apps.filter { (includeDisabledApps || it.isEnabled) && it.packageName !in ignored }

            val status = repository.scanForUpdates(appsToCheck)
            val found = when (status) {
                is ScanStatus.Success -> status.updates
                is ScanStatus.Error -> status.partialUpdates
            }
            val problems = (status as? ScanStatus.Error)?.problems.orEmpty()
            installedAppsLock.withLock {
                scannedPackages = if (status is ScanStatus.Success) {
                    appsToCheck.mapTo(HashSet()) { it.packageName }
                } else {
                    found.mapTo(HashSet()) { it.packageName }
                }
                rawUpdates = found.pending(state.value.installedApps)
                state.update { current ->
                    current.copy(
                        scanning = false,
                        loaded = true,
                        problems = problems,
                        updates = rawUpdates.visible(current.installedApps, current.includeDisabledApps, current.ignoredPackages)
                    )
                }
            }
        }
        scanJob = job
        fullScanJob = job
    }

    private fun scanAdditional(packageNames: Collection<String>) {
        pendingAdditional.addAll(packageNames)
        if (fullScanJob?.isActive == true) {
            scanForUpdates()
            return
        }
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            val targets = pendingAdditional.toSet()
            val includeDisabledApps = state.value.includeDisabledApps
            val ignored = state.value.ignoredPackages
            val appsToCheck = state.value.installedApps.filter {
                it.packageName in targets && (includeDisabledApps || it.isEnabled) && it.packageName !in ignored
            }
            if (appsToCheck.isEmpty()) {
                pendingAdditional.removeAll(targets)
                state.update { it.copy(scanning = false) }
                return@launch
            }
            state.update { it.copy(scanning = true) }
            val status = repository.scanForUpdates(appsToCheck)
            val checked = appsToCheck.mapTo(HashSet()) { it.packageName }
            val found = when (status) {
                is ScanStatus.Success -> status.updates
                is ScanStatus.Error -> status.partialUpdates
            }
            pendingAdditional.removeAll(targets)
            installedAppsLock.withLock {
                scannedPackages = scannedPackages + if (status is ScanStatus.Success) {
                    checked
                } else {
                    found.mapTo(HashSet()) { it.packageName }
                }
                rawUpdates = rawUpdates.mergeScan(checked, found).pending(state.value.installedApps)
                state.update { current ->
                    current.copy(
                        scanning = false,
                        loaded = true,
                        problems = if (status is ScanStatus.Error) (current.problems + status.problems).distinct() else current.problems,
                        updates = rawUpdates.visible(current.installedApps, current.includeDisabledApps, current.ignoredPackages)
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
                installedAppsLock.withLock {
                    rawUpdates.pending(state.value.installedApps).offersFromApkMirror(packageName, versionCode)
                }
            } else {
                val installed = repository.getInstalledApp(packageName)
                installed != null && repository.offersFromApkMirror(installed, versionCode)
            }
        }
    }

    fun updateFromPlay(update: AppUpdateInfo) = installs.updateFromPlay(update)

    fun updateFromPlay(packageName: String) {
        state.value.updates.firstOrNull { it.packageName == packageName }?.let(installs::updateFromPlay)
    }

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

    fun confirmationFailed(intent: Intent) = installs.confirmationFailed(intent)

    private suspend fun refreshInstalledApps(): List<InstalledApp> = installedAppsLock.withLock {
        val apps = repository.getInstalledApps()
        rawUpdates = rawUpdates.pending(apps)
        state.update { current ->
            current.copy(
                installedApps = apps,
                updates = rawUpdates.visible(apps, current.includeDisabledApps, current.ignoredPackages)
            )
        }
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
