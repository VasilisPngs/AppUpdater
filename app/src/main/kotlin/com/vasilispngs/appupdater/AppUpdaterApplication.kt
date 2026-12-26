package com.vasilispngs.appupdater

import android.app.Application
import android.content.Context
import androidx.compose.foundation.ComposeFoundationFlags
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ComposeMaterial3Flags
import androidx.compose.material3.ExperimentalMaterial3Api
import com.aurora.gplayapi.android.NativeDeviceProperties
import com.aurora.gplayapi.device.DeviceRegistry
import com.aurora.gplayapi.engine.OkHttpEngine
import com.vasilispngs.appupdater.data.api.SharedHttpClient
import com.vasilispngs.appupdater.data.installer.BundleInstaller
import com.vasilispngs.appupdater.data.installer.InstallRepository
import com.vasilispngs.appupdater.data.installer.PackageFiles
import com.vasilispngs.appupdater.data.installer.PackageInstallerManager
import com.vasilispngs.appupdater.data.installer.PlayInstaller
import com.vasilispngs.appupdater.data.installer.SelfUpdater
import com.vasilispngs.appupdater.data.play.PlayCatalog
import com.vasilispngs.appupdater.data.preferences.AppPreferences
import com.vasilispngs.appupdater.data.repository.AppUpdateRepository
import com.vasilispngs.appupdater.ui.AppIconCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AppUpdaterApplication : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val container by lazy { AppContainer(this, scope) }

    @OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
    override fun onCreate() {
        super.onCreate()
        ComposeFoundationFlags.isLazyLayoutBringIntoViewContentPaddingEnabled = true
        ComposeMaterial3Flags.isSnackbarStylingFixEnabled = true
        ComposeMaterial3Flags.isPrecisionPointerComponentSizingEnabled = true
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) AppIconCache.trim()
    }
}

class AppContainer(
    context: Context,
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val playCatalog = PlayCatalog(
        lazy { OkHttpEngine(SharedHttpClient.instance) },
        lazy { DeviceRegistry.parse(PLAY_DEVICE, NativeDeviceProperties.read(context)) }
    )
    private val packageInstaller = PackageInstallerManager(context)

    val preferences = AppPreferences(context)
    val updates = AppUpdateRepository(context, playCatalog)
    val selfUpdater = SelfUpdater(context, scope, packageInstaller)
    val packages = PackageFiles(context)
    val installs = InstallRepository(
        context,
        scope,
        BundleInstaller(context, packageInstaller),
        PlayInstaller(context, playCatalog, packageInstaller),
        packageInstaller
    )

    private companion object {
        const val PLAY_DEVICE = "native"
    }
}
