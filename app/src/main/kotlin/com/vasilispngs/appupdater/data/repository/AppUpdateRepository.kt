package com.vasilispngs.appupdater.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.aurora.gplayapi.model.App
import com.vasilispngs.appupdater.data.api.ApkMirrorClient
import com.vasilispngs.appupdater.data.api.ApkMirrorQuery
import com.vasilispngs.appupdater.data.appLabel
import com.vasilispngs.appupdater.data.errorCode
import com.vasilispngs.appupdater.data.model.ApkMirrorApp
import com.vasilispngs.appupdater.data.model.AppUpdateInfo
import com.vasilispngs.appupdater.data.model.ErrorCode
import com.vasilispngs.appupdater.data.model.Failure
import com.vasilispngs.appupdater.data.model.InstalledApp
import com.vasilispngs.appupdater.data.model.NEWEST_FIRST
import com.vasilispngs.appupdater.data.model.PlayVersion
import com.vasilispngs.appupdater.data.play.PlayCatalog
import com.vasilispngs.appupdater.data.play.history
import com.vasilispngs.appupdater.data.play.playCertificateHash
import com.vasilispngs.appupdater.data.play.playLookupFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Base64
import java.util.Locale

sealed interface ScanStatus {
    data class Success(val updates: List<AppUpdateInfo>) : ScanStatus
    data class Error(val problems: List<ScanProblem>, val partialUpdates: List<AppUpdateInfo>) : ScanStatus
}

sealed interface ScanProblem {
    val code: ErrorCode?

    data class ApkMirror(override val code: ErrorCode?) : ScanProblem
    data class ApkMirrorPartial(override val code: ErrorCode?) : ScanProblem
    data class Play(val failure: Failure, override val code: ErrorCode?) : ScanProblem
    data class PlayUnchecked(val apps: List<String>, override val code: ErrorCode?) : ScanProblem
}

class AppUpdateRepository(
    private val context: Context,
    private val playCatalog: PlayCatalog,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val client = ApkMirrorClient(context.packageName)
    private val packageManager = context.packageManager
    private val isTelevision = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
    private val packageFlags = PackageManager.PackageInfoFlags.of(
        (PACKAGE_FLAGS or if (isTelevision) PackageManager.GET_CONFIGURATIONS else 0).toLong()
    )
    private val selector = ApkMirrorSelector(
        sdk = Build.VERSION.SDK_INT,
        abis = Build.SUPPORTED_ABIS.asList(),
        densityDpi = context.resources.displayMetrics.densityDpi,
        isTelevision = isTelevision,
        isAutomotive = packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE),
        isDesktop = packageManager.hasSystemFeature(PackageManager.FEATURE_PC)
    )

    val packageChanges: Flow<String> = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_PACKAGE_REPLACED && intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                intent.data?.schemeSpecificPart?.let(::trySend)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme(PACKAGE_SCHEME)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        awaitClose { context.unregisterReceiver(receiver) }
    }

    suspend fun getInstalledApps(): List<InstalledApp> = withContext(ioDispatcher) {
        val televisionLaunchers = if (isTelevision) televisionLaunchers() else emptySet()
        packageManager.getInstalledPackages(packageFlags)
            .mapNotNull { packageInfo -> runCatching { packageInfo.toInstalledApp(televisionLaunchers) }.getOrNull() }
    }

    suspend fun getInstalledApp(packageName: String): InstalledApp? = withContext(ioDispatcher) {
        val televisionLaunchers = if (isTelevision) televisionLaunchers(packageName) else emptySet()
        runCatching { packageManager.getPackageInfo(packageName, packageFlags).toInstalledApp(televisionLaunchers) }.getOrNull()
    }

    private fun televisionLaunchers(packageName: String? = null): Set<String> = packageManager
        .queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(packageName),
            PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong())
        )
        .mapTo(HashSet()) { it.activityInfo.packageName }

    suspend fun scanForUpdates(appsToCheck: List<InstalledApp>): ScanStatus = withContext(ioDispatcher) {
        val apps = appsToCheck.filterNot { it.packageName == context.packageName }
        if (apps.isEmpty()) return@withContext ScanStatus.Success(emptyList())

        val batches = apps.chunked(API_BATCH_SIZE)
        val (mirrorResults, playResult) = coroutineScope {
            val play = async { attempt { playCatalog.lookup(apps.map(InstalledApp::packageName)) } }
            val mirror = batches.map { batch ->
                async { attempt { runInterruptible { client.appExists(batch.map { it.mirrorQuery() }) } } }
            }
            mirror.awaitAll() to play.await()
        }

        val mirrorApps = mirrorResults.mapNotNull(Result<List<ApkMirrorApp>>::getOrNull).flatten()
        val playApps = playResult.getOrNull().orEmpty()
        val installedByPackage = apps.associateBy(InstalledApp::packageName)
        val playByPackage = playApps.associateBy(App::packageName)
        val shadowedQueries = mirrorApps.mapNotNull { mirrorApp ->
            val installed = installedByPackage[mirrorApp.packageName] ?: return@mapNotNull null
            val hasPlay = playByPackage[installed.packageName]?.let { matchesSignature(it, installed) } == true
            val requiresTelevisionBuild = isTelevision && (installed.isTelevisionBuild || hasPlay)
            if (selector.isFormFactorShadowed(mirrorApp, installed, requiresTelevisionBuild)) {
                installed.mirrorQuery(version = mirrorApp.versionName)
            } else {
                null
            }
        }.distinct()
        val (confirmation, recoveredMirrorApps) = coroutineScope {
            val confirmed = async {
                confirmPlayUpdates(
                    playApps.filter { app -> installedByPackage[app.packageName]?.let { playUpdate(app, it) } != null }
                )
            }
            val recovered = async { recoverMirrorReleases(shadowedQueries) }
            confirmed.await() to recovered.await()
        }
        val delivery = offerMirrorVersionsOnPlay(merge(apps, mirrorApps + recoveredMirrorApps, playApps, confirmation), playApps)
        val updates = delivery.updates.sortedWith(NEWEST_FIRST)

        val problems = buildList {
            val mirrorFailures = mirrorResults.mapNotNull(Result<List<ApkMirrorApp>>::exceptionOrNull)
            val mirrorCode = mirrorFailures.firstOrNull()?.errorCode()
            when {
                mirrorFailures.size == batches.size -> add(ScanProblem.ApkMirror(mirrorCode))
                mirrorFailures.isNotEmpty() -> add(ScanProblem.ApkMirrorPartial(mirrorCode))
            }
            playResult.exceptionOrNull()?.let { add(ScanProblem.Play(it.playLookupFailure(), it.errorCode())) }
            val unchecked = confirmation.unconfirmed + delivery.unchecked
            if (unchecked.isNotEmpty()) {
                val appLabels = unchecked.keys.map(packageManager::appLabel).sortedWith(String.CASE_INSENSITIVE_ORDER)
                add(ScanProblem.PlayUnchecked(appLabels, unchecked.values.first().errorCode()))
            }
        }

        if (problems.isEmpty()) ScanStatus.Success(updates) else ScanStatus.Error(problems, updates)
    }

    suspend fun offersFromApkMirror(installed: InstalledApp, versionCode: Long): Boolean = withContext(ioDispatcher) {
        if (installed.packageName == context.packageName || installed.versionCode >= versionCode) return@withContext false
        val mirrorApps = attempt { runInterruptible { client.appExists(listOf(installed.mirrorQuery())) } }.getOrNull().orEmpty()
        val requiresTelevisionBuild = isTelevision
        val shadowed = mirrorApps.mapNotNull { mirrorApp ->
            if (selector.isFormFactorShadowed(mirrorApp, installed, requiresTelevisionBuild)) {
                installed.mirrorQuery(version = mirrorApp.versionName)
            } else {
                null
            }
        }.distinct()
        (mirrorApps + recoverMirrorReleases(shadowed))
            .filter { it.packageName == installed.packageName }
            .mapNotNull { selector.select(it, installed, requiresTelevisionBuild) }
            .maxByOrNull { it.apk.versionCode }
            ?.apk
            ?.versionCode == versionCode
    }

    private suspend fun recoverMirrorReleases(queries: List<ApkMirrorQuery>): List<ApkMirrorApp> {
        if (queries.isEmpty()) return emptyList()
        return coroutineScope {
            queries.chunked(API_BATCH_SIZE).map { batch ->
                async { attempt { runInterruptible { client.appExists(batch) } }.getOrNull().orEmpty() }
            }.awaitAll().flatten()
        }
    }

    private fun InstalledApp.mirrorQuery(version: String? = null): ApkMirrorQuery = ApkMirrorQuery(
        packageName = packageName,
        signature = signatureSha256s.singleOrNull() ?: signatureSha1s.singleOrNull(),
        version = version
    )

    private inline fun <T> attempt(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        Result.failure(exception)
    }

    private suspend fun confirmPlayUpdates(candidates: List<App>): PlayConfirmation = coroutineScope {
        val permits = Semaphore(PLAY_CONFIRMATIONS)
        val results = candidates.filterNot { it.isTestBuild }.map { app ->
            async {
                app.packageName to permits.withPermit { attempt { playCatalog.details(app.packageName) } }
            }
        }.awaitAll()
        val confirmed = results.mapNotNull { (packageName, result) ->
            result.getOrNull()?.takeUnless { it.isTestBuild }?.let { packageName to it }
        }
        PlayConfirmation(
            apps = confirmed.toMap(),
            dates = confirmed.mapNotNull { (packageName, details) ->
                parsePlayDate(details.updatedOn)?.let { packageName to it }
            }.toMap(),
            unconfirmed = results.mapNotNull { (packageName, result) -> result.exceptionOrNull()?.let { packageName to it } }.toMap()
        )
    }

    private suspend fun offerMirrorVersionsOnPlay(updates: List<AppUpdateInfo>, playApps: List<App>): PlayDelivery =
        coroutineScope {
            val playByPackage = playApps.associateBy(App::packageName)
            val permits = Semaphore(PLAY_CONFIRMATIONS)
            val checks = updates.map { update ->
                async {
                    val play = playByPackage[update.packageName]
                    if (update.apkMirrorUrl == null || !update.playAvailable || play == null || !play.isFree) {
                        return@async update to null
                    }
                    update to permits.withPermit {
                        attempt {
                            playCatalog.delivers(
                                update.packageName,
                                update.newVersionCode,
                                play.offerType,
                                packageManager.playCertificateHash(update.packageName)
                            )
                        }
                    }
                }
            }.awaitAll()
            PlayDelivery(
                updates = checks.map { (update, delivered) ->
                    if (delivered?.getOrNull() == true) {
                        update.copy(
                            apkMirrorUrl = null,
                            playUpdate = PlayVersion(update.newVersionName, update.newVersionCode, paid = false)
                        )
                    } else {
                        update
                    }
                },
                unchecked = checks.mapNotNull { (update, delivered) -> delivered?.exceptionOrNull()?.let { update.packageName to it } }.toMap()
            )
        }

    private val App.isTestBuild: Boolean
        get() = testingProgram?.isSubscribed == true || earlyAccess

    private fun playUpdate(app: App, installed: InstalledApp): App? = app.takeIf {
        matchesSignature(it, installed) && it.versionCode > installed.versionCode
    }

    private fun merge(
        installed: List<InstalledApp>,
        mirrorApps: List<ApkMirrorApp>,
        playApps: List<App>,
        confirmation: PlayConfirmation
    ): List<AppUpdateInfo> {
        val mirrorByPackage = mirrorApps.groupBy(ApkMirrorApp::packageName)
        val playByPackage = playApps.associateBy(App::packageName)

        return installed.mapNotNull { app ->
            val play = playByPackage[app.packageName]?.takeIf { matchesSignature(it, app) }
            val requiresTelevisionBuild = isTelevision && (app.isTelevisionBuild || play != null)
            val mirror = mirrorByPackage[app.packageName]
                ?.mapNotNull { selector.select(it, app, requiresTelevisionBuild) }
                ?.maxByOrNull { it.apk.versionCode }
            val playUpdate = confirmation.apps[app.packageName]?.let { playUpdate(it, app) }

            when {
                playUpdate != null && (mirror == null || playUpdate.versionCode >= mirror.apk.versionCode) -> AppUpdateInfo(
                    packageName = app.packageName,
                    appName = packageManager.appLabel(app.packageName),
                    newVersionName = playUpdate.versionName,
                    newVersionCode = playUpdate.versionCode,
                    publishedAt = mirror?.takeIf { it.apk.versionCode == playUpdate.versionCode }?.publishedAt
                        ?: confirmation.dates[app.packageName],
                    apkMirrorUrl = null,
                    playAvailable = true,
                    playUpdate = PlayVersion(playUpdate.versionName, playUpdate.versionCode, !playUpdate.isFree)
                )
                mirror != null -> AppUpdateInfo(
                    packageName = app.packageName,
                    appName = packageManager.appLabel(app.packageName),
                    newVersionName = mirror.versionName,
                    newVersionCode = mirror.apk.versionCode,
                    publishedAt = mirror.publishedAt,
                    apkMirrorUrl = mirror.apk.link.toAbsoluteApkMirrorUrl(),
                    playAvailable = play != null,
                    playUpdate = playUpdate?.let { PlayVersion(it.versionName, it.versionCode, !it.isFree) }
                )
                else -> null
            }
        }
    }

    private fun matchesSignature(app: App, installed: InstalledApp): Boolean =
        app.certificateSetList.any { set ->
            runCatching { Base64.getUrlDecoder().decode(set.certificateHash).toHexString() }.getOrNull() in installed.historySha1s
        }

    private fun PackageInfo.toInstalledApp(televisionLaunchers: Set<String>): InstalledApp? {
        val appInfo = applicationInfo ?: return null
        val history = signingInfo?.history().orEmpty()
        val signers = if (signingInfo?.hasMultipleSigners() == true) history else history.takeLast(1)

        return InstalledApp(
            packageName = packageName,
            versionName = versionName.orEmpty(),
            versionCode = longVersionCode,
            minSdk = appInfo.minSdkVersion,
            signatureSha1s = signers.digests("SHA-1"),
            signatureSha256s = signers.digests("SHA-256"),
            historySha1s = history.digests("SHA-1"),
            isEnabled = appInfo.enabled,
            isTelevisionBuild = packageName in televisionLaunchers ||
                reqFeatures?.any { it.name == PackageManager.FEATURE_LEANBACK } == true
        )
    }

    private fun List<Signature>.digests(algorithm: String): Set<String> {
        if (isEmpty()) return emptySet()
        val digest = MessageDigest.getInstance(algorithm)
        return mapTo(mutableSetOf()) { signature ->
            digest.digest(signature.toByteArray()).toHexString()
        }
    }

    private fun String.toAbsoluteApkMirrorUrl(): String = APKMIRROR_URL + this

    private companion object {
        const val API_BATCH_SIZE = 100
        const val PACKAGE_SCHEME = "package"
        const val APKMIRROR_URL = "https://www.apkmirror.com"
        const val PACKAGE_FLAGS = PackageManager.GET_SIGNING_CERTIFICATES
        const val PLAY_CONFIRMATIONS = 4
    }

    private class PlayConfirmation(val apps: Map<String, App>, val dates: Map<String, Long>, val unconfirmed: Map<String, Throwable>)

    private class PlayDelivery(val updates: List<AppUpdateInfo>, val unchecked: Map<String, Throwable>)
}

private val TRAILING_ABBREV_DOT = Regex("(\\p{L})\\.(?=\\s|,)")
private val PLAY_DATE_PATTERNS = listOf("MMM d, uuuu", "d MMM uuuu", "MMMM d, uuuu", "d MMMM uuuu", "d LLL uuuu", "LLL d, uuuu")

internal fun parsePlayDate(value: String, locale: Locale = Locale.getDefault()): Long? {
    val normalized = value.trim().replace('\u00A0', ' ').replace('\u202F', ' ')
    if (normalized.isEmpty()) return null
    val undotted = normalized.replace(TRAILING_ABBREV_DOT, "$1")
    val candidates = if (undotted == normalized) listOf(normalized) else listOf(normalized, undotted)
    val locales = if (locale == Locale.US) listOf(Locale.US) else listOf(locale, Locale.US)
    val formatters = buildList {
        locales.forEach { current ->
            add(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(current))
            add(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(current))
            add(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(current))
            PLAY_DATE_PATTERNS.forEach { pattern -> add(DateTimeFormatter.ofPattern(pattern, current)) }
        }
    }
    for (text in candidates) {
        for (formatter in formatters) {
            val parsed = runCatching { LocalDate.parse(text, formatter) }.getOrNull()
            if (parsed != null) return parsed.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        }
    }
    return null
}
