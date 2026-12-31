package com.vasilispngs.appupdater.ui

import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayVersion
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import com.vasilispngs.appupdater.data.repository.ScanProblem
import com.vasilispngs.appupdater.ui.theme.AppUpdaterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AppUpdaterBehaviorTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun updatesListTriggersPlayApkMirrorUpdateAllAndIgnore() {
        val chrome = entry("Chrome", play = false)
        val firefox = entry("Firefox", play = true)
        val signal = entry("Signal", play = true)
        var played: String? = null
        var openedUrl: String? = null
        var playAllCount = 0
        var ignored: Pair<String, String>? = null

        compose.setContent {
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(chrome, firefox, signal),
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = { openedUrl = it },
                    onPlay = { played = it.packageName },
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {},
                    onPlayAll = { playAllCount++ },
                    onIgnore = { pkg, name -> ignored = pkg to name }
                )
            }
        }

        compose.onNodeWithText(string(R.string.update_all)).activate()
        assertEquals(1, playAllCount)

        scrollToIfScrollable(hasText("Firefox") or hasAnyDescendant(hasText("Firefox")))
        compose.onNode(hasContentDescription("Firefox") and hasText(string(R.string.source_play))).activate()
        assertEquals(firefox.first.packageName, played)

        val chromeApkMirror = compose.activity.getString(R.string.update_app_source, "Chrome", string(R.string.source_apkmirror))
        scrollToIfScrollable(hasText("Chrome") or hasAnyDescendant(hasText("Chrome")))
        compose.onNodeWithContentDescription(chromeApkMirror).activate()
        assertEquals(chrome.second.apkMirrorUrl, openedUrl)

        val ignoreSignal = compose.activity.getString(R.string.ignore_app, "Signal")
        scrollToIfScrollable(hasText("Signal") or hasAnyDescendant(hasText("Signal")))
        compose.onNodeWithContentDescription(ignoreSignal).activate()
        assertEquals(signal.first.packageName to "Signal", ignored)
    }

    @Test
    fun settingsTogglesDisabledAppsChangesThemeAndUnignoresApp() {
        val chrome = entry("Chrome", play = false)
        var includeDisabled by mutableStateOf(false)
        var theme by mutableStateOf(ThemeMode.System)
        var unignored: String? = null

        compose.setContent {
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(chrome, ignoredPackages = setOf(chrome.first.packageName), includeDisabledApps = includeDisabled),
                    themeMode = theme,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = { includeDisabled = it },
                    onThemeChange = { theme = it },
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {},
                    onUnignore = { unignored = it }
                )
            }
        }

        openTab(R.string.settings)
        compose.onNodeWithText(string(R.string.disabled_apps)).activate()
        assertTrue(includeDisabled)

        scrollToIfScrollable(hasText(string(R.string.theme)))
        compose.onNodeWithText(string(R.string.theme)).activate()
        compose.onNodeWithText(string(R.string.theme_dark)).activate()
        compose.onNodeWithText(string(R.string.ok)).activate()
        assertEquals(ThemeMode.Dark, theme)

        scrollToIfScrollable(hasText(string(R.string.ignored_apps)))
        compose.onNodeWithText(string(R.string.ignored_apps)).activate()
        compose.onNodeWithContentDescription(
            compose.activity.getString(R.string.unignore_app, chrome.first.packageName)
        ).activate()
        assertEquals(chrome.first.packageName, unignored)
    }

    @Test
    fun emptyIgnoredAppsDisablesScrolling() {
        compose.setContent {
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(),
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {}
                )
            }
        }

        openTab(R.string.settings)
        scrollToIfScrollable(hasText(string(R.string.ignored_apps)))
        compose.onNodeWithText(string(R.string.ignored_apps)).activate()
        compose.waitForIdle()
        compose.onNode(hasVerticalScrollAction()).assertDoesNotExist()
    }

    private fun isTvDevice(): Boolean =
        compose.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    private fun hasVerticalScrollAction(): SemanticsMatcher =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasScrollAction()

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

    private fun scrollToIfScrollable(matcher: SemanticsMatcher) {
        val verticalScroll = hasVerticalScrollAction()
        if (compose.onAllNodes(verticalScroll).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(verticalScroll).performScrollToNode(matcher)
        }
    }

    @Test
    fun selfUpdateSnackbarActionTriggersUpdateApp() {
        var triggered = 0

        compose.setContent {
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(),
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Available,
                    onUpdateApp = { triggered++ }
                )
            }
        }

        compose.onNodeWithText(string(R.string.self_update_available)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.self_update_action)).activate()
        assertEquals(1, triggered)
    }

    @Test
    fun dpadNavigationTraversesUpdatesAndSettings() {
        val chrome = entry("Chrome", play = false)
        var theme by mutableStateOf(ThemeMode.System)

        compose.setContent {
            val inputModeManager = LocalInputModeManager.current
            LaunchedEffect(Unit) {
                inputModeManager.requestInputMode(InputMode.Keyboard)
            }
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(chrome),
                    themeMode = theme,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = { theme = it },
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {}
                )
            }
        }

        compose.waitForIdle()
        compose.onNode(isFocused()).assertIsDisplayed()
        openTab(R.string.settings)
        compose.waitForIdle()
        compose.onNode(isFocused()).assertIsDisplayed()
        compose.onNode(isFocused()).performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
        }
        compose.waitForIdle()
        compose.onNode(isFocused()).assertIsDisplayed()
    }

    @Test
    fun initialScanCompletionOnKeyboardDoesNotPullToRefresh() {
        val chrome = entry("Chrome", play = false)
        var uiState by mutableStateOf(AppUpdaterUiState(scanning = true, loaded = false))

        compose.setContent {
            val inputModeManager = LocalInputModeManager.current
            LaunchedEffect(Unit) {
                inputModeManager.requestInputMode(InputMode.Keyboard)
            }
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = uiState,
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {}
                )
            }
        }

        compose.waitForIdle()
        uiState = loaded(chrome)
        compose.waitForIdle()

        compose.onNode(isFocused()).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertCountEquals(0)
    }

    @Test
    fun offlineErrorAndAllFilesAccessCopyAdaptToDevice() {
        var onAllFiles by mutableStateOf<(() -> Unit)?>(value = {})

        compose.setContent {
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(problems = listOf(ScanProblem.Offline)),
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {},
                    allFiles = false,
                    onAllFiles = onAllFiles
                )
            }
        }

        compose.onNodeWithText(string(R.string.check_failed)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.check_offline)).assertIsDisplayed()

        openTab(R.string.install_bundle)
        compose.onNodeWithText(string(R.string.all_files_access_description)).assertIsDisplayed()

        onAllFiles = null
        compose.waitForIdle()
        compose.onNodeWithText("adb shell", substring = true).assertIsDisplayed()
    }

    @Test
    fun tvTabNavigationAndTwoColumnUpdatesWork() {
        val firefox = entry("Firefox", play = true)
        val signal = entry("Signal", play = true)
        var refreshCount = 0
        var playAllCount = 0

        compose.setContent {
            val inputModeManager = LocalInputModeManager.current
            LaunchedEffect(Unit) {
                inputModeManager.requestInputMode(InputMode.Keyboard)
            }
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = loaded(firefox, signal),
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = { refreshCount++ },
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = {},
                    selfUpdate = SelfUpdate.Idle,
                    onUpdateApp = {},
                    onPlayAll = { playAllCount++ },
                    television = true
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.update_all)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, playAllCount)
        compose.onNodeWithText(string(R.string.refresh)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(1, refreshCount)

        compose.onNode(hasText(string(R.string.install_bundle)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.no_packages)).assertIsDisplayed()

        compose.onNode(hasText(string(R.string.settings)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.disabled_apps)).assertIsDisplayed()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithText("Firefox").assertIsDisplayed()

        compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionUp) }
        compose.waitForIdle()
        compose.onNodeWithText("Firefox").assertIsDisplayed()
        compose.onNodeWithText(string(R.string.disabled_apps)).assertDoesNotExist()
    }

    @Test
    fun tvInitialFocusFirstCardSnackbarAndThemeDialog() {
        val chrome = entry("Chrome", play = false)
        val firefox = entry("Firefox", play = true)
        val signal = entry("Signal", play = true)
        var uiState by mutableStateOf(loaded(chrome, firefox, signal))
        var selfUpdate by mutableStateOf<SelfUpdate>(SelfUpdate.Idle)
        var theme by mutableStateOf(ThemeMode.System)
        var updateAppCount = 0

        compose.setContent {
            val inputModeManager = LocalInputModeManager.current
            LaunchedEffect(Unit) {
                inputModeManager.requestInputMode(InputMode.Keyboard)
            }
            AppUpdaterTheme(darkTheme = true) {
                AppUpdaterScreen(
                    uiState = uiState,
                    themeMode = theme,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = {},
                    onPickBundle = null,
                    onApkMirror = {},
                    onPlay = {},
                    onIncludeDisabledAppsChange = {},
                    onThemeChange = { theme = it },
                    selfUpdate = selfUpdate,
                    onUpdateApp = { updateAppCount++ },
                    television = true
                )
            }
        }

        compose.waitForIdle()
        compose.onNodeWithText("Chrome").assertIsDisplayed()
        val chromeUpdate = compose.activity.getString(R.string.update_app_source, "Chrome", string(R.string.source_apkmirror))
        compose.onNode(hasContentDescription(chromeUpdate) and isFocused()).assertExists()

        uiState = loaded()
        selfUpdate = SelfUpdate.Available
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.self_update_available)).assertIsDisplayed()
        compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionDown) }
        compose.waitForIdle()
        compose.onNode(isFocused()).performKeyInput { pressKey(Key.DirectionCenter) }
        compose.waitForIdle()
        assertEquals(1, updateAppCount)

        compose.onNode(hasText(string(R.string.settings)) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.theme)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNode(hasText(string(R.string.theme_system)) and isFocused()).assertExists()
        compose.onNodeWithText(string(R.string.theme_dark)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText(string(R.string.ok)).performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(ThemeMode.Dark, theme)
    }

    private fun string(@StringRes id: Int): String = compose.activity.getString(id)

    private fun loaded(
        vararg entries: Pair<InstalledApp, AppUpdateInfo>,
        problems: List<ScanProblem> = emptyList(),
        ignoredPackages: Set<String> = emptySet(),
        includeDisabledApps: Boolean = false
    ) = AppUpdaterUiState(
        scanning = false,
        loaded = true,
        problems = problems,
        includeDisabledApps = includeDisabledApps,
        installedApps = entries.map { it.first },
        updates = entries.map { it.second }.filterNot { it.packageName in ignoredPackages },
        ignoredPackages = ignoredPackages
    )

    private fun entry(name: String, play: Boolean): Pair<InstalledApp, AppUpdateInfo> {
        val packageName = "com.example.${name.lowercase()}"
        return InstalledApp(packageName, "1.0", 100L, 26, emptySet(), emptySet(), emptySet(), true, false) to AppUpdateInfo(
            packageName = packageName,
            appName = name,
            newVersionName = "2.0",
            newVersionCode = 200L,
            publishedAt = null,
            apkMirrorUrl = "https://www.apkmirror.com/apk/$packageName/",
            playAvailable = play,
            playUpdate = if (play) PlayVersion("2.0", 200L) else null
        )
    }
}
