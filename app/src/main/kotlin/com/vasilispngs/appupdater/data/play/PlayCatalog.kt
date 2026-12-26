package com.vasilispngs.appupdater.data.play

import android.os.LocaleList
import com.aurora.gplayapi.PlayClient
import com.aurora.gplayapi.PlayException
import com.aurora.gplayapi.device.DeviceProfile
import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.AppField
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.Delivery
import com.aurora.gplayapi.model.InstalledApp
import com.aurora.gplayapi.model.ItemFields
import com.aurora.gplayapi.model.PatchFormat
import com.aurora.gplayapi.model.Restriction
import com.aurora.gplayapi.net.HttpEngine
import com.aurora.gplayapi.session.DefaultPlaySessions
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

class PlayCatalog(engine: Lazy<HttpEngine>, device: Lazy<DeviceProfile>) {
    private val sessions by lazy {
        DefaultPlaySessions(
            engine.value,
            device = device::value,
            locale = { Locale.getDefault() },
            additionalLocales = ::additionalLocales
        )
    }
    private val client by lazy { PlayClient(engine.value, sessions) }
    private val sessionRetry = SessionRetry { sessions.invalidateAnonymous() }

    suspend fun lookup(packageNames: List<String>): List<App> =
        request { apps.details(packageNames, LOOKUP_FIELDS) }.filter { it.displayName.isNotEmpty() && it.restriction in OFFERED }

    suspend fun details(packageName: String): App = request { apps.details(packageName, INSTALL_FIELDS) }

    suspend fun delivery(
        packageName: String,
        versionCode: Long,
        offerType: Int,
        certificateHash: String?,
        installed: InstalledApp? = null
    ): Delivery =
        request {
            delivery.resolveDelivery(
                packageName = packageName,
                versionCode = versionCode,
                offerType = offerType,
                certificateHash = certificateHash,
                installedVersionCode = installed?.versionCode,
                patchFormats = listOf(PatchFormat.GZIPPED_BSDIFF),
                installedDerivedApkId = installed?.derivedApkId,
                installedFrostingId = installed?.frostingId
            )
        }

    suspend fun delivers(packageName: String, versionCode: Long, offerType: Int, certificateHash: String?): Boolean = try {
        isDeliveredVersion(delivery(packageName, versionCode, offerType, certificateHash), versionCode)
    } catch (exception: PlayException) {
        if (exception.isUnavailable) false else throw exception
    }

    private suspend fun <T> request(call: suspend PlayClient.() -> T): T = sessionRetry.execute { client.call() }

    private companion object {
        val OFFERED = setOf(Restriction.AVAILABLE, Restriction.UNAVAILABLE_UNLESS_PURCHASED)
        val LOOKUP_FIELDS = ItemFields.of(
            AppField.NAME,
            AppField.VERSION,
            AppField.CERTIFICATES,
            AppField.PRICE,
            AppField.RESTRICTION,
            AppField.CHANGELOG
        )
        val INSTALL_FIELDS = ItemFields.of(
            AppField.VERSION,
            AppField.SIZE
        )

        fun additionalLocales(): List<Locale> {
            val locales = LocaleList.getDefault()
            if (locales.size() <= 1) return emptyList()
            return List(locales.size() - 1) { index -> locales.get(index + 1) }
        }
    }
}

internal fun isDeliveredVersion(delivery: Delivery, requestedVersionCode: Long): Boolean =
    (delivery.versionCode == 0L || delivery.versionCode >= requestedVersionCode) &&
        delivery.files.any { it.type == AppFile.Type.BASE && it.url.isNotEmpty() }

internal class SessionRetry(private val invalidate: suspend () -> Unit) {
    private val lock = Mutex()
    @Volatile
    private var generation = 0

    suspend fun <T> execute(call: suspend () -> T): T {
        val attempt = generation
        return try {
            call()
        } catch (_: PlayException.Unauthorized) {
            lock.withLock {
                if (generation == attempt) {
                    invalidate()
                    generation++
                }
            }
            call()
        }
    }
}
