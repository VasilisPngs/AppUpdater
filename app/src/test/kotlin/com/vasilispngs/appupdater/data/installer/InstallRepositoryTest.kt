package com.vasilispngs.appupdater.data.installer

import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.engine.OkHttpEngine
import com.vasilispngs.appupdater.data.play.PlayCatalog
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class InstallRepositoryTest {
    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun `stale run token cannot resurrect a cancelled Play update or clear a restarted run`() = runTest {
        val packageInstaller = PackageInstallerManager(context)
        val playCatalog = PlayCatalog(lazyOf(OkHttpEngine(OkHttpClient())), lazyOf(DeviceRegistry.default))
        val repository = InstallRepository(
            context = context,
            scope = backgroundScope,
            bundleInstaller = BundleInstaller(context, packageInstaller),
            playInstaller = PlayInstaller(context, playCatalog, packageInstaller),
            packageInstaller = packageInstaller
        )

        val firstToken = repository.startPlayRun(PACKAGE)
        assertTrue(PACKAGE in repository.play.value)

        repository.cancelPlayUpdate(PACKAGE)
        assertFalse(PACKAGE in repository.play.value)

        repository.markPlayPending(PACKAGE, firstToken)
        assertFalse(PACKAGE in repository.play.value)

        val secondToken = repository.startPlayRun(PACKAGE)
        assertTrue(PACKAGE in repository.play.value)

        repository.clearPlayState(PACKAGE, firstToken)
        assertTrue(PACKAGE in repository.play.value)

        repository.clearPlayState(PACKAGE, secondToken)
        assertFalse(PACKAGE in repository.play.value)
    }

    private companion object {
        const val PACKAGE = "com.example.app"
    }
}
