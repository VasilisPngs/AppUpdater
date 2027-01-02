package com.vasilispngs.appupdater.installer

import com.vasilispngs.appupdater.data.Failure
import com.vasilispngs.appupdater.data.FailureException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowBuild
import java.util.zip.ZipEntry

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-rUS-xxhdpi")
class SplitSelectionTest {
    private val installer = RuntimeEnvironment.getApplication().let { BundleInstaller(it, PackageInstallerManager(it)) }

    @Before
    fun setUp() {
        ShadowBuild.setSupportedAbis(arrayOf("arm64-v8a"))
    }

    @Test
    fun `keeps only the device configuration of feature modules in an APKMirror bundle`() {
        assertEquals(
            listOf(
                "base.apk",
                "split_phonesky_data_loader.apk",
                "split_config.arm64_v8a.apk",
                "split_phonesky_data_loader.config.arm64_v8a.apk",
                "split_config.xxhdpi.apk",
                "split_config.en.apk"
            ),
            select(
                "base.apk",
                "split_config.arm64_v8a.apk",
                "split_config.armeabi_v7a.apk",
                "split_config.x86.apk",
                "split_config.mdpi.apk",
                "split_config.xxhdpi.apk",
                "split_config.de.apk",
                "split_config.en.apk",
                "split_phonesky_data_loader.apk",
                "split_phonesky_data_loader.config.arm64_v8a.apk",
                "split_phonesky_data_loader.config.armeabi_v7a.apk",
                "split_phonesky_data_loader.config.x86.apk"
            )
        )
    }

    @Test
    fun `keeps only the device configuration of feature modules in an XAPK`() {
        assertEquals(
            listOf(
                "com.zhiliaoapp.musically.apk",
                "df_kakao.apk",
                "config.arm64_v8a.apk",
                "df_kakao.config.arm64_v8a.apk",
                "config.xxhdpi.apk"
            ),
            select(
                "com.zhiliaoapp.musically.apk",
                "config.arm64_v8a.apk",
                "config.x86.apk",
                "config.xxhdpi.apk",
                "df_kakao.apk",
                "df_kakao.config.arm64_v8a.apk",
                "df_kakao.config.x86.apk"
            )
        )
    }

    @Test
    fun `keeps a base named after a package with a config segment`() {
        assertEquals(
            listOf("com.config.app.apk", "config.arm64_v8a.apk"),
            select("com.config.app.apk", "config.arm64_v8a.apk", "config.x86.apk")
        )
    }

    @Test
    fun `keeps hyphenated feature modules instead of mistaking their suffix for a language`() {
        assertEquals(
            listOf(
                "base.apk",
                "split_camera-ui.apk",
                "split_pay-api.apk",
                "df-ar.apk",
                "feature-pro.apk",
                "split_live-tv.apk",
                "split_config.arm64_v8a.apk",
                "split_config.en.apk"
            ),
            select(
                "base.apk",
                "split_camera-ui.apk",
                "split_pay-api.apk",
                "df-ar.apk",
                "feature-pro.apk",
                "split_live-tv.apk",
                "split_config.arm64_v8a.apk",
                "split_config.en.apk",
                "split_config.de.apk"
            )
        )
    }

    @Test
    fun `keeps only the device configuration of hyphenated base splits`() {
        assertEquals(
            listOf("base-master.apk", "base-arm64_v8a.apk", "base-en.apk"),
            select("base-master.apk", "base-arm64_v8a.apk", "base-x86.apk", "base-en.apk", "base-de.apk")
        )
    }

    @Test
    fun `filters hyphenated multi-segment ABI and region locale splits while keeping hyphenated modules`() {
        assertEquals(
            listOf("base-master.apk", "base-ar-core.apk", "base-arm64-v8a.apk", "base-en.apk"),
            select(
                "base-master.apk",
                "base-ar-core.apk",
                "base-arm64-v8a.apk",
                "base-armeabi-v7a.apk",
                "base-en.apk",
                "base-zh-rCN.apk"
            )
        )
    }

    @Test
    fun `rejects a bundle whose ABI splits do not support this device`() {
        val error = assertThrows(FailureException::class.java) {
            select("base.apk", "split_config.armeabi_v7a.apk", "split_config.x86.apk")
        }

        assertEquals(Failure.Incompatible, error.failure)
    }

    @Test
    @Config(qualifiers = "in-rID-xxhdpi")
    fun `matches both legacy and modern Indonesian split codes`() {
        assertEquals(
            listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.in.apk"),
            select("base.apk", "split_config.arm64_v8a.apk", "split_config.in.apk", "split_config.en.apk")
        )
        assertEquals(
            listOf("base.apk", "split_config.arm64_v8a.apk", "split_config.id.apk"),
            select("base.apk", "split_config.arm64_v8a.apk", "split_config.id.apk", "split_config.en.apk")
        )
    }

    @Test
    @Config(qualifiers = "el-rGR-xxhdpi")
    fun `selects density and language splits independently per module`() {
        assertEquals(
            listOf(
                "base.apk",
                "feature.apk",
                "split_config.xxhdpi.apk",
                "feature.config.xhdpi.apk",
                "split_config.el.apk",
                "feature.config.en.apk"
            ),
            select(
                "base.apk",
                "split_config.xhdpi.apk",
                "split_config.xxhdpi.apk",
                "split_config.el.apk",
                "split_config.en.apk",
                "feature.apk",
                "feature.config.hdpi.apk",
                "feature.config.xhdpi.apk",
                "feature.config.en.apk",
                "feature.config.de.apk"
            )
        )
    }

    private fun select(vararg names: String): List<String> =
        installer.selectSplits(names.map(::ZipEntry)).map(ZipEntry::getName)
}
