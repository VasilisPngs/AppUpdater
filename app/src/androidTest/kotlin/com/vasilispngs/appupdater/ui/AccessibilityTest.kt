package com.vasilispngs.appupdater.ui

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.installer.PackageFile
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.PlayVersion
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import com.vasilispngs.appupdater.data.repository.ScanProblem
import com.vasilispngs.appupdater.ui.theme.AppUpdaterTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

class AccessibilityTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var dark by mutableStateOf(false)

    @Before
    fun enableAccessibilityChecks() {
        compose.enableAccessibilityChecks()
    }

    @Test
    fun updates() = check("updates", loaded(entry("Chrome"), entry("Firefox", play = true), entry("Signal", play = true)))

    @Test
    fun googlePlayDownload() {
        val firefox = entry("Firefox", play = true)
        val signal = entry("Signal", play = true)
        check(
            "google_play_download",
            loaded(
                firefox,
                signal,
                playInstalls = mapOf(
                    firefox.first.packageName to PlayInstall(DOWNLOADED),
                    signal.first.packageName to PlayInstall(null)
                )
            )
        )
    }

    @Test
    fun firstCheck() = check("first_check", AppUpdaterUiState(scanning = true, loaded = false))

    @Test
    fun upToDate() = check("up_to_date", loaded())

    @Test
    fun failedCheck() = check(
        "failed_check",
        loaded(
            problems = listOf(
                ScanProblem.ApkMirror,
                ScanProblem.Play(Failure.PlayUnreachable)
            )
        )
    )

    @Test
    fun settings() {
        val chrome = entry("Chrome")
        show(loaded(chrome, ignoredPackages = setOf(chrome.first.packageName)), SelfUpdate.Idle)

        openTab(R.string.settings)
        checkLightAndDark("settings")
        compose.onNodeWithText(string(R.string.ignored_apps)).activate()
        checkLightAndDark("settings_ignored")
        compose.onNodeWithContentDescription(string(R.string.back)).activate()
        val verticalScroll = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollAction()
        if (compose.onAllNodes(verticalScroll).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(verticalScroll).performScrollToNode(hasText(string(R.string.theme)))
        }
        compose.onNodeWithText(string(R.string.theme)).activate()
        checkLightAndDark("settings_theme")
    }

    @Test
    fun appUpdateAvailable() {
        show(loaded(), SelfUpdate.Available)
        checkLightAndDark("app_update_available")
    }

    @Test
    fun packages() {
        show(
            loaded(),
            SelfUpdate.Idle,
            packages = listOf(
                PackageFile("YouTube.apkm", "file:///storage/emulated/0/Download/YouTube.apkm".toUri(), 45_000_000L, 1_000L, "Downloads"),
                PackageFile("App.xapk", "file:///storage/usb/App.xapk".toUri(), 12_000_000L, 900L, "USB")
            )
        )

        openTab(R.string.install_bundle)
        checkLightAndDark("packages")
    }

    @Test
    fun packagesAllFilesAccess() {
        show(loaded(), SelfUpdate.Idle, allFiles = false)

        openTab(R.string.install_bundle)
        checkLightAndDark("packages_all_files_access")
    }

    @Test
    fun packagesLoading() {
        show(loaded(), SelfUpdate.Idle, packages = null)

        openTab(R.string.install_bundle)
        checkLightAndDark("packages_loading")
    }

    private fun isTvDevice(): Boolean =
        compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private fun SemanticsNodeInteraction.activate(): SemanticsNodeInteraction {
        if (isTvDevice()) {
            performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        } else {
            performClick()
        }
        return this
    }

    private fun openTab(@StringRes labelRes: Int) {
        val label = string(labelRes)
        if (isTvDevice()) {
            compose.onNode(hasText(label) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        } else {
            compose.onNodeWithContentDescription(label).performClick()
        }
    }

    private fun check(name: String, state: AppUpdaterUiState) {
        show(state, SelfUpdate.Idle)
        checkLightAndDark(name)
    }

    private fun checkLightAndDark(name: String) {
        applyTheme(false)
        compose.onRoot().tryPerformAccessibilityChecks()
        screenshot("${name}_light")
        applyTheme(true)
        compose.onRoot().tryPerformAccessibilityChecks()
        screenshot("${name}_dark")
    }

    private fun applyTheme(darkTheme: Boolean) {
        dark = darkTheme
        compose.runOnUiThread {
            WindowCompat.getInsetsController(compose.activity.window, compose.activity.window.decorView).run {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dir = File(
            InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
                ?: "/sdcard/Android/media/${instrumentation.targetContext.packageName}/additional_test_output"
        )
        check(dir.exists() || dir.mkdirs())
        compose.waitForIdle()
        SystemClock.sleep(100)
        val bitmap = instrumentation.uiAutomation.takeScreenshot() ?: return
        try {
            check(File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
        } finally {
            bitmap.recycle()
        }
    }

    private fun show(
        state: AppUpdaterUiState,
        selfUpdate: SelfUpdate,
        packages: List<PackageFile>? = emptyList(),
        allFiles: Boolean = true
    ) {
        compose.setContent {
            AppUpdaterTheme(darkTheme = dark) {
                AppUpdaterScreen(
                    uiState = state,
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = selfUpdate,
                    onUpdateApp = {},
                    packages = packages,
                    allFiles = allFiles
                )
            }
        }
    }

    private fun string(@StringRes id: Int): String = compose.activity.getString(id)

    private fun loaded(
        vararg entries: Pair<InstalledApp, AppUpdateInfo>,
        problems: List<ScanProblem> = emptyList(),
        playInstalls: Map<String, PlayInstall> = emptyMap(),
        ignoredPackages: Set<String> = emptySet()
    ) = AppUpdaterUiState(
        scanning = false,
        loaded = true,
        problems = problems,
        installedApps = entries.map { it.first },
        updates = entries.map { it.second }.filterNot { it.packageName in ignoredPackages },
        ignoredPackages = ignoredPackages,
        playInstalls = playInstalls
    )

    private fun entry(name: String, play: Boolean = false): Pair<InstalledApp, AppUpdateInfo> {
        val packageName = "com.example.${name.lowercase()}"
        return InstalledApp(packageName, "1.0", INSTALLED_CODE, 26, emptySet(), emptySet(), emptySet(), true, false) to AppUpdateInfo(
            packageName = packageName,
            appName = name,
            newVersionName = "2.0",
            newVersionCode = LATEST_CODE,
            publishedAt = null,
            apkMirrorUrl = "https://www.apkmirror.com/apk/$packageName/",
            playAvailable = play,
            playUpdate = if (play) PlayVersion("2.0", LATEST_CODE) else null
        )
    }

    private companion object {
        const val INSTALLED_CODE = 100L
        const val LATEST_CODE = 200L
        const val DOWNLOADED = 0.42f
    }
}
