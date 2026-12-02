package com.vasilispngs.appupdater.ui

import android.content.pm.PackageManager
import android.view.View
import android.view.WindowManager
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.annotation.StringRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.get
import androidx.test.platform.app.InstrumentationRegistry
import androidx.window.core.layout.WindowSizeClass
import com.vasilispngs.appupdater.R
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.ErrorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstallState
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.PlayInstall
import com.vasilispngs.appupdater.data.model.PlayVersion
import com.vasilispngs.appupdater.data.model.SelfUpdate
import com.vasilispngs.appupdater.data.model.ThemeMode
import com.vasilispngs.appupdater.data.repository.ScanProblem
import com.vasilispngs.appupdater.ui.theme.AppUpdaterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.text.NumberFormat

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppUpdaterScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()
    private var state by mutableStateOf(AppUpdaterUiState())
    private val played = mutableListOf<AppUpdateInfo>()
    private val opened = mutableListOf<String>()
    private val themes = mutableListOf<ThemeMode>()
    private val disabledApps = mutableListOf<Boolean>()
    private var selfUpdate by mutableStateOf<SelfUpdate>(SelfUpdate.Idle)
    private var appUpdates = 0
    private var refreshes = 0
    private var bundlePicks = 0
    private lateinit var backDispatcher: OnBackPressedDispatcher

    @Test
    fun `shows each update with its installed and latest versions`() {
        show(loaded(entry("Chrome", current = "141.0", latest = "142.0")))

        compose.onNodeWithText("Chrome").assertIsDisplayed()
        compose.onNodeWithText("Current: v141.0 ($INSTALLED_CODE)").assertIsDisplayed()
        compose.onNodeWithText("Latest: v142.0 ($LATEST_CODE)").assertIsDisplayed()
    }

    @Test
    fun `shows a version name that does not start with a number without a v prefix`() {
        show(loaded(entry("Poweramp", current = "build-984-bundle-play", latest = "build-985-bundle-play")))

        compose.onNodeWithText("Current: build-984-bundle-play ($INSTALLED_CODE)").assertIsDisplayed()
        compose.onNodeWithText("Latest: build-985-bundle-play ($LATEST_CODE)").assertIsDisplayed()
    }

    @Test
    fun `updates from Google Play with its button`() {
        val firefox = entry("Firefox", play = true, apkMirror = false)
        show(loaded(firefox))

        compose.onNodeWithContentDescription(string(R.string.source_play)).performClick()

        assertEquals(listOf(firefox.second), played)
    }

    @Test
    fun `opens the APKMirror release with its button`() {
        val chrome = entry("Chrome")
        show(loaded(chrome))

        compose.onNodeWithContentDescription(string(R.string.source_apkmirror)).performClick()

        assertEquals(listOf(chrome.second.apkMirrorUrl), opened)
    }

    @Test
    fun `shows a Google Play download and holds both buttons`() {
        val firefox = entry("Firefox", play = true)
        show(loaded(firefox, playInstalls = mapOf(firefox.first.packageName to PlayInstall(DOWNLOADED))))

        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(DOWNLOADED, 0f..1f))).assertExists()
        compose.onNodeWithText(NumberFormat.getPercentInstance().format(DOWNLOADED)).assertIsDisplayed()
        compose.onNodeWithContentDescription(string(R.string.source_apkmirror)).assertIsNotEnabled()
        compose.onNodeWithContentDescription(string(R.string.source_play)).assertIsNotEnabled().performClick()

        assertTrue(played.isEmpty())
    }

    @Test
    fun `turns a waiting Google Play download's ring into its progress`() {
        val firefox = entry("Firefox", play = true)
        show(loaded(firefox, playInstalls = mapOf(firefox.first.packageName to PlayInstall(null))))
        val waiting = compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).fetchSemanticsNode().id

        state = state.copy(playInstalls = mapOf(firefox.first.packageName to PlayInstall(DOWNLOADED)))

        assertEquals(waiting, compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(DOWNLOADED, 0f..1f))).fetchSemanticsNode().id)
    }

    @Test
    fun `fades a finished Google Play download out as it was`() {
        val firefox = entry("Firefox", play = true)
        show(loaded(firefox, playInstalls = mapOf(firefox.first.packageName to PlayInstall(DOWNLOADED))))
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(DOWNLOADED, 0f..1f))).assertExists()
        compose.mainClock.autoAdvance = false

        state = state.copy(playInstalls = emptyMap())
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(EXIT_PEEK_MILLIS)

        compose.onAllNodes(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate), useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `shows the loading indicator during the first check`() {
        show(AppUpdaterUiState(scanning = true, loaded = false))

        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
    }

    @Test
    fun `tells when every app is up to date`() {
        show(loaded())

        compose.onNodeWithText(string(R.string.all_up_to_date)).assertIsDisplayed()
    }

    @Test
    fun `offers to try again when the check failed`() {
        show(
            loaded(
                problems = listOf(
                    ScanProblem.ApkMirror(ErrorCode.Http(403)),
                    ScanProblem.Play(Failure.PlayUnreachable, ErrorCode.Named("UnknownHostException"))
                )
            )
        )

        compose.onNodeWithText(string(R.string.check_failed)).assertIsDisplayed()
        compose.onNodeWithText(
            string(R.string.apkmirror_failed) + " (HTTP 403)\n" + string(R.string.play_unreachable) + " (UnknownHostException)"
        ).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.try_again)).performClick()

        assertEquals(1, refreshes)
    }

    @Test
    fun `refreshes and installs a bundle from the top app bar`() {
        show(loaded(entry("Chrome")))

        compose.onNodeWithContentDescription(string(R.string.refresh)).performClick()
        compose.onNodeWithContentDescription(string(R.string.install_bundle)).performClick()

        assertEquals(1, refreshes)
        assertEquals(1, bundlePicks)
    }

    @Test
    fun `counts the available updates on the navigation badge`() {
        show(loaded(entry("Chrome"), entry("Spotify")))

        compose.onNodeWithContentDescription(context.resources.getQuantityString(R.plurals.updates_available, 2, 2))
            .assertIsDisplayed()
    }

    @Test
    fun `returns from Settings to Updates with back`() {
        show(loaded(entry("Alpha")))

        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.theme)).assertIsDisplayed()
        compose.onAllNodesWithText("Alpha").assertCountEquals(0)

        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.onNodeWithText("Alpha").assertIsDisplayed()
        compose.onAllNodesWithText(string(R.string.theme)).assertCountEquals(0)
    }

    @Test
    fun `follows the back gesture from Settings with Google's full screen motion`() {
        show(loaded(entry("Alpha")))
        val updates = compose.onNodeWithText("Alpha").getBoundsInRoot()
        compose.onNodeWithText(string(R.string.settings)).performClick()
        val settings = compose.onNodeWithText(string(R.string.theme)).getBoundsInRoot()

        backGesture(0.1f)
        val exit = PredictiveBack.transform(0.1f)
        assertScaled(settings, 1f - 0.1f * exit, compose.onNodeWithText(string(R.string.theme)).getBoundsInRoot())
        assertScaled(updates, 1.1f - 0.1f * exit, compose.onNodeWithText("Alpha").getBoundsInRoot())

        compose.runOnIdle { backDispatcher.dispatchOnBackCancelled() }
        compose.onAllNodesWithText("Alpha").assertCountEquals(0)
        assertScaled(settings, 1f, compose.onNodeWithText(string(R.string.theme)).getBoundsInRoot())

        backGesture(0.6f)
        compose.runOnIdle { backDispatcher.onBackPressed() }
        assertScaled(updates, 1f, compose.onNodeWithText("Alpha").getBoundsInRoot())
        compose.onAllNodesWithText(string(R.string.theme)).assertCountEquals(0)
    }

    @Test
    fun `blurs and dims behind dialogs through the dialog properties`() {
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.theme)).performClick()

        val dialog = compose.onNode(isDialog()).fetchSemanticsNode().root as View
        val attributes = (dialog.parent as DialogWindowProvider).window.attributes
        val blur = context.getSystemService(WindowManager::class.java).isCrossWindowBlurEnabled
        assertTrue(attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0)
        assertEquals(with(Density(context)) { 15.dp.roundToPx() }, attributes.blurBehindRadius)
        assertEquals(if (blur) 0.2f else Color.Black.copy(alpha = 0.32f).alpha, attributes.dimAmount, 0f)
    }

    @Test
    fun `changes the theme from settings`() {
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.theme_system)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.theme)).performClick()
        compose.onNodeWithText(string(R.string.theme_dark)).performClick()

        assertEquals(listOf(ThemeMode.Dark), themes)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-television")
    fun `focuses the active theme option in the dialog on television`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            show(loaded(), keyboard = true)

            compose.onNode(tab(R.string.settings)).requestFocus()
            compose.onNode(tab(R.string.settings)).performKeyInput { pressKey(Key.DirectionCenter) }
            compose.onNodeWithText(string(R.string.theme)).requestFocus()
            compose.onNodeWithText(string(R.string.theme)).performKeyInput { pressKey(Key.DirectionCenter) }

            compose.onNode(hasText(string(R.string.theme_system)) and hasAnyAncestor(isDialog())).assertIsFocused()
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `includes disabled apps from settings`() {
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.disabled_apps)).performClick()

        assertEquals(listOf(true), disabledApps)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `shows nothing about app updates in settings while the app is up to date`() {
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()

        compose.onNodeWithText(string(R.string.appearance)).assertIsDisplayed()
        compose.onAllNodesWithText(string(R.string.self_update_available)).assertCountEquals(0)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `updates the app from the first row of settings when a new version is available`() {
        selfUpdate = SelfUpdate.Available
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        val update = bounds(string(R.string.self_update_available))
        val heading = text(string(R.string.appearance))
        assertTrue(update.bottom < heading.top)
        assertEquals(true to true, corners(string(R.string.self_update_available)))
        compose.onNodeWithText(string(R.string.self_update_install)).assertIsDisplayed()
        compose.onNodeWithText(string(R.string.self_update_available)).performClick()

        assertEquals(1, appUpdates)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `shows the download of the app update without starting it again`() {
        selfUpdate = SelfUpdate.Downloading(DOWNLOADED)
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        val label = compose.onNodeWithText(string(R.string.self_update_downloading, 42), useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        val progress = compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(DOWNLOADED, 0f..1f)), useUnmergedTree = true).assertIsDisplayed().getBoundsInRoot()
        assertEquals(8.dp, (progress.top + progress.bottom) / 2 - 5.dp - label.bottom)
        val enabled = compose.onNodeWithText(string(R.string.theme)).captureToImage().asAndroidBitmap()
        val disabled = compose.onNodeWithText(string(R.string.self_update_available)).captureToImage().asAndroidBitmap()
        assertEquals(enabled[enabled.width / 2, 2], disabled[disabled.width / 2, 2])
        compose.onNodeWithText(string(R.string.self_update_available)).performClick()

        assertEquals(0, appUpdates)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `says why the app update failed and offers it again`() {
        selfUpdate = SelfUpdate.Failed(ErrorCode.Http(404))
        show(loaded())

        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.self_update_failed) + " (HTTP 404)").assertIsDisplayed()
        compose.onNodeWithText(string(R.string.self_update_available)).performClick()

        assertEquals(1, appUpdates)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-television")
    fun `reaches the app update with the d-pad on television`() {
        selfUpdate = SelfUpdate.Available
        show(loaded(), keyboard = true)
        compose.onNodeWithText(string(R.string.settings)).performClick()
        compose.onNodeWithText(string(R.string.theme)).requestFocus()

        compose.onRoot().performKeyInput { pressKey(Key.DirectionUp) }
        compose.onNodeWithText(string(R.string.self_update_available)).assertIsFocused()
        compose.onRoot().performKeyInput { pressKey(Key.DirectionDown) }
        compose.onNodeWithText(string(R.string.theme)).assertIsFocused()
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `stacks updates in one column on phones`() {
        show(loaded(entry("Alpha"), entry("Beta")))

        val alpha = bounds("Alpha")
        val beta = bounds("Beta")
        assertEquals(alpha.left, beta.left)
        assertEquals(alpha.right, beta.right)
        assertEquals(ListItemDefaults.SegmentedGap, beta.top - alpha.bottom)
        assertEquals(true to false, corners("Alpha"))
        assertEquals(false to true, corners("Beta"))
    }

    @Test
    @Config(qualifiers = "w1100dp-h800dp")
    fun `places updates side by side with their buttons on one line from the expanded breakpoint`() {
        show(loaded(entry("Alpha", current = LONG_VERSION), entry("Beta")))

        val alpha = bounds("Alpha")
        val beta = bounds("Beta")
        assertEquals(alpha.top, beta.top)
        assertEquals(alpha.bottom, beta.bottom)
        assertEquals(ListItemDefaults.SegmentedGap, beta.left - alpha.right)
        val latest = compose.onAllNodesWithText("Latest: v2.0 ($LATEST_CODE)", useUnmergedTree = true)
        assertTrue(latest[0].getBoundsInRoot().bottom > latest[1].getBoundsInRoot().bottom)
        val buttons = compose.onAllNodesWithContentDescription(string(R.string.source_apkmirror))
        assertEquals(buttons[0].getBoundsInRoot().bottom, buttons[1].getBoundsInRoot().bottom)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `keeps compact margins and the top app bar on the content edge on phones`() {
        assertContentEdge(16.dp)
    }

    @Test
    @Config(qualifiers = "w700dp-h1000dp")
    fun `widens the margins from the medium breakpoint with the top app bar on the content edge`() {
        assertContentEdge(24.dp)
    }

    @Test
    @Config(qualifiers = "w700dp-h1000dp")
    fun `centers the navigation rail items from the medium breakpoint`() {
        show(loaded(entry("Alpha")))

        val height = compose.onRoot().getBoundsInRoot().bottom
        val updates = compose.onNode(tab(R.string.updates)).getBoundsInRoot()
        val settings = compose.onNode(tab(R.string.settings)).getBoundsInRoot()
        assertTrue(settings.top > updates.top)
        assertTrue(updates.top > height / 3)
        assertTrue(settings.bottom < height * 2 / 3)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-television")
    fun `keeps the margins inside the television overscan`() {
        shadowOf(context.packageManager).setSystemFeature(PackageManager.FEATURE_LEANBACK, true)
        assertContentEdge(24.dp + 48.dp)
    }

    @Test
    @Config(qualifiers = "w800dp-h400dp")
    fun `centers one column of updates as wide as a compact window`() {
        show(loaded(entry("Alpha"), entry("Beta")))

        val width = compose.onRoot().getBoundsInRoot().right
        val alpha = bounds("Alpha")
        val bundle = compose.onNodeWithContentDescription(string(R.string.install_bundle), useUnmergedTree = true).getBoundsInRoot()
        assertEquals(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp, alpha.right - alpha.left)
        assertEquals(alpha.left, width - alpha.right)
        assertEquals(alpha.left, text(string(R.string.updates)).left)
        assertEquals(alpha.right, bundle.right)
    }

    @Test
    @Config(qualifiers = "w1300dp-h400dp")
    fun `centers two columns of updates each as wide as a compact window`() {
        show(loaded(entry("Alpha"), entry("Beta")))

        val width = compose.onRoot().getBoundsInRoot().right
        val alpha = bounds("Alpha")
        val beta = bounds("Beta")
        val bundle = compose.onNodeWithContentDescription(string(R.string.install_bundle), useUnmergedTree = true).getBoundsInRoot()
        assertEquals(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp, alpha.right - alpha.left)
        assertEquals(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp, beta.right - beta.left)
        assertEquals(alpha.left, width - beta.right)
        assertEquals(alpha.left, text(string(R.string.updates)).left)
        assertEquals(beta.right, bundle.right)
    }

    @Test
    fun `shows a bundle install that starts while the updates are at the top`() {
        show(loaded(entry("Alpha"), entry("Beta")))

        state = state.copy(installs = mapOf(BUNDLE to InstallState.Installing(BUNDLE_NAME)))

        compose.onNodeWithText(BUNDLE_NAME).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1100dp-h800dp")
    fun `keeps each icon on its own app when an update leaves the grid`() {
        val red = entry("Red")
        val green = entry("Green")
        val blue = entry("Blue")
        mapOf(red to Color.Red, green to Color.Green, blue to Color.Blue).forEach { (app, color) ->
            shadowOf(context.packageManager).setApplicationIcon(app.first.packageName, color.toArgb().toDrawable())
        }
        show(loaded(red, green, blue))
        compose.waitUntil { shows("Green", Color.Green) && shows("Blue", Color.Blue) }

        state = loaded(red, blue)

        assertTrue(shows("Blue", Color.Blue))
        assertFalse(shows("Blue", Color.Green))
    }

    @Test
    fun `moves focus to the next update when the focused one leaves`() {
        val alpha = entry("Alpha")
        val gamma = entry("Gamma")
        show(loaded(alpha, entry("Beta"), gamma), keyboard = true)
        compose.onAllNodesWithContentDescription(string(R.string.source_apkmirror))[1].requestFocus()

        state = loaded(alpha, gamma)

        compose.onAllNodesWithContentDescription(string(R.string.source_apkmirror))[1].assertIsFocused()
    }

    @Test
    fun `scrolls a focused update out from under the top app bar`() {
        show(loaded(*Array(8) { entry("App $it") }), keyboard = true)
        val contentTop = bounds("App 0").top
        val button = compose.onNode(hasContentDescription(string(R.string.source_apkmirror)) and hasAnyAncestor(hasText("App 1")))
        val hidden = button.getBoundsInRoot().let { it.top - contentTop + (it.bottom - it.top) / 2 }
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) {
            val _ = it(0f, with(Density(context)) { hidden.toPx() })
        }

        button.requestFocus()

        assertEquals(contentTop, button.getBoundsInRoot().top)
    }

    @Test
    @Config(qualifiers = "w960dp-h540dp-television")
    fun `focuses the first update once updates load on television`() {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        try {
            show(loaded(entry("Alpha"), entry("Beta")), keyboard = true)

            compose.onAllNodesWithContentDescription(string(R.string.source_apkmirror))[0].assertIsFocused()
        } finally {
            InstrumentationRegistry.getInstrumentation().setInTouchMode(true)
        }
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `centers the empty state vertically inside the content area`() {
        show(loaded())

        val title = text(string(R.string.all_up_to_date))
        val screenHeight = compose.onRoot().getBoundsInRoot().bottom
        assertTrue(title.top > screenHeight / 3)
        assertTrue(title.bottom < screenHeight * 2 / 3)
    }

    @Test
    @Config(qualifiers = "w411dp-h891dp")
    fun `measures the settings by Google's list and app bar tokens`() {
        show(loaded())
        compose.onNodeWithText(string(R.string.settings)).performClick()
        val heading = text(string(R.string.appearance))
        val themeItem = compose.onNodeWithText(string(R.string.theme)).getBoundsInRoot()
        val themeTitle = text(string(R.string.theme))
        val title = text(string(R.string.settings))

        assertEquals(16.dp, title.left)
        assertEquals(themeTitle.left, heading.left)
        assertEquals(themeItem.left + 16.dp, themeTitle.left)
        assertEquals(72.dp, themeItem.bottom - themeItem.top)
        assertEquals(true to true, corners(string(R.string.theme)))
        assertEquals(true to true, corners(string(R.string.disabled_apps)))

        compose.onNodeWithText(string(R.string.theme)).performClick()
        val light = compose.onNodeWithText(string(R.string.theme_light)).getBoundsInRoot()
        val dark = compose.onNodeWithText(string(R.string.theme_dark)).getBoundsInRoot()
        assertEquals(56.dp, light.bottom - light.top)
        assertEquals(light.bottom, dark.top)
    }

    private fun text(value: String): DpRect {
        val nodes = compose.onAllNodesWithText(value, useUnmergedTree = true)
        return List(nodes.fetchSemanticsNodes().size) { nodes[it].getBoundsInRoot() }.minBy { it.top }
    }

    private fun shows(text: String, color: Color): Boolean {
        val image = compose.onNodeWithText(text).captureToImage().asAndroidBitmap()
        val argb = color.toArgb()
        return (0 until image.height).any { y -> (0 until image.width).any { x -> image[x, y] == argb } }
    }

    private fun corners(text: String): Pair<Boolean, Boolean> {
        val image = compose.onNodeWithText(text).captureToImage().asAndroidBitmap()
        val container = image[CORNER_INSET, image.height / 2]
        return (image[CORNER_INSET, CORNER_INSET] != container) to
            (image[CORNER_INSET, image.height - 1 - CORNER_INSET] != container)
    }

    private fun backGesture(progress: Float) {
        compose.runOnIdle {
            backDispatcher.dispatchOnBackStarted(BackEventCompat(0f, 0f, 0f, BackEventCompat.EDGE_LEFT))
            backDispatcher.dispatchOnBackProgressed(BackEventCompat(0f, 0f, progress, BackEventCompat.EDGE_LEFT))
        }
        compose.waitForIdle()
    }

    private fun assertScaled(rest: DpRect, scale: Float, actual: DpRect) {
        assertEquals((rest.right - rest.left).value * scale, (actual.right - actual.left).value, 0.5f)
        assertEquals(((rest.left + rest.right) / 2).value, ((actual.left + actual.right) / 2).value, 0.5f)
    }

    private fun assertContentEdge(margin: Dp) {
        show(loaded(entry("Alpha"), entry("Beta")))

        val width = compose.onRoot().getBoundsInRoot().right
        val cards = listOf(bounds("Alpha"), bounds("Beta"))
        val refresh = compose.onNodeWithContentDescription(string(R.string.refresh), useUnmergedTree = true).getBoundsInRoot()
        val bundle = compose.onNodeWithContentDescription(string(R.string.install_bundle), useUnmergedTree = true).getBoundsInRoot()
        val title = text(string(R.string.updates))
        assertEquals(width - margin, cards.maxOf { it.right })
        assertEquals(width - margin, bundle.right)
        assertTrue(refresh.right <= bundle.left)
        assertEquals(refresh.top, bundle.top)
        assertEquals(cards.minOf { it.left }, title.left)
    }

    private fun show(initial: AppUpdaterUiState, keyboard: Boolean = false) {
        state = initial
        compose.setContent {
            if (keyboard) {
                val inputModeManager = LocalInputModeManager.current
                LaunchedEffect(Unit) { inputModeManager.requestInputMode(InputMode.Keyboard) }
            }
            backDispatcher = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            AppUpdaterTheme {
                AppUpdaterScreen(
                    uiState = state,
                    themeMode = ThemeMode.System,
                    snackbarHostState = remember { SnackbarHostState() },
                    onRefresh = { refreshes++ },
                    onPickBundle = { bundlePicks++ },
                    onApkMirror = { opened += it },
                    onPlay = { played += it },
                    onIncludeDisabledAppsChange = { disabledApps += it },
                    onThemeChange = { themes += it },
                    selfUpdate = selfUpdate,
                    onUpdateApp = { appUpdates++ }
                )
            }
        }
    }

    private fun bounds(text: String): DpRect = compose.onNodeWithText(text).getBoundsInRoot()

    private fun tab(@StringRes label: Int) =
        hasText(string(label)) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private fun string(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private fun loaded(
        vararg entries: Pair<InstalledApp, AppUpdateInfo>,
        problems: List<ScanProblem> = emptyList(),
        playInstalls: Map<String, PlayInstall> = emptyMap()
    ) = AppUpdaterUiState(
        scanning = false,
        loaded = true,
        problems = problems,
        installedApps = entries.map { it.first },
        updates = entries.map { it.second },
        playInstalls = playInstalls
    )

    private fun entry(
        name: String,
        current: String = "1.0",
        latest: String = "2.0",
        play: Boolean = false,
        apkMirror: Boolean = true
    ): Pair<InstalledApp, AppUpdateInfo> {
        val packageName = "com.example.${name.lowercase()}"
        return InstalledApp(packageName, current, INSTALLED_CODE, 26, emptySet(), emptySet(), emptySet(), true, false) to AppUpdateInfo(
            packageName = packageName,
            appName = name,
            newVersionName = latest,
            newVersionCode = LATEST_CODE,
            publishedAt = null,
            apkMirrorUrl = if (apkMirror) "https://www.apkmirror.com/apk/$packageName/" else null,
            playAvailable = play,
            playUpdate = if (play) PlayVersion(latest, LATEST_CODE) else null
        )
    }

    private companion object {
        const val CORNER_INSET = 3
        const val INSTALLED_CODE = 100L
        const val LATEST_CODE = 200L
        const val DOWNLOADED = 0.42f
        const val EXIT_PEEK_MILLIS = 50L
        const val BUNDLE = "content://downloads/bundle.apkm"
        const val BUNDLE_NAME = "Bundle.apkm"
        const val LONG_VERSION = "141.0.7390.122.4567.890.12345.67890.1234.5678.9012.3456.7890.1234.5678"
        val PredictiveBack = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
    }
}
